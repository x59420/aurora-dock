package io.github.offlineglass.hook.adapters.douyin

import android.view.View
import android.view.ViewGroup
import java.util.ArrayDeque

/**
 * 上游 `DouyinAdapter` 的抖音逻辑本体（LiquidTab 公开仓库，40.3.0 口径）：
 * 认栏单判据 + 压原生 chrome + 采样/渲染常量，原样搬。
 * 上游框架接口（TargetAdapter 等）不搬——Aurora 平台经 DouyinBridge 调用这里；
 * 玻璃渲染与图标按用户决定保留 Aurora 自家（Kyant + Remix），不用上游 renderer。
 */
internal object DouyinAdapter {
    val key = "douyin"
    val allowRenderNodeRefresh = true
    val ownsNavigationFinding = true
    val ownsNavigationDrawing = true
    val foregroundNavigationOverSelection = true
    val usesNavigationOpticalMix = true
    val requestedFrameRateMax = 120f
    val continuousFramePump = true
    val opticalIconBandScale = 1.5f
    val secondaryBlurScale = 0.72f
    val skipBackdropStableDelay = true
    val forceCompositorFrames = true
    val restingOpticalMix = 0.86f
    val hasPerFrameScene = true

    /** Douyin 40.3.0: only root_view is an authoritative five-cell navigation row. */
    fun findNavigation(root: View): ViewGroup? =
        // 遍历口径同上游 AdapterNavigationSearch.findFirst（2026-12-17 接线对齐）：
        // DFS 栈、预算 4000、判据深度上限 14、展开深度上限 16、子节点逆序入栈。
        // 此前自家 BFS/8000/无深度上限，树里多个 root_view 时可能认到不同那份。
        findFirst(root) { view ->
            resourceEntryName(view) == "root_view" &&
                view.isAttachedToWindow && view.visibility == View.VISIBLE &&
                view.width >= root.width * 0.9f && view.height > 0 &&
                view.childCount == 5 &&
                (0 until view.childCount).all { view.getChildAt(it).isClickable }
        }

    /** 上游 AdapterNavigationSearch.findFirst 原样（框架文件不搬，逻辑内联于此）。 */
    private fun findFirst(root: View, predicate: (ViewGroup) -> Boolean): ViewGroup? {
        val stack = ArrayDeque<Pair<View, Int>>()
        stack += root to 0
        var visited = 0
        while (stack.isNotEmpty() && visited++ < 4_000) {
            val (view, depth) = stack.removeLast()
            if (view is ViewGroup && depth <= 14 && predicate(view)) return view
            if (view is ViewGroup && depth < 16) {
                for (index in view.childCount - 1 downTo 0) {
                    stack += view.getChildAt(index) to (depth + 1)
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
