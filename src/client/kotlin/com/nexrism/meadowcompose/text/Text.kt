// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.DrawScope
import com.nexrism.meadowcompose.graphics.orElse
import com.nexrism.meadowcompose.layout.Layout
import com.nexrism.meadowcompose.layout.Measurable
import com.nexrism.meadowcompose.layout.MeasurePolicy
import com.nexrism.meadowcompose.layout.MeasureResult
import com.nexrism.meadowcompose.layout.MeasureScope
import com.nexrism.meadowcompose.modifier.DrawModifier
import com.nexrism.meadowcompose.modifier.LayoutModifier
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.unit.Constraints
import com.nexrism.meadowcompose.unit.Dp
import net.minecraft.network.chat.Component

/** The style [Text] uses when none is given. The theme sets it. */
val LocalTextStyle = compositionLocalOf { TextStyle() }

/** The color of text and icons that do not set their own. Components such as buttons change it for their content. */
val LocalContentColor = compositionLocalOf { Color.White }

/** Shows [text]. Parameters that are set override the same field of [style]. */
@Composable
fun Text(
	text: String,
	modifier: Modifier = Modifier,
	color: Color = Color.Unspecified,
	size: Dp = Dp.Unspecified,
	weight: FontWeight? = null,
	align: TextAlign? = null,
	maxLines: Int = Int.MAX_VALUE,
	overflow: TextOverflow = TextOverflow.Clip,
	wrap: Boolean = true,
	style: TextStyle = LocalTextStyle.current,
) {
	val merged = style.copy(
		size = if (size.isSpecified) size else style.size,
		weight = weight ?: style.weight,
		align = align ?: style.align,
	)
	val resolved = color.orElse(style.color).orElse(LocalContentColor.current)
	Layout(modifier.then(TextModifier(text, merged, resolved, maxLines, overflow, wrap)), EmptyPolicy)
}

/** Shows a Minecraft text component as plain text, translated but without its own colors or click events. */
@Composable
fun Text(
	text: Component,
	modifier: Modifier = Modifier,
	color: Color = Color.Unspecified,
	size: Dp = Dp.Unspecified,
	weight: FontWeight? = null,
	align: TextAlign? = null,
	maxLines: Int = Int.MAX_VALUE,
	overflow: TextOverflow = TextOverflow.Clip,
	wrap: Boolean = true,
	style: TextStyle = LocalTextStyle.current,
) = Text(text.string, modifier, color, size, weight, align, maxLines, overflow, wrap, style)

private val EmptyPolicy = MeasurePolicy { _, constraints -> layout(constraints.minWidth, constraints.minHeight) }

private class TextModifier(
	val text: String, val style: TextStyle, val color: Color, val maxLines: Int, val overflow: TextOverflow, val wrap: Boolean,
) : LayoutModifier, DrawModifier {
	private var layout: TextLayout? = null

	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val measured = with(TextMeasurer) { measure(text, style, constraints.maxWidth, maxLines, overflow, wrap) }
		layout = measured
		return layout(constraints.constrainWidth(measured.width), constraints.constrainHeight(measured.height))
	}

	override fun DrawScope.draw() {
		drawTextBox(layout ?: return, color)
	}
}

internal fun DrawScope.drawTextBox(text: TextLayout, color: Color) = text.draw(renderer, originX, originY, color, width.toInt())
