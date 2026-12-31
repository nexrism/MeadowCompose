// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.nexrism.meadowcompose.input.InteractionState
import com.nexrism.meadowcompose.layout.Box
import com.nexrism.meadowcompose.layout.Layout
import com.nexrism.meadowcompose.layout.MeasurePolicy
import com.nexrism.meadowcompose.layout.Spacer
import com.nexrism.meadowcompose.modifier.ClickElement
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.PlacedBounds
import com.nexrism.meadowcompose.modifier.fillMaxSize
import com.nexrism.meadowcompose.modifier.onPlaced
import com.nexrism.meadowcompose.screen.LocalUiHost
import com.nexrism.meadowcompose.screen.Overlay
import com.nexrism.meadowcompose.unit.Constraints
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp

/** Remembers where an element is, so a [Popup] can open next to it. */
@Stable
class PopupAnchor {
	internal var bounds by mutableStateOf<PlacedBounds?>(null)
}

@Composable
fun rememberPopupAnchor(): PopupAnchor = remember { PopupAnchor() }

fun Modifier.popupAnchor(anchor: PopupAnchor): Modifier = onPlaced { if (anchor.bounds != it) anchor.bounds = it }

enum class PopupSide { Below, Above }

/**
 * Shows [content] above the whole screen, next to [anchor]. It switches sides and shifts to stay inside the window.
 * With [onDismiss], clicking outside or pressing Escape calls it; without, the popup ignores all input.
 */
@Composable
fun Popup(
	anchor: PopupAnchor,
	onDismiss: (() -> Unit)?,
	side: PopupSide = PopupSide.Below,
	gap: Dp = 4.dp,
	matchAnchorWidth: Boolean = false,
	centered: Boolean = false,
	content: @Composable () -> Unit,
) {
	val host = LocalUiHost.current
	val locals by rememberUpdatedState(currentCompositionLocalContext)
	val currentContent by rememberUpdatedState(content)
	val currentDismiss by rememberUpdatedState(onDismiss)
	val policy = remember(anchor, side, gap, matchAnchorWidth, centered) { popupPolicy(anchor, side, gap, matchAnchorWidth, centered) }
	val currentPolicy by rememberUpdatedState(policy)
	val dismissible = onDismiss != null
	DisposableEffect(host, dismissible) {
		val overlay = Overlay(if (dismissible) ({ currentDismiss?.invoke() }) else null) {
			CompositionLocalProvider(locals) {
				if (dismissible) Spacer(Modifier.fillMaxSize().then(ClickElement(true, InteractionState(), false, null) { currentDismiss?.invoke() }))
				Layout(measurePolicy = currentPolicy) { Box { currentContent() } }
			}
		}
		host.show(overlay)
		onDispose { host.hide(overlay) }
	}
}

private fun popupPolicy(anchor: PopupAnchor, side: PopupSide, gap: Dp, matchWidth: Boolean, centered: Boolean) = MeasurePolicy { measurables, constraints ->
	val windowWidth = constraints.maxWidth
	val windowHeight = constraints.maxHeight
	val at = anchor.bounds ?: PlacedBounds(0, 0, 0, 0)
	val space = gap.roundToPx()
	val margin = 4.dp.roundToPx()
	val below = (windowHeight - at.y - at.height - space - margin).coerceAtLeast(0)
	val above = (at.y - space - margin).coerceAtLeast(0)
	val available = (windowWidth - margin * 2).coerceAtLeast(0)
	val popup = measurables.first().measure(
		Constraints(if (matchWidth) at.width.coerceAtMost(available) else 0, if (matchWidth) at.width.coerceAtMost(available) else available, 0, maxOf(below, above)),
	)
	val goBelow = if (side == PopupSide.Below) popup.height <= below || below >= above else popup.height > above && below > above
	layout(windowWidth, windowHeight) {
		val x = if (centered) at.x + (at.width - popup.width) / 2 else at.x
		popup.place(
			x.coerceIn(margin, maxOf(margin, windowWidth - popup.width - margin)),
			if (goBelow) at.y + at.height + space else at.y - space - popup.height,
		)
	}
}
