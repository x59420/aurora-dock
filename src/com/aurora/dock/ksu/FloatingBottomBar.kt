// Adapted from compose-miuix-ui example (IosLiquidGlassNavigationBar) — Apache 2.0.

package com.aurora.dock.ksu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import com.aurora.dock.ksu.liquid.InnerShadow
import com.aurora.dock.ksu.liquid.innerShadow
import com.aurora.dock.ksu.liquid.lens
import com.aurora.dock.ksu.liquid.rememberCombinedBackdrop
import com.aurora.dock.ksu.liquid.vibrancy
import com.aurora.dock.ksu.animation.DampedDragAnimation
import com.aurora.dock.ksu.animation.InteractiveHighlight
import androidx.compose.foundation.isSystemInDarkTheme
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.highlight.BloomStroke
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.highlight.LightPosition
import top.yukonga.miuix.kmp.blur.highlight.LightSource
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.sensor.rememberDeviceTilt
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

val LocalFloatingBottomBarTabScale = staticCompositionLocalOf { { 1f } }

/**
 * 这一层是「被拎起来的那颗」取样用的预览层。
 *
 * 用户在预览层里看到的永远是**实心那颗**：拖动时胶囊走到哪，里面就是实心的图标 +
 * 高亮色，不会出现「胶囊已经滑到下一格、里面还是线框」的断层。
 */
val LocalFloatingBottomBarSample = staticCompositionLocalOf { false }

private val iosIndicatorSpecular: Highlight = Highlight(
    width = 1.dp,
    alpha = 1f,
    style = BloomStroke(
        color = Color.White.copy(alpha = 0.12f),
        innerBlurRadius = 2.0.dp,
        primaryLight = LightSource(
            position = LightPosition(0.5f, -0.3f, -0.05f),
            color = Color.White,
            intensity = 1f,
        ),
        secondaryLight = LightSource(
            position = LightPosition(0.5f, 0.8f, -0.5f),
            color = Color.White,
            intensity = 0.4f,
        ),
        dualPeak = true,
    ),
)

// Mirrors miuix-blur HighlightStyle's LIGHT_REF — keep in sync.
private const val LIGHT_REF_X = 0.5f
private const val LIGHT_REF_Y = 0.7f
private const val GRAVITY_DIR_THRESHOLD_SQ = 0.01f // |g_xy| > 0.1, ≈ 6° tilt
private const val GRAVITY_ANGLE_STEP_RAD = (3.0 * PI / 180.0).toFloat()

/** Tracks gravity for a `dualPeak` highlight's primary light, with an extra UV-clockwise offset on top. */
@Composable
private fun rememberQuantizedGravityAngle(): State<Float> {
    val tiltState = rememberDeviceTilt()
    return remember(tiltState) {
        derivedStateOf {
            val tilt = tiltState.value
            val magnitudeSquared = tilt.gravityX * tilt.gravityX + tilt.gravityY * tilt.gravityY
            if (magnitudeSquared > GRAVITY_DIR_THRESHOLD_SQ) {
                (atan2(tilt.gravityY, tilt.gravityX) / GRAVITY_ANGLE_STEP_RAD).roundToInt() * GRAVITY_ANGLE_STEP_RAD
            } else {
                (-PI / 2).toFloat()
            }
        }
    }
}

@Composable
private fun rememberGravityRotatedHighlight(
    base: Highlight,
    extraDegrees: Float = 0f,
): State<Highlight> {
    val baseStyle = base.style as BloomStroke
    val angle = rememberQuantizedGravityAngle()
    return remember(angle, base, extraDegrees) {
        derivedStateOf {
            val basePrimary = baseStyle.primaryLight
            val rad = angle.value + (extraDegrees * PI / 180.0).toFloat()
            base.copy(
                style = baseStyle.copy(
                    primaryLight = basePrimary.copy(
                        position = LightPosition(
                            x = LIGHT_REF_X + cos(rad),
                            y = LIGHT_REF_Y + sin(rad),
                            z = basePrimary.position.z,
                        ),
                    ),
                ),
            )
        }
    }
}

val LocalFloatingBottomBarTabProgress = androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.State<Float>> { androidx.compose.runtime.mutableStateOf(0f) }

@Composable
fun RowScope.FloatingBottomBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val scale = LocalFloatingBottomBarTabScale.current
    Column(
        modifier
            .semantics(mergeDescendants = true) {
                this.selected = selected
                role = Role.Tab
                onClick {
                    onClick()
                    true
                }
            }
            .onKeyEvent { event ->
                val activationKey = event.key == Key.Enter ||
                        event.key == Key.NumPadEnter || event.key == Key.Spacebar
                if (activationKey) {
                    if (event.type == KeyEventType.KeyUp) onClick()
                    true
                } else false
            }
            .focusable()
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val scale = scale()
                scaleX = scale
                scaleY = scale
            },
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

@Composable
fun FloatingBottomBar(
    modifier: Modifier = Modifier,
    selectedIndex: Int,
    onSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    isBlurEnabled: Boolean = true,
    /**
     * 胶囊的实测宽度。
     *
     * KernelSU 那边是 `width(IntrinsicSize.Min)`（按内容自己撑开），因为它的底栏铺满屏宽。
     * 我们这边宽度是宿主算好后传进来的（要比原生窄、还要留出右边「＋」），
     * 让胶囊死按这个宽度走，玻璃采样区域和实际画出来的形状才对得上。
     * 传 null 时保持 KernelSU 原样。
     */
    barWidth: Dp? = null,
    /** 胶囊高度；内部内容高 8dp 作为上下留白，和 KernelSU 的 64 / 56 是同一套比例。 */
    barHeight: Dp = 64.dp,
    /**
     * 玻璃表面不透明度 0..1。
     *
     * 1f（默认）时取值和以前完全一致，外观一点不变；调小只是把表面那层颜色变淡，
     * 模糊 / 折射 / 高光这些参数一个都不动。
     */
    surfaceAlpha: Float = 1f,
    /** 隐藏玻璃背景：不画那块玻璃，只留图标。默认关。 */
    hideSurface: Boolean = false,
    /** 深浅色：null = 跟随系统（默认，和以前一样）。 */
    darkOverride: Boolean? = null,
    /**
     * 图标 / 文字的颜色。null = 用主题的 onSurface。
     *
     * 宿主自己给的配色（微信绿、玻璃层按深浅色算出来的灰）走这个参数，不依赖主题：
     * Miuix 的 onSurface 跟着主题走，宿主自己的深浅色和系统不一致时会对不上，
     * 深色玻璃上压一行深色字 —— 看着就是「文字和图标没颜色」。
     */
    contentColor: Color? = null,
    /** 拖动时被拎起来的那一颗用的颜色（0 = 不指定，跟随 contentColor）。 */
    accentOverride: Int = 0,
    content: @Composable RowScope.((Int) -> Unit, Float) -> Unit
) {
    val isInDark = darkOverride ?: isSystemInDarkTheme()
    val pillShape = remember { CircleShape }
    // 选中块 / 拖动高亮用的强调色。
    // 以前这里取的是 Miuix 主题的 primary —— 那是**我们自己的**主题色，跟宿主没关系，
    // 贴吧 / Instagram 上就成了一块绿色（用户报的「高亮怎么是绿色」）。
    // 宿主给了强调色就用宿主的（它自己底栏的选中色 / 品牌色），没有才退回主题色。
    val accentColor = if (accentOverride != 0) Color(accentOverride)
                      else MiuixTheme.colorScheme.primary
    val tabContentColor = contentColor ?: MiuixTheme.colorScheme.onSurface
    val surfaceContainer = MiuixTheme.colorScheme.surfaceContainer
    // 默认值（surfaceAlpha = 1f、不隐藏）算出来和以前完全一致：仍是不透明的这一层。
    val surfaceScale = surfaceAlpha.coerceIn(0f, 1f)
    // 深色以前给的是**不透明**的 #242424，而它是画在模糊层上面的：
    // 等于把整块玻璃盖死 —— 深色下就只剩一块死灰，映射画面 / 折射 / 高光全都看不见。
    // 现在浅色深色用同一套透明度，深色只是换一个更沉的中性色。
    //
    // 0.1.7：把表面再压透一档，并且**不再有实色分支**。
    // 用户报的「底栏没有透明」（Instagram / 得物 / 拼多多 / 淘宝 / 闲鱼 / 贴吧 全都一样）
    // 根子就在这两条：浅色 0.40 的表面色在白色页面上就是一块灰白板；
    // 而 AGSL 不可用时直接画实色 —— 怎么看都是原生底栏没动过。
    val surfaceTint = if (isInDark) Color(0xFF1B1C21) else surfaceContainer
    val containerColor = when {
        hideSurface -> Color.Transparent
        // 0.1.9：表面再压透一档。
        // 0.1.7 的 0.26 / 0.32 在白底页面（淘宝 / 拼多多 / 闲鱼）上看起来仍然是一块灰白板，
        // 用户就是看着这块板说「底栏透明没生效」。现在交回给底下的真实内容：
        // 玻璃只留一层很淡的底色 + 模糊 / 折射 / 高光，那才是液态玻璃该有的样子。
        isBlurEnabled -> surfaceTint.copy(alpha = (if (isInDark) 0.22f else 0.14f) * surfaceScale)
        // 没有 AGSL（< Android 13 / 着色器编译失败）时，界面层会把采样到的画面
        // 直接铺在胶囊里（见 IsoOverlay），这里只留更淡的一层，别把它盖掉。
        else -> (if (isInDark) Color(0xFF15161A) else Color.White)
            .copy(alpha = (if (isInDark) 0.28f else 0.20f) * surfaceScale)
    }

    val tabsBackdrop = rememberLayerBackdrop()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val animationScope = rememberCoroutineScope()
    val dragProgress = remember { androidx.compose.runtime.mutableFloatStateOf(selectedIndex.toFloat()) }
    /**
     * 拖动时"真正跟手"的那条进度。
     *
     * [DampedDragAnimation.value] 是弹簧出来的，手指已经到下一格了它还在路上 ——
     * 用户说的「高亮不够跟手」就是这条：高亮块 / 被拎起来的那颗落后半拍。
     * 拖动期间改用这一条（按手指位移原样累加，不过弹簧），松手后再交回弹簧值。
     */
    val rawProgress = remember { androidx.compose.runtime.mutableFloatStateOf(selectedIndex.toFloat()) }
    val dragging = remember { androidx.compose.runtime.mutableStateOf(false) }


    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    var totalWidthPx by remember { mutableFloatStateOf(0f) }

    val offsetAnimation = remember { Animatable(0f) }
    val rubberBandPx = with(density) { 4.dp.toPx() }
    val panelOffset by remember(rubberBandPx) {
        derivedStateOf {
            if (totalWidthPx == 0f) {
                0f
            } else {
                val fraction = (offsetAnimation.value / totalWidthPx).fastCoerceIn(-1f, 1f)
                rubberBandPx * fraction.sign * EaseOut.transform(abs(fraction))
            }
        }
    }

    var currentIndex by remember { mutableIntStateOf(selectedIndex) }
    val onSelectedUpdated by rememberUpdatedState(onSelected)

    fun indexAt(positionX: Float): Int {
        if (tabWidthPx == 0f) return currentIndex
        val horizontalPaddingPx = with(density) { 4.dp.toPx() }
        val logicalX = if (isLtr) positionX else totalWidthPx - positionX
        return ((logicalX - horizontalPaddingPx) / tabWidthPx)
            .toInt()
            .coerceIn(0, tabsCount - 1)
    }

    val dampedDragAnimation = remember(animationScope, tabsCount, density, isLtr) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = selectedIndex.toFloat(),
            valueRange = 0f..(tabsCount - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 78f / 56f,
            canDrag = { offset ->
                offset.x in 0f..totalWidthPx
            },
            onDragStarted = { position ->
                val v = indexAt(position.x).toFloat()
                dragging.value = true
                rawProgress.floatValue = v
                dragProgress.floatValue = v
                updateValue(v)
            },
            onDragStopped = {
                val targetIndex = targetValue.roundToInt().coerceIn(0, tabsCount - 1)
                if (currentIndex != targetIndex) {
                    currentIndex = targetIndex
                    onSelectedUpdated(targetIndex)
                }
                dragProgress.floatValue = targetIndex.toFloat()
                rawProgress.floatValue = targetIndex.toFloat()
                dragging.value = false
                updateValue(targetIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDragCancelled = {
                dragProgress.floatValue = currentIndex.toFloat()
                rawProgress.floatValue = currentIndex.toFloat()
                dragging.value = false
                updateValue(currentIndex.toFloat())
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDrag = { _, dragAmount ->
                if (tabWidthPx > 0f && dragAmount.x != 0f) {
                    val next = (targetValue + dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f)
                        .coerceIn(0f, (tabsCount - 1).toFloat())
                    updateValue(next)
                    dragProgress.floatValue = next
                    rawProgress.floatValue = next
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            }
        )
    }

    val progressValue = dampedDragAnimation.progress.value
    // 高亮块 / 取样胶囊的位置：拖动期间用跟手的原始进度，其余时候用弹簧值。
    // 读的都是 snapshot state，写在 graphicsLayer / composition 里都能自己刷新。
    val followProgress: () -> Float = {
        if (dragging.value) rawProgress.floatValue else dampedDragAnimation.value
    }
    LaunchedEffect(selectedIndex) {
        dragProgress.floatValue = selectedIndex.toFloat()
        rawProgress.floatValue = selectedIndex.toFloat()
        if (currentIndex != selectedIndex) {
            currentIndex = selectedIndex
            dampedDragAnimation.animateToValue(selectedIndex.toFloat())
        }
    }

    fun activateTab(index: Int) {
        if (index !in 0 until tabsCount) return
        // 和 KernelSU 原版有意不同：点当前已选中的 tab 也要回调宿主。
        // 抖音原生底栏那一下「再点首页回到顶部 / 重新拉推荐流」就是靠重复点击做的，
        // 原版只在 currentIndex 变化时回调，等于把重复点击吞掉了。
        currentIndex = index
        onSelectedUpdated(index)
        dampedDragAnimation.animateToValue(index.toFloat())
    }

    // InteractiveHighlight 内部构造 RuntimeShader，只有 API 33+ 才有；
    // 33 以上与上游一致，低版本只是没有按下泛光。
    val interactiveHighlight = remember(animationScope, tabWidthPx, dampedDragAnimation) {
        if (android.os.Build.VERSION.SDK_INT < 33) null else InteractiveHighlight(
            animationScope = animationScope,
            position = { size, _ ->
                Offset(
                    if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                    else size.width - (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset,
                    size.height / 2f
                )
            }
        )
    }

    val baseHighlight = rememberGravityRotatedHighlight(iosIndicatorSpecular, extraDegrees = -45f)
    val pillHighlight = rememberGravityRotatedHighlight(iosIndicatorSpecular, extraDegrees = 90f)

    val combinedBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)

    val innerHeight = barHeight - 8.dp
    Box(
        modifier = modifier.then(
            if (barWidth != null) Modifier.width(barWidth) else Modifier.width(IntrinsicSize.Min)
        ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            Modifier
                .onGloballyPositioned { coords ->
                    totalWidthPx = coords.size.width.toFloat()
                    val contentWidthPx = totalWidthPx - with(density) { 8.dp.toPx() }
                    tabWidthPx = (contentWidthPx / tabsCount).coerceAtLeast(0f)
                }
                .selectableGroup()
                .graphicsLayer { translationX = panelOffset }
                .dropShadow(
                    shape = pillShape,
                    shadow = Shadow(
                        radius = 10.dp,
                        color = Color.Black,
                        alpha = if (isInDark) 0.2f else 0.1f,
                    ),
                )
                .then(
                    if (isBlurEnabled && !hideSurface) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { pillShape },
                            effects = {
                                padding = maxOf(padding, 40.dp.toPx())
                                vibrancy()
                                blur(4.dp.toPx(), 4.dp.toPx())
                                // 折射收小一档：背景是微信这种大色块页面，
                                // 24dp 的折射量会把内容扭得太夸张，看着像在晃。
                                lens(
                                    refractionHeight = 13.dp.toPx(),
                                    refractionAmount = 11.dp.toPx(),
                                )
                            },
                            highlight = { baseHighlight.value.copy(alpha = 0.75f) },
                            layerBlock = {
                                val width = size.width.coerceAtLeast(1f)
                                val s = lerp(1f, 1f + 16.dp.toPx() / width, dampedDragAnimation.pressProgress)
                                scaleX = s
                                scaleY = s
                            },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                    } else if (!hideSurface) {
                        Modifier.background(containerColor, pillShape)
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (isBlurEnabled) {
                        (interactiveHighlight?.modifier ?: Modifier).then(interactiveHighlight?.gestureModifier ?: Modifier)
                    } else Modifier
                )
                .then(dampedDragAnimation.modifier)
                .height(barHeight)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides tabContentColor,
                LocalFloatingBottomBarTabProgress provides dampedDragAnimation.progress,
            ) {
                content(::activateTab, if (dragging.value) rawProgress.floatValue else progressValue)
            }
        }

        if (isBlurEnabled) {
            CompositionLocalProvider(
                LocalFloatingBottomBarTabScale provides {
                    lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
                },
                // 这一层是「按住拖动时拎起来的那颗」取样用的底图 —— 玻璃上被拎起来的那颗胶囊
                // 就是从这里取样的，所以这一层的颜色 = 拖动时看到的颜色。
                //
                // 0.1.4 把它从主题色改成了正文色（onSurface）：宿主配了 accent（微信绿）时，
                // 正文色在深色玻璃上基本看不见，用户看到的就是「长按一拖，文字和图标没颜色了」。
                // 现在按「被拎起来就该是高亮色」来：有 accent 用 accent，没有才用正文色。
                LocalContentColor provides
                        (if (accentOverride != 0) Color(accentOverride) else tabContentColor),
                LocalFloatingBottomBarSample provides true,
            ) {
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { pillShape },
                            effects = {
                                vibrancy()
                                blur(4.dp.toPx(), 4.dp.toPx())
                                // 折射收小一档：背景是微信这种大色块页面，
                                // 24dp 的折射量会把内容扭得太夸张，看着像在晃。
                                lens(
                                    refractionHeight = 13.dp.toPx(),
                                    refractionAmount = 11.dp.toPx(),
                                )
                            },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                        .then(interactiveHighlight?.modifier ?: Modifier)
                        .height(innerHeight)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = { content(::activateTab, if (dragging.value) rawProgress.floatValue else progressValue) }
                )
            }
        }

        if (tabWidthPx > 0f) {
            val tabWidthDp = with(density) { tabWidthPx.toDp() }
            if (isBlurEnabled) {
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .graphicsLayer {
                            val progressOffset = followProgress() * tabWidthPx
                            translationX = if (isLtr) progressOffset + panelOffset else -progressOffset + panelOffset
                        }
                        .drawBackdrop(
                            backdrop = combinedBackdrop,
                            shape = { pillShape },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                lens(
                                    refractionHeight = 10.dp.toPx() * progress,
                                    refractionAmount = 14.dp.toPx() * progress,
                                    depthEffect = true,
                                    chromaticAberration = 0.5f,
                                )
                            },
                            highlight = { pillHighlight.value.copy(alpha = dampedDragAnimation.pressProgress) },
                            layerBlock = {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                                val velocity = dampedDragAnimation.velocity / 10f
                                scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress
                                drawRect(
                                    color = if (!isInDark) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.1f),
                                    alpha = 1f - progress,
                                )
                                drawRect(Color.Black.copy(alpha = 0.03f * progress))
                            },
                        )
                        .innerShadow(shape = pillShape) {
                            InnerShadow(
                                radius = 8.dp * dampedDragAnimation.pressProgress,
                                color = Color.Black.copy(alpha = 0.15f),
                                alpha = dampedDragAnimation.pressProgress,
                            )
                        }
                        .height(56.dp)
                        .width(tabWidthDp)
                )
            } else {
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .graphicsLayer {
                            val progressOffset = followProgress() * tabWidthPx
                            translationX = if (isLtr) progressOffset + panelOffset else -progressOffset + panelOffset
                        }
                        .clip(pillShape)
                        .background(accentColor.copy(alpha = 0.15f), pillShape)
                        .height(innerHeight)
                        .width(tabWidthDp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // 无模糊（低版本 / AGSL 不可用）时的选中块：颜色和主层保持一致 ——
                    // 有 accent 用 accent，没有才是正文色，别在这里退回主题的蓝。
                    CompositionLocalProvider(
                        LocalContentColor provides
                                (if (accentOverride != 0) Color(accentOverride) else tabContentColor),
                        LocalFloatingBottomBarSample provides true
                    ) {
                        Row(
                            Modifier
                                .clearAndSetSemantics {}
                                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                                .requiredWidth(with(density) { (totalWidthPx - 8.dp.toPx()).toDp() })
                                .height(innerHeight)
                                .graphicsLayer {
                                    val progressOffset = dampedDragAnimation.value * tabWidthPx
                                    translationX = if (isLtr) -progressOffset else progressOffset
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            content = { content(::activateTab, if (dragging.value) rawProgress.floatValue else progressValue) },
                        )
                    }
                }
            }
        }
    }
}
