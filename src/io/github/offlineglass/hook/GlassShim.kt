package io.github.offlineglass.hook

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.aurora.dock.DockPrefs
import io.github.offlineglass.config.GlassConfig
import io.github.offlineglass.hook.adapters.AdapterBarLayout
import io.github.offlineglass.hook.adapters.AdapterNavigationFrame
import io.github.offlineglass.hook.adapters.AppNavigationState
import io.github.offlineglass.hook.adapters.TargetAdapter

/**
 * LiquidTab v2.2.0 框架渲染宿主的 Aurora shim（2026-12-18 抖音 2.2 全移植）。
 *
 * 上游 GlassHostLayout 是 15k 行的自绘玻璃渲染器；Aurora 的 Dock 按用户
 * 定版用 Kyant 玻璃，不搬上游渲染器。抖音适配文件里顶栏/评论玻璃把
 * GlassHostLayout 当材质面板用，这里提供同签名宿主 View：承载子 View、
 * 暴露 config/adapterSelectedIndex 等成员，背景用半透明底色近似玻璃面
 * （无上游折射/模糊材质，属与 2.2 的已知剩余差异）。
 * 底栏本体不经这里渲染，仍是 Aurora Dock。
 */
internal class GlassHostLayout(
    context: Context,
    val config: GlassConfig,
    val slotCount: Int,
    val nonSelectableIndices: Set<Int> = emptySet(),
    val nativeSelectionReliable: Boolean = true,
    val navigationSource: ViewGroup? = null,
    val sliderEnabled: Boolean = true,
    val adapterOverride: TargetAdapter? = null,
) : FrameLayout(context) {

    var adapterSelectedIndex: Int = -1
    var barVisibilityAnimating: Boolean = false
    var barVisibilityTarget: Boolean = true
    private var animatedLayout: AdapterBarLayout? = null
    fun animatedNavigationLayout(): AdapterBarLayout? = animatedLayout
    var collapseProgress: Float = 0f
    fun updateAdapterSlotCount(slots: Int, selected: Int) {
        liveSlotCount = slots.coerceAtLeast(1)
        adapterSelectedIndex = selected
        invalidate()
    }
    val liveBackdropActiveForAdapter: Boolean get() = false

    private var liveSlotCount: Int = slotCount.coerceAtLeast(1)
    private val state: AppNavigationState? = try {
        adapterOverride?.createNavigationState(context, this)
    } catch (t: Throwable) {
        null
    }
    private val dark: Boolean
        get() = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var preDrawRegistered = false
    private val preDraw = android.view.ViewTreeObserver.OnPreDrawListener {
        try {
            state?.onHostFrame(this)
            state?.onHostPreDraw(
                this, navigationSource,
                { adapterSelectedIndex.coerceAtLeast(0) },
                true, resources.displayMetrics.density, height,
                { if (dark) android.graphics.Color.rgb(0x12, 0x12, 0x12)
                  else android.graphics.Color.rgb(0xFA, 0xFA, 0xFA) },
            )
            state?.requestVideoBackdrop(this, true)
        } catch (t: Throwable) {
        }
        true
    }

    init {
        setWillNotDraw(false)
        // 上游 GlassHostLayout 自己按 ownsNavigationTap 设可点；垫片此前
        // 从没设，顶栏面板（侧边栏/频道/搜索）全不可点，原生顶栏又被
        // 上游 suppress 压掉 alpha+clickable，顶部控件点击全死（用户
        // 2026-12-19 真机）。评论玻璃在各自构造后显式 isClickable=false
        // 覆盖，不受影响。
        isClickable = adapterOverride?.ownsNavigationTap == true
        isFocusable = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!preDrawRegistered) {
            viewTreeObserver.addOnPreDrawListener(preDraw)
            preDrawRegistered = true
        }
    }

    override fun onDetachedFromWindow() {
        if (preDrawRegistered) {
            try { viewTreeObserver.removeOnPreDrawListener(preDraw) } catch (t: Throwable) {}
            preDrawRegistered = false
        }
        try { state?.onHostDetached() } catch (t: Throwable) {}
        super.onDetachedFromWindow()
    }

    private fun frame(): AdapterNavigationFrame {
        val slots = liveSlotCount.coerceAtLeast(1)
        val selected = try {
            state?.resolveSelectedIndex(navigationSource, slots)
        } catch (t: Throwable) {
            null
        } ?: adapterSelectedIndex
        if (selected >= 0) adapterSelectedIndex = selected
        val dm = resources.displayMetrics
        return AdapterNavigationFrame(
            context = context,
            extraScale = 1f,
            slotCount = slots,
            width = width,
            height = height,
            slotWidth = if (slots > 0) width.toFloat() / slots else width.toFloat(),
            density = dm.density,
            iconScale = 1f,
            textSize = 12f * dm.scaledDensity,
            scaledDensity = dm.scaledDensity,
            selectedIndex = selected,
            enabledIndices = (0 until slots).filter { it !in nonSelectableIndices },
            iconOnly = config.iconOnly,
            darkGlass = dark,
            accentColor = 0,
        )
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        // 材质面近似：圆角半透明面 + 选中胶囊，再让上游状态画前景
        // （顶栏频道文字/评论控件投影），子 View 照常画在上面。
        val radius = height / 2f
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = if (dark) android.graphics.Color.argb(0x66, 0x12, 0x12, 0x12)
            else android.graphics.Color.argb(0x66, 0xFA, 0xFA, 0xFA)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
        val f = frame()
        if (f.selectedIndex in 0 until f.slotCount && f.slotCount > 1) {
            val slotW = width.toFloat() / f.slotCount
            val inset = 4f * resources.displayMetrics.density
            paint.color = if (dark) android.graphics.Color.argb(0x40, 0xFF, 0xFF, 0xFF)
                else android.graphics.Color.argb(0x40, 0x00, 0x00, 0x00)
            canvas.drawRoundRect(
                f.selectedIndex * slotW + inset, inset,
                (f.selectedIndex + 1) * slotW - inset, height - inset,
                radius, radius, paint,
            )
        }
        try {
            state?.draw(canvas, f)
        } catch (t: Throwable) {
        }
        super.dispatchDraw(canvas)
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (!isClickable) return super.onTouchEvent(event)
        if (event.actionMasked == android.view.MotionEvent.ACTION_UP && width > 0) {
            val slots = liveSlotCount.coerceAtLeast(1)
            val index = (event.x / width * slots).toInt().coerceIn(0, slots - 1)
            if (index !in nonSelectableIndices) {
                val handled = try {
                    state?.performTap(this, navigationSource, index, slots) == true
                } catch (t: Throwable) {
                    false
                }
                if (handled) {
                    adapterSelectedIndex = index
                    invalidate()
                }
                return true
            }
        }
        // 可点面板整段手势都吃下：DOWN 不吃，UP 就送不到这里。
        return true
    }

    fun refreshAnimatedBarGeometry() {
        requestLayout()
        invalidate()
    }

    fun clearLiveBackdropForAdapter() {
        invalidate()
    }
}

/** 上游系统导航栏沉浸入口：Aurora 控制器每轮自己设透明，这里留空。 */
internal object GlassInstaller {
    fun ensureNavigationBarImmersion(activity: Activity?) {
    }

    fun setNavigationBarImmersion(activity: Activity?, immersed: Boolean) {
    }
}

/**
 * 上游配置读取的 Aurora 映射：enabled 跟 Aurora 总开关+抖音开关走，
 * 其余字段用 GlassConfig 默认值（顶栏开、分离搜索关、收起开等上游默认）。
 */
internal object HookConfigReader {

    class StartupSnapshot(
        val enabled: Boolean,
        val liquidGlassEnabled: Boolean,
        val detachedPublish: Boolean,
        val blurRadius: Float,
    )

    @Volatile
    var auroraEnabled: Boolean = true

    fun read(context: Context, packageName: String): GlassConfig {
        val enabled = try {
            DockPrefs.enabled(context) && DockPrefs.hostEnabled(context, packageName)
        } catch (t: Throwable) {
            auroraEnabled
        }
        return GlassConfig(enabled = enabled)
    }

    fun startupSnapshot(packageName: String): StartupSnapshot? {
        val config = GlassConfig(enabled = auroraEnabled)
        return StartupSnapshot(
            enabled = config.enabled,
            liquidGlassEnabled = config.liquidGlassEnabled,
            detachedPublish = config.detachedPublish,
            blurRadius = config.blurRadius,
        )
    }
}
