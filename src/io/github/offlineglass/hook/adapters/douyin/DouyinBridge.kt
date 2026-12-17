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
 * 抖音移植层入口（用户 2026-12-17 定：删自家逻辑、完全移植上游；
 * 玻璃/图标/收起圆钮/竖玻璃条保留 Aurora 自家）。
 *
 * 抖音逻辑全部是上游 LiquidTab 的，原样放在这个文件夹（不进 apps 分类）：
 *  - 认栏：[DouyinAdapter.findNavigation] 单判据（root_view 五格行），
 *    显隐只跟原生行走（上游 pageAllowsNavigation 恒 true）；
 *  - 页面几何/控件避让：[DouyinPageController]，每帧 preDraw 无条件
 *    update(host, barHeightPx)（上游 DouyinNavigationState.onHostPreDraw）；
 *  - 压原生 chrome：[DouyinAdapter.suppressNativeBottomChrome] 每帧 preDraw 压
 *    （上游同口径），apply() 另压一次作 rebind；
 *  - 释放：[dispose] 同上游 onHostDetached，detach 时调；
 *  - 视频采样：[DouyinVideoSampler] 专用采样器，商城只停采样
 *    （blocksBackdropSampling = pageController.shopPageActive）；
 *  - 播放器纹理：[DouyinPlayerTextureHooks] 上游写死名钩子。
 *
 * 本文件只是 Java 入口 + 上游驱动方式的等价接线，外加保留功能
 * （收起/竖条）必需的频道探针——那是 Aurora 自加功能，上游没有。
 * 已删自家逻辑：双系统认栏/防抖熔断、聊天/抽屉/主页/评论冻结判据、
 * 频道底色带清扫、zeroNavInsets、32ms 泵节流、共享采样器、结构认工厂。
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
        // ---- 保留功能（收起/竖条）探针状态 ----
        var feedChannel: String = ""
        var channelEmptySince: Long = 0L
        var railVideoLatched: Boolean = false
        var lastChannelAt: Long = 0L
        var pager: WeakReference<View>? = null
        var lastPagerScroll: Int = Int.MIN_VALUE
        var lastFlipAt: Long = 0L
    }

    private val states = WeakHashMap<Activity, State>()

    private fun state(act: Activity): State = states.getOrPut(act) { State() }

    /** 上游 installHooks：播放器纹理钩子（写死 40.6.0 名，认不到自然无事）。 */
    @JvmStatic
    fun installHooks(cl: ClassLoader?) {
        if (cl == null) return
        try {
            // LoadPackageParam 构造器包级私有，反射造一份喂上游 install。
            val cls = de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam::class.java
            val ctor = cls.getDeclaredConstructor().apply { isAccessible = true }
            val param = ctor.newInstance()
            cls.getField("packageName").set(param, "com.ss.android.ugc.aweme")
            cls.getField("processName").set(param, "com.ss.android.ugc.aweme")
            cls.getField("classLoader").set(param, cl)
            DouyinPlayerTextureHooks.install(param)
        } catch (t: Throwable) {
            Glass.logPublic("Dock:抖音上游纹理钩子装载失败 " + t)
        }
    }

    /** Java 侧每轮调用：登记底栏、装每帧回调、压原生 chrome。 */
    @JvmStatic
    fun apply(act: Activity?, bar: View?, fallbackBarH: Int) {
        if (act == null || bar == null) return
        val st = state(act)
        st.bar = WeakReference(bar)
        st.fallbackBarH = if (fallbackBarH > 0) fallbackBarH else bar.height
        installPreDraw(act, bar, st)
        try {
            val root = bar.rootView ?: return
            val row = DouyinAdapter.findNavigation(root)
            if (row != null) {
                st.row = WeakReference(row)
                DouyinAdapter.suppressNativeBottomChrome(row)
            }
        } catch (t: Throwable) {
            logOnce(st, "Dock:抖音压 chrome 异常 " + t)
        }
        pump(act, st)
    }

    /**
     * 上游 onHostDetached（DouyinNavigationState）：pageController.dispose() +
     * videoSampler.dispose()。此前从没调用，Activity 销毁后状态留在
     * WeakHashMap 里、采样器线程/位图不释放（2026-12-17 接线对齐）。
     * 由 DouyinDockController.detach（onDestroy 两路）调用，幂等；
     * dispose 后 pump 会按需重建 ctrl/sampler。
     */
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
            logOnce(st, "Dock:抖音控制器 dispose 异常 " + t)
        }
        st.ctrl = null
        try {
            st.sampler?.dispose()
        } catch (t: Throwable) {
            logOnce(st, "Dock:抖音采样器 dispose 异常 " + t)
        }
        st.sampler = null
        st.bar = null
        st.row = null
        st.pager = null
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
            Glass.logPublic("Dock:抖音上游控制器已挂上每帧回调")
        } catch (t: Throwable) {
            logOnce(st, "Dock:抖音每帧回调挂载失败 " + t)
        }
    }

    /** 上游 onHostPreDraw：无条件 pageController.update(host, barHeightPx)。 */
    private fun pump(act: Activity, st: State) {
        val bar = st.bar?.get() ?: return
        if (!bar.isAttachedToWindow) return
        val root = bar.rootView as? ViewGroup ?: return
        if (root.width <= 0 || root.height <= 0) return
        val ctrl = st.ctrl ?: DouyinPageController(act).also { st.ctrl = it }
        try {
            ctrl.update(bar, clearanceFor(st, bar, root))
        } catch (t: Throwable) {
            logOnce(st, "Dock:抖音控制器异常 " + t)
        }
        // 压原生 chrome 每帧（2026-12-17 接线对齐）：上游在 preDraw 里
        // 每帧 suppressNativeBottomChrome(source) + nativeChrome.update，
        // 宿主重建底栏后下一帧就压掉。此前只在 apply()（平台 tick）压一次，
        // tick 之间原生栏有露出的窗口。行用缓存、脱树才重认（同上游 source
        // 缓存口径，不每帧全树找行）；suppress 本身只走父链/兄弟，幂等便宜。
        try {
            var row = st.row?.get()
            if (row == null || !row.isAttachedToWindow) {
                row = DouyinAdapter.findNavigation(root)
                if (row != null) st.row = WeakReference(row)
            }
            if (row != null) DouyinAdapter.suppressNativeBottomChrome(row)
        } catch (t: Throwable) {
            logOnce(st, "Dock:抖音每帧压 chrome 异常 " + t)
        }
        // 采样：上游 requestVideoBackdrop(host, pageAllowed) + 商城停采。
        try {
            val sampler = st.sampler
                ?: DouyinVideoSampler(act, ctrl::logDiagnostic).also { st.sampler = it }
            sampler.request(bar, true, ctrl.shopPageActive)
        } catch (t: Throwable) {
            logOnce(st, "Dock:抖音采样异常 " + t)
        }
        // 保留功能探针节流 200ms（收起/竖条频道 + 翻页）。
        val now = SystemClock.uptimeMillis()
        if (now - st.lastChannelAt >= 200L) {
            st.lastChannelAt = now
            try {
                val ch = detectTopChannel(root)
                if (ch.isEmpty()) {
                    if (st.channelEmptySince == 0L) st.channelEmptySince = now
                } else {
                    st.channelEmptySince = 0L
                    st.feedChannel = ch
                }
                detectFlip(st, root)
            } catch (t: Throwable) {
                logOnce(st, "Dock:抖音频道探针异常 " + t)
            }
        }
    }

    /**
     * 显隐只跟原生行（上游单判据）：root_view 五格行在屏上即显示。
     * null = 还没认到行（平台退回轮询）。
     */
    @JvmStatic
    fun rowReady(act: Activity?): Boolean? {
        if (act == null) return null
        val st = states[act] ?: return null
        val bar = st.bar?.get() ?: return null
        val root = bar.rootView ?: return null
        val row = DouyinAdapter.findNavigation(root)
        if (row != null) st.row = WeakReference(row)
        return row != null
    }

    /** 商城只停视频采样（上游 blocksBackdropSampling）。 */
    @JvmStatic
    fun shopActive(act: Activity?): Boolean {
        if (act == null) return false
        return states[act]?.ctrl?.shopPageActive == true
    }

    /**
     * 上游专用采样器出帧，裁到平台要的玻璃矩形。
     * 快照位图是视频面坐标系（surfaceLeft/Top 为面在窗口的位置）。
     */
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

    // ---- 保留功能：收起圆钮 / 竖玻璃条（Aurora 自加，上游没有）----

    private val FEED_CHANNELS = setOf("推荐", "关注", "同城", "直播", "热点")
    private val NON_FEED_CHANNELS = setOf("商城", "精选", "团购", "经验")
    private val TOP_CHANNELS = FEED_CHANNELS + NON_FEED_CHANNELS

    @JvmStatic
    fun feedCollapsePage(act: Activity?): Boolean {
        if (act == null) return false
        val st = states[act] ?: return false
        return st.feedChannel in FEED_CHANNELS && !shopActive(act)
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

    @JvmStatic
    fun flipping(act: Activity?): Boolean {
        if (act == null) return false
        val st = states[act] ?: return false
        return SystemClock.uptimeMillis() - st.lastFlipAt < 350L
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

    /** 顶部频道选中探针（保留功能用）：上部 16% 内频道名按对比度打分。 */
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

    private fun detectFlip(st: State, root: ViewGroup) {
        var pager = st.pager?.get()
        if (pager == null || !pager.isAttachedToWindow) {
            pager = findFeedPager(root)
            st.pager = pager?.let { WeakReference(it) }
            st.lastPagerScroll = Int.MIN_VALUE
        }
        if (pager == null) return
        val pos = try {
            val m = pager.javaClass.getMethod("computeVerticalScrollOffset")
            (m.invoke(pager) as? Int) ?: pager.scrollY
        } catch (t: Throwable) {
            pager.scrollY
        }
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

    /** 清除线口径同上游：玻璃宿主（胶囊）高度，兜底原生底栏高/56dp。 */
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
}
