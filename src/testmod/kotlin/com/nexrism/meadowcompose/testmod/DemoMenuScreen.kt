// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.testmod

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nexrism.meadowcompose.component.Button
import com.nexrism.meadowcompose.component.Card
import com.nexrism.meadowcompose.component.Dropdown
import com.nexrism.meadowcompose.component.IconButton
import com.nexrism.meadowcompose.component.NotificationDot
import com.nexrism.meadowcompose.component.PopupSide
import com.nexrism.meadowcompose.component.Tooltip
import com.nexrism.meadowcompose.graphics.Canvas
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.icon.Icon
import com.nexrism.meadowcompose.icon.MeadowIcons
import com.nexrism.meadowcompose.image.Image
import com.nexrism.meadowcompose.image.ImageSource
import com.nexrism.meadowcompose.layout.Alignment
import com.nexrism.meadowcompose.layout.Arrangement
import com.nexrism.meadowcompose.layout.Box
import com.nexrism.meadowcompose.layout.Column
import com.nexrism.meadowcompose.layout.Row
import com.nexrism.meadowcompose.layout.Spacer
import com.nexrism.meadowcompose.minecraft.PlayerHead
import com.nexrism.meadowcompose.minecraft.PlayerModel
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.fillMaxSize
import com.nexrism.meadowcompose.modifier.fillMaxWidth
import com.nexrism.meadowcompose.modifier.height
import com.nexrism.meadowcompose.modifier.padding
import com.nexrism.meadowcompose.modifier.size
import com.nexrism.meadowcompose.modifier.width
import com.nexrism.meadowcompose.screen.MeadowScreen
import com.nexrism.meadowcompose.screen.ScreenBackground
import com.nexrism.meadowcompose.screen.UiScale
import com.nexrism.meadowcompose.text.FontWeight
import com.nexrism.meadowcompose.text.Text
import com.nexrism.meadowcompose.text.TextOverflow
import com.nexrism.meadowcompose.theme.MeadowTheme
import com.nexrism.meadowcompose.unit.dp
import net.minecraft.client.resources.DefaultPlayerSkin
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier

/** A menu-like layout with made-up data. Its buttons do nothing. It only shows that the library can draw such a screen. */
class DemoMenuScreen : MeadowScreen(Component.literal("MeadowCompose demo")) {
	override val background = ScreenBackground.panorama(dim = Color(0x73000000))
	override val uiScale = UiScale.Fit(960, 540)

	private class Entry(val title: String, val subtitle: String, val picture: String)

	private val entries = listOf(
		Entry("Sample World", "Singleplayer · Creative", "panorama_0"),
		Entry("play.example.net", "40 players online", "panorama_2"),
		Entry("A world with a very long name", "Singleplayer · Survival", "panorama_3"),
	)

	@Composable
	override fun Content() {
		val skin = remember { DefaultPlayerSkin.getDefaultSkin() }
		Box(Modifier.fillMaxSize()) {
			Row(Modifier.align(Alignment.TopEnd).padding(8.dp), Arrangement.spacedBy(7.dp)) {
				val icons = listOf(MeadowIcons.Star, MeadowIcons.Sun, MeadowIcons.Moon, MeadowIcons.Bell, MeadowIcons.Maximize, MeadowIcons.Close)
				val names = listOf("Favorites", "Light", "Dark", "Notifications", "Fullscreen", "Close")
				icons.forEachIndexed { i, icon -> Tooltip(names[i]) { IconButton(icon, {}) } }
			}

			Column(Modifier.align(Alignment.CenterStart).padding(left = 25.dp, bottom = 115.dp).width(198.dp), Arrangement.spacedBy(8.dp)) {
				var filter by remember { mutableStateOf("Quickplay") }
				Dropdown(listOf("Quickplay", "Worlds", "Servers"), filter, { filter = it }, Modifier.fillMaxWidth(), leading = { Icon(MeadowIcons.Enter) })
				for (entry in entries) EntryCard(entry)
			}

			Column(Modifier.align(Alignment.Center).padding(top = 16.dp).width(290.dp), Arrangement.spacedBy(9.5.dp), Alignment.CenterHorizontally) {
				Logo(Modifier.size(50.dp))
				Text("EXAMPLE", Modifier.padding(bottom = 22.dp), size = 28.dp, weight = FontWeight.Bold, color = Color.White)
				Button("Singleplayer", {}, Modifier.fillMaxWidth(), MeadowIcons.User)
				Button("Multiplayer", {}, Modifier.fillMaxWidth(), MeadowIcons.Users)
				Button("Realms", {}, Modifier.fillMaxWidth(), MeadowIcons.Globe)
				Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
					Button("Settings", {}, Modifier.weight(1f), MeadowIcons.Settings)
					Button("Mods", {}, Modifier.weight(1f), MeadowIcons.Sliders)
				}
			}

			Column(Modifier.align(Alignment.CenterEnd).padding(right = 25.dp).width(198.dp), Arrangement.spacedBy(9.5.dp)) {
				PlayerModel(skin, Modifier.fillMaxWidth().height(134.dp), zoom = 1.9f, fadeBottom = 0.2f, followPointer = true)
				var account by remember { mutableStateOf("Player One") }
				Dropdown(
					listOf("Player One", "Player Two"), account, { account = it }, Modifier.fillMaxWidth(),
					leading = { PlayerHead(skin, Modifier.size(19.dp), Shape(3.dp)) },
				)
				Button("Host World", {}, Modifier.fillMaxWidth(), MeadowIcons.Enter)
				Button("Social", {}, Modifier.fillMaxWidth(), MeadowIcons.Chat, trailing = { NotificationDot() })
				Button("Wardrobe", {}, Modifier.fillMaxWidth(), MeadowIcons.Gem)
			}

			Row(Modifier.align(Alignment.BottomStart).padding(14.dp, 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
				Logo(Modifier.size(13.dp))
				Text("EXAMPLE", size = 9.dp, weight = FontWeight.Bold, color = Color.White)
				Text("Demo 1.0", size = 9.dp)
			}
			Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) {
				Tooltip("Components", side = PopupSide.Above) { IconButton(MeadowIcons.Box, { minecraft.gui.setScreen(DemoGalleryScreen()) }) }
			}
			Text("Fake data. The buttons do nothing.", Modifier.align(Alignment.BottomEnd).padding(12.dp, 9.dp), size = 8.5.dp)
		}
	}

	@Composable
	private fun EntryCard(entry: Entry) {
		val theme = MeadowTheme.current
		Card({}, Modifier.fillMaxWidth()) {
			val texture = Identifier.withDefaultNamespace("textures/gui/title/background/${entry.picture}.png")
			Image(remember(entry) { ImageSource(texture) }, Modifier.size(27.dp), Shape(3.dp))
			Column(Modifier.weight(1f)) {
				Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = theme.typography.label.copy(weight = FontWeight.Normal))
				Text(entry.subtitle, color = theme.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = theme.typography.caption)
			}
			Icon(MeadowIcons.ChevronRight, tint = theme.colors.textMuted)
			Spacer(Modifier.width(0.dp))
		}
	}

	/** Made-up mark: a flower of circles, to show Canvas drawing. */
	@Composable
	private fun Logo(modifier: Modifier) = Canvas(modifier) {
		val petal = width * 0.19f
		for (i in 0 until 6) {
			val angle = Math.PI * i / 3
			drawCircle(Color.White, width / 2 + (Math.sin(angle) * width * 0.31).toFloat(), height / 2 - (Math.cos(angle) * height * 0.31).toFloat(), petal)
		}
		drawCircle(Color.White, width / 2, height / 2, width * 0.24f)
		drawCircle(Color(0xFF3D5BFF), width / 2, height / 2, width * 0.12f)
	}
}
