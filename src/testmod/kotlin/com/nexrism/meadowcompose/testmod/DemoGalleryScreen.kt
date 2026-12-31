// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.testmod

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nexrism.meadowcompose.animation.animateLoop
import com.nexrism.meadowcompose.component.Button
import com.nexrism.meadowcompose.component.Card
import com.nexrism.meadowcompose.component.Dropdown
import com.nexrism.meadowcompose.component.IconButton
import com.nexrism.meadowcompose.component.NotificationDot
import com.nexrism.meadowcompose.component.Slider
import com.nexrism.meadowcompose.component.SurfaceColors
import com.nexrism.meadowcompose.component.TextField
import com.nexrism.meadowcompose.component.Toggle
import com.nexrism.meadowcompose.component.Tooltip
import com.nexrism.meadowcompose.graphics.Brush
import com.nexrism.meadowcompose.graphics.Canvas
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.Path
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.icon.Icon
import com.nexrism.meadowcompose.icon.MeadowIcon
import com.nexrism.meadowcompose.icon.MeadowIcons
import com.nexrism.meadowcompose.image.Image
import com.nexrism.meadowcompose.image.ImageSource
import com.nexrism.meadowcompose.layout.Alignment
import com.nexrism.meadowcompose.layout.Arrangement
import com.nexrism.meadowcompose.layout.Box
import com.nexrism.meadowcompose.layout.Column
import com.nexrism.meadowcompose.layout.Row
import com.nexrism.meadowcompose.minecraft.PlayerHead
import com.nexrism.meadowcompose.minecraft.PlayerModel
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.PlacedBounds
import com.nexrism.meadowcompose.modifier.background
import com.nexrism.meadowcompose.modifier.border
import com.nexrism.meadowcompose.modifier.fillMaxSize
import com.nexrism.meadowcompose.modifier.fillMaxWidth
import com.nexrism.meadowcompose.modifier.height
import com.nexrism.meadowcompose.modifier.onPlaced
import com.nexrism.meadowcompose.modifier.padding
import com.nexrism.meadowcompose.modifier.rememberScrollState
import com.nexrism.meadowcompose.modifier.rotate
import com.nexrism.meadowcompose.modifier.shadow
import com.nexrism.meadowcompose.modifier.size
import com.nexrism.meadowcompose.modifier.verticalScroll
import com.nexrism.meadowcompose.modifier.width
import com.nexrism.meadowcompose.screen.MeadowScreen
import com.nexrism.meadowcompose.screen.ScreenBackground
import com.nexrism.meadowcompose.screen.UiScale
import com.nexrism.meadowcompose.text.FontWeight
import com.nexrism.meadowcompose.text.Text
import com.nexrism.meadowcompose.text.TextAlign
import com.nexrism.meadowcompose.text.TextOverflow
import com.nexrism.meadowcompose.theme.MeadowTheme
import com.nexrism.meadowcompose.unit.dp
import net.minecraft.client.resources.DefaultPlayerSkin
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier

/** What the gallery's controls are set to. The automated test reads this. */
class GalleryState {
	var clicks by mutableIntStateOf(0)
	var toggled by mutableStateOf(true)
	var slider by mutableFloatStateOf(0.4f)
	var stepped by mutableFloatStateOf(3f)
	var name by mutableStateOf("")
	var submitted by mutableStateOf<String?>(null)
	var choice by mutableStateOf("Medium")

	/** Window positions by name, so the test knows where to click. */
	val places = HashMap<String, PlacedBounds>()
}

/** Every component and drawing feature on one screen. */
class DemoGalleryScreen(val state: GalleryState = GalleryState()) : MeadowScreen(Component.literal("Components"), DemoMenuScreen()) {
	override val background = ScreenBackground.panorama(dim = Color(0x99000000), blur = true)
	override val uiScale = UiScale.Fit(720, 400)

	private fun Modifier.named(name: String) = onPlaced { state.places[name] = it }

	@Composable
	override fun Content() {
		Row(Modifier.fillMaxSize().padding(14.dp), Arrangement.spacedBy(10.dp)) {
			Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(right = 5.dp), Arrangement.spacedBy(8.dp)) { Controls() }
			Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { Drawing() }
			Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { TextAndMinecraft() }
		}
	}

	@Composable
	private fun Section(title: String, content: @Composable () -> Unit) = Card(Modifier.fillMaxWidth()) {
		Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp)) {
			Text(title, color = MeadowTheme.current.colors.textMuted, style = MeadowTheme.current.typography.caption)
			content()
		}
	}

	@Composable
	private fun Controls() {
		Section("Buttons") {
			Button("Clicked ${state.clicks} times", { state.clicks++ }, Modifier.fillMaxWidth().named("button"), MeadowIcons.Play)
			Button("Accent", {}, Modifier.fillMaxWidth(), MeadowIcons.Check, colors = SurfaceColors.Accent)
			Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				Button("Disabled", { state.clicks += 100 }, Modifier.weight(1f).named("disabled"), enabled = false)
				Tooltip("A tooltip explains an icon", Modifier.named("tooltip")) { IconButton(MeadowIcons.Info, {}) }
				IconButton(MeadowIcons.Trash, {}, colors = SurfaceColors.Ghost)
			}
			Button("With dot", {}, Modifier.fillMaxWidth(), MeadowIcons.Bell, trailing = { NotificationDot() })
		}
		Section("Input") {
			Dropdown(listOf("Low", "Medium", "High", "A choice with a very long label that must be cut"), state.choice, { state.choice = it }, Modifier.fillMaxWidth().named("dropdown"))
			TextField(state.name, { state.name = it }, Modifier.fillMaxWidth().named("field"), "Type here", MeadowIcons.Search, onSubmit = { state.submitted = state.name })
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text("Toggle", Modifier.weight(1f))
				Toggle(state.toggled, { state.toggled = it }, Modifier.named("toggle"))
			}
			Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
				Slider(state.slider, { state.slider = it }, Modifier.weight(1f).named("slider"))
				Text("%.2f".format(state.slider), Modifier.width(26.dp), align = TextAlign.End)
			}
			Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
				Slider(state.stepped, { state.stepped = it }, Modifier.weight(1f), 0f..10f, 1f)
				Text("${state.stepped.toInt()}", Modifier.width(26.dp), align = TextAlign.End)
			}
		}
		Section("More, to make this column scroll") {
			for (i in 1..4) Card({}, Modifier.fillMaxWidth()) { Text("Entry $i") }
		}
	}

	@Composable
	private fun Drawing() {
		Section("Shapes, borders, gradients, shadows") {
			Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				val white = Color(0xFFDDE1F0)
				Box(Modifier.size(34.dp).background(Color(0xFF3D5BFF), Shape(2.dp)))
				Box(Modifier.size(34.dp).background(Color(0xFF3D5BFF), Shape(10.dp)).border(1.dp, white, Shape(10.dp)))
				Box(Modifier.size(34.dp).border(1.dp, white, Shape.Circle))
				Box(Modifier.size(34.dp).background(Color(0xFF3D5BFF), Shape(17.dp, 0.dp, 17.dp, 4.dp)))
			}
			Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				Box(Modifier.size(34.dp).background(Brush.vertical(Color(0xFFFF7A59), Color(0xFF8A3DFF)), Shape(6.dp)))
				Box(Modifier.size(34.dp).background(Brush.horizontal(listOf(Color(0xFFFF5959), Color(0xFFFFD859), Color(0xFF59FF9C))), Shape(6.dp)))
				Box(Modifier.size(34.dp).background(Brush.angled(Color(0xFF00D4FF), Color.Transparent, 45f), Shape(6.dp)))
				Box(Modifier.size(34.dp).shadow(10.dp, Color(0xFF000000), Shape(6.dp), offsetY = 3.dp).background(Color(0x801A2229), Shape(6.dp)))
			}
		}
		Section("Canvas and rotation") {
			val wave = remember { Path().moveTo(0f, 20f).cubicTo(20f, -20f, 40f, 60f, 60f, 20f) }
			val spin = animateLoop(4000)
			Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
				Canvas(Modifier.size(60.dp, 40.dp)) {
					drawPath(wave, Color(0xFF59FF9C), scale = pxPerDp, strokeWidth = 2.dp.toPx())
					drawLine(Color.White, 0f, height, width, 0f, 1.dp.toPx())
				}
				Box(Modifier.size(28.dp).rotate { 20f }.background(Color(0xFFFFD859), Shape(5.dp)))
				Icon(MeadowIcons.Refresh, Modifier.rotate { spin.value * 360f }, 24.dp)
				PlayerHead(DefaultPlayerSkin.getDefaultSkin(), Modifier.size(28.dp).rotate { -15f }, Shape(5.dp))
			}
		}
		Section("Icons at any size") {
			val custom = remember { MeadowIcon.lines("M4 12h4l3-8 4 16 3-8h2", strokeWidth = 2f) }
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
				for (size in listOf(8, 12, 16, 24, 40)) Icon(MeadowIcons.Settings, size = size.dp)
				Icon(custom, size = 24.dp, tint = Color(0xFFFF7A59))
			}
			val all = MeadowIcons.ids.map { MeadowIcons[it]!! }
			for (row in all.chunked(12)) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { for (icon in row) Icon(icon) }
		}
	}

	@Composable
	private fun TextAndMinecraft() {
		Section("Text") {
			Text("Title in SemiBold", style = MeadowTheme.current.typography.title)
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Text("Regular")
				Text("Medium", weight = FontWeight.Medium)
				Text("Bold", weight = FontWeight.Bold)
				Text("Colored", color = Color(0xFFFF7A59))
			}
			Text("This paragraph wraps onto a second line and then ends with an ellipsis because it is limited to two lines, however much more there is to say.", maxLines = 2, overflow = TextOverflow.Ellipsis)
			Text("Centered", Modifier.fillMaxWidth(), align = TextAlign.Center)
			Text("Fallback: Привет, 你好, ★")
		}
		Section("Player and images") {
			Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
				val skin = remember { DefaultPlayerSkin.getDefaultSkin() }
				PlayerModel(skin, Modifier.size(70.dp, 120.dp), yaw = -25f, draggable = true)
				PlayerModel(remember { DefaultPlayerSkin.get(java.util.UUID(0, 9)) }, Modifier.size(50.dp, 80.dp), yaw = 25f)
				Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
					PlayerHead(skin, Modifier.size(32.dp), Shape(6.dp))
					Image(remember { ImageSource(Identifier.withDefaultNamespace("textures/item/diamond_sword.png"), pixelated = true) }, Modifier.size(32.dp))
					Image(remember { ImageSource(Identifier.withDefaultNamespace("textures/gui/title/background/panorama_1.png")) }, Modifier.size(32.dp), Shape.Circle)
				}
			}
		}
	}
}
