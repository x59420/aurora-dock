package io.github.offlineglass.hook.adapters.douyin

import android.app.Activity
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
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
        var shopActive: Boolean = false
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
                if (row != null) suppressNativeBottomChrome(row)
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

        val ctrl = st.ctrl ?: DouyinPageController(act).also { st.ctrl = it }
        try {
            ctrl.update(bar, clearance)
        } catch (t: Throwable) {
            logOnce(act, st, "Dock:抖音控制器异常 " + t)
        }
        // 0.2.7：帧级状态与 chrome 复压（照 LiquidTab 的 preDraw 节奏）。
        // 原版每 preDraw 复压一次底栏 chrome、显隐只看原生行挂载/尺寸/祖先可见性；
        // 以前我们只在 apply() 时压一次、显隐走 200ms 轮询+两轮确认，进出直播间慢半拍。
        try {
            updateFrameState(act, st, bar, root)
        } catch (t: Throwable) {
            logOnce(act, st, "Dock:抖音帧状态异常 " + t)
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
        if (row == null) {
            st.rowReady = null
        } else {
            // 每泵复压 chrome：宿主把背景刷回来，下一泵就压回去（原版是每 preDraw）。
            suppressNativeBottomChrome(row)
            st.rowReady = row.width > 0 && row.height > 0 && ancestorsVisible(row)
        }
        st.shopActive = detectShop(st, root)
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
    private fun suppressNativeBottomChrome(navigation: ViewGroup) {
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
        (chrome.parent as? ViewGroup)?.background = null
    }
}
