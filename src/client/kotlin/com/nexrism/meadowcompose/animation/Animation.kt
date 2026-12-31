// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.animation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.unit.Dp
import kotlin.math.pow
import com.nexrism.meadowcompose.graphics.lerp as lerpColor

/** Maps linear progress from 0 to 1 onto a curve. */
fun interface Easing {
	fun ease(t: Float): Float

	companion object {
		val Linear = Easing { it }
		val EaseOut = Easing { 1f - (1f - it).pow(3) }
		val EaseInOut = Easing { if (it < 0.5f) 4f * it * it * it else 1f - (-2f * it + 2f).pow(3) / 2f }
	}
}

/** A value that moves smoothly between targets. [interpolate] blends two values. */
@Stable
class Animated<T>(initial: T, private val interpolate: (from: T, to: T, t: Float) -> T) : State<T> {
	private val state = mutableStateOf(initial)
	override val value: T get() = state.value

	fun snapTo(value: T) {
		state.value = value
	}

	/** Animates from the current value. Cancelling keeps the value where it is, so animations can be interrupted. */
	suspend fun animateTo(target: T, durationMillis: Int = 150, easing: Easing = Easing.EaseOut) {
		val from = value
		if (from == target) return
		val start = withFrameNanos { it }
		var t = 0f
		while (t < 1f) {
			withFrameNanos { now ->
				t = if (durationMillis <= 0) 1f else ((now - start) / 1_000_000f / durationMillis).coerceIn(0f, 1f)
				state.value = if (t >= 1f) target else interpolate(from, target, easing.ease(t))
			}
		}
	}
}

/** Follows [target] smoothly. Read the result inside a drawing lambda to animate without recomposition. */
@Composable
fun <T> animateValue(target: T, durationMillis: Int = 150, easing: Easing = Easing.EaseOut, interpolate: (T, T, Float) -> T): State<T> {
	val animated = remember { Animated(target, interpolate) }
	LaunchedEffect(target) { animated.animateTo(target, durationMillis, easing) }
	return animated
}

@Composable
fun animateFloat(target: Float, durationMillis: Int = 150, easing: Easing = Easing.EaseOut): State<Float> =
	animateValue(target, durationMillis, easing) { a, b, t -> a + (b - a) * t }

@Composable
fun animateColor(target: Color, durationMillis: Int = 150, easing: Easing = Easing.EaseOut): State<Color> =
	animateValue(target, durationMillis, easing, ::lerpColor)

@Composable
fun animateDp(target: Dp, durationMillis: Int = 150, easing: Easing = Easing.EaseOut): State<Dp> =
	animateValue(target, durationMillis, easing) { a, b, t -> a + (b - a) * t }

/** Runs from 0 to 1 again and again, for spinners and pulses. */
@Composable
fun animateLoop(durationMillis: Int): State<Float> {
	val progress = remember { mutableFloatStateOf(0f) }
	LaunchedEffect(durationMillis) {
		val start = withFrameNanos { it }
		while (true) withFrameNanos { progress.floatValue = (it - start) / 1_000_000 % durationMillis / durationMillis.toFloat() }
	}
	return progress
}
