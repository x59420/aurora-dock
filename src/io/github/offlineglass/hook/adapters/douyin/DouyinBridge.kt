package io.github.offlineglass.hook.adapters.douyin

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import com.aurora.dock.Glass
import java.lang.ref.WeakReference
import java.util.ArrayDeque
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * 抖音移植层接线（2026-12-18 用户定最终形态）：上游公开版抖音基础
 * 代码本体（认栏/压栏/页面几何/控件避让/视频采样/纹理钩子）+
 * Aurora Kyant Dock + 右侧竖条。本文件只做接线传话：
 * 每帧 preDraw 调上游 pageController.update 与压 chrome、采样请求、
 * 竖条频道探针。无收起、无显隐排除、无频道绑定、无显隐动画。
 * 公开版 pageAllowsNavigation 恒 true，采样 pageAllowed 传 true。
 */
object DouyinBridge {

    private class State {
        var ctrl: DouyinPageController? = null
        var sampler: DouyinVideoSampler? = null
        var bar: WeakReference<View>? = null
        var row: WeakReference<ViewGroup>? = null
        var glassHeightPx: Int = 0
        var fallbackBarH: Int = 0
        var listener: ViewTreeObserver.OnPreDrawListener? = null
        var watchedRoot: WeakReference<View>? = null
        var exceptionLogged: Boolean = false
        // ---- 竖条频道探针状态（竖条是 Aurora 自加功能）----
        var feedChannel: String = ""
        var channelEmptySince: Long = 0L
        var railVideoLatched: Boolean = false
        var lastChannelAt: Long = 0L
    }

    private val states = WeakHashMap<Activity, State>()

    private fun state(act: Activity): State = states.getOrPut(act) { State() }

    /** 上游 installHooks：播放器纹理钩子（写死名，认不到自然无事）。 */
    @JvmStatic
    fun installHooks(cl: ClassLoader?) {
        if (cl == null) return
        try {
            val cls = de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam::class.java
            val ctor = cls.getDeclaredConstructor().apply { isAccessible = true }
            val param = ctor.newInstance()
            cls.getField("packageName").set(param, "com.ss.android.ugc.aweme")
            cls.getField("processName").set(param, "com.ss.android.ugc.aweme")
            cls.getField("classLoader").set(param, cl)
            DouyinPlayerTextureHooks.install(param)
        } catch (t: Throwable) {
            Glass.logPublic("抖音:上游纹理钩子装载失败 " + t)
        }
    }

    /** Java 侧每轮调用：登记底栏、装每帧回调、压原生 chrome。 */
    @JvmStatic
    fun apply(act: Activity?, bar: View?) {
        if (act == null || bar == null) return
        val st = state(act)
        st.bar = WeakReference(bar)
        st.fallbackBarH = bar.height
        installPreDraw(act, bar, st)
        try {
            val root = bar.rootView ?: return
            val row = DouyinAdapter.findNavigation(root)
            if (row != null) {
                st.row = WeakReference(row)
                DouyinAdapter.suppressNativeBottomChrome(row)
            }
        } catch (t: Throwable) {
            logOnce(st, "抖音:压 chrome 异常 " + t)
        }
        pump(act, st)
    }

    /** 上游 onHostDetached：只摘不还原。 */
    @JvmStatic
    fun dispose(act: Activity?) {
        if (act == null) return
        val st = states.remove(act) ?: return
        try {
            val root = st.watchedRoot?.get()
            val listener = st.listener
            if (root != null && listener != null && root.viewTreeObserver.isAlive) {
                root.viewTreeObserver.removeOnPreDrawListener(listener)
            }
        } catch (ignored: Throwable) {
        }
        st.listener = null
        st.watchedRoot = null
        try {
            st.ctrl?.dispose()
        } catch (t: Throwable) {
            logOnce(st, "抖音:控制器 dispose 异常 " + t)
        }
        st.ctrl = null
        try {
            st.sampler?.dispose()
        } catch (t: Throwable) {
            logOnce(st, "抖音:采样器 dispose 异常 " + t)
        }
        st.sampler = null
        st.bar = null
        st.row = null
    }

    @JvmStatic
    fun setGlassHeight(act: Activity?, heightPx: Int) {
        if (act == null || heightPx <= 0) return
        state(act).glassHeightPx = heightPx
    }

    private fun installPreDraw(act: Activity, bar: View, st: State) {
        val root = bar.rootView ?: return
        if (st.listener != null && st.watchedRoot?.get() === root) return
        try {
            st.watchedRoot?.get()?.viewTreeObserver?.removeOnPreDrawListener(st.listener)
        } catch (ignored: Throwable) {
        }
        try {
            val listener = ViewTreeObserver.OnPreDrawListener {
                pump(act, st)
                true
            }
            root.viewTreeObserver.addOnPreDrawListener(listener)
            st.listener = listener
            st.watchedRoot = WeakReference(root)
            Glass.logPublic("抖音:上游控制器已挂上每帧回调")
        } catch (t: Throwable) {
            logOnce(st, "抖音:每帧回调挂载失败 " + t)
        }
    }

    /** 上游 onHostPreDraw：无条件 pageController.update + 压 chrome + 采样。 */
    private fun pump(act: Activity, st: State) {
        val bar = st.bar?.get() ?: return
        if (!bar.isAttachedToWindow) return
        val root = bar.rootView as? ViewGroup ?: return
        if (root.width <= 0 || root.height <= 0) return
        val ctrl = st.ctrl ?: DouyinPageController(act).also { st.ctrl = it }
        try {
            ctrl.update(bar, clearanceFor(st, bar, root))
        } catch (t: Throwable) {
            logOnce(st, "抖音:控制器异常 " + t)
        }
        try {
            var row = st.row?.get()
            if (row == null || !row.isAttachedToWindow) {
                row = DouyinAdapter.findNavigation(root)
                if (row != null) st.row = WeakReference(row)
            }
            if (row != null) DouyinAdapter.suppressNativeBottomChrome(row)
        } catch (t: Throwable) {
            logOnce(st, "抖音:每帧压 chrome 异常 " + t)
        }
        try {
            val sampler = st.sampler
                ?: DouyinVideoSampler(act, ctrl::logDiagnostic).also { st.sampler = it }
            // 公开版 pageAllowsNavigation 恒 true。
            sampler.request(bar, true, ctrl.shopPageActive)
        } catch (t: Throwable) {
            logOnce(st, "抖音:采样异常 " + t)
        }
        // 竖条频道探针节流 200ms。
        val now = SystemClock.uptimeMillis()
        if (now - st.lastChannelAt >= 200L) {
            st.lastChannelAt = now
            try {
                val ch = detectTopChannel(root)
                if (ch.isEmpty()) {
                    if (st.channelEmptySince == 0L) st.channelEmptySince = now
                } else {
                    st.feedChannel = ch
                    st.channelEmptySince = 0L
                }
            } catch (ignored: Throwable) {
            }
        }
    }

    /** 显隐只看原生行在不在（公开版口径），每次真判不缓存。 */
    @JvmStatic
    fun rowReady(act: Activity?): Boolean {
        if (act == null) return false
        return try {
            val root = act.window?.decorView ?: return false
            DouyinAdapter.findNavigation(root) != null
        } catch (t: Throwable) {
            false
        }
    }

    @JvmStatic
    fun findNavigation(root: View?): ViewGroup? {
        if (root == null) return null
        return DouyinAdapter.findNavigation(root)
    }

    @JvmStatic
    fun shopActive(act: Activity?): Boolean {
        if (act == null) return false
        return states[act]?.ctrl?.shopPageActive == true
    }

    @JvmStatic
    fun captureVideo(act: Activity?, region: Rect?): Bitmap? {
        if (act == null || region == null) return null
        val st = states[act] ?: return null
        val snap = try {
            st.sampler?.snapshot()
        } catch (t: Throwable) {
            null
        } ?: return null
        val bmp = snap.bitmap
        if (bmp.isRecycled || snap.surfaceWidth <= 0 || snap.surfaceHeight <= 0) return null
        // 快照可能已按面裁过：用位图与面尺寸比例换算 region 到位图坐标。
        val sx = bmp.width.toFloat() / snap.surfaceWidth
        val sy = bmp.height.toFloat() / snap.surfaceHeight
        val left = ((region.left - snap.surfaceLeft) * sx).roundToInt()
        val top = ((region.top - snap.surfaceTop) * sy).roundToInt()
        val w = (region.width() * sx).roundToInt()
        val h = (region.height() * sy).roundToInt()
        val cl = left.coerceIn(0, bmp.width - 1)
        val ct = top.coerceIn(0, bmp.height - 1)
        val cw = w.coerceIn(1, bmp.width - cl)
        val ch = h.coerceIn(1, bmp.height - ct)
        return try {
            Bitmap.createBitmap(bmp, cl, ct, cw, ch)
        } catch (t: Throwable) {
            null
        }
    }

    @JvmStatic
    fun sideRailAllowed(act: Activity?): Boolean {
        if (act == null) return false
        val st = states[act] ?: return false
        val tab = selectedTabIndex(st.row?.get())
        val emptyLong = st.feedChannel.isEmpty() && st.channelEmptySince > 0L &&
            SystemClock.uptimeMillis() - st.channelEmptySince >= 600L
        when {
            tab == 1 -> st.railVideoLatched = true
            tab >= 2 -> st.railVideoLatched = false
            shopActive(act) || st.feedChannel in NON_FEED_CHANNELS ->
                st.railVideoLatched = false
            st.feedChannel in FEED_CHANNELS -> st.railVideoLatched = true
            emptyLong -> st.railVideoLatched = true
        }
        return st.railVideoLatched
    }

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

    private fun logOnce(st: State, message: String) {
        if (st.exceptionLogged) return
        st.exceptionLogged = true
        try {
            Glass.warnOncePublic("douyin-ctrl", message)
        } catch (ignored: Throwable) {
        }
    }

    private val FEED_CHANNELS = setOf("推荐", "关注", "同城", "直播", "热点")
    private val NON_FEED_CHANNELS = setOf("商城", "精选", "团购", "经验")
    private val TOP_CHANNELS = FEED_CHANNELS + NON_FEED_CHANNELS
}
