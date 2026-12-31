// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.graphics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An outline made of lines and curves. Build it with the functions below or from SVG path data with [parse].
 * Paths are rasterized once per size and then reused, so keep a path in `remember` instead of rebuilding it each frame.
 */
class Path {
	internal class Contour(val points: ArrayList<Float> = ArrayList(), var closed: Boolean = false)

	private val commands = ArrayList<(Flattener) -> Unit>()
	private val key = Any()

	fun moveTo(x: Float, y: Float) = add { it.moveTo(x, y) }
	fun lineTo(x: Float, y: Float) = add { it.lineTo(x, y) }
	fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) = add { it.cubicTo(x1, y1, x2, y2, x, y) }
	fun quadTo(x1: Float, y1: Float, x: Float, y: Float) = add { it.quadTo(x1, y1, x, y) }
	fun close() = add { it.close() }

	/** An SVG-style elliptical arc from the current point to ([x], [y]). */
	fun arcTo(rx: Float, ry: Float, rotation: Float, largeArc: Boolean, sweep: Boolean, x: Float, y: Float) =
		add { it.arcTo(rx, ry, rotation, largeArc, sweep, x, y) }

	fun circle(cx: Float, cy: Float, radius: Float): Path = ellipse(cx, cy, radius, radius)

	fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float): Path {
		moveTo(cx - rx, cy)
		arcTo(rx, ry, 0f, false, true, cx + rx, cy)
		arcTo(rx, ry, 0f, false, true, cx - rx, cy)
		return close()
	}

	fun roundRect(x: Float, y: Float, width: Float, height: Float, radius: Float): Path {
		val r = radius.coerceIn(0f, minOf(width, height) / 2f)
		moveTo(x + r, y)
		lineTo(x + width - r, y)
		if (r > 0f) arcTo(r, r, 0f, false, true, x + width, y + r)
		lineTo(x + width, y + height - r)
		if (r > 0f) arcTo(r, r, 0f, false, true, x + width - r, y + height)
		lineTo(x + r, y + height)
		if (r > 0f) arcTo(r, r, 0f, false, true, x, y + height - r)
		lineTo(x, y + r)
		if (r > 0f) arcTo(r, r, 0f, false, true, x + r, y)
		return close()
	}

	private fun add(command: (Flattener) -> Unit): Path {
		commands += command
		return this
	}

	internal fun cacheKey(): Any = key to commands.size
	internal fun flatten(scale: Float): List<Contour> = Flattener(scale).also { f -> commands.forEach { it(f) } }.contours

	companion object {
		/** Parses the `d` attribute of an SVG path. Throws [IllegalArgumentException] if it is malformed. */
		fun parse(data: String): Path = Path().also { SvgPathParser(data, it).parse() }
	}
}

/** Turns curves into short lines, about a third of a pixel accurate at the given scale. */
internal class Flattener(private val scale: Float) {
	val contours = ArrayList<Path.Contour>()
	private var current: Path.Contour? = null
	private var startX = 0f
	private var startY = 0f
	private var x = 0f
	private var y = 0f

	fun moveTo(x: Float, y: Float) {
		current = null
		startX = x
		startY = y
		this.x = x
		this.y = y
	}

	fun lineTo(x: Float, y: Float) {
		val contour = current ?: Path.Contour().also {
			it.points += startX * scale
			it.points += startY * scale
			contours += it
			current = it
		}
		contour.points += x * scale
		contour.points += y * scale
		this.x = x
		this.y = y
	}

	fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) {
		val x0 = this.x
		val y0 = this.y
		val length = (hypot(x1 - x0, y1 - y0) + hypot(x2 - x1, y2 - y1) + hypot(x - x2, y - y2)) * scale
		val steps = ceil(sqrt(length) * 1.5f).toInt().coerceIn(4, 96)
		for (i in 1..steps) {
			val t = i / steps.toFloat()
			val u = 1 - t
			lineTo(
				u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x,
				u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y,
			)
		}
	}

	fun quadTo(x1: Float, y1: Float, x: Float, y: Float) = cubicTo(
		this.x + (x1 - this.x) * 2 / 3, this.y + (y1 - this.y) * 2 / 3,
		x + (x1 - x) * 2 / 3, y + (y1 - y) * 2 / 3, x, y,
	)

	/** Endpoint to center conversion, from the SVG specification, appendix B.2.4. */
	fun arcTo(rxIn: Float, ryIn: Float, rotation: Float, largeArc: Boolean, sweep: Boolean, x: Float, y: Float) {
		var rx = abs(rxIn)
		var ry = abs(ryIn)
		val x0 = this.x
		val y0 = this.y
		if (rx == 0f || ry == 0f || (x0 == x && y0 == y)) return lineTo(x, y)
		val phi = rotation * PI.toFloat() / 180f
		val c = cos(phi)
		val s = sin(phi)
		val px = c * (x0 - x) / 2 + s * (y0 - y) / 2
		val py = -s * (x0 - x) / 2 + c * (y0 - y) / 2
		val lambda = px * px / (rx * rx) + py * py / (ry * ry)
		if (lambda > 1f) {
			rx *= sqrt(lambda)
			ry *= sqrt(lambda)
		}
		val denominator = rx * rx * py * py + ry * ry * px * px
		var factor = sqrt(((rx * rx * ry * ry - denominator) / denominator).coerceAtLeast(0f))
		if (largeArc == sweep) factor = -factor
		val cxp = factor * rx * py / ry
		val cyp = -factor * ry * px / rx
		val cx = c * cxp - s * cyp + (x0 + x) / 2
		val cy = s * cxp + c * cyp + (y0 + y) / 2
		fun angle(ux: Float, uy: Float, vx: Float, vy: Float): Float {
			val a = acos(((ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy))).coerceIn(-1f, 1f))
			return if (ux * vy - uy * vx < 0) -a else a
		}
		val start = angle(1f, 0f, (px - cxp) / rx, (py - cyp) / ry)
		var delta = angle((px - cxp) / rx, (py - cyp) / ry, (-px - cxp) / rx, (-py - cyp) / ry)
		val turn = 2 * PI.toFloat()
		if (!sweep && delta > 0) delta -= turn
		if (sweep && delta < 0) delta += turn
		val steps = ceil(sqrt(maxOf(rx, ry) * scale) * abs(delta) * 1.2f).toInt().coerceIn(4, 128)
		for (i in 1 until steps) {
			val a = start + delta * i / steps
			lineTo(c * rx * cos(a) - s * ry * sin(a) + cx, s * rx * cos(a) + c * ry * sin(a) + cy)
		}
		lineTo(x, y)
	}

	fun close() {
		val contour = current ?: return
		contour.closed = true
		current = null
		x = startX
		y = startY
	}
}

private class SvgPathParser(private val text: String, private val path: Path) {
	private var at = 0

	private fun skip() {
		while (at < text.length && (text[at].isWhitespace() || text[at] == ',')) at++
	}

	private fun hasNumber(): Boolean {
		skip()
		return at < text.length && (text[at].isDigit() || text[at] in "+-.")
	}

	private fun number(): Float {
		skip()
		val start = at
		if (at < text.length && text[at] in "+-") at++
		var dot = false
		while (at < text.length) {
			val c = text[at]
			if (c == '.' && !dot) dot = true
			else if ((c == 'e' || c == 'E') && at > start) { if (at + 1 < text.length && text[at + 1] in "+-") at++ }
			else if (!c.isDigit()) break
			at++
		}
		return text.substring(start, at).toFloatOrNull() ?: throw IllegalArgumentException("Bad number at $start in path \"$text\"")
	}

	/** Arc flags may be written without separators, as in "a1 1 0 01.5.5". */
	private fun flag(): Boolean {
		skip()
		require(at < text.length && text[at] in "01") { "Bad arc flag at $at in path \"$text\"" }
		return text[at++] == '1'
	}

	fun parse() {
		var x = 0f
		var y = 0f
		var startX = 0f
		var startY = 0f
		var controlX = 0f
		var controlY = 0f
		var command = ' '
		var previous = ' '
		while (true) {
			skip()
			if (at >= text.length) return
			if (text[at].isLetter()) command = text[at++]
			else require(command != ' ' && command.uppercaseChar() != 'Z') { "Expected a command at $at in path \"$text\"" }
			val dx = if (command.isLowerCase()) x else 0f
			val dy = if (command.isLowerCase()) y else 0f
			when (command.uppercaseChar()) {
				'M' -> {
					x = number() + dx
					y = number() + dy
					startX = x
					startY = y
					path.moveTo(x, y)
					command = if (command == 'm') 'l' else 'L'
				}
				'L' -> { x = number() + dx; y = number() + dy; path.lineTo(x, y) }
				'H' -> { x = number() + dx; path.lineTo(x, y) }
				'V' -> { y = number() + dy; path.lineTo(x, y) }
				'C', 'S' -> {
					val smooth = command.uppercaseChar() == 'S'
					val x1 = if (!smooth) number() + dx else if (previous in "CS") 2 * x - controlX else x
					val y1 = if (!smooth) number() + dy else if (previous in "CS") 2 * y - controlY else y
					controlX = number() + dx
					controlY = number() + dy
					x = number() + dx
					y = number() + dy
					path.cubicTo(x1, y1, controlX, controlY, x, y)
				}
				'Q', 'T' -> {
					val smooth = command.uppercaseChar() == 'T'
					controlX = if (!smooth) number() + dx else if (previous in "QT") 2 * x - controlX else x
					controlY = if (!smooth) number() + dy else if (previous in "QT") 2 * y - controlY else y
					x = number() + dx
					y = number() + dy
					path.quadTo(controlX, controlY, x, y)
				}
				'A' -> {
					val rx = number()
					val ry = number()
					val rotation = number()
					val large = flag()
					val sweep = flag()
					x = number() + dx
					y = number() + dy
					path.arcTo(rx, ry, rotation, large, sweep, x, y)
				}
				'Z' -> { path.close(); x = startX; y = startY }
				else -> throw IllegalArgumentException("Unknown command '$command' in path \"$text\"")
			}
			previous = command.uppercaseChar()
			if (previous != 'Z' && !hasNumber()) {
				skip()
				require(at >= text.length || text[at].isLetter()) { "Unexpected '${text[at]}' at $at in path \"$text\"" }
			}
		}
	}
}

/** Draws paths into an 8-bit coverage mask using the distance from each pixel center to the outline. */
internal class MaskCanvas(private val width: Int, private val height: Int) {
	private val coverage = FloatArray(width * height)

	/** [strokeWidth] in pixels, or null to fill. Offsets shift the path inside the mask. */
	fun draw(contours: List<Path.Contour>, strokeWidth: Float?, offsetX: Float = 0f, offsetY: Float = 0f) {
		val reach = (strokeWidth ?: 0f) / 2f + 1f
		val distances = FloatArray(width * height) { Float.MAX_VALUE }
		val winding = if (strokeWidth == null) IntArray(width * height) else null
		for (contour in contours) {
			val p = contour.points
			val n = p.size / 2
			val segments = if (contour.closed || winding != null) n else n - 1
			for (i in 0 until segments) {
				val j = (i + 1) % n
				segment(p[i * 2] + offsetX, p[i * 2 + 1] + offsetY, p[j * 2] + offsetX, p[j * 2 + 1] + offsetY, reach, distances, winding)
			}
		}
		for (i in coverage.indices) {
			val d = if (distances[i] == Float.MAX_VALUE) Float.MAX_VALUE else sqrt(distances[i])
			val value = when {
				strokeWidth != null -> strokeWidth / 2f - d + 0.5f
				winding!![i] != 0 -> 0.5f + d
				else -> 0.5f - d
			}
			coverage[i] = maxOf(coverage[i], value.coerceIn(0f, 1f))
		}
	}

	private fun segment(x0: Float, y0: Float, x1: Float, y1: Float, reach: Float, distances: FloatArray, winding: IntArray?) {
		val dx = x1 - x0
		val dy = y1 - y0
		val lengthSquared = dx * dx + dy * dy
		val left = floor(minOf(x0, x1) - reach).toInt().coerceAtLeast(0)
		val right = ceil(maxOf(x0, x1) + reach).toInt().coerceAtMost(width - 1)
		val top = floor(minOf(y0, y1) - reach).toInt().coerceAtLeast(0)
		val bottom = ceil(maxOf(y0, y1) + reach).toInt().coerceAtMost(height - 1)
		for (row in top..bottom) {
			val py = row + 0.5f
			for (column in left..right) {
				val px = column + 0.5f
				val t = if (lengthSquared == 0f) 0f else (((px - x0) * dx + (py - y0) * dy) / lengthSquared).coerceIn(0f, 1f)
				val ex = px - x0 - dx * t
				val ey = py - y0 - dy * t
				val d = ex * ex + ey * ey
				val index = row * width + column
				if (d < distances[index]) distances[index] = d
			}
			if (winding != null && (y0 <= py) != (y1 <= py)) {
				// Every pixel right of the crossing gets this edge's direction.
				val crossing = x0 + (py - y0) / dy * dx
				val direction = if (y1 > y0) 1 else -1
				for (column in ceil(crossing - 0.5f).toInt().coerceAtLeast(0) until width) winding[row * width + column] += direction
			}
		}
	}

	fun toBytes(): ByteArray = ByteArray(coverage.size) { (coverage[it] * 255f).roundToInt().toByte() }
}
