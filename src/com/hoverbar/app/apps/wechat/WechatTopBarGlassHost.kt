package com.hoverbar.app.apps.wechat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.DefaultCameraDistance
import androidx.compose.ui.graphics.DefaultShadowColor
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import kotlin.math.roundToInt

/**
 * 微信「微信 / 通讯录 / 发现」三个主界面顶栏的玻璃层（2026-12-22 用户定）。
 *
 * 只做两件事：顶栏背景渐进模糊 + 原生按键换 Miuix 玻璃按键。
 * 标题、图标、按键位置、点击全部还是微信原生的 —— 这一层插在原生顶栏
 * 容器的最底层（index 0），并且 [dispatchTouchEvent] 恒返回 false，
 * 一个触摸事件都不吃，点击照旧落到原生按键上。
 *
 * 顶栏、按键全部用 Miuix 官方 [GlassTopAppBar] / [GlassIconButton]，
 * 参数走官方默认（GlassTopAppBarDefaults），不另估数值。
 * 模糊的底是 [StripBackdrop]：控制器每拍把顶栏下面真实滚过的内容
 * 抓成一帧位图送进来，官方渐进模糊拿它当采样源 —— 不是实色冒充。
 */
class WechatTopBarGlassHost(context: Context) : FrameLayout(context) {

    val inner = ComposeView(context)

    /** 当前格内容有没有滚到顶栏下面（Miuix 用它驱动模糊带与按键玻璃的渐入淡出）。 */
    var scrolled by mutableStateOf(false)

    /** 微信当前深浅色：玻璃材质与模糊带底色跟微信自己的主题走。 */
    var dark by mutableStateOf(false)

    /** 顶栏容器高度（px），0 表示还没量到。 */
    var barHeightPx by mutableStateOf(0)

    /** 原生按键在顶栏容器坐标系里的矩形（按原生位置铺玻璃钮，不新增、不挪位）。 */
    var buttonRects by mutableStateOf(emptyList<Rect>())

    /** 顶栏下面真实滚过内容的采样帧。 */
    var strip by mutableStateOf<ImageBitmap?>(null)

    @Volatile
    var broken = false
        private set

    /** 最近一次出错位置+原因（控制器打日志用，不再只剩一句「挂不上」）。 */
    @Volatile
    var brokenReason: String = ""
        private set

    /** 自带 Recomposer 反射挂上没有（false=退回宿主 lifecycle 路）。 */
    @Volatile
    var recomposerAttached: Boolean = false
        private set

    /** 官方组件实际来采过几次样 / 其中带 layerBlock（模糊效果）几次。 */
    @Volatile
    var backdropDraws: Int = 0
    @Volatile
    var backdropLayerBlocks: Int = 0

    var onBroken: ((String, Throwable) -> Unit)? = null

    private val owner = HostLifecycleOwner()
    private val recomposer = Recomposer(AndroidUiDispatcher.Main)
    private val recomposerScope = CoroutineScope(AndroidUiDispatcher.Main + Job())

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        // 这一层只负责画，不参与命中：所有触摸直接穿透给原生顶栏。
        isClickable = false
        isFocusable = false
        // 正规挂载（照 IsoOverlay/SafeComposeHost，2026-12-22 真机日志
        // 03:12:42 实证：IllegalStateException: ViewTreeLifecycleOwner
        // not found from DecorView[LauncherUI]，玻璃整层挂不上）。
        // 微信 DecorView 上没有现成 owner，ComposeView attach 时往上
        // 找 Lifecycle/SavedState/ViewModel 三个 owner，找不到就抛。
        // 以前只给 inner 挂了两个、没挂外层、也没有 ViewModelStore
        // owner；现在外层+inner 三个全挂、挂在 addView 之前，
        // 控制器还会把同一套挂到包顶栏的壳上（installOwners）。
        installOwners(this)
        installOwners(inner)
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        inner.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        owner.resume()
        recomposerAttached = attachRecomposer()
        if (recomposerAttached) {
            recomposerScope.launch { recomposer.runRecomposeAndApplyChanges() }
        } else {
            // 反射没挂上不静默：记原因，退回上面那套 owner 路
            // （同 IsoOverlay 回退口径），控制器日志能分清是哪条路。
            brokenReason = "recomposer-reflect-failed"
            runCatching { recomposer.cancel() }
            runCatching { recomposerScope.cancel() }
        }
        guarded("setContent") {
            inner.setContent {
                MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
                    TopBarGlass(
                        scrolled = scrolled,
                        barHeightPx = barHeightPx,
                        buttonRects = buttonRects,
                        host = this,
                    )
                }
            }
        }
    }

    /** 换采样帧。传进来的位图由控制器负责回收，这里只做展示。 */
    fun setStrip(bitmap: android.graphics.Bitmap?) {
        // 位图是复用的同一张：内容变了要重画，但别每拍都换 State 触发重组。
        val bmp = bitmap?.takeIf { !it.isRecycled }
        stripBitmap = bmp
        val next = bmp?.let { runCatching { it.asImageBitmap() }.getOrNull() }
        if (next !== strip) strip = next
        guarded("invalidate") { invalidate() }
    }

    private var stripBitmap: android.graphics.Bitmap? = null

    /** 把同一套 owner 挂到指定 View（控制器包顶栏的壳）上。 */
    fun installOwners(view: View) {
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        view.setViewTreeViewModelStoreOwner(owner)
    }

    fun release() {
        runCatching { owner.destroy() }
        runCatching { recomposer.cancel() }
        runCatching { recomposerScope.cancel() }
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        guarded("measure") { super.onMeasure(widthMeasureSpec, heightMeasureSpec) }
        if (broken) setMeasuredDimension(0, 0)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        guarded("layout") { super.onLayout(changed, left, top, right, bottom) }
    }

    override fun dispatchDraw(canvas: Canvas) {
        guarded("draw") { super.dispatchDraw(canvas) }
    }

    private fun guarded(where: String, block: () -> Unit) {
        if (broken) return
        try {
            block()
        } catch (t: Throwable) {
            broken = true
            brokenReason = where + ": " + t
            runCatching { onBroken?.invoke(where, t) }
        }
    }

    /**
     * 把自带的 Recomposer 挂到 ComposeView 上（同抖音隔离渲染器接法）。
     *
     * 微信的 DecorView 上没有 ViewTreeLifecycleOwner，ComposeView attach 时
     * 找不到 windowRecomposer 会直接抛；给它一个自己的 Recomposer 就不依赖
     * 宿主那棵树。反射失败就安静回退，不让整层玻璃因为一个字段而不出现。
     */
    private fun attachRecomposer(): Boolean = try {
        val field = androidx.compose.ui.platform.AbstractComposeView::class.java
            .getDeclaredField("parentContext")
        field.isAccessible = true
        field.set(inner, recomposer)
        true
    } catch (t: Throwable) {
        brokenReason = "parentContext: " + t
        false
    }
}

/**
 * 官方顶栏 + 官方玻璃按键。
 *
 * 顶栏本身不画标题、不画图标（[GlassTopAppBar] 的 navigationIcon/actions 传空）：
 * 标题和图标留在原生，玻璃层只铺在它们下面。按键用 [GlassIconButton] 按原生
 * 位置一颗颗摆，内容留空 —— 画出来就是官方玻璃钮，原生图标在它上面。
 */
@Composable
private fun TopBarGlass(
    scrolled: Boolean,
    barHeightPx: Int,
    buttonRects: List<Rect>,
    host: WechatTopBarGlassHost,
) {
    // 采样层只建一次：官方渐进模糊靠 layerBlock 在这层上施加效果，
    // 每帧新建 layer 会让模糊效果跟着重建、还白烧一层纹理。
    val layer = rememberGraphicsLayer()
    val backdrop = remember(host, layer) { StripBackdrop(host, layer) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val barHeightDp = with(density) { barHeightPx.toDp() }
    Box(Modifier.fillMaxSize()) {
        if (barHeightPx > 0) {
            GlassTopAppBar(
                title = "",
                isContentScrolled = scrolled,
                modifier = Modifier.fillMaxWidth().height(barHeightDp),
                expandable = false,
                progressiveBlur = true,
                backdrop = backdrop,
                defaultWindowInsetsPadding = false,
                navigationIcon = {},
                actions = {},
            )
            // 原生按键位置铺官方玻璃钮：内容留空，图标仍是原生那颗。
            // 玻璃钮在 GlassTopAppBar 外单独用时 floating 恒 true
            // （官方默认），不按滚动门控回顶也一直是玻璃、回不了原生；
            // 只在滚动时铺，回顶撤掉恢复原生按键。
            if (scrolled) buttonRects.forEach { r ->
                val side = with(density) { r.height().coerceAtLeast(r.width()).toDp() }
                Box(
                    Modifier
                        .offset(
                            x = with(density) { r.left.toDp() },
                            y = with(density) { r.top.toDp() },
                        )
                        .size(side)
                ) {
                    GlassIconButton(onClick = {}, backdrop = backdrop) { }
                }
            }
        }
    }
}

/**
 * 把控制器采到的真实内容帧交给官方渐进模糊当采样源。
 *
 * layerBlock 必须施加（2026-12-22 审计）：官方 GlassTopAppBar /
 * GlassIconButton 的渐进模糊/玻璃效果就是通过 layerBlock 在
 * GraphicsLayer 上设的（模糊半径、材质），以前这里直接 drawImage
 * 把它丢掉 —— 采到的内容就算画出来也是锐利原图、没有模糊，
 * 看着就是「顶栏玻璃没生效」。现在照官方 LayerBackdrop 的路：
 * 先把采样帧录进 layer 并施加 layerBlock，再 drawLayer。
 * 同一帧内顶栏和几颗按键先后 record→draw，顺序执行不串。
 */
private class StripBackdrop(
    private val host: WechatTopBarGlassHost,
    private val layer: GraphicsLayer,
) : Backdrop {

    override val isCoordinatesDependent: Boolean get() = false

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        host.backdropDraws++
        if (layerBlock != null) host.backdropLayerBlocks++
        val image = host.strip ?: return
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w <= 0 || h <= 0) return
        if (layerBlock == null) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w, h),
                filterQuality = FilterQuality.Low,
            )
            return
        }
        // layerBlock 的接收者是 GraphicsLayerScope（官方 Backdrop 接口），
        // 不能在 record 的 DrawScope 里直接调用；先用捕获 scope 接住它
        // 设的 renderEffect/alpha，再施加到 layer 上（模糊就走 renderEffect）。
        val capture = LayerBlockCapture(size, density)
        layerBlock(capture)
        layer.alpha = capture.alpha
        layer.renderEffect = capture.renderEffect
        layer.record(density, layoutDirection, IntSize(w, h)) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w, h),
                filterQuality = FilterQuality.Low,
            )
        }
        drawLayer(layer)
    }
}

/** 接住官方 layerBlock 设值的 GraphicsLayerScope（默认值照官方 InverseLayerScope）。 */
private class LayerBlockCapture(
    override var size: Size,
    density: Density,
) : GraphicsLayerScope {
    override var density: Float = density.density
    override var fontScale: Float = density.fontScale
    override var scaleX: Float = 1f
    override var scaleY: Float = 1f
    override var alpha: Float = 1f
    override var translationX: Float = 0f
    override var translationY: Float = 0f
    override var shadowElevation: Float = 0f
    override var ambientShadowColor: Color = DefaultShadowColor
    override var spotShadowColor: Color = DefaultShadowColor
    override var rotationX: Float = 0f
    override var rotationY: Float = 0f
    override var rotationZ: Float = 0f
    override var cameraDistance: Float = DefaultCameraDistance
    override var transformOrigin: TransformOrigin = TransformOrigin.Center
    override var shape: Shape = RectangleShape
    override var clip: Boolean = false
    override var renderEffect: RenderEffect? = null
    override var blendMode: BlendMode = BlendMode.SrcOver
    override var colorFilter: ColorFilter? = null
    override var compositingStrategy: CompositingStrategy = CompositingStrategy.Auto
}

/**
 * ComposeView 需要的生命周期 / 状态 / ViewModel 宿主；微信
 * DecorView 上没有现成的（2026-12-22 真机日志 03:12:42：
 * ViewTreeLifecycleOwner not found from DecorView[LauncherUI]）。
 * 三个 owner 一套齐，照 IsoOverlay 的 OverlayLifecycleOwner 口径。
 */
private class HostLifecycleOwner : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    override val viewModelStore: ViewModelStore get() = store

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
        runCatching { store.clear() }
    }
}

/** 给控制器用的一行诊断；Kotlin 侧不直接依赖 Glass，交给调用方决定。 */
internal fun View.logTag(): String = javaClass.simpleName
