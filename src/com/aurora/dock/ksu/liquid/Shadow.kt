// Adapted from Kyant0/AndroidLiquidGlass — https://github.com/Kyant0/AndroidLiquidGlass (Apache 2.0).
// Kyant Shadow defaults: radius 24dp, offset (0, radius/6), black alpha 0.1;
// LiquidBottomTabs uses Shadow(alpha = pressProgress).
// miuix drawBackdrop has no shadow parameter, so this is a standalone modifier
// (same approach as the local InnerShadow).

package com.aurora.dock.ksu.liquid

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

@Immutable
data class Shadow(
    val radius: Dp = 24.dp,
    val offset: DpOffset = DpOffset(0.dp, radius / 6f),
    val color: Color = Color.Black.copy(alpha = 0.1f),
    val alpha: Float = 1f,
    val blendMode: BlendMode = BlendMode.SrcOver,
) {
    companion object {
        @Stable
        val Default: Shadow = Shadow()
    }
}

fun Modifier.shadow(
    shape: Shape,
    shadow: () -> Shadow?,
): Modifier = this then ShadowElement(shape, shadow)

private class ShadowElement(
    val shape: Shape,
    val shadow: () -> Shadow?,
) : ModifierNodeElement<ShadowNode>() {

    override fun create(): ShadowNode = ShadowNode(shape, shadow)

    override fun update(node: ShadowNode) {
        node.shape = shape
        node.shadow = shadow
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "shadow"
        properties["shape"] = shape
        properties["shadow"] = shadow
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ShadowElement) return false
        if (shape != other.shape) return false
        if (shadow != other.shadow) return false
        return true
    }

    override fun hashCode(): Int {
        var result = shape.hashCode()
        result = 31 * result + shadow.hashCode()
        return result
    }
}

private class ShadowNode(
    var shape: Shape,
    var shadow: () -> Shadow?,
) : Modifier.Node(), DrawModifierNode {

    override val shouldAutoInvalidate: Boolean = false

    private var shadowLayer: GraphicsLayer? = null
    private val paint = Paint()
    private var prevRadius = Float.NaN

    override fun ContentDrawScope.draw() {
        val shadow = shadow() ?: return drawContent()
        val layer = shadowLayer ?: return drawContent()

        val radius = shadow.radius.toPx()
        val offsetX = shadow.offset.x.toPx()
        val offsetY = shadow.offset.y.toPx()
        val shadowSize = IntSize(
            ceil(size.width + radius * 4f + offsetX).toInt(),
            ceil(size.height + radius * 4f + offsetY).toInt()
        )
        val density: Density = this
        val outline = shape.createOutline(size, layoutDirection, density)

        paint.color = shadow.color
        layer.alpha = shadow.alpha
        layer.blendMode = shadow.blendMode
        if (prevRadius != radius) {
            layer.renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Decal) else null
            prevRadius = radius
        }

        layer.record(shadowSize) {
            translate(radius * 2f + offsetX, radius * 2f + offsetY) {
                val canvas = drawContext.canvas
                canvas.drawOutline(outline, paint)
                canvas.translate(-offsetX, -offsetY)
                canvas.drawOutline(outline, ShadowMaskPaint)
                canvas.translate(offsetX, offsetY)
            }
        }

        translate(-radius * 2f, -radius * 2f) {
            drawLayer(layer)
        }

        drawContent()
    }

    override fun onAttach() {
        shadowLayer = requireGraphicsContext().createGraphicsLayer().apply {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }

    override fun onDetach() {
        shadowLayer?.let { layer ->
            requireGraphicsContext().releaseGraphicsLayer(layer)
            shadowLayer = null
        }
    }
}

private val ShadowMaskPaint: Paint = Paint().apply {
    blendMode = BlendMode.Clear
}
