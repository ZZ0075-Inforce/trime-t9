/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.keyboard

import com.osfans.trime.core.RimeApi
import com.osfans.trime.core.RimeKeyMapping
import com.osfans.trime.ime.core.TrimeInputMethodService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Deletes backwards step by step while a finger slides, first what is being composed
 * and then the text before it, and puts it back as the finger returns.
 */
class SlideDelete(private val service: TrimeInputMethodService) {
    private sealed interface Piece {
        /** The input of the engine as it was before the step. */
        class Input(val value: String) : Piece

        class Text(val value: String) : Piece
    }

    // only touched by the jobs below, which run one after another
    private val deleted = ArrayDeque<Piece>()

    fun delete(steps: Int) {
        service.postRimeJob {
            repeat(steps) { deleteOne()?.let(deleted::addLast) }
        }
    }

    fun restore(steps: Int) {
        service.postRimeJob {
            repeat(steps) {
                when (val piece = deleted.removeLastOrNull()) {
                    is Piece.Input -> setRawInput(piece.value)
                    is Piece.Text -> withContext(Dispatchers.Main) { service.putBack(piece.value) }
                    null -> return@repeat
                }
            }
        }
    }

    /** The finger is gone, what was deleted stays so. */
    fun finish() {
        service.postRimeJob { deleted.clear() }
    }

    private suspend fun RimeApi.deleteOne(): Piece? {
        val input = getRawInput()
        if (input.isNotEmpty()) {
            processKey(RimeKeyMapping.RimeKey_BackSpace)
            return Piece.Input(input)
        }
        val text = withContext(Dispatchers.Main) { service.deleteBackward() }
        return text?.takeIf { it.isNotEmpty() }?.let { Piece.Text(it) }
    }
}
