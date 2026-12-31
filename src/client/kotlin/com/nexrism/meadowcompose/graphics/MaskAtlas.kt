// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.graphics

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTexture
import org.lwjgl.system.MemoryUtil
import java.lang.ref.WeakReference

/**
 * One texture that holds the coverage of every glyph and icon in use, each drawn at its exact pixel size.
 * When it fills up it is emptied at the start of the next frame and refilled on demand.
 */
internal object MaskAtlas {
	const val SIZE = 2048

	class Region(val x: Int, val y: Int, val width: Int, val height: Int)
	private class Shelf(val y: Int, val height: Int, var x: Int)

	private var gpuTexture: GpuTexture? = null
	private var ref: TextureRef? = null
	private val shelves = ArrayList<Shelf>()
	private var bottom = 0
	private var full = false
	private var currentFrame: WeakReference<Any>? = null
	private val masks = HashMap<Any, Region?>()

	/** Changes whenever old regions become invalid. */
	var generation = 0
		private set

	val texture: TextureRef
		get() = ref ?: create()

	private fun create(): TextureRef {
		val device = RenderSystem.getDevice()
		val usage = GpuTexture.USAGE_COPY_DST or GpuTexture.USAGE_TEXTURE_BINDING
		val created = device.createTexture("MeadowCompose atlas", usage, GpuFormat.R8_UNORM, SIZE, SIZE, 1, 1)
		gpuTexture = created
		clearPixels(created)
		return TextureRef(device.createTextureView(created), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)).also { ref = it }
	}

	private fun clearPixels(texture: GpuTexture) {
		val zeros = MemoryUtil.memCalloc(SIZE * SIZE)
		try {
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, zeros, 0, 0, 0, 0, SIZE, SIZE)
		} finally {
			MemoryUtil.memFree(zeros)
		}
	}

	/**
	 * Called for everything that draws. Several things can draw in one frame, and quads already queued still need their
	 * regions, so the atlas is only emptied when [frame], which Minecraft creates anew each frame, changes.
	 */
	fun beginFrame(frame: Any) {
		if (currentFrame?.get() === frame) return
		currentFrame = WeakReference(frame)
		if (full) reset()
	}

	fun reset() {
		full = false
		shelves.clear()
		masks.clear()
		bottom = 0
		generation++
		gpuTexture?.let(::clearPixels)
	}

	/** Reserves space and lets [upload] fill it. Returns null if there is no room until the next frame. */
	fun add(width: Int, height: Int, upload: (GpuTexture, Int, Int) -> Unit): Region? {
		val region = allocate(width, height) ?: return null
		texture
		upload(gpuTexture!!, region.x, region.y)
		return region
	}

	private fun allocate(width: Int, height: Int): Region? {
		// One empty pixel around each region keeps filtering from picking up its neighbors.
		val w = width + 1
		val h = height + 1
		if (w > SIZE || h > SIZE) return null
		val shelf = shelves.filter { it.height >= h && it.height <= h + h / 3 + 2 && it.x + w <= SIZE }.minByOrNull { it.height }
			?: if (bottom + h <= SIZE) Shelf(bottom, h, 0).also { shelves += it; bottom += h } else null
		if (shelf == null) {
			full = true
			return null
		}
		return Region(shelf.x, shelf.y, width, height).also { shelf.x += w }
	}

	/** Returns the cached mask for [key], drawing it with [rasterize] the first time. */
	fun mask(key: Any, width: Int, height: Int, rasterize: () -> ByteArray): Region? {
		masks[key]?.let { return it }
		if (width <= 0 || height <= 0) return null
		return add(width, height) { texture, x, y ->
			val pixels = rasterize()
			val buffer = MemoryUtil.memAlloc(pixels.size)
			try {
				buffer.put(pixels).flip()
				RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, buffer, 0, 0, x, y, width, height)
			} finally {
				MemoryUtil.memFree(buffer)
			}
		}?.also { masks[key] = it }
	}
}
