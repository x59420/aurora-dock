package io.github.offlineglass.hook.adapters.douyin

import android.view.View
import android.view.ViewGroup
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.util.WeakHashMap

/** Keep an adapter-owned controls margin intact before native remeasurement. */
internal object DouyinControlMarginGuard {
    private val owned = WeakHashMap<View, Int>()
    private var installed = false
    /** 评论/长按冻结或 overlay（聊天/抽屉/主页）期间挂起：宿主在动画
     *  改布局，钩子写回旧 margin 会和宿主打架（画面缩放到没有）。 */
    @Volatile var suspended: Boolean = false
    fun own(view: View, margin: Int) {
        if (!installed) {
            XposedBridge.hookAllMethods(View::class.java, "requestLayout", object : XC_MethodHook() {
                override fun beforeHookedMethod(p: MethodHookParam) {
                    if (suspended) return
                    val view = p.thisObject as? View ?: return
                    val margin = synchronized(owned) { owned[view] } ?: return
                    val params = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
                    // No recursive requestLayout and no additional traversal.
                    if (params.bottomMargin != margin) {
                        params.bottomMargin = margin
                    }
                }
            })
            installed = true
        }
        synchronized(owned) { if (margin > 0) owned[view] = margin else owned.remove(view) }
    }
    fun release(view: View) {
        synchronized(owned) { owned.remove(view) }
    }
}

/**
 * 控件根 paddingBottom 守卫（LiquidTab 路子，用户 2026-12-17 定）：
 * 抬高靠容器底 padding 把底锚控件顶到 Dock 上方，视频面本身不动
 * （margin 抬整层在容器包着 Surface 时会把画面一起顶走/放大）。
 * 维护不轮询：宿主改 padding 后 requestLayout 前钩子写回目标值，
 * 同 margin 守卫。冻结/overlay/翻页期间挂起，不和宿主动画打架。
 */
internal object DouyinControlPaddingGuard {
    private val owned = WeakHashMap<View, Int>()
    private var installed = false
    @Volatile var suspended: Boolean = false
    fun own(view: View, paddingBottom: Int) {
        if (!installed) {
            XposedBridge.hookAllMethods(View::class.java, "requestLayout", object : XC_MethodHook() {
                override fun beforeHookedMethod(p: MethodHookParam) {
                    if (suspended) return
                    val view = p.thisObject as? View ?: return
                    val target = synchronized(owned) { owned[view] } ?: return
                    if (view.paddingBottom != target) {
                        view.setPadding(
                            view.paddingLeft, view.paddingTop,
                            view.paddingRight, target,
                        )
                    }
                }
            })
            installed = true
        }
        synchronized(owned) { owned[view] = paddingBottom }
    }
    fun release(view: View) {
        synchronized(owned) { owned.remove(view) }
    }
}
