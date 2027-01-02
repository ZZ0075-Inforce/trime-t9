/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.util

import java.text.BreakIterator

/** The last character as a reader sees it: an emoji of several code points stays in one piece. */
fun CharSequence.takeLastCharacter(): String {
    if (isEmpty()) return ""
    val text = toString()
    val start = BreakIterator.getCharacterInstance().run {
        setText(text)
        last()
        previous()
    }
    return text.substring(if (start == BreakIterator.DONE) 0 else start)
}
