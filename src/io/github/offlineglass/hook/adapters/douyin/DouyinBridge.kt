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
 * 抖音移植层接线（2026-12-18 解除冻结，移植 LiquidTab v2.2.0 公开版
 * 抖音适配全部 36 文件，替换此前误移植的 v2.1.0）：上游抖音逻辑本体
 * （认栏/压栏/页面几何/顶栏/评论玻璃/侧边栏/列表/资料页/直播长按
 * Seek 遮罩/启动兼容/视频采样/纹理钩子）+ Aurora Kyant Dock + 图标 +
 * 右侧竖条。本文件只做接线传话：bootstrap、配置就绪后装钩、每帧
 * preDraw 调上游 pageController.update 与压 chrome、采样请求、竖条
 * 频道探针、认栏失败诊断。框架渲染宿主/配置读取走 GlassShim。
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

    private var compatParam: io.github.offlineglass.hook.compat.callbacks.XC_LoadPackage.LoadPackageParam? = null
    private var bootstrapDone = false
    private var hooksDone = false

    private fun param(cl: ClassLoader?): io.github.offlineglass.hook.compat.callbacks.XC_LoadPackage.LoadPackageParam? {
        compatParam?.let { if (cl == null || it.classLoader === cl) return it }
        if (cl == null) return compatParam
        // 上游 compat 参数是自家 POJO（隐式无参构造），不再反射伪造
        // de.robv 的混淆实现类——那正是旧版纹理钩子装载失败的根因。
        val p = io.github.offlineglass.hook.compat.callbacks.XC_LoadPackage.LoadPackageParam()
        p.packageName = "com.ss.android.ugc.aweme"
        p.processName = "com.ss.android.ugc.aweme"
        p.classLoader = cl
        compatParam = p
        return p
    }

    /** 上游 installBootstrapHooks：启动兼容+顶栏/评论布局观察，配置门控前。 */
    @JvmStatic
    fun installBootstrap(cl: ClassLoader?) {
        if (bootstrapDone) return
        val p = param(cl) ?: return
        bootstrapDone = true
        try {
            DouyinAdapter.installBootstrapHooks(p)
            Glass.logPublic("抖音:2.2 bootstrap 已装")
        } catch (t: Throwable) {
            Glass.logPublic("抖音:2.2 bootstrap 装载失败 " + t)
        }
    }

    /**
     * 上游 onConfigurationReady + installHooks：必须 prepare 先于纹理
     * install（顺序反了纹理钩子永久烧掉），进程内只装一次。
     * enabled 由入口按 Aurora 开关传入；关着不装，迟开时再调补装。
     */
    @JvmStatic
    fun ensureInstalled(context: android.content.Context?, cl: ClassLoader?, enabled: Boolean) {
        if (hooksDone || context == null) return
        io.github.offlineglass.hook.HookConfigReader.auroraEnabled = enabled
        if (!enabled) return
        val p = param(cl) ?: return
        hooksDone = true
        try {
            DouyinAdapter.onConfigurationReady(context, p)
        } catch (t: Throwable) {
            Glass.logPublic("抖音:2.2 onConfigurationReady 失败 " + t)
        }
        try {
            DouyinAdapter.installHooks(p, spec())
            Glass.logPublic("抖音:2.2 全部钩子已装")
        } catch (t: Throwable) {
            Glass.logPublic("抖音:2.2 钩子装载失败 " + t)
        }
    }

    /** 兼容旧调用点：只做 bootstrap，不再提前装纹理钩子。 */
    @JvmStatic
    fun installHooks(cl: ClassLoader?) {
        installBootstrap(cl)
    }

    private fun spec(): io.github.offlineglass.targets.TargetSpec =
        io.github.offlineglass.targets.TargetSpec(
            key = "douyin",
            packageName = "com.ss.android.ugc.aweme",
            displayName = "抖音",
            source = io.github.offlineglass.targets.AdapterSource.DEDICATED,
        )

    /**
     * 认栏失败诊断（不改判据）：重试耗尽时打一条，记录抖音版本与全部
     * root_view 候选卡在哪条子判据。判据放宽等这批数据回来再定。
     */
    private var lastDiagAt = 0L

    @JvmStatic
    fun diagnoseNavigation(act: Activity?, root: View?) {
        if (act == null || root == null) return
        // 此前 warnOnce 全进程只打一条：Splash 阶段先耗尽重试把名额用掉，
        // Main 真失败时再无诊断，日志里永远看不到候选（2026-12-19 日志
        // 无抖音段）。改 30 秒节流可重复。
        val now = SystemClock.uptimeMillis()
        if (now - lastDiagAt < 30_000L) return
        lastDiagAt = now
        try {
            val info = act.packageManager.getPackageInfo(act.packageName, 0)
            val version = info.versionName + "(" +
                (if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode
                 else @Suppress("DEPRECATION") info.versionCode.toLong()) + ")"
            val candidates = ArrayList<String>()
            var total = 0
            val stack = ArrayDeque<Pair<View, Int>>()
            stack += root to 0
            var visited = 0
            while (stack.isNotEmpty() && visited++ < 20_000) {
                val (view, depth) = stack.removeLast()
                if (view is ViewGroup && resourceEntryName(view) == "root_view") {
                    total++
                    if (candidates.size < 8) {
                        val clicks = buildString {
                            for (i in 0 until view.childCount) {
                                append(if (view.getChildAt(i).isClickable) '1' else '0')
                            }
                        }
                        val ratio = if (root.width > 0) view.width.toFloat() / root.width else 0f
                        candidates += "深度$depth 类${view.javaClass.simpleName} 父${view.parent?.javaClass?.simpleName}" +
                            " attached=${view.isAttachedToWindow} vis=${view.visibility}" +
                            " ${view.width}x${view.height} 宽比${"%.2f".format(ratio)}" +
                            " 子格${view.childCount} 可点$clicks"
                    }
                }
                if (view is ViewGroup && depth < 24) {
                    for (i in view.childCount - 1 downTo 0) {
                        stack += view.getChildAt(i) to (depth + 1)
                    }
                }
            }
            Glass.logPublic(
                "抖音:认栏诊断 版本=$version 活动=${act.javaClass.name}" +
                    " decor=${root.width}x${root.height} root_view候选=$total " +
                    if (candidates.isEmpty()) "（树里一个 root_view 都没有）"
                    else candidates.joinToString(" | ")
            )
        } catch (t: Throwable) {
            Glass.logPublic("抖音:认栏诊断失败 " + t)
        }
    }

    private fun resourceEntryName(view: View): String? = try {
        if (view.id == View.NO_ID) null else view.resources.getResourceEntryName(view.id)
    } catch (t: Throwable) {
        null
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
            val row = findNavigation(root)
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
            ctrl.update(bar, clearanceFor(st, bar, root), selectedTabIndex(st.row?.get()))
        } catch (t: Throwable) {
            logOnce(st, "抖音:控制器异常 " + t)
        }
        try {
            var row = st.row?.get()
            if (row == null || !row.isAttachedToWindow) {
                row = findNavigation(root)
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
            findNavigation(root) != null
        } catch (t: Throwable) {
            false
        }
    }

    @JvmStatic
    fun findNavigation(root: View?): ViewGroup? {
        if (root == null) return null
        DouyinAdapter.findNavigation(root, spec())?.view?.let { return it }
        // 上游 findFirst 是 DFS 预算 4000/判据深度≤14：抖音首页树巨大，
        // 视频流子树排在前面时预算先耗完、真底栏还没轮到就报认不到
        // （0.2.41 起从未挂载、判据本身未实证有问题）。接线层兜底深扫：
        // 判据与上游逐字相同（root_view+attached+可见+宽≥0.9+五格全可点），
        // 只扩大搜索到达范围（预算 20000/深度 32，同诊断扫描口径），
        // 不放宽任何一条子判据。
        if (root.width <= 0) return null
        val stack = ArrayDeque<Pair<View, Int>>()
        stack += root to 0
        var visited = 0
        while (stack.isNotEmpty() && visited++ < 20_000) {
            val (view, depth) = stack.removeLast()
            if (view is ViewGroup && resourceEntryName(view) == "root_view" &&
                view.isAttachedToWindow && view.visibility == View.VISIBLE &&
                view.width >= root.width * 0.9f && view.height > 0 &&
                view.childCount == 5 &&
                (0 until view.childCount).all { view.getChildAt(it).isClickable }
            ) return view
            if (view is ViewGroup && depth < 32) {
                for (i in view.childCount - 1 downTo 0) {
                    stack += view.getChildAt(i) to (depth + 1)
                }
            }
        }
        return null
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
