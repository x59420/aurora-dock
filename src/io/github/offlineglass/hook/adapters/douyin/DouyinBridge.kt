package io.github.offlineglass.hook.adapters.douyin

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * 给 Java 侧（`LiquidTabHosts`）用的入口。
 *
 * 抖音这一家按用户要求**完全用 LiquidTab 的那一份**：
 *  - `DouyinPageController` / `DouyinControlMarginGuard` / `DouyinFeedCornerMasks`
 *    三份源码原样放在这个目录里，一个字节没改；
 *  - 这个文件只是让 Java 能调用（那三份里的类是 `internal`，Java 直接调会碰到
 *    Kotlin 给 internal 成员加的字节码改名），以及把他们 adapter 里
 *    `suppressNativeBottomChrome` 那一段照原样接上 —— 我们自己的抖音适配已经全部删掉。
 */
object DouyinBridge {

    private val controllers = WeakHashMap<Activity, WeakReference<DouyinPageController>>()

    @JvmStatic
    fun apply(act: Activity?, host: View?, barHeightPx: Int) {
        if (act == null || host == null) return
        var ctrl = controllers[act]?.get()
        if (ctrl == null) {
            ctrl = DouyinPageController(act)
            controllers[act] = WeakReference(ctrl)
        }
        ctrl.update(host, if (barHeightPx > 0) barHeightPx else host.height)
        if (host is ViewGroup) suppressNativeBottomChrome(host)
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
