// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose

import com.nexrism.meadowcompose.graphics.MaskAtlas
import com.nexrism.meadowcompose.minecraft.PlayerModelRenderer
import com.nexrism.meadowcompose.text.FontCache
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry
import net.fabricmc.fabric.api.resource.v1.ResourceLoader
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManagerReloadListener

/** Entry point. Only registers a renderer and a reload hook; nothing here is visible to the player. */
object MeadowCompose : ClientModInitializer {
	const val MOD_ID: String = "meadowcompose"

	override fun onInitializeClient() {
		PictureInPictureRendererRegistry.register { PlayerModelRenderer() }
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
			id("fonts"),
			ResourceManagerReloadListener {
				FontCache.reset()
				MaskAtlas.reset()
			},
		)
	}

	fun id(path: String): Identifier = Identifier.fromNamespaceAndPath(MOD_ID, path)
}
