// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.screen

import com.nexrism.meadowcompose.graphics.DrawScope
import com.nexrism.meadowcompose.graphics.Renderer
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.roundToInt

/** Draws straight onto any [GuiGraphicsExtractor]: a HUD element, a vanilla screen, a widget or a screen of your own. */
object MeadowDraw {
	/**
	 * Runs [block] once, now. The box starts at [x], [y] and reaches the window's right and bottom edges unless [width] and
	 * [height] are given. It does not clip; use [DrawScope.withClip] for that.
	 *
	 * The current pose and scissor of [graphics] apply. Call it on the render thread, every frame, while Minecraft is
	 * collecting the GUI. For layout, components and input use [MeadowUi].
	 */
	fun draw(
		graphics: GuiGraphicsExtractor,
		x: Dp = 0.dp,
		y: Dp = 0.dp,
		width: Dp = Dp.Unspecified,
		height: Dp = Dp.Unspecified,
		uiScale: UiScale = UiScale.Gui,
		block: DrawScope.() -> Unit,
	) {
		val window = Minecraft.getInstance().window
		val renderer = Renderer(
			graphics, uiScale.pxPerDp(window.guiScale, window.width, window.height), window.guiScale, window.width, window.height,
		)
		renderer.followGraphics()
		if (renderer.clip.isEmpty) return
		with(renderer) {
			val left = x.toPx().roundToInt()
			val top = y.toPx().roundToInt()
			val w = if (width.isSpecified) width.toPx().roundToInt() else windowWidth - left
			val h = if (height.isSpecified) height.toPx().roundToInt() else windowHeight - top
			DrawScope(this, left, top, w.coerceAtLeast(0), h.coerceAtLeast(0)) { }.block()
		}
		renderer.flush()
	}
}
