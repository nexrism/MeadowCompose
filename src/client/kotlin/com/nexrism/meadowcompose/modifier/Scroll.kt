// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.modifier

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.DrawScope
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.layout.Measurable
import com.nexrism.meadowcompose.layout.MeasureResult
import com.nexrism.meadowcompose.layout.MeasureScope
import com.nexrism.meadowcompose.unit.Constraints
import com.nexrism.meadowcompose.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/** The position of a scrolling element, in physical pixels. */
@Stable
class ScrollState {
	var value by mutableFloatStateOf(0f)
		private set
	var maxValue by mutableIntStateOf(0)
		internal set
	private var target = 0f

	/** Jumps to [position] without animation. */
	fun scrollTo(position: Float) {
		target = position.coerceIn(0f, maxValue.toFloat())
		value = target
	}

	/** Glides by [delta]. Returns false if already at that end. */
	fun scrollBy(delta: Float): Boolean {
		val next = (target + delta).coerceIn(0f, maxValue.toFloat())
		if (next == target) return false
		target = next
		return true
	}

	internal fun limit(max: Int) {
		if (maxValue != max) maxValue = max
		if (target > max) target = max.toFloat()
		if (value > max) value = max.toFloat()
	}

	/** Moves toward the target. Frame rate independent. */
	internal fun onFrame(seconds: Float) {
		if (value == target) return
		val next = target + (value - target) * exp(-seconds * 18f)
		value = if (abs(next - target) < 0.5f) target else next
	}
}

@Composable
fun rememberScrollState(): ScrollState = remember { ScrollState() }

/** Lets content taller than the element scroll. The content is clipped, and a thin bar appears when it overflows. */
fun Modifier.verticalScroll(state: ScrollState, barColor: Color = Color(0x40FFFFFF)): Modifier = then(ScrollModifier(state, true, barColor))
fun Modifier.horizontalScroll(state: ScrollState, barColor: Color = Color(0x40FFFFFF)): Modifier = then(ScrollModifier(state, false, barColor))

internal data class ScrollModifier(val state: ScrollState, val vertical: Boolean, val barColor: Color) :
	LayoutModifier, DrawModifier, PointerElement, ClipsInput {
	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val inner = if (vertical) constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity) else constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)
		val content = measurable.measure(inner)
		val width = constraints.constrainWidth(content.width)
		val height = constraints.constrainHeight(content.height)
		state.limit(if (vertical) content.height - height else content.width - width)
		return layout(width, height) {
			val offset = -state.value.roundToInt()
			if (vertical) content.place(0, offset) else content.place(offset, 0)
		}
	}

	override fun DrawScope.draw() {
		withClip { drawContent() }
		val max = state.maxValue
		if (max <= 0) return
		val length = if (vertical) height else width
		val bar = (length * length / (length + max)).coerceAtLeast(12.dp.toPx()).coerceAtMost(length)
		val at = (length - bar) * state.value / max
		val thickness = 2.dp.toLinePx().toFloat()
		if (vertical) drawRect(barColor, width - thickness, at, thickness, bar, Shape.Circle)
		else drawRect(barColor, at, height - thickness, bar, thickness, Shape.Circle)
	}
}
