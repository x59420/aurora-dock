package com.aurora.dock

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import com.aurora.dock.iso.SettingsModel
import com.aurora.dock.liquid.LiquidBottomTab
import com.aurora.dock.liquid.LiquidBottomTabs
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/**
 * Aurora Dock 设置（2026-12-16 iOS 规范重设计）：
 * 底部液态 Dock 三格（应用 / 主题 / 日志），应用页大标题用
 * 应用名称，其余页不设大标题（与 Dock 标签重复）；
 * 应用页顶部 LSPosed 状态卡（KernelSU 式实色卡），Dock 实时预览
 * 在主题页（固定四格，无格数切换、无尺寸滑杆）；
 * 顶栏渐变模糊；卡片/按钮实色（不要玻璃），只有 Dock 本体、
 * 预览 Dock 与主题下拉胶囊保留 Kyant 玻璃。
 */
private val Accent = Color(0xFF3E87F8)
private val EnabledDot = Color(0xFF34C759)

private class Palette(val dark: Boolean) {
    val fg = if (dark) Color(0xFFF2F2F7) else Color(0xFF16161A)
    val sub = if (dark) Color(0xFF9A9AA8) else Color(0xFF6E6E7A)
    /** Kyant 容器表面色（与 LiquidBottomTabs containerColor 一致）。 */
    val surface = (if (dark) Color(0xFF121212) else Color(0xFFFAFAFA)).copy(alpha = 0.4f)
    /** 卡片实色（不要玻璃）：深色 iOS 次级底、浅色纯白。 */
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val cardBorder = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f)
    val track = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    // 纯深/浅色背景（iOS 分组底色），不要彩色渐变。
    val scaffold = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val bg = Brush.verticalGradient(listOf(scaffold, scaffold))
}

@Composable
internal fun GlassDockMiuixSettings(
    state: SettingsModel,
    log: LogBridge?,
    onBack: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    LaunchedEffect(tab) { listState.scrollToItem(0) }
    val backdrop = rememberLayerBackdrop()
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
    val pal = remember(dark) { Palette(dark) }
    MiuixTheme(controller = remember(mode, dark) {
        ThemeController(
            colorSchemeMode = mode,
            isDark = dark,
            paletteStyle = ThemePaletteStyle.TonalSpot,
            colorSpec = ThemeColorSpec.Spec2025,
        )
    }) {
        Scaffold(
            containerColor = pal.scaffold,
            bottomBar = { SettingsDock(tab, backdrop, dark) { tab = it } },
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
                // 背景层单独采样：卡片/按钮/顶栏/Dock 的玻璃都模糊它，
                // 内容不进采样层，避免玻璃采到自己。
                Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(pal.bg))
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp,
                        // 大标题紧贴状态栏下方（iOS 大标题位）；顶栏渐变
                        // 模糊带只是边缘覆盖层，不占布局高度——之前预留
                        // 状态栏+72dp，标题被顶下去留出一大截空白。
                        top = WindowInsets.statusBars.asPaddingValues()
                            .calculateTopPadding() + 12.dp,
                        bottom = padding.calculateBottomPadding() + 16.dp,
                    ),
                ) {
                    // 只有应用页有大标题；主题 / 日志页标题与 Dock 标签
                    // 重复，直接进内容。
                    if (tab == 0) item {
                        Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                            Text("Aurora Dock", color = pal.fg, fontSize = 32.sp,
                                fontWeight = FontWeight.SemiBold)
                            Text(
                                "${Hosts.count()} 个应用 · 已启用 " +
                                    "${state.hostsEnabled.value.size} · 点图标开关",
                                color = pal.sub, fontSize = 13.sp,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    item {
                        when (tab) {
                            0 -> HostsPage(state, log, pal)
                            1 -> ThemePage(state, pal, backdrop)
                            else -> LogPage(state, log, pal)
                        }
                    }
                }
                TopGradientBlur(pal, backdrop)
            }
        }
    }
}

/**
 * 顶栏渐变模糊（iOS scroll edge）：状态栏下渐变磨砂带，
 * 内容滚到顶栏下渐隐。玻璃参数与 Kyant 容器一致。
 */
@Composable
private fun TopGradientBlur(pal: Palette, backdrop: Backdrop) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        // 只罩状态栏 + 一小截渐隐边，不罩大标题（静止时标题清晰，
        // 滚动时内容从带下渐隐穿过）。
        Modifier.fillMaxWidth().height(top + 36.dp)
            .drawBackdrop(
                backdrop = backdrop,
                // Kyant lens 只支持圆角形状，RectangleShape 会抛
                // UnsupportedOperationException 导致设置页一开就闪退；
                // 零圆角的 RoundedCornerShape 视觉同矩形且可过 lens。
                shape = { RoundedCornerShape(0.dp) },
                effects = {
                    vibrancy()
                    blur(8f.dp.toPx())
                    lens(24f.dp.toPx(), 24f.dp.toPx())
                },
                onDrawSurface = {
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                pal.scaffold.copy(alpha = 0.62f),
                                pal.scaffold.copy(alpha = 0.28f),
                                Color.Transparent,
                            )
                        )
                    )
                },
            )
    )
}

// ---------------------------------------------------------------- 通用件

@Composable
private fun SolidCard(
    pal: Palette,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(pal.card)
            .border(1.dp, pal.cardBorder, RoundedCornerShape(24.dp))
            .padding(vertical = 6.dp),
        content = content,
    )
}

@Composable
private fun PrefIcon(icon: ImageVector, pal: Palette, tint: Color = pal.fg) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
            .background(Accent.copy(alpha = if (pal.dark) 0.22f else 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector, title: String, summary: String,
    checked: Boolean, pal: Palette, onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrefIcon(icon, pal)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = pal.fg, fontSize = 16.sp)
            if (summary.isNotEmpty()) {
                Text(summary, color = pal.sub, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp))
            }
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = EnabledDot,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = pal.track,
                uncheckedBorderColor = Color.Transparent,
                checkedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun ArrowRow(
    icon: ImageVector, title: String, summary: String,
    pal: Palette, titleColor: Color = pal.fg, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrefIcon(icon, pal, tint = titleColor)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 16.sp)
            if (summary.isNotEmpty()) {
                Text(summary, color = pal.sub, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp))
            }
        }
        Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = null,
            tint = pal.sub, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Divider(pal: Palette) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .height(1.dp).background(pal.cardBorder)
    )
}

/**
 * 主题选择：右边方框显示当前主题，点开往下弹玻璃胶囊选择，
 * 选中项品牌蓝底。胶囊玻璃参数与 Kyant 容器一致。
 */
@Composable
private fun ThemePicker(
    options: List<String>, selected: Int, pal: Palette, backdrop: Backdrop,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrefIcon(Icons.Rounded.Palette, pal)
            Spacer(Modifier.width(12.dp))
            Text("主题", color = pal.fg, fontSize = 16.sp,
                modifier = Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(pal.track)
                    .border(1.dp, pal.cardBorder, RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(options[selected], color = pal.fg, fontSize = 14.sp)
                Icon(
                    if (expanded) Icons.Rounded.KeyboardArrowUp
                    else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "收起主题选择" else "展开主题选择",
                    tint = pal.sub, modifier = Modifier.size(20.dp),
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                Modifier.padding(top = 10.dp).width(168.dp)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(22.dp) },
                        effects = {
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(24f.dp.toPx(), 24f.dp.toPx())
                        },
                        onDrawSurface = { drawRect(pal.surface) },
                    )
                    .padding(4.dp),
            ) {
                options.forEachIndexed { index, label ->
                    val on = index == selected
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(if (on) Accent else Color.Transparent)
                            .clickable { onSelect(index); expanded = false }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, fontSize = 14.sp,
                            color = if (on) Color.White else pal.fg,
                            fontWeight = if (on) FontWeight.SemiBold
                                else FontWeight.Normal,
                            modifier = Modifier.weight(1f))
                        if (on) {
                            Icon(Icons.Rounded.Check, contentDescription = "已选中",
                                tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 应用页

@Composable
private fun HostsPage(state: SettingsModel, log: LogBridge?, pal: Palette) {
    val cats = remember { Hosts.categories().toList() }
    val collapsed = state.collapsedCats.value
    Column {
        LspStatusCard(state, log, pal)
        SolidCard(pal) {
            SwitchRow(
                Icons.Rounded.PowerSettingsNew, "Aurora Dock 总开关",
                "关掉全部应用恢复原生底栏",
                state.enabled.value, pal, state::setEnabled,
            )
            Divider(pal)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PillButton(Icons.Rounded.DoneAll, "全部启用", pal, Modifier.weight(1f)) {
                    state.setAllHosts(true)
                }
                PillButton(Icons.Rounded.Block, "全部关闭", pal, Modifier.weight(1f)) {
                    state.setAllHosts(false)
                }
            }
        }
        cats.forEach { cat ->
            val items = Hosts.hostsOf(cat)
            if (items.isEmpty()) return@forEach
            val open = !collapsed.contains(cat)
            val on = items.count { state.hostsEnabled.value.contains(it) }
            SolidCard(pal) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { state.setCatCollapsed(cat, open) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(cat, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = pal.fg, modifier = Modifier.weight(1f))
                    Text("$on/${items.size}", fontSize = 13.sp, color = pal.sub)
                    Icon(
                        if (open) Icons.Rounded.KeyboardArrowDown
                        else Icons.Rounded.KeyboardArrowRight,
                        contentDescription = if (open) "收起" else "展开",
                        tint = pal.sub,
                        modifier = Modifier.size(20.dp).padding(start = 4.dp),
                    )
                }
                if (open) {
                    items.chunked(4).forEach { rowItems ->
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            rowItems.forEach { pkg ->
                                HostCell(
                                    pkg = pkg,
                                    enabled = state.hostsEnabled.value.contains(pkg),
                                    pal = pal,
                                    modifier = Modifier.weight(1f),
                                ) { state.setHostEnabled(pkg, it) }
                            }
                            repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun PillButton(
    icon: ImageVector, label: String, pal: Palette,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(pal.track)
            .clickable(onClick = onClick).padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = pal.fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = pal.fg, fontSize = 15.sp)
    }
}

/** 宿主图标格：真应用图标 + 绿点（已启用），点按开关；关着的压暗。 */
@Composable
private fun HostCell(
    pkg: String, enabled: Boolean, pal: Palette,
    modifier: Modifier = Modifier, onChange: (Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) {
        runCatching {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(144, 144).asImageBitmap()
        }.getOrNull()
    }
    Column(
        modifier
            .semantics {
                role = Role.Switch
                selected = enabled
                contentDescription = Hosts.label(pkg)
            }
            .clickable { onChange(!enabled) }
            .padding(vertical = 6.dp)
            .alpha(if (enabled) 1f else 0.38f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
            if (bmp != null) {
                Image(
                    bitmap = bmp, contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)),
                )
            } else {
                val accent = Hosts.accent(pkg)
                Box(
                    Modifier.size(54.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (accent != 0) Color(accent) else Accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(Hosts.label(pkg).take(1), color = Color.White,
                        fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (enabled) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(13.dp)
                        .clip(CircleShape).background(EnabledDot)
                        .border(2.dp, if (pal.dark) Color.Black else Color.White,
                            CircleShape)
                )
            }
        }
        Text(
            Hosts.label(pkg), fontSize = 12.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            color = if (enabled) pal.fg else pal.sub,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
        )
    }
}

/**
 * LSPosed 状态卡（KernelSU 式实色卡）：深绿底 + 右下大对勾圆被
 * 卡片边缘裁切。判活靠运行日志——模块在宿主里跑过就会留日志；
 * 没日志不假报已激活，提示去 LSPosed 勾作用域。
 */
@Composable
private fun LspStatusCard(state: SettingsModel, log: LogBridge?, pal: Palette) {
    val ctx = LocalContext.current
    val active = remember(log) { !log?.read().isNullOrBlank() }
    val bg = if (active) Color(0xFF173D2A) else Color(0xFF3A3A3C)
    Box(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .clip(RoundedCornerShape(24.dp)).background(bg)
    ) {
        // 大对勾圆：贴右下、被卡片边缘裁掉一截（KernelSU 同款）。
        Box(
            Modifier.align(Alignment.BottomEnd).offset(x = 34.dp, y = 34.dp)
                .size(132.dp).clip(CircleShape)
                .border(13.dp, if (active) Color(0xFF4ADE80) else Color(0xFF8E8E93),
                    CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null,
                tint = if (active) Color(0xFF4ADE80) else Color(0xFF8E8E93),
                modifier = Modifier.size(62.dp))
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                if (active) "工作中 [LSPosed]" else "未检测到运行 [LSPosed]",
                color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
            )
            Row(
                Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("版本： ${moduleVersionName(ctx)}", color = Color(0xFFD8E6DC),
                    fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (active) "已激活" else "待勾选",
                    color = Color(0xFFD8E6DC), fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            Text(
                if (active) "作用域 ${Hosts.count()} 家应用 · 已启用 " +
                    "${state.hostsEnabled.value.size} 家"
                else "去 LSPosed 勾选作用域后打开任意应用",
                color = Color(0xFFD8E6DC), fontSize = 15.sp,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- 主题页

@Composable
private fun ThemePage(state: SettingsModel, pal: Palette, backdrop: Backdrop) {
    Column {
        DockPreview(pal)
        SolidCard(pal) {
            ThemePicker(
                options = listOf("跟随系统", "浅色", "深色"),
                selected = state.themeMode.value.coerceIn(0, 2),
                pal = pal, backdrop = backdrop,
            ) { state.setThemeMode(it) }
        }
    }
}

// ---------------------------------------------------------------- Dock 预览

/**
 * 实时预览（主题页顶部）：渐变壁纸上摆一颗真 LiquidBottomTabs
 * （同宿主玻璃参数，固定四格、固定显示标签、固定玻璃浓淡），
 * 预览 Dock 本身可点可拖。
 */
@Composable
private fun DockPreview(pal: Palette) {
    var selected by remember { mutableIntStateOf(0) }
    val previewBackdrop = rememberLayerBackdrop()
    val tabs = listOf(
        Icons.Rounded.Home to "首页",
        Icons.Rounded.Group to "朋友",
        Icons.Rounded.ChatBubble to "消息",
        Icons.Rounded.Person to "我",
    )
    val margin = DockPrefs.SIDE_MARGIN_DP
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, pal.cardBorder, RoundedCornerShape(24.dp))
    ) {
        Box(Modifier.fillMaxWidth().height(216.dp)) {
            // 壁纸层：预览 Dock 的 backdrop 采样源，模糊折射的就是它。
            Box(Modifier.fillMaxSize().layerBackdrop(previewBackdrop)) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(
                            listOf(Color(0xFF4A7DFF), Color(0xFF8A5CFF), Color(0xFFFF6E9A))
                        )
                    )
                )
                Box(
                    Modifier.offset(x = 28.dp, y = 30.dp).size(86.dp)
                        .clip(CircleShape).background(Color.White.copy(alpha = 0.28f))
                )
                Box(
                    Modifier.offset(x = 238.dp, y = 18.dp).size(58.dp)
                        .clip(CircleShape).background(Color(0xFFFFD166).copy(alpha = 0.55f))
                )
                Box(
                    Modifier.offset(x = 168.dp, y = 84.dp).size(44.dp)
                        .clip(CircleShape).background(Color.White.copy(alpha = 0.20f))
                )
                Column(Modifier.offset(x = 22.dp, y = 96.dp)) {
                    Box(
                        Modifier.width(118.dp).height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.55f))
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.width(76.dp).height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.38f))
                    )
                }
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = margin.dp)
                    .padding(bottom = (DockPrefs.BOTTOM_GAP_DP + 6).dp)
            ) {
                LiquidBottomTabs(
                    barWidth = null,
                    selectedIndex = selected.coerceIn(0, tabs.lastIndex),
                    onSelected = { selected = it },
                    backdrop = previewBackdrop,
                    tabsCount = tabs.size,
                    isBlurEnabled = true,
                    hideSurface = false,
                    darkOverride = true,
                    contentColor = Color.White,
                    accentOverride = 0xFF3E87F8.toInt(),
                    modifier = Modifier.fillMaxWidth(),
                ) { activate, progressValue, _ ->
                    tabs.forEachIndexed { index, (icon, label) ->
                        LiquidBottomTab(
                            selected = selected == index,
                            onClick = { activate(index) },
                        ) {
                            val nearest = progressValue.roundToInt()
                                .coerceIn(0, tabs.lastIndex)
                            val ink = if (index == nearest) Accent else Color.White
                            Icon(icon, contentDescription = label, tint = ink,
                                modifier = Modifier.size(24.dp))
                            Text(label, color = ink, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 日志页

@Composable
private fun LogPage(state: SettingsModel, log: LogBridge?, pal: Palette) {
    val text = log?.read().orEmpty()
    var showLog by remember { mutableStateOf(false) }
    var showUpload by remember { mutableStateOf(false) }
    SolidCard(pal) {
        SwitchRow(
            Icons.Rounded.Description, "运行日志", "记录打开、关闭和页面关键步骤",
            state.logEnabled.value, pal, state::setLogEnabled,
        )
        Divider(pal)
        ArrowRow(
            Icons.Rounded.Article, "查看日志",
            if (text.isBlank()) "暂无日志" else "点击查看日志明细", pal,
        ) { showLog = true }
        Divider(pal)
        ArrowRow(
            Icons.Rounded.Article, "日志自动上传",
            when {
                state.githubToken.value.isBlank() -> "填一次 GitHub 令牌，日志自动同步到仓库"
                state.logUploadStatus.value.isBlank() -> "已开启，打开软件后自动上传"
                else -> state.logUploadStatus.value
            },
            pal,
        ) { state.refreshLogUploadStatus(); showUpload = true }
    }
    if (showLog) {
        LogDialog(
            text = text,
            onDismiss = { showLog = false },
            onExport = { payload -> log?.export(payload) },
            onClear = { log?.clear(); showLog = false },
        )
    }
    if (showUpload) {
        var tokenDraft by remember { mutableStateOf(state.githubToken.value) }
        SettingsDialog("日志自动上传", pal, onDismiss = { showUpload = false }) {
            Text(
                "打开软件后，运行日志会自动同步到 GitHub 仓库 " +
                    "x59420/aurora-dock 的 logs/device-log.txt，不用再手动导出。" +
                    "令牌只存在本机，不会进仓库。",
                color = pal.sub, fontSize = 14.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
            OutlinedTextField(
                value = tokenDraft,
                onValueChange = { tokenDraft = it },
                label = { Text("GitHub 令牌") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (state.logUploadStatus.value.isBlank()) "尚未上传过"
                else "最近状态：${state.logUploadStatus.value}",
                color = pal.sub, fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DialogButton("取消", pal.sub) { showUpload = false }
                DialogButton("立即上传", Accent) {
                    state.setGithubToken(tokenDraft.trim())
                    state.uploadLogNow()
                }
                DialogButton("保存", Accent) {
                    state.setGithubToken(tokenDraft.trim())
                    showUpload = false
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(
    title: String, pal: Palette, onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(if (pal.dark) Color(0xFF1E1E2E) else Color.White)
                .border(1.dp, pal.cardBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Text(title, color = pal.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun DialogButton(label: String, color: Color, onClick: () -> Unit) {
    Text(label, color = color, fontSize = 15.sp,
        modifier = Modifier.clickable(onClick = onClick).padding(10.dp))
}

private fun moduleVersionName(ctx: Context): String =
    runCatching { ctx.packageManager.getPackageInfo("com.aurora.dock", 0).versionName }
        .getOrNull() ?: "未知"

// ---------------------------------------------------------------- 日志弹窗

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
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 560.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF1C1C1E)).padding(16.dp)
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
                val clipboardCtx = LocalContext.current
                Text("复制", color = Color(0xFF6CB4FF), fontSize = 14.sp,
                    modifier = Modifier.clickable {
                        val payload = if (checked.isEmpty()) lines.joinToString("\n")
                        else checked.sorted().joinToString("\n") { lines[it] }
                        val cm = clipboardCtx.getSystemService(
                            Context.CLIPBOARD_SERVICE)
                            as? android.content.ClipboardManager
                        cm?.setPrimaryClip(
                            android.content.ClipData.newPlainText("aurora-log", payload))
                        notice = "已复制，可直接粘贴发送"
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

// ---------------------------------------------------------------- 底部 Dock

@Composable
private fun TabIcon(index: Int, ink: Color) {
    val res = when (index) {
        0 -> R.drawable.tab_apps
        1 -> R.drawable.tab_theme
        else -> R.drawable.tab_log
    }
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(res),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** 设置页自己的 Dock：三格（应用 / 主题 / 日志），左右留白 40dp 固定。 */
@Composable
private fun SettingsDock(selected: Int, backdrop: Backdrop, dark: Boolean, onSelect: (Int) -> Unit) {
    val tabs = listOf("应用", "主题", "日志")
    val selectedState = remember { mutableIntStateOf(selected) }
    LaunchedEffect(selected) { selectedState.intValue = selected }
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = DockPrefs.SIDE_MARGIN_DP.dp, vertical = 8.dp)
    ) {
        LiquidBottomTabs(
            barWidth = null,
            selectedIndex = selectedState.intValue,
            onSelected = {
                selectedState.intValue = it
                onSelect(it)
            },
            backdrop = backdrop,
            tabsCount = tabs.size,
            isBlurEnabled = true,
            hideSurface = false,
            darkOverride = dark,
            contentColor = if (dark) Color(0xFFEDEDED) else Color(0xFF161616),
            accentOverride = 0xFF3E87F8.toInt(),
            modifier = Modifier.fillMaxWidth(),
        ) { activate, progressValue, _ ->
            tabs.forEachIndexed { index, label ->
                LiquidBottomTab(
                    selected = selectedState.intValue == index,
                    onClick = {
                        selectedState.intValue = index
                        onSelect(index)
                    },
                ) {
                    val nearest = progressValue.roundToInt().coerceIn(0, tabs.lastIndex)
                    val ink = if (index == nearest) Accent
                        else if (dark) Color(0xFFEDEDED) else Color(0xFF161616)
                    TabIcon(index, ink)
                    Text(label, color = ink, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}
