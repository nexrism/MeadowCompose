// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.minecraft

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import com.mojang.renderpearl.api.textures.FilterMode
import com.nexrism.meadowcompose.graphics.Canvas
import com.nexrism.meadowcompose.graphics.Color
import com.nexrism.meadowcompose.graphics.QuadBatch
import com.nexrism.meadowcompose.graphics.QuadMode
import com.nexrism.meadowcompose.graphics.Shape
import com.nexrism.meadowcompose.graphics.TextureRef
import com.nexrism.meadowcompose.image.ImageSource
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.aspectRatio
import com.nexrism.meadowcompose.modifier.clip
import com.nexrism.meadowcompose.modifier.draggable
import com.nexrism.meadowcompose.screen.LocalUiHost
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer
import net.minecraft.client.model.Model
import net.minecraft.client.model.geom.ModelLayers
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.renderer.state.gui.GuiRenderState
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.core.ClientAsset
import net.minecraft.resources.Identifier
import net.minecraft.util.Unit as McUnit
import net.minecraft.world.entity.player.PlayerModelType
import net.minecraft.world.entity.player.PlayerSkin
import kotlin.math.atan
import kotlin.math.ceil

/** A skin from any loaded texture, for example `mymod:textures/skins/hero.png`. */
fun playerSkin(texture: Identifier, slim: Boolean = false): PlayerSkin =
	PlayerSkin.insecure(ClientAsset.ResourceTexture(texture, texture), null, null, if (slim) PlayerModelType.SLIM else PlayerModelType.WIDE)

/** The front of a player's head with its hat layer. */
@Composable
fun PlayerHead(skin: PlayerSkin, modifier: Modifier = Modifier, shape: Shape = Shape.Rectangle, hat: Boolean = true) {
	val face = remember(skin) { ImageSource(skin.body.texturePath(), pixelated = true) }
	Canvas(modifier.aspectRatio(1f).clip(shape)) {
		drawImage(face.region(8, 8, 8, 8, 64, 64))
		if (hat) drawImage(face.region(40, 8, 8, 8, 64, 64))
	}
}

/**
 * A 3D player wearing [skin]. It needs no world. The size comes from [modifier].
 *
 * @param yaw degrees to turn the model; 0 faces the viewer
 * @param zoom 1 fits the whole body, larger values keep the head in view and cut off the legs
 * @param fadeBottom the part of the height, from 0 to 1, that fades out at the bottom
 * @param draggable lets the player turn the model with the mouse
 * @param followPointer turns the model a little toward the mouse
 */
@Composable
fun PlayerModel(
	skin: PlayerSkin,
	modifier: Modifier = Modifier,
	yaw: Float = 0f,
	pitch: Float = 0f,
	zoom: Float = 1f,
	fadeBottom: Float = 0f,
	draggable: Boolean = false,
	followPointer: Boolean = false,
) {
	val host = LocalUiHost.current
	val slim = skin.model == PlayerModelType.SLIM
	val model = remember(slim) {
		Model.Simple(Minecraft.getInstance().entityModels.bakeLayer(if (slim) ModelLayers.PLAYER_SLIM else ModelLayers.PLAYER), RenderTypes::entityTranslucent)
	}
	var turned by remember { mutableFloatStateOf(0f) }
	val input = if (draggable) Modifier.draggable { turned += it.deltaX / host.pxPerDp * 1.5f } else Modifier
	Canvas(modifier.then(input)) {
		if (width < 1f || height < 1f) return@Canvas
		var modelYaw = yaw + turned
		var modelPitch = pitch
		if (followPointer && host.pointerX >= 0f) {
			modelYaw += atan((host.pointerX - originX - width / 2) / (height * 1.5f)) * 40f
			modelPitch -= atan((host.pointerY - originY - height / 4) / (height * 1.5f)) * 20f
		}
		val scale = renderer.guiScale
		// Rendered at twice the size and averaged down, which smooths the model's edges.
		val guiWidth = ceil(width * SUPERSAMPLING / scale).toInt()
		val guiHeight = ceil(height * SUPERSAMPLING / scale).toInt()
		val drawnWidth = guiWidth * scale / SUPERSAMPLING
		val drawnHeight = guiHeight * scale / SUPERSAMPLING
		val quads = renderer.record {
			withClip {
				val x = originX + (width - drawnWidth) / 2
				val top = originY + height - drawnHeight
				val fadeStart = originY + height * (1f - fadeBottom.coerceIn(0f, 1f))
				fun part(y0: Float, y1: Float, from: Color, to: Color) = renderer.quad(
					QuadMode.ImagePremultiplied, x, y0, x + drawnWidth, y1,
					0f, 1f - (y0 - top) / drawnHeight, 1f, 1f - (y1 - top) / drawnHeight, from, from, to, to,
				)
				part(top, fadeStart, Color.White, Color.White)
				part(fadeStart, originY + height, Color.White, Color.White.withAlpha(if (fadeBottom > 0f) 0f else 1f))
			}
		}
		val pixelsPerBlock = zoom * FIT * height / MODEL_HEIGHT * SUPERSAMPLING
		renderer.pictureInPicture(
			PlayerModelState(
				model, skin.body.texturePath(), modelPitch.coerceIn(-50f, 50f), modelYaw,
				(zoom - 1f).coerceAtLeast(0f) * FIT * height * SUPERSAMPLING / pixelsPerBlock,
				guiWidth, guiHeight, pixelsPerBlock / scale, renderer.window, quads,
			),
		)
	}
}

private const val SUPERSAMPLING = 2f

/** Model height in blocks, and the part of the box it fills. The rest is headroom for the hat layer and tilting. */
private const val MODEL_HEIGHT = 2.125f
private const val FIT = 0.9f

internal class PlayerModelState(
	val model: Model.Simple,
	val texture: Identifier,
	val pitch: Float,
	val yaw: Float,
	/** How far the feet are below the bottom edge, in blocks. */
	val sunk: Float,
	private val guiWidth: Int,
	private val guiHeight: Int,
	private val scale: Float,
	private val window: ScreenRectangle,
	val quads: QuadBatch,
) : PictureInPictureRenderState {
	override fun x0() = 0
	override fun y0() = 0
	override fun x1() = guiWidth
	override fun y1() = guiHeight
	override fun scale() = scale
	override fun scissorArea(): ScreenRectangle? = null
	override fun bounds(): ScreenRectangle = window
}

internal class PlayerModelRenderer : PictureInPictureRenderer<PlayerModelState>() {
	override fun getRenderStateClass(): Class<PlayerModelState> = PlayerModelState::class.java
	override fun getTextureLabel(): String = "meadowcompose player model"

	override fun renderToTexture(state: PlayerModelState, pose: PoseStack, collector: SubmitNodeCollector) {
		val minecraft = Minecraft.getInstance()
		minecraft.gameRenderer.lighting().setupFor(Lighting.Entry.PLAYER_SKIN)
		val scale = state.scale() * minecraft.gameRenderer.gameRenderState().windowRenderState.guiScale
		RenderSystem.getModelViewStack().rotateAround(Axis.XP.rotationDegrees(state.pitch), 0f, scale * (MODEL_HEIGHT / 2 - state.sunk), 0f)
		pose.translate(0f, state.sunk, 0f)
		pose.rotateDegrees(Axis.YP, -state.yaw)
		pose.translate(0f, -1.6010001f, 0f)
		collector.submitModel(state.model, McUnit.INSTANCE, pose, state.texture, 0xF000F0, OverlayTexture.NO_OVERLAY, 0)
	}

	override fun blitTexture(state: PlayerModelState, target: GuiRenderState) {
		// The texture is private to the base class, so let it blit into a throwaway state and take it from there.
		val blit = GuiRenderState()
		super.blitTexture(state, blit)
		blit.forEachElement({ element ->
			val view = element.textureSetup().texure0() ?: return@forEachElement
			state.quads.image = TextureRef(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
			target.addGlyphToCurrentLayer(state.quads)
		}, GuiRenderState.TraverseRange.ALL)
	}
}
