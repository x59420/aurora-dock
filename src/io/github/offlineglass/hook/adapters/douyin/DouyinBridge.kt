package io.github.offlineglass.hook.adapters.douyin

import android.app.Activity
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import com.aurora.dock.Glass
import java.lang.ref.WeakReference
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
                suppressNativeBottomChrome(bar)
            } catch (t: Throwable) {
                logOnce(act, st, "Dock:抖音压 chrome 异常 " + t)
            }
        }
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
        val rowShell = navigation.parent as? ViewGroup ?: return
        rowShell.background = null
        for (index in 0 until rowShell.childCount) {
            val child = rowShell.getChildAt(index)
            if (child !== navigation && child.width >= navigation.width * 0.8f) child.alpha = 0f
        }
        val chrome = rowShell.parent as? ViewGroup ?: return
        chrome.background = null
        for (index in 0 until chrome.childCount) {
            val child = chrome.getChildAt(index)
            if (child !== rowShell && child.width >= navigation.width * 0.8f &&
                child.height >= navigation.height * 0.8f
            ) child.alpha = 0f
        }
        (chrome.parent as? ViewGroup)?.background = null
    }
}
