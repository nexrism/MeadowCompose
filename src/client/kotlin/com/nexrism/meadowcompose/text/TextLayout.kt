// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.text

import androidx.compose.runtime.Immutable
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.QuadMode
import com.nexrism.meadowcompose.graphics.Renderer
import com.nexrism.meadowcompose.graphics.TextureRef
import net.minecraft.resources.Identifier
import com.nexrism.meadowcompose.unit.Constraints
import com.nexrism.meadowcompose.unit.Density
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp
import net.minecraft.client.gui.GuiPipeline
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class TextAlign { Start, Center, End }

enum class TextOverflow { Clip, Ellipsis }

@Immutable
data class TextStyle(
	val font: FontFamily = FontFamily.Poppins,
	val size: Dp = 10.dp,
	val weight: FontWeight = FontWeight.Normal,
	val color: Color = Color.Unspecified,
	val align: TextAlign = TextAlign.Start,
	/** Extra space between characters. */
	val letterSpacing: Dp = 0.dp,
	/** Line height as a multiple of the font size, or null for the font's own. */
	val lineHeight: Float? = null,
)

/** Measured text, ready to draw. Sizes are physical pixels. */
class TextLayout internal constructor(
	val text: String,
	private val faces: List<Identifier>,
	internal val fontSize: Int,
	private val align: TextAlign,
	private val lines: List<Line>,
	val width: Int,
	val lineHeight: Int,
) {
	/** Glyph [positions] have one more entry than [codepoints]: the end of the line. [starts] are string indices. */
	internal class Line(val codepoints: IntArray, val positions: FloatArray, val starts: IntArray, val end: Int) {
		val width: Float get() = positions.last()
	}

	/** Looked up on every use, because the cache closes fonts when it is full or resources reload. */
	private val fonts: List<SizedFont> get() = faces.map { FontCache.font(it, fontSize) }

	val lineCount: Int get() = lines.size
	val height: Int get() = lines.size * lineHeight

	private val baseline: Float
		get() {
			val metrics = fonts[0].metrics
			val content = (metrics.ascent + metrics.descent) * fontSize
			return ((lineHeight - content) / 2 + metrics.ascent * fontSize).roundToInt().toFloat()
		}

	private fun lineStart(line: Line, boxWidth: Int): Float = when (align) {
		TextAlign.Start -> 0f
		TextAlign.Center -> ((boxWidth - line.width) / 2).roundToInt().toFloat()
		TextAlign.End -> (boxWidth - line.width).roundToInt().toFloat()
	}

	/** The x position of the caret before string index [index], for single-line text. */
	fun caretX(index: Int): Float {
		val line = lines.first()
		for (i in line.starts.indices) if (line.starts[i] >= index) return line.positions[i]
		return line.width
	}

	/** The string index whose caret is nearest to [x], for single-line text. */
	fun indexAt(x: Float): Int {
		val line = lines.first()
		for (i in line.codepoints.indices) if (x < (line.positions[i] + line.positions[i + 1]) / 2) return line.starts[i]
		return line.end
	}

	internal fun draw(renderer: Renderer, x: Float, y: Float, color: Color, boxWidth: Int = width) {
		// Whole pixels keep glyphs exactly as they were rasterized.
		val snap = renderer.transform == null
		val fonts = fonts
		var top = if (snap) y.roundToInt().toFloat() else y
		for (line in lines) {
			val start = x + lineStart(line, boxWidth)
			for (i in line.codepoints.indices) {
				val pen = start + line.positions[i]
				drawGlyph(renderer, line.codepoints[i], pen, top + baseline, color, snap, fonts)
			}
			top += lineHeight
		}
	}

	private fun drawGlyph(renderer: Renderer, codepoint: Int, pen: Float, baseline: Float, color: Color, snap: Boolean, fonts: List<SizedFont>) {
		if (codepoint == ' '.code) return
		for (font in fonts) {
			if (font.advance(codepoint) == null) continue
			// The nearest pre-shifted copy, drawn at a whole pixel.
			val position = (pen * font.steps).roundToInt()
			val glyph = font.glyph(codepoint, if (snap) position.mod(font.steps) else 0) ?: return
			val x = if (snap) position.floorDiv(font.steps).toFloat() else pen
			val region = glyph.region ?: return
			renderer.mask(region, x + glyph.left, baseline - glyph.top, region.width.toFloat(), region.height.toFloat(), color)
			return
		}
		val x = if (snap) pen.roundToInt().toFloat() else pen
		val scale = VanillaGlyphs.scale(fontSize)
		VanillaGlyphs.quads(codepoint) { renderable, quad ->
			val image = TextureRef(renderable.textureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST))
			val gray = renderable.guiPipeline() === GuiPipeline.TEXT_GRAYSCALE
			val tint = if (gray) color else Color.White.withAlpha(color.alpha)
			renderer.quad(
				if (gray) QuadMode.ImageAsGlyph else QuadMode.Image,
				x + quad.x[0] * scale, baseline + (quad.y[0] - 7) * scale, x + quad.x[2] * scale, baseline + (quad.y[2] - 7) * scale,
				quad.u[0], quad.v[0], quad.u[2], quad.v[2], tint, tint, tint, tint, image = image,
			)
		}
	}
}

/** Measures text outside of the [Text] element, for example to draw it on a `Canvas`. */
object TextMeasurer {
	private data class Key(val text: String, val style: TextStyle, val size: Int, val spacing: Float, val maxWidth: Int, val maxLines: Int, val overflow: TextOverflow, val wrap: Boolean)

	private val cache = object : LinkedHashMap<Key, TextLayout>(64, 0.75f, true) {
		override fun removeEldestEntry(eldest: Map.Entry<Key, TextLayout>) = size > 1024
	}
	private var generation = -1

	fun Density.measure(
		text: String,
		style: TextStyle,
		maxWidth: Int = Constraints.Infinity,
		maxLines: Int = Int.MAX_VALUE,
		overflow: TextOverflow = TextOverflow.Clip,
		wrap: Boolean = true,
	): TextLayout {
		if (generation != FontCache.generation) {
			generation = FontCache.generation
			cache.clear()
		}
		// Color does not change the layout.
		val size = style.size.toPx().roundToInt().coerceIn(4, 512)
		val key = Key(text, style.copy(color = Color.Unspecified), size, style.letterSpacing.toPx(), maxWidth, maxLines, overflow, wrap)
		return cache.getOrPut(key) { build(key) }
	}

	private fun build(key: Key): TextLayout {
		val faces = generateSequence(key.style.font) { it.fallback }.map { it.face(key.style.weight) }.toList()
		val fonts = faces.map { FontCache.font(it, key.size) }
		fun advance(codepoint: Int): Float =
			(fonts.firstNotNullOfOrNull { it.advance(codepoint) } ?: VanillaGlyphs.advance(codepoint, key.size)) + key.spacing

		val limit = if (key.maxWidth == Constraints.Infinity) Float.MAX_VALUE else key.maxWidth.toFloat()
		val lines = ArrayList<TextLayout.Line>()
		var paragraphStart = 0
		for (paragraph in key.text.split('\n')) {
			if (key.wrap) wrap(paragraph, paragraphStart, limit, ::advance, lines) else lines += line(paragraph, paragraphStart, ::advance)
			paragraphStart += paragraph.length + 1
		}
		val truncated = lines.size > key.maxLines
		while (lines.size > key.maxLines.coerceAtLeast(1)) lines.removeLast()
		if (key.overflow == TextOverflow.Ellipsis && (truncated || lines.last().width > limit)) {
			lines[lines.lastIndex] = ellipsize(lines.last(), limit, ::advance)
		}
		val metrics = fonts[0].metrics
		val lineHeight = ((key.style.lineHeight ?: (metrics.ascent + metrics.descent)) * key.size).roundToInt()
		return TextLayout(key.text, faces, key.size, key.style.align, lines, ceil(lines.maxOf { it.width }).toInt(), lineHeight)
	}

	private fun line(text: String, offset: Int, advance: (Int) -> Float): TextLayout.Line {
		val codepoints = text.codePoints().toArray()
		val positions = FloatArray(codepoints.size + 1)
		val starts = IntArray(codepoints.size)
		var index = offset
		for (i in codepoints.indices) {
			starts[i] = index
			index += Character.charCount(codepoints[i])
			positions[i + 1] = positions[i] + advance(codepoints[i])
		}
		return TextLayout.Line(codepoints, positions, starts, index)
	}

	/** Breaks at spaces, or inside a word that is wider than the whole line. */
	private fun wrap(text: String, offset: Int, limit: Float, advance: (Int) -> Float, out: MutableList<TextLayout.Line>) {
		var start = 0
		while (true) {
			var width = 0f
			var i = start
			var lastSpace = -1
			while (i < text.length) {
				val codepoint = text.codePointAt(i)
				if (codepoint == ' '.code) lastSpace = i
				width += advance(codepoint)
				if (width > limit && i > start && codepoint != ' '.code) break
				i += Character.charCount(codepoint)
			}
			if (i >= text.length) {
				out += line(text.substring(start), offset + start, advance)
				return
			}
			val end = if (lastSpace > start) lastSpace else i
			out += line(text.substring(start, end), offset + start, advance)
			start = end
			while (start < text.length && text[start] == ' ') start++
			if (start >= text.length) return
		}
	}

	private fun ellipsize(line: TextLayout.Line, limit: Float, advance: (Int) -> Float): TextLayout.Line {
		val dots = 0x2026
		val dotsWidth = advance(dots)
		var count = line.codepoints.size
		while (count > 0 && line.positions[count] + dotsWidth > limit) count--
		while (count > 0 && line.codepoints[count - 1] == ' '.code) count--
		val positions = line.positions.copyOf(count + 2)
		positions[count + 1] = positions[count] + dotsWidth
		val starts = line.starts.copyOf(count + 1)
		starts[count] = line.starts.getOrElse(count) { line.end }
		return TextLayout.Line(line.codepoints.copyOf(count + 1).also { it[count] = dots }, positions, starts, line.end)
	}
}
