// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.node.UiApplier
import com.nexrism.meadowcompose.node.UiNode
import com.nexrism.meadowcompose.unit.Constraints
import com.nexrism.meadowcompose.unit.Density

interface Measurable {
	/** Data set by the child's modifier for this parent, such as a weight. */
	val parentData: Any?

	fun measure(constraints: Constraints): Placeable
}

/** A measured element. Sizes are physical pixels. */
interface Placeable {
	val width: Int
	val height: Int
}

class MeasureResult internal constructor(val width: Int, val height: Int, internal val placement: PlacementScope.() -> Unit)

object PlacementScope {
	/** Puts the element at a position relative to its parent. */
	fun Placeable.place(x: Int, y: Int) = (this as PlaceableNode).placeAt(x, y)
}

internal interface PlaceableNode : Placeable {
	fun placeAt(x: Int, y: Int)
}

interface MeasureScope : Density {
	fun layout(width: Int, height: Int, placement: PlacementScope.() -> Unit = {}): MeasureResult = MeasureResult(width, height, placement)
}

fun interface MeasurePolicy {
	fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult
}

/** The building block of every element: measures and places [content] with [measurePolicy]. */
@Composable
fun Layout(modifier: Modifier = Modifier, measurePolicy: MeasurePolicy, content: @Composable () -> Unit = {}) {
	ComposeNode<UiNode, UiApplier>(
		factory = ::UiNode,
		update = {
			set(measurePolicy) { this.measurePolicy = it }
			set(modifier) { this.modifier = it }
		},
		content = content,
	)
}
