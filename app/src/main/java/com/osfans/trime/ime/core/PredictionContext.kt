/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.core

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * What the script of the schema is told about the editor, so that it can guess the
 * next word: `after:` and the words before the cursor, or `off`.
 */
object PredictionContext {
    const val PROPERTY = "t9_predict"
    const val OFF = "off"
    private const val AFTER = "after:"

    /** How much to read from the editor. */
    const val LENGTH = 32

    /** No guesses, and nothing remembered, where the text is none of the keyboard's business. */
    fun isAllowed(
        inputType: Int,
        imeOptions: Int,
    ): Boolean {
        if (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return false
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        if (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0) return false
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
            -> false

            else -> true
        }
    }

    /** The value of [PROPERTY] for the text before the cursor, which is null if the editor does not tell. */
    fun valueOf(before: CharSequence?): String {
        before ?: return OFF
        val words = before.takeLastWhile { it in '\u3400'..'\u9fff' }
        if (words.isEmpty() && before.isNotEmpty() && before.last().isLetterOrDigit()) return OFF
        return AFTER + words
    }
}
