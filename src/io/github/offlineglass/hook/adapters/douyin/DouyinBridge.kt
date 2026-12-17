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
import java.util.Collections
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
        /** 竖条视频频道锁存：频道读空时保持上次确证状态防竖条闪没。 */
        var railVideoLatched: Boolean = false
        /** 顶部频道连续读空的起始时刻：朋友格没有顶部频道栏，频道恒读空，
         *  格下标又读不到（原生行子格不设 isSelected，恒 -1），旧锁存
         *  从非视频频道切到朋友后永远 false，竖条再也不出（用户实证）。
         *  读空持续够久就放行、靠竖条几何扫描自己认控件列。 */
        var channelEmptySince: Long = 0L
        var railAllowedSig: String = ""
        var insetsHooked: Boolean = false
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
        /** 冻结锁存：判据偶发漏扫（预算/面板在别的窗口）时不立刻解冻，
         *  否则控制器在宿主缩小动画中途恢复写入、继续复利缩放。 */
        var freezeHoldUntil: Long = 0L
        /** 频道页/朋友页（商城/精选/团购/热点/经验/朋友）底色带清除节流与诊断签名。 */
        var lastChannelClearAt: Long = 0L
        var channelClearSig: String = ""
        /** 已认到的底色带/底栏包装层：宿主切频道会把背景写回来，
         *  每泵（preDraw 32ms）只摘已登记层的背景/前景，不等 200ms 全扫。 */
        val bandLayers: MutableSet<View> =
            Collections.newSetFromMap(WeakHashMap<View, Boolean>())
        /** 我们延伸过的容器原参数（height/bottomMargin/我们写的值）：进视频流页还原，
         *  不让 MATCH_PARENT 写死在翻页 pager 的页面容器上把画面顶没。 */
        val extendedOriginals: MutableMap<View, IntArray> = WeakHashMap()
        /** 他人主页显式高度延伸时放开的祖先 clipChildren 原值，离开主页还原。 */
        val clipOriginals: MutableMap<ViewGroup, Boolean> = WeakHashMap()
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
        installZeroNavInsets(act, st)
        pump(act, st, true)
        if (bar is ViewGroup && !st.layoutFrozen && !st.overlayActive) {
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
     * insets 归零（LiquidTab 路子，用户 2026-12-17 定）：只把
     * navigationBars 的 bottom 归零，状态栏/刘海/输入法不动。宿主算
     * 内容高度时不再减导航栏那一条，视频/内容自己铺到物理屏底，
     * Dock 后透真画面，不靠延伸容器顶画面（顶容器是画面消失/放大
     * 的一环）。每 Activity 只装一次；换监听器会顶掉宿主自己的
     * OnApplyWindowInsetsListener，真机若状态栏/键盘布局异常就是它。
     */
    private fun installZeroNavInsets(act: Activity, st: State) {
        if (st.insetsHooked) return
        val content = try {
            act.findViewById<View>(android.R.id.content)
        } catch (t: Throwable) {
            null
        } ?: return
        try {
            content.setOnApplyWindowInsetsListener(
                object : View.OnApplyWindowInsetsListener {
                    override fun onApplyWindowInsets(
                        v: View,
                        insets: android.view.WindowInsets,
                    ): android.view.WindowInsets {
                        try {
                            if (android.os.Build.VERSION.SDK_INT >= 30) {
                                val nav =
                                    android.view.WindowInsets.Type.navigationBars()
                                val cur = insets.getInsets(nav)
                                val zero = android.graphics.Insets.of(
                                    cur.left, cur.top, cur.right, 0,
                                )
                                return android.view.WindowInsets.Builder(insets)
                                    .setInsets(nav, zero)
                                    .setInsetsIgnoringVisibility(nav, zero)
                                    .build()
                            }
                        } catch (ignored: Throwable) {
                        }
                        return insets
                    }
                },
            )
            content.requestApplyInsets()
            st.insetsHooked = true
            Glass.logPublic("Dock:抖音insets导航栏底归零已装")
        } catch (t: Throwable) {
            logOnce(act, st, "Dock:抖音insets归零装载失败 " + t)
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
        // 翻页中（Dock 收起同一时刻）不写宿主布局：控制器延伸/margin
        // 写入与宿主翻页动画打架，日志 21:45:57 收起后频道延伸一趟
        // 扩 81 处、紧接着视频层消失只剩纯色。停稳 400ms 后恢复，
        // 控件抬高/底色清除晚半拍无感，画面先保住。
        if (SystemClock.uptimeMillis() - st.lastFlipAt < 400L) return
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

    /**
     * 竖玻璃条只在视频频道（用户 2026-12-17：商城/团购/精选等非视频不要）：
     * 首页视频频道（推荐/关注/同城/直播/热点）+ 朋友格放行；非视频频道、
     * 商城层、消息/我格、聊天/抽屉/主页 overlay 一律不认竖条。频道读空
     * （日志频繁出现）时锁存上次确证状态，防推荐页竖条闪没；确证切到
     * 非视频立刻关。
     */
    @JvmStatic
    fun sideRailAllowed(act: Activity?): Boolean {
        if (act == null) return false
        val st = states[act] ?: return false
        if (st.overlayActive) {
            st.railVideoLatched = false
            return false
        }
        val tab = selectedTabIndex(st.row?.get())
        val emptyLong = st.feedChannel.isEmpty() && st.channelEmptySince > 0L &&
            SystemClock.uptimeMillis() - st.channelEmptySince >= 600L
        when {
            // 朋友格优先于残留的首页频道读数：切格后首页频道栏已离屏，
            // feedChannel 可能是切走前的商城/精选，不能拿它挡朋友竖条。
            tab == 1 -> st.railVideoLatched = true
            tab >= 2 -> st.railVideoLatched = false
            st.shopActive || st.feedChannel in NON_FEED_CHANNELS ->
                st.railVideoLatched = false
            st.feedChannel in FEED_CHANNELS -> st.railVideoLatched = true
            // 频道持续读空（朋友格无顶部频道栏、格下标恒读不到）：
            // 放行让几何扫描认控件列，消息/我没有数字列扫不到自然不画；
            // 短暂读空（切频道动画）仍保持锁存防闪。
            emptyLong -> st.railVideoLatched = true
        }
        val sig = st.railVideoLatched.toString() + "|" + st.feedChannel +
            "|" + tab + "|" + st.shopActive
        if (sig != st.railAllowedSig) {
            st.railAllowedSig = sig
            Glass.logPublic(
                "Dock:抖音竖条门控 放行=" + st.railVideoLatched +
                    " 频道=" + st.feedChannel + " 格=" + tab +
                    " 商城层=" + st.shopActive,
            )
        }
        return st.railVideoLatched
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
            if (detectLayoutFreeze(root)) st.freezeHoldUntil = nowFreeze + 600L
            val frozen = nowFreeze < st.freezeHoldUntil
            if (frozen != st.layoutFrozen) {
                st.layoutFrozen = frozen
                Glass.logPublic("Dock:抖音评论/长按布局冻结=" + frozen)
            }
        }
        // margin 守卫是 requestLayout 钩子，泵冻结拦不住它：冻结/overlay
        // 期间一并挂起，宿主改 margin 时不许它写回旧抬高量。
        DouyinControlMarginGuard.suspended = st.layoutFrozen || st.overlayActive ||
            SystemClock.uptimeMillis() - st.lastFlipAt < 400L
        DouyinControlPaddingGuard.suspended = DouyinControlMarginGuard.suspended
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
            val drawer = detectDrawer(root)
            val overlay = st.chatLatched || drawer || profile
            if (overlay != st.overlayActive) {
                st.overlayActive = overlay
                val reason = when {
                    !overlay -> "无"
                    st.chatLatched -> "聊天"
                    drawer -> "抽屉"
                    else -> "他人主页"
                }
                Glass.logPublic(
                    "Dock:抖音聊天/抽屉/他人主页=" + overlay +
                        "（Dock隐藏=" + overlay + " 原因=" + reason + "）",
                )
            }
        }
        // 离开他人主页：显式高度延伸与放开的祖先裁剪都还原，别把
        // 原生底栏顶出屏外带回视频页（MATCH_PARENT 延伸照旧进视频页还原）。
        if (!st.otherProfileActive) {
            if (st.clipOriginals.isNotEmpty()) {
                for ((ancestor, clip) in st.clipOriginals) {
                    if (ancestor.isAttachedToWindow) ancestor.clipChildren = clip
                }
                st.clipOriginals.clear()
            }
            val explicitIt = st.extendedOriginals.entries.iterator()
            while (explicitIt.hasNext()) {
                val (view, orig) = explicitIt.next()
                if (orig.size <= 2 || orig[2] <= 0) continue
                val lp = view.layoutParams as? ViewGroup.MarginLayoutParams
                if (lp != null && view.isAttachedToWindow &&
                    lp.height == orig[2] && lp.bottomMargin == 0
                ) {
                    lp.height = orig[0]
                    lp.bottomMargin = orig[1]
                    view.layoutParams = lp
                    view.requestLayout()
                }
                explicitIt.remove()
            }
        }
        // 已登记底色带层每泵复摘背景/前景（只摘 drawable，不碰 alpha/子 View，
        // overlay 时也安全）：宿主写回的底色画出来之前就没了。
        if (st.bandLayers.isNotEmpty()) {
            for (layer in st.bandLayers) {
                if (layer.isAttachedToWindow) {
                    if (layer.background != null) layer.background = null
                    if (layer.foreground != null) layer.foreground = null
                }
            }
        }
        if (!st.overlayActive && !st.layoutFrozen && row != null) {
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
            if (st.otherProfileActive && !st.layoutFrozen &&
                    SystemClock.uptimeMillis() - st.lastFlipAt >= 400L) {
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
            if (!st.layoutFrozen && nowChannel - st.lastChannelClearAt >= 200L &&
                    SystemClock.uptimeMillis() - st.lastFlipAt >= 400L) {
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
            if (channel.isEmpty()) {
                if (st.channelEmptySince == 0L) st.channelEmptySince = nowFeed
            } else {
                st.channelEmptySince = 0L
            }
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
        // 注释里写了的文字兜底此前没落地：pmr 对不上时认顶部选中频道。
        return st.feedChannel == "商城"
    }

    /** 首页顶部视频流频道（用户定）：上滑收起成圆；商城/精选/团购/经验不在内。 */
    private val FEED_CHANNELS = setOf("推荐", "关注", "同城", "直播", "热点")

    /** 顶部频道栏全部频道名（认选中用，含不收起的频道）。 */
    private val TOP_CHANNELS = FEED_CHANNELS + setOf("商城", "精选", "团购", "经验")

    /** 首页非视频频道：频道底色带延伸只在这几家（+非首页格）放行。 */
    private val NON_FEED_CHANNELS = setOf("商城", "精选", "团购", "经验")

    /** 原生五格当前选中下标，读不到 -1（延伸判据失败安全用）。 */
    private fun selectedTabIndex(row: ViewGroup?): Int {
        if (row == null) return -1
        var idx = 0
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            if (!child.isClickable) continue
            if (child.isSelected || child.isActivated) return idx
            idx++
        }
        return -1
    }

    /**
     * 认顶部频道栏当前选中频道：屏上部 16% 内文字精确等于频道名的
     * TextView 里，按选中标记/粗体/字号/对比度打分取最高。深色视频页
     * 选中是白字、商城/团购浅色页选中是黑字，未选中都是灰字——旧
     * 亮度打分在浅色页把灰字未选中项排到黑字选中项前面，频道误读
     * 成视频频道/读空，延伸门控不放行、底色带回来（用户实证）。
     * 改按离中灰的距离打分：黑/白都高分、灰字低分，两版都认选中。
     * 不可见/全透明子树整枝剪掉，预算 1400 在商城大树里常耗尽在
     * 到达频道栏之前（日志频道= 频繁读空），提到 6000。
     * 认不到返回空串（不收起、不延伸，失败安全）。
     */
    private fun detectTopChannel(root: ViewGroup): String {
        var budget = 6000
        val queue = ArrayDeque<View>()
        queue.add(root)
        val loc = IntArray(2)
        var best = ""
        var bestScore = -1f
        while (queue.isNotEmpty() && budget-- > 0) {
            val v = queue.removeFirst()
            if (v !== root && (v.visibility != View.VISIBLE || v.alpha <= 0.01f)) continue
            // 屏外整宽子树整枝剪掉：底栏 tab pager 把首页/朋友/消息几页
            // 同时留在树里，屏外页的频道字样不算数、还吃扫描预算，
            // 朋友页频道恒读空/误读残留频道都出在这里。
            if (v !== root && v is ViewGroup && v.width >= root.width * 0.5f) {
                v.getLocationInWindow(loc)
                if (loc[0] + v.width <= 0 || loc[0] >= root.width) continue
            }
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
            val contrast = kotlin.math.abs(bright - 140f) / 140f * 50f
            var score = v.textSize + contrast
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
     * 3. 整宽底带（高 12dp~max(160dp,2.6 倍栏高)、底边距屏底
     *    -16dp~栏高+48dp——底带常停在原生底栏上沿，旧 24dp 窗口
     *    恒漏检清带 0 命中）：背景/前景清掉并登记每泵复摘；
     *    装底栏的包装层只摘自身 drawable；「可点+有文字」的真底栏
     *    （商城购买栏）不动。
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
        // 视频流页（推荐/关注/同城/直播/热点）只清底带背景，绝不延伸/改裁剪：
        // 日志 0.2.33 03:52:58/03:53:19 收起后 2~3 秒一趟延伸 67/68 处，
        // 把翻页 pager 的页面容器逐个顶成 MATCH_PARENT，和宿主翻页布局
        // 打架，画面被藏/中间留黑带（用户：Dock 收起连画面一起藏）。
        // 频道底色带是商城/精选/团购/经验/朋友的事，视频页内容原生铺满，
        // 没有底带要延伸；底带背景照清（热点那条带还在）。
        // 延伸只在确证非视频页时放行：首页非视频频道（商城/精选/团购/
        // 经验）、非首页格（朋友/消息/我）、他人主页。频道判据读空
        // （日志里频道= 频繁出现）时旧口径 !feedPage 会放行延伸，
        // 正好在推荐页把页面容器顶没——读空按视频页处理，不延伸。
        val selectedTab = selectedTabIndex(row)
        // 商城/团购底色又回来（用户 2026-12-17，日志 0.2.36 12:59 上传：
        // 频道只读到推荐/空、延伸恒 0）：旧门控还要求 selectedTab==0，
        // 原生行子格不设 isSelected 时下标恒 -1，频道就算读对也不放行；
        // 顶部频道栏只在首页出现，读到非视频频道本身就是确证，不再叠
        // 格下标。商城另有 pmr 层判据（shopActive，上一泵的值）兜底，
        // 频道文字读空时商城照样延伸。精选/经验同在非视频集合，一并覆盖。
        // 热点在视频集合里（收起动画照旧），但底色带同样在（用户
        // 2026-12-17 点名商城/团购/精选/热点/经验）：只在整树确证没有
        // 视频面时放行延伸（热点列表态），有视频面时仍只清底带背景，
        // 不碰翻页容器防画面被顶没；逐容器含视频面守卫照旧叠加。
        // 其余视频频道/读空仍不放行。
        val hotNoSurface = st.feedChannel == "热点" && !containsVideoSurface(root)
        val allowExtend = st.otherProfileActive || st.shopActive ||
            st.feedChannel in NON_FEED_CHANNELS || hotNoSurface || selectedTab > 0
        if (!allowExtend && st.extendedOriginals.isNotEmpty()) {
            // 还原此前延伸过的容器（只还原仍是我们写的值，宿主改过的不碰）。
            val it = st.extendedOriginals.entries.iterator()
            while (it.hasNext()) {
                val (view, orig) = it.next()
                val lp = view.layoutParams as? ViewGroup.MarginLayoutParams
                // 我们写的值记在 orig[2]（MATCH_PARENT 或他人主页的显式高度）；
                // 宿主改写过的不碰。
                val setHeight = if (orig.size > 2) orig[2]
                    else ViewGroup.LayoutParams.MATCH_PARENT
                if (lp != null && view.isAttachedToWindow &&
                    lp.height == setHeight &&
                    lp.bottomMargin == 0
                ) {
                    lp.height = orig[0]
                    lp.bottomMargin = orig[1]
                    view.layoutParams = lp
                    view.requestLayout()
                }
                it.remove()
            }
            Glass.logPublic("Dock:抖音视频页还原延伸容器，画面不被顶没")
        }
        var budget = 14000
        val scanStart = SystemClock.uptimeMillis()
        var expanded = 0
        var cleared = 0
        var skipBar = 0
        var skipInteractive = 0
        var skipVideo = 0
        var budgetHit = false
        val barH = maxOf(bar.height, row?.height ?: 0, st.fallbackBarH)
        // 底带高上限：装底栏的包装层可达 2.6 倍栏高（快手/电信同病），
        // 旧 160dp 固定上限够不着时清带恒 0。
        val bandMaxH = maxOf((160f * density).toInt(), (barH * 2.6f).toInt())
        // 底带底边常停在原生底栏上沿，gapBelow 约一栏高+导航栏，
        // 旧 -16~24dp 窗口恒漏检（清带 0 命中的主因）。
        val bandGapMax = barH + (48f * density).toInt()
        val names = StringBuilder()
        var nearMiss = ""
        val rootLoc = IntArray(2)
        root.getLocationInWindow(rootLoc)
        val rootBottom = rootLoc[1] + root.height
        val stack = ArrayDeque<View>()
        stack.add(root)
        val loc = IntArray(2)
        while (stack.isNotEmpty() && budget-- > 0) {
            if (budget % 1024 == 0 &&
                SystemClock.uptimeMillis() - scanStart > 14L
            ) {
                budgetHit = true
                break
            }
            val v = stack.removeLast()
            // 不可见/全透明子树整枝剪掉：旧法照样入栈，预算耗在邻页
            // 隐藏树里，到不了频道底带层。
            if (v !== root && (v.visibility != View.VISIBLE || v.alpha <= 0.01f)) continue
            v.getLocationInWindow(loc)
            // 横向完全屏外（pager 邻页）整枝剪掉，预算留给在屏页。
            if (v !== root && (loc[0] + v.width <= 0 || loc[0] >= root.width)) continue
            if (v is ViewGroup) {
                for (i in v.childCount - 1 downTo 0) stack.add(v.getChildAt(i))
            }
            if (v === root || v === bar || v === row) continue
            if (v.width < root.width * 0.8f) continue
            if (loc[0] + v.width <= root.width / 2 || loc[0] >= root.width / 2) continue
            val bottom = loc[1] + v.height
            val gapBelow = rootBottom - bottom
            val tall = v.height >= root.height * 0.35f
            if (allowExtend && expanded < 12 && tall &&
                gapBelow >= (12f * density).toInt() &&
                gapBelow <= (220f * density).toInt()
            ) {
                if ((row != null && containsView(v, row)) || containsView(v, bar)) {
                    skipBar++
                    continue
                }
                // 含视频面的容器不延伸：评论/长按时宿主动画缩小视频，
                // 把它顶回 MATCH_PARENT 会和宿主复利打架缩到没有。
                if (containsVideoSurface(v)) {
                    skipVideo++
                    continue
                }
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
                var profileExplicit = false
                if (params != null && st.otherProfileActive &&
                    params.bottomMargin == 0 &&
                    (params.height == ViewGroup.LayoutParams.MATCH_PARENT ||
                        st.extendedOriginals.containsKey(v))
                ) {
                    // 他人主页偶尔底色还在（日志 0.2.33 03:54/03:59/04:00
                    // 进主页清扫清带恒 0，近失容器 gap=348 h=2424）：容器
                    // 已是 MATCH_PARENT，父层被原生底栏顶在栏上沿，写
                    // MATCH_PARENT 底边纹丝不动，内容下方留一整条空带透出
                    // 祖先/窗口底色——那条带没有 drawable，清带自然 0 命中。
                    // 改写显式高度（现高+gap）顶出父层，并放开祖先
                    // clipChildren 让延伸段画出来；原值记账，进视频页/
                    // 离开主页分别还原。只在他人主页走，频道/视频页不动。
                    val desiredHeight = v.height + gapBelow
                    if (desiredHeight > v.height) {
                        val orig = st.extendedOriginals[v]
                        if (orig == null) {
                            st.extendedOriginals[v] = intArrayOf(
                                params.height, params.bottomMargin, desiredHeight,
                            )
                        } else if (orig.size > 2) {
                            orig[2] = desiredHeight
                        } else {
                            st.extendedOriginals[v] =
                                intArrayOf(orig[0], orig[1], desiredHeight)
                        }
                        if (params.height != desiredHeight) {
                            params.height = desiredHeight
                            // ConstraintLayout 双约束时显式高度按 bias 居中，
                            // 顶边对齐才把延伸段全放到底边。
                            if (params.javaClass.name.contains("ConstraintLayout")) {
                                try {
                                    params.javaClass
                                        .getField("verticalBias")
                                        .setFloat(params, 0f)
                                } catch (t: Throwable) {
                                }
                            }
                            v.layoutParams = params
                            changed = true
                            profileExplicit = true
                        }
                        var ancestor = v.parent as? ViewGroup
                        var hops = 0
                        while (ancestor != null && ancestor !== root && hops++ < 12) {
                            if (ancestor.clipChildren) {
                                if (!st.clipOriginals.containsKey(ancestor)) {
                                    st.clipOriginals[ancestor] = true
                                }
                                ancestor.clipChildren = false
                                changed = true
                                profileExplicit = true
                            }
                            ancestor = ancestor.parent as? ViewGroup
                        }
                    }
                } else if (params != null &&
                    (params.bottomMargin != 0 ||
                        params.height != ViewGroup.LayoutParams.MATCH_PARENT)
                ) {
                    if (!st.extendedOriginals.containsKey(v)) {
                        st.extendedOriginals[v] = intArrayOf(
                            params.height, params.bottomMargin,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                    params.bottomMargin = 0
                    params.height = ViewGroup.LayoutParams.MATCH_PARENT
                    v.layoutParams = params
                    changed = true
                }
                if (changed) {
                    v.requestLayout()
                    expanded++
                    if (names.length < 120) {
                        names.append(v.javaClass.simpleName)
                        if (profileExplicit) names.append("(主页显式高)")
                        names.append(' ')
                    }
                } else if (nearMiss.isEmpty()) {
                    nearMiss = v.javaClass.simpleName + " gap=" + gapBelow +
                        " h=" + v.height + " padB=" + v.paddingBottom +
                        if (st.otherProfileActive) {
                            " paramsH=" + (params?.height ?: -999)
                        } else {
                            ""
                        }
                }
            } else if (allowExtend && expanded < 12 && tall &&
                gapBelow in -(16f * density).toInt()..(12f * density).toInt() &&
                v is ViewGroup
            ) {
                // 已贴屏底但 padding 裁切：关 clip 让内容进 Dock 后面。
                if (row != null && containsView(v, row)) continue
                if (containsView(v, bar)) continue
                var changed = false
                if (v.paddingBottom > 0 &&
                    releaseBottomClip(v)
                ) {
                    changed = true
                }
                val parent = v.parent as? ViewGroup
                if (parent != null && parent !== root &&
                    parent.paddingBottom > 0 &&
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
                v.height <= bandMaxH &&
                gapBelow in -(16f * density).toInt()..bandGapMax &&
                (v.background != null || v.foreground != null)
            ) {
                val wrapsBar = containsView(v, bar) ||
                    (row != null && containsView(v, row))
                // 装着原生底栏的包装层正是底色所在（旧法整棵跳过，
                // 清带恒 0）：只摘它自己的背景/前景，子 View 照常画。
                // 可点+有文字的真底栏（商城购买栏）仍不动。
                if (!wrapsBar && hasInteractiveContent(v)) {
                    skipInteractive++
                    if (nearMiss.isEmpty()) {
                        nearMiss = v.javaClass.simpleName + " bandGap=" + gapBelow +
                            " h=" + v.height + " interactive"
                    }
                    continue
                }
                v.background = null
                v.foreground = null
                st.bandLayers.add(v)
                cleared++
                if (names.length < 120) {
                    names.append(v.javaClass.simpleName)
                    if (wrapsBar) names.append("(wrap)")
                    names.append(' ')
                }
            } else if (tall && nearMiss.isEmpty() &&
                gapBelow in -(16f * density).toInt()..(300f * density).toInt()
            ) {
                nearMiss = v.javaClass.simpleName + " gap=" + gapBelow +
                    " h=" + v.height + " w=" + v.width + " padB=" + v.paddingBottom +
                    " bg=" + (v.background != null)
            }
        }
        val sig = expanded.toString() + "/" + cleared + " " + names + "|" + nearMiss +
            "|" + skipBar + "/" + skipInteractive + "/" + skipVideo + "/" + budgetHit +
            "|" + st.feedChannel + "/" + selectedTab + "/" + allowExtend + "/" + st.shopActive
        if (sig != st.channelClearSig) {
            st.channelClearSig = sig
            Glass.logPublic(
                "Dock:抖音频道底色带 延伸=" + expanded + " 清带=" + cleared +
                    " 类=" + names + " 近失=" + nearMiss +
                    " 跳过[含底栏=" + skipBar + " 交互=" + skipInteractive +
                    " 视频面=" + skipVideo + "] 预算耗尽=" + budgetHit +
                    " 频道=" + st.feedChannel + " 格=" + selectedTab +
                    " 延伸放行=" + allowExtend + " 商城层=" + st.shopActive,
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


    /**
     * 子树里有没有视频面（SurfaceView/TextureView）。
     * 预算耗尽按「有」算（失败安全）：旧预算 600 BFS 在抖音大树里
     * 够不着深处的视频面就报没有，装视频的容器被当频道容器延伸
     * MATCH_PARENT，一趟扩 60 多处把画面顶没（日志 0.2.33 实证）。
     * 深搜+剪不可见子树，预算 6000；查不完宁可不延伸。
     */
    private fun containsVideoSurface(root: View): Boolean {
        var budget = 6000
        val stack = ArrayDeque<View>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            if (budget-- <= 0) return true
            val v = stack.removeLast()
            if (v !== root && (v.visibility != View.VISIBLE || v.alpha <= 0.01f)) continue
            if (v is android.view.SurfaceView || v is android.view.TextureView) return true
            if (v is ViewGroup) {
                for (i in v.childCount - 1 downTo 0) stack.add(v.getChildAt(i))
            }
        }
        return false
    }

    /**
     * 评论区/长按菜单识别：两者展开时宿主都逐帧动画缩小视频面，
     * 我们的布局延伸写入必须冻结（见 pump 处注释），否则画面
     * 一直缩放到没有（用户实证：长按、点开评论区都这样，0.2.30 仍犯）。
     *
     * 旧判据只认面板文字/类名，漏认三条路：评论/长按面板可能挂在
     * 别的窗口（底栏 rootView 树里根本没有）、BFS 预算在大树里耗尽、
     * 提示文字在 contentDescription 不在 text。现在三路并认：
     * 1. 几何兜底（不依赖面板在哪）：整宽视频面高度被宿主缩到屏高
     *    40%~85%、或自身/祖先 scale ≤0.9，且贴屏上部——正常 feed
     *    视频面是满高，缩到这个量级只可能是评论/长按在动画。
     *    列表里的视频卡片宽度/位置对不上（不整宽或不在屏上部），不误认。
     * 2. 面板类名 Comment/LongPress 整宽面板。
     * 3. 评论输入提示/长按菜单文字，text 与 contentDescription 都看。
     * 深搜+剪不可见/横向屏外子树，预算 9000（同频道底色带扫描）。
     */
    private fun detectLayoutFreeze(root: ViewGroup): Boolean {
        var budget = 9000
        val stack = ArrayDeque<View>()
        stack.add(root)
        val loc = IntArray(2)
        val rootLoc = IntArray(2)
        root.getLocationInWindow(rootLoc)
        var notInterested = false
        var menuPeer = false
        while (stack.isNotEmpty() && budget-- > 0) {
            val v = stack.removeLast()
            if (v.visibility != View.VISIBLE) continue
            v.getLocationInWindow(loc)
            val relX = loc[0] - rootLoc[0]
            val relY = loc[1] - rootLoc[1]
            // 横向完全屏外（pager 邻页）整枝剪掉，预算留给在屏页。
            if (v !== root && v.width > 0 &&
                (relX + v.width <= 0 || relX >= root.width)
            ) continue
            if (v is ViewGroup) {
                for (i in v.childCount - 1 downTo 0) stack.add(v.getChildAt(i))
                val n = v.javaClass.simpleName
                if (n.contains("Comment") && v.isShown &&
                    v.width >= root.width * 0.85f &&
                    v.height >= root.height * 0.2f
                ) return true
                if (n.contains("LongPress") && v.isShown) return true
            }
            if ((v is android.view.SurfaceView || v is android.view.TextureView) &&
                v.isShown && v.width >= root.width * 0.9f &&
                relY <= root.height * 0.3f && relY + v.height > 0
            ) {
                // 布局高度被缩（评论面板顶起视频）或 scale 被缩（长按菜单）。
                if (v.height >= root.height * 0.4f &&
                    v.height <= root.height * 0.85f
                ) return true
                var scale = v.scaleX
                var cur = v.parent as? View
                var hops = 0
                while (cur != null && cur !== root && hops++ < 16) {
                    scale *= cur.scaleX
                    cur = cur.parent as? View
                }
                if (scale in 0.3f..0.9f) return true
            }
            val label = when (v) {
                is EditText -> (v.hint?.toString() ?: "") +
                    (v.contentDescription?.toString() ?: "")
                is TextView -> (v.text?.toString()?.trim() ?: "") +
                    (v.contentDescription?.toString() ?: "")
                else -> v.contentDescription?.toString() ?: ""
            }
            if (!v.isShown || label.isEmpty()) continue
            if (label.startsWith("说点什么") || label.contains("留下你的精彩评论") ||
                label.contains("善语结善缘")
            ) return true
            if (label == "不感兴趣" || label.contains("不感兴趣")) {
                notInterested = true
            }
            if (label == "举报" || label == "倍速播放" || label == "清屏播放" ||
                label == "收藏" && notInterested
            ) menuPeer = true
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
     * 他人主页识别（用户：进别人主页 Dock 收起来；点自己「我」Dock
     * 消失是误认，0.2.30 实证）：资料统计「获赞」+「粉丝」双现，
     * 再加关注钮才认。
     *
     * 旧判据两处必误认自己「我」页：统计行本身就有裸「关注」二字，
     * contains("关注") 把统计标签当成关注钮；「作品/抖音号」自己页
     * 俱全、extra 一路也够凑齐。只剩「编辑资料」一票否决，而旧 BFS
     * 预算 4000 不剪屏外子树、又限屏上 2/3，否决字样常扫不到。
     * 现在：关注钮只认按钮形（+关注/已关注/互相关注/回关/关注TA），
     * 裸「关注」须另有「私信」才算（自己页无私信）；作品/抖音号
     * 不再单独凑数。否决字样（编辑资料/我的订单/我的钱包）看
     * text+contentDescription、不限纵向位置，深搜剪屏外子树扫全。
     * Activity 类名带 Profile 直接认（自己主页走底栏格、不开新 Activity）。
     */
    private fun detectOtherProfile(act: Activity, root: ViewGroup): Boolean {
        val name = act.javaClass.name
        if (name.contains("Profile") && !name.contains("Main")) return true
        var budget = 9000
        val stack = ArrayDeque<View>()
        stack.add(root)
        val loc = IntArray(2)
        val rootLoc = IntArray(2)
        root.getLocationInWindow(rootLoc)
        var likes = false
        var fans = false
        var followButton = false
        var bareFollow = false
        var privateMsg = false
        while (stack.isNotEmpty() && budget-- > 0) {
            val v = stack.removeLast()
            if (v.visibility != View.VISIBLE) continue
            v.getLocationInWindow(loc)
            val relX = loc[0] - rootLoc[0]
            if (v !== root && v.width > 0 &&
                (relX + v.width <= 0 || relX >= root.width)
            ) continue
            if (v is ViewGroup) {
                for (i in v.childCount - 1 downTo 0) stack.add(v.getChildAt(i))
            }
            if (!v.isShown) continue
            val texts = ArrayList<String>(2)
            if (v is TextView) v.text?.toString()?.trim()?.let { texts.add(it) }
            v.contentDescription?.toString()?.trim()?.let { texts.add(it) }
            for (t in texts) {
                when {
                    t == "编辑资料" || t == "我的订单" || t == "我的钱包" ->
                        return false
                    t == "获赞" -> likes = true
                    t == "粉丝" -> fans = true
                    t == "私信" -> privateMsg = true
                    t == "+ 关注" || t == "+关注" || t == "＋关注" ||
                        t == "已关注" || t == "互相关注" || t == "回关" ||
                        t == "关注TA" || t == "关注 Ta" -> followButton = true
                    t == "关注" -> bareFollow = true
                }
            }
        }
        return likes && fans && (followButton || (bareFollow && privateMsg))
    }
}
