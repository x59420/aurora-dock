package com.hoverbar.app.iso

import androidx.compose.runtime.MutableState

/**
 * SettingsScreen 与配置存储之间的窄接口。
 * 让隔离渲染器不必加载带有 Xposed API 引用的宿主配置类。
 */
internal interface SettingsModel {
    val enabled: MutableState<Boolean>
    /** 启用着玻璃 Dock 的宿主包名。 */
    val hostsEnabled: MutableState<Set<String>>
    val showPlus: MutableState<Boolean>
    val logEnabled: MutableState<Boolean>
    /** 按家日志开关：只记这些宿主的 I 级流水（空 = 全部按总开关）。 */
    val logApps: MutableState<Set<String>>
    val themeMode: MutableState<Int>
    /** 设置页悬浮底栏：0=Miuix（默认），1=玻璃。 */
    val floatingBar: MutableState<Int>
    /** Monet 调色盘开关，默认关；开了才出强调色，选了非默认色才出色彩风格/标准。 */
    val monetEnabled: MutableState<Boolean>
    /** 强调色下标：0=默认，1..15=色板。 */
    val accentColor: MutableState<Int>
    /** 色彩风格下标 0..7。 */
    val colorStyle: MutableState<Int>
    /** 色彩标准：0=SPEC_2021，1=SPEC_2025。 */
    val colorSpec: MutableState<Int>
    val hideBackground: MutableState<Boolean>
    val bottomTransparent: MutableState<Boolean>
    val videoTint: MutableState<Boolean>

    /** 设置页宿主分类里被展开的分类名；空 = 全部收起（默认）。 */
    val expandedCats: MutableState<Set<String>>

    fun setEnabled(value: Boolean)
    fun setHostEnabled(pkg: String, value: Boolean)
    fun setCatExpanded(cat: String, expanded: Boolean)
    fun setShowPlus(value: Boolean)
    fun setLogEnabled(value: Boolean)
    fun setLogApp(pkg: String, value: Boolean)
    fun setThemeMode(value: Int)
    fun setFloatingBar(value: Int)
    fun setMonetEnabled(value: Boolean)
    fun setAccentColor(value: Int)
    fun setColorStyle(value: Int)
    fun setColorSpec(value: Int)
    fun setHideBackground(value: Boolean)
    fun setBottomTransparent(value: Boolean)
    fun setVideoTint(value: Boolean)

    /** 日志自动上传（0.2.12）：GitHub 令牌与最近一次上传状态，只在设置页用。 */
    val githubToken: MutableState<String>
    val logUploadStatus: MutableState<String>
    fun setGithubToken(value: String)
    fun uploadLogNow()
    fun refreshLogUploadStatus()
}
