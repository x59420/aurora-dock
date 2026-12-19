package io.github.offlineglass.hook.adapters.douyin

import android.view.View
import android.view.ViewGroup
import java.util.ArrayDeque

/**
 * 抖音上游基础代码接线（2026-12-20 用户定：顶栏玻璃、评论玻璃等
 * 上游玻璃全删，只保留 Aurora Dock 本身与右侧竖条）。
 * 本文件只剩：启动兼容、页面判据/几何钩子安装、认栏、压原生底栏 chrome。
 * 无顶栏玻璃、无评论玻璃、无上游导航渲染。
 */
internal object DouyinAdapter {

    /** 视频采样模糊扩边比例（原上游 secondaryBlurScale）。 */
    const val secondaryBlurScale: Float = 0.72f

    fun installBootstrapHooks(param: io.github.offlineglass.hook.compat.callbacks.XC_LoadPackage.LoadPackageParam) {
        DouyinStartupCompatibility.install(param)
        if (param.processName == param.packageName) {
            DouyinCommentLayoutHooks.install(param.classLoader)
        }
    }

    fun installHooks(lpparam: io.github.offlineglass.hook.compat.callbacks.XC_LoadPackage.LoadPackageParam) {
        if (lpparam.processName == lpparam.packageName) {
            DouyinProfilePages.install(lpparam.classLoader)
            runCatching { DouyinListPages.install(lpparam.classLoader) }
                .onFailure { io.github.offlineglass.hook.compat.XposedBridge.log("[LiquidTab] list page lifecycle unavailable: $it") }
            DouyinSidebarPages.install(lpparam.classLoader)
            DouyinLiveMaskHooks.install()
            DouyinLiveWindowInsets.install(lpparam.classLoader)
            DouyinLongPressInsets.install(lpparam.classLoader)
            DouyinSeekMaskHooks.install()
            DouyinCommentLayoutHooks.install(lpparam.classLoader)
        }
        DouyinPlayerTextureHooks.install(lpparam)
    }

    fun onConfigurationReady(context: android.content.Context,
        param: io.github.offlineglass.hook.compat.callbacks.XC_LoadPackage.LoadPackageParam) {
        DouyinPlayerTextureHooks.prepare(context)
        if (param.processName == param.packageName) {
            DouyinSplashHooks.prepare(context)
        }
        val snapshot = io.github.offlineglass.hook.HookConfigReader.startupSnapshot(param.packageName) ?: return
        runCatching {
            java.io.File(context.getExternalFilesDir(null), "dy_startup_config_status.txt").writeText(
                "time=${System.currentTimeMillis()} enabled=${snapshot.enabled} liquid=${snapshot.liquidGlassEnabled} " +
                    "detached=${snapshot.detachedPublish} blur=${snapshot.blurRadius}\n")
        }
    }

    /**
     * 认栏（上游判据）：root_view + attached + 可见 + 宽≥0.9 + 五格全可点。
     * 深扫预算 20000/深度 32（抖音首页树巨大，浅扫先耗完预算）。
     */
    fun findNavigation(root: View): ViewGroup? {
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

    private fun resourceEntryName(view: View): String? = try {
        if (view.id == View.NO_ID) null else view.resources.getResourceEntryName(view.id)
    } catch (t: Throwable) {
        null
    }

    /** Retain the native click controller but remove its full-width chrome. */
    fun suppressNativeBottomChrome(navigation: ViewGroup) {
        DouyinBottomDecorations.suppress(navigation)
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
