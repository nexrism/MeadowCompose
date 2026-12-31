// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.graphics

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.textures.GpuSampler
import com.mojang.renderpearl.api.textures.GpuTextureView
import com.nexrism.meadowcompose.MeadowCompose
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.state.gui.GuiElementRenderState

/** The fragment shader's modes. Keep in sync with ui.fsh. */
internal enum class QuadMode { Shape, Shadow, Glyph, Image, ImagePremultiplied, ImagePixelated, ImageAsGlyph }

internal data class TextureRef(val view: GpuTextureView, val sampler: GpuSampler)

internal object UiPipeline {
	/** Vanilla's attribute names, because its vertex writer only knows those. The shader gives them new meanings. */
	private val FORMAT: VertexFormat = VertexFormat.builder(0)
		.addAttribute("Position", GpuFormat.RGB32_FLOAT)
		.addAttribute("Color", GpuFormat.RGBA8_UNORM)
		.addAttribute("UV0", GpuFormat.RG32_FLOAT)
		.addAttribute("UV1", GpuFormat.RG16_SINT)
		.addAttribute("UV2", GpuFormat.RG16_SINT)
		.addAttribute("UV3", GpuFormat.RG32_FLOAT)
		.addAttribute("Normal", GpuFormat.RGBA8_SNORM)
		.addAttribute("LineWidth", GpuFormat.R32_FLOAT)
		.build()

	val PIPELINE: GuiPipeline = GuiPipeline.of {
		RenderPipeline.builder()
			.withLocation(MeadowCompose.id("pipeline/ui"))
			.withVertexShader(MeadowCompose.id("core/ui"))
			.withFragmentShader(MeadowCompose.id("core/ui"))
			.withBindGroupLayout(BindGroupLayouts.GLOBALS)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
			.withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
			.withVertexBinding(0, FORMAT)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.build()
	}
}

/**
 * A run of quads drawn in order with one draw call. Its bounds cover the whole window, which makes Minecraft
 * stack batches strictly in the order they were added.
 */
internal class QuadBatch(private val guiScale: Int, private val window: ScreenRectangle, var image: TextureRef?) : GuiElementRenderState {
	private var floats = FloatArray(FLOATS * 4 * 64)
	private var ints = IntArray(INTS * 4 * 64)
	private var count = 0

	fun vertex(x: Float, y: Float, color: Int, u: Float, v: Float, a: Float, b: Float, packed: Float, clipMin: Int, clipMax: Int, modeAndRadius: Int) {
		if ((count + 1) * FLOATS > floats.size) {
			floats = floats.copyOf(floats.size * 2)
			ints = ints.copyOf(ints.size * 2)
		}
		var i = count * FLOATS
		floats[i++] = x
		floats[i++] = y
		floats[i++] = u
		floats[i++] = v
		floats[i++] = a
		floats[i++] = b
		floats[i] = packed
		i = count * INTS
		ints[i++] = color
		ints[i++] = clipMin
		ints[i++] = clipMax
		ints[i] = modeAndRadius
		count++
	}

	override fun buildVertices(consumer: VertexConsumer) {
		val scale = guiScale.toFloat()
		for (vertex in 0 until count) {
			val f = vertex * FLOATS
			val i = vertex * INTS
			val clipMin = ints[i + 1]
			val clipMax = ints[i + 2]
			val mode = ints[i + 3] and 0xFF
			val radius = ints[i + 3] ushr 8
			consumer.addVertex(floats[f] / scale, floats[f + 1] / scale, scale)
				.setColor(ints[i])
				.setUv(floats[f + 2], floats[f + 3])
				.setUv1(clipMin shr 16, clipMin.toShort().toInt())
				.setUv2(clipMax shr 16, clipMax.toShort().toInt())
				.setUv3(floats[f + 4], floats[f + 5])
				.setNormal(snorm(mode), snorm(radius and 127), snorm(radius shr 7))
				.setLineWidth(floats[f + 6])
		}
	}

	override fun pipeline(): GuiPipeline = UiPipeline.PIPELINE

	override fun textureSetup(): TextureSetup {
		val atlas = MaskAtlas.texture
		val second = image ?: atlas
		return TextureSetup.doubleTexture(atlas.view, atlas.sampler, second.view, second.sampler)
	}

	override fun scissorArea(): ScreenRectangle? = null
	override fun bounds(): ScreenRectangle = window

	private companion object {
		const val FLOATS = 7
		const val INTS = 4

		/** The vertex writer truncates value * 127, so aim for the middle of the step. */
		fun snorm(value: Int): Float = if (value == 0) 0f else (value + 0.5f) / 127f
	}
}
