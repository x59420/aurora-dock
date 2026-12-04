package com.zaka.glassmore

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.unit.DpOffset
import com.zaka.glassmore.iso.SettingsModel
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import com.zaka.glassmore.ksu.FloatingBottomBar
import com.zaka.glassmore.ksu.FloatingBottomBarItem

/** GlassDock 设置：微信 / QQ / 通用，底部固定 Dock。 */
@Composable
internal fun GlassDockMiuixSettings(
    state: SettingsModel,
    log: LogBridge?,
    onBack: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    LaunchedEffect(tab) { listState.scrollToItem(0) }
    val backdrop = top.yukonga.miuix.kmp.blur.rememberLayerBackdrop()
    val dark = when (state.themeMode.value) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val mode = when (state.themeMode.value) {
        1 -> ColorSchemeMode.Light
        2 -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.System
    }
    MiuixTheme(controller = remember(mode, dark) {
        ThemeController(
            colorSchemeMode = mode,
            isDark = dark,
            paletteStyle = ThemePaletteStyle.TonalSpot,
            colorSpec = ThemeColorSpec.Spec2025,
        )
    }) {
        Scaffold(
            containerColor = if (dark) Color.Black else Color(0xFFF7F7F7),
            bottomBar = {
                SettingsDock(tab, backdrop, dark) { tab = it }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            Box(Modifier.fillMaxSize().background(if (dark) Color.Black else Color(0xFFF7F7F7)))
            LazyColumn(state = listState, contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp,
                bottom = padding.calculateBottomPadding() + 12.dp,
            )) {
                item {
                    val ctx = LocalContext.current
                    val prefs = remember { ctx.getSharedPreferences("glassdock_more_settings", 0) }
                    val status = prefs.getBoolean("hosts_injected", false)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                            .padding(top = 8.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("GlassDock", color = MiuixTheme.colorScheme.onBackground,
                            fontSize = 36.sp, fontWeight = FontWeight.Normal,
                            modifier = Modifier.weight(1f))
                        Box(Modifier.size(8.dp).background(
                            if (status) Color(0xFF34C759) else Color(0xFFFF453A), CircleShape))
                        Text(if (status) "已注入" else "未注入",
                            color = MiuixTheme.colorScheme.onBackground,
                            fontSize = 16.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                }
                item {
                    when (tab) {
                        0 -> HostsCard(state, dark)
                        1 -> LookCard(state, dark)
                        else -> GeneralCard(state, log, dark)
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun HostsCard(state: SettingsModel, dark: Boolean) {
    val hosts = remember {
        listOf(
            Triple("com.instagram.android", "Instagram", "456 / 457 · 底部五格"),
            Triple("com.google.android.youtube", "YouTube", "21.x · PivotBar 四格"),
            Triple("com.instagram.barcelona", "Threads", "457.x · 底部五格"),
            Triple("com.android.vending", "Play 商店", "50.x · 底部四格"),
            Triple("com.twitter.android", "X", "12.x · 底部五格"),
        )
    }
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        colors = CardColors(
            if (dark) Color(0xFF242424) else Color.White,
            if (dark) Color.White else Color(0xFF1C1C1E),
        ),
    ) {
        hosts.forEachIndexed { index, (pkg, name, sub) ->
            SwitchPreference(
                startAction = { PrefIcon(Icons.Rounded.Apps) },
                title = name,
                summary = sub,
                checked = state.hostsEnabled.value.contains(pkg),
                onCheckedChange = { state.setHostEnabled(pkg, it) },
            )
        }
        ArrowPreference(
            title = "全部启用",
            summary = "五个宿主一起开",
            startAction = { PrefIcon(Icons.Rounded.DoneAll) },
            onClick = { state.setAllHosts(true) },
        )
        ArrowPreference(
            title = "全部关闭",
            summary = "只留原生底栏",
            startAction = { PrefIcon(Icons.Rounded.Block) },
            onClick = { state.setAllHosts(false) },
        )
    }
}

@Composable
private fun LookCard(state: SettingsModel, dark: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        colors = CardColors(
            if (dark) Color(0xFF242424) else Color.White,
            if (dark) Color.White else Color(0xFF1C1C1E),
        ),
    ) {
        Text(
            "尺寸对五个宿主同时生效，改完回到 App 一秒内到位。",
            color = if (dark) Color(0xFF9A9AA2) else Color(0xFF6E6E76),
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        SwitchPreference(
            startAction = { PrefIcon(Icons.Rounded.Label) },
            title = "显示文字标签",
            summary = "关掉只留图标",
            checked = state.showLabels.value,
            onCheckedChange = state::setShowLabels,
        )
        MiuixSlider("Dock 高度", state.height.value, 52, 88, state::setHeight, Icons.Rounded.Height)
        MiuixSlider("图标宽度", state.tabWidth.value, 60, 100, state::setTabWidth, Icons.Rounded.Straighten)
        MiuixSlider("左右留白", state.sideMargin.value, 12, 40, state::setSideMargin, Icons.Rounded.SpaceBar)
        MiuixSlider("离底部距离", state.bottomGap.value, 0, 28, state::setBottomGap, Icons.Rounded.VerticalAlignBottom)
        MiuixSlider("玻璃透明度", state.glassAlpha.value, 40, 100, state::setGlassAlpha, Icons.Rounded.Opacity)
    }
}

@Composable
private fun GeneralCard(state: SettingsModel, log: LogBridge?, dark: Boolean) {
    val ctx = LocalContext.current
    val cs = MiuixTheme.colorScheme
    val fg = cs.onBackground
    val sub = cs.onBackgroundVariant
    var confirmReset by remember { mutableStateOf(false) }
    val modes = listOf("跟随系统", "浅色", "深色")
    var themeOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        colors = CardColors(
            if (dark) Color(0xFF242424) else Color.White,
            if (dark) Color.White else Color(0xFF1C1C1E),
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val menuWidth = 180.dp
            val rightOffset = (maxWidth - menuWidth).coerceAtLeast(0.dp)
            Row(
                Modifier.fillMaxWidth().clickable { themeOpen = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrefIcon(Icons.Rounded.Palette)
                Spacer(Modifier.width(10.dp))
                Text("主题", color = fg, fontSize = 16.sp,
                    modifier = Modifier.weight(1f))
                Text(modes[state.themeMode.value.coerceIn(0, 2)],
                    color = sub, fontSize = 14.sp,
                    modifier = Modifier.padding(end = 6.dp))
                Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = null,
                    tint = sub,
                    modifier = Modifier.size(20.dp).rotate(if (themeOpen) 90f else 0f))
            }
            DropdownMenu(
                expanded = themeOpen,
                onDismissRequest = { themeOpen = false },
                offset = DpOffset(rightOffset, (-6).dp),
                modifier = Modifier.width(menuWidth),
                containerColor = cs.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 12.dp,
            ) {
                modes.forEachIndexed { index, label ->
                    val selected = index == state.themeMode.value
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) (if (dark) Color(0xFF3A3A3A) else Color(0xFFE5E5EA)) else Color.Transparent)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                state.setThemeMode(index)
                                themeOpen = false
                            }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, color = fg, fontSize = 15.sp,
                                modifier = Modifier.weight(1f))
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null,
                                    tint = cs.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
        SwitchPreference(
            startAction = { PrefIcon(Icons.Rounded.VisibilityOff) },
            title = "隐藏桌面图标",
            summary = "仍可从微信设置进入",
            checked = state.hideDesktop.value,
            onCheckedChange = state::setHideDesktop,
        )
        SwitchPreference(
            startAction = { PrefIcon(Icons.Rounded.Description) },
            title = "运行日志",
            summary = "记录打开、关闭和页面关键步骤",
            checked = state.logEnabled.value,
            onCheckedChange = state::setLogEnabled,
        )
        val text = log?.read().orEmpty()
        var showLog by remember { mutableStateOf(false) }
        ArrowPreference(
            startAction = { PrefIcon(Icons.Rounded.Article) },
            title = "查看日志",
            summary = if (text.isBlank()) "暂无日志" else "点击查看日志明细",
            onClick = { showLog = true },
        )
        ArrowPreference(
            startAction = { PrefIcon(Icons.Rounded.SystemUpdate) },
            title = "检测更新",
            summary = "打开 GitHub 仓库",
            onClick = {
                ctx.startActivity(Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/x59420/wechat-glass")))
            },
        )

        if (showLog) {
            LogDialog(
                text = text,
                onDismiss = { showLog = false },
                onExport = { payload -> log?.export(payload) },
                onClear = { log?.clear(); showLog = false },
            )
        }
        if (confirmReset) {
            Dialog(onDismissRequest = { confirmReset = false }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(cs.surfaceContainer).padding(20.dp)
                ) {
                    Text("恢复默认？", color = fg, fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold)
                    Text("所有设置会恢复为默认值。", color = sub,
                        fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text("取消", color = Color(0xFFA0A0A8), fontSize = 15.sp,
                            modifier = Modifier.clickable { confirmReset = false }.padding(10.dp))
                        Text("恢复", color = Color(0xFFFF6B6B), fontSize = 15.sp,
                            modifier = Modifier.clickable {
                                state.reset(); confirmReset = false
                            }.padding(10.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LogDialog(
    text: String,
    onDismiss: () -> Unit,
    onExport: (String) -> String?,
    onClear: () -> Unit,
) {
    val lines = text.lines().filter { it.isNotBlank() }
    var selected by remember { mutableStateOf<Int?>(null) }
    var checked by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selecting by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val darkBg = Color(0xFF1C1C1E)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 560.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(darkBg).padding(16.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (selecting) "已选 ${checked.size} 项" else "运行日志",
                    color = Color.White, fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (selecting) {
                    Text("取消", color = Color(0xFFA0A0A8), fontSize = 14.sp,
                        modifier = Modifier.clickable {
                            selecting = false
                            checked = emptySet()
                        }.padding(8.dp))
                }
                Text("导出", color = Color(0xFF6CB4FF), fontSize = 14.sp,
                    modifier = Modifier.clickable {
                        val payload = if (checked.isEmpty()) lines.joinToString("\n")
                        else checked.sorted().joinToString("\n") { lines[it] }
                        val path = onExport(payload)
                        notice = if (path != null) "已导出：$path" else "导出失败"
                    }.padding(8.dp))
                Text("清空", color = Color(0xFFFF6B6B), fontSize = 14.sp,
                    modifier = Modifier.clickable { onClear() }.padding(8.dp))
            }
            if (notice != null) {
                Text(notice!!, color = Color(0xFF8FD18F), fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 6.dp))
            }
            if (lines.isEmpty()) {
                Text("暂无日志", color = Color(0xFFA0A0A8), modifier = Modifier.padding(12.dp))
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    items(lines.size) { index ->
                        val line = lines[index]
                        val day = line.take(5)
                        if (index == 0 || lines[index - 1].take(5) != day) {
                            Text(day, color = Color(0xFF9AA4B2), fontSize = 12.sp,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            if (selecting) {
                                Text(if (index in checked) "☑" else "☐",
                                    color = Color(0xFF9AA4B2), fontSize = 15.sp,
                                    modifier = Modifier.clickable {
                                        checked = if (index in checked) checked - index else checked + index
                                    }.padding(end = 8.dp, top = 4.dp))
                            }
                            Column(Modifier.weight(1f).combinedClickable(
                                onClick = {
                                    if (selecting) {
                                        checked = if (index in checked) checked - index else checked + index
                                    } else {
                                        selected = if (selected == index) null else index
                                    }
                                },
                                onLongClick = {
                                    selecting = true
                                    checked = checked + index
                                },
                            ).padding(vertical = 5.dp)) {
                                Text(line, color = Color(0xFFEDEDF2), fontSize = 13.sp)
                                if (selected == index) {
                                    Text("日期：${line.take(5)}  时间：${line.substring(6).take(8)}\n完整内容：$line",
                                        color = Color(0xFFA9C9FF), fontSize = 12.sp,
                                        modifier = Modifier.padding(top = 5.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(index: Int, ink: Color = Color.Unspecified) {
    val res = when (index) {
        0 -> R.drawable.tab_apps
        1 -> R.drawable.tab_look
        else -> R.drawable.tab_gear
    }
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(res),
            contentDescription = null,
            tint = if (ink == Color.Unspecified) LocalContentColor.current else ink,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SettingsDock(selected: Int, backdrop: top.yukonga.miuix.kmp.blur.Backdrop, dark: Boolean, onSelect: (Int) -> Unit) {
    val tabs = listOf("宿主", "外观", "其它")
    val selectedState = remember { mutableIntStateOf(selected) }
    LaunchedEffect(selected) { selectedState.intValue = selected }
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 40.dp, vertical = 8.dp)) {
        FloatingBottomBar(
            barWidth = null,
            selectedIndex = selectedState.intValue,
            onSelected = {
                selectedState.intValue = it
                onSelect(it)
            },
            backdrop = backdrop,
            tabsCount = tabs.size,
            isBlurEnabled = true,
            barHeight = 64.dp,
            surfaceAlpha = 1f,
            hideSurface = false,
            darkOverride = dark,
            modifier = Modifier.fillMaxWidth(),
        ) { activate, progressValue ->
            tabs.forEachIndexed { index, label ->
                FloatingBottomBarItem(
                    selected = selectedState.intValue == index,
                    onClick = {
                        selectedState.intValue = index
                        onSelect(index)
                    },
                ) {
                    val nearest = progressValue.roundToInt().coerceIn(0, tabs.lastIndex)
                    val ink = if (index == nearest) Color(0xFF3E87F8)
                        else if (dark) Color.White else MiuixTheme.colorScheme.onSurface
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TabIcon(index, ink)
                        Text(label, color = ink, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixSlider(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit, icon: ImageVector) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        PrefIcon(icon)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("$label  ${value}dp", Modifier.padding(bottom = 6.dp),
                color = MiuixTheme.colorScheme.onBackground)
            Slider(
                value = value.toFloat(),
                onValueChange = { onChange(it.toInt().coerceIn(min, max)) },
                valueRange = min.toFloat()..max.toFloat(),
            )
        }
    }
}

@Composable
private fun PrefIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp),
        tint = MiuixTheme.colorScheme.onBackground)
}
