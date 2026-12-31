// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nexrism.meadowcompose.animation.Animated
import com.nexrism.meadowcompose.animation.animateFloat
import com.nexrism.meadowcompose.icon.Icon
import com.nexrism.meadowcompose.icon.MeadowIcon
import com.nexrism.meadowcompose.icon.MeadowIcons
import com.nexrism.meadowcompose.input.rememberInteractionState
import com.nexrism.meadowcompose.layout.Alignment
import com.nexrism.meadowcompose.layout.Arrangement
import com.nexrism.meadowcompose.layout.Column
import com.nexrism.meadowcompose.layout.ColumnScope
import com.nexrism.meadowcompose.layout.Row
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.alpha
import com.nexrism.meadowcompose.modifier.background
import com.nexrism.meadowcompose.modifier.blockPointer
import com.nexrism.meadowcompose.modifier.border
import com.nexrism.meadowcompose.modifier.clickable
import com.nexrism.meadowcompose.modifier.fillMaxWidth
import com.nexrism.meadowcompose.modifier.padding
import com.nexrism.meadowcompose.modifier.rememberScrollState
import com.nexrism.meadowcompose.modifier.rotate
import com.nexrism.meadowcompose.modifier.shadow
import com.nexrism.meadowcompose.modifier.verticalScroll
import com.nexrism.meadowcompose.text.Text
import com.nexrism.meadowcompose.text.TextOverflow
import com.nexrism.meadowcompose.theme.MeadowTheme
import com.nexrism.meadowcompose.unit.dp

/** A menu next to [anchor], closed by [onDismiss]. Fill it with [DropdownItem]s or anything else. */
@Composable
fun DropdownMenu(anchor: PopupAnchor, onDismiss: () -> Unit, matchAnchorWidth: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
	Popup(anchor, onDismiss, matchAnchorWidth = matchAnchorWidth) {
		val theme = MeadowTheme.current
		val shape = theme.dimensions.shape
		val appear = remember { Animated(0f) { a, b, t -> a + (b - a) * t } }
		LaunchedEffect(Unit) { appear.animateTo(1f, 120) }
		Column(
			Modifier.alpha { appear.value }
				.shadow(12.dp, theme.colors.shadow, shape, offsetY = 3.dp)
				.background(theme.colors.popup, shape)
				.border(theme.dimensions.borderWidth, theme.colors.borderHovered, shape)
				.blockPointer()
				.padding(3.dp)
				.verticalScroll(rememberScrollState()),
			content = content,
		)
	}
}

@Composable
fun DropdownItem(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: MeadowIcon? = null, selected: Boolean = false) {
	val state = rememberInteractionState()
	val theme = MeadowTheme.current
	Row(
		modifier.fillMaxWidth().surface(state, SurfaceColors.Ghost).clickable(state, onClick = onClick).padding(8.dp, 5.dp),
		Arrangement.spacedBy(theme.dimensions.iconGap), Alignment.CenterVertically,
	) {
		if (icon != null) Icon(icon)
		Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
		if (selected) Icon(MeadowIcons.Check, size = 10.dp, tint = theme.colors.textMuted)
	}
}

/** A button that shows the [selected] option and opens a list of all [options]. [name] turns an option into its label. */
@Composable
fun <T> Dropdown(
	options: List<T>,
	selected: T,
	onSelect: (T) -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	leading: (@Composable () -> Unit)? = null,
	name: (T) -> String = { it.toString() },
) {
	var open by remember { mutableStateOf(false) }
	val anchor = rememberPopupAnchor()
	val turn = animateFloat(if (open) 180f else 0f)
	Button(
		name(selected), { open = !open }, modifier.popupAnchor(anchor), enabled = enabled, leading = leading,
		trailing = { Icon(MeadowIcons.ChevronDown, Modifier.rotate { turn.value }, size = 10.dp) },
	)
	if (open) {
		DropdownMenu(anchor, { open = false }) {
			for (option in options) {
				DropdownItem(name(option), { open = false; onSelect(option) }, selected = option == selected)
			}
		}
	}
}
