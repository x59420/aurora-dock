package com.hoverbar.app

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable

/**
 * 把 Compose 版的设置界面挂到模块自己的 Activity 上。
 *
 * 这里挂 GlassDockMiuixSettings 那套 Compose 界面（Miuix 风格），
 * 状态栏和导航栏透明（内容直接铺满到边）。
 */
object SettingsHost {

    @JvmStatic
    fun attach(activity: ComponentActivity, version: String) {
        mount(activity) {
            GlassDockMiuixSettings(
                state = SettingsState(activity),
                onBack = { activity.finish() },
                log = object : LogBridge {
                    override fun read(): String = LogStore.read(activity)
                    override fun lastHostActivityMs(): Long {
                        // 状态卡判活改问框架（XposedService.getRunningTargets），
                        // 不再靠宿主心跳戳；日志文件时间只作参考。
                        val at = Status.lastActiveMs()
                        val logAt = try {
                            val f = LogStore.file(activity)
                            if (f.isFile) f.lastModified() else 0L
                        } catch (_: Throwable) { 0L }
                        return maxOf(at, logAt)
                    }
                    override fun export(): String? = LogStore.export(activity)
                    override fun export(text: String): String? = LogStore.exportText(activity, text)
                    override fun clear() {
                        LogStore.clear(activity)
                    }
                },
            )
        }
    }

    /**
     * 鸣谢独立窗口（CreditsActivity，用户 2026-12-18 定：新窗口、
     * 不要 Dock）：只挂鸣谢页，返回 finish 回设置关于页。
     */
    @JvmStatic
    fun attachCredits(activity: ComponentActivity) {
        mount(activity) {
            GlassDockCredits(
                state = SettingsState(activity),
                onBack = { activity.finish() },
            )
        }
    }

    /**
     * 把 Compose 内容挂到 ComponentActivity 上（设置页与鸣谢窗口共用）。
     * 必须走 setContent 正规挂载：miuix 弹窗（MiuixPopupUtils 的
     * PopupLayout/DialogEntry）打开时无条件 rememberNavigationEventState
     * + NavigationBackHandler，要 LocalNavigationEventDispatcherOwner；
     * 手动 ComposeView 挂原生 Activity 只补了 Lifecycle/SavedState
     * 两个 owner，弹窗一打开就抛「No NavigationEventDispatcher was
     * provided」闪退（0.2.51 真机点弹窗闪退）。ComponentActivity
     * setContent 把 Lifecycle/SavedState/ViewModelStore/返回分发/
     * NavigationEvent 全部 owner 一并提供，同 KernelSU。
     */
    private fun mount(activity: ComponentActivity, content: @Composable () -> Unit) {
        installCrashCapture(activity)
        edgeToEdge(activity)
        activity.setContent(content = content)
    }

    /**
     * 设置进程崩溃捕获：闪退栈落进 host.log，下次打开自动上传能看到
     * （0.2.51 点弹窗闪退时日志里没有栈，只能靠代码审计）。只装一次，
     * 落盘后照常交给系统默认处理（该闪还是闪，不吞崩溃）。
     */
    private var crashCaptureInstalled = false
    private fun installCrashCapture(activity: ComponentActivity) {
        if (crashCaptureInstalled) return
        crashCaptureInstalled = true
        val app = activity.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = java.io.StringWriter()
                error.printStackTrace(java.io.PrintWriter(sw))
                LogStore.append(app, "设置进程崩溃 thread=${thread.name}\n$sw")
            }
            prev?.uncaughtException(thread, error)
        }
    }

    /** 状态栏 / 导航栏全透明，内容铺到边，图标深浅跟着界面走。 */
    private fun edgeToEdge(activity: Activity) {
        try {
            val window = activity.window
            window.setStatusBarColor(Color.TRANSPARENT)
            window.setNavigationBarColor(Color.TRANSPARENT)
            if (Build.VERSION.SDK_INT >= 28) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false)
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility =
                    android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                @Suppress("DEPRECATION")
                window.setNavigationBarDividerColor(Color.TRANSPARENT)
            }
            val controller = window.insetsController
            if (controller != null) {
                val light = (activity.resources.configuration.uiMode
                    and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_NO
                val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                controller.setSystemBarsAppearance(if (light) mask else 0, mask)
            }
        } catch (_: Throwable) {
        }
    }
}
