// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.layout

import androidx.compose.runtime.Immutable
import com.nexrism.meadowcompose.unit.Density
import com.nexrism.meadowcompose.unit.Dp
import kotlin.math.roundToInt

/** Where content sits in its box. Biases run from -1 (left/top) to 1 (right/bottom). */
@Immutable
data class Alignment(val horizontal: Float, val vertical: Float) {
	@Immutable
	data class Horizontal(val bias: Float)

	@Immutable
	data class Vertical(val bias: Float)

	companion object {
		val TopStart = Alignment(-1f, -1f)
		val TopCenter = Alignment(0f, -1f)
		val TopEnd = Alignment(1f, -1f)
		val CenterStart = Alignment(-1f, 0f)
		val Center = Alignment(0f, 0f)
		val CenterEnd = Alignment(1f, 0f)
		val BottomStart = Alignment(-1f, 1f)
		val BottomCenter = Alignment(0f, 1f)
		val BottomEnd = Alignment(1f, 1f)

		val Start = Horizontal(-1f)
		val CenterHorizontally = Horizontal(0f)
		val End = Horizontal(1f)
		val Top = Vertical(-1f)
		val CenterVertically = Vertical(0f)
		val Bottom = Vertical(1f)
	}
}

internal fun alignOffset(space: Int, bias: Float): Int = (space * (1f + bias) / 2f).roundToInt()

/** How a [Row] or [Column] spreads its children along its main axis. */
@Immutable
@ConsistentCopyVisibility
data class Arrangement internal constructor(internal val kind: Kind, val spacing: Dp = Dp.Zero, internal val bias: Float = -1f) {
	internal enum class Kind { Packed, Between, Around, Evenly }

	internal fun positions(density: Density, total: Int, sizes: IntArray): IntArray {
		val gap = with(density) { spacing.roundToPx() }
		val free = (total - sizes.sum() - gap * (sizes.size - 1).coerceAtLeast(0)).coerceAtLeast(0).toFloat()
		val count = sizes.size
		val (start, extra) = when (kind) {
			Kind.Packed -> free * (1f + bias) / 2f to 0f
			Kind.Between -> 0f to if (count > 1) free / (count - 1) else 0f
			Kind.Around -> free / count / 2f to free / count
			Kind.Evenly -> free / (count + 1) to free / (count + 1)
		}
		var at = start
		return IntArray(count) { i -> at.roundToInt().also { at += sizes[i] + gap + extra } }
	}

	companion object {
		val Start = Arrangement(Kind.Packed)
		val Top = Start
		val Center = Arrangement(Kind.Packed, bias = 0f)
		val End = Arrangement(Kind.Packed, bias = 1f)
		val Bottom = End
		val SpaceBetween = Arrangement(Kind.Between)
		val SpaceAround = Arrangement(Kind.Around)
		val SpaceEvenly = Arrangement(Kind.Evenly)

		/** A fixed gap between children. [bias] places the group: -1 start, 0 center, 1 end. */
		fun spacedBy(space: Dp, bias: Float = -1f) = Arrangement(Kind.Packed, space, bias)
	}
}
