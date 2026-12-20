package io.github.offlineglass.hook

import android.app.Activity
import android.content.Context
import com.hoverbar.app.DockPrefs
import io.github.offlineglass.config.GlassConfig

/**
 * 上游配置/沉浸入口的 HoverBar 映射。2026-12-20 用户定上游玻璃全删：
 * 原 GlassHostLayout 材质垫片（顶栏/评论玻璃面板）已删除，只剩
 * 配置读取与导航栏沉浸空入口（HoverBar 控制器每轮自己设透明）。
 */

/** 上游系统导航栏沉浸入口：HoverBar 控制器每轮自己设透明，这里留空。 */
internal object GlassInstaller {
    fun ensureNavigationBarImmersion(activity: Activity?) {
    }

    fun setNavigationBarImmersion(activity: Activity?, immersed: Boolean) {
    }
}

/**
 * 上游配置读取的 HoverBar 映射：enabled 跟 HoverBar 总开关+抖音开关走，
 * 其余字段用 GlassConfig 默认值。
 */
internal object HookConfigReader {

    class StartupSnapshot(
        val enabled: Boolean,
        val liquidGlassEnabled: Boolean,
        val detachedPublish: Boolean,
        val blurRadius: Float,
    )

    @Volatile
    var hoverbarEnabled: Boolean = true

    fun read(context: Context, packageName: String): GlassConfig {
        val enabled = try {
            DockPrefs.enabled(context) && DockPrefs.hostEnabled(context, packageName)
        } catch (t: Throwable) {
            hoverbarEnabled
        }
        return GlassConfig(enabled = enabled)
    }

    fun startupSnapshot(packageName: String): StartupSnapshot? {
        val config = GlassConfig(enabled = hoverbarEnabled)
        return StartupSnapshot(
            enabled = config.enabled,
            liquidGlassEnabled = config.liquidGlassEnabled,
            detachedPublish = config.detachedPublish,
            blurRadius = config.blurRadius,
        )
    }
}
