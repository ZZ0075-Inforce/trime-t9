/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.clipboard

import android.annotation.SuppressLint
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.osfans.trime.data.db.ClipboardHelper
import com.osfans.trime.data.db.DatabaseBean
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.broadcast.InputBroadcastReceiver
import com.osfans.trime.ime.core.TextSink
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.ime.keyboard.KeyboardWindow
import com.osfans.trime.ime.window.BoardWindow
import com.osfans.trime.ime.window.BoardWindowManager
import com.osfans.trime.util.takeLastCharacter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance
import splitties.dimensions.dp

/** Searches the clipboard: what is typed on the keyboard goes to a field above it for the time being. */
class ClipboardSearchDelegate(override val di: DI) :
    DIAware,
    InputBroadcastReceiver {
    private val context: ContextThemeWrapper by instance()
    private val service: TrimeInputMethodService by instance()
    private val scope: ThemeScope by instance()
    private val windowManager: BoardWindowManager by instance()

    private var query = ""
    private var composing = ""
    private var found: List<DatabaseBean> = emptyList()
    private var searchJob: Job? = null

    private val sink = object : TextSink {
        override fun commitText(text: String) {
            composing = ""
            query += text
            search()
        }

        override fun setComposingText(text: String) {
            if (text == composing) return
            composing = text
            ui.setQuery(query, composing)
        }

        override fun deleteBackward(): String {
            val last = query.takeLastCharacter()
            query = query.dropLast(last.length)
            if (last.isNotEmpty()) search()
            return last
        }

        override fun enter() {
            found.firstOrNull()?.let { paste(it) }
        }
    }

    private val adapter = object : RecyclerView.Adapter<ClipboardAdapter.ViewHolder>() {
        override fun getItemCount(): Int = found.size

        override fun onCreateViewHolder(
            parent: ViewGroup,
            viewType: Int,
        ) = ClipboardAdapter.ViewHolder(
            ClipboardBeanUi(context, scope).apply {
                hideButtons(height = context.dp(56), lines = 2)
                root.layoutParams = RecyclerView.LayoutParams(context.dp(168), ViewGroup.LayoutParams.WRAP_CONTENT)
            },
        )

        override fun onBindViewHolder(
            holder: ClipboardAdapter.ViewHolder,
            position: Int,
        ) {
            val bean = found[position]
            holder.ui.refreshColors()
            holder.ui.textView.text = ClipboardAdapter.excerptText(bean.text ?: "", lines = 2)
            holder.ui.root.setOnClickListener { paste(bean) }
        }
    }

    private val ui: ClipboardSearchUi by lazy {
        ClipboardSearchUi(context, scope).apply {
            root.visibility = View.GONE
            closeButton.setOnClickListener { stop() }
            results.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            results.adapter = adapter
        }
    }

    val view: View get() = ui.root

    fun start() {
        windowManager.attachWindow(KeyboardWindow)
        query = ""
        composing = ""
        service.textSink = sink
        ui.root.visibility = View.VISIBLE
        search()
    }

    fun stop() {
        if (service.textSink !== sink) return
        service.textSink = null
        searchJob?.cancel()
        ui.root.visibility = View.GONE
    }

    private fun paste(bean: DatabaseBean) {
        stop()
        bean.text?.let { service.commitText(it) }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun search() {
        ui.setQuery(query, composing)
        searchJob?.cancel()
        searchJob = service.lifecycleScope.launch {
            found = ClipboardHelper.search(query)
            adapter.notifyDataSetChanged()
            ui.setEmpty(found.isEmpty())
            ui.results.scrollToPosition(0)
        }
    }

    override fun onStartInput(info: EditorInfo) = stop()

    override fun onWindowAttached(window: BoardWindow) {
        if (window is BoardWindow.BarBoardWindow) stop()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun refreshColors() {
        ui.refreshColors()
        adapter.notifyDataSetChanged()
    }
}
