// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.node

import androidx.compose.runtime.AbstractApplier
import com.nexrism.meadowcompose.graphics.DrawScope
import com.nexrism.meadowcompose.graphics.Renderer
import com.nexrism.meadowcompose.layout.Measurable
import com.nexrism.meadowcompose.layout.MeasurePolicy
import com.nexrism.meadowcompose.layout.MeasureResult
import com.nexrism.meadowcompose.layout.MeasureScope
import com.nexrism.meadowcompose.layout.Placeable
import com.nexrism.meadowcompose.layout.PlaceableNode
import com.nexrism.meadowcompose.layout.PlacementScope
import com.nexrism.meadowcompose.modifier.DrawModifier
import com.nexrism.meadowcompose.modifier.LayoutModifier
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.ParentDataModifier
import com.nexrism.meadowcompose.modifier.PlacedCallback
import com.nexrism.meadowcompose.unit.Constraints

/** What the node tree needs from whoever owns it. */
internal interface NodeOwner : MeasureScope {
	fun requestLayout()
	fun onDetached(node: UiNode)
}

/** One element of the UI tree. Its modifier becomes a chain of [Coord]s that ends in the node's own content. */
internal class UiNode : Measurable, PlaceableNode {
	var parent: UiNode? = null
	val children = ArrayList<UiNode>()
	var owner: NodeOwner? = null
		private set
	val chain = ArrayList<Coord>()
	private val content = ContentCoord(this)
	private val outer: Coord get() = chain.firstOrNull() ?: content

	override var parentData: Any? = null
		private set
	override val width: Int get() = outer.width
	override val height: Int get() = outer.height

	var measurePolicy: MeasurePolicy = EmptyPolicy
		set(value) {
			field = value
			owner?.requestLayout()
		}

	var modifier: Modifier = Modifier
		set(value) {
			field = value
			rebuildChain()
			owner?.requestLayout()
		}

	/** Reuses a coord whose element kind did not change, so hover, press and focus survive recomposition. */
	private fun rebuildChain() {
		var index = 0
		var data: Any? = null
		modifier.forEach { element ->
			val old = chain.getOrNull(index)
			if (old != null && old.element!!::class == element::class) {
				old.element = element
			} else {
				val coord = ModifierCoord(this, element)
				if (old != null) chain[index] = coord.also { old.alive = false } else chain.add(coord)
			}
			if (element is ParentDataModifier) data = element.modifyParentData(data)
			index++
		}
		while (chain.size > index) chain.removeLast().alive = false
		for (i in chain.indices) (chain[i] as ModifierCoord).next = chain.getOrNull(i + 1) ?: content
		parentData = data
	}

	fun attach(owner: NodeOwner) {
		this.owner = owner
		children.forEach { it.attach(owner) }
	}

	fun detach() {
		children.forEach { it.detach() }
		owner?.onDetached(this)
		owner = null
	}

	override fun measure(constraints: Constraints): Placeable {
		outer.measure(constraints)
		return this
	}

	override fun placeAt(x: Int, y: Int) = outer.placeAt(x, y)

	/** Stores window positions after placement and reports them to `onPlaced` modifiers. */
	fun updatePositions(originX: Int, originY: Int) {
		var x = originX
		var y = originY
		for (coord in chain) {
			x += coord.x
			y += coord.y
			coord.absX = x
			coord.absY = y
			(coord.element as? PlacedCallback)?.report(coord)
		}
		x += content.x
		y += content.y
		content.absX = x
		content.absY = y
		for (child in children) child.updatePositions(x, y)
	}

	fun draw(renderer: Renderer) = outer.draw(renderer)

	private companion object {
		val EmptyPolicy = MeasurePolicy { _, constraints -> layout(constraints.minWidth, constraints.minHeight) }
	}
}

/** One step in a node's modifier chain, or its content. */
internal abstract class Coord(val node: UiNode) : Measurable, PlaceableNode {
	open var element: Modifier.Element? = null
	var alive = true
	var x = 0
	var y = 0
	var absX = 0
	var absY = 0
	override var width = 0
	override var height = 0
	private var placement: (PlacementScope.() -> Unit)? = null
	override val parentData: Any? get() = node.parentData

	protected fun accept(result: MeasureResult): Placeable {
		width = result.width
		height = result.height
		placement = result.placement
		return this
	}

	override fun placeAt(x: Int, y: Int) {
		this.x = x
		this.y = y
		placement?.invoke(PlacementScope)
	}

	fun contains(px: Float, py: Float) = px >= absX && py >= absY && px < absX + width && py < absY + height

	abstract fun draw(renderer: Renderer)
}

private class ModifierCoord(node: UiNode, element: Modifier.Element) : Coord(node) {
	override var element: Modifier.Element? = element
	lateinit var next: Coord

	override fun measure(constraints: Constraints): Placeable {
		val element = element
		val owner = node.owner!!
		if (element is LayoutModifier) return accept(with(element) { owner.measure(next, constraints) })
		val inner = next
		inner.measure(constraints)
		return accept(owner.layout(inner.width, inner.height) { inner.place(0, 0) })
	}

	override fun draw(renderer: Renderer) {
		val element = element
		if (element is DrawModifier) {
			val scope = DrawScope(renderer, absX, absY, width, height) { next.draw(renderer) }
			with(element) { scope.draw() }
		} else {
			next.draw(renderer)
		}
	}
}

private class ContentCoord(node: UiNode) : Coord(node) {
	override fun measure(constraints: Constraints): Placeable =
		accept(with(node.measurePolicy) { node.owner!!.measure(node.children, constraints) })

	override fun draw(renderer: Renderer) {
		for (i in node.children.indices) node.children[i].draw(renderer)
	}
}

internal class UiApplier(root: UiNode) : AbstractApplier<UiNode>(root) {
	override fun insertTopDown(index: Int, instance: UiNode) {
		instance.parent = current
		current.children.add(index, instance)
		current.owner?.let {
			instance.attach(it)
			it.requestLayout()
		}
	}

	override fun insertBottomUp(index: Int, instance: UiNode) = Unit

	override fun remove(index: Int, count: Int) {
		val removed = current.children.subList(index, index + count)
		removed.forEach {
			it.detach()
			it.parent = null
		}
		removed.clear()
		current.owner?.requestLayout()
	}

	override fun move(from: Int, to: Int, count: Int) {
		current.children.move(from, to, count)
		current.owner?.requestLayout()
	}

	override fun onClear() {
		root.children.forEach { it.detach() }
		root.children.clear()
	}
}
