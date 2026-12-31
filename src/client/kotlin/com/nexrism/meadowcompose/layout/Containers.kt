// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.ParentDataModifier
import com.nexrism.meadowcompose.unit.Constraints
import kotlin.math.roundToInt

internal data class BoxData(val alignment: Alignment? = null, val matchParent: Boolean = false)
internal data class LinearData(val weight: Float = 0f, val fill: Boolean = true, val crossBias: Float? = null)

private data class BoxDataModifier(val alignment: Alignment?, val matchParent: Boolean) : ParentDataModifier {
	override fun modifyParentData(previous: Any?): Any {
		val old = previous as? BoxData ?: BoxData()
		return BoxData(alignment ?: old.alignment, matchParent || old.matchParent)
	}
}

private data class LinearDataModifier(val weight: Float?, val fill: Boolean, val crossBias: Float?) : ParentDataModifier {
	override fun modifyParentData(previous: Any?): Any {
		val old = previous as? LinearData ?: LinearData()
		return LinearData(weight ?: old.weight, if (weight != null) fill else old.fill, crossBias ?: old.crossBias)
	}
}

@Immutable
object BoxScope {
	/** Overrides the box's alignment for this child. */
	fun Modifier.align(alignment: Alignment): Modifier = then(BoxDataModifier(alignment, false))

	/** Takes the final size of the box without affecting it. */
	fun Modifier.matchParentSize(): Modifier = then(BoxDataModifier(null, true))
}

/** Stacks children on top of each other. */
@Composable
fun Box(modifier: Modifier = Modifier, contentAlignment: Alignment = Alignment.TopStart, content: @Composable BoxScope.() -> Unit = {}) {
	val policy = remember(contentAlignment) {
		MeasurePolicy { measurables, constraints ->
			val loose = constraints.loose()
			val placeables = arrayOfNulls<Placeable>(measurables.size)
			var width = constraints.minWidth
			var height = constraints.minHeight
			measurables.forEachIndexed { i, child ->
				if ((child.parentData as? BoxData)?.matchParent != true) {
					val placeable = child.measure(loose).also { placeables[i] = it }
					width = maxOf(width, placeable.width)
					height = maxOf(height, placeable.height)
				}
			}
			width = constraints.constrainWidth(width)
			height = constraints.constrainHeight(height)
			measurables.forEachIndexed { i, child ->
				if (placeables[i] == null) placeables[i] = child.measure(Constraints.fixed(width, height))
			}
			layout(width, height) {
				placeables.forEachIndexed { i, placeable ->
					val align = (measurables[i].parentData as? BoxData)?.alignment ?: contentAlignment
					placeable!!.place(alignOffset(width - placeable.width, align.horizontal), alignOffset(height - placeable.height, align.vertical))
				}
			}
		}
	}
	Layout(modifier, policy) { BoxScope.content() }
}

@Immutable
object RowScope {
	/** Shares the space left over after unweighted children, in proportion to [weight]. */
	fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier = then(LinearDataModifier(weight, fill, null))
	fun Modifier.align(alignment: Alignment.Vertical): Modifier = then(LinearDataModifier(null, true, alignment.bias))
}

@Immutable
object ColumnScope {
	/** Shares the space left over after unweighted children, in proportion to [weight]. */
	fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier = then(LinearDataModifier(weight, fill, null))
	fun Modifier.align(alignment: Alignment.Horizontal): Modifier = then(LinearDataModifier(null, true, alignment.bias))
}

/** Places children left to right. */
@Composable
fun Row(
	modifier: Modifier = Modifier,
	horizontalArrangement: Arrangement = Arrangement.Start,
	verticalAlignment: Alignment.Vertical = Alignment.Top,
	content: @Composable RowScope.() -> Unit,
) {
	val policy = remember(horizontalArrangement, verticalAlignment) { linearPolicy(false, horizontalArrangement, verticalAlignment.bias) }
	Layout(modifier, policy) { RowScope.content() }
}

/** Places children top to bottom. */
@Composable
fun Column(
	modifier: Modifier = Modifier,
	verticalArrangement: Arrangement = Arrangement.Top,
	horizontalAlignment: Alignment.Horizontal = Alignment.Start,
	content: @Composable ColumnScope.() -> Unit,
) {
	val policy = remember(verticalArrangement, horizontalAlignment) { linearPolicy(true, verticalArrangement, horizontalAlignment.bias) }
	Layout(modifier, policy) { ColumnScope.content() }
}

/** Empty space. Give it a size, or a weight inside a [Row] or [Column]. */
@Composable
fun Spacer(modifier: Modifier) = Layout(modifier, SpacerPolicy)

private val SpacerPolicy = MeasurePolicy { _, constraints -> layout(constraints.minWidth, constraints.minHeight) }

private fun linearPolicy(vertical: Boolean, arrangement: Arrangement, crossBias: Float) = MeasurePolicy { measurables, constraints ->
	val count = measurables.size
	val minMain = if (vertical) constraints.minHeight else constraints.minWidth
	val maxMain = if (vertical) constraints.maxHeight else constraints.maxWidth
	val minCross = if (vertical) constraints.minWidth else constraints.minHeight
	val maxCross = if (vertical) constraints.maxWidth else constraints.maxHeight
	val bounded = maxMain != Constraints.Infinity
	fun main(p: Placeable) = if (vertical) p.height else p.width
	fun cross(p: Placeable) = if (vertical) p.width else p.height
	fun childConstraints(min: Int, max: Int) = if (vertical) Constraints(0, maxCross, min, max) else Constraints(min, max, 0, maxCross)

	val data = measurables.map { it.parentData as? LinearData }
	val placeables = arrayOfNulls<Placeable>(count)
	val gaps = arrangement.spacing.roundToPx() * (count - 1).coerceAtLeast(0)
	var used = gaps
	var totalWeight = 0f
	for (i in 0 until count) {
		val weight = data[i]?.weight ?: 0f
		if (weight > 0f && bounded) {
			totalWeight += weight
		} else {
			val placeable = measurables[i].measure(childConstraints(0, if (bounded) (maxMain - used).coerceAtLeast(0) else maxMain))
			placeables[i] = placeable
			used += main(placeable)
		}
	}
	if (totalWeight > 0f) {
		// Rounding the running total, not each share, makes the shares add up to exactly the free space.
		val free = (maxMain - used).coerceAtLeast(0)
		var weightSoFar = 0f
		var given = 0
		for (i in 0 until count) {
			if (placeables[i] != null) continue
			weightSoFar += data[i]!!.weight
			val end = (free * (weightSoFar / totalWeight)).roundToInt()
			val share = end - given
			given = end
			val placeable = measurables[i].measure(childConstraints(if (data[i]!!.fill) share else 0, share))
			placeables[i] = placeable
			used += main(placeable)
		}
	}
	val mainSize = used.coerceIn(minMain, maxOf(minMain, maxMain))
	val crossSize = (placeables.maxOfOrNull { cross(it!!) } ?: 0).coerceIn(minCross, maxOf(minCross, maxCross))
	val positions = arrangement.positions(this, mainSize, IntArray(count) { main(placeables[it]!!) })
	layout(if (vertical) crossSize else mainSize, if (vertical) mainSize else crossSize) {
		for (i in 0 until count) {
			val placeable = placeables[i]!!
			val across = alignOffset(crossSize - cross(placeable), data[i]?.crossBias ?: crossBias)
			if (vertical) placeable.place(across, positions[i]) else placeable.place(positions[i], across)
		}
	}
}
