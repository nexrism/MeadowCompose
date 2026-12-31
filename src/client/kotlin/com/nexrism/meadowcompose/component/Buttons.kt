// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import com.nexrism.meadowcompose.animation.animateColor
import com.nexrism.meadowcompose.animation.animateFloat
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.icon.Icon
import com.nexrism.meadowcompose.icon.MeadowIcon
import com.nexrism.meadowcompose.input.InteractionState
import com.nexrism.meadowcompose.input.rememberInteractionState
import com.nexrism.meadowcompose.layout.Alignment
import com.nexrism.meadowcompose.layout.Arrangement
import com.nexrism.meadowcompose.layout.Box
import com.nexrism.meadowcompose.layout.BoxScope
import com.nexrism.meadowcompose.layout.Row
import com.nexrism.meadowcompose.layout.RowScope
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.alpha
import com.nexrism.meadowcompose.modifier.background
import com.nexrism.meadowcompose.modifier.border
import com.nexrism.meadowcompose.modifier.clickable
import com.nexrism.meadowcompose.modifier.drawBehind
import com.nexrism.meadowcompose.modifier.padding
import com.nexrism.meadowcompose.modifier.size
import com.nexrism.meadowcompose.modifier.sizeIn
import com.nexrism.meadowcompose.text.LocalContentColor
import com.nexrism.meadowcompose.text.LocalTextStyle
import com.nexrism.meadowcompose.text.Text
import com.nexrism.meadowcompose.text.TextOverflow
import com.nexrism.meadowcompose.theme.MeadowTheme
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp

/** The colors a clickable surface moves between. */
@Immutable
data class SurfaceColors(
	val normal: Color,
	val hovered: Color,
	val pressed: Color,
	val border: Color,
	val borderHovered: Color,
	val content: Color,
) {
	companion object {
		/** The default look: a dark translucent panel. */
		val Panel: SurfaceColors
			@Composable get() = with(MeadowTheme.current.colors) { SurfaceColors(panel, panelHovered, panelPressed, border, borderHovered, text) }

		/** Filled with the accent color, for the main action. */
		val Accent: SurfaceColors
			@Composable get() = with(MeadowTheme.current.colors) {
				SurfaceColors(accent, accent.mix(onAccent, 0.12f), accent.mix(Color.Black, 0.15f), accent.mix(onAccent, 0.2f), accent.mix(onAccent, 0.35f), onAccent)
			}

		/** Invisible until hovered. */
		val Ghost: SurfaceColors
			@Composable get() = with(MeadowTheme.current.colors) {
				SurfaceColors(Color.Transparent, panelHovered, panelPressed, Color.Transparent, Color.Transparent, text)
			}

		/** Lets more of the background through, for larger areas. */
		val Card: SurfaceColors
			@Composable get() = with(MeadowTheme.current.colors) { SurfaceColors(card, cardHovered, card, border, borderHovered, text) }
	}
}

private fun Color.mix(other: Color, amount: Float) = com.nexrism.meadowcompose.graphics.lerp(this, other, amount)

/** The background, border and focus ring shared by every component. Use it to build your own. */
@Composable
fun Modifier.surface(state: InteractionState, colors: SurfaceColors, enabled: Boolean = true, shape: Shape = MeadowTheme.current.dimensions.shape): Modifier {
	val theme = MeadowTheme.current
	val hovered = state.hovered && enabled
	val fill by animateColor(if (state.pressed && enabled) colors.pressed else if (hovered) colors.hovered else colors.normal, 120)
	val border by animateColor(if (hovered) colors.borderHovered else colors.border, 120)
	return then(if (enabled) Modifier else Modifier.alpha(theme.colors.disabledAlpha))
		.focusRing(state, shape)
		.background(fill, shape)
		.border(theme.dimensions.borderWidth, border, shape)
}

/** An outline around the element while it has keyboard focus. */
@Composable
fun Modifier.focusRing(state: InteractionState, shape: Shape = MeadowTheme.current.dimensions.shape): Modifier {
	val color = MeadowTheme.current.colors.focusRing
	val strength = animateFloat(if (state.focusVisible) 1f else 0f, 100)
	return drawBehind {
		if (strength.value > 0f) {
			val gap = 2.dp.toPx()
			fun grow(radius: Dp) = radius + 2.dp
			val outer = Shape(grow(shape.topLeft), grow(shape.topRight), grow(shape.bottomRight), grow(shape.bottomLeft))
			drawBorder(com.nexrism.meadowcompose.graphics.Brush.Solid(color.fade(strength.value)), 1.dp, -gap, -gap, width + gap * 2, height + gap * 2, outer)
		}
	}
}

/** A button with any content, centered. */
@Composable
fun Button(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	colors: SurfaceColors = SurfaceColors.Panel,
	shape: Shape = MeadowTheme.current.dimensions.shape,
	state: InteractionState = rememberInteractionState(),
	content: @Composable BoxScope.() -> Unit,
) {
	val theme = MeadowTheme.current
	Box(
		modifier
			.surface(state, colors, enabled, shape)
			.clickable(state, enabled, onClick = onClick)
			.sizeIn(minWidth = theme.dimensions.controlHeight, minHeight = theme.dimensions.controlHeight),
		Alignment.Center,
	) {
		CompositionLocalProvider(LocalContentColor provides colors.content, LocalTextStyle provides theme.typography.label) { content() }
	}
}

/**
 * A button with a centered [label] and optional [icon]. [leading] and [trailing] stick to the edges, for example a
 * player head or a [NotificationDot].
 */
@Composable
fun Button(
	label: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	icon: MeadowIcon? = null,
	enabled: Boolean = true,
	colors: SurfaceColors = SurfaceColors.Panel,
	state: InteractionState = rememberInteractionState(),
	leading: (@Composable () -> Unit)? = null,
	trailing: (@Composable () -> Unit)? = null,
) = Button(onClick, modifier, enabled, colors, state = state) {
	val dimensions = MeadowTheme.current.dimensions
	Row(
		Modifier.padding(horizontal = dimensions.controlPadding * (if (leading != null || trailing != null) 2.5f else 1f)),
		Arrangement.spacedBy(dimensions.iconGap), Alignment.CenterVertically,
	) {
		if (icon != null) Icon(icon, size = dimensions.iconSize)
		Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
	}
	if (leading != null) Box(Modifier.align(Alignment.CenterStart).padding(left = dimensions.controlPadding)) { leading() }
	if (trailing != null) Box(Modifier.align(Alignment.CenterEnd).padding(right = dimensions.controlPadding)) { trailing() }
}

/** A square button with just an icon. Wrap it in a [Tooltip] to explain it. */
@Composable
fun IconButton(
	icon: MeadowIcon,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	size: Dp = MeadowTheme.current.dimensions.controlHeight,
	iconSize: Dp = MeadowTheme.current.dimensions.iconSize,
	enabled: Boolean = true,
	colors: SurfaceColors = SurfaceColors.Panel,
	state: InteractionState = rememberInteractionState(),
) {
	Box(modifier.size(size).surface(state, colors, enabled).clickable(state, enabled, onClick = onClick), Alignment.Center) {
		Icon(icon, size = iconSize, tint = colors.content)
	}
}

/** A panel that holds other content. */
@Composable
fun Card(
	modifier: Modifier = Modifier,
	padding: Dp = 8.dp,
	color: Color = MeadowTheme.current.colors.card,
	shape: Shape = MeadowTheme.current.dimensions.shape,
	content: @Composable BoxScope.() -> Unit,
) {
	val theme = MeadowTheme.current
	Box(modifier.background(color, shape).border(theme.dimensions.borderWidth, theme.colors.border, shape).padding(padding), content = content)
}

/** A clickable card laid out as a row, for list entries. */
@Composable
fun Card(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	padding: Dp = 8.dp,
	colors: SurfaceColors = SurfaceColors.Card,
	state: InteractionState = rememberInteractionState(),
	content: @Composable RowScope.() -> Unit,
) = Row(
	modifier.surface(state, colors, enabled).clickable(state, enabled, onClick = onClick).padding(padding),
	Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content,
)

/** A small dot that marks something new. */
@Composable
fun NotificationDot(modifier: Modifier = Modifier, color: Color = MeadowTheme.current.colors.accent, size: Dp = 5.5.dp) =
	Box(modifier.size(size).background(color, Shape.Circle))
