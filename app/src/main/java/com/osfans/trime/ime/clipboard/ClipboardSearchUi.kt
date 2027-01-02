/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.clipboard

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.TextUtils
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.osfans.trime.R
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.bar.ui.ToolButton
import com.osfans.trime.ime.symbol.SpacesItemDecoration
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.view
import splitties.views.setPaddingDp

/** The search field with the clips it found, above the keyboard. */
class ClipboardSearchUi(
    override val ctx: Context,
    private val scope: ThemeScope,
) : Ui {
    private val field = textView {
        id = R.id.clipboard_search_field
        textSize = 16f
        isSingleLine = true
        // the end is where the typing happens
        ellipsize = TextUtils.TruncateAt.START
        gravity = Gravity.CENTER_VERTICAL
        setPaddingDp(14, 0, 14, 0)
        setHint(R.string.clipboard_search)
    }

    val closeButton = ToolButton(ctx, R.drawable.ic_outline_cancel_24, scope)

    private val empty = textView {
        setText(R.string.clipboard_search_empty)
        textSize = 15f
        gravity = Gravity.CENTER
        visibility = View.GONE
    }

    val results = view(::RecyclerView) {
        addItemDecoration(SpacesItemDecoration(ctx.dp(4)))
        itemAnimator = null
        isFocusable = false
        isFocusableInTouchMode = false
    }

    override val root = view(::LinearLayout) {
        orientation = LinearLayout.VERTICAL
        // what lies behind is not part of the field: do not let touches through
        isClickable = true
        val row = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPaddingDp(6, 4, 2, 2)
            addView(field, LinearLayout.LayoutParams(0, ctx.dp(36), 1f))
            addView(closeButton, LinearLayout.LayoutParams(ctx.dp(40), ctx.dp(36)))
        }
        addView(row, LinearLayout.LayoutParams(matchParent, ctx.dp(42)))
        addView(results, LinearLayout.LayoutParams(matchParent, ctx.dp(66)))
        addView(empty, LinearLayout.LayoutParams(matchParent, ctx.dp(66)))
    }

    init {
        refreshColors()
    }

    fun setQuery(
        query: String,
        composing: String,
    ) {
        field.text = SpannableStringBuilder(query).append(composing, UnderlineSpan(), 0)
    }

    fun setEmpty(isEmpty: Boolean) {
        results.visibility = if (isEmpty) View.GONE else View.VISIBLE
        empty.visibility = if (isEmpty) View.VISIBLE else View.GONE
    }

    /** Restyles the field after a scheme switch. */
    fun refreshColors() {
        field.setTextColor(scope.colors.keyTextColor)
        field.setHintTextColor(scope.colors.commentTextColor)
        field.background = GradientDrawable().apply {
            cornerRadius = ctx.dp(18f)
            setColor(scope.colors.keyBackColor)
        }
        empty.setTextColor(scope.colors.commentTextColor)
        closeButton.refreshColors()
    }
}
