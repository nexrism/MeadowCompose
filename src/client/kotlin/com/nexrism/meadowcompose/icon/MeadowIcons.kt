// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.icon

import com.nexrism.meadowcompose.MeadowCompose
import net.minecraft.resources.Identifier

/**
 * Built-in icons, plus a registry so mods can share theirs by name. You can also pass any [MeadowIcon] straight to
 * [Icon] without registering it. Icons are drawn on a 24 x 24 grid.
 */
object MeadowIcons {
	private val registry = LinkedHashMap<Identifier, MeadowIcon>()

	/** Registers or replaces an icon and returns it. */
	fun register(id: Identifier, icon: MeadowIcon): MeadowIcon = icon.also { registry[id] = it }
	operator fun get(id: Identifier): MeadowIcon? = registry[id]
	val ids: Set<Identifier> get() = registry.keys

	private fun lines(name: String, vararg paths: String) = register(MeadowCompose.id(name), MeadowIcon.lines(*paths))

	val User = lines("user", "M8 7.5a4 4 0 1 0 8 0a4 4 0 1 0-8 0", "M5 20.5v-1.5a4 4 0 0 1 4-4h6a4 4 0 0 1 4 4v1.5")
	val Users = lines(
		"users", "M5 7.5a4 4 0 1 0 8 0a4 4 0 1 0-8 0", "M2 20.5v-1.5a4 4 0 0 1 4-4h6a4 4 0 0 1 4 4v1.5",
		"M16 3.7a4 4 0 0 1 0 7.6", "M22 20.5v-1.5a4 4 0 0 0-3-3.8",
	)
	val Globe = lines(
		"globe", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M3.6 9h16.8", "M3.6 15h16.8",
		"M12 3c-5 5.2-5 12.8 0 18", "M12 3c5 5.2 5 12.8 0 18",
	)
	val Settings = lines(
		"settings", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
		"M10.2 3h3.6l.6 2.7 2 1.1 2.6-.9 1.8 3.2-2 1.8v2.2l2 1.8-1.8 3.2-2.6-.9-2 1.1-.6 2.7h-3.6l-.6-2.7-2-1.1-2.6.9-1.8-3.2 2-1.8v-2.2l-2-1.8 1.8-3.2 2.6.9 2-1.1z",
	)
	val Sliders = lines(
		"sliders", "M14 7.5a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M3 7.5h11", "M20 7.5h1",
		"M4 16.5a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M3 16.5h1", "M10 16.5h11",
	)
	val ChevronDown = lines("chevron_down", "M6 9l6 6 6-6")
	val ChevronUp = lines("chevron_up", "M6 15l6-6 6 6")
	val ChevronLeft = lines("chevron_left", "M15 6l-6 6 6 6")
	val ChevronRight = lines("chevron_right", "M9 6l6 6-6 6")
	val ArrowLeft = lines("arrow_left", "M20 12H4", "M10 6l-6 6 6 6")
	val ArrowRight = lines("arrow_right", "M4 12h16", "M14 6l6 6-6 6")
	val Enter = lines("enter", "M5.3 6.2a9 9 0 1 1 0 11.6", "M2.5 12h12", "M11 8.5l3.5 3.5-3.5 3.5")
	val Close = lines("close", "M6 6l12 12", "M18 6L6 18")
	val Check = lines("check", "M5 12.5l4.5 4.5L19 7.5")
	val Plus = lines("plus", "M12 5v14", "M5 12h14")
	val Minus = lines("minus", "M5 12h14")
	val Search = lines("search", "M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0", "M15.2 15.2L20 20")
	val Bell = lines("bell", "M6 16.5v-6a6 6 0 0 1 12 0v6l1.5 1.5h-15z", "M10 20.5a2.2 2.2 0 0 0 4 0")
	val Moon = lines("moon", "M20.5 14.2A8.8 8.8 0 1 1 9.8 3.5a7 7 0 0 0 10.7 10.7z", "M17 3v4", "M15 5h4")
	val Sun = lines(
		"sun", "M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0", "M12 2.5v2", "M12 19.5v2", "M2.5 12h2", "M19.5 12h2",
		"M5.3 5.3l1.4 1.4", "M17.3 17.3l1.4 1.4", "M18.7 5.3l-1.4 1.4", "M6.7 17.3l-1.4 1.4",
	)
	val Maximize = lines("maximize", "M4 8.5V6a2 2 0 0 1 2-2h2.5", "M15.5 4H18a2 2 0 0 1 2 2v2.5", "M20 15.5V18a2 2 0 0 1-2 2h-2.5", "M8.5 20H6a2 2 0 0 1-2-2v-2.5")
	val Box = lines("box", "M12 3l8 4.5v9L12 21l-8-4.5v-9z", "M12 12l8-4.5", "M12 12v9", "M12 12L4 7.5")
	val Chat = lines("chat", "M4.5 19.5l1.2-4a7.5 7.5 0 1 1 3.1 2.9z", "M9.5 10.5h6", "M9.5 13.5h3.5")
	val Gem = lines("gem", "M7 4.5h10l4 5L12 20 3 9.5z", "M3 9.5h18", "M12 20L8.2 9.5 12 4.5l3.8 5z")
	val Home = lines("home", "M4 11l8-7 8 7", "M6 9.5V20h12V9.5", "M10 20v-6h4v6")
	val Folder = lines("folder", "M3.5 18V6.5a1.5 1.5 0 0 1 1.5-1.5h4l2.5 3H19a1.5 1.5 0 0 1 1.5 1.5V18a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 18z")
	val Heart = lines("heart", "M12 20C6 15.8 3 12.6 3 9a4.7 4.7 0 0 1 9-2 4.7 4.7 0 0 1 9 2c0 3.6-3 6.8-9 11z")
	val Star = lines("star", "M12 3.5l2.6 5.5 6 .8-4.4 4.2 1.1 6L12 17.1 6.7 20l1.1-6L3.4 9.8l6-.8z")
	val Info = lines("info", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M12 11v5.5", "M12 7.7v.1")
	val Warning = lines("warning", "M12 4L2.8 19.5h18.4z", "M12 10v4.5", "M12 17v.1")
	val Trash = lines("trash", "M4 7h16", "M9 7V4h6v3", "M6 7l1 13h10l1-13", "M10 11v5", "M14 11v5")
	val Edit = lines("edit", "M4 20l1-4.5L16 4.5l3.5 3.5L8.5 19z", "M13.5 7l3.5 3.5")
	val Refresh = lines("refresh", "M20 11a8 8 0 0 0-14.7-3.5L4 9.5", "M4 4.5v5h5", "M4 13a8 8 0 0 0 14.7 3.5l1.3-2", "M20 19.5v-5h-5")
	val Lock = lines("lock", "M5.5 11h13v9h-13z", "M8 11V8a4 4 0 0 1 8 0v3")
	val Eye = lines("eye", "M2.5 12c5-8.5 14-8.5 19 0c-5 8.5-14 8.5-19 0z", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
	val Play = register(MeadowCompose.id("play"), MeadowIcon.filled("M7 4.5l12.5 7.5L7 19.5z"))
	val More = lines("more", "M5 12v.1", "M12 12v.1", "M19 12v.1")
}
