// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.unit

/** Minimum and maximum size, in physical pixels, that a layout may take. */
data class Constraints(
	val minWidth: Int = 0,
	val maxWidth: Int = Infinity,
	val minHeight: Int = 0,
	val maxHeight: Int = Infinity,
) {
	val hasBoundedWidth: Boolean get() = maxWidth != Infinity
	val hasBoundedHeight: Boolean get() = maxHeight != Infinity

	fun constrainWidth(width: Int): Int = width.coerceIn(minWidth, maxOf(minWidth, maxWidth))
	fun constrainHeight(height: Int): Int = height.coerceIn(minHeight, maxOf(minHeight, maxHeight))

	/** The same maximums with no minimum. */
	fun loose(): Constraints = if (minWidth == 0 && minHeight == 0) this else copy(minWidth = 0, minHeight = 0)

	/** Shrinks these constraints by padding of the given total size. */
	fun shrink(horizontal: Int, vertical: Int): Constraints = Constraints(
		(minWidth - horizontal).coerceAtLeast(0),
		if (hasBoundedWidth) (maxWidth - horizontal).coerceAtLeast(0) else Infinity,
		(minHeight - vertical).coerceAtLeast(0),
		if (hasBoundedHeight) (maxHeight - vertical).coerceAtLeast(0) else Infinity,
	)

	companion object {
		const val Infinity: Int = Int.MAX_VALUE
		fun fixed(width: Int, height: Int) = Constraints(width, width, height, height)
	}
}
