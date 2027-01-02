/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.clipboard

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.osfans.trime.R
import com.osfans.trime.data.db.DatabaseBean
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.util.DeviceUtils
import com.osfans.trime.util.item
import splitties.resources.styledColor
import kotlin.math.min

abstract class ClipboardAdapter(
    private val scope: ThemeScope,
) : PagingDataAdapter<DatabaseBean, ClipboardAdapter.ViewHolder>(diffCallback) {
    companion object {
        private val diffCallback =
            object : DiffUtil.ItemCallback<DatabaseBean>() {
                override fun areItemsTheSame(
                    oldItem: DatabaseBean,
                    newItem: DatabaseBean,
                ): Boolean = oldItem.id == newItem.id

                override fun areContentsTheSame(
                    oldItem: DatabaseBean,
                    newItem: DatabaseBean,
                ): Boolean = oldItem == newItem
            }

        fun excerptText(
            str: String,
            lines: Int = 4,
            chars: Int = 128,
        ): String = buildString {
            val length = str.length
            var lineBreak = -1
            for (i in 1..lines) {
                val start = lineBreak + 1 // skip previous '\n'
                val excerptEnd = min(start + chars, length)
                lineBreak = str.indexOf('\n', start)
                if (lineBreak < 0) {
                    // no line breaks remaining, substring to end of text
                    append(str.substring(start, excerptEnd))
                    break
                } else {
                    val end = min(excerptEnd, lineBreak)
                    // append one line exactly
                    appendLine(str.substring(start, end))
                }
            }
        }
    }

    private var popupMenu: PopupMenu? = null

    class ViewHolder(
        val ui: ClipboardBeanUi,
    ) : RecyclerView.ViewHolder(ui.root)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder = ViewHolder(ClipboardBeanUi(parent.context, scope))

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
    ) {
        val bean = getItem(position) ?: return
        with(holder.ui) {
            refreshColors()
            setBean(excerptText(bean.text ?: ""), bean.pinned)
            root.setOnClickListener {
                onPaste(bean)
            }
            root.setOnLongClickListener {
                showMenu(it, bean)
                true
            }
            menuButton.setOnClickListener {
                showMenu(it, bean)
            }
            pinButton.visibility = if (enableCollection) View.VISIBLE else View.GONE
            pinButton.setOnClickListener {
                if (bean.pinned) onUnpin(bean.id) else onPin(bean.id)
            }
        }
    }

    private fun showMenu(
        anchor: View,
        bean: DatabaseBean,
    ) {
        val ctx = anchor.context
        val popup = PopupMenu(ctx, anchor)
        val menu = popup.menu
        val iconTint = ctx.styledColor(android.R.attr.colorControlNormal)
        menu.item(R.string.edit, R.drawable.ic_baseline_edit_24, iconTint) {
            onEdit(bean.id)
        }
        menu.item(R.string.share, R.drawable.ic_baseline_share_24, iconTint) {
            onShare(bean)
        }
        menu.item(R.string.word_segment, R.drawable.ic_baseline_view_comfy_24, iconTint) {
            onSegment(bean)
        }

        if (enableCollection) {
            menu.item(R.string.collect, R.drawable.ic_baseline_star_24, iconTint) {
                onCollect(bean)
            }
            if (bean.pinned) {
                menu.item(R.string.simple_key_unpin, R.drawable.ic_outline_push_pin_24, iconTint) {
                    onUnpin(bean.id)
                }
            } else {
                menu.item(R.string.simple_key_pin, R.drawable.ic_baseline_push_pin_24, iconTint) {
                    onPin(bean.id)
                }
            }
        }
        menu.item(R.string.delete, R.drawable.ic_baseline_delete_24, iconTint) {
            onDelete(bean.id)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !DeviceUtils.isSamsungOneUI) {
            popup.setForceShowIcon(true)
        }
        popup.setOnDismissListener { p ->
            if (p === popupMenu) popupMenu = null
        }
        popupMenu?.dismiss()
        popupMenu = popup
        popup.show()
    }

    /** Deletes a clip when its card is swiped to either side. */
    fun attachSwipeToDelete(recyclerView: RecyclerView) {
        val callback = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun getSwipeDirs(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
            ): Int = if (viewHolder is ViewHolder) super.getSwipeDirs(recyclerView, viewHolder) else 0

            // measured against the list, and a card is only a part of its width
            override fun getSwipeThreshold(viewHolder: RecyclerView.ViewHolder): Float =
                0.5f * viewHolder.itemView.width / recyclerView.width.coerceAtLeast(1)

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder,
            ): Boolean = false

            override fun onSwiped(
                viewHolder: RecyclerView.ViewHolder,
                direction: Int,
            ) {
                val position = viewHolder.bindingAdapterPosition
                if (position in 0 until itemCount) peek(position)?.let { onDelete(it.id) }
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(recyclerView)
    }

    abstract fun onPaste(bean: DatabaseBean)

    open fun onPin(id: Int) {}

    open fun onUnpin(id: Int) {}

    abstract fun onEdit(id: Int)

    abstract fun onShare(bean: DatabaseBean)

    abstract fun onSegment(bean: DatabaseBean)

    open fun onCollect(bean: DatabaseBean) {}

    abstract fun onDelete(id: Int)

    abstract val enableCollection: Boolean

    fun dismissPopupMenu() {
        popupMenu?.dismiss()
        popupMenu = null
    }

    /** Re-colors the visible rows after a scheme switch; rows re-apply colors on bind. */
    fun refreshColors() {
        notifyDataSetChanged()
    }
}
