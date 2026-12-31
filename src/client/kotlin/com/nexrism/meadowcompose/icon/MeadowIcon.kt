// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.icon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import com.nexrism.meadowcompose.MeadowCompose
import com.nexrism.meadowcompose.graphics.Canvas
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.MaskAtlas
import com.nexrism.meadowcompose.graphics.MaskCanvas
import com.nexrism.meadowcompose.graphics.Path
import com.nexrism.meadowcompose.graphics.orElse
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.size
import com.nexrism.meadowcompose.text.LocalContentColor
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import org.slf4j.LoggerFactory
import org.w3c.dom.Element
import java.io.InputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

/**
 * A single-color vector icon. It is drawn at the exact pixel size where it is shown, so it is sharp at any size.
 * Lines have round ends and joints.
 */
@Immutable
class MeadowIcon internal constructor(private val viewWidth: Float, private val viewHeight: Float, private val layers: () -> List<Layer>) {
	/** [strokeWidth] in view box units, or null for a filled layer. */
	class Layer(val path: Path, val strokeWidth: Float?)

	internal fun region(width: Int, height: Int): MaskAtlas.Region? = MaskAtlas.mask(Triple(this, width, height), width, height) {
		val scale = minOf(width / viewWidth, height / viewHeight)
		val canvas = MaskCanvas(width, height)
		for (layer in layers()) {
			canvas.draw(
				layer.path.flatten(scale), layer.strokeWidth?.let { it * scale },
				(width - viewWidth * scale) / 2, (height - viewHeight * scale) / 2,
			)
		}
		canvas.toBytes()
	}

	companion object {
		private val logger = LoggerFactory.getLogger(MeadowCompose.MOD_ID)

		/** A line icon from SVG path data on a square [viewBox]. */
		fun lines(vararg paths: String, strokeWidth: Float = 1.75f, viewBox: Float = 24f): MeadowIcon {
			val layers = paths.map { Layer(Path.parse(it), strokeWidth) }
			return MeadowIcon(viewBox, viewBox) { layers }
		}

		/** A filled icon from SVG path data on a square [viewBox]. */
		fun filled(vararg paths: String, viewBox: Float = 24f): MeadowIcon {
			val layers = paths.map { Layer(Path.parse(it), null) }
			return MeadowIcon(viewBox, viewBox) { layers }
		}

		fun of(viewWidth: Float, viewHeight: Float, layers: List<Layer>): MeadowIcon = MeadowIcon(viewWidth, viewHeight) { layers }

		/**
		 * An icon from an SVG file, for example `mymod:icons/star.svg`. Supports paths and basic shapes with `fill`, `stroke`
		 * and `stroke-width`, which covers common line icon sets. Colors, transforms and gradients are ignored.
		 */
		fun svg(location: Identifier): MeadowIcon {
			val parsed = try {
				Minecraft.getInstance().resourceManager.open(location).use(::parseSvg)
			} catch (e: Exception) {
				logger.error("Could not load icon {}", location, e)
				return MeadowIcon(24f, 24f) { emptyList() }
			}
			return parsed
		}

		internal fun parseSvg(input: InputStream): MeadowIcon {
			val factory = DocumentBuilderFactory.newInstance()
			factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
			factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
			val root = factory.newDocumentBuilder().parse(input).documentElement
			val box = root.getAttribute("viewBox").trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
			val viewWidth = box.getOrNull(2) ?: root.number("width", 24f)
			val viewHeight = box.getOrNull(3) ?: root.number("height", 24f)
			val layers = ArrayList<Layer>()
			collect(root, "black", "none", 1f, layers)
			return MeadowIcon(viewWidth, viewHeight) { layers }
		}

		private fun Element.number(name: String, default: Float = 0f): Float = getAttribute(name).removeSuffix("px").toFloatOrNull() ?: default

		private fun collect(element: Element, parentFill: String, parentStroke: String, parentWidth: Float, out: MutableList<Layer>) {
			val fill = element.getAttribute("fill").ifEmpty { parentFill }
			val stroke = element.getAttribute("stroke").ifEmpty { parentStroke }
			val width = element.number("stroke-width", parentWidth)
			val path: Path? = when (element.tagName) {
				"path" -> Path.parse(element.getAttribute("d"))
				"circle" -> Path().circle(element.number("cx"), element.number("cy"), element.number("r"))
				"ellipse" -> Path().ellipse(element.number("cx"), element.number("cy"), element.number("rx"), element.number("ry"))
				"rect" -> Path().roundRect(
					element.number("x"), element.number("y"), element.number("width"), element.number("height"),
					element.number("rx", element.number("ry")),
				)
				"line" -> Path().moveTo(element.number("x1"), element.number("y1")).lineTo(element.number("x2"), element.number("y2"))
				"polyline", "polygon" -> Path.parse("M" + element.getAttribute("points") + if (element.tagName == "polygon") "Z" else "")
				else -> null
			}
			if (path != null) {
				if (fill != "none") out += Layer(path, null)
				if (stroke != "none") out += Layer(path, width)
			}
			val children = element.childNodes
			for (i in 0 until children.length) (children.item(i) as? Element)?.let { collect(it, fill, stroke, width, out) }
		}
	}
}

/** Shows [icon]. The default [tint] is the surrounding content color. */
@Composable
fun Icon(icon: MeadowIcon, modifier: Modifier = Modifier, size: Dp = 12.dp, tint: Color = Color.Unspecified) {
	val color = tint.orElse(LocalContentColor.current)
	Canvas(modifier.size(size)) {
		val w = width.roundToInt()
		val h = height.roundToInt()
		icon.region(w, h)?.let { renderer.mask(it, originX, originY, w.toFloat(), h.toFloat(), color) }
	}
}
