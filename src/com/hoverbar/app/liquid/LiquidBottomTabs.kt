// Adapted from Kyant0/AndroidLiquidGlass catalog LiquidBottomTabs (Apache 2.0):
// container/sample/capsule layers, springs and effects follow the original.
// Drag gestures sit on the selected capsule only, as in the original,
// except named hosts that opt into whole-bar long-press drag below.
// Retained adaptations (user-confirmed): repeat-tap on current tab callbacks
// host, host brand accent colour,
// avatar tab, hide-glass setting, no-blur fallback,
// dark/content-colour overrides, fixed bar width from host geometry,
// drag-state callback for backdrop recording, nearest-tab progress for
// icon highlight.

package com.hoverbar.app.liquid

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

@Composable
fun LiquidBottomTabs(
    selectedIndex: Int,
    onSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    isBlurEnabled: Boolean = true,
    /** 宿主算好的 Dock 宽度；null = 跟随 modifier 的宽度（设置页预览）。 */
    barWidth: Dp? = null,
    /** 隐藏玻璃背景：不画那块玻璃，只留图标。 */
    hideSurface: Boolean = false,
    /** 深浅色：null = 跟随系统。 */
    darkOverride: Boolean? = null,
    /** 图标/文字颜色；null = 主题 onSurface。宿主配色走这里。 */
    contentColor: Color? = null,
    /** 宿主品牌强调色（0 = 不指定，退回主题色）。 */
    accentOverride: Int = 0,
    /** 拖动状态回调：宿主层据此冻结/恢复背景采样。 */
    onDraggingChanged: (Boolean) -> Unit = {},
    /**
     * 视频流收起进度 0..1（平台能力，六家直接全屏视频界面用）：
     * 整条宽度/高度插值到左下角约 50dp 圆，底边与左边缘锚定；
     * 非选中格与文字由调用方按同一进度淡出，选中图标滑到圆心。
     */
    collapseProgress: Float = 0f,
    /** 收起态点圆展开。 */
    onCollapsedTap: () -> Unit = {},
    /** 容器静态：胶囊可拖、高光/胶囊按压反馈保留，但整条容器
     *  不缩放不位移（panelOffset 恒 0）。设置页手机预览用——
     *  预览 Dock 要能拖，按住时页面界面不要动。 */
    staticContainer: Boolean = false,
    /** 选中胶囊表面色透明度；默认 0.1，调低透图标原色（QQ 动态格）。 */
    capsuleSurfaceAlpha: Float = 0.1f,
    /**
     * 长按整条 Dock 拖动高亮跟手指（腾讯先锋/丝目/YouTube/Instagram
     * 点名，默认关）：原版只拖选中胶囊那一格，手指不在胶囊上长按
     * 拖高亮不动；开了整条 Dock 长按后高亮按手指位置走、松手切
     * 落点格，胶囊自己的即时拖动手势停用免得两套打架，点按不变。
     */
    longPressDragWholeBar: Boolean = false,
    content: @Composable RowScope.((Int) -> Unit, Float, Float) -> Unit
) {
    val isLightTheme = !(darkOverride ?: isSystemInDarkTheme())
    val accentColor = if (accentOverride != 0) Color(accentOverride)
                      else MiuixTheme.colorScheme.primary
    val tabContentColor = contentColor ?: MiuixTheme.colorScheme.onSurface
    val containerColor = when {
        hideSurface -> Color.Transparent
        else -> (if (isLightTheme) Color(0xFFFAFAFA) else Color(0xFF121212))
            .copy(alpha = 0.4f)
    }

    val tabsBackdrop = rememberLayerBackdrop()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val animationScope = rememberCoroutineScope()
    var draggedPx = 0f
    var currentIndex by remember { mutableIntStateOf(selectedIndex) }
    val onSelectedUpdated by rememberUpdatedState(onSelected)

    val collapse = collapseProgress.coerceIn(0f, 1f)
    val collapsedInteraction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val collapsed = collapse > 0.5f
    // 收起圆直径：max(48dp, 栏高 64dp × 0.78) ≈ 50dp。
    val circleDp = 50f.dp
    val shownWidth = if (barWidth != null) {
        lerp(barWidth.value, circleDp.value, collapse).dp
    } else null
    val containerHeight = lerp(64f, circleDp.value, collapse).dp
    val capsuleHeight = lerp(56f, 42f, collapse).dp
    val capsuleAlpha = (1f - collapse * 2f).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier.then(if (shownWidth != null) Modifier.width(shownWidth) else Modifier),
        contentAlignment = Alignment.CenterStart
    ) {
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }
        val totalWidthPx = constraints.maxWidth.toFloat()

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, staticContainer) {
            derivedStateOf {
                if (staticContainer) return@derivedStateOf 0f
                val fraction = (offsetAnimation.value / totalWidthPx).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        // tabWidth 随收起动画每帧变：不能进 remember 键，否则拖动动画与
        // 高光着色器每帧重建（RuntimeShader 反复编译）压满主线程。
        // 回调里读最新值，对象本身只按结构参数重建。
        val tabWidthNow by rememberUpdatedState(tabWidth)
        val dampedDragAnimation = remember(animationScope, tabsCount, density, isLtr) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {
                    // 原版：按下不跳格；点按切页靠每格 clickable。
                    draggedPx = 0f
                    onDraggingChanged(true)
                },
                onDragStopped = {
                    val targetIndex = targetValue.roundToInt().coerceIn(0, tabsCount - 1)
                    // 点按（几乎无位移）不改选中，交给 clickable，避免竞态回滚；
                    // 重复点当前格也回调宿主（抖音回顶部靠这个）。
                    if (abs(draggedPx) > tabWidthNow * 0.1f && currentIndex != targetIndex) {
                        currentIndex = targetIndex
                        onSelectedUpdated(targetIndex)
                    }
                    onDraggingChanged(false)
                    updateValue(
                        if (abs(draggedPx) > tabWidthNow * 0.1f) targetIndex.toFloat()
                        else currentIndex.toFloat()
                    )
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDragCancelled = {
                    onDraggingChanged(false)
                    updateValue(currentIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    if (tabWidthNow > 0f && dragAmount.x != 0f) {
                        updateValue(
                            (targetValue + dragAmount.x / tabWidthNow * if (isLtr) 1f else -1f)
                                .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                        )
                        draggedPx += dragAmount.x
                        animationScope.launch {
                            offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                        }
                    }
                }
            )
        }

        // content 只需要最近格决定高亮：derivedStateOf 收窄重组。
        val nearestProgress by remember(dampedDragAnimation) {
            derivedStateOf { dampedDragAnimation.progress.value.roundToInt().toFloat() }
        }
        LaunchedEffect(selectedIndex) {
            if (currentIndex != selectedIndex) {
                currentIndex = selectedIndex
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        // 整条长按拖松手后，手指下那格的 clickable 可能补发一次点击：
        // 同格 300ms 内不重复回调宿主，免得原生格子被点两次。
        var wholeBarDragEndAt by remember { mutableLongStateOf(0L) }
        var wholeBarDragEndIndex by remember { mutableIntStateOf(-1) }
        fun activateTab(index: Int) {
            if (index !in 0 until tabsCount) return
            if (longPressDragWholeBar && index == wholeBarDragEndIndex &&
                android.os.SystemClock.uptimeMillis() - wholeBarDragEndAt < 300L) return
            currentIndex = index
            onSelectedUpdated(index)
            dampedDragAnimation.animateToValue(index.toFloat())
        }

        // InteractiveHighlight 内部构造 RuntimeShader，API 33+ 才有。
        val interactiveHighlight = remember(animationScope, dampedDragAnimation) {
            if (android.os.Build.VERSION.SDK_INT < 33) null else InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidthNow + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidthNow + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }


        // 整条长按拖动手势（四家点名）：只挂主 Row 一处，整条 Dock
        // 任意一格（含选中格，胶囊是盖在上面的兄弟层、触摸照样进
        // 主 Row）长按后高亮按手指位置走，松手切落点格。
        // 不能用 detectDragGesturesAfterLongPress：它等的是没被消费
        // 的按下，而每格 clickable 先把按下消费掉，长按永远触发不
        // 了（2026-12-26 四家真机长按还是不跟手根因）。这里在
        // Initial pass（clickable 消费之前）看事件：按下先不抢、
        // 普通点按照常切页。灵敏度（2026-12-26 四家点名）：不等
        // 系统长按时间（约 400ms），停够 180ms 就接管；横向拖出
        // 一小段也立刻接管，不因手指先动就取消；接管后胶囊按手指
        // 绝对位置直跟（snapValue，不走弹簧滞后）。之后移动和
        // 松手在 Initial pass 消费掉，clickable 不再补发点击。
        fun Modifier.wholeBarLongPressDrag(): Modifier =
            if (!longPressDragWholeBar || collapsed) this
            else this.pointerInput(tabsCount) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    var lastPosition = down.position
                    var longPressed = true
                    // 180ms 就接管：系统长按时间太钝，手指按住拖
                    // 半天高亮才动。普通点按在 180ms 内抬起，不受影响。
                    withTimeoutOrNull(180L) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes
                                .firstOrNull { it.id == down.id }
                            if (change == null ||
                                change.changedToUpIgnoreConsumed() ||
                                !change.pressed
                            ) {
                                longPressed = false
                                break
                            }
                            lastPosition = change.position
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            // 横向先拖出一小段：立刻接管跟手指，
                            // 不再像以前那样一动就取消长按。
                            if (abs(dx) > viewConfiguration.touchSlop * 0.75f &&
                                abs(dx) > abs(dy)
                            ) {
                                break
                            }
                            // 纵向滑出太多（上滑收起等）：不抢手势。
                            if (abs(dy) > viewConfiguration.touchSlop * 2.5f &&
                                abs(dy) > abs(dx)
                            ) {
                                longPressed = false
                                break
                            }
                        }
                    }
                    if (!longPressed) return@awaitEachGesture

                    draggedPx = 0f
                    // 胶囊中心直接对手指绝对位置（扣掉 Row 左侧 4dp
                    // 内边距），不按累计位移慢慢追。
                    fun valueAt(position: Offset): Float {
                        if (tabWidthNow <= 0f) return currentIndex.toFloat()
                        val raw = (position.x - 4f.dp.toPx()) / tabWidthNow - 0.5f
                        return (if (isLtr) raw else (tabsCount - 1) - raw)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    }
                    var dragValue = valueAt(lastPosition)
                    onDraggingChanged(true)
                    dampedDragAnimation.press()
                    dampedDragAnimation.snapValue(dragValue)

                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes
                            .firstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (change.changedToUpIgnoreConsumed() ||
                            !change.pressed
                        ) {
                            change.consume()
                            break
                        }
                        val dragAmount = change.positionChange()
                        if (dragAmount != Offset.Zero) {
                            change.consume()
                            draggedPx += dragAmount.x
                            // 绝对位置直跟：事件合并/丢帧也不丢位移，
                            // 胶囊不走弹簧滞后，手指到哪高亮到哪。
                            dragValue = valueAt(change.position)
                            dampedDragAnimation.snapValue(dragValue)
                            animationScope.launch {
                                offsetAnimation.snapTo(
                                    offsetAnimation.value + dragAmount.x
                                )
                            }
                        }
                    }

                    if (cancelled) {
                        onDraggingChanged(false)
                        dampedDragAnimation.updateValue(currentIndex.toFloat())
                        dampedDragAnimation.release()
                    } else {
                        // 落点按手指最后位置算，不等 snapTo 协程跑完
                        // 才更新的动画 targetValue，快拖快松也不丢格。
                        val targetIndex = dragValue
                            .roundToInt().coerceIn(0, tabsCount - 1)
                        wholeBarDragEndAt =
                            android.os.SystemClock.uptimeMillis()
                        wholeBarDragEndIndex = targetIndex
                        if (currentIndex != targetIndex) {
                            currentIndex = targetIndex
                            onSelectedUpdated(targetIndex)
                        }
                        onDraggingChanged(false)
                        dampedDragAnimation.updateValue(targetIndex.toFloat())
                        dampedDragAnimation.release()
                    }
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                }
            }

        Row(
            Modifier
                .selectableGroup()
                .graphicsLayer { translationX = panelOffset }
                .then(
                    if (isBlurEnabled && !hideSurface) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule() },
                            effects = {
                                // 注入场景采样条带有限，effects padding 抬到 40dp 防裁边。
                                padding = maxOf(padding, 40.dp.toPx())
                                vibrancy()
                                blur(8f.dp.toPx())
                                lens(24f.dp.toPx(), 24f.dp.toPx())
                            },
                            layerBlock = {
                                // staticContainer（设置页预览）容器不缩放，
                                // 拖动只动胶囊，界面不位移不变形。
                                val progress = if (staticContainer) 0f
                                    else dampedDragAnimation.pressProgress
                                val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                                scaleX = scale
                                scaleY = scale
                            },
                            onDrawSurface = { drawRect(containerColor) }
                        )
                    } else if (!hideSurface) {
                        Modifier.background(containerColor, Capsule())
                    } else Modifier
                )
                // 拖动手势只挂选中胶囊（与原版一致），容器不拖。
                // 收起态不拖：整颗圆只负责点开，触摸区域随圆缩小、其余穿透。
                .then(
                    if (collapsed) {
                        Modifier.clickable(
                            interactionSource = collapsedInteraction,
                            indication = null,
                            onClick = onCollapsedTap
                        )
                    } else if (isBlurEnabled) {
                        interactiveHighlight?.modifier ?: Modifier
                    } else Modifier
                )
                .height(containerHeight)
                .fillMaxWidth()
                .padding(4f.dp)
                .wholeBarLongPressDrag(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides tabContentColor) {
                content(::activateTab, nearestProgress, collapse)
            }
        }

        if (isBlurEnabled) {
            CompositionLocalProvider(
                LocalLiquidBottomTabScale provides {
                    lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
                },
                // 取样层颜色 = 拖动时被拎起那颗的颜色：品牌色优先。
                // 原版用 ColorFilter.tint(accent) 整层染色，会把头像也染掉，
                // 这里改走 LocalContentColor，图标按内容色着色、头像保留原色。
                // capsuleSurfaceAlpha=0（QQ 动态格去灰）：取样层内容色
                // 改品牌蓝，胶囊折射出的图标/文字是蓝色不是内容灰，
                // 灰层全撤透蓝；默认 0.1 的宿主不变。
                LocalContentColor provides
                        (if (accentOverride != 0) Color(accentOverride)
                         else if (capsuleSurfaceAlpha == 0f) accentColor
                         else tabContentColor),
                LocalLiquidBottomTabSample provides true,
            ) {
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule() },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                vibrancy()
                                blur(8f.dp.toPx())
                                lens(
                                    24f.dp.toPx() * progress,
                                    24f.dp.toPx() * progress
                                )
                            },
                            highlight = {
                                Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress)
                            },
                            // 胶囊采样层容器色按 capsuleSurfaceAlpha
                            // 比例撤：默认 0.1 不变；QQ 动态格推 0 时
                            // 采样层不再叠一层容器灰压图标原色。
                            onDrawSurface = {
                                drawRect(containerColor.copy(
                                    alpha = containerColor.alpha
                                        * (capsuleSurfaceAlpha / 0.1f)
                                            .coerceIn(0f, 1f)))
                            }
                        )
                        .then(interactiveHighlight?.modifier ?: Modifier)
                        .height(capsuleHeight)
                        .fillMaxWidth()
                        .padding(horizontal = 4f.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = { content(::activateTab, nearestProgress, collapse) }
                )
            }
        }

        // 收起态点圆展开的顶层触摸面：格子自己的 clickable 铺满整颗圆，
        // 子级消费后 Row 上的 clickable 永远收不到（点圆没反应根因）。
        // 顶层盖一块同尺寸透明面接点击，其余区域不盖、触摸照常穿透。
        if (collapsed && shownWidth != null) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(shownWidth)
                    .height(containerHeight)
                    .clickable(
                        interactionSource = collapsedInteraction,
                        indication = null,
                        onClick = onCollapsedTap
                    )
            )
        }

        if (tabWidth > 0f) {
            if (isBlurEnabled) {
                Box(
                    Modifier
                        .padding(horizontal = 4f.dp)
                        .graphicsLayer {
                            alpha = capsuleAlpha
                            translationX =
                                if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                                else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                        }
                        .then(
                            if (collapsed) Modifier
                            else (interactiveHighlight?.gestureModifier ?: Modifier)
                                .then(
                                    // 整条长按拖只挂主 Row 一处，胶囊不再
                                    // 挂第二套，免得两套同时拖、双重回调。
                                    if (longPressDragWholeBar) Modifier
                                    else dampedDragAnimation.modifier
                                )
                        )
                        .drawBackdrop(
                            backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                            shape = { Capsule() },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                lens(
                                    10f.dp.toPx() * progress,
                                    14f.dp.toPx() * progress,
                                    chromaticAberration = true
                                )
                            },
                            highlight = {
                                Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress)
                            },
                            shadow = {
                                Shadow(alpha = dampedDragAnimation.pressProgress)
                            },
                            innerShadow = {
                                InnerShadow(
                                    radius = 8f.dp * dampedDragAnimation.pressProgress,
                                    alpha = dampedDragAnimation.pressProgress
                                )
                            },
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
                                    if (isLightTheme) Color.Black.copy(capsuleSurfaceAlpha)
                                    else Color.White.copy(capsuleSurfaceAlpha),
                                    alpha = 1f - progress
                                )
                                drawRect(Color.Black.copy(alpha = 0.03f * progress))
                            }
                        )
                        .height(capsuleHeight)
                        .fillMaxWidth(1f / tabsCount)
                )
            } else {
                // 无模糊兜底：实色选中块 + 取样内容裁剪显示。
                Box(
                    Modifier
                        .padding(horizontal = 4f.dp)
                        .graphicsLayer {
                            alpha = capsuleAlpha
                            translationX =
                                if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                                else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                        }
                        .then(
                            when {
                                collapsed -> Modifier
                                // 整条长按拖只挂主 Row 一处（见上）。
                                longPressDragWholeBar -> Modifier
                                else -> dampedDragAnimation.modifier
                            }
                        )
                        .clip(Capsule())
                        .background(accentColor.copy(alpha = 0.15f * (capsuleSurfaceAlpha / 0.1f).coerceIn(0f, 1f)), Capsule())
                        .height(capsuleHeight)
                        .fillMaxWidth(1f / tabsCount),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    CompositionLocalProvider(
                        LocalContentColor provides
                                (if (accentOverride != 0) Color(accentOverride) else tabContentColor),
                        LocalLiquidBottomTabSample provides true
                    ) {
                        Row(
                            Modifier
                                .clearAndSetSemantics {}
                                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                                .requiredWidth(with(density) { (totalWidthPx - 8.dp.toPx()).toDp() })
                                .height(56f.dp)
                                .graphicsLayer {
                                    val progressOffset = dampedDragAnimation.value * tabWidth
                                    translationX = if (isLtr) -progressOffset else progressOffset
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            content = { content(::activateTab, nearestProgress, collapse) },
                        )
                    }
                }
            }
        }
    }
}
