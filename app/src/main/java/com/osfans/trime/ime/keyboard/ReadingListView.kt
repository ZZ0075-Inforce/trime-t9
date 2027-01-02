/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.osfans.trime.R
import com.osfans.trime.data.theme.ColorManager
import com.osfans.trime.data.theme.Theme
import splitties.dimensions.dp

/**
 * The ways to read the syllable at hand, in place of a column of keys while typing.
 * It scrolls; with few readings the keys it covers fill the room that is left.
 */
@SuppressLint("ViewConstructor")
class ReadingListView(
    context: Context,
    private val theme: Theme,
    private val keyboard: Keyboard,
    private val coveredKeys: List<Key>,
    private val cellHeight: Int,
    private val listener: KeyboardActionListener,
    private val onPick: (String) -> Unit,
) : ScrollView(context) {
    private var readings: List<String> = emptyList()

    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    init {
        id = R.id.reading_list
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        overScrollMode = OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = true
        isScrollbarFadingEnabled = false
        scrollBarSize = dp(2)
        isFocusable = false
        visibility = GONE
    }

    fun setReadings(new: List<String>) {
        if (new == readings) return
        readings = new
        render()
        scrollTo(0, 0)
    }

    fun render() {
        column.removeAllViews()
        if (readings.isEmpty()) return
        readings.forEach { reading ->
            addCell(reading) { onPick(reading) }
        }
        coveredKeys.take((VISIBLE_CELLS - readings.size).coerceAtLeast(0)).forEach { key ->
            addCell(key.getLabel()) { key.getAction(KeyBehavior.CLICK)?.let(listener::onAction) }
        }
    }

    private fun addCell(
        label: String,
        onClick: () -> Unit,
    ) {
        val normal = ColorManager.getColor("key_back_color")
        val pressed = ColorManager.getColor("hilited_key_back_color")
        val shape = GradientDrawable().apply {
            cornerRadius = dp(theme.style.roundCorner)
            setColor(normal)
        }
        val text = TextView(context).apply {
            text = label
            textSize = TEXT_SIZE
            typeface = theme.fonts.key
            gravity = Gravity.CENTER
            includeFontPadding = false
            isSingleLine = true
            background = shape
            setTextColor(ColorManager.getColor("key_text_color"))
        }
        val cell = GestureFrame(context).apply {
            setPadding(
                keyboard.horizontalGap / 2,
                keyboard.verticalGap / 2,
                keyboard.horizontalGap / 2,
                keyboard.verticalGap / 2,
            )
            addView(text, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            onPress = {
                shape.setColor(pressed)
                listener.onPress(0)
            }
            onRelease = { _, _ -> shape.setColor(normal) }
            onCancel = { shape.setColor(normal) }
            setOnClickListener { onClick() }
        }
        column.addView(cell, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, cellHeight))
    }

    companion object {
        /** How many fit without scrolling. */
        const val VISIBLE_CELLS = 5
        private const val TEXT_SIZE = 17f
    }
}
