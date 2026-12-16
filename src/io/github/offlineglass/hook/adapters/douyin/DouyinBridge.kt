package io.github.offlineglass.hook.adapters.douyin

import android.app.Activity
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.view.ViewTreeObserver
import com.aurora.dock.Glass
import java.lang.ref.WeakReference
import java.util.ArrayDeque
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * 给 Java 侧（`LiquidTabHosts` / `GlassDockController`）用的入口。
 *
 * 抖音这一家按用户要求**完全用 LiquidTab 的那一份**：
 *  - `DouyinPageController` / `DouyinControlMarginGuard` / `DouyinFeedCornerMasks`
 *    三份源码原样放在这个目录里，一个字节没改；
 *  - 这个文件只是让 Java 能调用（那三份里的类是 `internal`，Java 直接调会碰到
 *    Kotlin 给 internal 成员加的字节码改名），并把 **上游驱动它的那两样东西**补上：
 *
 * 0.1.77：0.1.76 只搬了控制器本身，没搬「谁调它、拿什么高度调」，于是装上没变化。
 * 现在照 LiquidTab `GlassHostLayout#onPreDraw` + `DouyinNavigationState#onHostPreDraw`：
 *   1. **每帧驱动** —— 挂在宿主窗口的 `OnPreDrawListener` 上，控制器自己按 32ms 节流；
 *      以前是 `LiquidTabPort.maintain` 里 400ms 一次，抖音每帧的动画写入根本追不上。
 *   2. **清除线** —— 控制器算的是 `clearanceTop = root.height - barHeightPx`，
 *      上游传的是 `glassHostHeightPx` = **玻璃宿主（胶囊）本身的高度**。
 *      0.1.77 我们折算成「窗口底 − 玻璃上沿」，那个数里含着底部留白 + 系统导航栏，
 *      比胶囊高出一大截（日志里 299px 对 208px），控件就被多抬了近百像素。
 *      0.2.1 改回和上游一模一样的语义：直接传胶囊高度。
 *
 * 每一步都打日志：链路有没有跑、算出来的清除线是多少、抛没抛异常，日志里直接能看。
 */
object DouyinBridge {

    /** 控制器自己的节流是 32ms；这里只做一层保护，避免异常时每帧全树扫描。 */
    private const val PUMP_INTERVAL_MS = 32L

    /** 心跳：每 150 次泵（≈5 秒）打一条，确认链路还活着。 */
    private const val HEARTBEAT_EVERY = 150

    private class State {
        var ctrl: DouyinPageController? = null
        var bar: WeakReference<View>? = null
        /** 0.2.7：帧级状态（照 LiquidTab：显隐只看原生行在不在，商城只停视频采样）。 */
        var row: WeakReference<ViewGroup>? = null
        var rowReady: Boolean? = null
        /** 原生行开始「不在」的时刻：短暂不在（换页/翻视频动画）不立刻藏 Dock。 */
        var rowGoneSince: Long = 0L
        var shopActive: Boolean = false
        /** 当前 feed 卡是直播（「直播中/点击进入直播间」在屏）：只有它停采去分层。 */
        var liveActive: Boolean = false
        var lastLiveDetectAt: Long = 0L
        /** 当前是视频流收起页（首页推荐/关注/同城/直播/热点频道）。 */
        var feedPage: Boolean = false
        var feedChannel: String = ""
        var lastFeedDetectAt: Long = 0L
        /** 聊天框/抽屉/菜单/他人主页：Dock 隐藏且控制器不碰布局（不下沉）。 */
        var overlayActive: Boolean = false
        /** 他人主页单独记：Dock 隐藏后底色带还要清（聊天/抽屉不碰布局）。 */
        var otherProfileActive: Boolean = false
        var lastOverlayDetectAt: Long = 0L
        /** 聊天锁存：键盘弹起输入框升过屏下 1/3 线，旧判据会误判退出聊天，
         *  Dock 回来+控制器恢复延伸，聊天布局跳动/下沉（用户：进聊天框怪毛病）。
         *  认到聊天先锁存，判据连续消失 600ms 才释放（返回消息列表晚 0.6 秒）。 */
        var chatLatched: Boolean = false
        var chatGoneSince: Long = 0L
        /** 评论区/长按菜单展开：宿主在动画缩小视频，布局写入全冻结防复利打架。 */
        var layoutFrozen: Boolean = false
        var lastFreezeDetectAt: Long = 0L
        /** 频道页/朋友页（商城/精选/团购/热点/经验/朋友）底色带清除节流与诊断签名。 */
        var lastChannelClearAt: Long = 0L
        var channelClearSig: String = ""
        var shopView: WeakReference<View>? = null
        var pager: WeakReference<View>? = null
        var lastPagerScroll: Int = Int.MIN_VALUE
        var lastFlipAt: Long = 0L
        /** 胶囊（玻璃宿主）本身的高度，px —— 上游 `glassHostHeightPx` 的等价物。 */
        var glassHeightPx: Int = 0
        var fallbackBarH: Int = 0
        var lastPumpAt: Long = 0L
        var pumps: Int = 0
        var lastClearance: Int = -1
        var listener: ViewTreeObserver.OnPreDrawListener? = null
        var watchedRoot: WeakReference<View>? = null
        var exceptionLogged: Boolean = false
    }

    private val states = WeakHashMap<Activity, State>()

    private fun state(act: Activity): State {
        var st = states[act]
        if (st == null) {
            st = State()
            states[act] = st
        }
        return st
    }

    /**
     * Java 侧每轮调用：登记底栏、装上每帧回调、立刻泵一次。
     *
     * @param fallbackBarH 玻璃上沿还不知道时用的兜底高度（调用方传原生底栏的原始高度）
     */
    @JvmStatic
    fun apply(act: Activity?, bar: View?, fallbackBarH: Int) {
        if (act == null || bar == null) return
        val st = state(act)
        st.bar = WeakReference(bar)
        st.fallbackBarH = if (fallbackBarH > 0) fallbackBarH else bar.height
        installPreDraw(act, bar, st)
        pump(act, st, true)
        if (bar is ViewGroup) {
            try {
                // 0.2.2（用户第 3 条：抖音整屏黑、有声音）：
                //
                // 以前这里直接把 `bar`（抖音的 MainBottomTabContainer）交给
                // `suppressNativeBottomChrome`。那个函数是从上游原样搬的，可上游传给它的
                // 是**它自己找出来的五格行**（`root_view`：宽 ≥ 90% 根宽、5 个可点子 View），
                // 上游的祖先链只有两层 chrome。我们传的是外层容器，同一个函数往上走两层，
                // 到达的就已经是「装整个页面」的那一层了 —— 里面高度 ≥ 底栏 80% 的兄弟
                // 正好是整块内容区，`alpha = 0f` 一压，整页就黑：声音照放、界面全黑。
                //
                // 现在按上游一模一样的判据先把五格行找出来，找不到就**一个 alpha 都不碰**。
                val row = findNavigationRow(bar)
                if (row != null) suppressNativeBottomChrome(row, bar)
            } catch (t: Throwable) {
                logOnce(act, st, "Dock:抖音压 chrome 异常 " + t)
            }
        }
    }

    /**
     * 照上游 `DouyinAdapter#findNavigation` 的判据找出真正的那排五格导航。
     *
     * 上游认的是 `resourceEntryName == "root_view"` + 5 个可点子 View + 宽 ≥ 90% 根宽；
     * 抖音换版本偶尔把 id 改掉，所以再加一条纯结构兜底（5 个可点子 View + 宽 ≥ 90% 底栏宽）。
     * 两条都找不到就返回 null —— 宁可不压 chrome，也绝不往页面那一层动 alpha。
     */
    private fun findNavigationRow(bar: ViewGroup): ViewGroup? {
        val root = bar.rootView as? ViewGroup
        val rootWidth = root?.width ?: 0
        var structural: ViewGroup? = null
        var budget = 60
        val queue = ArrayDeque<ViewGroup>()
        queue.add(bar)
        while (queue.isNotEmpty() && budget-- > 0) {
            val g = queue.removeFirst()
            val wide = g.width > 0 && (
                (rootWidth > 0 && g.width >= rootWidth * 0.9f) || g.width >= bar.width * 0.9f
                )
            if (wide && g.childCount == 5 && (0 until 5).all { g.getChildAt(it).isClickable }) {
                if (entryName(g) == "root_view") return g
                if (structural == null) structural = g
            }
            for (i in 0 until g.childCount) {
                val c = g.getChildAt(i)
                if (c is ViewGroup) queue.add(c)
            }
        }
        return structural
    }

    private fun entryName(v: View): String? = try {
        val id = v.id
        if (id == View.NO_ID) null else v.resources.getResourceEntryName(id)
    } catch (t: Throwable) {
        null
    }

    /**
     * `GlassDockController` 每轮把胶囊高度写进来（= 上游的 `glassHostHeightPx`）。
     *
     * 上游那边这个数是 `config.barHeight * density`，也就是玻璃宿主自己的高度；
     * 控制器拿它算 `clearanceTop = root.height - barHeightPx`，即「控件要清到这条线以上」。
     * 我们以前传「窗口底 − 玻璃上沿」，多了底部留白和系统导航栏，抬得过高。
     */
    @JvmStatic
    fun setGlassHeight(act: Activity?, heightPx: Int) {
        if (act == null || heightPx <= 0) return
        state(act).glassHeightPx = heightPx
    }

    /** 宿主窗口每帧画之前泵一次（等价于上游的 `onHostPreDraw`）。 */
    private fun installPreDraw(act: Activity, bar: View, st: State) {
        val root = bar.rootView ?: return
        if (st.listener != null && st.watchedRoot?.get() === root) return
        try {
            st.watchedRoot?.get()?.viewTreeObserver?.removeOnPreDrawListener(st.listener)
        } catch (ignored: Throwable) {
        }
        try {
            val listener = ViewTreeObserver.OnPreDrawListener {
                pump(act, st, false)
                true
            }
            root.viewTreeObserver.addOnPreDrawListener(listener)
            st.listener = listener
            st.watchedRoot = WeakReference(root)
            Glass.logPublic("Dock:抖音控制器已挂上每帧回调")
        } catch (t: Throwable) {
            logOnce(act, st, "Dock:抖音每帧回调挂载失败 " + t)
        }
    }

    private fun pump(act: Activity, st: State, force: Boolean) {
        val bar = st.bar?.get() ?: return
        if (!bar.isAttachedToWindow) return
        val root = bar.rootView as? ViewGroup ?: return
        if (root.width <= 0 || root.height <= 0) return
        val now = SystemClock.uptimeMillis()
        if (!force && now - st.lastPumpAt < PUMP_INTERVAL_MS) return
        st.lastPumpAt = now

        val clearance = clearanceFor(st, bar, root)
        if (clearance != st.lastClearance) {
            st.lastClearance = clearance
            Glass.logPublic(
                "Dock:抖音控制器 清除线=" + clearance + "px 屏高=" + root.height +
                    " 胶囊高=" + st.glassHeightPx + " 底栏高=" + bar.height,
            )
        } else if (st.pumps % HEARTBEAT_EVERY == 0) {
            Glass.logPublic(
                "Dock:抖音控制器 心跳 清除线=" + clearance + "px 胶囊高=" + st.glassHeightPx +
                    " 次=" + st.pumps,
            )
        }
        st.pumps++

        // 帧状态先判：聊天框/抽屉/菜单展开时 Dock 隐藏，控制器整轮不跑，
        // 宿主布局一个像素不动（用户：进聊天框不要下沉）。
        try {
            updateFrameState(act, st, bar, root)
        } catch (t: Throwable) {
            logOnce(act, st, "Dock:抖音帧状态异常 " + t)
        }
        if (st.overlayActive) return
        // 评论区/长按菜单：宿主逐帧动画缩小视频面，我们 32ms 一泵的
        // 延伸写入（height=MATCH_PARENT/bottomMargin=0）把容器顶回满高，
        // 宿主再按当前尺寸继续缩，复利打架画面一直缩到没有（用户实证）。
        // 冻结期间控制器整轮不跑、布局一个像素不动；Dock 不藏、采样照常。
        if (st.layoutFrozen) return
        val ctrl = st.ctrl ?: DouyinPageController(act).also { st.ctrl = it }
        try {
            ctrl.update(bar, clearance)
        } catch (t: Throwable) {
            logOnce(act, st, "Dock:抖音控制器异常 " + t)
        }
    }

    /**
     * 原生五格行此刻能不能当显隐依据：已挂载、尺寸>0、祖先链全 VISIBLE。
     * null = 还没认出行（平台退回轮询判据）。
     */
    @JvmStatic
    fun rowReady(act: Activity?): Boolean? {
        if (act == null) return null
        return states[act]?.rowReady
    }

    /** 商城页是否在前台（原版：商城只停视频采样，不藏 dock）。 */
    @JvmStatic
    fun shopActive(act: Activity?): Boolean {
        if (act == null) return false
        return states[act]?.shopActive == true
    }

    /** 当前卡是直播（用户实证：分层只有直播才有，普通视频采样正常）。 */
    @JvmStatic
    fun liveActive(act: Activity?): Boolean {
        if (act == null) return false
        return states[act]?.liveActive == true
    }

    /** 当前是不是视频流收起页（首页视频频道；朋友格平台按下标认）。 */
    @JvmStatic
    fun feedCollapsePage(act: Activity?): Boolean {
        if (act == null) return false
        val st = states[act] ?: return false
        return st.feedPage && !st.overlayActive
    }

    /** feed 正在翻页/滑动（最近 350ms 内 pager 滚动位置变过）。 */
    @JvmStatic
    fun flipping(act: Activity?): Boolean {
        if (act == null) return false
        val st = states[act] ?: return false
        return SystemClock.uptimeMillis() - st.lastFlipAt < 350L
    }

    private fun updateFrameState(act: Activity, st: State, bar: View, root: ViewGroup) {
        val barGroup = bar as? ViewGroup ?: return
        var row = st.row?.get()
        if (row == null || !row.isAttachedToWindow) {
            row = findNavigationRow(barGroup)
            st.row = row?.let { WeakReference(it) }
        }
        val rawReady: Boolean? = if (row == null) {
            null
        } else {
            row.width > 0 && row.height > 0 && ancestorsVisible(row)
        }
        // 防抖（用户报 Dock 不稳定经常消失）：帧级判据单轮即收，换页/翻视频
        // 那一瞬原生行 visibility/尺寸一抖 Dock 就被藏掉再闪回来。
        // 行回来立刻报 ready；行不在要持续 400ms 才报不在，真进直播间/
        // 二级页只是晚 0.4 秒收，不再闪。
        // 聊天/抽屉/菜单判据节流 200ms；命中立刻报不在（不等 400ms 防抖）。
        val nowFreeze = SystemClock.uptimeMillis()
        if (nowFreeze - st.lastFreezeDetectAt >= 100L) {
            st.lastFreezeDetectAt = nowFreeze
            val frozen = detectLayoutFreeze(root)
            if (frozen != st.layoutFrozen) {
                st.layoutFrozen = frozen
                Glass.logPublic("Dock:抖音评论/长按布局冻结=" + frozen)
            }
        }
        val nowOverlay = SystemClock.uptimeMillis()
        if (nowOverlay - st.lastOverlayDetectAt >= 50L) {
            st.lastOverlayDetectAt = nowOverlay
            val profile = detectOtherProfile(act, root)
            st.otherProfileActive = profile
            val rawChat = detectChat(act, root)
            if (rawChat) {
                if (!st.chatLatched) {
                    // 进聊天先还原此前抬过的控件 margin：输入栏可能已被
                    // 控制器当底部控件抬走，不还原就停在顶部（截图实证）。
                    try { st.ctrl?.releaseAllMarginLifts() } catch (t: Throwable) {}
                }
                st.chatLatched = true
                st.chatGoneSince = 0L
            } else if (st.chatLatched) {
                if (st.chatGoneSince == 0L) st.chatGoneSince = nowOverlay
                if (nowOverlay - st.chatGoneSince >= 600L) {
                    st.chatLatched = false
                    st.chatGoneSince = 0L
                }
            }
            val overlay = st.chatLatched || detectDrawer(root) || profile
            if (overlay != st.overlayActive) {
                st.overlayActive = overlay
                Glass.logPublic("Dock:抖音聊天/抽屉/他人主页=" + overlay + "（Dock隐藏=" + overlay + "）")
            }
        }
        if (!st.overlayActive && row != null) {
            // 每泵复压 chrome：宿主把背景刷回来，下一泵就压回去（原版是每 preDraw）。
            // overlay（聊天/抽屉/主页）时不压：宽兄弟 alpha=0 可能误压聊天输入栏
            // 一类整宽矮层，聊天界面怪毛病的一环。
            suppressNativeBottomChrome(row, bar)
        }
        if (st.overlayActive) {
            // 他人主页有一层底色（用户实证）：Dock 藏了，但页面容器停在
            // 原生底栏上沿、底边留一条底色带，频道页那套清除在 overlay
            // 分支被跳过所以一直残留。他人主页时照跑几何清除（延伸内容
            // 到屏底+清纯底色带）；聊天/抽屉仍不碰布局。
            if (st.otherProfileActive && !st.layoutFrozen) {
                val nowProfile = SystemClock.uptimeMillis()
                if (nowProfile - st.lastChannelClearAt >= 200L) {
                    st.lastChannelClearAt = nowProfile
                    clearChannelBottomBand(st, root, bar)
                }
            }
            st.rowGoneSince = 0L
            st.rowReady = false
        } else if (rawReady == true) {
            // 频道页/朋友页底色带（商城/精选/团购/热点/经验/朋友，用户实证没去除）：
            // 这些频道是首页顶部横滑 pager 的子页，页面容器停在原生底栏
            // 上沿、内容没铺到 Dock 后面，Dock 后只剩页面底色一条带。
            // 消息页那套只清导航行祖先链，够不着频道子页内部。
            // 节流 200ms 几何兜底，聊天/抽屉展开时不跑（不碰布局）。
            val nowChannel = SystemClock.uptimeMillis()
            if (!st.layoutFrozen && nowChannel - st.lastChannelClearAt >= 200L) {
                st.lastChannelClearAt = nowChannel
                clearChannelBottomBand(st, root, bar)
            }
            st.rowGoneSince = 0L
            st.rowReady = true
        } else if (st.rowReady == true) {
            val now = SystemClock.uptimeMillis()
            if (st.rowGoneSince == 0L) st.rowGoneSince = now
            if (now - st.rowGoneSince >= 400L) st.rowReady = rawReady
        } else {
            st.rowReady = rawReady
        }
        st.shopActive = detectShop(st, root)
        // 直播判据节流 200ms 扫一次（文字在卡上，翻页后下一扫即更新；
        // 扫不到/普通视频一律不停采，采样照常）。
        val nowMs = SystemClock.uptimeMillis()
        if (nowMs - st.lastLiveDetectAt >= 200L) {
            st.lastLiveDetectAt = nowMs
            val live = detectLive(root)
            if (live != st.liveActive) {
                st.liveActive = live
                Glass.logPublic("Dock:抖音直播卡=" + live + "（停采=" + live + "）")
            }
        }
        // 视频流频道判据节流 200ms：顶部选中频道在视频集合里才收起。
        val nowFeed = SystemClock.uptimeMillis()
        if (nowFeed - st.lastFeedDetectAt >= 200L) {
            st.lastFeedDetectAt = nowFeed
            val channel = detectTopChannel(root)
            val feed = channel in FEED_CHANNELS
            if (feed != st.feedPage || channel != st.feedChannel) {
                st.feedPage = feed
                st.feedChannel = channel
                Glass.logPublic("Dock:抖音视频流频道=" + channel + "（收起=" + feed + "）")
            }
        }
        detectFlip(st, root)
    }

    private fun ancestorsVisible(v: View): Boolean {
        var cur: View? = v
        var hops = 0
        while (cur != null && hops++ < 16) {
            if (cur.visibility != View.VISIBLE) return false
            cur = cur.parent as? View
        }
        return true
    }

    /**
     * 商城识别（照控制器里的判据）：id 名 `pmr` 的层可见、宽 ≥ 85% 根宽、横向在屏内。
     * id 对不上新版时退回文字判据：选中频道文字含「商城」。
     */
    private fun detectShop(st: State, root: ViewGroup): Boolean {
        var pmr = st.shopView?.get()
        if (pmr == null || !pmr.isAttachedToWindow) {
            pmr = findByEntryName(root, "pmr", 1400)
            st.shopView = pmr?.let { WeakReference(it) }
        }
        if (pmr != null && pmr.isShown && pmr.width >= root.width * 0.85f) {
            val loc = IntArray(2)
            pmr.getLocationInWindow(loc)
            if (loc[0] < root.width && loc[0] + pmr.width > 0) return true
        }
        return false
    }

    /** 首页顶部视频流频道（用户定）：上滑收起成圆；商城/精选/团购/经验不在内。 */
    private val FEED_CHANNELS = setOf("推荐", "关注", "同城", "直播", "热点")

    /** 顶部频道栏全部频道名（认选中用，含不收起的频道）。 */
    private val TOP_CHANNELS = FEED_CHANNELS + setOf("商城", "精选", "团购", "经验")

    /**
     * 认顶部频道栏当前选中频道：屏上部 16% 内文字精确等于频道名的
     * TextView 里，按选中标记/粗体/字号/亮度打分取最高——抖音选中
     * 频道白字粗体略大，未选中灰字。认不到返回空串（不收起）。
     */
    private fun detectTopChannel(root: ViewGroup): String {
        var budget = 1400
        val queue = ArrayDeque<View>()
        queue.add(root)
        val loc = IntArray(2)
        var best = ""
        var bestScore = -1f
        while (queue.isNotEmpty() && budget-- > 0) {
            val v = queue.removeFirst()
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) queue.add(v.getChildAt(i))
            }
            if (v !is TextView || !v.isShown) continue
            val t = v.text?.toString()?.trim() ?: continue
            if (t !in TOP_CHANNELS) continue
            v.getLocationInWindow(loc)
            if (loc[1] < 0 || loc[1] > root.height * 0.16f) continue
            if (loc[0] + v.width <= 0 || loc[0] >= root.width) continue
            val c = v.currentTextColor
            val bright = ((c shr 16 and 0xFF) + (c shr 8 and 0xFF) + (c and 0xFF)) / 3f
            var score = v.textSize + bright * 0.2f
            if (v.isSelected) score += 1000f
            if (v.typeface?.isBold == true) score += 30f
            if (score > bestScore) {
                bestScore = score
                best = t
            }
        }
        return best
    }

    /**
     * 直播卡识别：可见 TextView 文字「直播中」或含「点击进入直播间」，
     * 且横向在屏内、纵向在屏下 2/3（卡面信息区，排除顶部频道栏的「直播」字样）。
     */
    private fun detectLive(root: ViewGroup): Boolean {
        var budget = 1400
        val queue = ArrayDeque<View>()
        queue.add(root)
        val loc = IntArray(2)
        while (queue.isNotEmpty() && budget-- > 0) {
            val v = queue.removeFirst()
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) queue.add(v.getChildAt(i))
            }
            if (v !is TextView || !v.isShown) continue
            val t = v.text?.toString()?.trim() ?: continue
            if (t != "直播中" && !t.contains("点击进入直播间")) continue
            v.getLocationInWindow(loc)
            if (loc[0] + v.width <= 0 || loc[0] >= root.width) continue
            if (loc[1] < root.height / 3 || loc[1] >= root.height) continue
            return true
        }
        return false
    }

    private fun findByEntryName(root: ViewGroup, name: String, budget: Int): View? {
        var left = budget
        val queue = ArrayDeque<View>()
        queue.add(root)
        while (queue.isNotEmpty() && left-- > 0) {
            val v = queue.removeFirst()
            if (entryName(v) == name) return v
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) queue.add(v.getChildAt(i))
            }
        }
        return null
    }

    /** 翻页检测：整屏竖滑 pager 的 scrollY / 当前页变化即记一次翻动。 */
    private fun detectFlip(st: State, root: ViewGroup) {
        var pager = st.pager?.get()
        if (pager == null || !pager.isAttachedToWindow) {
            pager = findFeedPager(root)
            st.pager = pager?.let { WeakReference(it) }
            st.lastPagerScroll = Int.MIN_VALUE
        }
        if (pager == null) return
        val pos = pagerScrollPos(pager)
        if (pos == Int.MIN_VALUE) return
        if (st.lastPagerScroll != Int.MIN_VALUE && pos != st.lastPagerScroll) {
            st.lastFlipAt = SystemClock.uptimeMillis()
        }
        st.lastPagerScroll = pos
    }

    private fun findFeedPager(root: ViewGroup): View? {
        var budget = 900
        val queue = ArrayDeque<View>()
        queue.add(root)
        var best: View? = null
        var bestArea = 0
        while (queue.isNotEmpty() && budget-- > 0) {
            val v = queue.removeFirst()
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) queue.add(v.getChildAt(i))
            }
            if (!v.isShown) continue
            val n = v.javaClass.name
            if (!n.contains("Pager") && !n.contains("Recycler")) continue
            if (v.width < root.width * 0.9f || v.height < root.height * 0.7f) continue
            val area = v.width * v.height
            if (area > bestArea) {
                bestArea = area
                best = v
            }
        }
        return best
    }

    private fun pagerScrollPos(pager: View): Int {
        // ViewPager2 / RecyclerView：用 computeVerticalScrollOffset；老 ViewPager 用 scrollY。
        return try {
            val m = pager.javaClass.getMethod("computeVerticalScrollOffset")
            (m.invoke(pager) as? Int) ?: pager.scrollY
        } catch (t: Throwable) {
            pager.scrollY
        }
    }

    /**
     * 控制器要的「底栏占位高度」：和上游同一口径 —— 玻璃宿主（胶囊）自己的高度。
     *
     * 兜底顺序：胶囊高度 → 原生底栏高度 → 56dp。
     * 只有胶囊还没量出来（<=0 或大到不像话）才退回后面两个，读数正常时一律用胶囊高度。
     */
    private fun clearanceFor(st: State, bar: View, root: ViewGroup): Int {
        val pill = st.glassHeightPx
        if (pill in 1..(root.height / 2)) return pill
        if (st.fallbackBarH > 0) return st.fallbackBarH
        val density = try {
            bar.resources.displayMetrics.density
        } catch (t: Throwable) {
            3f
        }
        return (56f * density).roundToInt().coerceAtLeast(1)
    }

    private fun logOnce(act: Activity, st: State, message: String) {
        if (st.exceptionLogged) return
        st.exceptionLogged = true
        try {
            Glass.warnOncePublic("douyin-ctrl", message)
        } catch (ignored: Throwable) {
        }
    }

    /**
     * 照 LiquidTab `DouyinAdapter.suppressNativeBottomChrome` 原样搬过来：
     * 保留原生点击控制器，只把它那层整宽 chrome 的像素压掉。
     */
    private fun suppressNativeBottomChrome(navigation: ViewGroup, bar: View? = null) {
        navigation.background = null
        val navH = navigation.height.coerceAtLeast(1)
        // 「页面级」的层一律不碰（0.2.2）：哪怕上层容器结构跟上游不一样、
        // 祖先链里混进了整块内容区，也不许把它压成透明 —— 那一下就是整屏黑（有声音）。
        // 底栏的 chrome 最多也就几倍底栏高，超过 4 倍的一定是页面。
        val pageSized = { v: View -> v.height > navH * 4 }
        val rowShell = navigation.parent as? ViewGroup ?: return
        rowShell.background = null
        for (index in 0 until rowShell.childCount) {
            val child = rowShell.getChildAt(index)
            if (child !== navigation && child.width >= navigation.width * 0.8f &&
                !pageSized(child)
            ) child.alpha = 0f
        }
        val chrome = rowShell.parent as? ViewGroup ?: return
        chrome.background = null
        for (index in 0 until chrome.childCount) {
            val child = chrome.getChildAt(index)
            if (child !== rowShell && child.width >= navigation.width * 0.8f &&
                child.height >= navigation.height * 0.8f && !pageSized(child)
            ) child.alpha = 0f
        }
        // 消息页底色带没去除（用户实证）：底栏容器本身及更上层祖先的背景
        // 旧法只清到 chrome.parent，容器那条黑带还在 Dock 后面。
        // 沿祖先链往上清：只清「底栏量级」高度（≤4 倍行高）的层背景，
        // 页面级层一个不碰；宽兄弟仍按旧判据 alpha=0（非页面级才压）。
        var anc: View? = chrome.parent as? View
        var hops = 0
        while (anc != null && hops++ < 8) {
            if (!pageSized(anc)) anc.background = null
            val parent = anc.parent as? ViewGroup ?: break
            if (!pageSized(parent)) {
                for (index in 0 until parent.childCount) {
                    val child = parent.getChildAt(index)
                    if (child !== anc && child.width >= navigation.width * 0.8f &&
                        child.height >= navigation.height * 0.8f && !pageSized(child)
                    ) child.alpha = 0f
                }
            }
            anc = parent
        }
        if (bar != null && !pageSized(bar)) bar.background = null
    }

    /**
     * 放开底部裁剪，番茄同法收窄（商城/团购内容透到顶栏，用户实证）：
     * 容器 paddingTop 是宿主 insets 链给顶栏/状态栏留的，无条件
     * clipToPadding=false 会让滚动内容穿过顶栏一路画到状态栏。
     * 顶上有 padding 就保留裁剪、改清 paddingBottom 开底边（底边照样
     * 铺进 Dock 后面，顶栏裁剪不动）；顶上没 padding 才关 clip 保末项留白。
     * 抖音从没替换宿主的 insets 监听，顶栏 padding 本身没丢，丢的只是裁剪。
     */
    private fun releaseBottomClip(v: ViewGroup): Boolean {
        if (v.paddingTop > 0) {
            var changed = false
            if (!v.clipToPadding) {
                v.clipToPadding = true
                changed = true
            }
            if (v.paddingBottom != 0) {
                v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, 0)
                changed = true
            }
            return changed
        }
        if (v.clipToPadding) {
            v.clipToPadding = false
            return true
        }
        return false
    }

    /**
     * 频道页/朋友页底色带清除（商城/精选/团购/热点/经验/朋友）：几何兜底，不认 id。
     *
     * 0.2.28 真机热点/精选/团购/朋友仍有底色，旧判据没命中，扩大：
     * 1. 整宽页面容器（宽 ≥80% 屏、高 ≥35% 屏）底边停在 Dock 带上方
     *    （距屏底 12~220dp）：延伸到底（bottomMargin 清零、MATCH_PARENT、
     *    父层 paddingBottom 清零 + 关 clip，容器自身只关 clip 保末项留白）。
     * 2. 容器已贴屏底但 paddingBottom 把内容裁在 Dock 上方：关掉自身与
     *    父层 clipToPadding，内容画进 Dock 后面（底色带就是这块裁切区）。
     * 3. 贴屏底整宽底带（高 12~160dp、底边距屏底 -16~24dp、有背景）：
     *    背景清掉；只有「可点+有文字」的真底栏（商城购买栏）不动。
     *
     * 扫描改深搜 + 横向屏外剪枝（pager 邻页不入栈），预算 9000：
     * 旧 BFS 1600 在抖音大树里常耗尽在到达频道容器之前。
     * 坐标统一到 root 窗口系（root 定位偏移计入），gap 不再算偏。
     * 防误伤：含导航行/底栏的容器不碰；近失候选进诊断日志。
     */
    private fun clearChannelBottomBand(st: State, root: ViewGroup, bar: View) {
        val density = try {
            root.resources.displayMetrics.density
        } catch (t: Throwable) {
            3f
        }
        val row = st.row?.get()
        var budget = 9000
        var expanded = 0
        var cleared = 0
        val names = StringBuilder()
        var nearMiss = ""
        val rootLoc = IntArray(2)
        root.getLocationInWindow(rootLoc)
        val rootBottom = rootLoc[1] + root.height
        val stack = ArrayDeque<View>()
        stack.add(root)
        val loc = IntArray(2)
        while (stack.isNotEmpty() && budget-- > 0) {
            val v = stack.removeLast()
            v.getLocationInWindow(loc)
            // 横向完全屏外（pager 邻页）整枝剪掉，预算留给在屏页。
            if (v !== root && (loc[0] + v.width <= 0 || loc[0] >= root.width)) continue
            if (v is ViewGroup) {
                for (i in v.childCount - 1 downTo 0) stack.add(v.getChildAt(i))
            }
            if (v === root || v === bar || v === row || !v.isShown) continue
            if (v.width < root.width * 0.8f) continue
            if (loc[0] + v.width <= root.width / 2 || loc[0] >= root.width / 2) continue
            val bottom = loc[1] + v.height
            val gapBelow = rootBottom - bottom
            val tall = v.height >= root.height * 0.35f
            if (tall && gapBelow >= (12f * density).toInt() &&
                gapBelow <= (220f * density).toInt()
            ) {
                if (row != null && containsView(v, row)) continue
                if (containsView(v, bar)) continue
                // 含视频面的容器不延伸：评论/长按时宿主动画缩小视频，
                // 把它顶回 MATCH_PARENT 会和宿主复利打架缩到没有。
                if (containsVideoSurface(v)) continue
                var changed = false
                val parent = v.parent as? ViewGroup
                if (parent != null && parent !== root) {
                    if (parent.paddingBottom != 0) {
                        parent.setPadding(
                            parent.paddingLeft, parent.paddingTop,
                            parent.paddingRight, 0,
                        )
                        changed = true
                    }
                    if (releaseBottomClip(parent)) changed = true
                }
                if (v is ViewGroup && releaseBottomClip(v)) {
                    changed = true
                }
                val params = v.layoutParams as? ViewGroup.MarginLayoutParams
                if (params != null &&
                    (params.bottomMargin != 0 ||
                        params.height != ViewGroup.LayoutParams.MATCH_PARENT)
                ) {
                    params.bottomMargin = 0
                    params.height = ViewGroup.LayoutParams.MATCH_PARENT
                    v.layoutParams = params
                    changed = true
                }
                if (changed) {
                    v.requestLayout()
                    expanded++
                    if (names.length < 120) {
                        names.append(v.javaClass.simpleName).append(' ')
                    }
                } else if (nearMiss.isEmpty()) {
                    nearMiss = v.javaClass.simpleName + " gap=" + gapBelow +
                        " h=" + v.height + " padB=" + v.paddingBottom
                }
            } else if (tall && gapBelow in -(16f * density).toInt()..(12f * density).toInt() &&
                v is ViewGroup
            ) {
                // 已贴屏底但 padding 裁切：关 clip 让内容进 Dock 后面。
                if (row != null && containsView(v, row)) continue
                if (containsView(v, bar)) continue
                var changed = false
                if (v.paddingBottom >= (16f * density).toInt() &&
                    releaseBottomClip(v)
                ) {
                    changed = true
                }
                val parent = v.parent as? ViewGroup
                if (parent != null && parent !== root &&
                    parent.paddingBottom >= (16f * density).toInt() &&
                    releaseBottomClip(parent)
                ) {
                    changed = true
                }
                if (changed) {
                    expanded++
                    if (names.length < 120) {
                        names.append(v.javaClass.simpleName).append("(clip) ")
                    }
                }
            } else if (v.height >= (12f * density).toInt() &&
                v.height <= (160f * density).toInt() &&
                gapBelow in -(16f * density).toInt()..(24f * density).toInt() &&
                v.background != null
            ) {
                if (row != null && (containsView(v, row) || containsView(row, v))) continue
                if (containsView(v, bar)) continue
                // 可点+有文字的真底栏（商城购买栏）不动；纯底色带清背景。
                if (hasInteractiveContent(v)) {
                    if (nearMiss.isEmpty()) {
                        nearMiss = v.javaClass.simpleName + " bandGap=" + gapBelow +
                            " h=" + v.height + " interactive"
                    }
                    continue
                }
                v.background = null
                cleared++
                if (names.length < 120) {
                    names.append(v.javaClass.simpleName).append(' ')
                }
            } else if (tall && nearMiss.isEmpty() &&
                gapBelow in -(16f * density).toInt()..(300f * density).toInt()
            ) {
                nearMiss = v.javaClass.simpleName + " gap=" + gapBelow +
                    " h=" + v.height + " w=" + v.width + " padB=" + v.paddingBottom +
                    " bg=" + (v.background != null)
            }
        }
        val sig = expanded.toString() + "/" + cleared + " " + names + "|" + nearMiss
        if (sig != st.channelClearSig) {
            st.channelClearSig = sig
            Glass.logPublic(
                "Dock:抖音频道底色带 延伸=" + expanded + " 清带=" + cleared +
                    " 类=" + names + " 近失=" + nearMiss,
            )
        }
    }

    /** 真底栏判据：可点且有文字（如商城购买栏）；只有其一按纯底色带清背景。 */
    private fun hasInteractiveContent(v: View): Boolean {
        var budget = 120
        var clickable = false
        var text = false
        val queue = ArrayDeque<View>()
        queue.add(v)
        while (queue.isNotEmpty() && budget-- > 0) {
            val cur = queue.removeFirst()
            if (cur.isClickable) clickable = true
            if (cur is TextView && !cur.text.isNullOrEmpty()) text = true
            if (clickable && text) return true
            if (cur is ViewGroup) {
                for (i in 0 until cur.childCount) queue.add(cur.getChildAt(i))
            }
        }
        return false
    }

    private fun containsView(parent: View, child: View): Boolean {
        var cur: View? = child
        var hops = 0
        while (cur != null && hops++ < 24) {
            if (cur === parent) return true
            cur = cur.parent as? View
        }
        return false
    }


    /** 子树里有没有视频面（SurfaceView/TextureView），预算封顶。 */
    private fun containsVideoSurface(root: View): Boolean {
        var budget = 600
        val queue = ArrayDeque<View>()
        queue.add(root)
        while (queue.isNotEmpty() && budget-- > 0) {
            val v = queue.removeFirst()
            if (v is android.view.SurfaceView || v is android.view.TextureView) return true
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) queue.add(v.getChildAt(i))
            }
        }
        return false
    }

    /**
     * 评论区/长按菜单识别：两者展开时宿主都逐帧动画缩小视频面，
     * 我们的布局延伸写入必须冻结（见 pump 处注释），否则画面
     * 一直缩放到没有（用户实证：长按、点开评论区都这样）。
     * 评论区认 Comment 类名整宽面板或评论输入提示文字；
     * 长按菜单认「不感兴趣」与举报/收藏/倍速同现。
     */
    private fun detectLayoutFreeze(root: ViewGroup): Boolean {
        var budget = 4000
        val queue = ArrayDeque<View>()
        queue.add(root)
        var notInterested = false
        var menuPeer = false
        while (queue.isNotEmpty() && budget-- > 0) {
            val v = queue.removeFirst()
            if (v.visibility != View.VISIBLE) continue
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) queue.add(v.getChildAt(i))
                val n = v.javaClass.simpleName
                if (n.contains("Comment") && v.isShown &&
                    v.width >= root.width * 0.85f &&
                    v.height >= root.height * 0.2f
                ) return true
                if (n.contains("LongPress")) return true
            }
            if (v is TextView && v.isShown) {
                val t = v.text?.toString()?.trim() ?: continue
                if (t.startsWith("说点什么") || t.contains("留下你的精彩评论") ||
                    t.contains("善语结善缘")
                ) return true
                if (t == "不感兴趣") notInterested = true
                if (t == "举报" || t == "倍速播放" || t == "清屏播放") menuPeer = true
            }
            if (v is EditText && v.isShown) {
                val hint = v.hint?.toString() ?: ""
                if (hint.startsWith("说点什么") || hint.contains("精彩评论")) return true
            }
        }
        return notInterested && menuPeer
    }

    /**
     * 聊天框识别：Activity 类名带 Chat/Conversation，或屏下 1/3 有可见
     * 输入框且 hint/文字含「发送/消息」（消息列表页搜索框在顶部，不误认；
     * 评论输入框同理要藏 Dock，符合预期）。
     */
    private fun detectChat(act: Activity, root: ViewGroup): Boolean {
        val name = act.javaClass.name
        if (name.contains("Chat") || name.contains("Conversation")) return true
        // 深搜+剪不可见子树，预算 6000：旧 BFS 1400 把不可见子树也入队，
        // 抖音大树里常耗尽在到达输入框之前，聊天没认到、Dock 不藏、
        // 控制器继续延伸聊天容器（下沉/跳动）。
        // 位置线放宽到屏下 65%：键盘弹起输入框升到屏中下部，旧 2/3 线
        // 会误判退出聊天（锁存再兜一层）；顶部搜索框仍在 35% 线之上不误认。
        // 坐标统一 root 窗口系。
        var budget = 6000
        val stack = ArrayDeque<View>()
        stack.add(root)
        val loc = IntArray(2)
        val rootLoc = IntArray(2)
        root.getLocationInWindow(rootLoc)
        while (stack.isNotEmpty() && budget-- > 0) {
            val v = stack.removeLast()
            if (v.visibility != View.VISIBLE) continue
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) stack.add(v.getChildAt(i))
            }
            if (!v.isShown) continue
            // 输入栏可能是自绘 TextView 不是 EditText，且已被抬到顶部时
            // 位置判据恒失效（截图：输入框跑到顶部、Dock 还在）。
            // 「发消息/按住说话」提示文字不限位置直接认聊天。
            if (v is TextView) {
                val t = v.text?.toString()?.trim() ?: ""
                if (t.startsWith("发消息") || t.contains("按住说话")) return true
            }
            if (v !is EditText) continue
            if (v.width < root.width * 0.3f) continue
            val hint = (v.hint?.toString() ?: "") + (v.contentDescription?.toString() ?: "")
            if (hint.contains("发消息") || hint.contains("按住说话")) return true
            v.getLocationInWindow(loc)
            val relY = loc[1] - rootLoc[1]
            if (relY < root.height * 0.35f || relY >= root.height) continue
            if (hint.contains("发送") || hint.contains("消息") || hint.isEmpty()) return true
        }
        return false
    }

    /**
     * 抽屉/菜单识别（首页左上角、消息左上角、我右上角展开）：root 近层
     * 子 View 里贴左或贴右、宽 30%~92% 屏、高 >50% 屏的可见面板。
     * 整宽的 feed/控件层（≥92%）不认；底栏量级的层不认。
     * 消息页抽屉比首页窄、内容常是 Recycler、层级更深，旧判据
     * （宽≥40%、排除 Recycler、深度 2）漏认，故放宽：贴边+非整宽
     * 本身已排除 feed 的整宽 Recycler/Pager。
     */
    private fun detectDrawer(root: ViewGroup): Boolean {
        val loc = IntArray(2)
        fun scan(group: ViewGroup, depth: Int): Boolean {
            for (i in 0 until group.childCount) {
                val v = group.getChildAt(i)
                if (!v.isShown || v.width <= 0) continue
                val wRatio = v.width.toFloat() / root.width
                if (v.height > root.height * 0.5f && wRatio in 0.3f..0.92f) {
                    v.getLocationInWindow(loc)
                    val leftAnchored = loc[0] <= root.width * 0.02f
                    val rightAnchored = loc[0] + v.width >= root.width * 0.98f
                    val n = v.javaClass.name
                    if ((leftAnchored || rightAnchored) && !n.contains("Pager")) return true
                }
                if (depth < 3 && v is ViewGroup && v.height > root.height * 0.5f) {
                    if (scan(v, depth + 1)) return true
                }
            }
            return false
        }
        return scan(root, 0)
    }

    /**
     * 他人主页识别（用户：进别人主页 Dock 收起来）：资料统计「获赞」+
     * 「粉丝」双现，再加关注钮（「+ 关注」/已关注/互相关注/回关）、
     * 「私信」、「作品」页签、「抖音号」任一，在屏上 2/3 同现即认。
     * 不再要求「私信」：0.2.28 真机截图他人主页只有纸飞机图标、无私信
     * 文字，旧三件套恒差一件，Dock+底色一直都在。自己「我」页统计/
     * 作品/抖音号俱全，靠「编辑资料」一票否决——所以不能凑齐就提前
     * 返回，必须扫完预算确认无「编辑资料」再认（它与统计同在主页头
     * 部，BFS 浅层可达）；feed 作者行只有单个关注、无双统计，不误认；
     * 朋友/搜索列表至多有粉丝、无获赞，不误认。Activity 类名带
     * Profile 直接认（自己主页走底栏格、不开新 Activity）。
     */
    private fun detectOtherProfile(act: Activity, root: ViewGroup): Boolean {
        val name = act.javaClass.name
        if (name.contains("Profile") && !name.contains("Main")) return true
        var budget = 4000
        val queue = ArrayDeque<View>()
        queue.add(root)
        val loc = IntArray(2)
        var likes = false
        var fans = false
        var follow = false
        var extra = false
        while (queue.isNotEmpty() && budget-- > 0) {
            val v = queue.removeFirst()
            if (v.visibility != View.VISIBLE) continue
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) queue.add(v.getChildAt(i))
            }
            if (v !is TextView || !v.isShown) continue
            val t = v.text?.toString()?.trim() ?: continue
            val candidate = t == "编辑资料" || t == "获赞" || t == "粉丝" ||
                t == "私信" || t.startsWith("作品") || t.startsWith("抖音号") ||
                (t.contains("关注") && t.length <= 7)
            if (!candidate) continue
            v.getLocationInWindow(loc)
            if (loc[0] + v.width <= 0 || loc[0] >= root.width) continue
            if (loc[1] < 0 || loc[1] >= root.height * 2 / 3) continue
            when {
                t == "编辑资料" -> return false
                t == "获赞" -> likes = true
                t == "粉丝" -> fans = true
                t == "私信" || t.startsWith("作品") || t.startsWith("抖音号") ->
                    extra = true
                t.contains("关注") -> follow = true
            }
        }
        return likes && fans && (follow || extra)
    }
}
