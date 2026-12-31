# MeadowCompose

A client-only UI library for Fabric mods on Minecraft 26.4.1. You describe a screen with `@Composable` functions; MeadowCompose lays it out and draws it through Minecraft's own GUI renderer.

It uses only the Compose **runtime** (state and recomposition). Layout, input, text and drawing are its own code. It has no mixins and makes no OpenGL calls.

Installed on its own it changes nothing: no screens, no keybinds, no replaced menus.

## Add it to your mod

Publish the library to your local Maven repository once (repeat this after changing it):

```
./gradlew publishToMavenLocal
```

In your mod's `build.gradle`:

```groovy
plugins {
	id 'net.fabricmc.fabric-loom' version "${loom_version}"
	id "org.jetbrains.kotlin.jvm" version "2.5.0"
	id "org.jetbrains.kotlin.plugin.compose" version "2.5.0" // required: compiles @Composable functions
}

repositories {
	mavenLocal()
	google() // the Compose runtime
}

dependencies {
	implementation "net.fabricmc:fabric-language-kotlin:1.14.4+kotlin.2.5.0"
	implementation "com.nexrism:meadowcompose:1.0.0"
	// Optional: puts MeadowCompose inside your jar, so players do not install it separately.
	// include "com.nexrism:meadowcompose:1.0.0"
}
```

In your `fabric.mod.json`:

```json
"depends": { "meadowcompose": ">=1.0.0" }
```

If your project uses `splitEnvironmentSourceSets()`, write your screens in `src/client`.

## A simple screen

```kotlin
class HelloScreen(parent: Screen? = null) : MeadowScreen(Component.literal("Hello"), parent) {
	override val background = ScreenBackground.panorama()

	@Composable
	override fun Content() {
		var clicks by remember { mutableIntStateOf(0) }

		Box(Modifier.fillMaxSize(), Alignment.Center) {
			Column(Modifier.width(200.dp), Arrangement.spacedBy(9.dp)) {
				Text("Clicked $clicks times", style = MeadowTheme.current.typography.title)
				Button("Click me", { clicks++ }, Modifier.fillMaxWidth(), MeadowIcons.Play)
				Button("Close", ::onClose, Modifier.fillMaxWidth(), MeadowIcons.Close)
			}
		}
	}
}
```

Open it on the render thread with `Minecraft.getInstance().gui.setScreen(HelloScreen())`, or from any thread with `MeadowScreen.open(HelloScreen())`.

State from `remember` lasts while the screen is open. Keep anything that must survive in your own class.

## Draw anywhere

You do not need a `MeadowScreen`. Anything that gives you a `GuiGraphicsExtractor` works: HUD elements, vanilla screens, widgets and your own `Screen` classes. Keys, menus and when to show them are up to your mod.

**Direct drawing** with `MeadowDraw`, for shapes, text, icons and images:

```kotlin
HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mymod", "card")) { graphics ->
	MeadowDraw.draw(graphics, x = 6.dp, y = 6.dp, width = 90.dp, height = 24.dp) {
		drawRect(Color(0xCC101820), shape = Shape(6.dp))
		drawIcon(MeadowIcons.Settings, 14.dp.toPx(), 6.dp.toPx(), 5.dp.toPx())
		drawText("Hello", TextStyle(), 24.dp.toPx(), 5.dp.toPx())
	}
}
```

**Composable content** with `MeadowUi`, for layout, state, animations and components:

```kotlin
val ui = MeadowUi {
	Box(Modifier.fillMaxSize().padding(6.dp), Alignment.TopEnd) { Text("Hello from the HUD") }
}

HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mymod", "hud")) { graphics -> ui.draw(graphics) }
```

Create a `MeadowUi` once and draw it every frame. Call `close()` when you no longer need it. To make it react to input, forward the events from your screen (`mouseClicked`, `mouseReleased`, `mouseScrolled`, `keyPressed`, `charTyped`, `preeditUpdated`) and return `capturesText` from `isInputCaptured`.

Both follow the pose and scissor set on `graphics`. To draw on a vanilla screen, use Fabric's `ScreenEvents.afterExtract(screen)`.

## Overview

| Package | What is in it |
| --- | --- |
| `screen` | `MeadowScreen`, `MeadowDraw`, `MeadowUi`, `ScreenBackground`, `UiScale`, `LocalWindowInfo` |
| `layout` | `Box`, `Row`, `Column`, `Spacer`, `Alignment`, `Arrangement`, `Layout` for custom layouts |
| `modifier` | size, padding, offset, background, border, shadow, clip, alpha, scale, rotate, scrolling, click, hover, drag, focus, keys |
| `graphics` | `Color`, `Brush` (gradients), `Shape` (corners), `Path`, `Canvas` |
| `text` | `Text`, `TextStyle`, `FontFamily`, `TextMeasurer` |
| `image`, `icon` | `Image`, `ImageSource`, `Icon`, `MeadowIcon`, `MeadowIcons` |
| `minecraft` | `PlayerModel`, `PlayerHead`, `playerSkin` |
| `animation` | `animateFloat`, `animateColor`, `animateDp`, `animateLoop`, `Animated` |
| `component` | `Button`, `IconButton`, `Card`, `Dropdown`, `DropdownMenu`, `Toggle`, `Slider`, `TextField`, `Tooltip`, `Popup`, `NotificationDot` |
| `theme` | `MeadowTheme` |

### Sizes

`1.dp` is one GUI pixel, so screens follow the player's GUI scale. A large layout may not fit at high scales. Override `uiScale` to shrink it when needed:

```kotlin
override val uiScale = UiScale.Fit(960, 540) // always leaves room for at least 960 x 540 dp
```

### Backgrounds

`ScreenBackground` has `Default` (vanilla), `None`, `panorama(dim, blur)`, `fill` and `image`. Build your own from the same parts:

```kotlin
override val background = ScreenBackground {
	it.panorama()
	it.blur()
	it.fill(Brush.vertical(Color(0x00000000), Color(0xCC000000)))
}
```

### Theme

```kotlin
override val theme = MeadowTheme(
	colors = MeadowColors(accent = Color(0xFF2ECC71)),
	dimensions = MeadowDimensions(cornerRadius = 6.dp),
)
```

To restyle one part of a screen, wrap it in `MeadowTheme(myTheme) { ... }`. Your own components can read `MeadowTheme.current` and use `Modifier.surface(...)`.

### Fonts

Poppins is the default. To use another font, put `.ttf` files in `assets/<your mod>/font/` and create a `FontFamily`:

```kotlin
val Inter = FontFamily(
	FontWeight.Normal to Identifier.fromNamespaceAndPath("mymod", "inter/regular.ttf"),
	FontWeight.Bold to Identifier.fromNamespaceAndPath("mymod", "inter/bold.ttf"),
)

override val theme = MeadowTheme(typography = MeadowTypography(font = Inter))
```

Poppins has no Cyrillic, Greek or CJK letters. Missing characters use the family's `fallback` font if it has one, and otherwise Minecraft's pixel font.

### Icons

```kotlin
val Pulse = MeadowIcon.lines("M4 12h4l3-8 4 16 3-8h2")                                        // SVG path data
val Star = MeadowIcon.svg(Identifier.fromNamespaceAndPath("mymod", "icons/star.svg"))         // a simple SVG file
MeadowIcons.register(Identifier.fromNamespaceAndPath("mymod", "pulse"), Pulse)                // optional: share by name
```

Load SVG files after resources are ready, for example inside `remember { }` in a screen.

### Player model

`PlayerModel` and `PlayerHead` take a vanilla `PlayerSkin`. For a texture of your own use `playerSkin(texture, slim)`. They work without a world.

## Limits

- Text is laid out left to right, one character at a time: no kerning, ligatures or right-to-left scripts. `Text(Component)` ignores the component's own colors and click events.
- `scale` and `rotate` change only the drawing. Clicks still use the original box.
- Only one rounded clip applies at a time: inside a rounded clip, a second rounded clip replaces the first one's corners.
- Drawing is 2D and covers the GUI. It cannot draw inside the 3D world.
- `MeadowUi` input ignores the pose, so move interactive content with its layout instead.
- The narrator reads a screen's title but not its individual controls.

## Development

| Command | What it does |
| --- | --- |
| `./gradlew build` | Builds the jar in `build/libs` |
| `./gradlew runClient` | Minecraft with only the library, which should look vanilla |
| `./gradlew runDemo` | Opens the demo screen |
| `./gradlew runDemoGameTest` | Clicks through the demo and saves screenshots in `build/run/demoGameTest/screenshots` |
| `./gradlew runEmbeddedGameTest` | Tests drawing on the HUD, a vanilla screen and an ordinary screen; screenshots go to `build/run/embeddedGameTest-OPENGL/screenshots` |

The demo lives in `src/testmod` and is never part of the released jar.

## License

MeadowCompose is licensed under the [GNU LGPL 3.0](LICENSE), which adds permissions to the [GNU GPL 3.0](LICENSE.GPL).

Poppins is licensed under the [SIL Open Font License](src/client/resources/assets/meadowcompose/font/poppins/ofl.txt), which is included in the jar.
