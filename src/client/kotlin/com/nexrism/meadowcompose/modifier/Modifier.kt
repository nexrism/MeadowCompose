// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.modifier

import androidx.compose.runtime.Stable
import com.nexrism.meadowcompose.graphics.DrawScope
import com.nexrism.meadowcompose.layout.Measurable
import com.nexrism.meadowcompose.layout.MeasureResult
import com.nexrism.meadowcompose.layout.MeasureScope
import com.nexrism.meadowcompose.unit.Constraints

/**
 * An ordered list of decorations for one element. Order matters: `padding` before `background` leaves the
 * padding unpainted, `background` before `padding` paints it.
 */
@Stable
interface Modifier {
	fun forEach(action: (Element) -> Unit)

	infix fun then(other: Modifier): Modifier = if (other === Modifier) this else if (this === Modifier) other else Combined(this, other)

	interface Element : Modifier {
		override fun forEach(action: (Element) -> Unit) = action(this)
	}

	companion object : Modifier {
		override fun forEach(action: (Element) -> Unit) = Unit
		override fun then(other: Modifier): Modifier = other
	}
}

private class Combined(private val outer: Modifier, private val inner: Modifier) : Modifier {
	override fun forEach(action: (Modifier.Element) -> Unit) {
		outer.forEach(action)
		inner.forEach(action)
	}

	override fun equals(other: Any?) = other is Combined && outer == other.outer && inner == other.inner
	override fun hashCode() = outer.hashCode() * 31 + inner.hashCode()
}

/** Changes how the rest of the chain is measured and placed. Implement this for custom layout modifiers. */
interface LayoutModifier : Modifier.Element {
	fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult
}

/** Draws around the rest of the chain. Call [DrawScope.drawContent] to draw the element itself. */
interface DrawModifier : Modifier.Element {
	fun DrawScope.draw()
}

/** Passes data such as a weight to the parent layout. */
interface ParentDataModifier : Modifier.Element {
	fun modifyParentData(previous: Any?): Any?
}
