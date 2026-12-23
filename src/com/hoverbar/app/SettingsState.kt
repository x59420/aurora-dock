package com.hoverbar.app

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.hoverbar.app.iso.SettingsModel

/**
 * 设置页的状态：读写 DockPrefs（模块进程和宿主进程共用同一份），改一项就广播给所有启用的宿主。
 */
internal class SettingsState(private val ctx: Context) : SettingsModel {

    override val enabled = mutableStateOf(DockPrefs.enabled(ctx))
    override val hostsEnabled = mutableStateOf(DockPrefs.enabledHosts(ctx))
    override val showPlus = mutableStateOf(DockPrefs.showPlusButton(ctx))
    override val logEnabled = mutableStateOf(DockPrefs.logEnabled(ctx))
    override val logApps = mutableStateOf(DockPrefs.logApps(ctx))
    override val themeMode = mutableStateOf(DockPrefs.themeMode(ctx))
    override val floatingBar = mutableStateOf(DockPrefs.floatingBarStyle(ctx))
    override val monetEnabled = mutableStateOf(DockPrefs.monetEnabled(ctx))
    override val accentColor = mutableStateOf(DockPrefs.accentColor(ctx))
    override val colorStyle = mutableStateOf(DockPrefs.colorStyle(ctx))
    override val colorSpec = mutableStateOf(DockPrefs.colorSpec(ctx))
    override val hideBackground = mutableStateOf(DockPrefs.hideGlassBackground(ctx))
    override val bottomTransparent = mutableStateOf(DockPrefs.bottomTransparent(ctx))
    override val videoTint = mutableStateOf(DockPrefs.videoTintFallback(ctx))
    override val expandedCats = mutableStateOf(DockPrefs.expandedCats(ctx))

    /** 日志手动上传：GitHub 令牌 + 最近一次上传状态，只在本机设置页用。 */
    override val githubToken = mutableStateOf(DockPrefs.githubToken(ctx))
    override val logUploadStatus = mutableStateOf(DockPrefs.logUploadStatus(ctx))

    override fun setGithubToken(value: String) {
        githubToken.value = value
        DockPrefs.setGithubToken(ctx, value)
    }

    override fun uploadLogNow() {
        LogUploader.uploadNow(ctx)
        logUploadStatus.value = "上传中…"
        // 上传在后台线程跑、结果写 DockPrefs；以前只在打开弹窗时
        // 刷新一次状态，传完了界面还停在「上传中…」像卡死。每秒
        // 轮询到状态变化为止，最多 3 分钟。
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var ticks = 0
        lateinit var poll: Runnable
        poll = Runnable {
            ticks++
            val now = DockPrefs.logUploadStatus(ctx)
            if (now.isNotBlank() && !now.startsWith("上传中")) {
                logUploadStatus.value = now
            } else if (ticks < 180) {
                handler.postDelayed(poll, 1000L)
            } else {
                logUploadStatus.value = "上传超时，请重试"
            }
        }
        handler.postDelayed(poll, 1000L)
    }

    override fun refreshLogUploadStatus() {
        logUploadStatus.value = DockPrefs.logUploadStatus(ctx)
    }

    override fun setCatExpanded(cat: String, expanded: Boolean) {
        val next = expandedCats.value.toMutableSet()
        if (expanded) next.add(cat) else next.remove(cat)
        expandedCats.value = next
        DockPrefs.setExpandedCats(ctx, next)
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

    override fun setShowPlus(value: Boolean) {
        showPlus.value = value; DockPrefs.setShowPlusButton(ctx, value); push()
    }


    override fun setLogEnabled(value: Boolean) {
        logEnabled.value = value; DockPrefs.setLogEnabled(ctx, value)
        // 关掉就把已经收上来的那份清掉：以前关了再去"获取日志"，读到的还是上一轮留下的
        // 那一整份，看着就像"关了也能获取到"。
        if (!value) runCatching { LogStore.clear(ctx) }
        push()
    }

    override fun setLogApp(pkg: String, value: Boolean) {
        val next = logApps.value.toMutableSet()
        if (value) next.add(pkg) else next.remove(pkg)
        logApps.value = next
        DockPrefs.setLogApps(ctx, next)
        push()
    }

    override fun setThemeMode(value: Int) {
        themeMode.value = value; DockPrefs.setThemeMode(ctx, value); push()
    }

    override fun setFloatingBar(value: Int) {
        // 只影响设置页自己的悬浮底栏，不广播宿主。
        floatingBar.value = value; DockPrefs.setFloatingBarStyle(ctx, value)
    }

    override fun setMonetEnabled(value: Boolean) {
        // Monet/强调色只影响设置页自己的主题，不广播宿主。
        monetEnabled.value = value; DockPrefs.setMonetEnabled(ctx, value)
    }

    override fun setAccentColor(value: Int) {
        accentColor.value = value; DockPrefs.setAccentColor(ctx, value)
    }

    override fun setColorStyle(value: Int) {
        colorStyle.value = value; DockPrefs.setColorStyle(ctx, value)
    }

    override fun setColorSpec(value: Int) {
        colorSpec.value = value; DockPrefs.setColorSpec(ctx, value)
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

    /**
     * 配置只有一份（框架远程配置仓库），写完宿主下一次读就是新值，
     * 不需要再广播推送；最多 1 秒（宿主侧快照缓存）生效。
     */
    private fun push() {
    }
}
