package io.github.offlineglass.hook

import android.app.Activity

/**
 * 抖音那一份 `DouyinPageController` 原样搬进来时需要的两个宿主接口。
 *
 * 原来是 LiquidTab 自己的框架类：
 *  - `GlassHostLayout` 是它的玻璃宿主 View，控制器只用到 `config.classicNavigation` 一个字段
 *    来判断要不要多抬 16dp（经典导航栏模式）；
 *  - `GlassInstaller.ensureNavigationBarImmersion` 是它那边「系统导航栏沉浸」的入口。
 *
 * 我们的宿主是原生底栏 View，不是 `GlassHostLayout`，所以第一个 cast 自然为 null，
 * `classicNavigation` 恒为 false（多抬的那 16dp 不开，不影响页面铺底 / 控件避让）；
 * 系统导航栏我们本来就在控制器里每轮自己设透明，这里留空即可。
 * 除这两个之外，抖音那份控制器不依赖 LiquidTab 的任何其它框架代码。
 */
class GlassHostLayout {
    class Config(val classicNavigation: Boolean = false, val blurRadius: Float = 16f)
    val config: Config = Config()
}

object GlassInstaller {
    fun ensureNavigationBarImmersion(activity: Activity?) {
        // 我们的导航栏透明由 GlassDockController#applyNavBar 每轮处理，这里不重复插手。
    }
}
