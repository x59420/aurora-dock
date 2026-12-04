package com.aurora.dock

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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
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
import com.aurora.dock.iso.SettingsModel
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
import com.aurora.dock.ksu.FloatingBottomBar
import com.aurora.dock.ksu.FloatingBottomBarItem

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
            // 滚动折叠量：0 = 在顶部（大标题全显），1 = 已经滚进去（顶栏小标题全显）。
            val density = LocalDensity.current
            val collapse by remember(density) {
                derivedStateOf {
                    val idx = listState.firstVisibleItemIndex
                    if (idx > 0) 1f else {
                        val limit = 46f * density.density
                        (listState.firstVisibleItemScrollOffset / limit).coerceIn(0f, 1f)
                    }
                }
            }
            // 顶栏就用状态栏 + 52dp，背景是「采样下面内容 + 高斯模糊」，
            // 和 KernelSU 那套一样：没滚动时整条透明只留大标题，滚起来才落下来。
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val barBg = if (dark) Color(0xFF0D0D0F) else Color(0xFFF7F7F7)
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            Box(Modifier.fillMaxSize().background(if (dark) Color.Black else Color(0xFFF7F7F7)))
            LazyColumn(state = listState, contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = statusTop + 12.dp,
                bottom = padding.calculateBottomPadding() + 12.dp,
            )) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                            .padding(top = 8.dp, bottom = 12.dp)
                            // 大标题随滚动缩小 + 淡出：视觉上就是「落回顶栏」那一下。
                            .graphicsLayer {
                                val s = 1f - 0.16f * collapse
                                scaleX = s
                                scaleY = s
                                alpha = 1f - collapse
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Aurora Dock", color = MiuixTheme.colorScheme.onBackground,
                            fontSize = 32.sp, fontWeight = FontWeight.Normal,
                            modifier = Modifier.weight(1f))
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
            // 顶栏：画在内容之后，采样的是它下面那一层，再叠高斯模糊。
            Box(
                Modifier.align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusTop + 52.dp)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RectangleShape },
                        effects = { blur(18.dp.toPx(), 18.dp.toPx()) },
                        onDrawSurface = { drawRect(barBg.copy(alpha = 0.72f * collapse)) },
                    )
            ) {
                Text(
                    "Aurora Dock",
                    color = MiuixTheme.colorScheme.onBackground,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.BottomStart)
                        .padding(start = 20.dp, bottom = 15.dp)
                        .graphicsLayer { alpha = collapse },
                )
            }
            }
        }
    }
}

/**
 * 宿主自己那个应用图标。拿不到（没装 / 包管理器不给）才退回通用图标，
 * 不再七个 App 全用同一颗。
 */
@Composable
private fun HostIcon(pkg: String) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) {
        runCatching {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, modifier = Modifier.size(28.dp))
    } else {
        PrefIcon(Icons.Rounded.Apps)
    }
}

@Composable
private fun HostsCard(state: SettingsModel, dark: Boolean) {
    // 直接按 Hosts.all() 生成：以后加宿主只改 Hosts 一处，设置页不会再把新应用漏掉。
    val hosts = remember { Hosts.all().toList() }
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        colors = CardColors(
            if (dark) Color(0xFF242424) else Color.White,
            if (dark) Color.White else Color(0xFF1C1C1E),
        ),
    ) {
        hosts.forEachIndexed { index, pkg ->
            SwitchPreference(
                startAction = { HostIcon(pkg) },
                title = Hosts.label(pkg),
                summary = Hosts.desc(pkg),
                checked = state.hostsEnabled.value.contains(pkg),
                onCheckedChange = { state.setHostEnabled(pkg, it) },
            )
        }
        ArrowPreference(
            title = "全部启用",
            summary = "${Hosts.count()} 个宿主一起开",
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
            "尺寸对 7 个宿主同时生效，改完回到 App 一秒内到位。",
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
            summary = "打开 GitHub 发行页",
            onClick = {
                // 以前指向的是已经删掉的 wechat-glass 仓库（点开 404），
                // 现在直接开到当前仓库的 Releases 页。
                ctx.startActivity(Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/x59420/aurora-dock/releases")))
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
            // 和宿主 App 里的 Dock 用同一套着色规则：
            //   · 拖动时被拎起来那一颗 = 高亮色（这里用设置页自己的蓝）；
            //   · 其余跟随内容色（按深浅色给，不再交给主题的 onSurface）。
            // 以前这里没传高亮色，拖动时取样层里只有正文色，看起来就是「拖起来没颜色」。
            contentColor = if (dark) Color(0xFFEDEDED) else Color(0xFF161616),
            accentOverride = 0xFF3E87F8.toInt(),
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
                    val near = index == nearest
                    val accent = Color(0xFF3E87F8.toInt())
                    val ink = if (near) accent
                        else if (dark) Color(0xFFEDEDED) else Color(0xFF161616)
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 1.dp)
                            // 跟手高亮：nearest 就是当前拖动位置，长按拖到哪一颗，
                            // 这颗底色和图标就跟着亮起来（主题蓝），松手停在新的一格。
                            // 以前只有浮起来那一层带颜色，主层永远是正文色，看起来就是"没高亮"。
                            .background(
                                if (near) accent.copy(alpha = if (dark) 0.22f else 0.13f)
                                else Color.Transparent,
                                RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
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
