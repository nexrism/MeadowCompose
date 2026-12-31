// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.screen

import androidx.compose.runtime.Composable
import com.nexrism.meadowcompose.theme.MeadowTheme
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.PreeditEvent
import net.minecraft.network.chat.Component

/** How large one dp is. */
sealed interface UiScale {
	fun pxPerDp(guiScale: Int, windowWidth: Int, windowHeight: Int): Float

	/** One dp is one GUI pixel, so the UI follows the player's GUI scale setting. */
	data object Gui : UiScale {
		override fun pxPerDp(guiScale: Int, windowWidth: Int, windowHeight: Int) = guiScale.toFloat()
	}

	/** Follows the GUI scale, but shrinks if the window would have less than [width] x [height] dp. */
	data class Fit(val width: Int, val height: Int) : UiScale {
		override fun pxPerDp(guiScale: Int, windowWidth: Int, windowHeight: Int) =
			minOf(guiScale.toFloat(), windowWidth / width.toFloat(), windowHeight / height.toFloat()).coerceAtLeast(0.25f)
	}

	/** Ignores the GUI scale. */
	data class Fixed(val scale: Float) : UiScale {
		override fun pxPerDp(guiScale: Int, windowWidth: Int, windowHeight: Int) = scale
	}
}

/**
 * A Minecraft screen whose content is a composable function:
 *
 * ```
 * class MyScreen : MeadowScreen(Component.literal("My screen")) {
 *     @Composable
 *     override fun Content() {
 *         Box(Modifier.fillMaxSize(), Alignment.Center) { Button("Hello", onClick = ::onClose) }
 *     }
 * }
 * ```
 *
 * The composition starts when the screen opens and is disposed when it closes, so `remember` does not survive reopening.
 * [parent] is shown again when the screen closes.
 */
open class MeadowScreen(title: Component, private val parent: Screen? = null) : Screen(title) {
	private val ui = MeadowUi(javaClass.name, { uiScale }, { this }) { MeadowTheme(theme) { Content() } }

	/** What is drawn behind the content. */
	protected open val background: ScreenBackground get() = ScreenBackground.Default
	open val uiScale: UiScale get() = UiScale.Gui

	/** The theme around [Content]. */
	protected open val theme: MeadowTheme get() = MeadowTheme.Default

	@Composable
	protected open fun Content() {
	}

	override fun extractBackground(graphics: GuiGraphicsExtractor) = background.draw(BackgroundScope(this, graphics))

	internal fun vanillaBackground(graphics: GuiGraphicsExtractor) = super.extractBackground(graphics)
	internal fun panorama(graphics: GuiGraphicsExtractor) = extractPanorama(graphics)
	internal fun blur(graphics: GuiGraphicsExtractor) = extractBlurredBackground(graphics)

	override fun extractRenderState(graphics: GuiGraphicsExtractor) {
		ui.draw(graphics, hover = true)
		super.extractRenderState(graphics)
	}

	/** Called when another screen replaces this one. Overriding methods must call super. */
	override fun removed() {
		ui.close()
	}

	override fun onClose() = minecraft.gui.setScreen(parent)

	/** Layout follows the window every frame, so there are no widgets to rebuild. */
	override fun repositionElements() = Unit

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean =
		ui.mouseClicked(event) || super.mouseClicked(event, doubleClick)

	override fun mouseReleased(event: MouseButtonEvent): Boolean =
		ui.mouseReleased(event) || super.mouseReleased(event)

	override fun mouseScrolled(x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean =
		ui.mouseScrolled(x, y, scrollX, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY)

	override fun keyPressed(event: KeyEvent): Boolean = ui.keyPressed(event) || super.keyPressed(event)
	override fun charTyped(event: CharacterEvent): Boolean = ui.charTyped(event) || super.charTyped(event)
	override fun preeditUpdated(event: PreeditEvent?): Boolean = ui.preeditUpdated(event) || super.preeditUpdated(event)
	override fun isInputCaptured(): Boolean = ui.capturesText || super.isInputCaptured()

	companion object {
		/** Opens [screen] from any thread. */
		fun open(screen: Screen) = Minecraft.getInstance().let { client -> client.execute { client.gui.setScreen(screen) } }
	}
}
