package com.aurora.dock

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.aurora.dock.iso.SettingsModel

/**
 * 设置页的状态：读写 DockPrefs（模块进程和宿主进程共用同一份），改一项就广播给所有启用的宿主。
 */
internal class SettingsState(private val ctx: Context) : SettingsModel {

    override val enabled = mutableStateOf(DockPrefs.enabled(ctx))
    override val hostsEnabled = mutableStateOf(DockPrefs.enabledHosts(ctx))
    override val showPlus = mutableStateOf(DockPrefs.showPlusButton(ctx))
    override val showLabels = mutableStateOf(DockPrefs.showLabels(ctx))
    override val logEnabled = mutableStateOf(DockPrefs.logEnabled(ctx))
    override val themeMode = mutableStateOf(DockPrefs.themeMode(ctx))
    override val glassAlpha = mutableStateOf(DockPrefs.glassAlpha(ctx))
    override val hideBackground = mutableStateOf(DockPrefs.hideGlassBackground(ctx))
    override val bottomTransparent = mutableStateOf(DockPrefs.bottomTransparent(ctx))
    override val videoTint = mutableStateOf(DockPrefs.videoTintFallback(ctx))
    override val collapsedCats = mutableStateOf(DockPrefs.collapsedCats(ctx))

    /** 日志自动上传（0.2.12）：GitHub 令牌 + 最近一次上传状态，只在本机设置页用。 */
    override val githubToken = mutableStateOf(DockPrefs.githubToken(ctx))
    override val logUploadStatus = mutableStateOf(DockPrefs.logUploadStatus(ctx))

    override fun setGithubToken(value: String) {
        githubToken.value = value
        DockPrefs.setGithubToken(ctx, value)
    }

    override fun uploadLogNow() {
        LogUploader.uploadNow(ctx)
        logUploadStatus.value = "上传中…"
    }

    override fun refreshLogUploadStatus() {
        logUploadStatus.value = DockPrefs.logUploadStatus(ctx)
    }

    override fun setCatCollapsed(cat: String, collapsed: Boolean) {
        val next = collapsedCats.value.toMutableSet()
        if (collapsed) next.add(cat) else next.remove(cat)
        collapsedCats.value = next
        DockPrefs.setCollapsedCats(ctx, next)
    }

    override fun setEnabled(value: Boolean) {
        enabled.value = value
        DockPrefs.setEnabled(ctx, value)
        push()
    }

    override fun setHostEnabled(pkg: String, value: Boolean) {
        val next = hostsEnabled.value.toMutableSet()
        if (value) next.add(pkg) else next.remove(pkg)
        hostsEnabled.value = next
        DockPrefs.setEnabledHosts(ctx, next)
        push()
    }

    override fun setAllHosts(value: Boolean) {
        val next = if (value) Hosts.all().toSet() else emptySet()
        hostsEnabled.value = next
        DockPrefs.setEnabledHosts(ctx, next)
        push()
    }

    override fun setShowPlus(value: Boolean) {
        showPlus.value = value; DockPrefs.setShowPlusButton(ctx, value); push()
    }

    override fun setShowLabels(value: Boolean) {
        showLabels.value = value; DockPrefs.setShowLabels(ctx, value); push()
    }

    override fun setLogEnabled(value: Boolean) {
        logEnabled.value = value; DockPrefs.setLogEnabled(ctx, value)
        // 关掉就把已经收上来的那份清掉：以前关了再去"获取日志"，读到的还是上一轮留下的
        // 那一整份，看着就像"关了也能获取到"。
        if (!value) runCatching { LogStore.clear(ctx) }
        push()
    }

    override fun setThemeMode(value: Int) {
        themeMode.value = value; DockPrefs.setThemeMode(ctx, value); push()
    }

    override fun setGlassAlpha(value: Int) {
        glassAlpha.value = value; DockPrefs.setGlassAlpha(ctx, value); push()
    }

    override fun setHideBackground(value: Boolean) {
        hideBackground.value = value; DockPrefs.setHideGlassBackground(ctx, value); push()
    }

    override fun setBottomTransparent(value: Boolean) {
        bottomTransparent.value = value; DockPrefs.setBottomTransparent(ctx, value); push()
    }

    override fun setVideoTint(value: Boolean) {
        videoTint.value = value; DockPrefs.setVideoTintFallback(ctx, value); push()
    }

    private fun push() {
        SettingsSync.push(
            ctx,
            enabled.value,
            showPlus.value,
            showLabels.value,
            logEnabled.value,
            bottomTransparent.value,
            videoTint.value,
            themeMode.value,
            glassAlpha.value,
            hideBackground.value,
            hostsEnabled.value,
        )
    }
}
