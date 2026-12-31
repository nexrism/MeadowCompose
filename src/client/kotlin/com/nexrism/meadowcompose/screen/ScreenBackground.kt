// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.screen

import com.nexrism.meadowcompose.graphics.Brush
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.Renderer
import com.nexrism.meadowcompose.image.ImageSource
import net.minecraft.client.gui.GuiGraphicsExtractor

/** Drawing functions for a [ScreenBackground]. */
class BackgroundScope internal constructor(private val screen: MeadowScreen, val graphics: GuiGraphicsExtractor) {
	/** Whatever a vanilla screen would show here. */
	fun vanilla() = screen.vanillaBackground(graphics)

	/** Minecraft's rotating title screen panorama, or the player's resource pack version of it. */
	fun panorama() = screen.panorama(graphics)

	/** Blurs everything drawn so far by the strength set in the player's options. Works once per frame. */
	fun blur() = screen.blur(graphics)

	fun fill(color: Color) = fill(Brush.Solid(color))
	fun fill(brush: Brush) = draw { box(brush, 0f, 0f, windowWidth.toFloat(), windowHeight.toFloat(), FloatArray(4), 0f) }

	/** Fills the window with [image], cropping what does not fit. */
	fun image(image: ImageSource, tint: Color = Color.White) = draw {
		val ratio = image.aspectRatio()
		val width = maxOf(windowWidth.toFloat(), windowHeight * ratio)
		val height = width / ratio
		image.draw(this, (windowWidth - width) / 2, (windowHeight - height) / 2, width, height, tint)
	}

	private fun draw(block: Renderer.() -> Unit) {
		val window = net.minecraft.client.Minecraft.getInstance().window
		Renderer(graphics, window.guiScale.toFloat(), window.guiScale, window.width, window.height).apply(block).flush()
	}
}

/** What a [MeadowScreen] draws behind its content. Combine the functions of [BackgroundScope] for your own. */
fun interface ScreenBackground {
	fun draw(scope: BackgroundScope)

	companion object {
		/** The same background as vanilla menus. */
		val Default = ScreenBackground { it.vanilla() }

		/** Nothing: the world, if there is one, stays fully visible. */
		val None = ScreenBackground { }

		/** The title screen panorama, darkened by [dim] and optionally blurred. */
		fun panorama(dim: Color = Color(0x66000000), blur: Boolean = false) = ScreenBackground {
			it.panorama()
			if (blur) it.blur()
			it.fill(dim)
		}

		fun fill(brush: Brush) = ScreenBackground { it.fill(brush) }
		fun fill(color: Color) = fill(Brush.Solid(color))
		fun image(image: ImageSource, tint: Color = Color.White) = ScreenBackground { it.image(image, tint) }
	}
}
