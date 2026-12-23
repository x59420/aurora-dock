package com.hoverbar.app

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.hoverbar.app.iso.SettingsModel
import com.hoverbar.app.liquid.LiquidBottomTab
import com.hoverbar.app.liquid.LiquidBottomTabs
import com.hoverbar.app.liquid.LocalLiquidBottomTabSample
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Backup
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Log1
import top.yukonga.miuix.kmp.icon.symbol.OuterScreenApps
import top.yukonga.miuix.kmp.icon.symbol.Reply
import top.yukonga.miuix.kmp.icon.symbol.Store
import top.yukonga.miuix.kmp.icon.symbol.SystemPersonalization
import top.yukonga.miuix.kmp.icon.symbol.Video
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixLayerBackdrop
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/**
 * HoverBar 设置：只有 Miuix 一种风格（用户 2026-12-19 定
 * 删液态玻璃风格、界面风格选项一并删，旧配置存了液态玻璃
 * 的升级后直接落 Miuix）。整页按 KernelSU 3.3.2 代码参数/
 * 官方组件对齐：HorizontalPager 四页（应用/主题/日志/关于）
 * 左右翻、每页 LazyColumn 上下滚（内容不足一屏也能上下
 * 拖压弹性回弹：每页独立 MiuixScrollBehavior +
 * overScrollTopAppBar 同 KernelSU 接法），官方
 * GlassTopAppBar 大标题顶栏滚动模糊、GlassDropdownPreference
 * 下拉、GlassDialog 对话框、SwitchPreference/ArrowPreference
 * 行、miuix Card（页面底 scheme.surface、卡面默认
 * surfaceContainer）、Symbol 底栏图标；整套颜色走 scheme，
 * Monet/强调色真生效。
 * 悬浮底栏选项（主题页，用户 2026-12-19 定）：默认 Miuix
 * 官方 GlassNavigationBar（KernelSU 同款参数），可选 HoverBar
 * 自己的 Kyant 玻璃底栏，切换即时生效、持久化。手机预览
 * Dock 仍是真 LiquidBottomTabs（同宿主玻璃参数，胶囊可拖、
 * 容器静态）。
 * 应用页顶部 LSPosed 状态卡（KernelSU 式实色卡，标题
 * 「已激活」）；主题页 KernelSU 主题设置布局（居中手机预览
 * + 主题/悬浮底栏下拉 + Monet 调色盘：默认关，开了出强调
 * 色，选了非默认色才出色彩风格/色彩标准）；关于页真应用
 * 图标 + 名称/一句话（顶部不显示版本）+ 版本/仓库/作者/
 * 开源协议卡 + 更新日志/鸣谢卡（鸣谢行右边不显示名称，
 * 只留箭头），鸣谢点进去新开独立窗口（CreditsActivity，
 * 无 Dock，「鸣谢」大标题顶栏同设置四页、返回 Symbol 箭头
 * finish 回关于页，官方 GitHub
 * 头像 base64 打包 assets 离线可看），外链点按打开浏览器。
 */
private val Accent = Color(0xFF3E87F8)
private val EnabledDot = Color(0xFF34C759)

/**
 * 强调色色板（KernelSU keyColorOptions 同款 15 色，下标 1..15，
 * 0=默认走系统 Monet 种子）。
 */
private val AccentColorValues = listOf(
    0xFFF44336.toInt(), 0xFFE91E63.toInt(), 0xFF9C27B0.toInt(),
    0xFF673AB7.toInt(), 0xFF3F51B5.toInt(), 0xFF2196F3.toInt(),
    0xFF00BCD4.toInt(), 0xFF009688.toInt(), 0xFF4FAF50.toInt(),
    0xFFFFEB3B.toInt(), 0xFFFFC107.toInt(), 0xFFFF9800.toInt(),
    0xFF795548.toInt(), 0xFF607D8F.toInt(), 0xFFFF9CA8.toInt(),
)
private val AccentColorNames = listOf(
    "默认", "红色", "粉色", "紫色", "深紫", "靛青", "蓝色", "青色",
    "青绿", "绿色", "黄色", "琥珀", "橙色", "棕色", "蓝灰", "樱花",
)
/** 色彩风格（KernelSU 同序 8 种；miuix 另有 Content 不在列）。 */
private val PaletteStyles = listOf(
    ThemePaletteStyle.TonalSpot, ThemePaletteStyle.Neutral,
    ThemePaletteStyle.Vibrant, ThemePaletteStyle.Expressive,
    ThemePaletteStyle.Rainbow, ThemePaletteStyle.FruitSalad,
    ThemePaletteStyle.Monochrome, ThemePaletteStyle.Fidelity,
)

/**
 * 设置页调色：整套颜色走 miuix scheme（Monet/强调色生成），
 * accent 用 scheme.primary（悬浮底栏/预览选中色跟强调色走）。
 */
private class Palette(
    val dark: Boolean, val accent: Color,
    val fg: Color, val sub: Color, val scaffold: Color,
) {
    val track = if (dark) Color.White.copy(alpha = 0.10f)
        else Color.Black.copy(alpha = 0.06f)
    val bg = Brush.verticalGradient(listOf(scaffold, scaffold))
}

/** 设置页与鸣谢独立窗口共用的主题/调色计算结果。 */
private class SettingsThemeBundle(
    val pal: Palette,
    val dark: Boolean,
    /** miuix scheme.surface（页面底/顶栏混合色，对齐 KernelSU）。 */
    val schemeSurface: Color,
)

/**
 * 主题/Monet 强调色 → Palette 的整套计算，设置页与鸣谢独立
 * 窗口共用一份，保证两窗口深浅、强调色完全一致（鸣谢窗口
 * 2026-12-18 改独立 Activity 后仍跟设置走）。设置页只有
 * Miuix 一种风格（用户 2026-12-19 定删液态玻璃风格）。
 */
@Composable
private fun SettingsTheme(
    state: SettingsModel,
    content: @Composable (SettingsThemeBundle) -> Unit,
) {
    val dark = when (state.themeMode.value) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    // Monet 调色盘（默认关，同 KernelSU）：开了走 Monet 模式，
    // 强调色选了非默认色就拿它当种子生成整套色，默认走系统种子；
    // 色彩风格/标准只在选了颜色后才出现并生效。
    val monet = state.monetEnabled.value
    val accentIndex = state.accentColor.value.coerceIn(0, AccentColorValues.size)
    val styleIndex = state.colorStyle.value.coerceIn(0, PaletteStyles.lastIndex)
    val specIndex = state.colorSpec.value.coerceIn(0, 1)
    val mode = when (state.themeMode.value) {
        1 -> if (monet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        2 -> if (monet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
        else -> if (monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
    }
    val accentColor = if (monet && accentIndex > 0) {
        Color(AccentColorValues[accentIndex - 1])
    } else Accent
    MiuixTheme(controller = remember(mode, dark, monet, accentIndex, styleIndex, specIndex) {
        ThemeController(
            colorSchemeMode = mode,
            isDark = dark,
            keyColor = if (monet && accentIndex > 0) accentColor else null,
            paletteStyle = PaletteStyles[styleIndex],
            colorSpec = if (specIndex == 1) {
                ThemeColorSpec.Spec2025
            } else ThemeColorSpec.Spec2021,
        )
    }) {
        val scheme = MiuixTheme.colorScheme
        val pal = Palette(
            dark, scheme.primary,
            fg = scheme.onBackground,
            sub = scheme.onSurfaceVariantSummary,
            scaffold = scheme.surface,
        )
        content(SettingsThemeBundle(pal, dark, scheme.surface))
    }
}

/**
 * 弹性过滚接顶栏（同 KernelSU ui/util/TopAppBarScroll.kt）：
 * miuix overScrollVertical 把上下拖压的偏移喂给本页
 * scrollBehavior.state.overscrollOffset，顶栏大标题跟着
 * 拉伸回弹；内容不足一屏时列表本身滚不动，靠这条也能拖。
 */
@Composable
private fun Modifier.overScrollTopAppBar(
    scrollBehavior: top.yukonga.miuix.kmp.basic.ScrollBehavior,
): Modifier {
    val state = scrollBehavior.state
    val onOffsetChanged: (Float) -> Unit =
        remember(state) { { state.overscrollOffset = it } }
    return overScrollVertical(onOffsetChanged = onOffsetChanged)
}

@Composable
internal fun GlassDockMiuixSettings(
    state: SettingsModel,
    log: LogBridge?,
    onBack: () -> Unit,
) {
    // 同 KernelSU MainScreen：HorizontalPager 四页左右翻，
    // 每页自己的 LazyColumn 上下滚，没有固定死的一页。
    val pagerState = rememberPagerState(pageCount = { 4 })
    val tab = pagerState.currentPage
    val scope = rememberCoroutineScope()
    val listStates = listOf(
        rememberLazyListState(), rememberLazyListState(),
        rememberLazyListState(), rememberLazyListState(),
    )
    // 每页独立顶栏滚动行为（同 KernelSU 每页一个
    // MiuixScrollBehavior）：顶栏吃当前页的，列表的弹性过滚
    // 偏移喂回自己那页的 behavior，内容不足一屏也能上下
    // 拖压回弹。
    val scrollBehaviors = listOf(
        MiuixScrollBehavior(), MiuixScrollBehavior(),
        MiuixScrollBehavior(), MiuixScrollBehavior(),
    )
    // 内容层采样（Kyant）：玻璃悬浮底栏模糊滚到它下面的真内容。
    val contentBackdrop = rememberLayerBackdrop()
    // 主题页预览 Dock 按住拖动期间锁页面：Pager 不翻页、
    // LazyColumn 不滚动（预览区 Main pass 后消费移动，双保险），
    // 松手放开；只在按住预览 Dock 时锁，其它区域照常滑。
    var previewPressed by remember { mutableStateOf(false) }
    SettingsTheme(state) { theme ->
        val pal = theme.pal
        val dark = theme.dark
        // miuix 玻璃组件的采样层（miuix-blur 自己的
        // LayerBackdrop）：不支持 RuntimeShader（API<33）时传
        // null，官方组件退回不透明填充（同 KernelSU
        // rememberBlurBackdrop 门控）。采样底色与页面底同色
        // （surface，对齐 KernelSU rememberBlurBackdrop 的
        // backgroundColor 写法）。
        val miuixBlurSupported = remember { isRuntimeShaderSupported() }
        val miuixContentBackdrop =
            rememberMiuixLayerBackdrop(backgroundColor = theme.schemeSurface)
        val miuixGlassBackdrop =
            if (miuixBlurSupported) miuixContentBackdrop else null
        Scaffold(
            containerColor = pal.scaffold,
            // 顶栏用官方 GlassTopAppBar（同 KernelSU
            // SettingsMiuix：progressiveBlur、expandable 大标题、
            // 安全区水平+顶部 inset、defaultWindowInsetsPadding
            // false）。
            topBar = {
                GlassTopAppBar(
                    backdrop = miuixGlassBackdrop,
                    progressiveBlur = true,
                    expandable = true,
                    contentModifier = Modifier
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.captionBar)
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Horizontal)
                        )
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.captionBar)
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top)
                        ),
                    defaultWindowInsetsPadding = false,
                    title = listOf("HoverBar", "主题", "日志", "关于")[tab],
                    scrollBehavior = scrollBehaviors[tab],
                )
            },
            bottomBar = {
                // 悬浮底栏选项（主题页，默认 Miuix）：Miuix =
                // miuix-glass 官方 GlassNavigationBar（KernelSU
                // 同款参数）；玻璃 = HoverBar 自己的 Kyant 玻璃
                // 底栏。切换即时生效。
                if (state.floatingBar.value == 1) {
                    SettingsDock(tab, contentBackdrop, dark, pal.accent) {
                        scope.launch { pagerState.animateScrollToPage(it) }
                    }
                } else {
                    MiuixFloatingBar(tab, miuixGlassBackdrop) {
                        scope.launch { pagerState.animateScrollToPage(it) }
                    }
                }
            },
        ) { padding ->
            Box(
                Modifier.fillMaxSize().layerBackdrop(contentBackdrop)
                    .then(
                        if (miuixBlurSupported) {
                            Modifier.miuixLayerBackdrop(miuixContentBackdrop)
                        } else Modifier
                    )
            ) {
                Box(Modifier.fillMaxSize().background(pal.bg))
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !previewPressed,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 3,
                ) { page ->
                    // 同 KernelSU 每页：LazyColumn fillMaxHeight、
                    // 左右 padding 12dp + 安全区（systemBars∪
                    // captionBar∪displayCutout 水平向）、
                    // contentPadding 吃 Scaffold innerPadding，
                    // overscrollEffect 关（弹性过滚走
                    // overScrollTopAppBar）；scrollEndHaptic +
                    // nestedScroll 接顶栏收起。
                    LazyColumn(
                        state = listStates[page],
                        userScrollEnabled = !previewPressed,
                        modifier = Modifier.fillMaxHeight()
                            .scrollEndHaptic()
                            .overScrollTopAppBar(scrollBehaviors[page])
                            .nestedScroll(
                                scrollBehaviors[page].nestedScrollConnection
                            )
                            .windowInsetsPadding(
                                WindowInsets.systemBars
                                    .union(WindowInsets.captionBar)
                                    .union(WindowInsets.displayCutout)
                                    .only(WindowInsetsSides.Horizontal)
                            )
                            .padding(horizontal = 12.dp),
                        contentPadding = PaddingValues(
                            top = padding.calculateTopPadding(),
                            bottom = padding.calculateBottomPadding(),
                        ),
                        overscrollEffect = null,
                    ) {
                        item {
                            when (page) {
                                0 -> HostsPage(state, log, pal)
                                1 -> ThemePage(state, pal, miuixGlassBackdrop) { previewPressed = it }
                                2 -> LogPage(state, log, pal, miuixGlassBackdrop)
                                else -> AboutMain(pal)
                            }
                            // 末尾留白：卡距 12dp，滚到底最后一张卡
                            // 不贴底栏。
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 通用件

/**
 * 设置卡片：miuix Card 本体（同 KernelSU：页面底
 * scheme.surface 深纯黑/浅 #F7F7F7，卡面默认
 * surfaceContainer，圆角 16dp/内边距 0 吃 miuix 默认值，
 * 顶距 12dp；行内边距由各行自己带）。Monet/强调色下
 * 卡面走 scheme 生成色。
 */
@Composable
private fun StyleCard(
    cornerRadius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        cornerRadius = cornerRadius,
        colors = CardDefaults.defaultColors(
            color = scheme.surfaceContainer,
            contentColor = scheme.onSurfaceContainer,
        ),
        content = content,
    )
}

/** 设置行图标：KernelSU 式无背景 Material 图标（Filled，24dp，无底框）。 */
@Composable
private fun PrefIcon(icon: ImageVector, pal: Palette, tint: Color = pal.fg) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
}

@Composable
private fun SwitchRow(
    icon: ImageVector, title: String, summary: String,
    checked: Boolean, pal: Palette,
    onChange: (Boolean) -> Unit,
) {
    // 官方 SwitchPreference 本体（同 KernelSU 设置页：整行可点
    // 切换、行高/内边距/字号/开关全吃 miuix 默认参数）；行首
    // 图标 padding end 4dp + 组件自带 8dp 间隔。
    SwitchPreference(
        checked = checked,
        onCheckedChange = onChange,
        title = title,
        summary = summary.ifEmpty { null },
        startAction = {
            Box(Modifier.padding(end = 4.dp)) { PrefIcon(icon, pal) }
        },
    )
}

@Composable
private fun ArrowRow(
    icon: ImageVector, title: String, summary: String,
    pal: Palette, titleColor: Color = pal.fg, onClick: () -> Unit,
) {
    // 官方 ArrowPreference 本体（同 KernelSU：右箭头、按压
    // 反馈、行参数全吃 miuix 默认）。
    ArrowPreference(
        title = title,
        summary = summary.ifEmpty { null },
        startAction = {
            Box(Modifier.padding(end = 4.dp)) {
                PrefIcon(icon, pal, tint = titleColor)
            }
        },
        onClick = onClick,
    )
}

/**
 * 选项选择：官方 GlassDropdownPreference 本体（同 KernelSU
 * 设置/主题页）：触发端无框当前值 14sp 灰字 + 上下双箭头，
 * 弹窗锚在右侧当前值+箭头处，尺寸/圆角/玻璃面/动画/选中
 * 打勾全是 miuix-glass 官方参数。
 */
@Composable
private fun OptionPicker(
    icon: ImageVector, title: String,
    options: List<String>, selected: Int, pal: Palette,
    miuixBackdrop: LayerBackdrop?,
    onSelect: (Int) -> Unit,
) {
    GlassDropdownPreference(
        backdrop = miuixBackdrop,
        title = title,
        items = options,
        selectedIndex = selected,
        onSelectedIndexChange = onSelect,
        startAction = {
            Box(Modifier.padding(end = 4.dp)) { PrefIcon(icon, pal) }
        },
    )
}

// ---------------------------------------------------------------- 应用页

/** 应用分类标题图标：miuix Symbol 全线框统一（用户
 * 2026-12-20 定，旧 Messages/Item 实心与 Video/Store
 * 线框混搭），默认字重。 */
@Composable
private fun catIconVector(cat: String): ImageVector = remember(cat) {
    when (cat) {
        "社交" -> MiuixIcons.Symbol.Reply.toImageVector()
        "视频" -> MiuixIcons.Symbol.Video.toImageVector()
        "购物" -> MiuixIcons.Symbol.Store.toImageVector()
        else -> MiuixIcons.Symbol.Backup.toImageVector()
    }
}

@Composable
private fun HostsPage(state: SettingsModel, log: LogBridge?, pal: Palette) {
    val cats = remember { Hosts.categories().toList() }
    // 应用分类默认收起，只记住展开的分类。
    val expandedCats = state.expandedCats.value
    Column {
        LspStatusCard(state, log, pal)
        StyleCard() {
            // 总开关按图标开关，右边不放开关件：点电源图标切换，
            // 图标绿=开、灰=关。
            val masterOn = state.enabled.value
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 56.dp)
                    // 用户定（2026-12-20 20:45）：开关文字
                    // 和分类行一样大小（标题 17sp、副标题
                    // 14sp）；电源按钮放大保留。
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(24.dp)
                        .semantics {
                            role = Role.Switch
                            selected = masterOn
                            contentDescription = "启用液态玻璃 Dock"
                        }
                        .clickable { state.setEnabled(!masterOn) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PowerSettingsNew,
                        contentDescription = null,
                        tint = if (!masterOn) pal.sub else EnabledDot,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("启用液态玻璃 Dock", color = pal.fg, fontSize = 17.sp,
                        fontWeight = FontWeight.Medium)
                    Text(
                        "关掉恢复原生底栏",
                        color = pal.sub, fontSize = 14.sp,
                    )
                }
            }
        }
        // 分类同 KernelSU 设置分组：一张卡里多行 Preference，
        // 不再每类一张药丸卡（卡片看着比 KernelSU 大一圈）。
        StyleCard() {
          cats.forEach { cat ->
            val items = Hosts.hostsOf(cat)
            if (items.isNotEmpty()) {
            val open = expandedCats.contains(cat)
            val on = items.count { state.hostsEnabled.value.contains(it) }
            Column {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { state.setCatExpanded(cat, !open) }
                        .heightIn(min = 56.dp)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 分类图标同设置行图标：24dp、颜色跟随主题，
                    // 与标题间隔同 Preference 行（4+8dp）。
                    Box(Modifier.padding(end = 4.dp)) {
                        PrefIcon(catIconVector(cat), pal)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(cat, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                        color = pal.fg, modifier = Modifier.weight(1f))
                    Text(
                        "$on/${items.size}", fontSize = 14.sp,
                        color = pal.sub,
                    )
                    // 箭头旋转跟抽屉开合同步，不再两图标硬切。
                    val arrowRot by animateFloatAsState(
                        targetValue = if (open) 90f else 0f,
                        animationSpec = spring(
                            dampingRatio = 0.92f, stiffness = 300f),
                        label = "catArrow",
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowRight,
                        contentDescription = if (open) "收起" else "展开",
                        tint = pal.sub,
                        modifier = Modifier.size(16.dp).padding(start = 4.dp)
                            .graphicsLayer { rotationZ = arrowRot },
                    )
                }
                // 应用抽屉开合：高度展开/收起 + 淡入淡出同 spring，
                // 下方分类卡随高度平滑让位，不再整块硬切。
                AnimatedVisibility(
                    visible = open,
                    enter = expandVertically(
                        animationSpec = spring(
                            dampingRatio = 0.92f, stiffness = 300f),
                    ) + fadeIn(spring(dampingRatio = 0.92f, stiffness = 300f)),
                    exit = shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = 0.92f, stiffness = 300f),
                    ) + fadeOut(spring(dampingRatio = 0.92f, stiffness = 300f)),
                ) {
                  Column {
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
        }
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
                        .clip(CircleShape)
                        .background(EnabledDot)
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
 * 卡片边缘裁切。判活靠宿主最近活动时刻（SettingsProvider/广播
 * 兜底判活戳与日志文件 mtime 取新，20 秒内算最近在运行）：
 * 每秒重查，信号过期当场翻回，不设离开前台门。口径说清：
 * 这测的是最近有宿主在用模块，不是 LSPosed 开关本身——开关
 * 拨动不产生信号，启用后打开任意宿主翻已激活，关掉并杀宿主
 * 后信号过期（≤20 秒）翻回未检测。用户不要作用域勾自己，
 * 自钩标记法已撤（2026-12-21）。
 * 按压动画同 KernelSU 卡片的 Tilt：按住哪一角，哪一角就 3D
 * 沉下去，对角作转轴不动（transformOrigin 设在触摸点的对角），
 * 不是整卡缩小。角度上限 ±8°，按卡片尺寸衰减（边越长角度越小，
 * 沉降量不随卡变大而夸张）；回弹 spring(damping 0.6, stiffness
 * 400)，按住时叠一层 alpha 0.10 的黑色遮罩。卡片本身无点击
 * 动作，只给按压反馈；不消费手势，列表滚动照常接管并取消倾斜。
 */
@Composable
private fun LspStatusCard(state: SettingsModel, log: LogBridge?, pal: Palette) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    // 判活：宿主活动信号 20 秒内算最近在运行，每秒重查，过期
    // 当场翻回（去掉离开前台门，分屏/小窗拨开关也翻）。
    fun hostFresh(): Boolean = Status.fresh()
    var active by remember(log) { mutableStateOf(hostFresh()) }
    LaunchedEffect(log) {
        while (true) {
            active = hostFresh()
            delay(1000L)
        }
    }
    val bg = if (active) Color(0xFF1A3825) else Color(0xFF3A3A3C)
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    // 触摸点归一化坐标（-1..1，中心为 0）；松手后保留最后位置
    // 作转轴，角度弹簧归零时对角仍不动，不跳位。
    var touch by remember { mutableStateOf(Offset.Zero) }
    var pressed by remember { mutableStateOf(false) }
    val widthDp = if (cardSize.width > 0) cardSize.width / density else 360f
    val heightDp = if (cardSize.height > 0) cardSize.height / density else 160f
    // ±8° 上限、尺寸衰减：以 240dp 宽 / 160dp 高为满角基准。
    val maxRotY = (8f * 240f / widthDp).coerceIn(2f, 8f)
    val maxRotX = (8f * 160f / heightDp).coerceIn(2f, 8f)
    val tiltSpring = spring<Float>(dampingRatio = 0.6f, stiffness = 400f)
    // 触摸角沉下去：按上边 rotationX 为正（上边后沉），按右边
    // rotationY 为正（右边后沉），其余方向同理取反/同号。
    val rotX by animateFloatAsState(
        targetValue = if (pressed) -touch.y * maxRotX else 0f,
        animationSpec = tiltSpring, label = "lspCardTiltX",
    )
    val rotY by animateFloatAsState(
        targetValue = if (pressed) touch.x * maxRotY else 0f,
        animationSpec = tiltSpring, label = "lspCardTiltY",
    )
    val maskAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.10f else 0f,
        animationSpec = tiltSpring, label = "lspCardMask",
    )
    Box(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .onSizeChanged { cardSize = it }
            .graphicsLayer {
                rotationX = rotX
                rotationY = rotY
                // 转轴在触摸点的对角：对角不动，触摸角沉得最深。
                transformOrigin = TransformOrigin(
                    (1f - touch.x) / 2f, (1f - touch.y) / 2f,
                )
                cameraDistance = 16f * density
            }
            .clip(RoundedCornerShape(16.dp)).background(bg)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun update(pos: Offset) {
                            if (size.width > 0 && size.height > 0) {
                                touch = Offset(
                                    (pos.x / size.width * 2f - 1f)
                                        .coerceIn(-1f, 1f),
                                    (pos.y / size.height * 2f - 1f)
                                        .coerceIn(-1f, 1f),
                                )
                            }
                        }
                        update(down.position)
                        pressed = true
                        // 跟随手指移动改倾斜方向；不消费事件，
                        // 列表滚动接管时收到取消、pressed 落下回弹。
                        var change = down
                        while (change.pressed) {
                            val event = awaitPointerEvent()
                            change = event.changes.firstOrNull {
                                it.id == down.id
                            } ?: break
                            if (change.pressed) update(change.position)
                        }
                        pressed = false
                    }
                }
            }
    ) {
        // 大对勾圆：KernelSU StatusCard 原参数（110dp 图标、
        // 右下 offset 27/31dp 被卡片边缘裁掉一截）。
        Box(
            Modifier.align(Alignment.BottomEnd).offset(x = 27.dp, y = 31.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null,
                tint = if (active) Color(0xFF36D167) else Color(0xFF8E8E93),
                modifier = Modifier.size(110.dp))
        }
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)
        ) {
            Text(
                if (active) "已激活" else "最近未运行 [LSPosed]",
                color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
            )
            Row(
                Modifier.padding(top = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("版本： ${moduleVersionName(ctx)}", color = Color(0xFFD8E6DC),
                    fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (active) "最近在运行" else "待打开应用",
                    color = Color(0xFFB8E8C5), fontSize = 9.sp,
                    fontWeight = FontWeight(750),
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF315D3E))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            Text(
                if (active) "作用域 ${Status.scopeCount()} 家应用 · 已启用 " +
                    "${state.hostsEnabled.value.size} 家 · 最近有应用在用"
                else "确认 LSPosed 已启用并勾选作用域，再打开任意应用",
                color = Color(0xFFD8E6DC), fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        // 按压遮罩：alpha 0.10 黑，弹簧同倾斜一起进出。
        if (maskAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(Color.Black.copy(alpha = maskAlpha))
            )
        }
    }
}

// ---------------------------------------------------------------- 主题页

/**
 * 主题页（KernelSU 主题设置布局，不跳页）：居中手机预览 +
 * 选项卡（主题/悬浮底栏右边无框灰字弹官方下拉弹窗）。
 */
@Composable
private fun ThemePage(
    state: SettingsModel, pal: Palette,
    miuixBackdrop: LayerBackdrop?,
    onPreviewPressedChange: (Boolean) -> Unit,
) {
    Column {
        Box(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            PhonePreview(pal, state.floatingBar.value, onPreviewPressedChange)
        }
        Spacer(Modifier.height(12.dp))
        // 选项卡：主题/悬浮底栏官方下拉；下面是 Monet 调色盘
        // （同 KernelSU）：开关默认关，开了才出强调色，强调色选了
        // 非默认色才出色彩风格/色彩标准，选回默认就收起。
        StyleCard() {
            OptionPicker(
                icon = Icons.Filled.Contrast, title = "主题",
                options = listOf("跟随系统", "浅色", "深色"),
                selected = state.themeMode.value.coerceIn(0, 2),
                pal = pal, miuixBackdrop = miuixBackdrop,
            ) { state.setThemeMode(it) }
            // 悬浮底栏（用户 2026-12-19 定）：默认 Miuix 官方
            // GlassNavigationBar，可选 HoverBar 自己的玻璃底栏，
            // 切换即时生效、持久化。
            OptionPicker(
                icon = Icons.Filled.DisplaySettings, title = "悬浮底栏",
                options = listOf("Miuix", "Liquid"),
                selected = state.floatingBar.value.coerceIn(0, 1),
                pal = pal, miuixBackdrop = miuixBackdrop,
            ) { state.setFloatingBar(it) }
            SwitchRow(
                Icons.Filled.Palette, "启用 Monet 颜色", "",
                state.monetEnabled.value, pal,
                state::setMonetEnabled,
            )
            AnimatedVisibility(visible = state.monetEnabled.value) {
                Column {
                    OptionPicker(
                        icon = Icons.Filled.Edit, title = "强调色",
                        options = AccentColorNames,
                        selected = state.accentColor.value
                            .coerceIn(0, AccentColorNames.lastIndex),
                        pal = pal, miuixBackdrop = miuixBackdrop,
                    ) { state.setAccentColor(it) }
                    AnimatedVisibility(
                        visible = state.accentColor.value > 0
                    ) {
                        Column {
                            OptionPicker(
                                icon = Icons.Filled.Style, title = "色彩风格",
                                options = PaletteStyles.map { it.name },
                                selected = state.colorStyle.value
                                    .coerceIn(0, PaletteStyles.lastIndex),
                                pal = pal, miuixBackdrop = miuixBackdrop,
                            ) { state.setColorStyle(it) }
                            OptionPicker(
                                icon = Icons.Filled.Tune, title = "色彩标准",
                                options = listOf("SPEC_2021", "SPEC_2025"),
                                selected = state.colorSpec.value
                                    .coerceIn(0, 1),
                                pal = pal, miuixBackdrop = miuixBackdrop,
                            ) { state.setColorSpec(it) }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 手机预览

/**
 * 手机预览（主题页顶部，KernelSU 主题设置同款手机框）：细描边
 * 圆角手机框里是渐变壁纸屏，底部预览跟随悬浮底栏选项
 * （floating_bar_style）：选 Miuix 显示官方 GlassNavigationBar
 * 预览，选玻璃显示真 LiquidBottomTabs（同宿主玻璃参数），
 * 切换即时跟随；固定四格、固定显示标签，点按切格、玻璃
 * 胶囊可拖动（同真机）；容器静态（staticContainer）——按住
 * 拖动时整条 Dock 不缩放不位移，胶囊自身按压放大/高光保留。
 * 按住预览底栏期间锁页面滑动（回调上层禁 Pager 翻页与列表
 * 滚动 + 本区 Main pass 后消费移动事件，松手放开），拖
 * Dock 不再连带滑界面。壁纸深浅随设置主题。
 */
@Composable
private fun PhonePreview(
    pal: Palette,
    floatingBarStyle: Int,
    onPreviewPressedChange: (Boolean) -> Unit,
) {
    var selected by remember { mutableIntStateOf(0) }
    val previewBackdrop = rememberLayerBackdrop()
    // Miuix 预览的采样层（miuix-blur 自己的 LayerBackdrop，
    // 同设置底栏门控：不支持 RuntimeShader 时传 null 不透明）。
    val previewMiuixBackdrop =
        rememberMiuixLayerBackdrop(backgroundColor = pal.scaffold)
    val previewMiuixGlassBackdrop =
        if (remember { isRuntimeShaderSupported() }) {
            previewMiuixBackdrop
        } else null
    val tabs = listOf(
        Icons.Rounded.Home to "首页",
        Icons.Rounded.Group to "朋友",
        Icons.Rounded.ChatBubble to "消息",
        Icons.Rounded.Person to "我",
    )
    Box(
        Modifier.width(196.dp).height(356.dp)
            .border(
                1.dp,
                pal.fg.copy(alpha = 0.35f),
                RoundedCornerShape(36.dp),
            )
            .padding(10.dp)
    ) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp))) {
            // 壁纸层：预览 Dock 的 backdrop 采样源，模糊折射的就是它。
            Box(
                Modifier.fillMaxSize().layerBackdrop(previewBackdrop)
                    .miuixLayerBackdrop(previewMiuixBackdrop)
            ) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(
                            if (pal.dark) listOf(
                                Color(0xFF2B3A67), Color(0xFF5B3A8E),
                                Color(0xFF8E3A5B),
                            ) else listOf(
                                Color(0xFF4A7DFF), Color(0xFF8A5CFF),
                                Color(0xFFFF6E9A),
                            )
                        )
                    )
                )
                Box(
                    Modifier.offset(x = 18.dp, y = 24.dp).size(64.dp)
                        .clip(CircleShape).background(Color.White.copy(alpha = 0.28f))
                )
                Box(
                    Modifier.offset(x = 112.dp, y = 14.dp).size(44.dp)
                        .clip(CircleShape).background(Color(0xFFFFD166).copy(alpha = 0.55f))
                )
                Box(
                    Modifier.offset(x = 76.dp, y = 70.dp).size(34.dp)
                        .clip(CircleShape).background(Color.White.copy(alpha = 0.20f))
                )
                Column(Modifier.offset(x = 16.dp, y = 92.dp)) {
                    Box(
                        Modifier.width(84.dp).height(9.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.55f))
                    )
                    Spacer(Modifier.height(7.dp))
                    Box(
                        Modifier.width(56.dp).height(9.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.38f))
                    )
                }
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    // 照 Liquid 的算法：预览栏宽和左右留白都按
                    // 同一比例缩实际栏。Liquid 实际名义宽 276dp、
                    // 预览宽 160dp，缩放 160/276≈0.58；Miuix
                    // 实际栏宽约 346dp（屏宽约 394dp 减左右
                    // 24dp），预览宽 154dp、留白 11dp，缩放
                    // 154/346≈0.445，留白 24×0.445≈11dp。
                    // Liquid 预览参数不变。
                    .padding(
                        horizontal = if (floatingBarStyle == 1) 8.dp else 11.dp,
                        vertical = 8.dp,
                    )
                    // 按住预览底栏锁页面：down 在 Initial pass
                    // 先回调上层禁 Pager 翻页/LazyColumn 滚动
                    // （长按拖动时锁已生效，页面不跟着滑），
                    // 松手放开。移动事件只在 Main pass 消费：
                    // Main 自下而上，底栏先处理拖动、这里后
                    // 消费挡上层。旧版 Initial pass 消费移动，
                    // Miuix 官方底栏拖动循环见 change.isConsumed
                    // 立刻退出（GlassNavigationBar 源码），长按
                    // 拖动被吃掉；玻璃胶囊的自定义拖动容忍已
                    // 消费位移才没暴露。两种预览统一 Main 消费。
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(
                                false, PointerEventPass.Initial,
                            )
                            onPreviewPressedChange(true)
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(
                                        PointerEventPass.Main,
                                    )
                                    event.changes.forEach { change ->
                                        if (change.positionChange() !=
                                            Offset.Zero
                                        ) {
                                            change.consume()
                                        }
                                    }
                                    if (event.changes.none {
                                            it.pressed
                                        }
                                    ) break
                                }
                            } finally {
                                onPreviewPressedChange(false)
                            }
                        }
                    }
            ) {
                // 手机框内宽只剩约 160dp，Dock 若按真机 64dp 高硬塞，
                // 胶囊会被挤成竖椭圆（截图变形根因）。按真机四格宽
                // 约 276dp 等比缩密度渲染：宽高、图标、文字、模糊
                // 一起缩，比例与真机一致；采样坐标是 px，不受影响。
                // Liquid 没问题的原因：密度缩放 0.58 正好等于
                // 预览宽 160dp 除以实际名义宽 276dp，栏高、
                // 图标、文字、格宽全是实际栏的等比微缩。
                // Miuix 照此对齐：缩放 0.445 = 预览宽 154dp
                // 除以实际栏宽约 346dp，高 54×0.445≈24dp，
                // 高宽比约 15.6% 和实际一致，图标文字等比
                // 缩小不挤压。上一版 0.50 配 172dp 宽、只留
                // 2dp，几乎贴满手机框，所以仍显高。
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        baseDensity.density *
                            if (floatingBarStyle == 1) 0.58f else 0.445f,
                        baseDensity.fontScale,
                    )
                ) {
                if (floatingBarStyle == 1) {
                LiquidBottomTabs(
                    barWidth = null,
                    selectedIndex = selected.coerceIn(0, tabs.lastIndex),
                    onSelected = { selected = it },
                    backdrop = previewBackdrop,
                    tabsCount = tabs.size,
                    isBlurEnabled = true,
                    hideSurface = false,
                    darkOverride = pal.dark,
                    contentColor = Color.White,
                    accentOverride = pal.accent.toArgb(),
                    staticContainer = true,
                    modifier = Modifier.fillMaxWidth(),
                ) { activate, progressValue, _ ->
                    tabs.forEachIndexed { index, (icon, label) ->
                        LiquidBottomTab(
                            selected = selected == index,
                            onClick = { activate(index) },
                        ) {
                            // 同应用 Dock：取样层全格按强调色画，胶囊
                            // 裁到哪、哪部分变色（照一半显一半）；
                            // 主层全格原色，不再整格跳变。
                            val sampled = LocalLiquidBottomTabSample.current
                            val ink = if (sampled) pal.accent else Color.White
                            Icon(icon, contentDescription = label, tint = ink,
                                modifier = Modifier.size(24.dp))
                            Text(label, color = ink, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
                        }
                    }
                }
                } else {
                    // Miuix 预览：官方 GlassNavigationBar 本体，
                    // 同四格标签/选中态，采样预览壁纸。
                    MiuixCoverageNavigationBar(
                        items = tabs.map { (icon, label) ->
                            GlassNavigationItem(
                                icon = icon,
                                label = label,
                            )
                        },
                        selected = selected
                            .coerceIn(0, tabs.lastIndex),
                        onSelect = { selected = it },
                        backdrop = previewMiuixGlassBackdrop,
                        // 官方栏自带导航栏底部内边距：预览缩放密度
                        // 0.445 下那份内边距按 px 换算放大一倍多，
                        // 栏被撑成双倍高（02:28「还是和实际不一
                        // 样」）；硬锁 height(54.dp) 又把内容压扁
                        // 只剩一条线（04:35 截图）。预览关掉内边
                        // 距、撤高度锁：栏高=官方 54dp×0.445，
                        // 与实际栏高宽比一致，四格图标文字完整。
                        defaultWindowInsetsPadding = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 日志页

/**
 * 日志页：查看日志/日志自动上传两个弹窗都用官方 GlassDialog
 * 本体（同 KernelSU ModalGlassDialog），配色走 scheme。
 */
@Composable
private fun LogPage(
    state: SettingsModel, log: LogBridge?, pal: Palette,
    miuixBackdrop: LayerBackdrop?,
) {
    val text = log?.read().orEmpty()
    var showLog by remember { mutableStateOf(false) }
    var showUpload by remember { mutableStateOf(false) }
    var showLogApps by remember { mutableStateOf(false) }
    StyleCard() {
        SwitchRow(
            Icons.Filled.Description, "运行日志", "记录打开、关闭和页面关键步骤",
            state.logEnabled.value, pal, state::setLogEnabled,
        )
        // 按家开关（2026-12-23 用户定）：哪家出问题单独开哪家、修完关掉。
        // 警告 / 错误不受这里限制，始终记录。
        ArrowRow(
            Icons.Filled.Description, "只记这几家",
            if (state.logApps.value.isEmpty()) "未选：详细日志按上面的总开关记全部"
            else "已选 ${state.logApps.value.size} 家：只记这几家的详细日志",
            pal,
        ) { showLogApps = true }
        ArrowRow(
            Icons.AutoMirrored.Filled.Article, "查看日志",
            if (text.isBlank()) "暂无日志" else "点击查看日志明细", pal,
        ) { showLog = true }
        ArrowRow(
            Icons.AutoMirrored.Filled.Article, "日志手动上传",
            when {
                state.githubToken.value.isBlank() -> "填一次 GitHub 令牌，点立即上传同步到仓库"
                state.logUploadStatus.value.isBlank() -> "点立即上传，日志同步到仓库"
                else -> state.logUploadStatus.value
            },
            pal,
        ) {
            state.refreshLogUploadStatus()
            showUpload = true
        }
    }
    SettingsDialog(
        "只记这几家", show = showLogApps, backdrop = miuixBackdrop,
        onDismiss = { showLogApps = false },
    ) { close ->
        Text(
            "详细日志只记勾选的宿主；警告和错误不受影响，始终记录。" +
                "一个都不勾 = 按上面的总开关记录全部。",
            color = pal.sub, fontSize = 13.sp,
            modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
        Hosts.all().toList().chunked(4).forEach { rowItems ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                rowItems.forEach { pkg ->
                    HostCell(
                        pkg = pkg,
                        enabled = state.logApps.value.contains(pkg),
                        pal = pal,
                        modifier = Modifier.weight(1f),
                    ) { state.setLogApp(pkg, it) }
                }
                repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        GlassDialogButton(
            onClick = { close() },
            modifier = Modifier.fillMaxWidth(),
            role = GlassDialogButtonRole.Primary,
            insideMargin = PaddingValues(horizontal = 8.dp),
        ) { Text("完成", fontSize = 15.sp, maxLines = 1, softWrap = false) }
    }
    LogDialog(
        show = showLog,
        text = text,
        pal = pal,
        backdrop = miuixBackdrop,
        onDismiss = { showLog = false },
        onExport = { payload -> log?.export(payload) },
        onClear = { log?.clear() },
    )
    SettingsDialog(
        "日志手动上传", show = showUpload, backdrop = miuixBackdrop,
        onDismiss = { showUpload = false },
    ) { close ->
        val scheme = MiuixTheme.colorScheme
        UploadDialogContent(
            state, pal.sub, close,
            normalButtonColor = scheme.onBackground,
            primaryButtonColor = scheme.onPrimary,
        )
    }
}

/** 日志自动上传弹窗内容：官方 GlassTextField + GlassDialogButton
 * （同 KernelSU 对话框，参数全官方）。 */
@Composable
private fun UploadDialogContent(
    state: SettingsModel, subColor: Color,
    onClose: () -> Unit,
    normalButtonColor: Color,
    primaryButtonColor: Color,
) {
    var tokenDraft by remember { mutableStateOf(state.githubToken.value) }
    Text(
        "点立即上传，运行日志同步到 GitHub 仓库 " +
            "x59420/hoverbar 的 logs/device-log.txt，不会自动上传。" +
            "令牌只存在本机，不会进仓库。",
        color = subColor, fontSize = 14.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
    GlassTextField(
        value = tokenDraft,
        onValueChange = { tokenDraft = it },
        label = "GitHub 令牌",
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        if (state.logUploadStatus.value.isBlank()) "尚未上传过"
        else "最近状态：${state.logUploadStatus.value}",
        color = subColor, fontSize = 13.sp,
        modifier = Modifier.padding(top = 10.dp))
    Spacer(Modifier.height(8.dp))
    // 三个动作等宽、间距 12dp，Normal/Primary 角色色吃官方参数。
    // 按钮内边距官方默认左右各 24dp，三等宽时「立即上传」四字
    // 加内边距超按钮宽被折成两行（0.2.52 截图）；三钮统一改
    // 左右 8dp + 文字单行不折。
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        GlassDialogButton(
            onClick = { onClose() },
            modifier = Modifier.weight(1f),
            insideMargin = PaddingValues(horizontal = 8.dp),
        ) { Text("取消", color = normalButtonColor, fontSize = 15.sp, maxLines = 1, softWrap = false) }
        Spacer(Modifier.width(12.dp))
        GlassDialogButton(
            onClick = {
                state.setGithubToken(tokenDraft.trim())
                state.uploadLogNow()
            },
            modifier = Modifier.weight(1f),
            insideMargin = PaddingValues(horizontal = 8.dp),
        ) { Text("立即上传", color = normalButtonColor, fontSize = 15.sp, maxLines = 1, softWrap = false) }
        Spacer(Modifier.width(12.dp))
        GlassDialogButton(
            onClick = {
                state.setGithubToken(tokenDraft.trim())
                onClose()
            },
            modifier = Modifier.weight(1f),
            role = GlassDialogButtonRole.Primary,
            insideMargin = PaddingValues(horizontal = 8.dp),
        ) { Text("保存", color = primaryButtonColor, fontSize = 15.sp, maxLines = 1, softWrap = false) }
    }
}

/** 对话框：官方 GlassDialog 本体（同 KernelSU
 * ModalGlassDialog，标题/边距/位置/遮罩全官方参数）。 */
@Composable
private fun SettingsDialog(
    title: String, show: Boolean, backdrop: LayerBackdrop?,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    GlassDialog(
        backdrop = backdrop,
        show = show,
        title = title,
        onDismissRequest = onDismiss,
    ) {
        Column { content(onDismiss) }
    }
}

private fun moduleVersionName(ctx: Context): String =
    runCatching { ctx.packageManager.getPackageInfo("com.hoverbar.app", 0).versionName }
        .getOrNull() ?: "未知"

// ---------------------------------------------------------------- 日志弹窗

/** 查看日志弹窗配色（走 scheme）。 */
private class LogDialogColors(
    val title: Color, val sub: Color, val line: Color,
    val accent: Color, val danger: Color, val notice: Color,
)

/** 查看日志：官方 GlassDialog 本体，配色走 scheme。 */
@Composable
private fun LogDialog(
    show: Boolean,
    text: String,
    pal: Palette,
    backdrop: LayerBackdrop?,
    onDismiss: () -> Unit,
    onExport: (String) -> String?,
    onClear: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    GlassDialog(
        backdrop = backdrop,
        show = show,
        onDismissRequest = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            LogDialogContent(
                text,
                LogDialogColors(
                    title = scheme.onSurfaceContainer,
                    sub = scheme.onSurfaceVariantSummary,
                    line = scheme.onSurfaceContainer,
                    accent = scheme.primary,
                    danger = scheme.error,
                    notice = if (pal.dark) Color(0xFF8FD18F)
                        else Color(0xFF2E7D32),
                ),
                onExport, onClear = { onClear(); onDismiss() },
            )
        }
    }
}

/** 查看日志内容本体。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.LogDialogContent(
    text: String,
    colors: LogDialogColors,
    onExport: (String) -> String?,
    onClear: () -> Unit,
) {
    // 查看倒序：最新在最上面（用户 2026-12-20 01:27 定）。
    // 导出/复制仍按原时间顺序，checked 是倒序下标，取时翻回。
    val chronological = text.lines().filter { it.isNotBlank() }
    val lines = chronological.asReversed()
    var selected by remember { mutableStateOf<Int?>(null) }
    var checked by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selecting by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (selecting) "已选 ${checked.size} 项" else "运行日志",
            color = colors.title, fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (selecting) {
            Text("取消", color = colors.sub, fontSize = 14.sp,
                modifier = Modifier.clickable {
                    selecting = false
                    checked = emptySet()
                }.padding(8.dp))
        }
        Text("导出", color = colors.accent, fontSize = 14.sp,
            modifier = Modifier.clickable {
                val payload = if (checked.isEmpty()) chronological.joinToString("\n")
                else checked.sortedDescending().joinToString("\n") { lines[it] }
                val path = onExport(payload)
                notice = if (path != null) "已导出：$path" else "导出失败"
            }.padding(8.dp))
        val clipboardCtx = LocalContext.current
        Text("复制", color = colors.accent, fontSize = 14.sp,
            modifier = Modifier.clickable {
                val payload = if (checked.isEmpty()) chronological.joinToString("\n")
                else checked.sortedDescending().joinToString("\n") { lines[it] }
                val cm = clipboardCtx.getSystemService(
                    Context.CLIPBOARD_SERVICE)
                    as? android.content.ClipboardManager
                cm?.setPrimaryClip(
                    android.content.ClipData.newPlainText("hoverbar-log", payload))
                notice = "已复制，可直接粘贴发送"
            }.padding(8.dp))
        Text("清空", color = colors.danger, fontSize = 14.sp,
            modifier = Modifier.clickable { onClear() }.padding(8.dp))
    }
    if (notice != null) {
        Text(notice!!, color = colors.notice, fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 6.dp))
    }
    if (lines.isEmpty()) {
        Text("暂无日志", color = colors.sub, modifier = Modifier.padding(12.dp))
    } else {
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            items(lines.size) { index ->
                val line = lines[index]
                val day = line.take(5)
                if (index == 0 || lines[index - 1].take(5) != day) {
                    Text(day, color = colors.sub, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    if (selecting) {
                        Text(if (index in checked) "☑" else "☐",
                            color = colors.sub, fontSize = 15.sp,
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
                        Text(line, color = colors.line, fontSize = 13.sp)
                        if (selected == index) {
                            Text("日期：${line.take(5)}  时间：${line.substring(6).take(8)}\n完整内容：$line",
                                color = colors.accent, fontSize = 12.sp,
                                modifier = Modifier.padding(top = 5.dp))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 关于页

/** 外链打开浏览器（仓库/协议/更新日志/鸣谢主页，用户点按才跳）。 */
private fun openUrl(ctx: Context, url: String) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

/**
 * 关于页（预览定版）：居中真应用图标 + HoverBar（顶部不显示版本）+
 * 一句话介绍；第一张卡 版本/仓库/作者/开源协议，第二张卡
 * 更新日志/鸣谢；底部「个人项目 · 非官方 · 非商业」。鸣谢点进去新开独立窗口
 * （CreditsActivity，用户 2026-12-18 定：改为新窗口、不要有
 * Dock），头像是五家官方 GitHub 头像以 base64 文本打包在
 * app/assets/credits（Kyant0 / big-dictator / aikavvak12una / YuKongA / LSPosed，离线可看，
 * 不联网拉图）；每行点按打开对应 GitHub。
 */
/** 关于页卡：官方 GlassCard（同 KernelSU About：圆角/内边距
 * 吃 GlassCard 默认、面色 surfaceContainer）。 */
@Composable
private fun AboutCard(content: @Composable ColumnScope.() -> Unit) {
    val scheme = MiuixTheme.colorScheme
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        colors = GlassCardDefaults.colors(
            color = scheme.surfaceContainer,
        ),
        content = content,
    )
}

@Composable
private fun AboutMain(pal: Palette) {
    val ctx = LocalContext.current
    val version = remember { moduleVersionName(ctx) }
    val icon = remember {
        runCatching {
            ctx.packageManager.getApplicationIcon("com.hoverbar.app")
                .toBitmap(288, 288).asImageBitmap()
        }.getOrNull()
    }
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(12.dp))
        if (icon != null) {
            Image(
                icon, contentDescription = "HoverBar",
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .size(88.dp).clip(RoundedCornerShape(24.dp)),
            )
        }
        Text(
            "HoverBar", color = pal.fg, fontSize = 35.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 12.dp, bottom = 5.dp),
        )
        Text(
            "用液态玻璃 Dock 替换应用的原生底栏",
            color = pal.sub, fontSize = 14.sp, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        AboutCard {
            AboutRow("版本", version, pal, arrow = false) {}
            AboutRow("仓库", "github.com/x59420/hoverbar", pal) {
                openUrl(ctx, "https://github.com/x59420/hoverbar")
            }
            AboutRow("作者", "x59420", pal, arrow = false) {}
            AboutRow("开源协议", "Apache-2.0", pal) {
                openUrl(
                    ctx,
                    "https://github.com/x59420/hoverbar/blob/main/LICENSE",
                )
            }
        }
        AboutCard {
            AboutRow("更新日志", "", pal) {
                openUrl(ctx, "https://github.com/x59420/hoverbar/releases")
            }
            // 鸣谢行右边不显示名称（用户定），只留箭头；点按新开
            // 独立窗口（无 Dock），返回 finish 回本页。
            AboutRow("鸣谢", "", pal) {
                runCatching {
                    ctx.startActivity(Intent(ctx, CreditsActivity::class.java))
                }
            }
        }
        Text(
            "个人项目 · 非官方 · 非商业",
            color = pal.sub, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 12.dp, bottom = 12.dp),
        )
    }
}

/** 关于页行：官方行组件（同 KernelSU About 的 ArrowPreference；
 * 无箭头行用 BasicComponent 本体，右值走 endActions）。 */
@Composable
private fun AboutRow(
    title: String, value: String, pal: Palette,
    arrow: Boolean = true, onClick: () -> Unit,
) {
    if (arrow) {
        ArrowPreference(
            title = title,
            endActions = {
                if (value.isNotEmpty()) {
                    Text(
                        value, color = pal.sub, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            onClick = onClick,
        )
    } else {
        BasicComponent(
            title = title,
            endActions = {
                Text(
                    value, color = pal.sub, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            },
        )
    }
}

/**
 * 鸣谢独立窗口根组合（CreditsActivity，用户 2026-12-18 定：
 * 改为新窗口、不要有 Dock）：「鸣谢」大标题顶栏同设置四页
 * （官方 GlassTopAppBar：expandable 大标题、滚动收起、顶栏
 * 渐进模糊；返回 Symbol 箭头在顶栏 navigationIcon，同
 * KernelSU 子页接法），下面是鸣谢列表，没有底部四格 Dock。
 * 主题/强调色走与设置页同一套 SettingsTheme 计算，两窗口
 * 外观一致。返回（顶栏箭头或系统返回键/手势）finish 回
 * 设置关于页。
 */
@Composable
internal fun GlassDockCredits(state: SettingsModel, onBack: () -> Unit) {
    // 弹性过滚同设置四页接法：独立 scrollBehavior +
    // overScrollTopAppBar + nestedScroll，内容不足一屏也能
    // 上下拖压回弹，偏移喂顶栏大标题拉伸。
    val scrollBehavior = MiuixScrollBehavior()
    SettingsTheme(state) { theme ->
        val pal = theme.pal
        // miuix 玻璃顶栏采样层，同设置页门控：不支持
        // RuntimeShader（API<33）时传 null 退不透明。
        val miuixBlurSupported = remember { isRuntimeShaderSupported() }
        val miuixContentBackdrop =
            rememberMiuixLayerBackdrop(backgroundColor = theme.schemeSurface)
        val miuixGlassBackdrop =
            if (miuixBlurSupported) miuixContentBackdrop else null
        Scaffold(
            containerColor = pal.scaffold,
            topBar = {
                GlassTopAppBar(
                    backdrop = miuixGlassBackdrop,
                    progressiveBlur = true,
                    expandable = true,
                    contentModifier = Modifier
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.captionBar)
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Horizontal)
                        )
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.captionBar)
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top)
                        ),
                    defaultWindowInsetsPadding = false,
                    title = "鸣谢",
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        // 返回箭头同 KernelSU 的 miuix Symbol
                        // 图标（ChevronBackward，28dp，玻璃圆钮，
                        // 与设置底栏同风格）。
                        GlassIconButton(onClick = onBack) {
                            Icon(
                                imageVector = MiuixIcons.Symbol
                                    .ChevronBackward.toImageVector(),
                                contentDescription = "返回",
                                tint = pal.fg,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    },
                )
            },
        ) { padding ->
            Box(
                Modifier.fillMaxSize()
                    .then(
                        if (miuixBlurSupported) {
                            Modifier.miuixLayerBackdrop(miuixContentBackdrop)
                        } else Modifier
                    )
            ) {
                Box(Modifier.fillMaxSize().background(pal.bg))
                Column(
                    Modifier.fillMaxSize()
                        .scrollEndHaptic()
                        .overScrollTopAppBar(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .verticalScroll(
                            rememberScrollState(), overscrollEffect = null,
                        )
                        .windowInsetsPadding(
                            WindowInsets.systemBars
                                .union(WindowInsets.captionBar)
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 12.dp)
                        .padding(
                            top = padding.calculateTopPadding(),
                            bottom = WindowInsets.navigationBars
                                .asPaddingValues()
                                .calculateBottomPadding() + 16.dp,
                        )
                ) {
                    CreditsPage(pal)
                }
            }
        }
    }
}

/**
 * 鸣谢列表：头像 + 名称 + 用途，点行打开对应 GitHub。
 * 「鸣谢」大标题和返回箭头在顶栏（GlassDockCredits），
 * 本页在独立窗口里（无 Dock），返回 finish 回关于页。
 */
@Composable
private fun CreditsPage(pal: Palette) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        StyleCard() {
            CreditRow(
                "credits/kyant0.b64", "Kyant0",
                "AndroidLiquidGlass · 玻璃渲染", pal,
            ) { openUrl(ctx, "https://github.com/Kyant0/AndroidLiquidGlass") }
            CreditRow(
                "credits/liquidtab.b64", "big-dictator",
                "LiquidTab · 抖音页面适配", pal,
            ) { openUrl(ctx, "https://github.com/big-dictator/LiquidTab") }
            CreditRow(
                "credits/tieba.b64", "aikavvak12una",
                "ForbidAd4TieBa · 贴吧加号搬位", pal,
            ) { openUrl(ctx, "https://github.com/aikavvak12una/ForbidAd4TieBa") }
            CreditRow(
                "credits/miuix.b64", "Miuix",
                "YuKongA · compose-miuix-ui 设置页 UI", pal,
            ) { openUrl(ctx, "https://github.com/yukonga") }
            CreditRow(
                "credits/lsposed.b64", "LSPosed",
                "Xposed 框架", pal,
            ) { openUrl(ctx, "https://github.com/LSPosed/LSPosed") }
        }
    }
}

@Composable
private fun CreditRow(
    avatarAsset: String, name: String, summary: String, pal: Palette,
    onClick: () -> Unit,
) {
    // 头像官方原图以 base64 文本存 assets（快照推送只收 UTF-8，二进制 jpg 推不上去），离线解码
    val ctx = LocalContext.current
    val avatar = remember(avatarAsset) {
        runCatching {
            val bytes = Base64.decode(
                ctx.assets.open(avatarAsset).bufferedReader().readText(), Base64.DEFAULT,
            )
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    ArrowPreference(
        title = name,
        summary = summary,
        startAction = {
            Box(Modifier.padding(end = 4.dp)) {
                if (avatar != null) {
                    Image(
                        bitmap = avatar,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(CircleShape),
                    )
                } else {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(pal.track)
                    )
                }
            }
        },
        onClick = onClick,
    )
}

// ---------------------------------------------------------------- 底部 Dock

/** 底栏四格 Symbol 图标（同 KernelSU 底栏，应用格同它的
 * 模块格 OuterScreenApps Max 字重），两种悬浮底栏共用。
 * 主题格实心刷子 SystemPersonalization（用户 2026-12-20
 * 选 1 号，旧 Theme 线框刷子同图形实心版），关于格保留
 * 原线框 Info 不换（库里无实心感叹号/i，用户定不换）。 */
@Composable
private fun tabIconVector(index: Int): ImageVector = remember(index) {
    when (index) {
        0 -> MiuixIcons.Symbol.OuterScreenApps
            .toImageVector(weight = SymbolWeights.Max)
        1 -> MiuixIcons.Symbol.SystemPersonalization.toImageVector()
        2 -> MiuixIcons.Symbol.Log1.toImageVector()
        else -> MiuixIcons.Symbol.Info.toImageVector()
    }
}

@Composable
private fun TabIcon(index: Int, ink: Color) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = tabIconVector(index),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * Miuix 官方底栏 + 覆盖比例高亮（用户 2026-12-20 定，同应用
 * Dock）：官方 GlassNavigationBar 的指示器跟手，但图标/文字
 * 只认 selectedIndex 整格变色、松手才换，不跟手。这里把官方
 * 栏的选中/未选中色都设成原色，再在上面叠一层全格强调色的
 * 图标/文字，按指示器当前左右边界裁剪——圈照到一半，那一半
 * 变色、另一半原色。指示器边界在 Initial pass 旁观同一手势
 * 按官方几何/弹簧镜像（不消费事件，官方拖动照常），裁剪边界
 * 与官方指示器同帧同位。实际底栏与主题预览共用。
 */
@Composable
private fun MiuixCoverageNavigationBar(
    items: List<GlassNavigationItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    defaultWindowInsetsPadding: Boolean = true,
) {
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val scope = rememberCoroutineScope()
    val selectedNow by rememberUpdatedState(selected)
    var barWidthPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var pressedIndex by remember { mutableIntStateOf(-1) }
    val left = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    // 官方 GlassMotion 弹簧换算：stiffness=(2π/response)²。
    fun edgeSpring(leading: Boolean): SpringSpec<Float> =
        if (leading) spring(dampingRatio = 0.7f, stiffness = 247f)
        else spring(dampingRatio = 0.75f, stiffness = 158f)
    fun animateIndicator(
        newLeft: Float, newRight: Float,
        leftSpring: SpringSpec<Float>, rightSpring: SpringSpec<Float>,
    ) {
        if (left.targetValue == newLeft && right.targetValue == newRight) return
        scope.launch { left.animateTo(newLeft, leftSpring) }
        scope.launch { right.animateTo(newRight, rightSpring) }
    }
    fun slotWidthPx(width: Float): Float = with(density) {
        ((width - 16.dp.toPx()) / items.size).coerceAtLeast(0f)
    }
    fun restingLeftPx(index: Int, width: Float): Float =
        with(density) { 3.dp.toPx() } + index * slotWidthPx(width)
    // 静止/切页：指示器滑到选中格（同官方 LaunchedEffect 口径）。
    LaunchedEffect(selected, barWidthPx, items.size) {
        if (dragging || barWidthPx <= 0) return@LaunchedEffect
        val width = barWidthPx.toFloat()
        if (width <= with(density) { 16.dp.toPx() }) return@LaunchedEffect
        val targetLeft = restingLeftPx(selected, width)
        val targetRight = targetLeft + slotWidthPx(width) +
            with(density) { 10.dp.toPx() }
        if (right.value <= left.value) {
            left.snapTo(targetLeft)
            right.snapTo(targetRight)
        } else {
            animateIndicator(
                targetLeft, targetRight,
                edgeSpring(targetLeft <= left.value),
                edgeSpring(targetLeft > left.value),
            )
        }
    }
    val pressScale by animateFloatAsState(
        targetValue = if (pressedIndex >= 0) 0.9f else 1f,
        animationSpec = spring(
            dampingRatio = 0.99f,
            stiffness = if (pressedIndex >= 0) 1755f else 438f,
        ),
        label = "miuixCoveragePressScale",
    )
    val scheme = MiuixTheme.colorScheme
    val accent = if (MiuixTheme.isDynamicColor) scheme.primary
        else scheme.onBackground
    val labelSize = with(density) {
        if (fontScale >= 1.6f) 16.dp.toSp() else 11.dp.toSp()
    }
    val baseLabelStyle = MiuixTheme.textStyles.footnote2
    val labelStyle = remember(baseLabelStyle, labelSize) {
        baseLabelStyle.copy(fontSize = labelSize)
    }
    Box(
        modifier
            .onSizeChanged { barWidthPx = it.width }
            // Initial pass 只旁观不消费：官方栏 Main pass 照常
            // 拖动/切页，这里镜像指示器边界给裁剪层。
            .pointerInput(items.size, isLtr, density) {
                awaitEachGesture {
                    val down = awaitFirstDown(false, PointerEventPass.Initial)
                    val width = size.width.toFloat()
                    val contentStart = 8.dp.toPx()
                    if (width <= contentStart * 2 ||
                        down.position.y > 54.dp.toPx() ||
                        down.position.x < 0f || down.position.x > width
                    ) return@awaitEachGesture
                    val slot = (width - contentStart * 2) / items.size
                    val chipW = slot + 10.dp.toPx()
                    fun logicalX(x: Float) =
                        if (isLtr) x else width - x
                    fun indexAt(x: Float): Int =
                        ((x - contentStart) / slot).toInt()
                            .coerceIn(0, items.lastIndex)
                    val downX = logicalX(down.position.x)
                    var selectionX = downX
                    var current = indexAt(downX)
                    pressedIndex = current
                    dragging = true
                    val pressedLeft = 3.dp.toPx() + current * slot
                    animateIndicator(
                        pressedLeft, pressedLeft + chipW,
                        edgeSpring(pressedLeft <= left.value),
                        edgeSpring(pressedLeft > left.value),
                    )
                    var grabOffset = Float.NaN
                    try {
                        while (true) {
                            val event =
                                awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes
                                .firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val pointerDelta = change.positionChange().x
                            val delta =
                                if (isLtr) pointerDelta else -pointerDelta
                            selectionX += delta
                            if (grabOffset.isNaN()) {
                                if (abs(selectionX - downX) <
                                    viewConfiguration.touchSlop
                                ) {
                                    pressedIndex = indexAt(selectionX)
                                    continue
                                }
                                grabOffset = downX - pressedLeft
                            }
                            val x = logicalX(change.position.x)
                            val chipLeft = (x - grabOffset)
                                .coerceIn(
                                    0f,
                                    (width - chipW).coerceAtLeast(0f),
                                )
                            val next = indexAt(selectionX)
                            val changed = next != current
                            // 同官方 navigationDragTarget：同格拖动
                            // 尾迹拉伸，跨格换边弹簧。
                            val trail = if (changed) 0f
                                else (abs(delta) * 4f).coerceAtMost(60f)
                            val targetLeft =
                                if (delta > 0f && chipLeft + chipW < width) {
                                    chipLeft - trail
                                } else chipLeft
                            val targetRight =
                                if (delta < 0f && chipLeft > 0f) {
                                    chipLeft + chipW + trail
                                } else chipLeft + chipW
                            if (!changed) {
                                val follow: SpringSpec<Float> = spring(
                                    dampingRatio = 1f, stiffness = 1755f,
                                )
                                animateIndicator(
                                    targetLeft, targetRight, follow, follow,
                                )
                            } else {
                                animateIndicator(
                                    targetLeft, targetRight,
                                    edgeSpring(delta <= 0f),
                                    edgeSpring(delta > 0f),
                                )
                            }
                            current = next
                            pressedIndex = next
                        }
                    } finally {
                        pressedIndex = -1
                        dragging = false
                        // 松手后官方 onSelect 才更新选中格；稍等
                        // 再对齐静止位（取消/点同格也能回位）。
                        scope.launch {
                            delay(60)
                            if (!dragging && barWidthPx > 0) {
                                val w = barWidthPx.toFloat()
                                val targetLeft =
                                    restingLeftPx(selectedNow, w)
                                animateIndicator(
                                    targetLeft,
                                    targetLeft + slotWidthPx(w) +
                                        with(density) { 10.dp.toPx() },
                                    edgeSpring(targetLeft <= left.value),
                                    edgeSpring(targetLeft > left.value),
                                )
                            }
                        }
                    }
                }
            }
    ) {
        GlassNavigationBar(
            items = items,
            selectedIndex = selected,
            onSelect = onSelect,
            backdrop = backdrop,
            // 主层全格原色：选中色只由上面裁剪层按覆盖比例给。
            selectedColor = scheme.onBackground,
            unselectedColor = scheme.onBackground,
            defaultWindowInsetsPadding = defaultWindowInsetsPadding,
            modifier = Modifier.fillMaxWidth(),
        )
        // 强调色层：全格强调色图标/文字，裁到指示器边界内。
        Row(
            Modifier.fillMaxWidth().height(54.dp)
                .clearAndSetSemantics {}
                .drawWithContent {
                    val inset = 3.dp.toPx()
                    val min = inset.coerceIn(0f, size.width / 2f)
                    val max = (size.width - inset).coerceAtLeast(min)
                    var l = left.value.coerceIn(min, max)
                    var r = right.value.coerceIn(l, max)
                    if (!isLtr) {
                        val mirroredL = size.width - r
                        r = size.width - l
                        l = mirroredL
                    }
                    // 按压时官方指示器缩到 0.9，裁剪同步缩。
                    val s = pressScale
                    val cx = (l + r) / 2f
                    l = cx + (l - cx) * s
                    r = cx + (r - cx) * s
                    val cy = 27.dp.toPx()
                    val halfH = 24.dp.toPx() * s
                    clipRect(
                        left = l, top = cy - halfH,
                        right = r, bottom = cy + halfH,
                    ) { this@drawWithContent.drawContent() }
                }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val itemAlpha by animateFloatAsState(
                    targetValue = if (pressedIndex == index) 0.6f else 1f,
                    animationSpec = spring(
                        dampingRatio = 1f, stiffness = 1755f,
                    ),
                    label = "miuixCoverageItemAlpha",
                )
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .padding(horizontal = 5.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer {
                            alpha = itemAlpha
                        },
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(25.dp),
                        )
                        val itemLabel = item.label
                        if (itemLabel != null) {
                            Text(
                                text = itemLabel,
                                color = accent,
                                style = labelStyle,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Miuix 悬浮底栏（默认）：miuix-glass 官方 GlassNavigationBar
 * 本体，参数同 KernelSU 3.3.2 BottomBarMiuix（左右 padding
 * 24dp、最大宽 400dp、backdrop 不支持 RuntimeShader 时传
 * null 退回不透明）；四格 应用/主题/日志/关于，Symbol 图标。
 * 居中悬浮：外层 Box 居中，组件吃最大宽。
 */
@Composable
private fun MiuixFloatingBar(
    selected: Int, backdrop: LayerBackdrop?, onSelect: (Int) -> Unit,
) {
    val tabs = listOf("应用", "主题", "日志", "关于")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        MiuixCoverageNavigationBar(
            items = tabs.mapIndexed { index, label ->
                GlassNavigationItem(
                    icon = tabIconVector(index),
                    label = label,
                )
            },
            selected = selected,
            onSelect = onSelect,
            backdrop = backdrop,
            modifier = Modifier.padding(horizontal = 24.dp)
                .widthIn(max = 400.dp),
        )
    }
}

/** 玻璃悬浮底栏（悬浮底栏选项选「玻璃」时）：HoverBar 自己的
 * Kyant 玻璃底栏，四格（应用 / 主题 / 日志 / 关于），边距
 * 左右 28dp、底 = 导航栏 inset + 8dp（无 inset 时 28dp），
 * 标签 11sp/14sp。 */
@Composable
private fun SettingsDock(selected: Int, backdrop: Backdrop, dark: Boolean, accent: Color, onSelect: (Int) -> Unit) {
    val tabs = listOf("应用", "主题", "日志", "关于")
    val selectedState = remember { mutableIntStateOf(selected) }
    LaunchedEffect(selected) { selectedState.intValue = selected }
    val navBottom = WindowInsets.navigationBars.asPaddingValues()
        .calculateBottomPadding()
    Box(
        Modifier.fillMaxWidth()
            .padding(
                start = 28.dp, end = 28.dp,
                bottom = if (navBottom != 0.dp) 8.dp + navBottom else 28.dp,
            )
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
            accentOverride = accent.toArgb(),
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
                    // 同应用 Dock：取样层全格按强调色画，胶囊裁到
                    // 哪、哪部分变色（照一半显一半）；主层全格原色。
                    val sampled = LocalLiquidBottomTabSample.current
                    val ink = if (sampled) accent
                        else if (dark) Color(0xFFEDEDED) else Color(0xFF161616)
                    TabIcon(index, ink)
                    Text(label, color = ink, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
                }
            }
        }
    }
}
