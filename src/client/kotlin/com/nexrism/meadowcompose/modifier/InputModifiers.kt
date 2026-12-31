// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.modifier

import com.mojang.blaze3d.platform.cursor.CursorType
import com.mojang.blaze3d.platform.cursor.CursorTypes
import com.nexrism.meadowcompose.input.FocusRequester
import com.nexrism.meadowcompose.input.InteractionState
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.PreeditEvent

/**
 * Makes the element clickable with the mouse and, when focused, with Enter or Space.
 * [state] receives hover, press and focus. [sound] plays Minecraft's button click.
 */
fun Modifier.clickable(
	state: InteractionState = InteractionState(),
	enabled: Boolean = true,
	focusable: Boolean = true,
	sound: Boolean = true,
	onRightClick: (() -> Unit)? = null,
	onClick: () -> Unit,
): Modifier = hoverable(state)
	.cursor(if (enabled) CursorTypes.POINTING_HAND else CursorTypes.NOT_ALLOWED)
	.then(if (focusable) FocusElement(enabled, state) else Modifier)
	.then(ClickElement(enabled, state, sound, onRightClick, onClick))

/** Tracks the pointer without reacting to clicks. */
fun Modifier.hoverable(state: InteractionState): Modifier = then(HoverElement { state.hovered = it })
fun Modifier.onHover(onChange: (hovered: Boolean) -> Unit): Modifier = then(HoverElement(onChange))

/** The mouse cursor shown over the element. */
fun Modifier.cursor(cursor: CursorType): Modifier = then(CursorElement(cursor))

/** Pointer position relative to the element, and movement since the last event, in physical pixels. */
data class DragEvent(val x: Float, val y: Float, val deltaX: Float, val deltaY: Float, val width: Int, val height: Int)

/** Follows the left mouse button from press to release, even when the pointer leaves the element. */
fun Modifier.draggable(
	enabled: Boolean = true,
	state: InteractionState = InteractionState(),
	onStart: (DragEvent) -> Unit = {},
	onEnd: () -> Unit = {},
	onDrag: (DragEvent) -> Unit,
): Modifier = then(DragElement(enabled, state, onStart, onDrag, onEnd))

/** Lets the element take keyboard focus. */
fun Modifier.focusable(
	state: InteractionState = InteractionState(),
	enabled: Boolean = true,
	requester: FocusRequester? = null,
	onFocusChange: (Boolean) -> Unit = {},
): Modifier = then(FocusElement(enabled, state, requester, onFocusChange))

/** Handles key presses while this element or something inside it has focus. Return true to stop further handling. */
fun Modifier.onKey(onKey: (KeyEvent) -> Boolean): Modifier = then(KeyElement(onKey))

/** Handles the mouse wheel. Return true to keep outer elements from scrolling. */
fun Modifier.onScroll(onScroll: (deltaX: Float, deltaY: Float) -> Boolean): Modifier = then(ScrollElement(onScroll))

/** Stops the pointer from reaching elements underneath. */
fun Modifier.blockPointer(): Modifier = then(BlockElement)

/** Marks elements the pointer can hit. */
internal interface PointerElement : Modifier.Element

internal class HoverElement(val onChange: (Boolean) -> Unit) : PointerElement
internal data class CursorElement(val cursor: CursorType) : PointerElement
internal class ClickElement(
	val enabled: Boolean, val state: InteractionState, val sound: Boolean, val onRightClick: (() -> Unit)?, val onClick: () -> Unit,
) : PointerElement

internal class DragElement(
	val enabled: Boolean, val state: InteractionState, val onStart: (DragEvent) -> Unit, val onDrag: (DragEvent) -> Unit, val onEnd: () -> Unit,
) : PointerElement

internal class ScrollElement(val onScroll: (Float, Float) -> Boolean) : PointerElement
internal data object BlockElement : PointerElement
internal class KeyElement(val onKey: (KeyEvent) -> Boolean) : Modifier.Element

internal class FocusElement(
	val enabled: Boolean,
	val state: InteractionState,
	val requester: FocusRequester? = null,
	val onFocusChange: (Boolean) -> Unit = {},
	val text: TextInput? = null,
) : PointerElement, PlacedCallback {
	override fun report(coord: com.nexrism.meadowcompose.node.Coord) {
		requester?.attach(coord)
	}
}

/** Receives typed text while focused. */
internal interface TextInput {
	fun type(text: String): Boolean
	fun preedit(event: PreeditEvent?)
}
