// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.graphics

import androidx.compose.runtime.Composable
import com.nexrism.meadowcompose.icon.MeadowIcon
import com.nexrism.meadowcompose.image.ImageSource
import com.nexrism.meadowcompose.layout.Layout
import com.nexrism.meadowcompose.layout.MeasurePolicy
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.drawBehind
import com.nexrism.meadowcompose.text.TextLayout
import com.nexrism.meadowcompose.text.TextMeasurer
import com.nexrism.meadowcompose.text.TextStyle
import com.nexrism.meadowcompose.unit.Density
import com.nexrism.meadowcompose.unit.Dp
import org.joml.Matrix3x2f
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Free drawing with its own size. The size comes from [modifier]. */
@Composable
fun Canvas(modifier: Modifier, draw: DrawScope.() -> Unit) = Layout(modifier.drawBehind(draw), CanvasPolicy)

private val CanvasPolicy = MeasurePolicy { _, constraints -> layout(constraints.minWidth, constraints.minHeight) }

/**
 * Draws into one element. Positions are physical pixels from the element's top left corner; use `4.dp.toPx()` for
 * lengths that should follow the UI scale. State read here is always current, because drawing happens every frame.
 */
class DrawScope internal constructor(
	internal val renderer: Renderer,
	private val left: Int,
	private val top: Int,
	private val intWidth: Int,
	private val intHeight: Int,
	private val content: () -> Unit,
) : Density {
	override val pxPerDp: Float get() = renderer.pxPerDp
	val width: Float get() = intWidth.toFloat()
	val height: Float get() = intHeight.toFloat()
	internal val originX: Float get() = left.toFloat()
	internal val originY: Float get() = top.toFloat()

	/** Draws the element's own content. Only useful in `drawWithContent` and custom draw modifiers. */
	fun drawContent() = content()

	private fun radii(shape: Shape, w: Float, h: Float): FloatArray {
		val limit = minOf(w, h) / 2
		fun px(radius: Dp) = radius.toPx().coerceIn(0f, limit)
		return floatArrayOf(px(shape.topLeft), px(shape.topRight), px(shape.bottomRight), px(shape.bottomLeft))
	}

	fun drawRect(color: Color, x: Float = 0f, y: Float = 0f, width: Float = this.width, height: Float = this.height, shape: Shape = Shape.Rectangle) =
		drawRect(Brush.Solid(color), x, y, width, height, shape)

	fun drawRect(brush: Brush, x: Float = 0f, y: Float = 0f, width: Float = this.width, height: Float = this.height, shape: Shape = Shape.Rectangle) =
		renderer.box(brush, left + x, top + y, width, height, radii(shape, width, height), 0f)

	/** Outlines a box just inside its edge. */
	fun drawBorder(brush: Brush, thickness: Dp, x: Float = 0f, y: Float = 0f, width: Float = this.width, height: Float = this.height, shape: Shape = Shape.Rectangle) {
		val stroke = thickness.toLinePx()
		if (stroke > 0) renderer.box(brush, left + x, top + y, width, height, radii(shape, width, height), stroke.toFloat())
	}

	/** A soft shadow around the element, left out where the element itself is. */
	fun drawShadow(color: Color, blur: Dp, shape: Shape = Shape.Rectangle, offsetX: Dp = Dp.Zero, offsetY: Dp = Dp.Zero) =
		renderer.shadow(
			color, left.toFloat(), top.toFloat(), width, height, radii(shape, width, height).max(), blur.toPx() / 2,
			offsetX.toPx(), offsetY.toPx(),
		)

	fun drawCircle(color: Color, centerX: Float, centerY: Float, radius: Float) = drawCircle(Brush.Solid(color), centerX, centerY, radius)
	fun drawCircle(brush: Brush, centerX: Float, centerY: Float, radius: Float) =
		renderer.box(brush, left + centerX - radius, top + centerY - radius, radius * 2, radius * 2, FloatArray(4) { radius }, 0f)

	fun drawRing(color: Color, centerX: Float, centerY: Float, radius: Float, thickness: Float) =
		renderer.box(Brush.Solid(color), left + centerX - radius, top + centerY - radius, radius * 2, radius * 2, FloatArray(4) { radius }, thickness)

	fun drawLine(color: Color, x0: Float, y0: Float, x1: Float, y1: Float, thickness: Float, roundEnds: Boolean = true) =
		renderer.line(color, left + x0, top + y0, left + x1, top + y1, thickness, roundEnds)

	/** Fills [path], or outlines it if [strokeWidth] is given (in pixels). [scale] turns path units into pixels. */
	fun drawPath(path: Path, color: Color, x: Float = 0f, y: Float = 0f, scale: Float = 1f, strokeWidth: Float? = null) {
		val contours = path.flatten(scale)
		if (contours.isEmpty()) return
		var minX = Float.MAX_VALUE
		var minY = Float.MAX_VALUE
		var maxX = -Float.MAX_VALUE
		var maxY = -Float.MAX_VALUE
		for (contour in contours) for (i in contour.points.indices step 2) {
			minX = minOf(minX, contour.points[i])
			maxX = maxOf(maxX, contour.points[i])
			minY = minOf(minY, contour.points[i + 1])
			maxY = maxOf(maxY, contour.points[i + 1])
		}
		val margin = (strokeWidth ?: 0f) / 2 + 1
		val l = floor(minX - margin)
		val t = floor(minY - margin)
		val w = ceil(maxX + margin - l).toInt()
		val h = ceil(maxY + margin - t).toInt()
		val region = MaskAtlas.mask(listOf(path.cacheKey(), scale, strokeWidth), w, h) {
			MaskCanvas(w, h).also { it.draw(contours, strokeWidth, -l, -t) }.toBytes()
		} ?: return
		renderer.mask(region, left + x + l, top + y + t, w.toFloat(), h.toFloat(), color)
	}

	fun drawImage(image: ImageSource, x: Float = 0f, y: Float = 0f, width: Float = this.width, height: Float = this.height, tint: Color = Color.White) =
		image.draw(renderer, left + x, top + y, width, height, tint)

	/** Draws text measured with [com.nexrism.meadowcompose.text.TextMeasurer]. */
	fun drawText(text: TextLayout, color: Color, x: Float = 0f, y: Float = 0f) = text.draw(renderer, left + x, top + y, color)

	/** Measures and draws [text], white unless [style] has a color. Measurements are cached, so this is fine to call every frame. */
	fun drawText(text: String, style: TextStyle = TextStyle(), x: Float = 0f, y: Float = 0f) =
		drawText(with(TextMeasurer) { measure(text, style) }, style.color.orElse(Color.White), x, y)

	/** Draws [icon] in a square of [size] pixels. */
	fun drawIcon(icon: MeadowIcon, size: Float, x: Float = 0f, y: Float = 0f, tint: Color = Color.White) {
		val px = size.roundToInt()
		icon.region(px, px)?.let { renderer.mask(it, left + x, top + y, px.toFloat(), px.toFloat(), tint) }
	}

	fun withAlpha(alpha: Float, block: () -> Unit) {
		val old = renderer.alpha
		renderer.alpha = old * alpha.coerceIn(0f, 1f)
		if (renderer.alpha > 0f) block()
		renderer.alpha = old
	}

	/** Clips to the element's own box. For uneven corners the largest radius is used everywhere. */
	fun withClip(shape: Shape = Shape.Rectangle, block: () -> Unit) =
		renderer.clipped(left.toFloat(), top.toFloat(), width, height, radii(shape, width, height).max(), block)

	/** Moves, scales and rotates (clockwise) what [block] draws, around the element's center. */
	fun withTransform(translateX: Float = 0f, translateY: Float = 0f, scale: Float = 1f, degrees: Float = 0f, block: () -> Unit) {
		if (translateX == 0f && translateY == 0f && scale == 1f && degrees == 0f) return block()
		val old = renderer.transform
		val cx = left + width / 2
		val cy = top + height / 2
		renderer.transform = (if (old == null) Matrix3x2f() else Matrix3x2f(old)).translate(cx + translateX, cy + translateY)
			.apply { if (degrees != 0f) rotate(degrees * PI.toFloat() / 180f) }
			.scale(scale).translate(-cx, -cy)
		block()
		renderer.transform = old
	}
}
