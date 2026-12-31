// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.nexrism.meadowcompose.animation.Animated
import com.nexrism.meadowcompose.animation.animateColor
import com.nexrism.meadowcompose.animation.animateFloat
import com.nexrism.meadowcompose.graphics.Canvas
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.input.rememberInteractionState
import com.nexrism.meadowcompose.layout.Box
import com.nexrism.meadowcompose.layout.BoxScope
import com.nexrism.meadowcompose.modifier.DragEvent
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.alpha
import com.nexrism.meadowcompose.modifier.background
import com.nexrism.meadowcompose.modifier.border
import com.nexrism.meadowcompose.modifier.clickable
import com.nexrism.meadowcompose.modifier.cursor
import com.nexrism.meadowcompose.modifier.draggable
import com.nexrism.meadowcompose.modifier.focusable
import com.nexrism.meadowcompose.modifier.height
import com.nexrism.meadowcompose.modifier.hoverable
import com.nexrism.meadowcompose.modifier.onHover
import com.nexrism.meadowcompose.modifier.onKey
import com.nexrism.meadowcompose.modifier.padding
import com.nexrism.meadowcompose.modifier.shadow
import com.nexrism.meadowcompose.modifier.size
import com.nexrism.meadowcompose.modifier.sizeIn
import com.nexrism.meadowcompose.text.Text
import com.nexrism.meadowcompose.theme.MeadowTheme
import com.nexrism.meadowcompose.unit.dp
import com.mojang.blaze3d.platform.cursor.CursorTypes
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** An on/off switch. */
@Composable
fun Toggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
	val state = rememberInteractionState()
	val colors = MeadowTheme.current.colors
	val position = animateFloat(if (checked) 1f else 0f)
	val track = animateColor(if (checked) colors.accent else if (state.hovered) colors.borderHovered else colors.track)
	Canvas(
		modifier.size(26.dp, 14.dp).alpha(if (enabled) 1f else colors.disabledAlpha).focusRing(state, Shape.Circle)
			.clickable(state, enabled) { onCheckedChange(!checked) },
	) {
		drawRect(track.value, shape = Shape.Circle)
		val inset = 2.dp.toPx()
		val radius = height / 2 - inset
		drawCircle(colors.onAccent, inset + radius + (width - height) * position.value, height / 2, radius)
	}
}

/**
 * Picks a number from [range]. [step] 0 allows any value. Drag it, or use the arrow keys while it has focus.
 * [onRelease] is called once a change is finished, which is a good moment to save it.
 */
@Composable
fun Slider(
	value: Float,
	onValueChange: (Float) -> Unit,
	modifier: Modifier = Modifier,
	range: ClosedFloatingPointRange<Float> = 0f..1f,
	step: Float = 0f,
	enabled: Boolean = true,
	onRelease: () -> Unit = {},
) {
	val state = rememberInteractionState()
	val theme = MeadowTheme.current
	val colors = theme.colors
	val current by rememberUpdatedState(value)
	val change by rememberUpdatedState(onValueChange)
	val span = range.endInclusive - range.start
	fun set(raw: Float) {
		val snapped = if (step > 0f) range.start + ((raw - range.start) / step).roundToInt() * step else raw
		val next = snapped.coerceIn(range.start, range.endInclusive)
		if (next != current) change(next)
	}
	val thumb = animateFloat(if (state.pressed) 1.15f else if (state.hovered) 1.08f else 1f)
	fun drag(event: DragEvent) {
		// The thumb's center stops half a thumb from each end. The slider's height is twice the thumb's radius.
		val radius = event.height / 2f
		if (event.width > event.height) set(range.start + ((event.x - radius) / (event.width - event.height)).coerceIn(0f, 1f) * span)
	}
	Canvas(
		Modifier.sizeIn(minWidth = 60.dp).then(modifier).height(14.dp).alpha(if (enabled) 1f else colors.disabledAlpha)
			.hoverable(state).cursor(if (enabled) CursorTypes.POINTING_HAND else CursorTypes.NOT_ALLOWED).focusable(state, enabled)
			.draggable(enabled, state, ::drag, onRelease, ::drag)
			.onKey { event ->
				val amount = if (step > 0f) step else span / 20f
				when {
					!enabled -> false
					event.isLeft -> { set(current - amount); onRelease(); true }
					event.isRight -> { set(current + amount); onRelease(); true }
					else -> false
				}
			},
	) {
		val fraction = if (span > 0f) ((value - range.start) / span).coerceIn(0f, 1f) else 0f
		val center = height / 2 + (width - height) * fraction
		val line = 4.dp.toLinePx().toFloat()
		val top = ((height - line) / 2).roundToInt().toFloat()
		drawRect(colors.track, 0f, top, width, line, Shape.Circle)
		drawRect(colors.accent, 0f, top, center, line, Shape.Circle)
		val radius = 5.dp.toPx() * thumb.value
		if (state.focusVisible) drawRing(colors.focusRing, center, height / 2, radius + 2.dp.toPx(), 1.dp.toLinePx().toFloat())
		drawCircle(colors.onAccent, center, height / 2, radius)
	}
}

/** Shows [text] near [content] after the pointer rests on it for a moment. */
@Composable
fun Tooltip(text: String, modifier: Modifier = Modifier, side: PopupSide = PopupSide.Below, delayMillis: Long = 350, content: @Composable BoxScope.() -> Unit) =
	Tooltip({ Text(text, Modifier.sizeIn(maxWidth = 200.dp), style = MeadowTheme.current.typography.caption) }, modifier, side, delayMillis, content)

/** A tooltip with any content. */
@Composable
fun Tooltip(
	tooltip: @Composable () -> Unit,
	modifier: Modifier = Modifier,
	side: PopupSide = PopupSide.Below,
	delayMillis: Long = 350,
	content: @Composable BoxScope.() -> Unit,
) {
	val anchor = rememberPopupAnchor()
	var hovered by remember { mutableStateOf(false) }
	var visible by remember { mutableStateOf(false) }
	LaunchedEffect(hovered) {
		if (hovered) delay(delayMillis)
		visible = hovered
	}
	Box(modifier.popupAnchor(anchor).onHover { hovered = it }, content = content)
	if (visible) {
		Popup(anchor, null, side, centered = true) {
			val theme = MeadowTheme.current
			val shape = theme.dimensions.shape
			val appear = remember { Animated(0f) { a, b, t -> a + (b - a) * t } }
			LaunchedEffect(Unit) { appear.animateTo(1f, 100) }
			Box(
				Modifier.alpha { appear.value }.shadow(8.dp, theme.colors.shadow, shape, offsetY = 2.dp)
					.background(theme.colors.popup, shape).border(theme.dimensions.borderWidth, theme.colors.borderHovered, shape).padding(7.dp, 4.dp),
			) { tooltip() }
		}
	}
}
