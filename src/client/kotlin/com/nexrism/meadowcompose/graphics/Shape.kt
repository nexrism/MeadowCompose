// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.graphics

import androidx.compose.runtime.Immutable
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp

/** A rectangle with rounded corners. Radii larger than half the box are reduced, so [Circle] turns any box into a pill. */
@Immutable
data class Shape(val topLeft: Dp, val topRight: Dp, val bottomRight: Dp, val bottomLeft: Dp) {
	constructor(radius: Dp) : this(radius, radius, radius, radius)

	val isUniform: Boolean get() = topLeft == topRight && topLeft == bottomRight && topLeft == bottomLeft
	internal val largest: Dp get() = maxOf(maxOf(topLeft, topRight), maxOf(bottomRight, bottomLeft))

	companion object {
		val Rectangle = Shape(0.dp)
		val Circle = Shape(Dp.Infinity)
	}
}
