/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.core

/** Takes what is typed in place of the app, while a field of the keyboard itself is being filled in. */
interface TextSink {
    fun commitText(text: String)

    fun setComposingText(text: String)

    /** Returns what was deleted. */
    fun deleteBackward(): String

    fun enter()
}
