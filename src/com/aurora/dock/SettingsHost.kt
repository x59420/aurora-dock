package com.aurora.dock

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * 把 Compose 版的设置界面挂到模块自己的 Activity 上。
 *
 * 这里的坑踩过两次了：ComposeView 直接挂在普通 Activity 上、生命周期宿主是手搓的，
 * 一旦生命周期/存档注册的调用顺序和 androidx 当前版本的约定对不上，点开就是闪退。
 * 所以现在分两层：
 *
 *   1. 宿主生命周期按 androidx 现在的顺序来（先 performAttach 再 performRestore），
 *      并且状态机在挂 View 之前就推到 RESUMED，Compose 一上来就能组合；
 *   2. 外面套一层 [CrashSafeRoot]，组合 / 测量 / 绘制阶段真抛了异常，就把异常接住
 *      显示在页面上并写进日志，而不是让进程直接退出。
 *
 * 用户要的是「能打开、能改」，不是「崩得干脆」——所以宁可显示一段错误文字。
 */
object SettingsHost {

    @JvmStatic
    fun attach(activity: Activity, version: String) {
        edgeToEdge(activity)

        val state = SettingsState(activity)
        val log = object : LogBridge {
            override fun read(): String = LogStore.read(activity)
            override fun export(): String? = LogStore.export(activity)
            override fun export(text: String): String? = LogStore.exportText(activity, text)
            override fun clear() {
                LogStore.clear(activity)
            }
        }

        val owner = HostLifecycleOwner()
        owner.registry.currentState = Lifecycle.State.RESUMED

        val compose = ComposeView(activity)
        compose.setViewTreeLifecycleOwner(owner)
        compose.setViewTreeSavedStateRegistryOwner(owner)

        val root = CrashSafeRoot(activity)
        root.addView(
            compose,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        activity.setContentView(root)

        root.onCrash = { t ->
            // 写进模块日志，用户下次进「其它 → 查看日志」能翻到；
            // 崩溃当场看不到日志，所以同时把内容显示在页面上。
            runCatching {
                LogStore.append(activity, "设置页渲染失败: " + android.util.Log.getStackTraceString(t))
            }
            root.showError(t)
        }

        compose.setContent {
            GlassDockMiuixSettings(
                state = state,
                onBack = { activity.finish() },
                log = log,
            )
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

    /** ComposeView 要一个 LifecycleOwner / SavedStateRegistryOwner，宿主 Activity 是原生 Activity。 */
    private class HostLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
        val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)

        init {
            // androidx.savedstate 1.3 起：不先 performAttach 直接 performRestore 会抛
            // IllegalStateException，这里按现在的顺序来。
            runCatching { saved.performAttach() }
            runCatching { saved.performRestore(null) }
        }

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    }

    /**
     * 兜底根容器。
     *
     * Compose 的异常是在 AndroidComposeView 的测量/绘制里抛出来的，会一路冒到
     * ViewRootImpl，进程就没了。这里在每一层 super 调用外面接住它，把 Compose 换成一段
     * 可读的错误文字 —— 至少知道崩在哪，而不是「点开就没了」。
     */
    private class CrashSafeRoot(context: Context) : FrameLayout(context) {

        var onCrash: ((Throwable) -> Unit)? = null
        private var crashed = false

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (crashed) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                return
            }
            try {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            } catch (t: Throwable) {
                fallback(t)
            }
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            if (crashed) {
                super.onLayout(changed, l, t, r, b)
                return
            }
            try {
                super.onLayout(changed, l, t, r, b)
            } catch (e: Throwable) {
                fallback(e)
            }
        }

        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            if (crashed) {
                super.dispatchDraw(canvas)
                return
            }
            try {
                super.dispatchDraw(canvas)
            } catch (t: Throwable) {
                fallback(t)
            }
        }

        private fun fallback(t: Throwable) {
            if (crashed) return
            crashed = true
            try {
                onCrash?.invoke(t)
            } catch (_: Throwable) {
            }
        }

        /** 把整页换成一段可直接看 / 可直接截图的错误信息，不再往下组合。 */
        fun showError(t: Throwable) {
            try {
                val ctx = context
                val stack = android.util.Log.getStackTraceString(t)
                removeAllViews()
                val tv = TextView(ctx).apply {
                    text = buildString {
                        append("Aurora Dock 设置页渲染失败\n\n")
                        append(t.javaClass.name).append(": ").append(t.message).append("\n\n")
                        append(stack)
                        append("\n把这段发我，我照着改。")
                    }
                    textSize = 12f
                    setTextIsSelectable(true)
                    setPadding(40, 60, 40, 40)
                    setTextColor(if (isDark(ctx)) Color.WHITE else Color.BLACK)
                    setBackgroundColor(if (isDark(ctx)) Color.BLACK else Color.WHITE)
                }
                val scroller = ScrollView(ctx).apply { addView(tv) }
                addView(
                    scroller,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                requestLayout()
                invalidate()
            } catch (_: Throwable) {
            }
        }

        private fun isDark(ctx: Context): Boolean =
            (ctx.resources.configuration.uiMode
                and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
}
