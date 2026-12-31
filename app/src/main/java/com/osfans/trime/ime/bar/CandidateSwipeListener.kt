/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.bar

import android.view.MotionEvent
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Reports a vertical swipe that starts on a candidate list, once per touch.
 * Taps, long presses and horizontal moves still reach the candidates.
 */
class CandidateSwipeListener(
    private val travel: Int,
    private val onSwipe: (down: Boolean) -> Unit,
) : RecyclerView.SimpleOnItemTouchListener() {
    private var startX = 0f
    private var startY = 0f

    override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.x
                startY = e.y
            }

            MotionEvent.ACTION_MOVE -> {
                val dy = e.y - startY
                if (abs(dy) >= travel && abs(dy) > abs(e.x - startX)) {
                    onSwipe(dy > 0)
                    // Taking over cancels the press on the candidate below the finger.
                    return true
                }
            }
        }
        return false
    }
}
