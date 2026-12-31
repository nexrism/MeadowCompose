// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.image

import androidx.compose.runtime.Composable
import com.nexrism.meadowcompose.graphics.Canvas
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.clip

/** How an image fits a box with other proportions. */
enum class ImageFit { Stretch, Contain, Cover }

/** Shows a texture, cut to [shape]. The size comes from [modifier]. */
@Composable
fun Image(
	image: ImageSource,
	modifier: Modifier = Modifier,
	shape: Shape = Shape.Rectangle,
	fit: ImageFit = ImageFit.Cover,
	tint: Color = Color.White,
) = Canvas(modifier.clip(shape)) {
	if (fit == ImageFit.Stretch || width <= 0f || height <= 0f) return@Canvas drawImage(image, tint = tint)
	val ratio = image.aspectRatio()
	val wide = width / height > ratio
	val byWidth = if (fit == ImageFit.Cover) wide else !wide
	val w = if (byWidth) width else height * ratio
	val h = if (byWidth) width / ratio else height
	drawImage(image, (width - w) / 2, (height - h) / 2, w, h, tint)
}
