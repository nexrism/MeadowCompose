// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.testmod

import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.minecraft.client.gui.screens.TitleScreen

/** Opens the demo once the title screen appears, but only in the `runDemo` task. */
object DemoMod : ClientModInitializer {
	private var opened = false

	override fun onInitializeClient() {
		if (System.getProperty("meadowcompose.test") == "embedded") EmbeddedDemo.register()
		if (System.getProperty("meadowcompose.demo") == null) return
		ScreenEvents.AFTER_INIT.register { client, screen, _, _ ->
			if (!opened && screen is TitleScreen) {
				opened = true
				client.execute { client.gui.setScreen(DemoMenuScreen()) }
			}
		}
	}
}
