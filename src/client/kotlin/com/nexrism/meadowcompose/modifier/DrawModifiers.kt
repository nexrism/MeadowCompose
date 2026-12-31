// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.modifier

import com.nexrism.meadowcompose.graphics.Brush
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.DrawScope
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp

fun Modifier.background(color: Color, shape: Shape = Shape.Rectangle): Modifier = background(Brush.Solid(color), shape)
fun Modifier.background(brush: Brush, shape: Shape = Shape.Rectangle): Modifier = then(BackgroundModifier(brush, shape))

/** A border drawn inside the element's edge, on top of its content. It never gets thinner than one physical pixel. */
fun Modifier.border(width: Dp, color: Color, shape: Shape = Shape.Rectangle): Modifier = border(width, Brush.Solid(color), shape)
fun Modifier.border(width: Dp, brush: Brush, shape: Shape = Shape.Rectangle): Modifier = then(BorderModifier(width, brush, shape))

/** A soft shadow behind the element. It is not drawn under the element, so translucent panels keep their color. */
fun Modifier.shadow(blur: Dp, color: Color = Color(0x80000000), shape: Shape = Shape.Rectangle, offsetX: Dp = 0.dp, offsetY: Dp = 0.dp): Modifier =
	then(ShadowModifier(blur, color, shape, offsetX, offsetY))

/** Cuts off everything outside [shape], with smooth corners. Input outside the element's box is ignored too. */
fun Modifier.clip(shape: Shape = Shape.Rectangle): Modifier = then(ClipModifier(shape))

fun Modifier.alpha(alpha: Float): Modifier = alpha { alpha }

/** Reads the alpha while drawing, so animating it does not recompose. */
fun Modifier.alpha(alpha: () -> Float): Modifier = then(AlphaModifier(alpha))

/** Scales the drawing around its center. Layout and input keep the original size. */
fun Modifier.scale(scale: () -> Float): Modifier = then(ScaleModifier(scale))

/** Rotates the drawing around its center, clockwise. Layout and input keep the original box. */
fun Modifier.rotate(degrees: () -> Float): Modifier = then(RotateModifier(degrees))

/** Draws custom graphics behind the content. */
fun Modifier.drawBehind(draw: DrawScope.() -> Unit): Modifier = drawWithContent {
	draw()
	drawContent()
}

/** Replaces the drawing. Call [DrawScope.drawContent] where the content should appear. */
fun Modifier.drawWithContent(draw: DrawScope.() -> Unit): Modifier = then(CustomDrawModifier(draw))

private data class BackgroundModifier(val brush: Brush, val shape: Shape) : DrawModifier {
	override fun DrawScope.draw() {
		drawRect(brush, shape = shape)
		drawContent()
	}
}

private data class BorderModifier(val width: Dp, val brush: Brush, val shape: Shape) : DrawModifier {
	override fun DrawScope.draw() {
		drawContent()
		drawBorder(brush, this@BorderModifier.width, shape = shape)
	}
}

private data class ShadowModifier(val blur: Dp, val color: Color, val shape: Shape, val dx: Dp, val dy: Dp) : DrawModifier {
	override fun DrawScope.draw() {
		drawShadow(color, blur, shape, dx, dy)
		drawContent()
	}
}

/** Marker for modifiers that also cut off pointer input. */
internal interface ClipsInput

private data class ClipModifier(val shape: Shape) : DrawModifier, ClipsInput {
	override fun DrawScope.draw() = withClip(shape) { drawContent() }
}

private class AlphaModifier(val alpha: () -> Float) : DrawModifier {
	override fun DrawScope.draw() = withAlpha(alpha()) { drawContent() }
}

private class ScaleModifier(val scale: () -> Float) : DrawModifier {
	override fun DrawScope.draw() = withTransform(scale = scale()) { drawContent() }
}

private class RotateModifier(val degrees: () -> Float) : DrawModifier {
	override fun DrawScope.draw() = withTransform(degrees = degrees()) { drawContent() }
}

private class CustomDrawModifier(val draw: DrawScope.() -> Unit) : DrawModifier {
	override fun DrawScope.draw() = this@CustomDrawModifier.draw(this)
}
