// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.text.FontFamily
import com.nexrism.meadowcompose.text.FontWeight
import com.nexrism.meadowcompose.text.LocalContentColor
import com.nexrism.meadowcompose.text.LocalTextStyle
import com.nexrism.meadowcompose.text.TextStyle
import com.nexrism.meadowcompose.unit.Dp
import com.nexrism.meadowcompose.unit.dp

@Immutable
data class MeadowColors(
	/** Buttons, dropdowns and other raised controls. */
	val panel: Color = Color(0xE61A2229),
	val panelHovered: Color = Color(0xF0242E37),
	val panelPressed: Color = Color(0xF0151C22),
	/** Cards: larger areas that let more of the background through. */
	val card: Color = Color(0x991A2229),
	val cardHovered: Color = Color(0xCC242E37),
	/** Menus and tooltips, which cover other content. */
	val popup: Color = Color(0xFF171E25),
	val border: Color = Color(0xFF2E3840),
	val borderHovered: Color = Color(0xFF46535E),
	val text: Color = Color(0xFFDDE1F0),
	val textMuted: Color = Color(0xFF7F878F),
	val accent: Color = Color(0xFF3D5BFF),
	val onAccent: Color = Color(0xFFFFFFFF),
	/** The empty part of sliders and switched-off toggles. */
	val track: Color = Color(0xFF36414B),
	val focusRing: Color = Color(0xFF8FA2FF),
	val shadow: Color = Color(0x80000000),
	val disabledAlpha: Float = 0.45f,
)

@Immutable
data class MeadowDimensions(
	val cornerRadius: Dp = 3.dp,
	val borderWidth: Dp = 1.dp,
	val controlHeight: Dp = 29.dp,
	val controlPadding: Dp = 12.dp,
	/** Gap between an icon and its label. */
	val iconGap: Dp = 6.dp,
	/** Default gap between controls. */
	val spacing: Dp = 9.dp,
	val iconSize: Dp = 12.dp,
) {
	val shape: Shape get() = Shape(cornerRadius)
}

@Immutable
data class MeadowTypography(
	val font: FontFamily = FontFamily.Poppins,
	val title: TextStyle = TextStyle(font, 18.dp, FontWeight.SemiBold),
	val label: TextStyle = TextStyle(font, 10.5.dp, FontWeight.Medium),
	val body: TextStyle = TextStyle(font, 10.dp),
	val caption: TextStyle = TextStyle(font, 8.5.dp),
)

/** Every color, size and font the components use. Copy [Default] and change what you need. */
@Immutable
data class MeadowTheme(
	val colors: MeadowColors = MeadowColors(),
	val dimensions: MeadowDimensions = MeadowDimensions(),
	val typography: MeadowTypography = MeadowTypography(),
) {
	companion object {
		/** Dark translucent blue-gray panels with thin, lighter borders. */
		val Default = MeadowTheme()

		/** The theme at this point of the UI. */
		val current: MeadowTheme @Composable get() = LocalMeadowTheme.current
	}
}

val LocalMeadowTheme = staticCompositionLocalOf { MeadowTheme.Default }

/** Uses [theme] for everything in [content]. Can be nested to restyle one part of a screen. */
@Composable
fun MeadowTheme(theme: MeadowTheme, content: @Composable () -> Unit) = CompositionLocalProvider(
	LocalMeadowTheme provides theme,
	LocalTextStyle provides theme.typography.body,
	LocalContentColor provides theme.colors.text,
	content = content,
)
