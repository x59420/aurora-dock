package com.aurora.dock

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.drawable.toBitmap
import com.aurora.dock.iso.SettingsModel
import com.aurora.dock.liquid.LiquidBottomTab
import com.aurora.dock.liquid.LiquidBottomTabs
import com.aurora.dock.liquid.LiquidToggle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.RoundedRectangle
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/**
 * Aurora Dock 设置（2026-12-16 iOS 规范重设计）：
 * 底部液态 Dock 四格（应用 / 主题 / 日志 / 关于），应用页大标题用
 * 应用名称，其余页不设大标题（与 Dock 标签重复）；关于页按预览：
 * 真应用图标 + 名称/一句话（顶部不显示版本）+ 版本/仓库/作者/开源协议卡 +
 * 更新日志/鸣谢卡（鸣谢行右边不显示名称，只留箭头），鸣谢
 * 点进去新开独立窗口（CreditsActivity，用户 2026-12-18 定：
 * 改为新窗口、不要有 Dock；此前是同窗口子页且 Dock 保留），
 * 窗口里只有头像名称列表，左上返回
 * 液态玻璃版为 Kyant 玻璃圆钮、Miuix 版纯箭头不弄玻璃，
 * 返回 finish 回关于页；
 * 官方 GitHub 头像打包在 assets，离线可看），外链点按打开浏览器；
 * 应用页顶部 LSPosed 状态卡（KernelSU 式实色卡）；主题页按
 * KernelSU 主题设置布局（不跳页）：居中手机预览（真 Dock 在
 * 手机底部，固定四格）+ 选项卡
 * （主题/界面风格右边无框灰字+上下箭头弹悬浮弹窗 + Monet 调色盘：默认关，开了出强调色，选了非默认
 * 色才出色彩风格/色彩标准）；
 * 顶栏模糊随风格分版不混用：Miuix 版 = JMComicX 高斯
 * （miuix-blur textureBlur 整条半径 30、表面色 α0.82，无渐隐），
 * 液态玻璃版 = Kyant 渐进（blur + AlphaMask 向下渐隐）；
 * 界面风格两版（选项卡里右边无框灰字+上下箭头弹悬浮弹窗切换，背景变暗、
 * 选中主色字打勾）：液态玻璃版 = 深/浅单色底 + Kyant 真玻璃
 * 卡，Miuix 版 = 纯深/浅底 + miuix Card。两版卡片几何统一
 * （顶距 12dp、圆角 24dp、内上下边距 6dp，行排版共用），
 * 切换风格内容不位移，只换卡面实现。Dock 本体与
 * 预览 Dock 两版都是 Kyant 玻璃；下拉触发器两版一致对齐
 * KernelSU（无框、当前值 14sp 灰字 + 上下双箭头，整行可点，
 * 此前自绘方框与 Miuix 原生不符、用户点名后两版一起去掉）；
 * 页面背景两版对齐 KernelSU：Miuix 版走 scheme.surface
 * （深纯黑/浅 #F7F7F7，KernelSU Scaffold 不传 containerColor
 * 吃的默认值；此前传 scheme.background 深 #242424/浅纯白，
 * 与 KernelSU 不一样），液态玻璃版浅底同步 #F7F7F7、深纯黑；
 * 开关/弹窗随风格分版不混：Miuix 版用 miuix Switch、
 * Dialog 窗口 surfaceContainer 实色面板无描边；液态玻璃版用
 * LiquidToggle、页面内悬浮层
 * 采样内容层做 Kyant DialogContent 真玻璃（独立 Dialog 窗口
 * 采不到页面 backdrop，只能近实色，浅色下和 miuix 面板无
 * 区别——真机反馈后改页面内悬浮）。
 * 强调色（Monet 开时）：液态玻璃版不止 Dock 图标——行图标、
 * LiquidToggle 开启色、选项触发器、选项/日志弹窗选中色与按钮、
 * 总开关/宿主启用点、分类计数、玻璃卡面与顶栏带都跟强调色走
 * （scheme.primary 生成色，含默认系统种子与色彩风格/标准）；
 * 页面背景保持深/浅单色（不要彩色底），状态卡保持 KernelSU
 * 绿（工作中语义色，两版一致）。Monet 关时液态玻璃版回原样
 * （中性色 + Kyant 蓝弹窗 + 绿色开关）。
 * 手机预览 Dock 可拖（选中胶囊拖动同真机），但容器静态
 * （staticContainer：不缩放不位移），按住拖动页面界面不动。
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
/** 色彩风格（KernelSU 同序 8 种；miuix 0.9.4 另有 Content 不在列）。 */
private val PaletteStyles = listOf(
    ThemePaletteStyle.TonalSpot, ThemePaletteStyle.Neutral,
    ThemePaletteStyle.Vibrant, ThemePaletteStyle.Expressive,
    ThemePaletteStyle.Rainbow, ThemePaletteStyle.FruitSalad,
    ThemePaletteStyle.Monochrome, ThemePaletteStyle.Fidelity,
)

/** 液态玻璃选项弹窗请求：触发行把锚点与选项交给根层悬浮层渲染。
 *  onClosing 在关闭动作发起时回调（不等退场播完），触发行箭头
 *  跟着弹窗一起转回右向。 */
private class OptionPopupRequest(
    val options: List<String>, val selected: Int,
    val anchorTopPx: Float, val anchorBottomPx: Float,
    val onSelect: (Int) -> Unit,
    val onClosing: () -> Unit = {},
)

/** 液态玻璃日志页弹窗（查看日志 / 日志自动上传）：根层悬浮层渲染。 */
private enum class LogOverlay { Log, Upload }

/**
 * 弹窗开合进度 0..1 + 关闭动作（两版弹窗共用动画口径，只共享
 * 动画不共享面板实现）：此前各弹窗 AnimatedVisibility(visible=true)
 * 首次组合不播入场、关闭直接移除组合没退场，开合都硬切（用户
 * 点名太生硬）。改进度驱动：入场 entered 置位后 spring 0→1，
 * 关闭先 spring 回 0、播完才回调真正移除；面板缩放/透明度与
 * dim 都乘这个进度，进出同曲线。
 */
@Composable
private fun rememberPopupProgress(onExitFinished: () -> Unit): Pair<Float, () -> Unit> {
    var entered by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val progress by animateFloatAsState(
        targetValue = if (entered && !closing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.92f, stiffness = 300f),
        finishedListener = { if (closing) onExitFinished() },
        label = "popupProgress",
    )
    return progress to { closing = true }
}

/** Dialog 窗口 dim 跟开合进度走（窗口 dim 原是开关瞬间整幅出现/消失）。 */
@Composable
private fun DialogDimFade(progress: Float) {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window
        window?.setDimAmount(0.32f * progress.coerceIn(0f, 1f))
    }
}

private class Palette(
    val dark: Boolean, val glass: Boolean, val accent: Color = Accent,
    fgOverride: Color? = null, subOverride: Color? = null,
    scaffoldOverride: Color? = null, borderOverride: Color? = null,
    /** Monet 开（强调色生效）：液态玻璃版整页控件跟强调色走。 */
    val accentActive: Boolean = false,
) {
    /** 液态玻璃版且强调色生效：控件（图标/开关/触发器/弹窗等）染色。 */
    val tinted: Boolean get() = glass && accentActive
    // Miuix 版在 MiuixTheme 内用 scheme 色覆盖（onBackground/
    // background/dividerLine），Monet 强调色才真落到背景/文字/
    // 分隔线上；之前全写死中性色，选了粉色整页还是黑灰绿。
    val fg = fgOverride ?: if (dark) Color(0xFFF2F2F7) else Color(0xFF16161A)
    val sub = subOverride ?: if (dark) Color(0xFF9A9AA8) else Color(0xFF6E6E7A)
    /** Kyant 容器表面色（与 LiquidBottomTabs containerColor 一致）；
     *  强调色生效时往强调色轻染一层，玻璃卡面也跟色走。 */
    val surface = (if (tinted) {
        lerp(if (dark) Color(0xFF121212) else Color(0xFFFAFAFA), accent, 0.10f)
    } else if (dark) Color(0xFF121212) else Color(0xFFFAFAFA)).copy(alpha = 0.4f)
    val cardBorder = borderOverride
        ?: if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f)
    val track = if (tinted) accent.copy(alpha = if (dark) 0.20f else 0.12f)
        else if (dark) Color.White.copy(alpha = 0.10f)
        else Color.Black.copy(alpha = 0.06f)
    // 两版都是深/浅单色背景（液态玻璃版不要彩色渐变底）；
    // 玻璃卡采样的是这层单色底 + 滚过的内容。
    val scaffold = scaffoldOverride
        ?: if (dark) Color(0xFF000000) else Color(0xFFF7F7F7)
    val bg = Brush.verticalGradient(listOf(scaffold, scaffold))
}

/** 设置页与鸣谢独立窗口共用的主题/调色计算结果。 */
private class SettingsThemeBundle(
    val pal: Palette,
    val dark: Boolean,
    val glassStyle: Boolean,
    /** miuix scheme.surface（Miuix 版页面底/顶栏混合色，对齐 KernelSU）。 */
    val schemeSurface: Color,
)

/**
 * 主题/界面风格/Monet 强调色 → Palette 的整套计算，设置页与
 * 鸣谢独立窗口共用一份，保证两窗口深浅、风格、强调色完全一致
 * （鸣谢窗口 2026-12-18 改独立 Activity 后仍跟设置走）。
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
    val glassStyle = state.uiStyle.value == 0
    val accentColor = if (monet && accentIndex > 0) {
        Color(AccentColorValues[accentIndex - 1])
    } else Accent
    val basePal = remember(dark, glassStyle, accentColor) {
        Palette(dark, glassStyle, accentColor)
    }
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
        // Miuix 版整套颜色走 miuix scheme（Monet/强调色生成），
        // accent 用 scheme.primary（Dock/预览选中色跟强调色走）；
        // 液态玻璃版 Monet 开时同样取 scheme 生成色扩到整页控件
        // （之前只有 Dock/预览图标吃种子原色，弹窗写死 Kyant 蓝、
        // 开关写死绿、行图标中性，用户点名「只有 dock 图标受
        // 强调色影响」），但实现不混：玻璃面/弹窗/开关仍 Kyant，
        // 背景保持单色（scaffold 不走 scheme.background）。
        // accent 用 scheme.primary 生成色而非种子原色：黄色/樱花
        // 等浅种子在浅底上不可读，生成色按深浅调过明度，色彩
        // 风格/标准也一并生效；Monet 开+默认色走系统种子同理。
        val scheme = MiuixTheme.colorScheme
        val pal = if (glassStyle && monet) Palette(
            dark, true, scheme.primary,
            fgOverride = scheme.onBackground,
            subOverride = scheme.onSurfaceVariantSummary,
            borderOverride = scheme.dividerLine,
            accentActive = true,
        ) else if (glassStyle) basePal else Palette(
            dark, false, scheme.primary,
            fgOverride = scheme.onBackground,
            subOverride = scheme.onSurfaceVariantSummary,
            scaffoldOverride = scheme.surface,
            borderOverride = scheme.dividerLine,
        )
        content(SettingsThemeBundle(pal, dark, glassStyle, scheme.surface))
    }
}

@Composable
internal fun GlassDockMiuixSettings(
    state: SettingsModel,
    log: LogBridge?,
    onBack: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var optionPopup by remember { mutableStateOf<OptionPopupRequest?>(null) }
    var logOverlay by remember { mutableStateOf<LogOverlay?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(tab) {
        listState.scrollToItem(0); optionPopup = null; logOverlay = null
    }
    // 顶栏收起进度：滚动 56dp 内大标题缩小居中、渐变模糊展开。
    val density = LocalDensity.current.density
    val collapse by remember {
        derivedStateOf {
            val px = if (listState.firstVisibleItemIndex > 0) Float.MAX_VALUE
            else listState.firstVisibleItemScrollOffset.toFloat()
            (px / (56f * density)).coerceIn(0f, 1f)
        }
    }
    val backdrop = rememberLayerBackdrop()
    // 内容层采样：背景 + 列表整层进 backdrop，顶栏模糊与底部
    // Dock 模糊的才是滚到它们下面的真内容。之前只有纯色背景层进
    // 采样，顶栏带整条不透明纯色盖住大标题上半截（真机截图
    // 标题被平切）。主题下拉在列表内，仍用只含背景的 backdrop，
    // 避免玻璃采到自己所在的层。
    val contentBackdrop = rememberLayerBackdrop()
    SettingsTheme(state) { theme ->
        val pal = theme.pal
        val dark = theme.dark
        val glassStyle = theme.glassStyle
        // Miuix 版顶栏高斯模糊的采样层（miuix-blur 自己的
        // LayerBackdrop，与 Kyant 的 contentBackdrop 分开，不混用）；
        // 不支持 RuntimeShader（API<33）时不挂采样、顶栏退回实色面，
        // 同 JMComicX rememberBarBackdrop 的门控。onDraw 先铺表面色
        // 再画内容，避免透明区模糊扩散出色块（同 JMComicX）。
        val miuixBlurSupported = remember { isRuntimeShaderSupported() }
        val miuixContentBackdrop = rememberMiuixLayerBackdrop {
            // 采样底色与页面底同色（surface，对齐 KernelSU）：
            // 此前页面底是 background、采样底 surface 两色，
            // 顶栏带下沿露一截异色；现页面底也改 surface。
            drawRect(theme.schemeSurface)
            drawContent()
        }
        Scaffold(
            containerColor = pal.scaffold,
            bottomBar = {
                SettingsDock(tab, contentBackdrop, dark, pal.accent) { tab = it }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
                // 内容层进采样（contentBackdrop）：顶栏模糊与底部 Dock
                // 模糊滚到它们下面的真内容；内层纯色背景单独采样给
                // 列表内的主题下拉胶囊，避免它采到自己所在的层。
                // Miuix 版再叠一层 miuix 采样只供顶栏高斯模糊。
                Box(
                    Modifier.fillMaxSize().layerBackdrop(contentBackdrop)
                        .then(
                            if (!glassStyle && miuixBlurSupported) {
                                Modifier.miuixLayerBackdrop(miuixContentBackdrop)
                            } else Modifier
                        )
                ) {
                    Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(pal.bg))
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp,
                            // 应用页大标题是覆盖层（滚动缩小居中），列表顶部
                            // 预留标题块高度（状态栏+64dp）；主题 / 日志 / 关于页无大标题，直接进内容。
                            top = WindowInsets.statusBars.asPaddingValues()
                                .calculateTopPadding() +
                                if (tab == 0) 64.dp else 12.dp,
                            bottom = padding.calculateBottomPadding() + 16.dp,
                        ),
                    ) {
                        item {
                            when (tab) {
                                0 -> HostsPage(state, log, pal, backdrop)
                                1 -> ThemePage(state, pal, backdrop) { optionPopup = it }
                                2 -> LogPage(state, log, pal, backdrop) { logOverlay = it }
                                else -> AboutMain(pal, backdrop)
                            }
                        }
                    }
                }
                TopBarBlur(
                    pal, contentBackdrop,
                    if (!glassStyle && miuixBlurSupported) miuixContentBackdrop else null,
                    theme.schemeSurface,
                    if (tab == 0) collapse else 0f,
                )
                // 大标题覆盖层在模糊带之上（后画、z 序最高），祖先
                // 无 clip——顶栏千万不要裁剪标题，静止/收起都不切字。
                if (tab == 0) CollapsingTitle(pal = pal, progress = collapse)
                // 液态玻璃选项弹窗：根层悬浮层（在内容层之上、采样
                // contentBackdrop 做真玻璃），不走独立 Dialog 窗口。
                optionPopup?.let { req ->
                    GlassOptionPopup(req, pal, contentBackdrop) {
                        optionPopup = null
                    }
                }
                // 液态玻璃日志页弹窗：同选项弹窗，根层悬浮层采样
                // contentBackdrop 做真玻璃，不走独立 Dialog 窗口
                // （采不到页面 backdrop，面板只能实色，和 miuix 版
                // 混在一起——用户点名两个一起改玻璃）。
                logOverlay?.let { overlay ->
                    GlassLogOverlay(overlay, state, log, pal, contentBackdrop) {
                        logOverlay = null
                    }
                }
            }
        }
    }
}

/**
 * 顶栏模糊随界面风格分版，不混用：
 * - Miuix 版 = JMComicX 高斯（BlurredBar GAUSSIAN）：miuix-blur
 *   textureBlur 整条均匀模糊，半径 30f，页面底色 α0.82 混合
 *   （surface，与页面底同色对齐 KernelSU），矩形带、无渐隐、
 *   无 Kyant 参数；采样源是 miuix 自己的 LayerBackdrop。
 *   不支持 RuntimeShader 时退回实色页面底。
 * - 液态玻璃版 = Kyant 渐进（ProgressiveBlur 写法）：
 *   drawPlainBackdrop 矩形带只做 blur + AlphaMask 着色器把 alpha
 *   向下渐隐到 0，不用 lens（lens 只留给圆角玻璃件，矩形带用
 *   lens 还会抛异常）；采样源是 Kyant contentBackdrop。
 * 两版带高一致：静止状态栏 + 20dp，随滚动收起进度展开到
 * 状态栏 + 64dp（52dp 顶栏 + 12dp），缩小居中的大标题坐在
 * 带上、标题覆盖层在带之上不被裁剪，内容从带下穿过。
 */
@Composable
private fun TopBarBlur(
    pal: Palette,
    kyantBackdrop: Backdrop,
    miuixBackdrop: LayerBackdrop?,
    miuixBase: Color,
    progress: Float,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val band = Modifier.fillMaxWidth().height(top + (20f + 44f * progress).dp)
    if (!pal.glass) {
        // Miuix 版：JMComicX 高斯整条 textureBlur。
        if (miuixBackdrop == null) {
            Box(band.background(miuixBase))
        } else {
            Box(
                band.textureBlur(
                    backdrop = miuixBackdrop,
                    shape = RectangleShape,
                    blurRadius = 30f,
                    colors = BlurDefaults.blurColors(
                        blendColors = listOf(
                            BlendColorEntry(color = miuixBase.copy(alpha = 0.82f)),
                        ),
                    ),
                )
            )
        }
        return
    }
    // 液态玻璃版：Kyant 渐进模糊，静止渐隐在大标题顶边之前收完，
    // 标题不被罩；随收起进度全模糊段扩到状态栏+52dp 顶栏，
    // 渐隐只发生在最下面一截。
    // 强调色生效时顶栏带往强调色轻染，与整页控件同色系；
    // 背景本身保持单色，不做彩色底。
    val tint = if (pal.tinted) lerp(pal.scaffold, pal.accent, 0.08f)
        else pal.scaffold
    Box(
        band.drawPlainBackdrop(
            backdrop = kyantBackdrop,
            shape = { RectangleShape },
            effects = {
                blur(8f.dp.toPx())
                runtimeShaderEffect(
                    "AlphaMask",
                    """
    uniform shader content;
    uniform float2 size;
    uniform float fadeStart;
    layout(color) uniform half4 tint;
    uniform float tintIntensity;
    half4 main(float2 coord) {
        float alpha = 1.0 - smoothstep(size.y * fadeStart, size.y, coord.y);
        return mix(content.eval(coord) * alpha, tint * alpha, tintIntensity);
    }
                    """,
                    "content"
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform(
                        "fadeStart",
                        if (size.height > 0f)
                            (top.toPx() + 52f.dp.toPx() * progress) / size.height
                        else 0f,
                    )
                    setColorUniform("tint", tint)
                    setFloatUniform("tintIntensity", 0.5f + 0.22f * progress)
                }
            },
        )
    )
}

/**
 * 应用页大标题（iOS 式收起）：静止时 32sp 左对齐在状态栏下方，
 * 随滚动进度缩小到 17sp 并移居中进顶栏（坐在顶栏模糊带上）。
 * 覆盖层不消费触摸，顶栏区域照常能滚列表。
 */
@Composable
private fun CollapsingTitle(pal: Palette, progress: Float) {
    val density = LocalDensity.current.density
    val topPx = WindowInsets.statusBars.asPaddingValues()
        .calculateTopPadding().value * density
    var parentW by remember { mutableStateOf(0) }
    var titleSize by remember { mutableStateOf(IntSize.Zero) }
    // smoothstep 让缩小/移位两头缓、中间跟手。
    val p = progress * progress * (3f - 2f * progress)
    val scale = 1f + (17f / 32f - 1f) * p
    val restX = 20f * density
    val restY = topPx + 20f * density
    val targetX = (parentW - titleSize.width * scale) / 2f
    val targetY = topPx + (52f * density - titleSize.height * scale) / 2f
    Box(Modifier.fillMaxWidth().onSizeChanged { parentW = it.width }) {
        Text(
            "Aurora Dock", color = pal.fg, fontSize = 32.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier
                .offset(x = 20.dp, y = (restY / density).dp)
                .onSizeChanged { titleSize = it }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = (targetX - restX) * p
                    translationY = (targetY - restY) * p
                },
        )
    }
}

// ---------------------------------------------------------------- 通用件

/**
 * 界面风格卡片，两版只换卡面实现、几何统一（顶距 12dp、
 * 圆角 24dp、内上下边距 6dp，行排版共用），切换风格内容
 * 不位移：
 * - Miuix 版：miuix Card 本体，卡面默认色 surfaceContainer
 *   （同 KernelSU：页面底 surface 深纯黑/浅 #F7F7F7，卡面
 *   深 #242424/浅纯白，卡框成立）。此前页面底误用
 *   background（深 #242424/浅纯白）与默认卡面同色、卡框
 *   看不见，才抬高一档 surfaceContainerHighest；页面底改
 *   surface 后卡面回默认档。默认圆角 16dp/内边距 0 与玻璃
 *   卡不一致、切换时内容逐卡上移——故仍显式给 24dp 圆角、
 *   上下 6dp 内边距，Monet/强调色下仍走 scheme 生成色。
 * - 液态玻璃版：旧版真玻璃卡——Kyant 参数 vibrancy + blur 8dp +
 *   lens 24/24 + 表面 α0.4，采样源是背景层（深/浅单色底），
 *   不采内容层，避免玻璃采到自己所在的层。
 * 行内边距由各行自己带。
 */
@Composable
private fun StyleCard(
    pal: Palette, backdrop: Backdrop,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (pal.glass) {
        Column(
            Modifier.fillMaxWidth().padding(top = 12.dp)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { RoundedCornerShape(24.dp) },
                    effects = {
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(24f.dp.toPx(), 24f.dp.toPx())
                    },
                    onDrawSurface = { drawRect(pal.surface) },
                )
                .padding(vertical = 6.dp),
            content = content,
        )
    } else {
        // 卡面默认档 surfaceContainer（同 KernelSU），不写死
        // 颜色，随 Monet/强调色变；几何与玻璃卡逐项对齐。
        val scheme = MiuixTheme.colorScheme
        Card(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(vertical = 6.dp),
            colors = CardDefaults.defaultColors(
                color = scheme.surfaceContainer,
                contentColor = scheme.onSurfaceContainer,
            ),
            content = content,
        )
    }
}

/** 设置行图标：KernelSU 式无背景 Material 图标（Filled，24dp，无底框）。
 *  液态玻璃版强调色生效时图标跟强调色走。 */
@Composable
private fun PrefIcon(
    icon: ImageVector, pal: Palette,
    tint: Color = if (pal.tinted) pal.accent else pal.fg,
) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
}

@Composable
private fun SwitchRow(
    icon: ImageVector, title: String, summary: String,
    checked: Boolean, pal: Palette, backdrop: Backdrop,
    onChange: (Boolean) -> Unit,
) {
    // 整行不设点击：开关本体点按/拖动切换，行点击会和开关手势
    // 叠成双重切换。开关随界面风格：液态玻璃版 Kyant
    // LiquidToggle，Miuix 版 miuix Switch 本体（KernelSU 同款，
    // 颜色走 miuix 主题/Monet，不再是绿色玻璃拇指）。
    Row(
        Modifier.fillMaxWidth()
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
        if (pal.glass) {
            LiquidToggle(
                selected = { checked },
                onSelect = onChange,
                backdrop = backdrop,
                dark = pal.dark,
                // 强调色生效时开启色跟强调色走，不再写死 Kyant 绿。
                accentOverride = if (pal.tinted) pal.accent else null,
            )
        } else {
            Switch(checked = checked, onCheckedChange = onChange)
        }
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
        PrefIcon(icon, pal, tint = if (pal.tinted) pal.accent else titleColor)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 16.sp)
            if (summary.isNotEmpty()) {
                Text(summary, color = pal.sub, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp))
            }
        }
        Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = null,
            tint = if (pal.tinted) pal.accent else pal.sub,
            modifier = Modifier.size(20.dp))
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
 * 选项选择（界面风格）：右边无框显示当前项（14sp 灰字 + 箭头），
 * 整行可点，点开悬浮弹窗覆盖页面：整页背景变暗，面板锚在触发行
 * 右下方悬浮、不顶开下方内容，点面板外关闭；选项行选中主色字
 * + 右侧打勾（无蓝底），按压浅底。此前两版共用自绘方框（圆角
 * 底+描边+下箭头），与 Miuix 原生无框样式不符，用户点名后
 * 两版一起去掉方框。箭头两版分开：Miuix 版上下双箭头（对齐
 * KernelSU GlassDropdownPreference 触发端）；液态玻璃版不要上下
 * 箭头，改右箭头，弹窗打开时 spring 转 90° 朝下、关闭转回
 * （用户点名，要有过渡；同应用分类抽屉箭头口径）。
 * 面板面两版分开实现不混：Miuix 版走本函数的 Dialog 窗口
 * surfaceContainer 实色（对齐 KernelSU GlassDropdownPreference
 * 的面色/圆角/行高；KernelSU 面板是同色 α0.72 玻璃模糊，
 * 独立 Dialog 窗口采不到页面 backdrop 做不了模糊，保持实色）；
 * 液态玻璃版不在这里弹——独立 Dialog 窗口采样不到页面
 * backdrop，面板只能近实色（浅 #FAFAFA α0.94 与 miuix 白面板
 * 几乎无区别，真机反馈「浅色液态玻璃弹窗还是 miuix 风格」），
 * 改把请求交给根层 GlassOptionPopup 页面内悬浮层采样内容层，
 * 按 Kyant DialogContent 原参数做真玻璃。
 */
@Composable
private fun OptionPicker(
    icon: ImageVector, title: String,
    options: List<String>, selected: Int, pal: Palette,
    onOpenPopup: (OptionPopupRequest) -> Unit,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // 液态玻璃版弹窗开合（弹窗在根层渲染，状态回传到触发行
    // 只为箭头旋转；关闭发起即转回，不等退场播完）。
    var glassOpen by remember { mutableStateOf(false) }
    // 触发行上下边在窗口中的位置，弹窗面板锚在它右下方/上方。
    var anchorBottomPx by remember { mutableFloatStateOf(0f) }
    var anchorTopPx by remember { mutableFloatStateOf(0f) }
    // 当前值灰字色：Miuix 版与液态玻璃版 Monet 生效时走 scheme
    // onSurfaceVariantActions（KernelSU 同款，深白 40%/浅黑 40%，
    // Monet 下是生成色）；液态玻璃版 Monet 关时保持单色口径，
    // 同值写死白/黑 40%，不引入 scheme 色。
    val scheme = MiuixTheme.colorScheme
    val valueColor = if (pal.glass && !pal.tinted) {
        (if (pal.dark) Color.White else Color.Black).copy(alpha = 0.4f)
    } else scheme.onSurfaceVariantActions
    Row(
        Modifier.fillMaxWidth()
            .onGloballyPositioned {
                anchorTopPx = it.positionInWindow().y
                anchorBottomPx = it.positionInWindow().y + it.size.height
            }
            .clickable {
                if (pal.glass) {
                    glassOpen = true
                    onOpenPopup(
                        OptionPopupRequest(
                            options, selected,
                            anchorTopPx, anchorBottomPx, onSelect,
                            onClosing = { glassOpen = false },
                        )
                    )
                } else expanded = true
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrefIcon(icon, pal)
        Spacer(Modifier.width(12.dp))
        Text(title, color = pal.fg, fontSize = 16.sp,
            modifier = Modifier.weight(1f))
        // 触发端无框，当前值 14sp 灰字；箭头分版：Miuix 版上下
        // 双箭头对齐 KernelSU（CallOutMenu 10×16dp，Material
        // UnfoldMore 压窄到同尺寸）；液态玻璃版右箭头，打开时
        // spring 转 90° 朝下、关闭转回（同分类抽屉箭头曲线，
        // 与弹窗开合进度同 spring 参数）。
        Text(options[selected], fontSize = 14.sp, color = valueColor)
        Spacer(Modifier.width(4.dp))
        if (pal.glass) {
            val arrowRot by animateFloatAsState(
                targetValue = if (glassOpen) 90f else 0f,
                animationSpec = spring(
                    dampingRatio = 0.92f, stiffness = 300f),
                label = "optionArrow",
            )
            Icon(
                Icons.Rounded.KeyboardArrowRight,
                contentDescription = if (glassOpen) "收起${title}选择"
                    else "展开${title}选择",
                tint = valueColor,
                modifier = Modifier.size(20.dp)
                    .graphicsLayer { rotationZ = arrowRot },
            )
        } else {
            Icon(
                Icons.Rounded.UnfoldMore,
                contentDescription = "展开${title}选择",
                tint = valueColor,
                modifier = Modifier.width(10.dp).height(16.dp),
            )
        }
    }
    if (expanded) {
        MiuixOptionPopup(
            options, selected, pal, anchorTopPx, anchorBottomPx, onSelect,
        ) { expanded = false }
    }
}

/**
 * Miuix 版选项弹窗（Dialog 窗口 surfaceContainer 实色）：抽成
 * 独立组合只在打开时挂载，开合进度状态在 Dialog 外，返回键/
 * 点外/点选都走 close 播退场，播完才移除窗口；全宽 Dialog
 * 整页变暗，dim 跟进度淡入淡出，面板悬浮覆盖不顶开布局。
 */
@Composable
private fun MiuixOptionPopup(
    options: List<String>, selected: Int, pal: Palette,
    anchorTopPx: Float, anchorBottomPx: Float,
    onSelect: (Int) -> Unit, onDismiss: () -> Unit,
) {
    val density = LocalDensity.current.density
    val statusTop = WindowInsets.statusBars.asPaddingValues()
        .calculateTopPadding()
    val (progress, close) = rememberPopupProgress(onDismiss)
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        DialogDimFade(progress)
        BoxWithConstraints(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { close() }
        ) {
            // 不限高、不滚动，整列全展开；只改方向：触发行
            // 下方放得下就朝下打开，放不下就朝上打开。
            val screenH = maxHeight.value
            val panelH = 16f + options.size * 52f
            val anchorBottomDp =
                anchorBottomPx / density - statusTop.value
            val anchorTopDp = anchorTopPx / density - statusTop.value
            val below = anchorBottomDp + 6f + panelH <= screenH - 12f
            val panelY = if (below) anchorBottomDp + 6f
                else (anchorTopDp - 6f - panelH).coerceAtLeast(12f)
            val scheme = MiuixTheme.colorScheme
            val accent = scheme.primary
            val panelColor = scheme.surfaceContainer
            val textColor = scheme.onSurfaceContainer
            Column(
                    Modifier.align(Alignment.TopEnd)
                        .padding(end = 16.dp)
                        // Dialog 内容在状态栏下方，锚点窗口坐标扣掉
                        // 状态栏高；下方放得下贴触发行下 6dp，放不
                        // 下翻到触发行上方（panelY 已算好）。
                        .offset(y = panelY.dp)
                        // 开合缩放锚在触发行一侧的角，进出同曲线。
                        .graphicsLayer {
                            val scale = 0.85f + 0.15f * progress
                            scaleX = scale
                            scaleY = scale
                            alpha = progress.coerceIn(0f, 1f)
                            transformOrigin =
                                TransformOrigin(1f, if (below) 0f else 1f)
                        }
                        .width(208.dp)
                        .height(panelH.dp)
                        .shadow(16.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        // Miuix 版面板实色无描边（KernelSU 弹窗同款）。
                        .background(panelColor)
                        // 吃掉面板内点击，免得穿透到外层关闭。
                        .clickable(
                            interactionSource =
                                remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .padding(vertical = 8.dp),
                ) {
                    options.forEachIndexed { index, label ->
                        val on = index == selected
                        val interaction =
                            remember { MutableInteractionSource() }
                        val pressed by
                            interaction.collectIsPressedAsState()
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 7.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(
                                    if (pressed) {
                                        if (pal.dark) Color.White
                                            .copy(alpha = 0.1f)
                                        else Color.Black
                                            .copy(alpha = 0.1f)
                                    } else Color.Transparent
                                )
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                ) { onSelect(index); close() }
                                .padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                label, fontSize = 16.sp,
                                fontWeight = if (on) FontWeight.SemiBold
                                    else FontWeight.Medium,
                                color = if (on) accent else textColor,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription =
                                    if (on) "已选中" else null,
                                tint = if (on) accent else Color.Transparent,
                                modifier = Modifier.padding(start = 8.dp)
                                    .size(20.dp),
                            )
                        }
                    }
            }
        }
    }
}

/**
 * 液态玻璃选项弹窗（根层悬浮层）：参数对齐 Kyant catalog
 * DialogContent 原版——colorControls（浅色 brightness 0.2、
 * saturation 1.5）+ blur（浅 16dp / 深 8dp）+ lens(24/48,
 * depthEffect) + Highlight.Plain，容器色浅 #FAFAFA α0.6 /
 * 深 #121212 α0.4，dim 浅 #29293A α0.23 / 深 #121212 α0.56，
 * accent 浅 #0088FF / 深 #0091FF，文字纯黑/纯白。采样源是
 * 内容层 contentBackdrop，面板后透出滚到下面的真内容模糊；
 * 圆角 40dp（原版全宽对话框 48dp，此面板 232dp 宽取 40dp，
 * 与 miuix 版 24dp 实色面板拉开区别）。方向同 miuix 版：下方
 * 放得下朝下、放不下朝上，不限高不滚动；点面板外/返回键关闭。
 * 根层悬浮层从窗口顶部起算，锚点用窗口坐标不扣状态栏。
 */
@Composable
private fun GlassOptionPopup(
    req: OptionPopupRequest, pal: Palette, backdrop: Backdrop,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current.density
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val dimColor = if (pal.dark) Color(0xFF121212).copy(alpha = 0.56f)
        else Color(0xFF29293A).copy(alpha = 0.23f)
    // 面板面强调色生效时轻染一层（alpha 保持原版口径）。
    val containerBase = if (pal.dark) Color(0xFF121212) else Color(0xFFFAFAFA)
    val containerColor = (if (pal.tinted) lerp(containerBase, pal.accent, 0.08f)
        else containerBase).copy(alpha = if (pal.dark) 0.4f else 0.6f)
    // 强调色生效时选中字/勾跟强调色走；关 Monet 回 Kyant 原版蓝。
    val accent = if (pal.tinted) pal.accent
        else if (pal.dark) Color(0xFF0091FF) else Color(0xFF0088FF)
    val textColor = if (pal.dark) Color.White else Color.Black
    val (progress, closeRaw) = rememberPopupProgress(onDismiss)
    // 关闭发起即通知触发行箭头转回，与退场动画同步，不等播完。
    val close = { req.onClosing(); closeRaw() }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .focusRequester(focusRequester).focusable()
            .onKeyEvent {
                if (it.type == KeyEventType.KeyUp && it.key == Key.Back) {
                    close(); true
                } else false
            }
            .background(dimColor.copy(alpha = dimColor.alpha * progress.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { close() }
    ) {
        val screenH = maxHeight.value
        val panelH = 16f + req.options.size * 52f
        val anchorBottomDp = req.anchorBottomPx / density
        val anchorTopDp = req.anchorTopPx / density
        val below = anchorBottomDp + 6f + panelH <= screenH - 12f
        val panelY = if (below) anchorBottomDp + 6f
            else (anchorTopDp - 6f - panelH).coerceAtLeast(12f)
        Column(
                Modifier.align(Alignment.TopEnd)
                    .padding(end = 16.dp)
                    .offset(y = panelY.dp)
                    .graphicsLayer {
                        val scale = 0.85f + 0.15f * progress
                        scaleX = scale
                        scaleY = scale
                        alpha = progress.coerceIn(0f, 1f)
                        transformOrigin =
                            TransformOrigin(1f, if (below) 0f else 1f)
                    }
                    .width(232.dp).height(panelH.dp)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedRectangle(40.dp) },
                        effects = {
                            colorControls(
                                brightness = if (pal.dark) 0f else 0.2f,
                                saturation = 1.5f,
                            )
                            blur(
                                if (pal.dark) 8f.dp.toPx()
                                else 16f.dp.toPx()
                            )
                            lens(
                                24f.dp.toPx(), 48f.dp.toPx(),
                                depthEffect = true,
                            )
                        },
                        highlight = { Highlight.Plain },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    // 吃掉面板内点击，免得穿透到外层关闭。
                    .clickable(
                        interactionSource =
                            remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(vertical = 8.dp),
            ) {
                req.options.forEachIndexed { index, label ->
                    val on = index == req.selected
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    Row(
                        Modifier.fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 7.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (pressed) {
                                    if (pal.tinted) accent.copy(alpha = 0.14f)
                                    else if (pal.dark) Color.White
                                        .copy(alpha = 0.1f)
                                    else Color.Black.copy(alpha = 0.1f)
                                } else Color.Transparent
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) { req.onSelect(index); close() }
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label, fontSize = 16.sp,
                            fontWeight = if (on) FontWeight.SemiBold
                                else FontWeight.Medium,
                            color = if (on) accent else textColor,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = if (on) "已选中" else null,
                            tint = if (on) accent else Color.Transparent,
                            modifier = Modifier.padding(start = 8.dp)
                                .size(20.dp),
                        )
                    }
                }
        }
    }
}

// ---------------------------------------------------------------- 应用页

@Composable
private fun HostsPage(state: SettingsModel, log: LogBridge?, pal: Palette, backdrop: Backdrop) {
    val cats = remember { Hosts.categories().toList() }
    // 应用分类默认收起，只记住展开的分类。
    val expandedCats = state.expandedCats.value
    Column {
        LspStatusCard(state, log, pal)
        StyleCard(pal, backdrop) {
            // 总开关按图标开关，右边不放开关件：点电源图标切换，
            // 图标绿=开、灰=关。
            val masterOn = state.enabled.value
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp)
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
                        tint = if (!masterOn) pal.sub
                            else if (pal.tinted) pal.accent else EnabledDot,
                        modifier = Modifier.size(28.dp),
                    )
                }
                // 文字靠图标排，留 16dp 间距；不撑满整行，免得文字被推靠右。
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("启用液态玻璃 Dock", color = pal.fg, fontSize = 16.sp)
                    Text(
                        "关掉恢复原生底栏",
                        color = pal.sub, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        cats.forEach { cat ->
            val items = Hosts.hostsOf(cat)
            if (items.isEmpty()) return@forEach
            val open = expandedCats.contains(cat)
            val on = items.count { state.hostsEnabled.value.contains(it) }
            StyleCard(pal, backdrop) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { state.setCatExpanded(cat, !open) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(cat, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = pal.fg, modifier = Modifier.weight(1f))
                    Text(
                        "$on/${items.size}", fontSize = 13.sp,
                        color = if (pal.tinted) pal.accent else pal.sub,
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
                        tint = if (pal.tinted) pal.accent else pal.sub,
                        modifier = Modifier.size(20.dp).padding(start = 4.dp)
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
                        .background(if (pal.tinted) pal.accent else EnabledDot)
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
    val active = remember(log) { !log?.read().isNullOrBlank() }
    val bg = if (active) Color(0xFF173D2A) else Color(0xFF3A3A3C)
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
            .clip(RoundedCornerShape(24.dp)).background(bg)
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
 * 主题页（KernelSU 主题设置布局，截图 8297，不跳页）：居中手机
 * 预览 + 选项卡（主题/界面风格右边无框灰字弹悬浮弹窗）。
 */
@Composable
private fun ThemePage(
    state: SettingsModel, pal: Palette, backdrop: Backdrop,
    onOpenPopup: (OptionPopupRequest) -> Unit,
) {
    Column {
        Box(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            PhonePreview(pal)
        }
        Spacer(Modifier.height(20.dp))
        // 选项卡：主题/界面风格右边无框灰字弹悬浮弹窗（背景变暗、
        // 选中主色字打勾，触发器随风格分版）；下面是 Monet 调色盘
        // （同 KernelSU）：开关默认关，开了才出强调色，强调色选了
        // 非默认色才出色彩风格/色彩标准，选回默认就收起。
        StyleCard(pal, backdrop) {
            OptionPicker(
                icon = Icons.Filled.Contrast, title = "主题",
                options = listOf("跟随系统", "浅色", "深色"),
                selected = state.themeMode.value.coerceIn(0, 2),
                pal = pal, onOpenPopup = onOpenPopup,
            ) { state.setThemeMode(it) }
            Divider(pal)
            OptionPicker(
                icon = Icons.Filled.DisplaySettings, title = "界面风格",
                options = listOf("液态玻璃", "Miuix"),
                selected = state.uiStyle.value.coerceIn(0, 1),
                pal = pal, onOpenPopup = onOpenPopup,
            ) { state.setUiStyle(it) }
            Divider(pal)
            SwitchRow(
                Icons.Filled.Palette, "启用 Monet 颜色", "",
                state.monetEnabled.value, pal, backdrop,
                state::setMonetEnabled,
            )
            AnimatedVisibility(visible = state.monetEnabled.value) {
                Column {
                    Divider(pal)
                    OptionPicker(
                        icon = Icons.Filled.Edit, title = "强调色",
                        options = AccentColorNames,
                        selected = state.accentColor.value
                            .coerceIn(0, AccentColorNames.lastIndex),
                        pal = pal, onOpenPopup = onOpenPopup,
                    ) { state.setAccentColor(it) }
                    AnimatedVisibility(
                        visible = state.accentColor.value > 0
                    ) {
                        Column {
                            Divider(pal)
                            OptionPicker(
                                icon = Icons.Filled.Style, title = "色彩风格",
                                options = PaletteStyles.map { it.name },
                                selected = state.colorStyle.value
                                    .coerceIn(0, PaletteStyles.lastIndex),
                                pal = pal, onOpenPopup = onOpenPopup,
                            ) { state.setColorStyle(it) }
                            Divider(pal)
                            OptionPicker(
                                icon = Icons.Filled.Tune, title = "色彩标准",
                                options = listOf("SPEC_2021", "SPEC_2025"),
                                selected = state.colorSpec.value
                                    .coerceIn(0, 1),
                                pal = pal, onOpenPopup = onOpenPopup,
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
 * 圆角手机框里是渐变壁纸屏，真 LiquidBottomTabs 摆在手机底部
 * （同宿主玻璃参数，固定四格、固定显示标签），点按切格、
 * 选中胶囊可拖动（同真机）；容器静态（staticContainer）——
 * 按住拖动时整条 Dock 不缩放不位移，页面界面不动，胶囊自身
 * 按压放大/高光保留。壁纸深浅随设置主题，预览即当前主题效果。
 */
@Composable
private fun PhonePreview(pal: Palette) {
    var selected by remember { mutableIntStateOf(0) }
    val previewBackdrop = rememberLayerBackdrop()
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
                if (pal.tinted) pal.accent.copy(alpha = 0.55f)
                else pal.fg.copy(alpha = 0.35f),
                RoundedCornerShape(36.dp),
            )
            .padding(10.dp)
    ) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp))) {
            // 壁纸层：预览 Dock 的 backdrop 采样源，模糊折射的就是它。
            Box(Modifier.fillMaxSize().layerBackdrop(previewBackdrop)) {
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
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                // 手机框内宽只剩约 160dp，Dock 若按真机 64dp 高硬塞，
                // 胶囊会被挤成竖椭圆（截图变形根因）。按真机四格宽
                // 约 276dp 等比缩密度渲染：宽高、图标、文字、模糊
                // 一起缩，比例与真机一致；采样坐标是 px，不受影响。
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        baseDensity.density * 0.58f, baseDensity.fontScale,
                    )
                ) {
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
                            val nearest = progressValue.roundToInt()
                                .coerceIn(0, tabs.lastIndex)
                            val ink = if (index == nearest) pal.accent else Color.White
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
}

// ---------------------------------------------------------------- 日志页

/**
 * 日志页两个弹窗随界面风格分版，不混：
 * - 液态玻璃版：不在本页弹 Dialog——独立 Dialog 窗口采样不到
 *   页面 backdrop，面板只能实色（浅色纯白、深色 #1E1E2E，
 *   查看日志恒深色 #1C1C1E），与 miuix 实色面板混在一起；
 *   改把请求交给根层 GlassLogOverlay 页面内悬浮层采样内容层，
 *   按 Kyant DialogContent 原参数做真玻璃（同 GlassOptionPopup）。
 * - Miuix 版：本页 Dialog 窗口 surfaceContainer 实色面板，
 *   文字/强调色走 miuix scheme（Monet 强调色跟着走）。
 * 两个弹窗的内容本体共用，只换面板面与配色。
 */
@Composable
private fun LogPage(
    state: SettingsModel, log: LogBridge?, pal: Palette, backdrop: Backdrop,
    onOpenGlassOverlay: (LogOverlay) -> Unit,
) {
    val text = log?.read().orEmpty()
    var showLog by remember { mutableStateOf(false) }
    var showUpload by remember { mutableStateOf(false) }
    StyleCard(pal, backdrop) {
        SwitchRow(
            Icons.Filled.Description, "运行日志", "记录打开、关闭和页面关键步骤",
            state.logEnabled.value, pal, backdrop, state::setLogEnabled,
        )
        Divider(pal)
        ArrowRow(
            Icons.AutoMirrored.Filled.Article, "查看日志",
            if (text.isBlank()) "暂无日志" else "点击查看日志明细", pal,
        ) {
            if (pal.glass) onOpenGlassOverlay(LogOverlay.Log) else showLog = true
        }
        Divider(pal)
        ArrowRow(
            Icons.AutoMirrored.Filled.Article, "日志自动上传",
            when {
                state.githubToken.value.isBlank() -> "填一次 GitHub 令牌，日志自动同步到仓库"
                state.logUploadStatus.value.isBlank() -> "已开启，打开软件后自动上传"
                else -> state.logUploadStatus.value
            },
            pal,
        ) {
            state.refreshLogUploadStatus()
            if (pal.glass) onOpenGlassOverlay(LogOverlay.Upload) else showUpload = true
        }
    }
    if (showLog) {
        LogDialog(
            text = text,
            pal = pal,
            onDismiss = { showLog = false },
            onExport = { payload -> log?.export(payload) },
            onClear = { log?.clear() },
        )
    }
    if (showUpload) {
        SettingsDialog("日志自动上传", onDismiss = { showUpload = false }) { close ->
            UploadDialogContent(state, pal.sub, pal.accent, close)
        }
    }
}

/** 日志自动上传弹窗内容本体（两版共用，只换配色）。 */
@Composable
private fun UploadDialogContent(
    state: SettingsModel, subColor: Color, accentColor: Color,
    onClose: () -> Unit,
) {
    var tokenDraft by remember { mutableStateOf(state.githubToken.value) }
    Text(
        "打开软件后，运行日志会自动同步到 GitHub 仓库 " +
            "x59420/aurora-dock 的 logs/device-log.txt，不用再手动导出。" +
            "令牌只存在本机，不会进仓库。",
        color = subColor, fontSize = 14.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
    OutlinedTextField(
        value = tokenDraft,
        onValueChange = { tokenDraft = it },
        label = { Text("GitHub 令牌") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        // 输入框跟强调色走（此前走 Material 默认色，与整页脱节）。
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accentColor,
            focusedLabelColor = accentColor,
            cursorColor = accentColor,
            unfocusedBorderColor = subColor.copy(alpha = 0.5f),
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        if (state.logUploadStatus.value.isBlank()) "尚未上传过"
        else "最近状态：${state.logUploadStatus.value}",
        color = subColor, fontSize = 13.sp,
        modifier = Modifier.padding(top = 10.dp))
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        DialogButton("取消", subColor) { onClose() }
        DialogButton("立即上传", accentColor) {
            state.setGithubToken(tokenDraft.trim())
            state.uploadLogNow()
        }
        DialogButton("保存", accentColor) {
            state.setGithubToken(tokenDraft.trim())
            onClose()
        }
    }
}

/** Miuix 版弹窗面板：Dialog 窗口 surfaceContainer 实色，无描边。 */
@Composable
private fun SettingsDialog(
    title: String, onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val (progress, close) = rememberPopupProgress(onDismiss)
    Dialog(onDismissRequest = close) {
        val scheme = MiuixTheme.colorScheme
        DialogDimFade(progress)
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    val scale = 0.9f + 0.1f * progress
                    scaleX = scale
                    scaleY = scale
                    alpha = progress.coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.surfaceContainer)
                .padding(20.dp)
        ) {
            Text(title, color = scheme.onSurfaceContainer, fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold)
            content(close)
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

/** 查看日志弹窗配色（两版各传一套，内容本体共用）。 */
private class LogDialogColors(
    val title: Color, val sub: Color, val line: Color,
    val accent: Color, val danger: Color, val notice: Color,
)

/** Miuix 版查看日志：Dialog 窗口 surfaceContainer 实色，配色走 scheme。 */
@Composable
private fun LogDialog(
    text: String,
    pal: Palette,
    onDismiss: () -> Unit,
    onExport: (String) -> String?,
    onClear: () -> Unit,
) {
    val (progress, close) = rememberPopupProgress(onDismiss)
    Dialog(onDismissRequest = close) {
        val scheme = MiuixTheme.colorScheme
        DialogDimFade(progress)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 560.dp)
                .graphicsLayer {
                    val scale = 0.9f + 0.1f * progress
                    scaleX = scale
                    scaleY = scale
                    alpha = progress.coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.surfaceContainer).padding(16.dp)
        ) {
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
                onExport, onClear = { onClear(); close() },
            )
        }
    }
}

/**
 * 液态玻璃日志页弹窗（根层悬浮层）：参数对齐 Kyant catalog
 * DialogContent 原版，同 GlassOptionPopup——colorControls（浅色
 * brightness 0.2、saturation 1.5）+ blur（浅 16dp / 深 8dp）+
 * lens(24/48, depthEffect) + Highlight.Plain，容器色浅 #FAFAFA
 * α0.6 / 深 #121212 α0.4，dim 浅 #29293A α0.23 / 深 #121212
 * α0.56，accent 浅 #0088FF / 深 #0091FF，文字纯黑/纯白（次要
 * 文字 α0.68，同原版正文）。采样源是内容层 contentBackdrop，
 * 面板后透出页面内容的真模糊；圆角 40dp（原版全宽对话框
 * 48dp，此面板近全宽取 40dp，与 miuix 版 24dp 实色面板拉开
 * 区别）。点面板外/返回键关闭，切 tab 自动关闭（根层清状态）。
 */
@Composable
private fun GlassLogOverlay(
    overlay: LogOverlay, state: SettingsModel, log: LogBridge?,
    pal: Palette, backdrop: Backdrop, onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val dimColor = if (pal.dark) Color(0xFF121212).copy(alpha = 0.56f)
        else Color(0xFF29293A).copy(alpha = 0.23f)
    // 面板面强调色生效时轻染一层（alpha 保持原版口径）。
    val containerBase = if (pal.dark) Color(0xFF121212) else Color(0xFFFAFAFA)
    val containerColor = (if (pal.tinted) lerp(containerBase, pal.accent, 0.08f)
        else containerBase).copy(alpha = if (pal.dark) 0.4f else 0.6f)
    // 强调色生效时按钮/选中行跟强调色走；关 Monet 回 Kyant 原版蓝。
    val accent = if (pal.tinted) pal.accent
        else if (pal.dark) Color(0xFF0091FF) else Color(0xFF0088FF)
    val textColor = if (pal.dark) Color.White else Color.Black
    val subColor = textColor.copy(alpha = 0.68f)
    val (progress, close) = rememberPopupProgress(onDismiss)
    Box(
        Modifier.fillMaxSize()
            .focusRequester(focusRequester).focusable()
            .onKeyEvent {
                if (it.type == KeyEventType.KeyUp && it.key == Key.Back) {
                    close(); true
                } else false
            }
            .background(dimColor.copy(alpha = dimColor.alpha * progress.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { close() },
        contentAlignment = Alignment.Center,
    ) {
            Column(
                Modifier.padding(horizontal = 28.dp, vertical = 48.dp)
                    .graphicsLayer {
                        val scale = 0.9f + 0.1f * progress
                        scaleX = scale
                        scaleY = scale
                        alpha = progress.coerceIn(0f, 1f)
                    }
                    .fillMaxWidth()
                    .then(
                        if (overlay == LogOverlay.Log) {
                            Modifier.heightIn(max = 560.dp)
                        } else Modifier
                    )
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedRectangle(40.dp) },
                        effects = {
                            colorControls(
                                brightness = if (pal.dark) 0f else 0.2f,
                                saturation = 1.5f,
                            )
                            blur(
                                if (pal.dark) 8f.dp.toPx()
                                else 16f.dp.toPx()
                            )
                            lens(
                                24f.dp.toPx(), 48f.dp.toPx(),
                                depthEffect = true,
                            )
                        },
                        highlight = { Highlight.Plain },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    // 吃掉面板内点击，免得穿透到外层关闭。
                    .clickable(
                        interactionSource =
                            remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(20.dp),
            ) {
                when (overlay) {
                    LogOverlay.Upload -> {
                        Text("日志自动上传", color = textColor, fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold)
                        UploadDialogContent(state, subColor, accent, close)
                    }
                    LogOverlay.Log -> LogDialogContent(
                        log?.read().orEmpty(),
                        LogDialogColors(
                            title = textColor,
                            sub = subColor,
                            line = textColor,
                            accent = accent,
                            danger = if (pal.dark) Color(0xFFFF6B6B)
                                else Color(0xFFD32F2F),
                            notice = if (pal.dark) Color(0xFF8FD18F)
                                else Color(0xFF2E7D32),
                        ),
                        onExport = { payload -> log?.export(payload) },
                        onClear = { log?.clear(); close() },
                    )
                }
            }
    }
}

/** 查看日志内容本体（两版共用，只换配色）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.LogDialogContent(
    text: String,
    colors: LogDialogColors,
    onExport: (String) -> String?,
    onClear: () -> Unit,
) {
    val lines = text.lines().filter { it.isNotBlank() }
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
                val payload = if (checked.isEmpty()) lines.joinToString("\n")
                else checked.sorted().joinToString("\n") { lines[it] }
                val path = onExport(payload)
                notice = if (path != null) "已导出：$path" else "导出失败"
            }.padding(8.dp))
        val clipboardCtx = LocalContext.current
        Text("复制", color = colors.accent, fontSize = 14.sp,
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
 * 关于页（预览定版）：居中真应用图标 + Aurora Dock（顶部不显示版本）+
 * 一句话介绍；第一张卡 版本/仓库/作者/开源协议，第二张卡
 * 更新日志/鸣谢；底部「个人项目 · 非官方 · 非商业」。卡面随
 * 界面风格走 StyleCard（两版几何对齐，切换不位移），行排版
 * 与其它页一致（左右 16dp）。鸣谢点进去新开独立窗口
 * （CreditsActivity，用户 2026-12-18 定：改为新窗口、不要有
 * Dock），头像是五家官方 GitHub 头像以 base64 文本打包在
 * app/assets/credits（Kyant0 / big-dictator / aikavvak12una / YuKongA / LSPosed，离线可看，
 * 不联网拉图）；每行点按打开对应 GitHub。
 */
@Composable
private fun AboutMain(pal: Palette, backdrop: Backdrop) {
    val ctx = LocalContext.current
    val version = remember { moduleVersionName(ctx) }
    val icon = remember {
        runCatching {
            ctx.packageManager.getApplicationIcon("com.aurora.dock")
                .toBitmap(288, 288).asImageBitmap()
        }.getOrNull()
    }
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(20.dp))
        if (icon != null) {
            Image(
                icon, contentDescription = "Aurora Dock",
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .size(96.dp).clip(RoundedCornerShape(24.dp)),
            )
        }
        Text(
            "Aurora Dock", color = pal.fg, fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 16.dp),
        )
        Text(
            "用液态玻璃 Dock 替换应用的原生底栏",
            color = pal.sub, fontSize = 15.sp, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 8.dp),
        )
        StyleCard(pal, backdrop) {
            AboutRow("版本", version, pal, arrow = false) {}
            Divider(pal)
            AboutRow("仓库", "github.com/x59420/aurora-dock", pal) {
                openUrl(ctx, "https://github.com/x59420/aurora-dock")
            }
            Divider(pal)
            AboutRow("作者", "x59420", pal, arrow = false) {}
            Divider(pal)
            AboutRow("开源协议", "Apache-2.0", pal) {
                openUrl(
                    ctx,
                    "https://github.com/x59420/aurora-dock/blob/main/LICENSE",
                )
            }
        }
        StyleCard(pal, backdrop) {
            AboutRow("更新日志", "", pal) {
                openUrl(ctx, "https://github.com/x59420/aurora-dock/releases")
            }
            Divider(pal)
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
                .padding(top = 20.dp, bottom = 8.dp),
        )
    }
}

/** 关于页行：左标题、右值（次要色），可点行带右箭头。 */
@Composable
private fun AboutRow(
    title: String, value: String, pal: Palette,
    arrow: Boolean = true, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (arrow) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = pal.fg, fontSize = 16.sp)
        Spacer(Modifier.width(12.dp))
        Text(
            value, color = pal.sub, fontSize = 14.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        if (arrow) {
            Icon(
                Icons.Rounded.KeyboardArrowRight, contentDescription = null,
                tint = if (pal.tinted) pal.accent else pal.sub,
                modifier = Modifier.padding(start = 4.dp).size(20.dp),
            )
        }
    }
}

/**
 * 鸣谢独立窗口根组合（CreditsActivity，用户 2026-12-18 定：
 * 改为新窗口、不要有 Dock）：整窗只有背景 + 返回键 + 鸣谢
 * 列表，没有底部四格 Dock、没有顶栏。主题/风格/强调色走与
 * 设置页同一套 SettingsTheme 计算，两窗口外观一致；玻璃卡与
 * 玻璃返回键采样本窗背景层（口径同设置页 backdrop）。
 * 返回（左上按钮或系统返回键/手势）finish 回设置关于页。
 */
@Composable
internal fun GlassDockCredits(state: SettingsModel, onBack: () -> Unit) {
    SettingsTheme(state) { theme ->
        val pal = theme.pal
        val backdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize().background(pal.bg)) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(pal.bg))
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(
                        top = WindowInsets.statusBars.asPaddingValues()
                            .calculateTopPadding() + 12.dp,
                        bottom = WindowInsets.navigationBars.asPaddingValues()
                            .calculateBottomPadding() + 16.dp,
                    )
            ) {
                CreditsPage(pal, backdrop, onBack)
            }
        }
    }
}

/**
 * 鸣谢列表：头像 + 名称 + 用途，点行打开对应 GitHub。
 * 顶上不要标题（用户定）：只留返回，不设「鸣谢」大标题，
 * 关于主页顶上同样无「关于」标题（与 Dock 标签重复）。
 * 返回键随界面风格分版不混（用户定）：液态玻璃版是 Kyant
 * 玻璃圆钮（参数同 Dock 容器：vibrancy + blur 8dp +
 * lens 24/24 + 表面 α0.4，采样背景层同玻璃卡），Miuix 版
 * 没有玻璃返回键口径，就不弄、保持纯箭头。
 * 本页在独立窗口里（无 Dock），返回 finish 回关于页。
 */
@Composable
private fun CreditsPage(pal: Palette, backdrop: Backdrop, onBack: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        if (pal.glass) {
            Box(
                Modifier.padding(vertical = 4.dp).size(44.dp)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(22.dp) },
                        effects = {
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(24f.dp.toPx(), 24f.dp.toPx())
                        },
                        highlight = { Highlight.Default },
                        onDrawSurface = { drawRect(pal.surface) },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onBack,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "返回",
                    tint = if (pal.tinted) pal.accent else pal.fg,
                    modifier = Modifier.size(24.dp),
                )
            }
        } else {
            Row(
                Modifier.clickable(onClick = onBack)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "返回",
                    tint = pal.fg,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        StyleCard(pal, backdrop) {
            CreditRow(
                "credits/kyant0.b64", "Kyant0",
                "AndroidLiquidGlass · 玻璃渲染", pal,
            ) { openUrl(ctx, "https://github.com/Kyant0/AndroidLiquidGlass") }
            Divider(pal)
            CreditRow(
                "credits/liquidtab.b64", "big-dictator",
                "LiquidTab · 抖音页面适配", pal,
            ) { openUrl(ctx, "https://github.com/big-dictator/LiquidTab") }
            Divider(pal)
            CreditRow(
                "credits/tieba.b64", "aikavvak12una",
                "ForbidAd4TieBa · 贴吧加号搬位", pal,
            ) { openUrl(ctx, "https://github.com/aikavvak12una/ForbidAd4TieBa") }
            Divider(pal)
            CreditRow(
                "credits/miuix.b64", "Miuix",
                "YuKongA · compose-miuix-ui 设置页 UI", pal,
            ) { openUrl(ctx, "https://github.com/yukonga") }
            Divider(pal)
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
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (avatar != null) {
            Image(
                bitmap = avatar,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(CircleShape),
            )
        } else {
            Box(Modifier.size(48.dp).clip(CircleShape).background(pal.track))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = pal.fg, fontSize = 16.sp)
            Text(
                summary, color = pal.sub, fontSize = 13.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Icon(
            Icons.Rounded.KeyboardArrowRight, contentDescription = null,
            tint = if (pal.tinted) pal.accent else pal.sub,
            modifier = Modifier.size(20.dp),
        )
    }
}

// ---------------------------------------------------------------- 底部 Dock

@Composable
private fun TabIcon(index: Int, ink: Color) {
    val res = when (index) {
        0 -> R.drawable.tab_apps
        1 -> R.drawable.tab_theme
        2 -> R.drawable.tab_log
        else -> R.drawable.tab_about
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

/** 设置页自己的 Dock：四格（应用 / 主题 / 日志 / 关于），左右留白 40dp 固定（四格口径）。 */
@Composable
private fun SettingsDock(selected: Int, backdrop: Backdrop, dark: Boolean, accent: Color, onSelect: (Int) -> Unit) {
    val tabs = listOf("应用", "主题", "日志", "关于")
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
                    val nearest = progressValue.roundToInt().coerceIn(0, tabs.lastIndex)
                    val ink = if (index == nearest) accent
                        else if (dark) Color(0xFFEDEDED) else Color(0xFF161616)
                    TabIcon(index, ink)
                    Text(label, color = ink, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}
