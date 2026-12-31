// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.modifier

import com.nexrism.meadowcompose.layout.Measurable
import com.nexrism.meadowcompose.layout.MeasureResult
import com.nexrism.meadowcompose.layout.MeasureScope
import com.nexrism.meadowcompose.node.Coord
import com.nexrism.meadowcompose.unit.Constraints
import com.nexrism.meadowcompose.unit.Density
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp
import kotlin.math.roundToInt

/** Preferred size. The parent's limits still win. */
fun Modifier.size(size: Dp): Modifier = size(size, size)
fun Modifier.size(width: Dp, height: Dp): Modifier = sizeIn(width, width, height, height)
fun Modifier.width(width: Dp): Modifier = sizeIn(minWidth = width, maxWidth = width)
fun Modifier.height(height: Dp): Modifier = sizeIn(minHeight = height, maxHeight = height)

fun Modifier.sizeIn(
	minWidth: Dp = Dp.Unspecified,
	maxWidth: Dp = Dp.Unspecified,
	minHeight: Dp = Dp.Unspecified,
	maxHeight: Dp = Dp.Unspecified,
): Modifier = then(SizeModifier(minWidth, maxWidth, minHeight, maxHeight))

/** Takes a [fraction] of the available space. Does nothing along an axis that scrolls, because that space is endless. */
fun Modifier.fillMaxSize(fraction: Float = 1f): Modifier = then(FillModifier(fraction, fraction))
fun Modifier.fillMaxWidth(fraction: Float = 1f): Modifier = then(FillModifier(fraction, null))
fun Modifier.fillMaxHeight(fraction: Float = 1f): Modifier = then(FillModifier(null, fraction))

/** Sizes the element to width / height = [ratio], as large as the available space allows. */
fun Modifier.aspectRatio(ratio: Float): Modifier = then(AspectModifier(ratio))

fun Modifier.padding(all: Dp): Modifier = padding(all, all, all, all)
fun Modifier.padding(horizontal: Dp = 0.dp, vertical: Dp = 0.dp): Modifier = padding(horizontal, vertical, horizontal, vertical)
fun Modifier.padding(left: Dp = 0.dp, top: Dp = 0.dp, right: Dp = 0.dp, bottom: Dp = 0.dp): Modifier = then(PaddingModifier(left, top, right, bottom))

/** Moves the element without affecting its neighbors. */
fun Modifier.offset(x: Dp = 0.dp, y: Dp = 0.dp): Modifier = then(OffsetModifier(x, y))

/** Like [offset], but reads the offset during layout, so animating it does not recompose. */
fun Modifier.offset(offset: Density.() -> Pair<Dp, Dp>): Modifier = then(LazyOffsetModifier(offset))

/** Reports the element's window position, in physical pixels, whenever layout runs. */
fun Modifier.onPlaced(onPlaced: (PlacedBounds) -> Unit): Modifier = then(PlacedElement(onPlaced))

/** A position and size in window pixels. */
data class PlacedBounds(val x: Int, val y: Int, val width: Int, val height: Int)

internal interface PlacedCallback {
	fun report(coord: Coord)
}

internal class PlacedElement(private val onPlaced: (PlacedBounds) -> Unit) : Modifier.Element, PlacedCallback {
	override fun report(coord: Coord) = onPlaced(PlacedBounds(coord.absX, coord.absY, coord.width, coord.height))
}

private data class SizeModifier(val minWidth: Dp, val maxWidth: Dp, val minHeight: Dp, val maxHeight: Dp) : LayoutModifier {
	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val maxW = if (maxWidth.isSpecified) constraints.constrainWidth(maxWidth.roundToPx()) else constraints.maxWidth
		val minW = if (minWidth.isSpecified) constraints.constrainWidth(minWidth.roundToPx()).coerceAtMost(maxW) else constraints.minWidth.coerceAtMost(maxW)
		val maxH = if (maxHeight.isSpecified) constraints.constrainHeight(maxHeight.roundToPx()) else constraints.maxHeight
		val minH = if (minHeight.isSpecified) constraints.constrainHeight(minHeight.roundToPx()).coerceAtMost(maxH) else constraints.minHeight.coerceAtMost(maxH)
		val placeable = measurable.measure(Constraints(minW, maxW, minH, maxH))
		return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
	}
}

private data class FillModifier(val width: Float?, val height: Float?) : LayoutModifier {
	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		var result = constraints
		if (width != null && constraints.hasBoundedWidth) {
			val w = constraints.constrainWidth((constraints.maxWidth * width).roundToInt())
			result = result.copy(minWidth = w, maxWidth = w)
		}
		if (height != null && constraints.hasBoundedHeight) {
			val h = constraints.constrainHeight((constraints.maxHeight * height).roundToInt())
			result = result.copy(minHeight = h, maxHeight = h)
		}
		val placeable = measurable.measure(result)
		return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
	}
}

private data class AspectModifier(val ratio: Float) : LayoutModifier {
	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		var inner = constraints
		if (constraints.hasBoundedWidth || constraints.hasBoundedHeight) {
			var w = if (constraints.hasBoundedWidth) constraints.maxWidth else (constraints.maxHeight * ratio).roundToInt()
			var h = (w / ratio).roundToInt()
			if (constraints.hasBoundedHeight && h > constraints.maxHeight) {
				h = constraints.maxHeight
				w = (h * ratio).roundToInt()
			}
			inner = Constraints.fixed(w, h)
		}
		val placeable = measurable.measure(inner)
		return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
	}
}

private data class PaddingModifier(val left: Dp, val top: Dp, val right: Dp, val bottom: Dp) : LayoutModifier {
	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val l = left.roundToPx()
		val t = top.roundToPx()
		val horizontal = l + right.roundToPx()
		val vertical = t + bottom.roundToPx()
		val placeable = measurable.measure(constraints.shrink(horizontal, vertical))
		return layout(constraints.constrainWidth(placeable.width + horizontal), constraints.constrainHeight(placeable.height + vertical)) {
			placeable.place(l, t)
		}
	}
}

private data class OffsetModifier(val x: Dp, val y: Dp) : LayoutModifier {
	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val placeable = measurable.measure(constraints)
		return layout(placeable.width, placeable.height) { placeable.place(x.roundToPx(), y.roundToPx()) }
	}
}

private class LazyOffsetModifier(val offset: Density.() -> Pair<Dp, Dp>) : LayoutModifier {
	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val placeable = measurable.measure(constraints)
		return layout(placeable.width, placeable.height) {
			val (x, y) = offset(this@measure)
			placeable.place(x.roundToPx(), y.roundToPx())
		}
	}
}
