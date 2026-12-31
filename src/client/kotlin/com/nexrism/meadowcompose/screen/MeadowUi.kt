// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.screen

import androidx.compose.runtime.Composable
import com.nexrism.meadowcompose.theme.MeadowTheme
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.PreeditEvent

/**
 * Composable content that you place yourself: on the HUD, over a vanilla screen, or in a screen that is not a
 * [MeadowScreen]. It covers the whole window, so position things with `Box` and `Modifier.padding`.
 *
 * ```
 * val ui = MeadowUi { Box(Modifier.padding(4.dp)) { Text("Hello") } }
 * HudElementRegistry.addLast(id) { graphics -> ui.draw(graphics) }
 * ```
 *
 * Keep one instance and call [draw] every frame. It takes no input by itself: forward the events it should react to.
 * Each input function returns true if the content used the event. Use everything on the render thread.
 */
class MeadowUi internal constructor(
	private val name: String,
	private val scale: () -> UiScale,
	private val inputTarget: () -> GuiEventListener?,
	private val content: @Composable () -> Unit,
) {
	constructor(uiScale: UiScale = UiScale.Gui, theme: MeadowTheme = MeadowTheme.Default, content: @Composable () -> Unit) :
		this("a MeadowUi", { uiScale }, { Minecraft.getInstance().gui.screen() }, { MeadowTheme(theme, content) })

	private var host: UiHost? = null

	/** True while a text field has focus. A screen that hosts this should return it from `isInputCaptured`. */
	val capturesText: Boolean get() = host?.capturesText == true

	/**
	 * Updates and draws the content. The first call starts the composition. The current pose and scissor of [graphics]
	 * apply to the drawing, but input ignores the pose.
	 *
	 * @param hover whether the content sees the mouse pointer; by default only while a screen is open
	 */
	fun draw(graphics: GuiGraphicsExtractor, hover: Boolean = Minecraft.getInstance().gui.screen() != null) {
		val minecraft = Minecraft.getInstance()
		val window = minecraft.window
		val guiScale = window.guiScale
		val host = host ?: UiHost(name, scale, inputTarget).also {
			host = it
			it.start(guiScale, window.width, window.height, content)
		}
		val mouse = minecraft.mouseHandler
		host.frame(
			graphics, guiScale, window.width, window.height,
			if (hover) (mouse.getScaledXPos(window) * guiScale).toFloat() else -1f,
			if (hover) (mouse.getScaledYPos(window) * guiScale).toFloat() else -1f,
		)
	}

	/** Ends the composition and frees what it holds. Drawing again afterwards starts over with fresh `remember` state. */
	fun close() {
		host?.dispose()
		host = null
	}

	private fun Double.px(): Float = (this * Minecraft.getInstance().window.guiScale).toFloat()

	fun mouseClicked(event: MouseButtonEvent): Boolean = host?.press(event.button(), event.x().px(), event.y().px()) == true
	fun mouseReleased(event: MouseButtonEvent): Boolean = host?.release(event.button(), event.x().px(), event.y().px()) == true

	/** Takes the same values as `Screen.mouseScrolled`. */
	fun mouseScrolled(x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean =
		host?.scroll(x.px(), y.px(), scrollX.toFloat(), scrollY.toFloat()) == true

	fun keyPressed(event: KeyEvent): Boolean = host?.key(event) == true
	fun charTyped(event: CharacterEvent): Boolean = host?.type(event.codepointAsString()) == true
	fun preeditUpdated(event: PreeditEvent?): Boolean = host?.preedit(event) == true
}
