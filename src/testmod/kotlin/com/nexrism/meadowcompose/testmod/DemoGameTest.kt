// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.testmod

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.input.KeyEvent
import kotlin.math.abs

/** Opens the demo like a player would, checks that input works, and saves screenshots for looking at. */
object DemoGameTest : FabricClientGameTest {
	override fun runTest(context: ClientGameTestContext) {
		if (System.getProperty("meadowcompose.test") == "embedded") return
		context.waitForScreen(TitleScreen::class.java)
		resize(context, 1920, 1080, 2)
		context.waitTicks(20)
		context.takeScreenshot("vanilla-title")

		context.setScreen { DemoMenuScreen() }
		for (scale in 1..4) {
			resize(context, 1920, 1080, scale)
			context.takeScreenshot("menu-1080p-scale$scale")
		}
		for ((width, height) in listOf(854 to 480, 1280 to 720, 1000 to 1000)) {
			resize(context, width, height, 2)
			context.takeScreenshot("menu-${width}x$height")
		}
		resize(context, 1920, 1080, 2)
		context.input.setCursorPos(960.0, 575.0)
		context.waitTicks(8)
		context.takeScreenshot("menu-hover")

		// Reloading resources throws away every font and icon; they must come back while the screen is open.
		val reload = context.computeOnClient<java.util.concurrent.CompletableFuture<Void>, RuntimeException> { it.reloadResourcePacks() }
		context.waitFor { reload.isDone && it.gui.overlay() == null }
		context.waitTicks(5)
		context.takeScreenshot("menu-after-reload")

		gallery(context)
		context.setScreen { null }
		context.waitForScreen(TitleScreen::class.java)
	}

	private fun gallery(context: ClientGameTestContext) {
		val state = GalleryState()
		context.input.setCursorPos(1.0, 1.0)
		context.setScreen { DemoGalleryScreen(state) }
		for (scale in 1..4) {
			resize(context, 1920, 1080, scale)
			context.takeScreenshot("gallery-1080p-scale$scale")
		}
		resize(context, 1920, 1080, 2)

		click(context, state, "button")
		check(state.clicks == 1) { "Button: expected 1 click, got ${state.clicks}" }
		click(context, state, "disabled")
		check(state.clicks == 1) { "Disabled button reacted to a click" }
		click(context, state, "toggle")
		check(!state.toggled) { "Toggle did not switch off" }

		val slider = state.places.getValue("slider")
		context.input.setCursorPos(slider.x + slider.width * 0.2, slider.y + slider.height / 2.0)
		context.waitTicks(2)
		context.input.holdMouse(LEFT)
		context.waitTicks(2)
		context.input.setCursorPos(slider.x + slider.width * 0.75, slider.y + 60.0)
		context.waitTicks(2)
		context.input.releaseMouse(LEFT)
		context.waitTicks(2)
		check(abs(state.slider - 0.75f) < 0.05f) { "Slider: expected about 0.75, got ${state.slider}" }

		click(context, state, "field")
		context.input.typeChars("Hello Meadow")
		context.waitTicks(2)
		check(state.name == "Hello Meadow") { "Text field: got \"${state.name}\"" }
		context.input.pressKey(InputConstants.KEY_BACKSPACE)
		// The test input always reports no modifiers, so shift has to be sent by hand.
		repeat(3) { shiftKey(context, InputConstants.KEY_LEFT) }
		context.waitTicks(2)
		context.takeScreenshot("gallery-text-selection")
		context.input.typeChars("X")
		context.input.pressKey(InputConstants.KEY_RETURN)
		context.waitTicks(2)
		check(state.name == "Hello MeX" && state.submitted == "Hello MeX") { "Text editing: got \"${state.name}\", submitted ${state.submitted}" }

		click(context, state, "dropdown")
		context.waitTicks(6)
		context.takeScreenshot("gallery-dropdown")
		context.input.pressKey(InputConstants.KEY_ESCAPE)
		context.waitTicks(3)
		check(context.computeOnClient<Screen?, RuntimeException> { it.gui.screen() } is DemoGalleryScreen) { "Escape closed the screen, not the menu" }
		click(context, state, "dropdown")
		context.waitTicks(4)
		repeat(1) { context.input.pressKey(InputConstants.KEY_TAB) }
		context.input.pressKey(InputConstants.KEY_RETURN)
		context.waitTicks(3)
		check(state.choice == "Low") { "Dropdown by keyboard: got ${state.choice}" }

		moveTo(context, state, "tooltip")
		context.waitTicks(16)
		context.takeScreenshot("gallery-tooltip")

		moveTo(context, state, "button")
		context.input.scroll(-20.0)
		context.waitTicks(12)
		context.takeScreenshot("gallery-scrolled")
		context.input.scroll(20.0)
		context.waitTicks(12)
		repeat(2) { context.input.pressKey(InputConstants.KEY_TAB) }
		context.waitTicks(4)
		context.takeScreenshot("gallery-keyboard-focus")

		context.input.pressKey(InputConstants.KEY_ESCAPE)
		context.waitTicks(2)
		check(context.computeOnClient<Screen?, RuntimeException> { it.gui.screen() } is DemoMenuScreen) { "Escape did not return to the parent screen" }
	}

	private fun shiftKey(context: ClientGameTestContext, key: Int) = context.runOnClient<RuntimeException> {
		it.gui.screen()!!.keyPressed(KeyEvent(key, 0, 1, false))
	}

	private fun moveTo(context: ClientGameTestContext, state: GalleryState, name: String) {
		val at = state.places.getValue(name)
		context.input.setCursorPos(at.x + at.width / 2.0, at.y + at.height / 2.0)
		context.waitTicks(2)
	}

	private fun click(context: ClientGameTestContext, state: GalleryState, name: String) {
		moveTo(context, state, name)
		context.input.pressMouse(LEFT)
		context.waitTicks(3)
	}

	private fun resize(context: ClientGameTestContext, width: Int, height: Int, guiScale: Int) {
		context.input.resizeWindow(width, height)
		context.runOnClient<RuntimeException> { client ->
			client.options.guiScale().set(guiScale)
			client.resizeGui()
		}
		context.waitTicks(4)
	}

	private const val LEFT = 1
}
