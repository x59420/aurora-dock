package com.hoverbar.app.iso

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.hoverbar.app.liquid.LiquidBottomTab
import com.hoverbar.app.liquid.LiquidBottomTabs
import com.hoverbar.app.liquid.LocalLiquidBottomTabSample
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt
import java.util.function.Consumer
import java.util.function.IntConsumer

// 角标固定尺寸（用户 2026-12-19「角标固定一下大小」，21 家统一）：
// 红点直径 8dp；数字/文字/图片角标高一律 15dp、最小宽 15dp，位数/字数只变宽不增高
// （数字每多一位 +6dp、文字每多一字 +9dp）；字号 9dp 定值（dp 转 sp，不随宿主字体缩放变）。
// 与 FallbackDock 的同名常量必须一致，改一处同步另一处。
private const val BADGE_DOT_DP = 8f
private const val BADGE_HEIGHT_DP = 15f
private const val BADGE_DIGIT_CHAR_DP = 6f
private const val BADGE_TEXT_CHAR_DP = 9f
private const val BADGE_FONT_DP = 9f
// 角标位置（用户 2026-12-19 对 QQ 原生截图确认，21 家统一）：挨着图标、
// 压住图标右上角一点点，不飘出去。左边缘压进图标约 1/3 角标宽，
// 顶边高出图标顶 6dp（用户 2026-12-19 定：原 2dp 上移再加 2）；红点/数字/文字/图片同锚点（同顶边、同压入比例）
// 视觉对齐。与 FallbackDock 同名常量一致，改一处同步另一处。
private const val BADGE_OVERLAP_FRACTION = 1f / 3f
private const val BADGE_TOP_LIFT_DP = 6f
// 角标形状（用户 2026-12-19 看形状预览选定第 3 种「镂空圆环」）：
// 红色透明模糊玻璃环——环内透出背后模糊画面（同 Dock 的 backdrop 模糊）、
// 只叠一层淡红，环身红色半透明，数字/文字红色居中；红点是小镂空环。
// 图片角标保留原生图片、只加同款环边。与 FallbackDock 同口径（兜底无 backdrop，
// 环内淡红半透明、其余一致），改一处同步另一处。
private const val BADGE_RING_DP = 2f
private const val BADGE_DOT_RING_DP = 1.5f
private val BADGE_RED = Color(0xFFFE2C55)

/** 镂空圆环角标（纯显示共用件）：modifier 决定位置与尺寸。 */
@Composable
private fun BadgeRing(
    modifier: Modifier,
    backdrop: Backdrop,
    blurEnabled: Boolean,
    label: String,
    image: ImageBitmap?,
    dot: Boolean
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .then(
                if (blurEnabled) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { CircleShape },
                        effects = {
                            padding = 40.dp.toPx()
                            vibrancy()
                            blur(8.dp.toPx())
                        },
                        onDrawSurface = { drawRect(BADGE_RED.copy(alpha = 0.10f)) }
                    )
                } else {
                    Modifier.background(BADGE_RED.copy(alpha = 0.14f), CircleShape)
                }
            )
            .border(
                width = (if (dot) BADGE_DOT_RING_DP else BADGE_RING_DP).dp,
                color = BADGE_RED.copy(alpha = 0.85f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            androidx.compose.foundation.Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else if (label.isNotEmpty()) {
            Text(
                text = label,
                color = BADGE_RED,
                fontSize = with(LocalDensity.current) { BADGE_FONT_DP.dp.toSp() },
                lineHeight = with(LocalDensity.current) { BADGE_FONT_DP.dp.toSp() },
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
// 角标锚点跟图标形状（用户 2026-12-19「有的图标不是那样长着的」）：
// 有的图标右上角是空的，按图标盒右上角固定锚会飘在空处。改量每张图标位图
// 实际墨迹的右上角：上半部最右墨迹定右边缘、右半部最上墨迹定顶边，
// 角标压住那一点。大小 15/8 不变。返回 [rightFrac, topFrac]（相对图标盒），
// 无墨迹/读不到退回盒右上角 [1,0]。位图不变时由调用方缓存，不重复扫。
private fun badgeInkAnchor(bitmap: Bitmap?): FloatArray {
    if (bitmap == null || bitmap.isRecycled) return floatArrayOf(1f, 0f)
    return try {
        val w = bitmap.width; val h = bitmap.height
        if (w <= 0 || h <= 0) return floatArrayOf(1f, 0f)
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val step = maxOf(1, maxOf(w, h) / 48)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                if ((px[y * w + x] ushr 24) > 40) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += step
            }
            y += step
        }
        if (maxX < 0) return floatArrayOf(1f, 0f)
        val inkW = (maxX - minX).coerceAtLeast(1)
        val inkH = (maxY - minY).coerceAtLeast(1)
        var rightInTop = minX; var topInRight = maxY
        y = minY
        while (y <= maxY) {
            var x = minX
            while (x <= maxX) {
                if ((px[y * w + x] ushr 24) > 40) {
                    if (y <= minY + inkH * 0.45f && x > rightInTop) rightInTop = x
                    if (x >= minX + inkW * 0.55f && y < topInRight) topInRight = y
                }
                x += step
            }
            y += step
        }
        floatArrayOf(
            ((rightInTop + 1).toFloat() / w).coerceIn(0.5f, 1f),
            (topInRight.toFloat() / h).coerceIn(0f, 0.45f)
        )
    } catch (_: Throwable) {
        floatArrayOf(1f, 0f)
    }
}

/**
 * 图标原图的主色（文字跟随图标原色，用户 2026-12-19 定「原图是什么就是什么」）：
 * 渲染层不再给图标 tint，文字颜色直接取当前显示那张图标位图里
 * 占比最大的不透明颜色。按 4bit/通道分桶再取桶内平均，
 * 渐变图标（电信/联通）也能落到主色调；抗锯齿边缘的杂色进不了大桶。
 * 读不到/全透明返回 0，调用方退回玻璃内容色（头像照片也走这条，不取照片色）。
 */
private fun dominantInk(bitmap: Bitmap?): Int {
    if (bitmap == null || bitmap.isRecycled) return 0
    return try {
        val w = bitmap.width; val h = bitmap.height
        if (w <= 0 || h <= 0) return 0
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val step = maxOf(1, maxOf(w, h) / 64)
        val counts = IntArray(4096)
        val sums = LongArray(4096 * 3)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val c = px[y * w + x]
                if ((c ushr 24) > 128) {
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    val bucket = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                    counts[bucket]++
                    sums[bucket * 3] += r
                    sums[bucket * 3 + 1] += g
                    sums[bucket * 3 + 2] += b
                }
                x += step
            }
            y += step
        }
        var best = -1; var bestCount = 0
        for (i in counts.indices) {
            if (counts[i] > bestCount) { bestCount = counts[i]; best = i }
        }
        if (best < 0 || bestCount == 0) 0 else {
            val r = (sums[best * 3] / bestCount).toInt()
            val g = (sums[best * 3 + 1] / bestCount).toInt()
            val b = (sums[best * 3 + 2] / bestCount).toInt()
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    } catch (_: Throwable) {
        0
    }
}

/**
 * 未选中图标跟随深浅（用户 2026-12-19 选方式2，21 家同步，只动未选中态）：
 * 逐像素只翻黑/白/灰（通道差 <=24 视为无彩色），彩色像素原样保留；
 * 只翻「和玻璃同侧看不清」的那一侧——深色玻璃上偏暗的灰翻亮、浅色玻璃上
 * 偏亮的灰翻暗，已经看得清的一侧不动（得物白线在深色下保持白）。
 * alpha 原样保留，抗锯齿边缘不糊。选中/拖动实心图不走这里，完全不动。
 */
private fun flipGreyValue(v: Int, dark: Boolean): Int = when {
    dark && v < 128 -> minOf(237, 255 - v)
    !dark && v > 128 -> maxOf(22, 255 - v)
    else -> v
}

private fun isAchromatic(r: Int, g: Int, b: Int): Boolean {
    val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
    return mx - mn <= 24
}

/** 文字色跟翻完后的图标同色：主色是黑白灰就同规则翻，彩色主色原样。 */
private fun flipInk(color: Int, dark: Boolean): Int {
    if (color == 0) return 0
    val r = (color shr 16) and 0xFF; val g = (color shr 8) and 0xFF; val b = color and 0xFF
    if (!isAchromatic(r, g, b)) return color
    val v = flipGreyValue((r + g + b) / 3, dark)
    return (0xFF shl 24) or (v shl 16) or (v shl 8) or v
}

private val flipCache = java.util.Collections.synchronizedMap(
    java.util.IdentityHashMap<Bitmap, Array<Bitmap?>>())

private fun flipAchromatic(src: Bitmap?, dark: Boolean): Bitmap? {
    if (src == null || src.isRecycled) return src
    val slot = if (dark) 0 else 1
    synchronized(flipCache) {
        flipCache[src]?.get(slot)?.let { return it }
    }
    val out = try {
        val w = src.width; val h = src.height
        if (w <= 0 || h <= 0) src else {
            val px = IntArray(w * h)
            src.getPixels(px, 0, w, 0, 0, w, h)
            var changed = false
            for (i in px.indices) {
                val c = px[i]
                val a = c ushr 24
                if (a == 0) continue
                val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                if (!isAchromatic(r, g, b)) continue
                val v = (r + g + b) / 3
                val nv = flipGreyValue(v, dark)
                if (nv != v) {
                    px[i] = (a shl 24) or (nv shl 16) or (nv shl 8) or nv
                    changed = true
                }
            }
            if (!changed) src else {
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.setPixels(px, 0, w, 0, 0, w, h)
                bmp
            }
        }
    } catch (_: Throwable) {
        src
    }
    synchronized(flipCache) {
        if (flipCache.size > 96) flipCache.clear()
        val arr = flipCache[src] ?: arrayOfNulls<Bitmap>(2)
        arr[slot] = out
        flipCache[src] = arr
    }
    return out
}

/**
 * 玻璃层本体。
 *
 * **这个类只会在独立类加载器里被加载**（见 IsoDock），所以它可以随便用
 * androidx.compose / Miuix，而不会跟抖音自己那份 androidx 撞车。
 * 因此这里绝对不引用宿主那边的模块类（Glass / Backdrop / DockController），
 * 只接收框架类型：Context、Bitmap、Rect 和 java.util.function 回调。
 *
 * 渲染器仍是 Kyant 那一套：LiquidBottomTabs + lens / innerShadow / vibrancy，
 * 参数一个字没改。区别只有背景：不是 Compose 兄弟图层，而是宿主把窗口内容
 * 画进图层（hostPainter），玻璃再采样这层纹理做模糊/折射。
 */
class IsoOverlay private constructor(
    context: Context,
    private val onLog: Consumer<String>,
    private val onTabClick: IntConsumer,
    /** 视频区收圆态点圆展开：通知控制器同步状态（挡板尺寸跟着恢复）。 */
    private val onFeedExpand: Runnable,
    /**
     * 宿主页面内容的「画师」：把微信这一页的内容画到给定 Canvas 上（窗口坐标）。
     *
     * 这是 Kyant 那套背景做法：它的 Dock 不是隔几十毫秒截一张屏，
     * 而是把内容画进一个 GraphicsLayer，玻璃用 drawBackdrop 直接采样这层纹理
     * （GPU 上做模糊/折射），所以滚动、视频都是实时的。
     * 微信这边内容不是 Compose，就让宿主把它的 View 树画进同一个图层里。
     */
    private val hostPainter: Consumer<android.graphics.Canvas>?
) : FrameLayout(context) {

    private val overlayOwner = OverlayLifecycleOwner()

    /**
     * 自己的 Recomposer。
     *
     * ComposeView attach 时会从 **rootView（抖音的 DecorView）** 往上找
     * ViewTreeLifecycleOwner / SavedStateRegistryOwner 来取 windowRecomposer；
     * DecorView 是抖音自己的，我们不能覆盖它的 tag，找不到就直接抛
     * IllegalStateException，表现就是「玻璃整层不出现」。
     * 所以这里给 ComposeView 一个自带 recomposer 的 parentContext，
     * 完全不依赖宿主那棵树的 lifecycle。
     */
    private val recomposer = Recomposer(AndroidUiDispatcher.Main)
    private val recomposerScope = CoroutineScope(AndroidUiDispatcher.Main + Job())
    private val composeView = SafeComposeHost(context)
    private val drawn = AtomicBoolean(false)

    private var region by mutableStateOf(Rect())
    private var tabsRect by mutableStateOf(Rect())
    private var labels by mutableStateOf<List<String>>(emptyList())
    private var icons by mutableStateOf<List<ImageBitmap?>>(emptyList())
    /** 同一批格子的「原生实心」版（选中 / 拖动跟随那一格用它）。 */
    private var fills by mutableStateOf<List<ImageBitmap?>>(emptyList())
    /** 每格图标墨迹右上角锚点（角标跟图标形状走，见 badgeInkAnchor）。 */
    private var iconAnchors by mutableStateOf<List<FloatArray>>(emptyList())
    private var fillAnchors by mutableStateOf<List<FloatArray>>(emptyList())
    private var lastIconBitmaps: Array<Bitmap?> = emptyArray()
    private var lastFillBitmaps: Array<Bitmap?> = emptyArray()
    /** 每格未选中图标原图主色（文字跟随图标原色，见 dominantInk）。 */
    private var iconInks by mutableStateOf<List<Int>>(emptyList())
    /** 每格实心图标原图主色（选中/拖动取样层文字用）。 */
    private var fillInks by mutableStateOf<List<Int>>(emptyList())
    /** 未选中保留原色标记：方式2 翻色跳过这些格。 */
    private var keepLineFlags by mutableStateOf<List<Boolean>>(emptyList())
    /** 未选中图标原位图（翻色在组合时按当前深浅派生，不改原图）。 */
    private var iconBitmaps by mutableStateOf<List<Bitmap?>>(emptyList())
    /** 选中（实心）标签指定色；0=跟实心图标主色。 */
    private var selectedLabelColorState by mutableIntStateOf(0)
    private var unselectedLabelColorState by mutableIntStateOf(0)
    private var selectedIndex by mutableIntStateOf(0)
    /** 0=跟随系统 1=浅色 2=深色。 */
    private val themeMode = mutableIntStateOf(0)
    /** 每格的角标：0 不画、-1 纯红点、-2 文字、-3 图片、1~99 数字、100 = 99+。 */
    private var badges = mutableStateOf<List<Int>>(emptyList())
    /** 文字角标原文（-2 的格）。 */
    private var badgeTexts = mutableStateOf<List<String?>>(emptyList())
    /** 图片角标位图（-3 的格，原生 Drawable 的复制）。 */
    private var badgeImages = mutableStateOf<List<ImageBitmap?>>(emptyList())
    /** 视频区收圆态（整条收成一颗圆按钮）。 */
    private var feedCollapsed = mutableStateOf(false)
    private var onDraggingChangedCallback: Consumer<Boolean>? = null

    fun setOnDraggingChanged(listener: Consumer<Boolean>?) {
        onDraggingChangedCallback = listener
    }

    @Volatile
    private var disposed = false

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        setWillNotDraw(false)
        composeView.onBroken = { where, t ->
            log("Compose 在 $where 阶段出错：$t")
            try {
                visibility = GONE
            } catch (_: Throwable) {
            }
        }
        composeView.setViewTreeLifecycleOwner(overlayOwner)
        composeView.inner.setViewTreeLifecycleOwner(overlayOwner)
        composeView.setViewTreeSavedStateRegistryOwner(overlayOwner)
        composeView.inner.setViewTreeSavedStateRegistryOwner(overlayOwner)
        overlayOwner.resume()
        composeView.inner.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnDetachedFromWindow
        )
        // 先把 parentContext 设好再 setContent：AbstractComposeView 只允许在
        // composition 建立之前赋值，之后设置会直接抛。
        //
        // 这个属性在部分 Compose 版本里是 private，所以走反射；设不进去也不影响，
        // 外面已经给 ComposeView 挂了 ViewTreeLifecycleOwner，会退回 windowRecomposer。
        if (attachRecomposer()) {
            recomposerScope.launch { recomposer.runRecomposeAndApplyChanges() }
        } else {
            try {
                recomposer.cancel()
            } catch (_: Throwable) {
            }
            try {
                recomposerScope.cancel()
            } catch (_: Throwable) {
            }
            log("自定义 Recomposer 未启用，回退到宿主 lifecycle")
        }
        addView(composeView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        composeView.inner.setContent {
            // 只创建一次：ThemeController 自带状态和协程，放在 composable 体里
            // 会随每一帧重组重新 new（背景 30fps 刷新时就是每秒几十个），几十秒能把宿主内存拖爆。
            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode.intValue) {
                1 -> false
                2 -> true
                else -> systemDark
            }
            val controller = remember(dark) {
                ThemeController(
                    // 用宿主的深浅色，而不是「跟随系统」：微信可以在 App 内单独切深色，
                    // 系统浅色 + 微信深色时用 System 会拿到一套浅色主题（正文色是深色），
                    // 压在深色玻璃上就看不见了。
                    if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light,
                    isDark = dark,
                    paletteStyle = ThemePaletteStyle.TonalSpot,
                    colorSpec = ThemeColorSpec.Spec2025
                )
            }
            MiuixTheme(controller = controller) {
                GlassSurface(
                    region = region,
                    tabsRect = tabsRect,
                    labels = labels,
                    icons = icons,
                    fills = fills,
                    iconAnchors = iconAnchors,
                    fillAnchors = fillAnchors,
                    iconInks = iconInks,
                    fillInks = fillInks,
                    keepLineFlags = keepLineFlags,
                    iconBitmaps = iconBitmaps,
                    selectedLabelColor = selectedLabelColorState,
                    unselectedLabelColor = unselectedLabelColorState,
                    selectedIndex = selectedIndex,
                    dark = dark,
                    badges = badges.value,
                    badgeTexts = badgeTexts.value,
                    badgeImages = badgeImages.value,
                    onTabClick = { index -> onTabClick.accept(index) },
                    onDragLog = { line -> onLog.accept(line) },
                    onDraggingChanged = { dragging -> onDraggingChangedCallback?.accept(dragging) },
                    feedCollapsed = feedCollapsed.value,
                    onFeedExpand = { onFeedExpand.run() },
                    hostPainter = hostPainter,
                    onDrawn = {
                        if (drawn.compareAndSet(false, true)) log("玻璃已绘制(格子=" + labels.size + ")")
                    }
                )
            }
        }
    }

    companion object {
        @JvmStatic
        fun create(
            context: Context,
            onLog: Consumer<String>,
            onTabClick: IntConsumer,
            onFeedExpand: Runnable,
            hostPainter: Consumer<android.graphics.Canvas>?
        ): IsoOverlay = IsoOverlay(
            context, onLog, onTabClick, onFeedExpand, hostPainter
        )
    }

    /** 宿主算好的位置（都在覆盖层自己的坐标系里）：采样区 + Dock 胶囊。 */
    fun setGeometry(region: Rect, tabs: Rect) {
        if (disposed) return
        this.region = Rect(region)
        this.tabsRect = Rect(tabs)
    }

    /** 深浅模式：0=跟随系统 1=浅色 2=深色。 */
    fun setAppearance(theme: Int) {
        if (disposed) return
        val mode = theme.coerceIn(0, 2)
        if (themeMode.intValue != mode) themeMode.intValue = mode
    }

    fun setTabs(labelArray: Array<String>, iconArray: Array<Bitmap?>, selected: Int) {
        if (disposed) return
        labels = labelArray.toList()
        icons = iconArray.map { bitmap ->
            if (bitmap == null || bitmap.isRecycled) {
                null
            } else {
                try {
                    bitmap.asImageBitmap()
                } catch (_: Throwable) {
                    null
                }
            }
        }
        iconAnchors = iconArray.mapIndexed { i, bitmap ->
            if (bitmap != null && i < lastIconBitmaps.size && lastIconBitmaps[i] === bitmap
                && i < iconAnchors.size) iconAnchors[i] else badgeInkAnchor(bitmap)
        }
        iconInks = iconArray.mapIndexed { i, bitmap ->
            if (bitmap != null && i < lastIconBitmaps.size && lastIconBitmaps[i] === bitmap
                && i < iconInks.size) iconInks[i] else dominantInk(bitmap)
        }
        lastIconBitmaps = iconArray.copyOf()
        iconBitmaps = iconArray.toList()
        selectedIndex = selected.coerceIn(0, maxOf(0, labelArray.size - 1))
    }

    /** 只同步选中格：不换 labels/icons 列表，拖动/松手动画不被整条重组打断。 */
    fun setSelectedOnly(selected: Int) {
        if (disposed || labels.isEmpty()) return
        val next = selected.coerceIn(0, labels.lastIndex)
        if (selectedIndex != next) selectedIndex = next
    }

    /**
     * 选中（高亮）那一格的原生实心图标：高亮格＝实心版，其余格＝线性版。
     * 拖动时「当前高亮」跟着手指走，拖动中拎起来那一格也自动变成实心。
     */
    fun setTabFills(fillArray: Array<Bitmap?>?) {
        if (disposed) return
        fills = (fillArray ?: emptyArray()).map { bitmap ->
            if (bitmap == null || bitmap.isRecycled) {
                null
            } else {
                try {
                    bitmap.asImageBitmap()
                } catch (_: Throwable) {
                    null
                }
            }
        }
        val fillBitmaps = fillArray ?: emptyArray()
        fillAnchors = fillBitmaps.mapIndexed { i, bitmap ->
            if (bitmap != null && i < lastFillBitmaps.size && lastFillBitmaps[i] === bitmap
                && i < fillAnchors.size) fillAnchors[i] else badgeInkAnchor(bitmap)
        }
        fillInks = fillBitmaps.mapIndexed { i, bitmap ->
            if (bitmap != null && i < lastFillBitmaps.size && lastFillBitmaps[i] === bitmap
                && i < fillInks.size) fillInks[i] else dominantInk(bitmap)
        }
        lastFillBitmaps = fillBitmaps.copyOf()
    }

    /** 未选中保留原色标记：方式2 翻色跳过这些格。 */
    fun setTabKeepLineColors(keepArray: BooleanArray?) {
        if (disposed) return
        val list = (keepArray ?: BooleanArray(0)).map { it }
        if (keepLineFlags != list) keepLineFlags = list
    }

    /** 选中（实心）标签指定色；0=跟实心图标主色。 */
    fun setSelectedLabelColor(color: Int) {
        if (disposed) return
        if (selectedLabelColorState != color) selectedLabelColorState = color
    }

    /** 未选中标签指定色（宿主原生文字色实测）；0=跟图标主色。 */
    fun setUnselectedLabelColor(color: Int) {
        if (disposed) return
        if (unselectedLabelColorState != color) unselectedLabelColorState = color
    }

    /** 每格的角标编码，长度和 tabs 对齐；0 / 不足长度的一律不画。 */
    fun setBadges(counts: IntArray) {
        if (disposed) return
        val list = counts.map { it.coerceIn(-3, 100) }
        if (badges.value != list) badges.value = list
    }

    /** 文字角标原文，与 setBadges 同格对齐。 */
    fun setBadgeTexts(texts: Array<String?>) {
        if (disposed) return
        val list = texts.toList()
        if (badgeTexts.value != list) badgeTexts.value = list
    }

    /** 图片角标位图，与 setBadges 同格对齐。 */
    fun setBadgeImages(images: Array<Bitmap?>) {
        if (disposed) return
        val list = images.map { it?.takeIf { b -> !b.isRecycled }?.asImageBitmap() }
        if (badgeImages.value != list) badgeImages.value = list
    }

    /** 视频区收圆/展开（动画在 GlassSurface 里按进度插值）。 */
    fun setFeedCollapsed(collapsed: Boolean) {
        if (disposed) return
        if (feedCollapsed.value != collapsed) feedCollapsed.value = collapsed
    }

    fun isBroken(): Boolean = composeView.broken

    fun hasDrawn(): Boolean = drawn.get()

    fun dispose() {
        if (disposed) return
        disposed = true
        try {
            composeView.inner.disposeComposition()
        } catch (_: Throwable) {
        }
        try {
            recomposer.cancel()
        } catch (_: Throwable) {
        }
        try {
            recomposerScope.cancel()
        } catch (_: Throwable) {
        }
        overlayOwner.destroy()
    }

    private fun log(message: String) {
        try {
            onLog.accept(message)
        } catch (_: Throwable) {
        }
    }

    /**
     * 把自带的 Recomposer 挂到 ComposeView 上。
     *
     * 返回 false 表示这版 Compose 的 parentContext 拿不到（不同版本的可见性不一样），
     * 此时安静回退到宿主 lifecycle，绝不让整层玻璃因为一个反射失败而不出现。
     */
    private fun attachRecomposer(): Boolean {
        return try {
            val field = androidx.compose.ui.platform.AbstractComposeView::class.java
                .getDeclaredField("parentContext")
            field.isAccessible = true
            field.set(composeView.inner, recomposer)
            true
        } catch (t: Throwable) {
            log("反射设置 parentContext 失败：$t")
            false
        }
    }
}

@Composable
private fun GlassSurface(
    region: Rect,
    tabsRect: Rect,
    labels: List<String>,
    icons: List<ImageBitmap?>,
    fills: List<ImageBitmap?> = emptyList(),
    iconAnchors: List<FloatArray> = emptyList(),
    fillAnchors: List<FloatArray> = emptyList(),
    iconInks: List<Int> = emptyList(),
    fillInks: List<Int> = emptyList(),
    keepLineFlags: List<Boolean> = emptyList(),
    iconBitmaps: List<Bitmap?> = emptyList(),
    selectedLabelColor: Int = 0,
    unselectedLabelColor: Int = 0,
    selectedIndex: Int,
    dark: Boolean,
    badges: List<Int> = emptyList(),
    badgeTexts: List<String?> = emptyList(),
    badgeImages: List<ImageBitmap?> = emptyList(),
    hostPainter: Consumer<android.graphics.Canvas>?,
    onTabClick: (Int) -> Unit,
    onDragLog: (String) -> Unit = {},
    onDraggingChanged: (Boolean) -> Unit = {},
    onDrawn: () -> Unit,
    /** 视频区收圆态：整条收成一颗圆按钮。 */
    feedCollapsed: Boolean = false,
    onFeedExpand: () -> Unit = {}
) {
    // 背景层只做记录，不负责显示：宿主把窗口内容画进这一层，
    // 玻璃（drawBackdrop）自己去采样。界面上不会再画一份副本。
    // 图标 / 文字的颜色按宿主自己的深浅色算，不用主题的 onSurface：
    // 宿主可以在 App 内单独切深浅色，和系统不一致时主题色会和玻璃同色看不见。
    val contentColor = if (dark) Color(0xFFEDEDED) else Color(0xFF161616)

    // 未选中方式2：只翻黑白灰、彩色保留（见 flipAchromatic）；
    // keepLine 标记格保留原色跳过翻色。选中实心图不经这里。
    val displayIcons = remember(iconBitmaps, icons, dark, keepLineFlags) {
        icons.mapIndexed { i, img ->
            if (keepLineFlags.getOrNull(i) == true) img else {
                val flipped = flipAchromatic(iconBitmaps.getOrNull(i), dark)
                if (flipped == null || flipped === iconBitmaps.getOrNull(i)) img
                else try { flipped.asImageBitmap() } catch (_: Throwable) { img }
            }
        }
    }
    val displayInks = remember(iconInks, dark, keepLineFlags) {
        iconInks.mapIndexed { i, ink ->
            if (keepLineFlags.getOrNull(i) == true) ink else flipInk(ink, dark)
        }
    }

    val regionLeft = region.left.toFloat()
    val regionTop = region.top.toFloat()
    // 把宿主内容画进图层这条路抛错时停 5 秒再重试：旧写法一次瞬时异常
    // （转场期宿主树半拆）就永久停用，采样没模糊再也不恢复。
    val painterBrokenAt = remember(hostPainter) { java.util.concurrent.atomic.AtomicLong(0L) }
    fun painterOk(): Boolean {
        val at = painterBrokenAt.get()
        return at == 0L || android.os.SystemClock.uptimeMillis() - at > 5000L
    }

    val backdrop = rememberLayerBackdrop(onDraw = {
        val painter = hostPainter
        if (painter != null && painterOk() && size.width > 0f && size.height > 0f) {
            try {
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    val save = native.save()
                    native.translate(-regionLeft, -regionTop)
                    // 全宿主裁剪到采样区：宿主树只画 Dock 条带，
                    // 不再整页遍历重绘。region 即采样区（含四周 pad）。
                    native.clipRect(
                        regionLeft, regionTop,
                        regionLeft + size.width, regionTop + size.height
                    )
                    painter.accept(native)
                    native.restoreToCount(save)
                }
            } catch (_: Throwable) {
                painterBrokenAt.set(android.os.SystemClock.uptimeMillis())
                // 画面拿不到时什么都不画：垫不透明色只会得到一块死色，
                // 让玻璃表面的半透明色叠在窗口真实内容上。
            }
        }
    })

    val density = LocalDensity.current
    // 重录节拍：静止约 60fps；拖动期间冻结采样保留最后一帧，松手恢复。
    // 拖动时每帧把整棵宿主树重画进采样层 + 三遍玻璃效果，主线程帧率被拖垮，
    // 弹簧帧被跳过就是「生硬」主因；手指在 Dock 上时背后内容基本不动，冻结无损。
    var frameTick by remember { mutableIntStateOf(0) }
    var dockDragging by remember { mutableStateOf(false) }
    // 视频流收起进度：250-400ms 带轻微过冲，宽度/高度/图标位置/透明度同一进度驱动。
    val collapseAnim = remember { Animatable(0f) }
    // 收起/展开动画期间不冻结采样重录：收起正撞翻页，新页纹理层还没
    // 认到时录下的那帧是黑/纯色，冻结 340ms 就把黑帧钉在收起圆里
    // （用户 2026-12-17「Dock 收起画面不见」）。重录照常约 60fps，
    // 纹理一到画面立刻回来；拖动冻结保留（手指在 Dock 上背后不动）。
    LaunchedEffect(feedCollapsed) {
        collapseAnim.animateTo(
            if (feedCollapsed) 1f else 0f,
            tween(
                durationMillis = if (feedCollapsed) 340 else 300,
                easing = androidx.compose.animation.core.CubicBezierEasing(
                    0.34f, 1.25f, 0.64f, 1f
                )
            )
        )
    }
    val collapseProgress = collapseAnim.value.coerceIn(0f, 1f)
    LaunchedEffect(hostPainter, dockDragging) {
        if (hostPainter != null && !dockDragging) {
            frameTick++
            while (true) {
                kotlinx.coroutines.delay(16L)
                frameTick++
            }
        }
    }
    // 33 以下没有 RuntimeShader；个别机型/ROM 上 AGSL 编译会直接抛错，
    // 这里先探一次：探不通就走无模糊降级，绝不让一帧着色器异常把整层玻璃干掉。
    val isBlurEnabled = remember {
        Build.VERSION.SDK_INT >= 33 && runCatching {
            android.graphics.RuntimeShader(
                "uniform float4 c; half4 main(float2 p) { return half4(c); }"
            )
        }.isSuccess
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { if (labels.size >= 2 && tabsRect.width() > 0 && tabsRect.height() > 0) onDrawn() }
    ) {

        if (region.width() > 0 && region.height() > 0) {
            Box(
                modifier = Modifier
                    .offset(with(density) { region.left.toDp() }, with(density) { region.top.toDp() })
                    .size(
                        with(density) { region.width().toDp() },
                        with(density) { region.height().toDp() }
                    )
                    // 每一帧都重新录一次这一条：内容在滚、视频在动，图层必须跟着重录。
                    // 只读 tick 不改状态，所以只会重绘、不会触发重组。
                    .drawWithContent {
                        if (hostPainter != null && painterOk()) frameTick
                        drawContent()
                    }
                    .layerBackdrop(backdrop)
            )
        }

        if (labels.isNotEmpty() && tabsRect.width() > 0 && tabsRect.height() > 0) {
            Box(
                modifier = Modifier
                    // 收起时高度 64→50dp、底边锚定不动：顶边随进度下移 14dp。
                    .offset(
                        with(density) { tabsRect.left.toDp() },
                        with(density) { tabsRect.top.toDp() } + (14f * collapseProgress).dp
                    )
                    .width(with(density) { tabsRect.width().toDp() }),
                contentAlignment = Alignment.TopStart
            ) {
                LiquidBottomTabs(
                    modifier = Modifier,
                    selectedIndex = selectedIndex.coerceIn(0, labels.lastIndex),
                    onSelected = onTabClick,
                    backdrop = backdrop,
                    tabsCount = labels.size,
                    isBlurEnabled = isBlurEnabled,
                    barWidth = with(density) { tabsRect.width().toDp() },
                    darkOverride = dark,
                    contentColor = contentColor,
                    accentOverride = 0,
                    onDraggingChanged = {
                        dockDragging = it
                        try { onDraggingChanged(it) } catch (_: Throwable) { }
                    },
                    onDragLog = onDragLog,
                    collapseProgress = collapseProgress,
                    onCollapsedTap = onFeedExpand
                ) { activate, drag, collapse ->
                    // 拖动时高亮跟着手指那一颗走：progress 就是当前拖动位置，
                    // 没拖动时它就等于选中项（LaunchedEffect 会同步）。
                    // 以前这里固定写死 selectedIndex —— 用户在微信上长按把高亮拖走之后，
                    // 原来那一颗仍然亮着高亮色，就是这条造成的。
                    // 用四舍五入而不是截断：拖动时手指过了半格，高亮就该交给下一颗。
                    // 以前写的是 toInt()，从第 1 格拖到第 2 格要等进度到 1.0 才换，
                    // 中间那一段「原来选中的那颗一直亮着」，看起来就是没跟手。
                    val followed = drag.roundToInt().coerceIn(0, labels.lastIndex)
                    // 胶囊精确位置 drag（格为单位）：每格选中态比例 =
                    // 胶囊盖住该格的比例，照到一点变一点。
                    // 取样层（被拎起来那颗胶囊的底图）里，每一格都按「已经拎起来」画：
                    // 这样拖动时慢慢滑过去的那一颗，图标和字一直保持着色 + 实心，
                    // 不会「胶囊滑到了、里面却还是线框」。主层不受影响。
                    val sampled = LocalLiquidBottomTabSample.current
                    // 图标全空（取图失败兜底）时收起圆里只剩文字，保留并放大。
                    val noIcons = icons.all { it == null }
                    labels.forEachIndexed { index, label ->
                        val isSelected = index == followed
                        val overlap = if (sampled || collapse > 0f) {
                            if (isSelected) 1f else 0f
                        } else {
                            (1f - abs(drag - index)).coerceIn(0f, 1f)
                        }
                        val showFill = sampled || overlap > 0.5f
                        // 收起：非选中格前半程淡出；选中格滑到圆心，图标放大到
                        // 24dp（用户定，29dp 太大）。旧版缩到 0.78 只剩约 19dp，
                        // 圆里看着太小，不再缩小。
                        // 当前容器宽 W(p) 插值，选中格中心 (i+.5)*W(p)/n，
                        // 平移量 = (W(p)/2 - 该中心) × p，进度驱动同帧跟随。
                        // 必须乘 p：展开态 p=0 时平移为 0，选中格留在自己格；
                        // 漏乘会把选中图标/文字永远平移到整条正中（全宿主回归）。
                        val fullWDp = with(density) { tabsRect.width().toDp().value }
                        val shownWDp = fullWDp + (50f - fullWDp) * collapse
                        val slideDp = if (isSelected && labels.isNotEmpty()) {
                            // 容器内边距 4dp：格中心 = 4 + (i+.5)*(W-8)/n。
                            collapse * (shownWDp / 2f - (4f + (index + 0.5f) *
                                (shownWDp - 8f) / labels.size))
                        } else 0f
                        val cellAlpha = if (isSelected) 1f
                            else (1f - collapse * 2f).coerceIn(0f, 1f)
                        LiquidBottomTab(
                            selected = isSelected,
                            onClick = { if (collapse <= 0.5f) activate(index) },
                            // 收起时选中格不裁剪：格宽随容器缩到约 8dp，
                            // 裁剪会把滑到圆心的 24dp 图标裁掉大半。
                            clipContent = !(isSelected && collapse > 0f),
                            // 每格等分宽度
                            // 胶囊会被内容挤到很窄，看起来像「玻璃没出来」。
                            modifier = Modifier.graphicsLayer {
                                alpha = cellAlpha
                                translationX = with(density) { slideDp.dp.toPx() }
                            }
                        ) {
                            // 高亮格用宿主原生的「实心」版，其余格用原生「线性」版；
                            // 实心版没取到才退回线性版。长按拖动高亮经过的那一格，
                            // 显示的就是它「点击时」的那套图标。图标恒 24dp。
                            val iconDp = 24f
                            // 收起时格宽只剩约 8dp，Modifier.size 会被父约束
                            // 压到格宽，24dp 图标实际只画约 8dp；
                            // requiredSize 无视父约束，按 24dp 真尺寸画。
                            val iconSizeModifier = if (isSelected && collapse > 0f) {
                                Modifier.requiredSize(iconDp.dp)
                            } else {
                                Modifier.size(iconDp.dp)
                            }
                            // 有文字标签时图标在列里偏上（标签占下半），收起后标签
                            // 淡出但仍占位，图标下移半个标签高回到圆心；
                            // 无标签（纯图标格）图标本就居中，不移。
                            val iconCenterShiftDp = if (isSelected && label.isNotEmpty()
                                && !noIcons) 8f * collapse else 0f
                            val lineIcon = displayIcons.getOrNull(index)
                            val fillIcon = fills.getOrNull(index)
                                ?: icons.getOrNull(index)
                            val nativeIcon = if (!sampled && collapse == 0f
                                && lineIcon != null && fillIcon != null) fillIcon
                            else if (showFill) fillIcon else lineIcon
                            // 选中实心图原图原色完全不动；未选中方式2 只翻黑白灰、
                            // 彩色保留（用户 2026-12-19 选定，21 家同步）。
                            // 文字跟随当前显示那张图标的主色（未选中取翻完后的主色）。
                            val iconInk = if (showFill && selectedLabelColor != 0) {
                                // 宿主原生选中文字色实测（腾讯先锋 tv_tab_title
                                // 当前色，首页/社群同口径）；拖动取样层也走它。
                                selectedLabelColor
                            } else if (!showFill && unselectedLabelColor != 0) {
                                // 宿主原生未选中文字色实测，不按图标主色猜
                                // （猜出来有的绿有的不绿，用户真机指出）。
                                unselectedLabelColor
                            } else if (showFill) {
                                fillInks.getOrNull(index)?.takeIf { it != 0 }
                                    ?: iconInks.getOrNull(index)?.takeIf { it != 0 }
                            } else {
                                displayInks.getOrNull(index)?.takeIf { it != 0 }
                            }
                            val ink = if (iconInk != null) Color(iconInk) else contentColor
                            // icons 为空 = 这个宿主一个真实图标都没取到：
                            // 干脆不画图标，只留文字。以前这里会退回一套通用线稿图标，
                            // 跟原生完全对不上，用户看到的就是「tab 图标都不对」。
                            // 用户明确要求：**只显示原生图标，不要线稿代替**。
                            // 取不到图标就只留文字。
                            if (icons.isNotEmpty() && nativeIcon != null) {
                                Box {
                                // 主层线框打底、实心按胶囊盖住比例叠加：
                                // 胶囊照到一点，选中态就显示一点。
                                if (!sampled && collapse == 0f
                                        && lineIcon != null && fillIcon != null
                                        && lineIcon !== fillIcon) {
                                    androidx.compose.foundation.Image(
                                        bitmap = lineIcon,
                                        contentDescription = null,
                                        modifier = iconSizeModifier
                                            .graphicsLayer {
                                                translationY = with(density) {
                                                    iconCenterShiftDp.dp.toPx()
                                                }
                                            },
                                        filterQuality = FilterQuality.High,
                                        colorFilter = null
                                    )
                                }
                                androidx.compose.foundation.Image(
                                    bitmap = nativeIcon,
                                    contentDescription = null,
                                    modifier = iconSizeModifier
                                        .graphicsLayer {
                                            alpha = if (!sampled && collapse == 0f
                                                && lineIcon != null
                                                && fillIcon != null
                                                && lineIcon !== fillIcon) overlap
                                            else 1f
                                            translationY = with(density) {
                                                iconCenterShiftDp.dp.toPx()
                                            }
                                        },
                                    // 图标位图按显示尺寸 2 倍以上栅格化，
                                    // 高画质缩放下采样，边缘才不会有锯齿。
                                    filterQuality = FilterQuality.High,
                                    // 原图原色：不加任何 colorFilter。
                                    colorFilter = null
                                )
                                }
                            }
                            // 原生没文字就不塞空 Text —— 空 Text 照样占行高，
                            // 图标会被顶在上面；没有这个兄弟节点图标自然居中。
                            if (label.isNotEmpty()) {
                                // 收起时文字前半程淡出但保留占位：节点摘掉会让
                                // 图标突然跳到列中心；保留占位 + 图标下移补偿，
                                // 图标平滑滑到圆心。图标全空兜底时收起圆里
                                // 选中文字是唯一内容，放大到 14sp；其余恒 12sp。
                                Text(
                                    text = label,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = if (isSelected && noIcons) 1f
                                            else (1f - collapse * 2f).coerceIn(0f, 1f)
                                    },
                                    fontSize = if (isSelected && noIcons)
                                        (12f + 2f * collapse).sp else 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Visible,
                                    color = ink
                                )
                            }
                        }
                    }
                }
            }
        }

        // 角标：压在图标右上角，跟宿主原生位置一致。
        if (badges.isNotEmpty() && tabsRect.width() > 0 && tabsRect.height() > 0
            && labels.isNotEmpty()
        ) {
            val n = labels.size.coerceAtLeast(1)
            // 容器内边距 4dp（同 LiquidBottomTabs 格中心口径）。
            val pad = with(density) { 4.dp.toPx() }
            val cellW = (tabsRect.width().toFloat() - pad * 2f) / n
            val dot = with(density) { BADGE_HEIGHT_DP.dp.toPx() }
            badges.forEachIndexed { i, count ->
                if (count == 0 || i >= n) return@forEachIndexed
                val iconDp = 24f
                val iconPx = with(density) { iconDp.dp.toPx() }
                // 锚点跟当前显示图标的墨迹右上角走（选中格实心版、其余线框版），
                // 图标右上角空的形状角标不再飘空处。
                val anchor = (if (i == selectedIndex) fillAnchors.getOrNull(i) else null)
                    ?: iconAnchors.getOrNull(i)
                val iconRight = tabsRect.left + pad + cellW * (i + 0.5f) - iconPx / 2f +
                    iconPx * (anchor?.getOrNull(0) ?: 1f)
                // 有标签时图标列（图标+12sp 标签）在 64dp 栏内居中，图标顶约在栏顶下 13dp；
                // 无标签时图标在栏高内居中。再加墨迹顶边偏移。
                val iconTop = (if (labels.getOrNull(i).isNullOrEmpty()) {
                    tabsRect.top + (tabsRect.height() - iconPx) / 2f
                } else {
                    tabsRect.top + with(density) { 13.dp.toPx() }
                }) + iconPx * (anchor?.getOrNull(1) ?: 0f)
                val badgeText = if (count == -2) badgeTexts.getOrNull(i).orEmpty() else ""
                val badgeImage = if (count == -3) badgeImages.getOrNull(i) else null
                if (count == -2 && badgeText.isEmpty()) return@forEachIndexed
                if (count == -3 && badgeImage == null) return@forEachIndexed
                val label = when {
                    count == -2 -> badgeText
                    count < 0 -> ""
                    count > 99 -> "99+"
                    else -> count.toString()
                }
                val w = when {
                    count == -1 -> with(density) { BADGE_DOT_DP.dp.toPx() }
                    count == -3 -> with(density) { BADGE_HEIGHT_DP.dp.toPx() }
                    count == -2 -> dot + with(density) {
                        (label.length - 1).coerceAtLeast(0) * BADGE_TEXT_CHAR_DP.dp.toPx()
                    }
                    else -> dot + with(density) {
                        (label.length - 1).coerceAtLeast(0) * BADGE_DIGIT_CHAR_DP.dp.toPx()
                    }
                }
                val h = when (count) {
                    -1 -> with(density) { BADGE_DOT_DP.dp.toPx() }
                    -3 -> with(density) { BADGE_HEIGHT_DP.dp.toPx() }
                    else -> dot
                }
                BadgeRing(
                    modifier = Modifier
                        .graphicsLayer { alpha = (1f - collapseProgress * 2f).coerceIn(0f, 1f) }
                        .offset(
                            with(density) {
                                (iconRight - w * BADGE_OVERLAP_FRACTION).toDp()
                            },
                            with(density) {
                                (iconTop - BADGE_TOP_LIFT_DP.dp.toPx()).toDp()
                            }
                        )
                        .size(
                            with(density) { w.toDp() },
                            with(density) { h.toDp() }
                        ),
                    backdrop = backdrop,
                    blurEnabled = isBlurEnabled,
                    label = label,
                    image = if (count == -3) badgeImage else null,
                    dot = count == -1
                )
            }
        }
    }
}

private class OverlayLifecycleOwner : SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = registry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    init {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
    }

    fun resume() {
        if (registry.currentState == Lifecycle.State.INITIALIZED) {
            registry.currentState = Lifecycle.State.CREATED
        }
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}

/**
 * ComposeView 的护栏外壳。
 *
 * 测量 / 布局 / 绘制任何一环抛错，都不许让它冒到宿主主线程（那就是抖音闪退）。
 * 出错就把绘制锁死并上报，宿主会把原生底栏还回去。
 */
private class SafeComposeHost(context: Context) : FrameLayout(context) {

    val inner = ComposeView(context)

    @Volatile
    var broken = false
        private set

    var onBroken: ((String, Throwable) -> Unit)? = null

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun guard(where: String, block: () -> Unit) {
        if (broken) return
        try {
            block()
        } catch (t: Throwable) {
            broken = true
            onBroken?.invoke(where, t)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        guard("measure") { super.onMeasure(widthMeasureSpec, heightMeasureSpec) }
        if (broken) setMeasuredDimension(0, 0)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        guard("layout") { super.onLayout(changed, left, top, right, bottom) }
    }

    override fun dispatchDraw(canvas: Canvas) {
        guard("draw") { super.dispatchDraw(canvas) }
    }
}
