// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.graphics

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

/** An ARGB color, for example `Color(0xE61A2229)`. */
@Immutable
@JvmInline
value class Color(val argb: Int) {
	constructor(argb: Long) : this(argb.toInt())

	val a: Int get() = argb ushr 24
	val r: Int get() = argb shr 16 and 255
	val g: Int get() = argb shr 8 and 255
	val b: Int get() = argb and 255
	val alpha: Float get() = a / 255f
	val isSpecified: Boolean get() = argb != Unspecified.argb

	fun withAlpha(alpha: Float): Color = Color((argb and 0xFFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24))

	/** Multiplies the existing alpha. */
	fun fade(factor: Float): Color = if (factor >= 1f) this else withAlpha(alpha * factor)

	override fun toString(): String = "Color(0x%08X)".format(argb)

	companion object {
		val Transparent = Color(0)
		val White = Color(-1)
		val Black = Color(0xFF shl 24)

		/** Means "not set": components then use the value from the theme. */
		val Unspecified = Color(0x00FEFDFC)

		fun rgb(red: Int, green: Int, blue: Int, alpha: Float = 1f): Color =
			Color((red and 255 shl 16) or (green and 255 shl 8) or (blue and 255)).withAlpha(alpha)
	}
}

fun Color.orElse(other: Color): Color = if (isSpecified) this else other

/** Blends in premultiplied space, so fading to [Color.Transparent] does not turn gray. */
fun lerp(from: Color, to: Color, t: Float): Color {
	if (t <= 0f) return from
	if (t >= 1f) return to
	val fa = from.alpha
	val ta = to.alpha
	val alpha = fa + (ta - fa) * t
	if (alpha <= 0f) return Color.Transparent
	fun channel(f: Int, o: Int) = ((f * fa * (1 - t) + o * ta * t) / alpha).roundToInt().coerceIn(0, 255)
	return Color.rgb(channel(from.r, to.r), channel(from.g, to.g), channel(from.b, to.b), alpha)
}

/** What a shape is filled with. */
@Immutable
sealed interface Brush {
	data class Solid(val color: Color) : Brush

	/** Evenly spaced [colors] along one axis. */
	@ConsistentCopyVisibility
	data class Linear internal constructor(val colors: List<Color>, val vertical: Boolean) : Brush

	/** Two colors along any direction: 0 degrees is left to right, 90 is top to bottom. */
	@ConsistentCopyVisibility
	data class Angled internal constructor(val from: Color, val to: Color, val degrees: Float) : Brush

	companion object {
		fun vertical(top: Color, bottom: Color): Brush = Linear(listOf(top, bottom), true)
		fun vertical(colors: List<Color>): Brush = linear(colors, true)
		fun horizontal(left: Color, right: Color): Brush = Linear(listOf(left, right), false)
		fun horizontal(colors: List<Color>): Brush = linear(colors, false)
		fun angled(from: Color, to: Color, degrees: Float): Brush = Angled(from, to, degrees)

		private fun linear(colors: List<Color>, vertical: Boolean): Brush {
			require(colors.isNotEmpty()) { "A gradient needs at least one color" }
			return if (colors.size == 1) Solid(colors[0]) else Linear(colors, vertical)
		}
	}
}

