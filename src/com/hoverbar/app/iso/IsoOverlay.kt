package com.hoverbar.app.iso

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PeopleAlt
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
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
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import top.yukonga.miuix.kmp.basic.Icon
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

/** 镂空圆环角标（纯显示共用件，主层与扇形同用）：modifier 决定位置与尺寸。 */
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
 * 参数一个字没改。区别只有两处，都是抖音这边的客观差异：
 *   1. 背景不是 Compose 兄弟图层，而是宿主采来的一整块 Bitmap，先画进图层再让透镜去折射；
 *   2. 四个 tab 的胶囊和「＋」是分开的两块，位置由宿主算好后传进来。
 */
class IsoOverlay private constructor(
    context: Context,
    private val onLog: Consumer<String>,
    private val onTabClick: IntConsumer,
    private val onPlusClick: Runnable,
    private val onLongPress: Runnable,
    /** 扇形 Dock 的基座球被点了一下：展开 / 收回。 */
    private val onFanToggle: Runnable,
    /** 视频流收起态点圆展开：通知控制器同步状态（挡板尺寸跟着恢复）。 */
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
    private var plusRect by mutableStateOf(Rect())
    /** 宿主采来的背景帧。用 State 而不是普通变量：玻璃在绘制阶段读它，换帧就自动重录。 */
    private val backdropImage = mutableStateOf<ImageBitmap?>(null)
    /** 视频页停采兜底：抓不到真帧时 painter 也停，玻璃只剩半透明材质透出真实视频。 */
    private var backdropSuppressedState by mutableStateOf(false)
    /** 当前 backdrop 位图带真视频帧：优先画位图合成，painter 画不进视频面。 */
    private var backdropVideoState by mutableStateOf(false)
    /** 采样保活（只 YouTube Shorts 开）：采样失效直透无模糊时短间隔重新挂。 */
    private var backdropKeepAliveState by mutableStateOf(false)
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
    /** 末格头像标记：照片原色，选中加描边环；文字不取照片色。 */
    private var avatarFlags by mutableStateOf<List<Boolean>>(emptyList())
    /** 未选中保留原色标记（头像/中间活动格/腾讯先锋）：方式2 翻色跳过这些格。 */
    private var keepLineFlags by mutableStateOf<List<Boolean>>(emptyList())
    /** 未选中图标原位图（翻色在组合时按当前深浅派生，不改原图）。 */
    private var iconBitmaps by mutableStateOf<List<Bitmap?>>(emptyList())
    /** 每格图标尺寸 dp：恒 24，仅中间格例外（闲鱼 60 / 抖音宽形＋）传规格值。 */
    private var iconSizes by mutableStateOf<List<Float>>(emptyList())
    /** 标签字号 sp（全宿主恒 12）。 */
    private var labelTextSizeSpState by mutableFloatStateOf(12f)
    /** 选中（实心）标签指定色；0=跟实心图标主色（仅腾讯先锋推先锋绿）。 */
    private var selectedLabelColorState by mutableIntStateOf(0)
    private var unselectedLabelColorState by mutableIntStateOf(0)
    /** 选中胶囊表面色透明度；默认 0.1（QQ 动态格推 0.03 透图标原色）。 */
    private var capsuleSurfaceAlphaState by mutableFloatStateOf(0.1f)
    private var selectedLabelGradient by mutableStateOf<List<Int>>(emptyList())
    private var selectedIndex by mutableIntStateOf(0)
    /** 隐藏玻璃背景：只留图标。 */
    private val hideSurface = mutableStateOf(false)
    /** 0=跟随系统 1=浅色 2=深色；0 时行为和以前完全一致。 */
    private val themeMode = mutableIntStateOf(0)
    /**
     * 那颗「＋」画成一块实色（和宿主原生那颗一个观感）。
     * 0 = 不画实色块；其他值是 ARGB。
     */
    private var plusTint = mutableIntStateOf(0)
    /**
     * 独立那颗「＋」画成相机图标（只抖音）。
     *
     * 用户点名：抖音右边那颗要「纯相机图标、不要文字」。快手仍然是＋，所以做成开关。
     */
    private var plusCamera = mutableStateOf(false)
    /**
     * 「＋」在哪一格上画成实色块。
     *   -1 = 不用（＋ 走 plusRect，独立那一颗悬浮按钮，抖音 / 快手）
     *   >=0 = 就在 tabs 的这一格里画（贴吧这种 + 在中间一排里的）
     */
    private var plusInline = mutableIntStateOf(-1)
    /**
     * 中间那一格固定画「圆角方块 + 加号」，不管取没取到图标（小红书）。
     *
     * 用户 0.1.54 点名：「小红书 dock 中间的按钮怎么变成这么个玩意了，改为原生的
     * 圆角方块图，中间有个 +」。小红书原生那颗就是一块红色圆角方块 + 白色加号；
     * 以前这一格抓到图标时会画成「圆形 + 图标」（闲鱼那种），小红书就会变成个怪圆点。
     */
    private var plusSquare = mutableStateOf(false)
    /** 中间「＋」是宽形原色图标（抖音官方双色块），不裁圆。 */
    private var plusWide = mutableStateOf(false)
    /** 选中时图标缩放回弹（陌陌原生 SVGA 选中动画：0.76→1.10→0.97→1.0）。 */
    private var iconBounce = mutableStateOf(false)
    /** 每格的角标：0 不画、-1 纯红点、-2 文字、-3 图片、1~99 数字、100 = 99+。
     *  落点按用户清单在各家控制器里把门，这里只按形态画。 */
    private var badges = mutableStateOf<List<Int>>(emptyList())
    /** 文字角标原文（-2 的格）。 */
    private var badgeTexts = mutableStateOf<List<String?>>(emptyList())
    /** 图片角标位图（-3 的格，原生 Drawable 的复制）。 */
    private var badgeImages = mutableStateOf<List<ImageBitmap?>>(emptyList())
    /** 扇形模式（只在抖音上开）：平时一颗球，点开五个沿弧线散开。 */
    private var fanEnabled = mutableIntStateOf(0)
    /** 收起态那颗球的矩形（overlay 坐标）。 */
    private var fanAnchor = mutableStateOf(Rect())
    /** 扇形是不是展开着。 */
    private var fanOpen = mutableIntStateOf(0)
    /** 视频流收起态（整条收成左下角一颗圆按钮）。 */
    private var feedCollapsed = mutableStateOf(false)
    /** 右侧竖玻璃条矩形（覆盖层坐标，空 = 不画）。 */
    private var sideRailRect by mutableStateOf(Rect())
    /** 竖条内每颗控件的矩形与位图（图标+计数，玻璃内重绘保持清晰）。 */
    private var sideRailItemRects by mutableStateOf<List<Rect>>(emptyList())
    private var sideRailItems by mutableStateOf<List<ImageBitmap?>>(emptyList())
    /** 竖条自己的采样帧与采样区（与 Dock 条带分开采，玻璃才有真模糊）。 */
    private val sideRailBackdropImage = mutableStateOf<ImageBitmap?>(null)
    private var sideRailRegion by mutableStateOf(Rect())
    /** 竖条采样帧是否带真视频帧合成（true=位图优先，false=painter 实时优先）。 */
    private var sideRailVideoState by mutableStateOf(false)
    /** 只做背景的液态玻璃面板矩形（覆盖层坐标，空 = 不画）。 */
    private var glassPanelRect by mutableStateOf(Rect())
    /** 玻璃面板四角半径 px（左上/右上/右下/左下），按宿主原形状重建。 */
    private var glassPanelRadii by mutableStateOf<List<Float>>(emptyList())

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
                    image = backdropImage,
                    region = region,
                    tabsRect = tabsRect,
                    plusRect = plusRect,
                    labels = labels,
                    icons = icons,
                    fills = fills,
                    iconAnchors = iconAnchors,
                    fillAnchors = fillAnchors,
                    iconInks = iconInks,
                    fillInks = fillInks,
                    avatarFlags = avatarFlags,
                    keepLineFlags = keepLineFlags,
                    iconBitmaps = iconBitmaps,
                    iconSizes = iconSizes,
                    labelTextSizeSp = labelTextSizeSpState,
                    selectedLabelColor = selectedLabelColorState,
                    unselectedLabelColor = unselectedLabelColorState,
                    capsuleSurfaceAlpha = capsuleSurfaceAlphaState,
                    selectedLabelGradient = selectedLabelGradient,
                    selectedIndex = selectedIndex,
                    hideSurface = hideSurface.value,
                    dark = dark,
                    plusTint = plusTint.intValue,
                    plusInline = plusInline.intValue,
                    plusCamera = plusCamera.value,
                    plusSquare = plusSquare.value,
                    plusWide = plusWide.value,
                    badges = badges.value,
                    badgeTexts = badgeTexts.value,
                    badgeImages = badgeImages.value,
                    iconBounceEnabled = iconBounce.value,
                    onTabClick = { index -> onTabClick.accept(index) },
                    onDragLog = { line -> onLog.accept(line) },
                    onPlusClick = { onPlusClick.run() },
                    onLongPress = { onLongPress.run() },
                    feedCollapsed = feedCollapsed.value,
                    sideRailRect = sideRailRect,
                    sideRailItemRects = sideRailItemRects,
                    sideRailItems = sideRailItems,
                    sideRailBackdropImage = sideRailBackdropImage,
                    sideRailRegion = sideRailRegion,
                    sideRailVideo = sideRailVideoState,
                    glassPanelRect = glassPanelRect,
                    glassPanelRadii = glassPanelRadii,
                    onGlassPanelDrawn = { r ->
                        onLog.accept("玻璃面板已画出 rect=" + r.left + "," + r.top +
                            "-" + r.right + "," + r.bottom)
                    },
                    onFeedExpand = { onFeedExpand.run() },
                    fanEnabled = fanEnabled.intValue != 0,
                    fanAnchor = fanAnchor.value,
                    fanOpen = fanOpen.intValue != 0,
                    onFanToggle = { onFanToggle.run() },
                    hostPainter = if (backdropSuppressedState) null else hostPainter,
                    backdropVideo = backdropVideoState,
                    backdropKeepAlive = backdropKeepAliveState,
                    onBackdropLog = { line -> log(line) },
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
            onPlusClick: Runnable,
            onLongPress: Runnable,
            onFanToggle: Runnable,
            onFeedExpand: Runnable,
            hostPainter: Consumer<android.graphics.Canvas>?
        ): IsoOverlay = IsoOverlay(
            context, onLog, onTabClick, onPlusClick, onLongPress, onFanToggle,
            onFeedExpand, hostPainter
        )
    }

    /** 宿主算好的位置（都在覆盖层自己的坐标系里）。 */
    fun setGeometry(region: Rect, tabs: Rect, plus: Rect) {
        if (disposed) return
        this.region = Rect(region)
        this.tabsRect = Rect(tabs)
        this.plusRect = Rect(plus)
    }

    /**
     * 扇形模式（只抖音）。
     *
     * @param enabled true = 收起态只画 anchor 那一颗球，展开时五个沿弧线散开
     * @param anchor  收起态那颗球的矩形（非空时才更新，避免每轮把位置清零）
     * @param open    true = 已经展开
     */
    fun setFan(enabled: Boolean, anchor: Rect?, open: Boolean) {
        if (disposed) return
        val want = if (enabled) 1 else 0
        if (fanEnabled.intValue != want) fanEnabled.intValue = want
        if (anchor != null && anchor.width() > 0 && anchor.height() > 0
            && fanAnchor.value != anchor
        ) {
            fanAnchor.value = Rect(anchor)
        }
        val wantOpen = if (open) 1 else 0
        if (fanOpen.intValue != wantOpen) fanOpen.intValue = wantOpen
    }

    /** 宿主采来的底栏那一条真实画面。所有权交给这里，宿主每帧给的都是新副本。 */
    /** 视频流收起/展开（动画在 GlassSurface 里按进度插值）。 */
    fun setFeedCollapsed(collapsed: Boolean) {
        if (disposed) return
        if (feedCollapsed.value != collapsed) feedCollapsed.value = collapsed
    }

    /** 右侧竖玻璃条：rect 为空收起；控件位图在玻璃内重绘，触摸穿透回原生。 */
    fun setSideRail(rect: Rect, itemRects: Array<Rect>, items: Array<Bitmap?>) {
        if (disposed) return
        sideRailRect = Rect(rect)
        sideRailItemRects = itemRects.map { Rect(it) }
        sideRailItems = items.map { bitmap ->
            if (bitmap == null || bitmap.isRecycled) null
            else try { bitmap.asImageBitmap() } catch (_: Throwable) { null }
        }
    }

    /** 竖条采样帧：bitmap 为 null 清掉；rect 为采样区（覆盖层坐标，含 pad）。 */
    fun setSideRailBackdrop(bitmap: Bitmap?, rect: Rect, videoComposite: Boolean) {
        if (disposed) return
        sideRailRegion = Rect(rect)
        if (sideRailVideoState != videoComposite) sideRailVideoState = videoComposite
        sideRailBackdropImage.value = if (bitmap == null || bitmap.isRecycled) null
        else try { bitmap.asImageBitmap() } catch (_: Throwable) { null }
    }

    /**
     * 「＋」的外观：一块实色（贴近宿主原生那颗），而不是圆形的红点。
     * @param color 0 = 保持默认；其它 ARGB
     * @param inlineIndex -1 = ＋ 是独立悬浮按钮（走 plusRect）；>=0 = 画在 tabs 这一格里
     */
    fun setPlus(color: Int, inlineIndex: Int) {
        if (disposed) return
        if (plusTint.intValue != color) plusTint.intValue = color
        if (plusInline.intValue != inlineIndex) plusInline.intValue = inlineIndex
    }

    /**
     * 独立那颗「＋」画成相机图标（用户点名：抖音要纯相机、不要文字）。
     * 只影响 plusRect 那颗独立按钮；画在格子里的「＋」（贴吧 / 小红书）不受影响。
     */
    fun setPlusCamera(on: Boolean) {
        if (disposed) return
        if (plusCamera.value != on) plusCamera.value = on
    }

    /** 中间那一格固定画「圆角方块 + ＋」（小红书）。 */
    fun setPlusSquare(on: Boolean) {
        if (disposed) return
        if (plusSquare.value != on) plusSquare.value = on
    }

    /** 中间「＋」是宽形原色图标（抖音），不裁圆、不垫底色。 */
    fun setPlusWide(on: Boolean) {
        if (disposed) return
        if (plusWide.value != on) plusWide.value = on
    }

    /** 每格图标尺寸：恒 24，<=0 的格按 24 画，中间格例外传规格值。 */
    fun setIconSizes(sizesDp: FloatArray?) {
        if (disposed) return
        val list = (sizesDp ?: FloatArray(0)).map { it }
        if (iconSizes != list) iconSizes = list
    }

    /** 标签字号（恒 12sp）。 */
    fun setLabelTextSizeSp(sizeSp: Float) {
        if (disposed) return
        val v = sizeSp.coerceIn(12f, 20f)
        if (labelTextSizeSpState != v) labelTextSizeSpState = v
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

    /** 选中胶囊表面色透明度；默认 0.1。 */
    fun setCapsuleSurfaceAlpha(alpha: Float) {
        if (disposed) return
        val v = alpha.coerceIn(0f, 0.3f)
        if (capsuleSurfaceAlphaState != v) capsuleSurfaceAlphaState = v
    }

    /** 选中标签渐变色标（左下→右上）；空=不用。仅 Instagram 官方图标渐变。 */
    fun setSelectedLabelGradient(colors: IntArray?) {
        if (disposed) return
        val list = (colors ?: IntArray(0)).toList()
        if (selectedLabelGradient != list) selectedLabelGradient = list
    }

    /** 选中时图标缩放回弹（陌陌）。 */
    fun setIconBounce(on: Boolean) {
        if (disposed) return
        if (iconBounce.value != on) iconBounce.value = on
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

    fun setBackdrop(bitmap: Bitmap?) {
        setBackdrop(bitmap, false)
    }

    fun setBackdrop(bitmap: Bitmap?, videoComposite: Boolean) {
        if (disposed || bitmap == null || bitmap.isRecycled) return
        if (backdropVideoState != videoComposite) backdropVideoState = videoComposite
        backdropImage.value = try {
            bitmap.asImageBitmap()
        } catch (t: Throwable) {
            log("背景位图转换失败：$t")
            null
        }
    }

    /** 采样画面整片发黑时把它清掉：宁可只留玻璃本身的模糊，也不要一块黑玻璃。 */
    fun clearBackdrop() {
        if (disposed) return
        backdropVideoState = false
        backdropImage.value = null
    }

    /** 视频页停采开关：停的时候 painter 不再把视频面画成黑块进 backdrop。 */
    /** 采样保活开关（只 YouTube Shorts 推 true，其它家不调用）。 */
    fun setBackdropKeepAlive(keepAlive: Boolean) {
        if (disposed) return
        if (backdropKeepAliveState != keepAlive) backdropKeepAliveState = keepAlive
    }

    fun setBackdropSuppressed(suppressed: Boolean) {
        if (disposed) return
        if (backdropSuppressedState != suppressed) backdropSuppressedState = suppressed
        // 停采只停 painter（防 SurfaceView 黑块），不清空上一帧位图：
        // 清空后玻璃只剩半透明材质透出真画面、没有模糊（淘宝 SurfaceView
        // 段与控制器 pushBackdrop 的保留口径一致，此前这里自相矛盾清图）。
    }

    /**
     * 外观参数：隐藏玻璃背景 / 深浅模式。玻璃浓淡固定，
     * 默认（不隐藏、跟随系统）和以前的绘制结果完全一致。
     */
    /** 只做背景的液态玻璃面板：rect 为空收起；不挂 clickable，触摸穿透。 */
    fun setGlassPanel(rect: Rect, radiiPx: FloatArray?) {
        if (disposed) return
        val next = if (rect == null) Rect() else Rect(rect)
        if (glassPanelRect != next) glassPanelRect = next
        val radii = radiiPx?.toList() ?: emptyList()
        if (glassPanelRadii != radii) glassPanelRadii = radii
    }

    fun setAppearance(hide: Boolean, theme: Int) {
        if (disposed) return
        val mode = theme.coerceIn(0, 2)
        if (hideSurface.value != hide) hideSurface.value = hide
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

    /**
     * 选中（高亮）那一格的原生实心图标。
     *
     * 高亮格＝实心版（着色），其余格＝线性版。
     * 两套都是模块自绘的（HostIcons 按宿主原生形状画），这里只按当前高亮挑一份。
     * 拖动时「当前高亮」跟着手指走，所以拖动中拎起来那一格也会自动变成实心。
     */
    fun setTabFills(fillArray: Array<Bitmap?>?, keepArray: BooleanArray?) {
        // keepArray 是旧「保留原色」标记：原图原色后所有图标都不重染，此参数不再使用。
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

    fun setTabAvatars(avatarArray: BooleanArray?) {
        if (disposed) return
        avatarFlags = (avatarArray ?: BooleanArray(0)).map { it }
    }

    /** 未选中保留原色标记：方式2 翻色跳过这些格（中间活动格/腾讯先锋等）。 */
    fun setTabKeepLineColors(keepArray: BooleanArray?) {
        if (disposed) return
        val list = (keepArray ?: BooleanArray(0)).map { it }
        if (keepLineFlags != list) keepLineFlags = list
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
        backdropImage.value = null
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
    image: MutableState<ImageBitmap?>,
    region: Rect,
    tabsRect: Rect,
    plusRect: Rect,
    labels: List<String>,
    icons: List<ImageBitmap?>,
    fills: List<ImageBitmap?> = emptyList(),
    iconAnchors: List<FloatArray> = emptyList(),
    fillAnchors: List<FloatArray> = emptyList(),
    iconInks: List<Int> = emptyList(),
    fillInks: List<Int> = emptyList(),
    avatarFlags: List<Boolean> = emptyList(),
    keepLineFlags: List<Boolean> = emptyList(),
    iconBitmaps: List<Bitmap?> = emptyList(),
    iconSizes: List<Float> = emptyList(),
    labelTextSizeSp: Float = 12f,
    selectedLabelColor: Int = 0,
    unselectedLabelColor: Int = 0,
    capsuleSurfaceAlpha: Float = 0.1f,
    selectedLabelGradient: List<Int> = emptyList(),
    selectedIndex: Int,
    hideSurface: Boolean,
    dark: Boolean,
    plusTint: Int = 0,
    plusInline: Int = -1,
    plusCamera: Boolean = false,
    plusSquare: Boolean = false,
    plusWide: Boolean = false,
    badges: List<Int> = emptyList(),
    badgeTexts: List<String?> = emptyList(),
    badgeImages: List<ImageBitmap?> = emptyList(),
    iconBounceEnabled: Boolean = false,
    hostPainter: Consumer<android.graphics.Canvas>?,
    backdropVideo: Boolean = false,
    backdropKeepAlive: Boolean = false,
    onBackdropLog: (String) -> Unit = {},
    onTabClick: (Int) -> Unit,
    onDragLog: (String) -> Unit = {},
    onPlusClick: () -> Unit,
    onLongPress: () -> Unit,
    onDrawn: () -> Unit,
    /** 视频流收起态：整条收成左下角一颗圆按钮。 */
    feedCollapsed: Boolean = false,
    onFeedExpand: () -> Unit = {},
    /** 右侧竖玻璃条（iPhone Duo 式）：矩形+控件位图，空矩形不画。 */
    sideRailRect: Rect = Rect(),
    sideRailItemRects: List<Rect> = emptyList(),
    sideRailItems: List<ImageBitmap?> = emptyList(),
    sideRailBackdropImage: androidx.compose.runtime.State<ImageBitmap?> =
        androidx.compose.runtime.mutableStateOf(null),
    sideRailRegion: Rect = Rect(),
    sideRailVideo: Boolean = false,
    /** 扇形模式（只抖音）：收起态一颗球，点开五个沿弧线散开。 */
    glassPanelRect: Rect = Rect(),
    glassPanelRadii: List<Float> = emptyList(),
    onGlassPanelDrawn: (Rect) -> Unit = {},
    fanEnabled: Boolean = false,
    fanAnchor: Rect = Rect(),
    fanOpen: Boolean = false,
    onFanToggle: () -> Unit = {}
) {
    // 背景层只做记录，不负责显示：画面由宿主画进这一层，
    // 玻璃（drawBackdrop）自己去采样。界面上不会再画一份副本。
    //
    // 两条路：
    //   1. hostPainter != null（Android 12+）：Kyant 同款做法 —— 把微信这一页的
    //      View 树直接画进 GraphicsLayer，玻璃采样这层纹理。全程在 GPU 上，
    //      滚动/视频跟手，不用每隔 33ms 做一次「截屏 + 回读」，也就不卡了。
    //   2. 没有 painter：仍旧用宿主采好的 Bitmap（老系统 / 宿主画不出来时的兜底）。
    // 玻璃上图标 / 文字的颜色，按宿主自己的深浅色算，不用主题的 onSurface。
    //
    // 微信这类宿主可以在 App 内单独切深浅色，和系统不一致；主题（Miuix）跟着系统走的话，
    // 深色玻璃上会压一行深色的字 —— 正常状态勉强能看见，被拎起来那一颗直接把背景换成
    // 玻璃映射的画面，就彻底看不见了（用户报的「文字和图标没颜色」）。
    val contentColor = if (dark) Color(0xFFEDEDED) else Color(0xFF161616)

    // 未选中方式2：只翻黑白灰、彩色保留（见 flipAchromatic）。例外格保留原色：
    // 头像、keepLine 标记格（拼多多中间活动格/抖音快手中间＋/腾讯先锋）、
    // plusInline 中间按钮格（闲鱼黄圆黑字这类完整按钮图）。选中实心图不经这里。
    val displayIcons = remember(iconBitmaps, icons, dark, keepLineFlags, avatarFlags, plusInline) {
        icons.mapIndexed { i, img ->
            val exempt = avatarFlags.getOrNull(i) == true ||
                keepLineFlags.getOrNull(i) == true || i == plusInline
            if (exempt) img else {
                val flipped = flipAchromatic(iconBitmaps.getOrNull(i), dark)
                if (flipped == null || flipped === iconBitmaps.getOrNull(i)) img
                else try { flipped.asImageBitmap() } catch (_: Throwable) { img }
            }
        }
    }
    val displayInks = remember(iconInks, dark, keepLineFlags, avatarFlags, plusInline) {
        iconInks.mapIndexed { i, ink ->
            val exempt = avatarFlags.getOrNull(i) == true ||
                keepLineFlags.getOrNull(i) == true || i == plusInline
            if (exempt) ink else flipInk(ink, dark)
        }
    }

    val regionLeft = region.left.toFloat()
    val regionTop = region.top.toFloat()
    // 把宿主内容画进图层这条路一旦抛过一次错（某些 ROM 上 hardware canvas 不接受
    // 宿主的某些 View），就永久退回「宿主采好的位图」那条，别每帧都去撞同一个异常、
    // 也别让玻璃退化成一块死色 —— 那看起来就是「没有映射画面 / 没有折射」。
    // painter 抛错停用带重试：旧写法一次瞬时异常（转场期宿主树半拆）
    // 就永久停用 painter，只剩位图路，采样回退没模糊再也不恢复。
    // 停 5 秒后重试，宿主树稳了自动恢复实时路。
    val painterBrokenAt = remember(hostPainter) { java.util.concurrent.atomic.AtomicLong(0L) }
    val painterFailed = remember(hostPainter) {
        java.util.concurrent.atomic.AtomicBoolean(false)
    }
    fun painterOk(): Boolean {
        val at = painterBrokenAt.get()
        // 保活家（YouTube Shorts）采样失效后 120ms 就重试重新挂采样；
        // 旧法停 5 秒，期间玻璃没模糊没折射、直接透出后面视频原画面。
        val retryMs = if (backdropKeepAlive) 120L else 5000L
        return at == 0L || android.os.SystemClock.uptimeMillis() - at > retryMs
    }

    val backdrop = rememberLayerBackdrop(onDraw = {
        val painter = hostPainter
        // 带真视频帧的合成位图优先：painter 画 View 树画不进 SurfaceView 视频面，
        // 只会得到黑块（分层灰板）。位图里视频帧+UI 已合成，玻璃对它照常模糊。
        if (backdropVideo && image.value != null && size.width > 0f && size.height > 0f) {
            val frame = image.value!!
            drawImage(
                image = frame,
                dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                dstSize = androidx.compose.ui.unit.IntSize(
                    size.width.toInt().coerceAtLeast(1),
                    size.height.toInt().coerceAtLeast(1),
                ),
                filterQuality = FilterQuality.Low,
            )
        } else if (painter != null && painterOk() && size.width > 0f && size.height > 0f) {
            // 位图垫底再画 painter：painter 静默画不出（RN/WebView/自绘面）
            // 或只画一部分时，垫底保证玻璃仍有画面可模糊，不整页没模糊；
            // painter 画出的不透明内容盖在上面，不受影响。
            val under = image.value
            if (under != null) {
                drawImage(
                    image = under,
                    dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    dstSize = androidx.compose.ui.unit.IntSize(
                        size.width.toInt().coerceAtLeast(1),
                        size.height.toInt().coerceAtLeast(1),
                    ),
                    filterQuality = FilterQuality.Low,
                )
            }
            try {
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    val save = native.save()
                    native.translate(-regionLeft, -regionTop)
                    // 全宿主裁剪到采样区：宿主树只画 Dock 条带，
                    // 不再整页遍历重绘。region 即采样区（含四周 40dp pad）。
                    native.clipRect(
                        regionLeft, regionTop,
                        regionLeft + size.width, regionTop + size.height
                    )
                    painter.accept(native)
                    native.restoreToCount(save)
                }
                if (backdropKeepAlive && painterFailed.compareAndSet(true, false)) {
                    onBackdropLog("Shorts采样恢复（重新挂上采样，玻璃恢复模糊折射）")
                }
            } catch (t: Throwable) {
                painterBrokenAt.set(android.os.SystemClock.uptimeMillis())
                if (backdropKeepAlive && painterFailed.compareAndSet(false, true)) {
                    onBackdropLog("Shorts采样失效（玻璃直透无模糊，重新挂采样重试） $t")
                }
                val frame = image.value
                if (frame != null && size.width > 0f && size.height > 0f) {
                    drawImage(
                        image = frame,
                        dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                        dstSize = androidx.compose.ui.unit.IntSize(
                            size.width.toInt().coerceAtLeast(1),
                            size.height.toInt().coerceAtLeast(1),
                        ),
                        filterQuality = FilterQuality.Low,
                    )
                }
                // 画面拿不到时什么都不画：垫不透明色只会得到一块死色。
            }
        } else {
            val frame = image.value
            if (frame != null && size.width > 0f && size.height > 0f) {
                drawImage(
                    image = frame,
                    dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    dstSize = androidx.compose.ui.unit.IntSize(
                        size.width.toInt().coerceAtLeast(1),
                        size.height.toInt().coerceAtLeast(1),
                    ),
                    filterQuality = FilterQuality.Low,
                )
            }
            // 一帧画面都没有（视频受保护 / 刚进页面 / 宿主画不进图层）：同样留空，
            // 让玻璃表面的半透明色叠在窗口真实内容上。
        }
    })
    // 竖条自己的 backdrop：只采竖条那一小块（宿主推来的采样帧，含真视频帧），
    // 不和 Dock 条带拼大矩形 —— 拼了整幅采样被拉变形、帧变慢，玻璃只剩清晰透出。
    val railRegionLeft = sideRailRegion.left.toFloat()
    val railRegionTop = sideRailRegion.top.toFloat()
    val railBackdrop = rememberLayerBackdrop(onDraw = {
        // 口径同 Dock 条带：带真视频帧的合成位图才优先；Texture 实时路
        // painter 画树实时带视频纹理、位图只垫底。旧版位图无条件优先，
        // 位图又是 200ms 一推，竖条背景慢半拍、翻页顶黑带帧（截图 8302）。
        val frame = sideRailBackdropImage.value
        if (sideRailVideo && frame != null && size.width > 0f && size.height > 0f) {
            drawImage(
                image = frame,
                dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                dstSize = androidx.compose.ui.unit.IntSize(
                    size.width.toInt().coerceAtLeast(1),
                    size.height.toInt().coerceAtLeast(1),
                ),
                filterQuality = FilterQuality.Low,
            )
        } else if (hostPainter != null && painterOk()
            && size.width > 0f && size.height > 0f
        ) {
            if (frame != null) {
                drawImage(
                    image = frame,
                    dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    dstSize = androidx.compose.ui.unit.IntSize(
                        size.width.toInt().coerceAtLeast(1),
                        size.height.toInt().coerceAtLeast(1),
                    ),
                    filterQuality = FilterQuality.Low,
                )
            }
            try {
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    val save = native.save()
                    native.translate(-railRegionLeft, -railRegionTop)
                    native.clipRect(
                        railRegionLeft, railRegionTop,
                        railRegionLeft + size.width, railRegionTop + size.height
                    )
                    hostPainter.accept(native)
                    native.restoreToCount(save)
                }
            } catch (_: Throwable) {
                painterBrokenAt.set(android.os.SystemClock.uptimeMillis())
            }
        } else if (frame != null && size.width > 0f && size.height > 0f) {
            drawImage(
                image = frame,
                dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                dstSize = androidx.compose.ui.unit.IntSize(
                    size.width.toInt().coerceAtLeast(1),
                    size.height.toInt().coerceAtLeast(1),
                ),
                filterQuality = FilterQuality.Low,
            )
        }
    })

    // 只做背景的玻璃面板自己的 backdrop：采样区 = 面板矩形加四周 40dp，
    // 面板内部裁掉只采外面、内部填页面底色，防宿主文字被采样成重影。
    val panelPadPx = with(LocalDensity.current) { 40.dp.toPx() }
    val panelRegion = Rect(
        maxOf(0, glassPanelRect.left - panelPadPx.toInt()),
        maxOf(0, glassPanelRect.top - panelPadPx.toInt()),
        glassPanelRect.right + panelPadPx.toInt(),
        glassPanelRect.bottom + panelPadPx.toInt()
    )
    val panelRegionLeft = panelRegion.left.toFloat()
    val panelRegionTop = panelRegion.top.toFloat()
    val panelBase = if (dark) Color(0xFF121212) else Color(0xFFFAFAFA)
    val panelBackdrop = rememberLayerBackdrop(onDraw = {
        drawRect(panelBase)
        if (hostPainter != null && painterOk()
            && size.width > 0f && size.height > 0f
            && glassPanelRect.width() > 0 && glassPanelRect.height() > 0
        ) {
            try {
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    val save = native.save()
                    native.translate(-panelRegionLeft, -panelRegionTop)
                    native.clipRect(
                        panelRegionLeft, panelRegionTop,
                        panelRegionLeft + size.width, panelRegionTop + size.height
                    )
                    // 面板内部挖掉：只采面板外面的页面内容。
                    native.clipRect(
                        glassPanelRect.left.toFloat(), glassPanelRect.top.toFloat(),
                        glassPanelRect.right.toFloat(), glassPanelRect.bottom.toFloat(),
                        android.graphics.Region.Op.DIFFERENCE
                    )
                    hostPainter.accept(native)
                    native.restoreToCount(save)
                }
            } catch (_: Throwable) {
                painterBrokenAt.set(android.os.SystemClock.uptimeMillis())
            }
        }
    })
    LaunchedEffect(glassPanelRect) {
        if (glassPanelRect.width() > 0 && glassPanelRect.height() > 0) {
            onGlassPanelDrawn(Rect(glassPanelRect))
        }
    }
    val density = LocalDensity.current
    // 重录节拍：静止约 60fps（竖条采样延迟点名，24ms 慢一帧半）；拖动期间冻结采样保留最后一帧，松手恢复。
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

        // 只做背景的液态玻璃面板：参数与 Dock 容器完全一致
        // （vibrancy/blur 8dp/lens 24/24/表面 alpha 0.4），形状按
        // 宿主原形状四角半径重建，不套 Dock 胶囊；不挂 clickable。
        if (glassPanelRect.width() > 0 && glassPanelRect.height() > 0) {
            if (panelRegion.width() > 0 && panelRegion.height() > 0) {
                Box(
                    modifier = Modifier
                        .offset(
                            with(density) { panelRegion.left.toDp() },
                            with(density) { panelRegion.top.toDp() }
                        )
                        .size(
                            with(density) { panelRegion.width().toDp() },
                            with(density) { panelRegion.height().toDp() }
                        )
                        .drawWithContent {
                            if (hostPainter != null && painterOk()) frameTick
                            drawContent()
                        }
                        .layerBackdrop(panelBackdrop)
                )
            }
            fun radiusDp(i: Int) = with(density) {
                (glassPanelRadii.getOrNull(i) ?: 0f).toDp()
            }
            val panelShape = androidx.compose.foundation.shape.RoundedCornerShape(
                topStart = radiusDp(0), topEnd = radiusDp(1),
                bottomEnd = radiusDp(2), bottomStart = radiusDp(3)
            )
            val panelSurface = panelBase.copy(alpha = 0.4f)
            Box(
                modifier = Modifier
                    .offset(
                        with(density) { glassPanelRect.left.toDp() },
                        with(density) { glassPanelRect.top.toDp() }
                    )
                    .size(
                        with(density) { glassPanelRect.width().toDp() },
                        with(density) { glassPanelRect.height().toDp() }
                    )
                    .then(
                        if (isBlurEnabled && !hideSurface) {
                            Modifier.drawBackdrop(
                                backdrop = panelBackdrop,
                                shape = { panelShape },
                                effects = {
                                    padding = 40.dp.toPx()
                                    vibrancy()
                                    blur(8.dp.toPx())
                                    lens(
                                        refractionHeight = 24.dp.toPx(),
                                        refractionAmount = 24.dp.toPx()
                                    )
                                },
                                onDrawSurface = { drawRect(panelSurface) }
                            )
                        } else if (!hideSurface) {
                            Modifier.background(panelSurface, panelShape)
                        } else Modifier
                    )
            )
        }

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
                        // 保活家失效期间也读 tick：旧法 painterOk=false 时
                        // 不读 tick、重录不再触发，直透无模糊的那帧被钉住。
                        if (hostPainter != null
                                && (painterOk() || backdropKeepAlive)) frameTick
                        drawContent()
                    }
                    .layerBackdrop(backdrop)
            )
        }

        // 没有 AGSL（Android 13 以下 / 着色器编译失败）时，把采样到的那一块真实画面
        // 按胶囊在采样区里的位置原样铺进去 —— 和 0.1.6 一样：折射的就是胶囊背后
        // 那一段画面本身，不是从上面挪一段下来。
        if (!isBlurEnabled && !fanEnabled) {
            val frame = image.value
            if (frame != null && tabsRect.width() > 0 && tabsRect.height() > 0) {
                Canvas(
                    modifier = Modifier
                        .offset(with(density) { tabsRect.left.toDp() }, with(density) { (tabsRect.top + (tabsRect.height() - 64.dp.toPx()) / 2f).toDp() })
                        .size(
                            with(density) { tabsRect.width().toDp() },
                            with(density) { tabsRect.height().toDp() }
                        )
                        .clip(CircleShape)
                        .graphicsLayer { alpha = 0.95f }
                ) {
                    val w = frame.width
                    val h = frame.height
                    if (w > 0 && h > 0) {
                        val dstW = size.width.toInt().coerceAtLeast(1)
                        val dstH = size.height.toInt().coerceAtLeast(1)
                        // 采样区是「胶囊 + 四周留白」，按比例把胶囊那一块裁出来，
                        // 位置对得上才不会有上下偏移。
                        val regionH = region.height().coerceAtLeast(1)
                        val k = h / regionH.toFloat()
                        val srcTop = ((tabsRect.top - region.top) * k).toInt()
                            .coerceIn(0, maxOf(0, h - 1))
                        val srcH = (tabsRect.height() * k).toInt()
                            .coerceAtMost(h - srcTop).coerceAtLeast(1)
                        drawImage(
                            image = frame,
                            srcOffset = androidx.compose.ui.unit.IntOffset(0, srcTop),
                            srcSize = androidx.compose.ui.unit.IntSize(w, srcH),
                            dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                            dstSize = androidx.compose.ui.unit.IntSize(dstW, dstH),
                            filterQuality = FilterQuality.Low,
                        )
                    }
                }
            }
        }

        if (!fanEnabled && labels.isNotEmpty() && tabsRect.width() > 0 && tabsRect.height() > 0) {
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
                    hideSurface = hideSurface,
                    darkOverride = dark,
                    contentColor = contentColor,
                    accentOverride = 0,
                    onDraggingChanged = { dockDragging = it },
                    onDragLog = onDragLog,
                    collapseProgress = collapseProgress,
                    capsuleSurfaceAlpha = capsuleSurfaceAlpha,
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
                    // 取样层（被拎起来那颗胶囊的底图）里，每一格都按「已经拎起来」画：
                    // 这样拖动时慢慢滑过去的那一颗，图标和字一直保持着色 + 实心，
                    // 不会「胶囊滑到了、里面却还是线框」。主层不受影响。
                    val sampled = LocalLiquidBottomTabSample.current
                    // 图标全空（取图失败兜底）时收起圆里只剩文字，保留并放大。
                    val noIcons = icons.all { it == null }
                    labels.forEachIndexed { index, label ->
                        val isSelected = index == followed
                        val showFill = sampled || isSelected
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
                            // 优先用微信原生导航项的图标位图（按当前配色着色，
                            // 选中 / 未选中跟着玻璃自己的内容色走）；
                            // 取不到才退回 dydock 那套手绘线稿图标。
                            // 高亮格用宿主原生的「实心」版，其余格用原生「线性」版；
                            // 实心版没取到才退回线性版（不再出现「选中了还是线框」）。
                            // 长按拖动高亮经过的那一格，显示的就是它「点击时」的那套图标
                            // （宿主原生的选中版；QQ / 小红书 是我们按原生画的那套）。
                            // 中间那颗＋：它就是这一格的内容（不是浮在玻璃上的一层）。
                            // 图标恒 24dp（用户定统一大小）；中间格例外
                            // （闲鱼 60 / 抖音宽形＋）iconSizes 传规格值。
                            val iconDp = iconSizes.getOrNull(index)?.takeIf { it > 0f }
                                ?: 24f
                            // 收起圆里选中图标 24dp（例外格保持规格），
                            // 随 collapse 插值。
                            val shownIconDp = if (isSelected) {
                                iconDp + (maxOf(iconDp, 24f) - iconDp) * collapse
                            } else iconDp
                            // 收起时格宽只剩约 8dp，Modifier.size 会被父约束
                            // 压到格宽，24dp 图标实际只画约 8dp（特别小根因）；
                            // requiredSize 无视父约束，按 24dp 真尺寸画。
                            val iconSizeModifier = if (isSelected && collapse > 0f) {
                                Modifier.requiredSize(shownIconDp.dp)
                            } else {
                                Modifier.size(shownIconDp.dp)
                            }
                            // 有文字标签时图标在列里偏上（标签占下半），收起后标签
                            // 淡出但仍占位，图标下移半个标签高回到圆心；
                            // 无标签（纯图标格）图标本就居中，不移。
                            val iconCenterShiftDp = if (isSelected && label.isNotEmpty()
                                && !noIcons) 8f * collapse else 0f
                            if (index == plusInline && plusTint != 0) {
                                // 0.1.52（用户点名闲鱼）：「卖闲置」那一格自带图标，
                                // 原生就是一颗黄色圆按钮 + 白色图标 —— 不是加号。
                                // 所以这一格有图标时画成圆形 + 图标，没有图标（小红书）才画圆角块 + ＋。
                                val inlineIcon = icons.getOrNull(index)
                                // plusSquare = 这一家的中间格固定是「圆角方块 + ＋」，
                                // 哪怕从宿主那儿抓到了图标也不用（小红书那颗怪圆的根因）。
                                val inlineHasIcon = inlineIcon != null && !plusSquare
                                Box(
                                    modifier = iconSizeModifier
                                        .graphicsLayer {
                                            translationY = with(density) {
                                                iconCenterShiftDp.dp.toPx()
                                            }
                                        }
                                        .clip(
                                            if (inlineHasIcon && plusWide) {
                                                // 抖音官方＋是宽形块，裁圆会切掉双色影。
                                                androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
                                            } else if (inlineHasIcon) {
                                                androidx.compose.foundation.shape.CircleShape
                                            } else {
                                                androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                            }
                                        )
                                        // 有图标时图标本身就是完整按钮（闲鱼黄圆+黑字），
                                        // 盒子不再垫品牌色底，否则只剩一圈橙环。
                                        .background(
                                            if (inlineHasIcon) Color.Transparent
                                            else Color(plusTint)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (inlineHasIcon) {
                                        // 原色满幅画：白染会把黄圆和黑字一起染成白盘，
                                        // 卖闲置图标就「不见了」（只剩橙环）。
                                        androidx.compose.foundation.Image(
                                            bitmap = inlineIcon!!,
                                            contentDescription = null,
                                            modifier = iconSizeModifier,
                                            filterQuality = FilterQuality.High
                                        )
                                    }
                                    // 以前这里是一个 Text("+")：字形的加号基线不居中，
                                    // 摆在 26dp 方格里肉眼就是偏下偏左（用户连报了两轮）。
                                    // 现在直接画两根圆头短棒 —— 十字中心就是方格正中心，
                                    // 跟字体、字号、行高都没关系。
                                    else Canvas(modifier = iconSizeModifier) {
                                        val arm = size.minDimension * 0.52f
                                        val thick = size.minDimension * 0.105f
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        drawRoundRect(
                                            color = Color.White,
                                            topLeft = Offset(cx - arm / 2f, cy - thick / 2f),
                                            size = Size(arm, thick),
                                            cornerRadius = CornerRadius(thick / 2f, thick / 2f)
                                        )
                                        drawRoundRect(
                                            color = Color.White,
                                            topLeft = Offset(cx - thick / 2f, cy - arm / 2f),
                                            size = Size(thick, arm),
                                            cornerRadius = CornerRadius(thick / 2f, thick / 2f)
                                        )
                                    }
                                }
                            }
                            val nativeIcon = if (showFill) {
                                fills.getOrNull(index) ?: icons.getOrNull(index)
                            } else {
                                displayIcons.getOrNull(index)
                            }
                            // 选中实心图原图原色完全不动；未选中方式2 只翻黑白灰、
                            // 彩色保留（用户 2026-12-19 选定，21 家同步）。
                            // 文字跟随当前显示那张图标的主色（未选中取翻完后的主色）；
                            // 头像照片没有单一原色，文字退回玻璃内容色，选中靠描边环区分。
                            val isAvatar = avatarFlags.getOrNull(index) == true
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
                            val ink = if (!isAvatar && iconInk != null) Color(iconInk)
                                      else contentColor
                            // icons 为空 = 这个宿主一个真实图标都没取到：
                            // 干脆不画图标，只留文字。以前这里会退回一套通用线稿图标，
                            // 跟原生完全对不上，用户看到的就是「tab 图标都不对」。
                            // 用户明确要求：**只显示原生图标，不要线稿代替**。
                            // 取不到图标就只留文字。
                            if (icons.isNotEmpty() && index != plusInline && nativeIcon != null) {
                                // 陌陌原生选中动画（SVGA 60fps 关键帧缩放）：
                                // 0.759→1.091→1.101→0.974→1.007→1.0，约 1 秒回弹定格。
                                // 只在主层真选中时播，拖动取样层不播。
                                val bounce = remember(index) { Animatable(1f) }
                                LaunchedEffect(isSelected, iconBounceEnabled) {
                                    if (isSelected && iconBounceEnabled && !sampled) {
                                        bounce.snapTo(0.759f)
                                        bounce.animateTo(
                                            1f,
                                            androidx.compose.animation.core.keyframes {
                                                durationMillis = 1000
                                                0.759f at 0
                                                1.091f at 250
                                                1.101f at 333
                                                0.974f at 500
                                                1.007f at 750
                                                1f at 1000
                                            }
                                        )
                                    } else if (!isSelected) {
                                        bounce.snapTo(1f)
                                    }
                                }
                                androidx.compose.foundation.Image(
                                    bitmap = nativeIcon,
                                    contentDescription = null,
                                    modifier = iconSizeModifier
                                        .then(
                                            // 头像选中态描边环（原生 IG 就是这么区分的）
                                            if (isAvatar && (isSelected || sampled)) {
                                                Modifier.border(1.5.dp, ink, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .graphicsLayer {
                                            scaleX = bounce.value
                                            scaleY = bounce.value
                                            translationY = with(density) {
                                                iconCenterShiftDp.dp.toPx()
                                            }
                                        },
                                    // 0.1.22：图标位图现在是按显示尺寸 2 倍以上栅格化的，
                                    // 交给高画质缩放下采样，边缘才不会有锯齿。
                                    filterQuality = FilterQuality.High,
                                    // 原图原色：不加任何 colorFilter。
                                    colorFilter = null
                                )
                            }
                            // 关掉文字标签时不再塞一个空 Text —— 空 Text 照样占 14sp 的行高，
                            // 图标会被顶在上面。没有这个兄弟节点，Column 自然把图标居中。
                            // 0.1.52：带图标的 inline 格（闲鱼「卖闲置」）文字照常显示，
                            // 只有小红书那种纯＋的格子不显示文字。
                            if (label.isNotEmpty()
                                && (index != plusInline || icons.getOrNull(index) != null)
                            ) {
                                // 收起时文字前半程淡出但保留占位：节点摘掉会让
                                // 图标突然跳到列中心；保留占位 + 图标下移补偿，
                                // 图标平滑滑到圆心。图标全空兜底时收起圆里
                                // 选中文字是唯一内容，至少放大到 14sp；其余恒 12sp。
                                val baseLabelSp = if (noIcons) labelTextSizeSp else 12f
                                if (showFill && selectedLabelGradient.size > 1) {
                                    // 选中标签渐变（Instagram 官方图标渐变，左下黄橙→右上紫蓝）。
                                    BasicText(
                                        text = label,
                                        modifier = Modifier.graphicsLayer {
                                            alpha = if (isSelected && noIcons) 1f
                                                else (1f - collapse * 2f).coerceIn(0f, 1f)
                                        },
                                        style = TextStyle(
                                            brush = Brush.linearGradient(
                                                colors = selectedLabelGradient.map { Color(it) },
                                                start = Offset(0f, Float.POSITIVE_INFINITY),
                                                end = Offset(Float.POSITIVE_INFINITY, 0f)
                                            ),
                                            fontSize = (if (isSelected && noIcons)
                                                (baseLabelSp + (14f - baseLabelSp)
                                                    .coerceAtLeast(0f) * collapse)
                                                else baseLabelSp).sp
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible
                                    )
                                } else Text(
                                    text = label,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = if (isSelected && noIcons) 1f
                                            else (1f - collapse * 2f).coerceIn(0f, 1f)
                                    },
                                    fontSize = if (isSelected && noIcons)
                                        (baseLabelSp + (14f - baseLabelSp)
                                            .coerceAtLeast(0f) * collapse).sp
                                        else baseLabelSp.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Visible,
                                    // 这里以前是 Color.Unspecified（交给主题），主题跟系统的深浅色
                                    // 和宿主不一致时会落成和玻璃同色的字 —— 现在直接给 ink。
                                    color = ink
                                )
                            }
                        }
                    }
                }
            }
        }

        // 0.1.37（用户点名）：贴吧 / 小红书的「＋」以前是**画在玻璃上面**的一整块
        // 实色大方块（比一排格子都高），所以看着是「盖在 dock 上」的浮层。
        // 现在它就是一格：画在这一格的内容里（跟图标同一个位置、同一个 26dp 大小），
        // 只在选中 / 拖动时跟着一起亮，形状是原生那颗圆角块 + 白加号。
        // 原生那颗由控制器压掉（见 maskCenterAction），所以不会露出来。

        // 角标（抖音「消息」那种未读数）：压在图标右上角，跟宿主原生位置一致。
        // 以前没有这一层，数字只能在文字底下，看着就是「角标位置不对」。
        if (!fanEnabled && badges.isNotEmpty() && tabsRect.width() > 0 && tabsRect.height() > 0
            && labels.isNotEmpty()
        ) {
            val n = labels.size.coerceAtLeast(1)
            // 容器内边距 4dp（同 LiquidBottomTabs 格中心口径）。
            val pad = with(density) { 4.dp.toPx() }
            val cellW = (tabsRect.width().toFloat() - pad * 2f) / n
            val dot = with(density) { BADGE_HEIGHT_DP.dp.toPx() }
            badges.forEachIndexed { i, count ->
                if (count == 0 || i >= n) return@forEachIndexed
                val iconDp = iconSizes.getOrNull(i)?.takeIf { it > 0f } ?: 24f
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
                    blurEnabled = isBlurEnabled && !hideSurface,
                    label = label,
                    image = if (count == -3) badgeImage else null,
                    dot = count == -1
                )
            }
        }

        // 抖音 / 快手右边那颗独立的＋：跟胶囊用同一套玻璃材质（同一个 backdrop、
        // 同样的模糊 / 折射 / 表面色），颜色取宿主品牌色 —— 用户要的是「同一个玻璃，
        // 但＋默认有颜色」。以前这里是一块实色圆角块，跟玻璃不是一路。
        if (!fanEnabled && plusRect.width() > 0 && plusRect.height() > 0) {
            val tint = if (plusTint != 0) Color(plusTint) else Color(0xFFFE2C55)
            // 用户点名的形状：右边那颗＋要是「圆的」，不是圆角方块。
            // rect 本身就是正方形（宽高都取 plusSize），所以直接用圆形。
            val plusShape: androidx.compose.ui.graphics.Shape =
                if (kotlin.math.abs(plusRect.width() - plusRect.height()) <= 2) {
                    androidx.compose.foundation.shape.CircleShape
                } else {
                    androidx.compose.foundation.shape.RoundedCornerShape(
                        with(density) { (plusRect.height() * 0.5f).toDp() }
                    )
                }
            Box(
                modifier = Modifier
                    // 收起成圆时＋球一并淡出缩小，不留一颗孤球在右边；
                    // 展开时随动画回来。收起过半不再接点击。
                    .graphicsLayer {
                        val a = (1f - collapseProgress * 2f).coerceIn(0f, 1f)
                        alpha = a
                        scaleX = 0.6f + 0.4f * a
                        scaleY = 0.6f + 0.4f * a
                    }
                    .offset(with(density) { plusRect.left.toDp() }, with(density) { plusRect.top.toDp() })
                    .size(
                        with(density) { plusRect.width().toDp() },
                        with(density) { plusRect.height().toDp() }
                    )
                    .then(
                        if (isBlurEnabled && !hideSurface) {
                            Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = { plusShape },
                                effects = {
                                    padding = 40.dp.toPx()
                                    vibrancy()
                                    blur(8.dp.toPx())
                                    lens(
                                        refractionHeight = 24.dp.toPx(),
                                        refractionAmount = 24.dp.toPx()
                                    )
                                },
                                onDrawSurface = {
                                    // 与左边胶囊同一组数：表面 alpha 0.4（见
                                    // liquid/LiquidBottomTabs.kt 的 containerColor）。
                                    drawRect(tint.copy(alpha = 0.4f))
                                }
                            )
                        } else {
                            Modifier.background(
                                tint.copy(alpha = 0.4f),
                                plusShape
                            )
                        }
                    )
                    .clickable(enabled = collapseProgress < 0.5f, onClick = onPlusClick),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // 0.1.50（用户点名抖音）：右边那颗相机图标「太大了」。
                    // 按钮现在和胶囊等高，图标再按满尺寸画就成了贴边的一整块；
                    // 这里给相机单独收一圈（72%），加号保持原比例。
                    // 0.1.51：用户两次说「右边那颗相机太大」。按钮直径上一步已经收到
                    // 胶囊高的 0.86，这里再把线稿收一圈（0.56）—— 视觉上和左边四格齐平、
                    // 不再抢眼。加号保持原比例。
                    val s = size.minDimension * (if (plusCamera) 0.56f else 1f)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    if (plusCamera) {
                        // 纯相机图标：机身 + 顶部取景器 + 镜头，全白线稿，一个字都不写。
                        val stroke = s * 0.072f
                        val bodyW = s * 0.62f
                        val bodyH = s * 0.44f
                        val bodyLeft = cx - bodyW / 2f
                        val bodyTop = cy - bodyH / 2f + s * 0.045f
                        // 顶部取景器（机身正上方的小凸块）
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx - s * 0.115f, bodyTop - s * 0.105f),
                            size = Size(s * 0.23f, s * 0.12f),
                            cornerRadius = CornerRadius(s * 0.035f, s * 0.035f),
                            style = Stroke(width = stroke)
                        )
                        // 机身
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(bodyLeft, bodyTop),
                            size = Size(bodyW, bodyH),
                            cornerRadius = CornerRadius(s * 0.11f, s * 0.11f),
                            style = Stroke(width = stroke)
                        )
                        // 镜头
                        drawCircle(
                            color = Color.White,
                            radius = s * 0.115f,
                            center = Offset(cx, bodyTop + bodyH / 2f),
                            style = Stroke(width = stroke)
                        )
                    } else {
                        // 0.1.58（用户第 6 条）：「快手 dock 右边的『+』符号太大了」。
                        // 按钮（那颗圆）尺寸是按原生底栏等高算的，没问题；大的是**里面那道笔画** ——
                        // 以前画满 0.46 倍直径、还 0.115 粗，在 96dp 的圆里就是一支贴着边的大十字。
                        // 这里单独把这一家的加号收一圈（0.34 / 0.095），圆不动、位置不动。
                        // 抖音走的是相机图标那条分支（plusCamera），完全不受影响。
                        val arm = s * 0.34f
                        val thick = s * 0.095f
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx - arm / 2f, cy - thick / 2f),
                            size = Size(arm, thick),
                            cornerRadius = CornerRadius(thick / 2f, thick / 2f)
                        )
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx - thick / 2f, cy - arm / 2f),
                            size = Size(thick, arm),
                            cornerRadius = CornerRadius(thick / 2f, thick / 2f)
                        )
                    }
                }
            }
        }

        // 右侧竖玻璃条（iPhone Duo 式，用户决定）：点赞/评论/收藏/分享外套
        // 竖向液态玻璃胶囊，参数与 Dock 容器完全一致（vibrancy/blur 8dp/
        // lens 24/24/表面 #FAFAFA|#121212 alpha 0.4）。控件位图在玻璃内
        // 重绘保持清晰；这里不挂 clickable，触摸穿透回原生控件。
        if (!fanEnabled && sideRailRect.width() > 0 && sideRailRect.height() > 0) {
            if (sideRailRegion.width() > 0 && sideRailRegion.height() > 0) {
                Box(
                    modifier = Modifier
                        .offset(
                            with(density) { sideRailRegion.left.toDp() },
                            with(density) { sideRailRegion.top.toDp() }
                        )
                        .size(
                            with(density) { sideRailRegion.width().toDp() },
                            with(density) { sideRailRegion.height().toDp() }
                        )
                        .drawWithContent {
                            if (hostPainter != null && painterOk()) frameTick
                            drawContent()
                        }
                        .layerBackdrop(railBackdrop)
                )
            }
            val railShape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)
            val railSurface = (if (dark) Color(0xFF121212) else Color(0xFFFAFAFA))
                .copy(alpha = 0.4f)
            Box(
                modifier = Modifier
                    .offset(
                        with(density) { sideRailRect.left.toDp() },
                        with(density) { sideRailRect.top.toDp() }
                    )
                    .size(
                        with(density) { sideRailRect.width().toDp() },
                        with(density) { sideRailRect.height().toDp() }
                    )
                    .then(
                        if (isBlurEnabled && !hideSurface) {
                            Modifier.drawBackdrop(
                                backdrop = railBackdrop,
                                shape = { railShape },
                                effects = {
                                    padding = 40.dp.toPx()
                                    vibrancy()
                                    blur(8.dp.toPx())
                                    lens(
                                        refractionHeight = 24.dp.toPx(),
                                        refractionAmount = 24.dp.toPx()
                                    )
                                },
                                onDrawSurface = { drawRect(railSurface) }
                            )
                        } else if (!hideSurface) {
                            Modifier.background(railSurface, railShape)
                        } else Modifier
                    )
            )
            sideRailItemRects.forEachIndexed { i, r ->
                val bmp = sideRailItems.getOrNull(i)
                if (bmp != null && r.width() > 0 && r.height() > 0) {
                    androidx.compose.foundation.Image(
                        bitmap = bmp,
                        contentDescription = null,
                        modifier = Modifier
                            .offset(
                                with(density) { r.left.toDp() },
                                with(density) { r.top.toDp() }
                            )
                            .size(
                                with(density) { r.width().toDp() },
                                with(density) { r.height().toDp() }
                            ),
                        filterQuality = FilterQuality.High
                    )
                }
            }
        }

        // 扇形模式（只抖音）：平时一颗球，点开五个沿弧线散开。
        if (fanEnabled && fanAnchor.width() > 0 && labels.isNotEmpty()) {
            FanDock(
                backdrop = backdrop,
                anchor = fanAnchor,
                open = fanOpen,
                labels = labels,
                icons = displayIcons,
                iconAnchors = iconAnchors,
                selectedIndex = selectedIndex,
                isBlurEnabled = isBlurEnabled,
                hideSurface = hideSurface,
                dark = dark,
                badges = badges,
                badgeTexts = badgeTexts,
                badgeImages = badgeImages,
                plusIndex = plusInline,
                onTabClick = onTabClick,
                onToggle = onFanToggle
            )
        }
    }
}

/**
 * 扇形 Dock（只抖音）。
 *
 * 收起态只有一颗玻璃球贴在右边（就是宿主算好的 anchor）；点它，五个控件以这颗球为圆心
 * 沿一段弧线散开，再点那颗球收回。
 *
 * 为什么这么做：一条横胶囊再怎么透明，也要占掉屏幕最下面一整条 —— 视频、信息流最底下
 * 那一块永远被压着；一颗球只占一个点，挡不住什么，也让「某些页面没收起」不再那么碍事。
 *
 * 性能口径和原来那条胶囊一致：展开动画只在绘制阶段读进度（offset / graphicsLayer 都是
 * 延迟读取，不触发重组），玻璃背景仍然用宿主那一块采样，动画期间一帧都不重采 ——
 * 所以不会出现以前那种「动画走一帧就重截一次背景」的顿感。
 */
@Composable
private fun FanDock(
    backdrop: Backdrop,
    anchor: Rect,
    open: Boolean,
    labels: List<String>,
    icons: List<ImageBitmap?>,
    iconAnchors: List<FloatArray> = emptyList(),
    selectedIndex: Int,
    isBlurEnabled: Boolean,
    hideSurface: Boolean,
    dark: Boolean,
    badges: List<Int>,
    badgeTexts: List<String?> = emptyList(),
    badgeImages: List<ImageBitmap?> = emptyList(),
    /** 哪一格是那颗「＋」（-1 = 没有）。扇形里它就是发布键那颗球。 */
    plusIndex: Int = -1,
    onTabClick: (Int) -> Unit,
    onToggle: () -> Unit
) {
    val density = LocalDensity.current
    val ball = minOf(anchor.width(), anchor.height()).toFloat()
    if (ball <= 0f) return
    val half = ball / 2f
    val cx = anchor.left + anchor.width() / 2f
    val cy = anchor.top + anchor.height() / 2f
    val n = labels.size.coerceAtLeast(1)
    // 展开半径 = 球心到最远那颗球心的距离。1.72 颗球径：相邻两颗之间留一点缝，
    // 不贴着也不至于散到屏幕外面去（抖音这颗球贴在右边，整段弧只往左上走）。
    val reach = ball * 1.72f
    val tint = if (dark) Color(0xFF121212) else Color(0xFFFAFAFA)
    val surfaceInk = if (dark) Color(0xFFEDEDED) else Color(0xFF161616)
    // 扇形＋球底色用抖音官方双色块的粉红原色，不再吃 accent。
    val plusFallback = Color(0xFFFE2C55)
    val shape = CircleShape

    // 展开 / 收回的进度。只在绘制阶段读它，不触发重组。
    val progress = remember { androidx.compose.animation.core.Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) {
        try {
            progress.animateTo(
                targetValue = if (open) 1f else 0f,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 190,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            )
        } catch (_: Throwable) {
        }
    }

    // 内容球：从「正左」到「正上」走四分之一圆，按原生顺序排（首页 … 我）。
    labels.forEachIndexed { index, label ->
        val step = if (n <= 1) 0.0 else 90.0 / (n - 1)
        val rad = Math.toRadians(180.0 + index * step)
        val dx = (reach * kotlin.math.cos(rad)).toFloat()
        val dy = (-reach * kotlin.math.sin(rad)).toFloat()
        // 那一格是「＋」：宿主把它的文字清空了（一排时那一格只画色块），
        // 所以这里不能靠文字认，直接看宿主传进来的下标。
        val isPlus = index == plusIndex
        val isSelected = index == selectedIndex
        val dot = with(density) { BADGE_HEIGHT_DP.dp.toPx() }
        val badge = badges.getOrNull(index) ?: 0

        Box(
            modifier = Modifier
                .offset {
                    val t = progress.value
                    androidx.compose.ui.unit.IntOffset(
                        (cx + dx * t - half).toInt(),
                        (cy + dy * t - half).toInt()
                    )
                }
                .size(with(density) { ball.toDp() })
                .graphicsLayer {
                    val t = progress.value
                    alpha = t
                    scaleX = 0.35f + 0.65f * t
                    scaleY = 0.35f + 0.65f * t
                }
                .then(
                    if (isBlurEnabled && !hideSurface) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { shape },
                            effects = {
                                padding = 40.dp.toPx()
                                vibrancy()
                                blur(8.dp.toPx())
                                lens(
                                    refractionHeight = 24.dp.toPx(),
                                    refractionAmount = 24.dp.toPx()
                                )
                            },
                            onDrawSurface = {
                                if (isPlus) {
                                    drawRect(plusFallback.copy(alpha = if (dark) 0.78f else 0.72f))
                                } else {
                                    drawRect(tint.copy(alpha = 0.4f))
                                }
                            }
                        )
                    } else {
                        Modifier.background(
                            (if (isPlus) plusFallback else tint)
                                .copy(alpha = if (isPlus) 0.8f else 0.3f),
                            shape
                        )
                    }
                )
                // 收起状态下这几颗球是透明的，但透明不等于点不到 ——
                // 必须显式关掉点击，否则用户点到屏幕左上方那一带会莫名其妙切页。
                .clickable(enabled = open) { onTabClick(index) },
            contentAlignment = Alignment.Center
        ) {
            if (isPlus) {
                Text("+", color = Color.White, fontSize = 24.sp, lineHeight = 24.sp)
            } else {
                // 同上：只要原生图标，取不到就不画（不再用线稿顶替）。
                val icon = icons.getOrNull(index)
                if (icon != null) {
                    androidx.compose.foundation.Image(
                        bitmap = icon,
                        contentDescription = label,
                        modifier = Modifier.size(24.dp),
                        // 原图原色，不 tint。
                        colorFilter = null
                    )
                }
            }
            if (badge != 0) {
                val badgeText = if (badge == -2) badgeTexts.getOrNull(index).orEmpty() else ""
                val badgeImage = if (badge == -3) badgeImages.getOrNull(index) else null
                val badgeLabel = when {
                    badge == -2 -> badgeText
                    badge < 0 -> ""
                    badge > 99 -> "99+"
                    else -> badge.toString()
                }
                val badgeW = when {
                    badge == -1 -> with(density) { BADGE_DOT_DP.dp.toPx() }
                    badge == -3 -> with(density) { BADGE_HEIGHT_DP.dp.toPx() }
                    badge == -2 -> dot + with(density) {
                        (badgeLabel.length - 1).coerceAtLeast(0) * BADGE_TEXT_CHAR_DP.dp.toPx()
                    }
                    else -> dot + with(density) {
                        (badgeLabel.length - 1).coerceAtLeast(0) * BADGE_DIGIT_CHAR_DP.dp.toPx()
                    }
                }
                val badgeH = when (badge) {
                    -1 -> with(density) { BADGE_DOT_DP.dp.toPx() }
                    -3 -> with(density) { BADGE_HEIGHT_DP.dp.toPx() }
                    else -> dot
                }
                BadgeRing(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(
                            // 图标 24dp 在球内居中，锚点跟墨迹右上角走：
                            // 角标左边缘压进墨迹右边缘 1/3 角标宽。
                            with(density) {
                                val anchor = iconAnchors.getOrNull(index)
                                (-ball / 2f - 12.dp.toPx()
                                    + 24.dp.toPx() * (anchor?.getOrNull(0) ?: 1f)
                                    + badgeW * (1f - BADGE_OVERLAP_FRACTION)).toDp()
                            },
                            // 墨迹顶边 = (球径 - 24dp) / 2 + 24dp*topFrac，再高出 6dp。
                            with(density) {
                                val anchor = iconAnchors.getOrNull(index)
                                ((ball - 24.dp.toPx()) / 2f
                                    + 24.dp.toPx() * (anchor?.getOrNull(1) ?: 0f)
                                    - BADGE_TOP_LIFT_DP.dp.toPx()).toDp()
                            }
                        )
                        .size(
                            with(density) { badgeW.toDp() },
                            with(density) { badgeH.toDp() }
                        ),
                    backdrop = backdrop,
                    blurEnabled = isBlurEnabled && !hideSurface,
                    label = badgeLabel,
                    image = if (badge == -3) badgeImage else null,
                    dot = badge == -1
                )
            }
        }
    }

    // 基座球：一直在（收起态就是它），展开时变成 ×、点一下收回。
    Box(
        modifier = Modifier
            .offset(with(density) { anchor.left.toDp() }, with(density) { anchor.top.toDp() })
            .size(with(density) { ball.toDp() })
            .then(
                if (isBlurEnabled && !hideSurface) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            padding = 40.dp.toPx()
                            vibrancy()
                            blur(8.dp.toPx())
                            lens(
                                refractionHeight = 24.dp.toPx(),
                                refractionAmount = 24.dp.toPx()
                            )
                        },
                        onDrawSurface = {
                            drawRect(tint.copy(alpha = 0.4f))
                        }
                    )
                } else {
                    Modifier.background(tint.copy(alpha = 0.34f), shape)
                }
            )
            .clickable { onToggle() },
        contentAlignment = Alignment.Center
    ) {
        // 收起态那颗球显示「当前在哪一页」的图标：一眼就知道自己在首页还是消息页。
        val selIdx = if (labels.isEmpty()) 0 else selectedIndex.coerceIn(0, labels.lastIndex)
        val baseIcon = icons.getOrNull(selIdx) ?: icons.firstOrNull()
        if (baseIcon != null) {
            androidx.compose.foundation.Image(
                bitmap = baseIcon,
                contentDescription = "dock",
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { alpha = 1f - progress.value },
                // 原图原色，不 tint。
                colorFilter = null
            )
        }
        // × ：展开时压在上面出现，收回时跟着淡掉。只画两条线，不依赖字体。
        Canvas(
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                    alpha = progress.value
                    rotationZ = 90f * (1f - progress.value)
                }
        ) {
            val pad = size.minDimension * 0.12f
            drawLine(
                color = surfaceInk,
                start = Offset(pad, pad),
                end = Offset(size.width - pad, size.height - pad),
                strokeWidth = size.minDimension * 0.13f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = surfaceInk,
                start = Offset(size.width - pad, pad),
                end = Offset(pad, size.height - pad),
                strokeWidth = size.minDimension * 0.13f,
                cap = StrokeCap.Round
            )
        }
    }
}

/** ComposeView 需要的生命周期 / 状态宿主；抖音的 DecorView 上没有现成的。 */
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
