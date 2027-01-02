/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ime.clipboard

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.View
import android.widget.ImageView
import com.osfans.trime.R
import com.osfans.trime.data.theme.Theme
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.keyboard.GestureFrame
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.before
import splitties.views.dsl.constraintlayout.below
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.matchConstraints
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.imageResource
import splitties.views.setPaddingDp

/** A card of the clipboard page: the text, with the menu and the pin on its right. */
class ClipboardBeanUi(
    override val ctx: Context,
    private val scope: ThemeScope,
) : Ui {
    private val theme: Theme get() = scope.theme

    val textView =
        textView {
            minLines = 1
            maxLines = 4
            textSize = 15f
            typeface = theme.fonts.key
            setPaddingDp(10, 8, 4, 8)
            ellipsize = TextUtils.TruncateAt.END
        }

    private fun roundButton(icon: Int) = view(::GestureFrame) {
        isClickable = true
        val image = imageView {
            imageResource = icon
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPaddingDp(7, 7, 7, 7)
        }
        add(image, lParams(matchParent, matchParent))
    }

    val menuButton = roundButton(R.drawable.ic_baseline_more_vert_24)

    val pinButton = roundButton(R.drawable.ic_outline_push_pin_24)

    private val layout =
        constraintLayout {
            val size = dp(34)
            add(
                menuButton,
                lParams(size, size) {
                    topOfParent(dp(5))
                    endOfParent(dp(5))
                },
            )
            add(
                pinButton,
                lParams(size, size) {
                    below(menuButton, dp(6))
                    endOfParent(dp(5))
                },
            )
            add(
                textView,
                lParams(matchConstraints, wrapContent) {
                    topOfParent()
                    startOfParent()
                    before(menuButton)
                },
            )
        }

    override val root =
        GestureFrame(ctx).apply {
            isClickable = true
            minimumHeight = dp(84)
            add(layout, lParams(matchParent, matchParent))
            layoutParams = lParams(matchParent, wrapContent)
        }

    init {
        refreshColors()
    }

    fun setBean(
        text: String,
        pinned: Boolean,
    ) {
        textView.text = text
        (pinButton.getChildAt(0) as ImageView).imageResource =
            if (pinned) R.drawable.ic_baseline_push_pin_24 else R.drawable.ic_outline_push_pin_24
    }

    /** Leaves only the text, with what it takes to fit on a low card. */
    fun hideButtons(
        height: Int,
        lines: Int,
    ) {
        menuButton.visibility = View.GONE
        pinButton.visibility = View.GONE
        root.minimumHeight = height
        textView.maxLines = lines
    }

    /** Restyles the card after a scheme switch. */
    fun refreshColors() {
        textView.setTextColor(scope.colors.keyTextColor)
        // a theme can give the buttons a color of their own
        val iconColor = runCatching { scope.color("clipboard_icon_color") }.getOrDefault(scope.colors.keyTextColor)
        listOf(menuButton, pinButton).forEach {
            it.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(scope.colors.backColor)
            }
            (it.getChildAt(0) as ImageView).setColorFilter(iconColor)
        }
        root.background =
            scope.decorDrawable(
                "key_back_color",
                "key_border_color",
                ctx.dp(theme.style.keyBorder),
                ctx.dp(theme.style.roundCorner),
            )
    }
}
