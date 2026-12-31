// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.text

import com.mojang.blaze3d.font.GlyphBitmap
import com.mojang.blaze3d.font.GlyphInfo
import com.mojang.blaze3d.font.GlyphProvider
import com.mojang.blaze3d.font.UnbakedGlyph
import com.mojang.blaze3d.vertex.VertexConsumer
import com.nexrism.meadowcompose.MeadowCompose
import com.nexrism.meadowcompose.graphics.MaskAtlas
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.font.TextRenderable
import net.minecraft.client.gui.font.glyphs.BakedGlyph
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition
import net.minecraft.network.chat.Style
import net.minecraft.resources.Identifier
import org.slf4j.LoggerFactory
import java.nio.ByteBuffer

/** Line metrics as fractions of the font size. */
internal class FontMetrics(val ascent: Float, val descent: Float) {
	companion object {
		val Default = FontMetrics(1f, 0.3f)

		/** Reads the `head` and `hhea` tables, which Minecraft's font system does not expose. */
		fun read(bytes: ByteArray): FontMetrics {
			val data = ByteBuffer.wrap(bytes)
			var head = -1
			var hhea = -1
			for (i in 0 until data.getShort(4)) {
				val entry = 12 + i * 16
				when (data.getInt(entry)) {
					0x68656164 -> head = data.getInt(entry + 8)
					0x68686561 -> hhea = data.getInt(entry + 8)
				}
			}
			if (head < 0 || hhea < 0) return Default
			val unitsPerEm = data.getShort(head + 18).toFloat()
			return FontMetrics(data.getShort(hhea + 4) / unitsPerEm, -data.getShort(hhea + 6) / unitsPerEm)
		}
	}
}

/** [left] and [top] are pixels from the pen position to the bitmap; [top] counts up from the baseline. */
internal class Glyph(val left: Float, val top: Float, val region: MaskAtlas.Region?)

/** A font file. [reference] is loaded large, because Minecraft's provider rounds advances to whole pixels at small sizes. */
internal class FontFace(val id: Identifier, val metrics: FontMetrics, val reference: GlyphProvider?)

/** One font file at one pixel size, rasterized by Minecraft's TrueType provider. */
internal class SizedFont(private val face: FontFace, val size: Int) {
	val metrics: FontMetrics get() = face.metrics

	/** Glyphs start on fractions of a pixel in small text, where whole pixels would make the spacing visibly uneven. */
	val steps = if (size <= 32) 4 else 1
	private val providers = arrayOfNulls<GlyphProvider>(steps)
	private val glyphs = Array(steps) { HashMap<Int, Glyph>() }
	private var generation = MaskAtlas.generation

	/** The exact width of [codepoint], or null if this font does not have it. */
	fun advance(codepoint: Int): Float? = face.reference?.getGlyph(codepoint)?.info()?.let { it.advance * size / FontCache.REFERENCE_SIZE }

	/** The glyph rasterized [step] / [steps] of a pixel to the right. */
	fun glyph(codepoint: Int, step: Int): Glyph? {
		if (generation != MaskAtlas.generation) {
			generation = MaskAtlas.generation
			glyphs.forEach { it.clear() }
		}
		glyphs[step][codepoint]?.let { return it }
		val provider = providers[step] ?: FontCache.provider(face.id, size, step.toFloat() / steps).also { providers[step] = it }
		return provider.getGlyph(codepoint)?.let(::bake)?.also { glyphs[step][codepoint] = it }
	}

	/** Null only while the atlas has no room; the glyph then appears on the next frame. */
	private fun bake(glyph: UnbakedGlyph): Glyph? {
		var bitmap: GlyphBitmap? = null
		glyph.bake(object : UnbakedGlyph.Stitcher {
			override fun stitch(info: GlyphInfo, glyphBitmap: GlyphBitmap): BakedGlyph {
				bitmap = glyphBitmap
				return NoGlyph
			}

			override fun getMissing(): BakedGlyph = NoGlyph
		})
		val source = bitmap ?: return Glyph(0f, 0f, null)
		val region = MaskAtlas.add(source.pixelWidth, source.pixelHeight) { texture, x, y -> source.upload(x, y, texture) } ?: return null
		return Glyph(source.bearingLeft, source.bearingTop, region)
	}

	fun close() = providers.forEach { it?.close() }

	private object NoGlyph : BakedGlyph {
		override fun info(): GlyphInfo = GlyphInfo.simple(0f)
		override fun createGlyph(x: Float, y: Float, color: Int, shadowColor: Int, style: Style, boldOffset: Float, shadowOffset: Float): TextRenderable.Styled? = null
	}
}

internal object FontCache {
	const val REFERENCE_SIZE = 512
	private const val MAX_FONTS = 64
	private val logger = LoggerFactory.getLogger(MeadowCompose.MOD_ID)

	private val fonts = object : LinkedHashMap<Pair<Identifier, Int>, SizedFont>(16, 0.75f, true) {
		override fun removeEldestEntry(eldest: Map.Entry<Pair<Identifier, Int>, SizedFont>): Boolean {
			if (size <= MAX_FONTS) return false
			eldest.value.close()
			return true
		}
	}
	private val faces = HashMap<Identifier, FontFace>()

	/** Changes on resource reload, which makes measured text stale. */
	var generation = 0
		private set

	fun font(face: Identifier, size: Int): SizedFont = fonts.getOrPut(face to size) { SizedFont(faces.getOrPut(face) { loadFace(face) }, size) }

	fun provider(face: Identifier, size: Int, shift: Float): GlyphProvider =
		TrueTypeGlyphProviderDefinition(face, size.toFloat(), 1f, TrueTypeGlyphProviderDefinition.Shift(shift, 0f), "")
			.unpack().left().orElseThrow().load(Minecraft.getInstance().resourceManager)

	private fun loadFace(face: Identifier): FontFace = try {
		val metrics = FontMetrics.read(Minecraft.getInstance().resourceManager.open(face.withPrefix("font/")).use { it.readAllBytes() })
		FontFace(face, metrics, provider(face, REFERENCE_SIZE, 0f))
	} catch (e: Exception) {
		logger.error("Could not load font {}; using Minecraft's font instead", face, e)
		FontFace(face, FontMetrics.Default, null)
	}

	fun reset() {
		fonts.values.forEach { it.close() }
		fonts.clear()
		faces.values.forEach { it.reference?.close() }
		faces.clear()
		generation++
	}
}

/** Characters no registered font has, taken from Minecraft's default font and scaled to match. */
internal object VanillaGlyphs {
	/** Vanilla capitals are 7 units tall and Poppins' are 0.7 em, so 10 px text shows vanilla glyphs at their own size. */
	fun scale(fontSize: Int): Float = (fontSize / 10f * 2).toInt().coerceAtLeast(2) / 2f

	fun advance(codepoint: Int, fontSize: Int): Float =
		Minecraft.getInstance().font.splitter.stringWidth(Character.toString(codepoint)) * scale(fontSize)

	/** Calls [draw] with each textured quad of the glyph, in vanilla units with the baseline at y = 7. */
	fun quads(codepoint: Int, draw: (TextRenderable, QuadCapture) -> Unit) {
		val text = Minecraft.getInstance().font.prepareText(Character.toString(codepoint), 0f, 0f, -1, false, 0)
		text.visit(object : net.minecraft.client.gui.Font.GlyphVisitor {
			override fun acceptRenderable(renderable: TextRenderable) {
				val capture = QuadCapture()
				renderable.render(org.joml.Matrix4f(), capture, 0xF000F0, true)
				if (capture.count >= 4) draw(renderable, capture)
			}
		})
	}
}

/** Records the corners of the first quad that a vanilla glyph draws. */
internal class QuadCapture : VertexConsumer {
	val x = FloatArray(4)
	val y = FloatArray(4)
	val u = FloatArray(4)
	val v = FloatArray(4)
	var count = 0
		private set

	override fun addVertex(x: Float, y: Float, z: Float): VertexConsumer {
		if (count < 4) {
			this.x[count] = x
			this.y[count] = y
		}
		count++
		return this
	}

	override fun setUv(u: Float, v: Float): VertexConsumer {
		if (count in 1..4) {
			this.u[count - 1] = u
			this.v[count - 1] = v
		}
		return this
	}

	override fun setColor(r: Int, g: Int, b: Int, a: Int): VertexConsumer = this
	override fun setColor(color: Int): VertexConsumer = this
	override fun setUv1(u: Int, v: Int): VertexConsumer = this
	override fun setUv2(u: Int, v: Int): VertexConsumer = this
	override fun setUv3(u: Float, v: Float): VertexConsumer = this
	override fun setNormal(x: Float, y: Float, z: Float): VertexConsumer = this
	override fun setLineWidth(width: Float): VertexConsumer = this
}
