// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.text

import androidx.compose.runtime.Immutable
import com.nexrism.meadowcompose.MeadowCompose
import net.minecraft.resources.Identifier
import kotlin.math.abs

@Immutable
@JvmInline
value class FontWeight(val value: Int) {
	companion object {
		val Light = FontWeight(300)
		val Normal = FontWeight(400)
		val Medium = FontWeight(500)
		val SemiBold = FontWeight(600)
		val Bold = FontWeight(700)
	}
}

/**
 * A set of TrueType files, one per weight. Create one to use your own font:
 *
 * ```
 * // assets/mymod/font/inter/regular.ttf and bold.ttf
 * val Inter = FontFamily(
 *     FontWeight.Normal to Identifier.fromNamespaceAndPath("mymod", "inter/regular.ttf"),
 *     FontWeight.Bold to Identifier.fromNamespaceAndPath("mymod", "inter/bold.ttf"),
 * )
 * ```
 *
 * Locations are relative to `assets/<namespace>/font/`, like in vanilla font files. If a weight is missing the nearest
 * one is used. Characters missing from the font come from [fallback], and finally from Minecraft's own font.
 */
@Immutable
class FontFamily(vararg faces: Pair<FontWeight, Identifier>, val fallback: FontFamily? = null) {
	private val faces: Map<Int, Identifier> = faces.associate { it.first.value to it.second }

	init {
		require(faces.isNotEmpty()) { "A font family needs at least one face" }
	}

	internal fun face(weight: FontWeight): Identifier = faces.minBy { abs(it.key - weight.value) }.value

	companion object {
		/** The default font, licensed under the SIL Open Font License. It covers Latin and Devanagari. */
		val Poppins = FontFamily(
			FontWeight.Normal to MeadowCompose.id("poppins/regular.ttf"),
			FontWeight.Medium to MeadowCompose.id("poppins/medium.ttf"),
			FontWeight.SemiBold to MeadowCompose.id("poppins/semibold.ttf"),
			FontWeight.Bold to MeadowCompose.id("poppins/bold.ttf"),
		)
	}
}
