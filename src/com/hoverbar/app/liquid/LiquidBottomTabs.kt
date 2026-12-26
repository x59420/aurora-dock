// Adapted from Kyant0/AndroidLiquidGlass catalog LiquidBottomTabs (Apache 2.0):
// container/sample/capsule layers, springs and effects follow the original.
// Whole-bar press-drag restored (scanning-era / settings bottom bar):
// press any tab, capsule slides to that tab, drag past touch slop and
// the capsule follows the finger; release selects the finger tab.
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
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
    /** 长按拖动高亮跟手日志：触发/落点/松手切页/取消恢复。 */
    onDragLog: (String) -> Unit = {},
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
    var dragging by remember { mutableStateOf(false) }
    var pendingExternalSelected by remember { mutableIntStateOf(-1) }
    val tabsCountNow by rememberUpdatedState(tabsCount)
    val isLtrNow by rememberUpdatedState(isLtr)
    val densityNow by rememberUpdatedState(density)
    fun notifyDragging(value: Boolean) {
        dragging = value
        onDraggingChanged(value)
    }
    var suppressClickUntilMs by remember { mutableLongStateOf(0L) }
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
        val dampedDragAnimation = remember(animationScope, isLtr) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCountNow - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {
                    // 原版：按下不跳格；点按切页靠每格 clickable。
                    draggedPx = 0f
                    notifyDragging(true)
                },
                onDragStopped = {
                    val targetIndex = targetValue.roundToInt().coerceIn(0, tabsCountNow - 1)
                    // 点按（几乎无位移）不改选中，交给 clickable，避免竞态回滚；
                    // 重复点当前格也回调宿主（抖音回顶部靠这个）。
                    if (abs(draggedPx) > tabWidthNow * 0.1f && currentIndex != targetIndex) {
                        currentIndex = targetIndex
                        onSelectedUpdated(targetIndex)
                    }
                    notifyDragging(false)
                    updateValue(
                        if (abs(draggedPx) > tabWidthNow * 0.1f) targetIndex.toFloat()
                        else currentIndex.toFloat()
                    )
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDragCancelled = {
                    notifyDragging(false)
                    updateValue(currentIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    if (tabWidthNow > 0f && dragAmount.x != 0f) {
                        updateValue(
                            (targetValue + dragAmount.x / tabWidthNow * if (isLtr) 1f else -1f)
                                .fastCoerceIn(0f, (tabsCountNow - 1).toFloat())
                        )
                        draggedPx += dragAmount.x
                        animationScope.launch {
                            offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                        }
                    }
                }
            )
        }

        SideEffect {
            dampedDragAnimation.updateValueRange(0f..(tabsCountNow - 1).toFloat())
        }

        // content 只需要最近格决定高亮：derivedStateOf 收窄重组。
        val nearestProgress by remember(dampedDragAnimation) {
            derivedStateOf { dampedDragAnimation.progress.value.roundToInt().toFloat() }
        }
        // 拖动中宿主刷新推回旧选中不许把高亮拽回去（Muse 不频繁
        // 刷新所以能拖，其它宿主刷新频繁是拖不动的差别之一）：
        // 拖动期间外部选中先记下，取消时再同步，松手切页以落点为准。
        LaunchedEffect(selectedIndex) {
            if (dragging) {
                pendingExternalSelected = selectedIndex
            } else if (currentIndex != selectedIndex) {
                currentIndex = selectedIndex
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        fun activateTab(index: Int) {
            if (index !in 0 until tabsCount) return
            // 整条拖动松手已切页：格子 clickable 随后可能再触发一次，
            // 300ms 内吞掉，避免重复切页两次（中间加号格同理）。
            if (android.os.SystemClock.uptimeMillis() < suppressClickUntilMs) return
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


        // 整条 Dock 长按拖动高亮跟手（扫描时期 / 设置页底栏同款）：
        // 设置页底栏默认 Miuix 官方 GlassNavigationBar（MiuixCoverage-
        // NavigationBar 镜像）：按下任意一格指示器先滑到那一格，
        // 横移超过 touchSlop 后按 grabOffset 跟手指绝对位置走，
        // 松手按手指所在格切页。这里在共享液态玻璃层同口径恢复：
        // Initial pass 只旁观按下、接管后才消费移动/抬起，普通点按
        // 不消费、仍走每格 clickable；不设长按等待（扫描时期
        // inspectDragGestures 按下即开始，0.2.149 的系统长按检测被
        // 格子 clickable 消费挡住、0.2.151 的 180ms 接管被指不灵敏，
        // 两者都不再用）。收起成圆不拖，整颗圆只点开。
        // pointerInput 不带 tabsCount/isLtr/density 键：宿主刷新重组
        // 时键变化会重启手势协程，拖动中途被取消（Muse 格数固定、
        // 不频繁刷新所以能拖）。最新值走 rememberUpdatedState 读。
        val wholeBarDragModifier = if (collapsed) Modifier else Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(false, PointerEventPass.Initial)
                val widthPx = size.width.toFloat()
                val tabW = tabWidthNow
                if (tabW <= 0f || widthPx <= 0f) return@awaitEachGesture
                val count = tabsCountNow
                val ltr = isLtrNow
                val contentStart = with(densityNow) { 4f.dp.toPx() }
                fun logicalX(x: Float) = if (ltr) x else widthPx - x
                fun indexAt(x: Float): Int =
                    ((x - contentStart) / tabW).toInt().coerceIn(0, count - 1)
                val downX = logicalX(down.position.x)
                val pressedIndex = indexAt(downX)
                val startIndex = currentIndex
                var selectionX = downX
                var grabOffset = Float.NaN
                var takenOver = false
                var lastNearest = pressedIndex
                draggedPx = 0f
                pendingExternalSelected = -1
                // 按下必记：20:14 日志四家拖动零记录，分不清触摸没到
                // Dock 还是到了没触发。按下行先证明手势收到 down，
                // 后面触发/落点/松手三段再证明拖动全程。
                onDragLog(
                    "长按拖动高亮跟手按下 按下格=" + pressedIndex +
                    " 原选中格=" + startIndex
                )
                notifyDragging(true)
                dampedDragAnimation.press()
                // 同设置页底栏：按下任意一格，高亮先滑到那一格。
                dampedDragAnimation.updateValue(pressedIndex.toFloat())
                var upChange: androidx.compose.ui.input.pointer.PointerInputChange? = null
                var cancelled = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: run { cancelled = true; break }
                        if (change.changedToUpIgnoreConsumed()) {
                            upChange = change
                            if (takenOver) change.consume()
                            break
                        }
                        if (!change.pressed) { cancelled = true; break }
                        // 不累加 positionChange()：格子 clickable 在
                        // Main pass 消费 move 后，positionChange() 按
                        // Compose 语义返回 Zero，累加永远到不了
                        // touchSlop，触发日志和接管都不会发生（20:14
                        // 日志四家拖动零记录、点格却正常）。直接用手指
                        // 绝对位置算位移，消费与否都不影响。
                        selectionX = logicalX(change.position.x)
                        draggedPx = selectionX - downX
                        if (!takenOver) {
                            if (abs(selectionX - downX) < viewConfiguration.touchSlop) {
                                continue
                            }
                            takenOver = true
                            grabOffset = downX - (contentStart + pressedIndex * tabW)
                            onDragLog(
                                "长按拖动高亮跟手触发 按下格=" + pressedIndex +
                                " 原选中格=" + startIndex +
                                " 阈值=touchSlop" +
                                String.format("%.1f", viewConfiguration.touchSlop) + "px"
                            )
                            lastNearest = indexAt(selectionX)
                            onDragLog("长按拖动高亮跟手落点格=" + lastNearest)
                        }
                        change.consume()
                        val chipLeft = (logicalX(change.position.x) - grabOffset)
                            .coerceIn(
                                contentStart,
                                contentStart + (count - 1) * tabW
                            )
                        dampedDragAnimation.updateValue((chipLeft - contentStart) / tabW)
                        animationScope.launch {
                            if (!staticContainer) offsetAnimation.snapTo(draggedPx)
                        }
                        val nearest = indexAt(selectionX)
                        if (nearest != lastNearest) {
                            lastNearest = nearest
                            onDragLog("长按拖动高亮跟手落点格=" + nearest)
                        }
                    }
                } catch (e: CancellationException) {
                    // 手势协程被重组/摘除取消时也要留痕，不许零记录：
                    // 取消发生在触发前还是触发后，日志直接分清。
                    onDragLog(
                        "长按拖动高亮跟手取消恢复 原选中格=" + startIndex +
                        " 原因=手势协程取消 已触发=" + takenOver
                    )
                    throw e
                } finally {
                    notifyDragging(false)
                    dampedDragAnimation.release()
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                }
                val up = upChange
                if (up != null && takenOver) {
                    val targetIndex = indexAt(selectionX)
                    suppressClickUntilMs = up.uptimeMillis + 300L
                    currentIndex = targetIndex
                    dampedDragAnimation.updateValue(targetIndex.toFloat())
                    onDragLog(
                        "长按拖动高亮跟手松手切页 落点格=" + targetIndex +
                        " 原选中格=" + startIndex
                    )
                    // 松手走原生格点击同一回调（中间加号/头像格同理）。
                    onSelectedUpdated(targetIndex)
                } else if (up != null) {
                    // 普通点按：不消费、不在这里切页，交给每格 clickable；
                    // 抬起落在按下格内时高亮已在那格，clickable 随后切页。
                    // 抬起滑出按下格且没接管拖动：高亮回原选中格。
                    if (indexAt(logicalX(up.position.x)) != pressedIndex) {
                        val restore = if (pendingExternalSelected >= 0)
                            pendingExternalSelected else startIndex
                        currentIndex = restore
                        dampedDragAnimation.updateValue(restore.toFloat())
                        onDragLog(
                            "长按拖动高亮跟手取消恢复 原选中格=" + startIndex +
                            " 原因=抬起滑出按下格"
                        )
                    }
                } else {
                    // 取消拖动：高亮回到原来选中格，不切页。
                    suppressClickUntilMs =
                        android.os.SystemClock.uptimeMillis() + 300L
                    val restore = if (pendingExternalSelected >= 0)
                        pendingExternalSelected else startIndex
                    currentIndex = restore
                    dampedDragAnimation.updateValue(restore.toFloat())
                    onDragLog(
                        "长按拖动高亮跟手取消恢复 原选中格=" + startIndex +
                        " 原因=" + if (cancelled) "手势取消" else "无抬起事件"
                    )
                }
            }
        }

        Row(
            Modifier
                .selectableGroup()
                .then(wholeBarDragModifier)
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
                // 整条 Dock 可拖（扫描时期/设置页底栏同款，见上）。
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
                .padding(4f.dp),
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
                        // 胶囊只绘制不接手势：整条拖动在容器层，
                        // 任意一格按下都能拖（同设置页底栏）。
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
                        // 无模糊兜底同样整条拖动，胶囊不单独接手势。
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
