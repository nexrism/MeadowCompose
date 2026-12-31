// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.screen

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.runtime.staticCompositionLocalOf
import com.mojang.blaze3d.platform.InputConstants
import com.nexrism.meadowcompose.graphics.Renderer
import com.nexrism.meadowcompose.layout.Box
import com.nexrism.meadowcompose.layout.Layout
import com.nexrism.meadowcompose.layout.MeasurePolicy
import com.nexrism.meadowcompose.modifier.ClickElement
import com.nexrism.meadowcompose.modifier.ClipsInput
import com.nexrism.meadowcompose.modifier.CursorElement
import com.nexrism.meadowcompose.modifier.DragElement
import com.nexrism.meadowcompose.modifier.DragEvent
import com.nexrism.meadowcompose.modifier.FocusElement
import com.nexrism.meadowcompose.modifier.HoverElement
import com.nexrism.meadowcompose.modifier.KeyElement
import com.nexrism.meadowcompose.modifier.PointerElement
import com.nexrism.meadowcompose.modifier.ScrollElement
import com.nexrism.meadowcompose.modifier.ScrollModifier
import com.nexrism.meadowcompose.modifier.ScrollState
import com.nexrism.meadowcompose.modifier.TextInput
import com.nexrism.meadowcompose.node.Coord
import com.nexrism.meadowcompose.node.NodeOwner
import com.nexrism.meadowcompose.node.UiApplier
import com.nexrism.meadowcompose.node.UiNode
import com.nexrism.meadowcompose.text.FontCache
import com.nexrism.meadowcompose.unit.Constraints
import com.nexrism.meadowcompose.unit.Dp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.PreeditEvent
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvents
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.hypot

/** The window as the UI sees it. Read it to switch between layouts. */
data class WindowInfo(val width: Dp, val height: Dp, val pxPerDp: Float)

val LocalWindowInfo = compositionLocalOf<WindowInfo> { error("Only available inside a MeadowScreen or MeadowUi") }
internal val LocalUiHost = staticCompositionLocalOf<UiHost> { error("Only available inside a MeadowScreen or MeadowUi") }

/** Something shown above the screen's content. [onDismiss] null means it does not take input, like a tooltip. */
internal class Overlay(val onDismiss: (() -> Unit)?, val content: @Composable () -> Unit) {
	var focusBefore: Coord? = null
}

/** Coroutines and recomposition run on the render thread, only when the host lets them. */
private class FrameDispatcher : CoroutineDispatcher() {
	private val queue = ConcurrentLinkedQueue<Runnable>()

	override fun dispatch(context: CoroutineContext, block: Runnable) {
		queue += block
	}

	fun flush() {
		while (true) (queue.poll() ?: return).run()
	}
}

/** Runs one composition: recomposition, layout, input and drawing. */
internal class UiHost(
	private val name: String,
	private val uiScale: () -> UiScale,
	private val inputTarget: () -> GuiEventListener?,
) : NodeOwner {
	private val dispatcher = FrameDispatcher()
	private val clock = BroadcastFrameClock()
	private var failure: Throwable? = null
	private val scope = CoroutineScope(SupervisorJob() + dispatcher + clock + CoroutineExceptionHandler { _, error -> if (failure == null) failure = error })
	private val recomposer = Recomposer(scope.coroutineContext)
	private val root = UiNode().apply { measurePolicy = StackPolicy }
	private val composition = Composition(UiApplier(root), recomposer)
	private val layoutObserver = SnapshotStateObserver { it() }
	private var needsLayout = true
	private var lastFrame = 0L
	private var fontGeneration = FontCache.generation

	override var pxPerDp = 1f
		private set
	private var windowWidth = 0
	private var windowHeight = 0
	private var windowInfo by mutableStateOf(WindowInfo(Dp.Zero, Dp.Zero, 1f))

	val overlays = mutableStateListOf<Overlay>()

	var pointerX = -1f
		private set
	var pointerY = -1f
		private set
	private var hits = emptyList<Coord>()
	private val hovered = LinkedHashSet<Coord>()
	private var captured = emptyList<Coord>()
	private var pressX = 0f
	private var pressY = 0f
	private var dragX = 0f
	private var dragY = 0f
	private var movedSincePress = false
	private var focused: Coord? = null

	fun start(guiScale: Int, width: Int, height: Int, content: @Composable () -> Unit) {
		updateWindow(guiScale, width, height)
		layoutObserver.start()
		root.attach(this)
		scope.launch(start = CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
		composition.setContent {
			CompositionLocalProvider(LocalUiHost provides this, LocalWindowInfo provides windowInfo) {
				Layout(measurePolicy = StackPolicy) {
					Box { content() }
					for (overlay in overlays) key(overlay) { Box { overlay.content() } }
				}
			}
		}
	}

	fun dispose() {
		focus(null, false)
		composition.dispose()
		recomposer.cancel()
		scope.cancel()
		dispatcher.flush()
		layoutObserver.stop()
		layoutObserver.clear()
	}

	private fun updateWindow(guiScale: Int, width: Int, height: Int) {
		val scale = uiScale().pxPerDp(guiScale, width, height)
		if (width == windowWidth && height == windowHeight && scale == pxPerDp) return
		windowWidth = width
		windowHeight = height
		pxPerDp = scale
		windowInfo = WindowInfo(width.toDp(), height.toDp(), scale)
		needsLayout = true
	}

	/** Lets composition and effects catch up with state changes. */
	private fun pump(now: Long) {
		Snapshot.sendApplyNotifications()
		dispatcher.flush()
		clock.sendFrame(now)
		dispatcher.flush()
		failure?.let {
			failure = null
			throw IllegalStateException("Error in the content of $name", it)
		}
	}

	fun frame(graphics: GuiGraphicsExtractor, guiScale: Int, width: Int, height: Int, mouseX: Float, mouseY: Float) {
		val now = System.nanoTime()
		val seconds = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1e9f).coerceAtMost(0.1f)
		lastFrame = now
		if (fontGeneration != FontCache.generation) {
			fontGeneration = FontCache.generation
			needsLayout = true
		}
		updateWindow(guiScale, width, height)
		forEachCoord(root) { (it.element as? ScrollModifier)?.state?.onFrame(seconds) }
		pump(now)
		layoutIfNeeded()
		movePointer(mouseX, mouseY)
		val renderer = Renderer(graphics, pxPerDp, guiScale, width, height)
		renderer.followGraphics()
		root.draw(renderer)
		renderer.flush()
		hits.lastOrNull { it.element is CursorElement }?.let { graphics.requestCursor((it.element as CursorElement).cursor) }
	}

	private fun layoutIfNeeded() {
		// Positions reported by onPlaced can change state that layout reads, so allow a few passes.
		repeat(3) {
			Snapshot.sendApplyNotifications()
			if (!needsLayout) return
			needsLayout = false
			layoutObserver.observeReads(this, { it.needsLayout = true }) {
				root.measure(Constraints.fixed(windowWidth, windowHeight))
				root.placeAt(0, 0)
			}
			root.updatePositions(0, 0)
		}
	}

	override fun requestLayout() {
		needsLayout = true
	}

	override fun onDetached(node: UiNode) {
		if (focused?.node === node) focus(null, false)
		hovered.removeAll { it.node === node }
		captured = captured.filter { it.node !== node }
		hits = hits.filter { it.node !== node }
	}

	private fun forEachCoord(node: UiNode, action: (Coord) -> Unit) {
		node.chain.forEach(action)
		node.children.forEach { forEachCoord(it, action) }
	}

	// Pointer

	/** Collects the pointer coords under a position, outermost first, following only the topmost element. */
	private fun hitTest(node: UiNode, x: Float, y: Float, out: ArrayList<Coord>): Boolean {
		val mark = out.size
		fun miss(): Boolean {
			while (out.size > mark) out.removeLast()
			return false
		}
		for (coord in node.chain) {
			val inside = coord.contains(x, y)
			if (!inside && coord.element is ClipsInput) return miss()
			if (inside && coord.element is PointerElement) out += coord
		}
		val hit = out.size > mark
		for (i in node.children.indices.reversed()) if (hitTest(node.children[i], x, y, out)) return true
		return if (hit) true else miss()
	}

	private fun updateHits(x: Float, y: Float) {
		pointerX = x
		pointerY = y
		hits = ArrayList<Coord>().also { hitTest(root, x, y, it) }
	}

	private fun movePointer(x: Float, y: Float) {
		updateHits(x, y)
		val now = hits.filter { it.element is HoverElement && (captured.isEmpty() || captured.any { c -> c.node === it.node }) }
		for (coord in hovered.filter { it !in now }) {
			hovered -= coord
			(coord.element as? HoverElement)?.onChange?.invoke(false)
		}
		for (coord in now) if (hovered.add(coord)) (coord.element as HoverElement).onChange(true)
		if (captured.isNotEmpty() && (x != dragX || y != dragY)) {
			val dx = x - dragX
			val dy = y - dragY
			dragX = x
			dragY = y
			if (hypot(x - pressX, y - pressY) > 3f) movedSincePress = true
			for (coord in captured) (coord.element as? DragElement)?.let { it.onDrag(dragEvent(coord, dx, dy)) }
		}
	}

	private fun dragEvent(coord: Coord, dx: Float, dy: Float) =
		DragEvent(pointerX - coord.absX, pointerY - coord.absY, dx, dy, coord.width, coord.height)

	fun press(button: Int, x: Float, y: Float): Boolean {
		layoutIfNeeded()
		movePointer(x, y)
		if (button == RIGHT) {
			val click = hits.lastOrNull { (it.element as? ClickElement)?.let { e -> e.enabled && e.onRightClick != null } == true }?.element as? ClickElement
			click?.onRightClick?.invoke()
			return click != null
		}
		if (button != LEFT) return false
		focus(hits.lastOrNull { (it.element as? FocusElement)?.enabled == true }, false)
		val node = hits.lastOrNull { it.element is ClickElement || it.element is DragElement }?.node ?: return hits.isNotEmpty()
		captured = hits.filter {
			it.node === node && ((it.element as? ClickElement)?.enabled == true || (it.element as? DragElement)?.enabled == true)
		}
		pressX = x
		pressY = y
		dragX = x
		dragY = y
		movedSincePress = false
		for (coord in captured) when (val element = coord.element) {
			is ClickElement -> element.state.pressed = true
			is DragElement -> {
				element.state.pressed = true
				element.onStart(dragEvent(coord, 0f, 0f))
			}
		}
		return true
	}

	fun release(button: Int, x: Float, y: Float): Boolean {
		if (button != LEFT || captured.isEmpty()) return false
		movePointer(x, y)
		val old = captured
		captured = emptyList()
		val dragged = movedSincePress && old.any { it.element is DragElement }
		for (coord in old) when (val element = coord.element) {
			is DragElement -> {
				element.state.pressed = false
				element.onEnd()
			}
			is ClickElement -> {
				element.state.pressed = false
				if (!dragged && coord in hits) click(element)
			}
		}
		return true
	}

	private fun click(element: ClickElement) {
		if (element.sound) Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK))
		element.onClick()
	}

	fun scroll(x: Float, y: Float, deltaX: Float, deltaY: Float): Boolean {
		layoutIfNeeded()
		updateHits(x, y)
		return hits.asReversed().any { coord ->
			when (val element = coord.element) {
				is ScrollElement -> element.onScroll(deltaX, deltaY)
				is ScrollModifier -> {
					val delta = if (element.vertical) deltaY else if (deltaX != 0f) deltaX else deltaY
					delta != 0f && element.state.scrollBy(-delta * SCROLL_STEP * pxPerDp)
				}
				else -> false
			}
		}
	}

	// Keyboard

	private val textInput: TextInput? get() = (focused?.element as? FocusElement)?.text
	val capturesText: Boolean get() = textInput != null

	fun focus(coord: Coord?, fromKeyboard: Boolean) {
		val old = focused
		if (old === coord) {
			(coord?.element as? FocusElement)?.state?.focusVisible = fromKeyboard
			return
		}
		focused = coord
		(old?.element as? FocusElement)?.let {
			it.state.focused = false
			it.state.focusVisible = false
			it.onFocusChange(false)
			if (it.text != null) textFocusChanged(false)
		}
		(coord?.element as? FocusElement)?.let {
			it.state.focused = true
			it.state.focusVisible = fromKeyboard
			it.onFocusChange(true)
			if (it.text != null) textFocusChanged(true)
		}
		if (coord != null && fromKeyboard) revealInScroll(coord)
	}

	/** The element that was told about the focus also hears about its end, even if another screen is open by then. */
	private var textTarget: GuiEventListener? = null

	private fun textFocusChanged(focused: Boolean) {
		val target = (if (focused) inputTarget() else textTarget) ?: return
		textTarget = if (focused) target else null
		Minecraft.getInstance().onTextInputFocusChange(target, focused)
	}

	private fun revealInScroll(target: Coord) {
		var node: UiNode? = target.node
		while (node != null) {
			for (coord in node.chain) {
				val scroll = coord.element as? ScrollModifier ?: continue
				val start = if (scroll.vertical) target.absY - coord.absY else target.absX - coord.absX
				val size = if (scroll.vertical) target.height else target.width
				val view = if (scroll.vertical) coord.height else coord.width
				if (start < 0) scroll.state.scrollBy(start.toFloat())
				else if (start + size > view) scroll.state.scrollBy((start + size - view).toFloat())
			}
			node = node.parent
		}
	}

	/** Focusable coords in tab order. While a dismissible overlay is open, only its own. */
	private fun focusables(): List<Coord> {
		val stack = root.children.firstOrNull() ?: return emptyList()
		val overlay = overlays.indexOfLast { it.onDismiss != null }
		val out = ArrayList<Coord>()
		forEachCoord(stack.children.getOrNull(overlay + 1) ?: stack) {
			if ((it.element as? FocusElement)?.enabled == true && it.width > 0 && it.height > 0) out += it
		}
		return out
	}

	fun key(event: KeyEvent): Boolean {
		layoutIfNeeded()
		if (event.isEscape) {
			val overlay = overlays.lastOrNull { it.onDismiss != null } ?: return false
			overlay.onDismiss!!()
			return true
		}
		var node: UiNode? = focused?.node
		while (node != null) {
			for (coord in node.chain.asReversed()) if ((coord.element as? KeyElement)?.onKey?.invoke(event) == true) return true
			node = node.parent
		}
		if (event.input() == InputConstants.KEY_TAB) return moveFocus(if (event.hasShiftDown()) -1 else 1)
		if (capturesText) return false
		if (event.isSelection) {
			val click = focused?.node?.chain?.firstNotNullOfOrNull { it.element as? ClickElement }
			if (click == null || !click.enabled) return false
			if (!event.repeat) click(click)
			return true
		}
		return when {
			event.isLeft -> moveFocus(-1, 0)
			event.isRight -> moveFocus(1, 0)
			event.isUp -> moveFocus(0, -1)
			event.isDown -> moveFocus(0, 1)
			else -> false
		}
	}

	private fun moveFocus(step: Int): Boolean {
		val all = focusables().ifEmpty { return false }
		val index = all.indexOf(focused)
		focus(all[if (index < 0) (if (step > 0) 0 else all.lastIndex) else (index + step).mod(all.size)], true)
		return true
	}

	/** Moves to the nearest element in a direction, preferring ones that line up. */
	private fun moveFocus(dx: Int, dy: Int): Boolean {
		val all = focusables().ifEmpty { return false }
		val from = focused?.takeIf { it in all } ?: return moveFocus(1)
		val best = all.filter { it !== from }.mapNotNull { to ->
			val x = (to.absX + to.width / 2) - (from.absX + from.width / 2)
			val y = (to.absY + to.height / 2) - (from.absY + from.height / 2)
			val along = x * dx + y * dy
			if (along <= 0) null else to to along + 3 * abs(if (dx != 0) y else x)
		}.minByOrNull { it.second } ?: return false
		focus(best.first, true)
		return true
	}

	fun type(text: String): Boolean = textInput?.type(text) ?: false

	fun preedit(event: PreeditEvent?): Boolean {
		val input = textInput ?: return false
		input.preedit(event)
		return true
	}

	// Overlays

	fun show(overlay: Overlay) {
		overlay.focusBefore = focused
		overlays += overlay
	}

	fun hide(overlay: Overlay) {
		overlays -= overlay
		val before = overlay.focusBefore
		if (overlay.onDismiss != null && before != null && before.alive && before.node.owner != null) {
			focus(before, (before.element as? FocusElement)?.state?.focusVisible == true)
		}
	}

	private companion object {
		const val LEFT = 1
		const val RIGHT = 3
		const val SCROLL_STEP = 24f

		val StackPolicy = MeasurePolicy { measurables, constraints ->
			val placeables = measurables.map { it.measure(constraints) }
			layout(constraints.maxWidth, constraints.maxHeight) { placeables.forEach { it.place(0, 0) } }
		}
	}
}
