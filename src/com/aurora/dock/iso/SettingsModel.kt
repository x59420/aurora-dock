package com.aurora.dock.iso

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
    val showLabels: MutableState<Boolean>
    val logEnabled: MutableState<Boolean>
    val themeMode: MutableState<Int>
    val glassAlpha: MutableState<Int>
    val hideBackground: MutableState<Boolean>
    val bottomTransparent: MutableState<Boolean>
    val videoTint: MutableState<Boolean>

    /** 设置页宿主分类里被收起的分类名。 */
    val collapsedCats: MutableState<Set<String>>

    fun setEnabled(value: Boolean)
    fun setHostEnabled(pkg: String, value: Boolean)
    fun setCatCollapsed(cat: String, collapsed: Boolean)
    fun setAllHosts(value: Boolean)
    fun setShowPlus(value: Boolean)
    fun setShowLabels(value: Boolean)
    fun setLogEnabled(value: Boolean)
    fun setThemeMode(value: Int)
    fun setGlassAlpha(value: Int)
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
