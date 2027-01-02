/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.bar.ui

import android.content.Context
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.osfans.trime.core.CandidateProto
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.candidates.CandidateItemUi
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent

/** The words that may come next, between the buttons at both ends of the bar. */
class PredictionUi(
    override val ctx: Context,
    private val scope: ThemeScope,
) : Ui {
    /** Called with the position of the word that was tapped. */
    var onPick: ((Int) -> Unit)? = null

    private var words: List<String> = emptyList()

    private val row = view(::LinearLayout) {
        orientation = LinearLayout.HORIZONTAL
    }

    override val root = view(::HorizontalScrollView) {
        isHorizontalScrollBarEnabled = false
        isFocusable = false
        isFocusableInTouchMode = false
        overScrollMode = HorizontalScrollView.OVER_SCROLL_NEVER
        isFillViewport = true
        add(row, lParams(wrapContent, matchParent))
    }

    fun setWords(words: List<String>) {
        if (words == this.words) return
        this.words = words
        render()
        root.scrollTo(0, 0)
    }

    private fun render() {
        row.removeAllViews()
        words.forEachIndexed { index, word ->
            val item = CandidateItemUi(ctx, scope)
            item.update(CandidateProto(word, "", ""), false)
            item.root.minimumWidth = ctx.dp(40)
            item.root.setOnClickListener { onPick?.invoke(index) }
            row.addView(item.root, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    /** Restyles the words after a scheme switch. */
    fun refreshColors() = render()
}
