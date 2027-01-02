/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.clipboard

import android.annotation.SuppressLint
import android.text.SpannableStringBuilder
import android.text.style.RelativeSizeSpan
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.theme.ThemeScope
import splitties.dimensions.dp

/** Cards that tell how the page works, shown while there is room for them. */
class ClipboardTipsAdapter(
    private val scope: ThemeScope,
) : RecyclerView.Adapter<ClipboardTipsAdapter.ViewHolder>() {
    class ViewHolder(
        val ui: ClipboardBeanUi,
    ) : RecyclerView.ViewHolder(ui.root)

    private val expiry by AppPrefs.defaultInstance().clipboard.clipboardExpiry

    private var tips: List<Int> = emptyList()

    @SuppressLint("NotifyDataSetChanged")
    fun update(clips: Int) {
        val new = if (clips > MAX_CLIPS) {
            emptyList()
        } else {
            listOfNotNull(
                R.string.clipboard_tip_copy,
                when (expiry) {
                    AppPrefs.Clipboard.ClipboardExpiry.ONE_HOUR -> R.string.clipboard_tip_pin_one_hour
                    AppPrefs.Clipboard.ClipboardExpiry.ONE_DAY -> R.string.clipboard_tip_pin_one_day
                    AppPrefs.Clipboard.ClipboardExpiry.NEVER -> null
                },
                R.string.clipboard_tip_swipe,
            )
        }
        if (new == tips) return
        tips = new
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = tips.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder = ViewHolder(
        ClipboardBeanUi(parent.context, scope).apply {
            hideButtons(height = parent.context.dp(64), lines = 4)
        },
    )

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
    ) {
        val ctx = holder.ui.ctx
        holder.ui.refreshColors()
        holder.ui.textView.text = SpannableStringBuilder()
            .append(ctx.getString(R.string.clipboard_tip), RelativeSizeSpan(0.85f), 0)
            .append("\n")
            .append(ctx.getString(tips[position]))
    }

    companion object {
        private const val MAX_CLIPS = 4
    }
}
