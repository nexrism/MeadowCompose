// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nexrism.meadowcompose.node.Coord
import com.nexrism.meadowcompose.screen.UiHost

/** What the pointer and keyboard are doing to an element. Pass one to input modifiers and read it to style the element. */
@Stable
class InteractionState {
	var hovered by mutableStateOf(false)
		internal set
	var pressed by mutableStateOf(false)
		internal set
	var focused by mutableStateOf(false)
		internal set

	/** True when the element got focus from the keyboard, so a focus ring is useful. */
	var focusVisible by mutableStateOf(false)
		internal set
}

@Composable
fun rememberInteractionState(): InteractionState = remember { InteractionState() }

/** Moves keyboard focus to the element it is attached to. Safe to call before the element is on screen. */
@Stable
class FocusRequester {
	internal var coord: Coord? = null
	private var pending = false

	fun requestFocus() {
		val target = coord?.takeIf { it.alive && it.node.owner != null }
		if (target != null) (target.node.owner as UiHost).focus(target, false) else pending = true
	}

	internal fun attach(coord: Coord) {
		this.coord = coord
		if (pending) {
			pending = false
			requestFocus()
		}
	}
}
