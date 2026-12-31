// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.unit

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

/** A length that scales with the UI. One dp is one GUI pixel unless the screen picks another [com.nexrism.meadowcompose.screen.UiScale]. */
@Immutable
@JvmInline
value class Dp(val value: Float) : Comparable<Dp> {
	operator fun plus(other: Dp) = Dp(value + other.value)
	operator fun minus(other: Dp) = Dp(value - other.value)
	operator fun unaryMinus() = Dp(-value)
	operator fun times(factor: Float) = Dp(value * factor)
	operator fun times(factor: Int) = Dp(value * factor)
	operator fun div(factor: Float) = Dp(value / factor)
	operator fun div(factor: Int) = Dp(value / factor)
	operator fun div(other: Dp): Float = value / other.value
	override fun compareTo(other: Dp): Int = value.compareTo(other.value)
	override fun toString(): String = "$value.dp"

	val isSpecified: Boolean get() = !value.isNaN()

	companion object {
		val Zero = Dp(0f)
		val Infinity = Dp(Float.POSITIVE_INFINITY)
		val Unspecified = Dp(Float.NaN)
	}
}

val Int.dp: Dp get() = Dp(toFloat())
val Float.dp: Dp get() = Dp(this)
val Double.dp: Dp get() = Dp(toFloat())

/** Converts between [Dp] and physical window pixels. Layout happens in whole physical pixels, so edges stay sharp. */
interface Density {
	val pxPerDp: Float

	fun Dp.toPx(): Float = value * pxPerDp
	fun Dp.roundToPx(): Int = if (value.isInfinite()) Constraints.Infinity else (value * pxPerDp).roundToInt()

	/** Like [roundToPx], but a visible line never rounds away to nothing. */
	fun Dp.toLinePx(): Int = if (value <= 0f) 0 else roundToPx().coerceAtLeast(1)
	fun Float.toDp(): Dp = Dp(this / pxPerDp)
	fun Int.toDp(): Dp = Dp(this / pxPerDp)
}
