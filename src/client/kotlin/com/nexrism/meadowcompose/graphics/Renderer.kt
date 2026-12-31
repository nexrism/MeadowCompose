// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.graphics

import com.nexrism.meadowcompose.unit.Density
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState
import org.joml.Matrix3x2f
import org.joml.Vector2f
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** A clip region in window pixels: a sharp rectangle, plus the innermost rounded box if there is one. */
internal class Clip(val left: Float, val top: Float, val right: Float, val bottom: Float, val round: RoundClip?) {
	val isEmpty: Boolean get() = right <= left || bottom <= top
}

internal class RoundClip(val left: Int, val top: Int, val right: Int, val bottom: Int, val radius: Int)

/** Turns drawing calls, in window pixels, into [QuadBatch]es added to Minecraft's GUI render state. */
internal class Renderer(
	private val graphics: GuiGraphicsExtractor,
	override val pxPerDp: Float,
	val guiScale: Int,
	val windowWidth: Int,
	val windowHeight: Int,
) : Density {
	val window = ScreenRectangle(0, 0, graphics.guiWidth(), graphics.guiHeight())
	private val fullClip = Clip(0f, 0f, windowWidth.toFloat(), windowHeight.toFloat(), null)
	var clip = fullClip
	var alpha = 1f
	var transform: Matrix3x2f? = null
	private var batch: QuadBatch? = null
	private val point = Vector2f()

	init {
		MaskAtlas.beginFrame(graphics)
	}

	/** Continues from the pose and scissor that the calling code has set on [graphics]. */
	fun followGraphics() {
		graphics.scissorStack.peek()?.let {
			val s = guiScale.toFloat()
			clip = Clip(maxOf(0f, it.left() * s), maxOf(0f, it.top() * s), minOf(fullClip.right, it.right() * s), minOf(fullClip.bottom, it.bottom() * s), null)
		}
		val pose = graphics.pose()
		val moved = pose.m20 != 0f || pose.m21 != 0f
		if (moved || pose.m00 != 1f || pose.m01 != 0f || pose.m10 != 0f || pose.m11 != 1f) {
			// The pose works in GUI pixels and this class in window pixels, so only the offset changes.
			transform = Matrix3x2f(pose.m00, pose.m01, pose.m10, pose.m11, pose.m20 * guiScale, pose.m21 * guiScale)
		}
	}

	fun flush() {
		batch?.let(graphics.guiRenderState::addGuiElement)
		batch = null
	}

	fun pictureInPicture(state: PictureInPictureRenderState) {
		flush()
		graphics.guiRenderState.addPicturesInPictureState(state)
	}


	/** True while [record] collects quads whose texture is only known later. */
	private var recording = false

	/** Collects the quads drawn by [block] instead of adding them. The caller sets their image before they are drawn. */
	fun record(block: () -> Unit): QuadBatch {
		flush()
		val recorded = QuadBatch(guiScale, window, null)
		batch = recorded
		recording = true
		block()
		recording = false
		batch = null
		return recorded
	}

	private fun batchFor(image: TextureRef?): QuadBatch {
		batch?.let { if (recording || image == null || it.image == image) return it }
		flush()
		return QuadBatch(guiScale, window, image).also { batch = it }
	}

	/** Intersects the clip with a box given in local pixels. Under rotation or scaling the box's outer bounds are used. */
	inline fun clipped(x: Float, y: Float, w: Float, h: Float, radius: Float, block: () -> Unit) {
		val old = clip
		clip = intersect(old, x, y, w, h, radius)
		if (!clip.isEmpty) block()
		clip = old
	}

	fun intersect(old: Clip, x: Float, y: Float, w: Float, h: Float, radius: Float): Clip {
		var l = x
		var t = y
		var r = x + w
		var b = y + h
		var scale = 1f
		transform?.let { m ->
			val xs = FloatArray(4)
			val ys = FloatArray(4)
			for (i in 0..3) {
				m.transformPosition(if (i and 1 == 0) x else x + w, if (i and 2 == 0) y else y + h, point)
				xs[i] = point.x
				ys[i] = point.y
			}
			l = xs.min()
			r = xs.max()
			t = ys.min()
			b = ys.max()
			scale = hypot(m.m00, m.m01)
		}
		val round = if (radius > 0f) {
			RoundClip(l.roundToInt(), t.roundToInt(), r.roundToInt(), b.roundToInt(), (radius * scale).roundToInt())
		} else {
			old.round
		}
		return Clip(maxOf(old.left, l), maxOf(old.top, t), minOf(old.right, r), minOf(old.bottom, b), round)
	}

	/**
	 * Adds a quad. Corner colors go clockwise from the top left; [u0]..[v1] and colors vary linearly across it.
	 * [p] and [q] and [packed] are passed to the shader unchanged.
	 */
	fun quad(
		mode: QuadMode, x0: Float, y0: Float, x1: Float, y1: Float,
		u0: Float, v0: Float, u1: Float, v1: Float,
		topLeft: Color, topRight: Color, bottomRight: Color, bottomLeft: Color,
		p: Float = 0f, q: Float = 0f, packed: Float = 0f, image: TextureRef? = null,
	) {
		if (alpha <= 0f || clip.isEmpty || x1 <= x0 || y1 <= y0) return
		if ((topLeft.a or topRight.a or bottomRight.a or bottomLeft.a) == 0) return
		val m = transform
		if (m != null && (m.m01 != 0f || m.m10 != 0f)) {
			fun corner(x: Float, y: Float): Vector2f = m.transformPosition(x, y, Vector2f())
			freeQuad(
				mode, corner(x0, y0), corner(x1, y0), corner(x1, y1), corner(x0, y1), u0, v0, u1, v1,
				topLeft, topRight, bottomRight, bottomLeft, p, q, packed, image,
			)
			return
		}
		var l = x0
		var t = y0
		var r = x1
		var b = y1
		if (m != null) {
			l = x0 * m.m00 + m.m20
			r = x1 * m.m00 + m.m20
			t = y0 * m.m11 + m.m21
			b = y1 * m.m11 + m.m21
		}
		// Trim to the clip rectangle here, so clipping never needs a scissor and stays exact to the pixel.
		val cl = maxOf(l, clip.left)
		val ct = maxOf(t, clip.top)
		val cr = minOf(r, clip.right)
		val cb = minOf(b, clip.bottom)
		if (cr <= cl || cb <= ct) return
		val s0 = (cl - l) / (r - l)
		val s1 = (cr - l) / (r - l)
		val t0 = (ct - t) / (b - t)
		val t1 = (cb - t) / (b - t)
		val flat = topLeft == topRight && topLeft == bottomRight && topLeft == bottomLeft
		fun color(s: Float, tt: Float) = (if (flat) topLeft else lerp(lerp(topLeft, topRight, s), lerp(bottomLeft, bottomRight, s), tt)).fade(alpha).argb
		val ua = u0 + (u1 - u0) * s0
		val ub = u0 + (u1 - u0) * s1
		val va = v0 + (v1 - v0) * t0
		val vb = v0 + (v1 - v0) * t1
		val round = clip.round
		val min = if (round == null) NO_CLIP_MIN else pack(round.left, round.top)
		val max = if (round == null) NO_CLIP_MAX else pack(round.right, round.bottom)
		val info = mode.ordinal or ((round?.radius ?: 0) shl 8)
		val out = batchFor(image)
		out.vertex(cl, ct, color(s0, t0), ua, va, p, q, packed, min, max, info)
		out.vertex(cl, cb, color(s0, t1), ua, vb, p, q, packed, min, max, info)
		out.vertex(cr, cb, color(s1, t1), ub, vb, p, q, packed, min, max, info)
		out.vertex(cr, ct, color(s1, t0), ub, va, p, q, packed, min, max, info)
	}

	/** A quad with free corners in window pixels. It cannot be trimmed, so the shader does all of its clipping. */
	private fun freeQuad(
		mode: QuadMode, a: Vector2f, b: Vector2f, c: Vector2f, d: Vector2f,
		u0: Float, v0: Float, u1: Float, v1: Float,
		ca: Color, cb: Color, cc: Color, cd: Color, p: Float, q: Float, packed: Float, image: TextureRef?,
	) {
		val round = clip.round
			?: RoundClip(clip.left.roundToInt(), clip.top.roundToInt(), clip.right.roundToInt(), clip.bottom.roundToInt(), 0)
		val min = pack(round.left, round.top)
		val max = pack(round.right, round.bottom)
		val info = mode.ordinal or (round.radius shl 8)
		val out = batchFor(image)
		out.vertex(a.x, a.y, ca.fade(alpha).argb, u0, v0, p, q, packed, min, max, info)
		out.vertex(d.x, d.y, cd.fade(alpha).argb, u0, v1, p, q, packed, min, max, info)
		out.vertex(c.x, c.y, cc.fade(alpha).argb, u1, v1, p, q, packed, min, max, info)
		out.vertex(b.x, b.y, cb.fade(alpha).argb, u1, v0, p, q, packed, min, max, info)
	}

	/** Fills or strokes a box. Radii are clockwise from the top left, in pixels. [stroke] 0 fills. */
	fun box(brush: Brush, x: Float, y: Float, w: Float, h: Float, radii: FloatArray, stroke: Float) {
		if (w <= 0f || h <= 0f) return
		val cx = x + w / 2
		val cy = y + h / 2
		if (radii.all { it == radii[0] }) {
			region(brush, x, y, w, h, x - 1, y - 1, x + w + 1, y + h + 1, radii[0], stroke)
		} else {
			// Each quarter only sees its own corner, so four quarters give four different radii.
			region(brush, x, y, w, h, x - 1, y - 1, cx, cy, radii[0], stroke)
			region(brush, x, y, w, h, cx, y - 1, x + w + 1, cy, radii[1], stroke)
			region(brush, x, y, w, h, cx, cy, x + w + 1, y + h + 1, radii[2], stroke)
			region(brush, x, y, w, h, x - 1, cy, cx, y + h + 1, radii[3], stroke)
		}
	}

	private fun region(brush: Brush, x: Float, y: Float, w: Float, h: Float, l: Float, t: Float, r: Float, b: Float, radius: Float, stroke: Float) {
		val cx = x + w / 2
		val cy = y + h / 2
		val packed = packRadius(radius, stroke)
		fun emit(l: Float, t: Float, r: Float, b: Float, c0: Color, c1: Color, c2: Color, c3: Color) =
			quad(QuadMode.Shape, l, t, r, b, l - cx, t - cy, r - cx, b - cy, c0, c1, c2, c3, w / 2, h / 2, packed)
		when (brush) {
			is Brush.Solid -> emit(l, t, r, b, brush.color, brush.color, brush.color, brush.color)
			is Brush.Linear -> {
				val colors = brush.colors
				val origin = if (brush.vertical) y else x
				val length = if (brush.vertical) h else w
				val from = if (brush.vertical) t else l
				val to = if (brush.vertical) b else r
				fun at(position: Float): Color {
					val f = ((position - origin) / length).coerceIn(0f, 1f) * (colors.size - 1)
					val i = f.toInt().coerceAtMost(colors.size - 2)
					return lerp(colors[i], colors[i + 1], f - i)
				}
				for (i in 0 until colors.size - 1) {
					val start = if (i == 0) from else maxOf(from, origin + length * i / (colors.size - 1))
					val end = if (i == colors.size - 2) to else minOf(to, origin + length * (i + 1) / (colors.size - 1))
					if (end <= start) continue
					val a = at(start)
					val z = at(end)
					if (brush.vertical) emit(l, start, r, end, a, a, z, z) else emit(start, t, end, b, a, z, z, a)
				}
			}
			is Brush.Angled -> {
				val angle = brush.degrees * PI.toFloat() / 180f
				val dx = cos(angle)
				val dy = sin(angle)
				val reach = (kotlin.math.abs(dx) * w + kotlin.math.abs(dy) * h).coerceAtLeast(1e-3f)
				fun at(px: Float, py: Float) = lerp(brush.from, brush.to, ((px - cx) * dx + (py - cy) * dy) / reach + 0.5f)
				emit(l, t, r, b, at(l, t), at(r, t), at(r, b), at(l, b))
			}
		}
	}

	fun shadow(color: Color, x: Float, y: Float, w: Float, h: Float, radius: Float, sigma: Float, dx: Float, dy: Float) {
		if (w <= 0f || h <= 0f) return
		val reach = sigma * 3 + 1
		val cx = x + w / 2 + dx
		val cy = y + h / 2 + dy
		val l = cx - w / 2 - reach
		val t = cy - h / 2 - reach
		val r = cx + w / 2 + reach
		val b = cy + h / 2 + reach
		fun packSize(size: Float, offset: Float) =
			size.roundToInt().coerceIn(0, 8191) * 2048f + ((offset * 4).roundToInt() + 1024).coerceIn(0, 2047)
		quad(
			QuadMode.Shadow, l, t, r, b, l - cx, t - cy, r - cx, b - cy, color, color, color, color,
			packSize(w, dx), packSize(h, dy), packRadius(radius, sigma),
		)
	}

	/** A straight line with rounded or square ends. */
	fun line(color: Color, x0: Float, y0: Float, x1: Float, y1: Float, thickness: Float, round: Boolean) {
		val length = hypot(x1 - x0, y1 - y0)
		val half = thickness / 2
		if (length == 0f && !round) return
		val dx = if (length == 0f) 1f else (x1 - x0) / length
		val dy = if (length == 0f) 0f else (y1 - y0) / length
		val halfLength = length / 2 + if (round) half else 0f
		val old = transform
		val rotated = Matrix3x2f(dx, dy, -dy, dx, (x0 + x1) / 2, (y0 + y1) / 2)
		transform = if (old == null) rotated else Matrix3x2f(old).mul(rotated)
		val radius = if (round) half else 0f
		quad(
			QuadMode.Shape, -halfLength - 1, -half - 1, halfLength + 1, half + 1, -halfLength - 1, -half - 1, halfLength + 1, half + 1,
			color, color, color, color, halfLength, half, packRadius(radius, 0f),
		)
		transform = old
	}

	fun mask(region: MaskAtlas.Region, x: Float, y: Float, w: Float, h: Float, color: Color) {
		val size = MaskAtlas.SIZE.toFloat()
		quad(
			QuadMode.Glyph, x, y, x + w, y + h,
			region.x / size, region.y / size, (region.x + region.width) / size, (region.y + region.height) / size,
			color, color, color, color,
		)
	}

	private companion object {
		val NO_CLIP_MIN = pack(-32000, -32000)
		val NO_CLIP_MAX = pack(32000, 32000)

		fun pack(x: Int, y: Int): Int = (x.coerceIn(-32768, 32767) shl 16) or (y.coerceIn(-32768, 32767) and 0xFFFF)

		/** Both values fit exactly into the 24 bits a float can hold: radius in 1/8 px, stroke or blur in 1/64 px. */
		fun packRadius(radius: Float, stroke: Float): Float =
			(radius * 8).roundToInt().coerceIn(0, 4095) * 4096f + (stroke * 64).roundToInt().coerceIn(0, 4095)
	}
}
