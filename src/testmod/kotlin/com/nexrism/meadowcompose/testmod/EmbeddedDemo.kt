// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.testmod

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mojang.blaze3d.platform.InputConstants
import com.nexrism.meadowcompose.MeadowCompose
import com.nexrism.meadowcompose.component.Button
import com.nexrism.meadowcompose.component.TextField
import com.nexrism.meadowcompose.graphics.Brush
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.DrawScope
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.icon.MeadowIcons
import com.nexrism.meadowcompose.layout.Alignment
import com.nexrism.meadowcompose.layout.Arrangement
import com.nexrism.meadowcompose.layout.Box
import com.nexrism.meadowcompose.layout.Column
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.PlacedBounds
import com.nexrism.meadowcompose.modifier.background
import com.nexrism.meadowcompose.modifier.fillMaxSize
import com.nexrism.meadowcompose.modifier.onPlaced
import com.nexrism.meadowcompose.modifier.padding
import com.nexrism.meadowcompose.modifier.width
import com.nexrism.meadowcompose.screen.MeadowDraw
import com.nexrism.meadowcompose.screen.MeadowUi
import com.nexrism.meadowcompose.text.Text
import com.nexrism.meadowcompose.text.TextStyle
import com.nexrism.meadowcompose.unit.dp
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

/** Drawing outside of a MeadowScreen: on the HUD, over a vanilla screen and inside an ordinary Screen. */
object EmbeddedDemo {
	var ticks by mutableIntStateOf(0)
	val hud = MeadowUi {
		Box(Modifier.fillMaxSize().padding(6.dp), Alignment.TopEnd) {
			Column(Modifier.background(Color(0xAA101820), Shape(6.dp)).padding(6.dp)) {
				Text("Composable HUD")
				Text("Ticks: $ticks")
			}
		}
	}

	/** While true, draws text in ever new sizes, which fills the glyph atlas again and again. */
	var stress = false
	private var stressSize = 20

	fun register() {
		HudElementRegistry.addLast(MeadowCompose.id("embedded_test")) { graphics ->
			hud.draw(graphics)
			card(graphics, "Direct HUD")
		}
		ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
			if (screen is TitleScreen) ScreenEvents.afterExtract(screen).register { _, graphics -> card(graphics, "On the title screen") }
		}
	}

	/** The same card plainly, moved and scaled by the pose, and cut in half by the scissor. */
	private fun card(graphics: GuiGraphicsExtractor, label: String) {
		val content: DrawScope.() -> Unit = {
			drawShadow(Color(0x80000000), 8.dp, Shape(6.dp))
			drawRect(Brush.vertical(Color(0xFF4FC3F7), Color(0xFF2962FF)), shape = Shape(6.dp))
			drawIcon(MeadowIcons.Settings, 14.dp.toPx(), 6.dp.toPx(), 5.dp.toPx())
			drawText(label, TextStyle(), 24.dp.toPx(), 5.dp.toPx())
		}
		MeadowDraw.draw(graphics, 6.dp, 6.dp, 130.dp, 24.dp, block = content)
		val pose = graphics.pose()
		pose.pushMatrix()
		pose.translate(6f, 40f)
		MeadowDraw.draw(graphics, width = 130.dp, height = 24.dp, block = content)
		pose.translate(0f, 34f)
		pose.scale(1.5f, 1.5f)
		MeadowDraw.draw(graphics, width = 130.dp, height = 24.dp, block = content)
		pose.popMatrix()
		graphics.enableScissor(0, 120, 71, 160)
		MeadowDraw.draw(graphics, 6.dp, 124.dp, 130.dp, 24.dp, block = content)
		graphics.disableScissor()
		if (stress) MeadowDraw.draw(graphics, 6.dp, 170.dp) {
			repeat(4) { drawText("Meadow", TextStyle(size = (20 + stressSize++ % 60).dp), 0f, it * 60f) }
		}
	}
}

/** An ordinary Minecraft screen that hosts composable content. */
class PlainScreen : Screen(Component.literal("Plain screen")) {
	var clicks by mutableIntStateOf(0)
	var text by mutableStateOf("")
	val places = HashMap<String, PlacedBounds>()
	private val ui = MeadowUi {
		Box(Modifier.fillMaxSize(), Alignment.Center) {
			Column(Modifier.width(180.dp), Arrangement.spacedBy(6.dp)) {
				Text("Clicked $clicks times")
				Button("Click me", { clicks++ }, Modifier.onPlaced { places["button"] = it })
				TextField(text, { text = it }, Modifier.onPlaced { places["field"] = it })
			}
		}
	}

	override fun extractRenderState(graphics: GuiGraphicsExtractor) {
		super.extractRenderState(graphics)
		ui.draw(graphics)
	}

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean) = ui.mouseClicked(event) || super.mouseClicked(event, doubleClick)
	override fun mouseReleased(event: MouseButtonEvent) = ui.mouseReleased(event) || super.mouseReleased(event)
	override fun keyPressed(event: KeyEvent) = ui.keyPressed(event) || super.keyPressed(event)
	override fun charTyped(event: CharacterEvent) = ui.charTyped(event) || super.charTyped(event)
	override fun isInputCaptured() = ui.capturesText || super.isInputCaptured()
	override fun removed() = ui.close()
}

object EmbeddedGameTest : FabricClientGameTest {
	override fun runTest(context: ClientGameTestContext) {
		if (System.getProperty("meadowcompose.test") != "embedded") return
		context.waitForScreen(TitleScreen::class.java)
		context.input.resizeWindow(1280, 720)
		context.runOnClient<RuntimeException> { client ->
			client.options.guiScale().set(2)
			client.resizeGui()
		}
		context.waitTicks(20)
		context.takeScreenshot("embedded-title")

		val screen = context.computeOnClient<PlainScreen, RuntimeException> { PlainScreen() }
		plainScreen(context, screen)
		context.takeScreenshot("embedded-plain-screen")
		context.setScreen { TitleScreen() }

		context.worldBuilder().create().use {
			context.waitTicks(20)
			context.runOnClient<RuntimeException> { EmbeddedDemo.ticks = 42 }
			context.waitTicks(2)
			context.takeScreenshot("embedded-hud")

			EmbeddedDemo.stress = true
			val busy = context.computeOnClient<PlainScreen, RuntimeException> { PlainScreen() }
			plainScreen(context, busy)
			context.waitTicks(60)
			context.takeScreenshot("embedded-hud-and-screen-atlas-full")
			EmbeddedDemo.stress = false
			context.setScreen { null }
			context.runOnClient<RuntimeException> { EmbeddedDemo.hud.close() }
			context.waitTicks(3)
			context.takeScreenshot("embedded-hud-restarted")
		}
	}

	private fun plainScreen(context: ClientGameTestContext, screen: PlainScreen) {
		context.setScreen { screen }
		context.waitTicks(4)
		click(context, screen, "button")
		check(screen.clicks == 1) { "Button in a plain screen: expected 1 click, got ${screen.clicks}" }
		click(context, screen, "field")
		context.input.typeChars("Typed")
		context.input.pressKey(InputConstants.KEY_BACKSPACE)
		context.waitTicks(2)
		check(screen.text == "Type") { "Text field in a plain screen: got \"${screen.text}\"" }
	}

	private fun click(context: ClientGameTestContext, screen: PlainScreen, name: String) {
		val at = screen.places.getValue(name)
		context.input.setCursorPos(at.x + at.width / 2.0, at.y + at.height / 2.0)
		context.waitTicks(2)
		context.input.pressMouse(1)
		context.waitTicks(3)
	}
}
