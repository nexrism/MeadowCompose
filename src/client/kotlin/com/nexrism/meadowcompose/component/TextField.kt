// SPDX-License-Identifier: LGPL-3.0-only

package com.nexrism.meadowcompose.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.cursor.CursorTypes
import com.nexrism.meadowcompose.animation.animateColor
import com.nexrism.meadowcompose.graphics.Canvas
import com.nexrism.meadowcompose.graphics.DrawScope
import com.nexrism.meadowcompose.icon.Icon
import com.nexrism.meadowcompose.icon.MeadowIcon
import com.nexrism.meadowcompose.input.FocusRequester
import com.nexrism.meadowcompose.input.rememberInteractionState
import com.nexrism.meadowcompose.layout.Alignment
import com.nexrism.meadowcompose.layout.Arrangement
import com.nexrism.meadowcompose.layout.Row
import com.nexrism.meadowcompose.modifier.FocusElement
import com.nexrism.meadowcompose.modifier.Modifier
import com.nexrism.meadowcompose.modifier.TextInput
import com.nexrism.meadowcompose.modifier.alpha
import com.nexrism.meadowcompose.modifier.background
import com.nexrism.meadowcompose.modifier.border
import com.nexrism.meadowcompose.modifier.cursor
import com.nexrism.meadowcompose.modifier.draggable
import com.nexrism.meadowcompose.modifier.fillMaxHeight
import com.nexrism.meadowcompose.modifier.height
import com.nexrism.meadowcompose.modifier.hoverable
import com.nexrism.meadowcompose.modifier.onKey
import com.nexrism.meadowcompose.modifier.padding
import com.nexrism.meadowcompose.modifier.sizeIn
import com.nexrism.meadowcompose.text.TextMeasurer
import com.nexrism.meadowcompose.text.TextStyle
import com.nexrism.meadowcompose.theme.MeadowTheme
import com.nexrism.meadowcompose.unit.Density
import com.nexrism.meadowcompose.unit.dp
import net.minecraft.client.Minecraft
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.PreeditEvent

/**
 * A single-line text field. It shows [value] and reports edits; the caller stores the new value.
 *
 * @param password shows dots instead of the text and disables copying
 * @param onSubmit called when Enter is pressed
 */
@Composable
fun TextField(
	value: String,
	onValueChange: (String) -> Unit,
	modifier: Modifier = Modifier,
	placeholder: String = "",
	icon: MeadowIcon? = null,
	enabled: Boolean = true,
	password: Boolean = false,
	maxLength: Int = Int.MAX_VALUE,
	focusRequester: FocusRequester? = null,
	onSubmit: () -> Unit = {},
) {
	val theme = MeadowTheme.current
	val colors = theme.colors
	val state = rememberInteractionState()
	val editor = remember { Editor() }
	editor.update(value, onValueChange, onSubmit, maxLength, password)
	val border = animateColor(if (state.focused) colors.accent else if (state.hovered) colors.borderHovered else colors.border, 120)
	val style = theme.typography.body
	Row(
		Modifier.sizeIn(minWidth = 80.dp).then(modifier).height(theme.dimensions.controlHeight).alpha(if (enabled) 1f else colors.disabledAlpha)
			.background(colors.panel, theme.dimensions.shape).border(theme.dimensions.borderWidth, border.value, theme.dimensions.shape)
			.hoverable(state).cursor(if (enabled) CursorTypes.IBEAM else CursorTypes.NOT_ALLOWED)
			.then(FocusElement(enabled, state, focusRequester, text = editor))
			.draggable(enabled, onStart = { editor.pointer(it.x, false) }) { editor.pointer(it.x, true) }
			.onKey(editor::key)
			.padding(horizontal = 9.dp),
		Arrangement.spacedBy(theme.dimensions.iconGap), Alignment.CenterVertically,
	) {
		if (icon != null) Icon(icon, tint = colors.textMuted)
		Canvas(Modifier.weight(1f).fillMaxHeight()) {
			// The pointer handler above measures from the field's edge, so tell the editor where the text starts.
			editor.textLeft = (9.dp + if (icon != null) 12.dp + theme.dimensions.iconGap else 0.dp).toPx()
			with(editor) { draw(style, theme, placeholder, state.focused) }
		}
	}
}

/** Cursor, selection and key handling. Positions are string indices that never split a surrogate pair. */
private class Editor : TextInput {
	private var value = ""
	private var onChange: (String) -> Unit = {}
	private var onSubmit: () -> Unit = {}
	private var maxLength = Int.MAX_VALUE
	private var password = false
	private var cursor by mutableIntStateOf(0)
	private var anchor by mutableIntStateOf(0)
	private var preedit by mutableStateOf<PreeditEvent?>(null)
	private var scroll = 0f
	private var lastEdit = 0L
	private var density: Density? = null
	private var style = TextStyle()
	var textLeft = 0f

	private val from get() = minOf(cursor, anchor)
	private val to get() = maxOf(cursor, anchor)

	fun update(value: String, onChange: (String) -> Unit, onSubmit: () -> Unit, maxLength: Int, password: Boolean) {
		this.value = value
		this.onChange = onChange
		this.onSubmit = onSubmit
		this.maxLength = maxLength
		this.password = password
		if (cursor > value.length) cursor = value.length
		if (anchor > value.length) anchor = value.length
	}

	/** One dot per UTF-16 unit keeps indices the same in both forms. */
	private fun shown() = if (password) "\u2022".repeat(value.length) else value

	private fun move(to: Int, select: Boolean) {
		cursor = to.coerceIn(0, value.length)
		if (!select) anchor = cursor
		lastEdit = System.currentTimeMillis()
	}

	private fun replace(start: Int, end: Int, text: String) {
		var insert = text
		val room = maxLength - (value.length - (end - start))
		if (insert.length > room) {
			insert = insert.take(room.coerceAtLeast(0))
			if (insert.isNotEmpty() && insert.last().isHighSurrogate()) insert = insert.dropLast(1)
		}
		if (insert.isEmpty() && start == end) return
		val next = value.replaceRange(start, end, insert)
		// Kept locally so that several key presses within one frame build on each other.
		value = next
		move(start + insert.length, false)
		onChange(next)
	}

	override fun type(text: String): Boolean {
		val clean = text.filter { it >= ' ' && it != '\u007F' }
		if (clean.isNotEmpty()) replace(from, to, clean)
		return true
	}

	override fun preedit(event: PreeditEvent?) {
		preedit = event
	}

	private fun previous(index: Int) = if (index <= 0) 0 else value.offsetByCodePoints(index, -1)
	private fun next(index: Int) = if (index >= value.length) value.length else value.offsetByCodePoints(index, 1)

	private fun previousWord(index: Int): Int {
		var i = index
		while (i > 0 && value[i - 1] == ' ') i--
		while (i > 0 && value[i - 1] != ' ') i--
		return i
	}

	private fun nextWord(index: Int): Int {
		var i = index
		while (i < value.length && value[i] != ' ') i++
		while (i < value.length && value[i] == ' ') i++
		return i
	}

	fun key(event: KeyEvent): Boolean {
		if (preedit != null) return false
		val word = event.hasControlDownWithQuirk()
		val select = event.hasShiftDown()
		val clipboard = Minecraft.getInstance().keyboardHandler
		when {
			event.isSelectAll -> { anchor = 0; cursor = value.length }
			event.isCopy -> if (from != to && !password) clipboard.clipboard = value.substring(from, to)
			event.isCut -> if (from != to && !password) {
				clipboard.clipboard = value.substring(from, to)
				replace(from, to, "")
			}
			event.isPaste -> type(clipboard.clipboard.replace('\n', ' '))
			event.isLeft -> move(if (!select && from != to) from else if (word) previousWord(cursor) else previous(cursor), select)
			event.isRight -> move(if (!select && from != to) to else if (word) nextWord(cursor) else next(cursor), select)
			else -> when (event.input()) {
				InputConstants.KEY_HOME -> move(0, select)
				InputConstants.KEY_END -> move(value.length, select)
				InputConstants.KEY_BACKSPACE -> if (from != to) replace(from, to, "") else replace(if (word) previousWord(cursor) else previous(cursor), cursor, "")
				InputConstants.KEY_DELETE -> if (from != to) replace(from, to, "") else replace(cursor, if (word) nextWord(cursor) else next(cursor), "")
				InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> onSubmit()
				else -> return false
			}
		}
		return true
	}

	fun pointer(x: Float, select: Boolean) {
		val density = density ?: return
		val text = with(TextMeasurer) { density.measure(shown(), style, wrap = false) }
		var index = text.indexAt(x - textLeft + scroll)
		if (index in 1 until value.length && value[index].isLowSurrogate()) index--
		move(index, select)
	}

	fun DrawScope.draw(textStyle: TextStyle, theme: MeadowTheme, placeholder: String, focused: Boolean) {
		density = this
		style = textStyle
		val composing = preedit?.takeIf { focused }
		val base = shown()
		val display = if (composing == null) base else base.replaceRange(from, to, composing.fullText)
		val caretIndex = if (composing == null) cursor else from + composing.caretPosition
		val text = with(TextMeasurer) { measure(display, textStyle, wrap = false) }
		val top = ((height - text.height) / 2).toInt().toFloat()
		val line = 1.dp.toLinePx().toFloat()
		val caret = text.caretX(caretIndex)
		scroll = if (focused) scroll.coerceIn((caret + line - width).coerceAtLeast(0f), caret.coerceAtLeast(0f)) else 0f
		scroll = scroll.coerceAtMost((text.width + line - width).coerceAtLeast(0f)).toInt().toFloat()
		withClip {
			if (display.isEmpty() && placeholder.isNotEmpty()) {
				drawText(with(TextMeasurer) { measure(placeholder, textStyle, wrap = false) }, theme.colors.textMuted, 0f, top)
			}
			if (focused && composing == null && from != to) {
				val start = text.caretX(from) - scroll
				drawRect(theme.colors.accent.withAlpha(0.45f), start, top, text.caretX(to) - scroll - start, text.height.toFloat())
			}
			drawText(text, theme.colors.text, -scroll, top)
			if (composing != null) {
				val start = text.caretX(from) - scroll
				drawRect(theme.colors.text, start, top + text.height - line, text.caretX(from + composing.fullText.length) - scroll - start, line)
			}
			if (focused && (System.currentTimeMillis() - lastEdit) % 1000 < 500) {
				drawRect(theme.colors.text, (caret - scroll).toInt().toFloat(), top + text.height * 0.12f, line, text.height * 0.76f)
			}
		}
		if (focused) {
			// Tells the system where to put its input method window.
			val gui = renderer.guiScale
			val x = ((originX + caret - scroll) / gui).toInt()
			Minecraft.getInstance().textInputManager()
				.setTextInputArea(x, ((originY + top) / gui).toInt(), x + 1, ((originY + top + text.height) / gui).toInt())
		}
	}
}
