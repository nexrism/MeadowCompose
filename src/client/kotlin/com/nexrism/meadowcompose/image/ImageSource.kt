// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.image

import androidx.compose.runtime.Immutable
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.QuadMode
import com.nexrism.meadowcompose.graphics.Renderer
import com.nexrism.meadowcompose.graphics.TextureRef
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier

/**
 * A texture, or part of one. [texture] is a full texture location such as `mymod:textures/gui/logo.png`, or the name of a
 * texture registered in Minecraft's texture manager.
 */
@Immutable
data class ImageSource(
	val texture: Identifier,
	/** Keeps square, sharp pixels when enlarged. Use it for pixel art. */
	val pixelated: Boolean = false,
	/** The part to show, as fractions of the texture from 0 to 1. */
	val u0: Float = 0f,
	val v0: Float = 0f,
	val u1: Float = 1f,
	val v1: Float = 1f,
) {
	/** A part given in texels, for example from a sprite sheet. */
	fun region(x: Int, y: Int, width: Int, height: Int, textureWidth: Int, textureHeight: Int) = copy(
		u0 = x / textureWidth.toFloat(), v0 = y / textureHeight.toFloat(),
		u1 = (x + width) / textureWidth.toFloat(), v1 = (y + height) / textureHeight.toFloat(),
	)

	private fun ref(): TextureRef {
		val handle = Minecraft.getInstance().textureManager.getTexture(texture)
		return TextureRef(handle.textureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
	}

	/** Width divided by height of the visible part. */
	internal fun aspectRatio(): Float {
		val gpu = ref().view.texture()
		return gpu.getWidth(0) * (u1 - u0) / (gpu.getHeight(0) * (v1 - v0))
	}

	internal fun draw(renderer: Renderer, x: Float, y: Float, w: Float, h: Float, tint: Color) =
		renderer.quad(if (pixelated) QuadMode.ImagePixelated else QuadMode.Image, x, y, x + w, y + h, u0, v0, u1, v1, tint, tint, tint, tint, image = ref())
}
