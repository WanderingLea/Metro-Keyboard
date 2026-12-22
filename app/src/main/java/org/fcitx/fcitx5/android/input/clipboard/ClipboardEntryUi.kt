/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android & Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.input.clipboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroTilt
import splitties.dimensions.dp
import splitties.resources.drawable
import splitties.views.dsl.constraintlayout.after
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.centerVertically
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
import splitties.views.dsl.core.wrapContent
import splitties.views.imageDrawable
import splitties.views.setPaddingDp

class ClipboardEntryUi(override val ctx: Context, private val theme: Theme, radius: Float) : Ui {

    private val pinStrip = View(ctx).apply {
        setBackgroundColor(theme.accentKeyBackgroundColor)
        visibility = View.GONE
    }

    val textView = textView {
        minLines = 1
        maxLines = 4
        textSize = 14f
        typeface = WpMetroFonts.regular(ctx)
        setPaddingDp(9, 6, 9, 6)
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(theme.keyTextColor)
    }

    val pin = imageView {
        imageDrawable = drawable(R.drawable.ic_baseline_push_pin_24)!!.mutate().apply {
            setTint(if (theme.isWindowsPhone) theme.accentKeyBackgroundColor else theme.altKeyTextColor)
        }
        alpha = if (theme.isWindowsPhone) 0.9f else 0.4f
    }

    val layout = constraintLayout {
        add(pinStrip, lParams(dp(3), matchConstraints) {
            startOfParent()
            topOfParent()
            bottomOfParent()
        })
        add(textView, lParams(matchConstraints, wrapContent) {
            after(pinStrip)
            endOfParent()
            centerVertically()
        })
        add(pin, lParams(dp(13), dp(13)) {
            bottomOfParent(dp(3))
            endOfParent(dp(3))
        })
    }

    private val cardBg = GradientDrawable().apply {
        cornerRadius = if (theme.isWindowsPhone) 0f else radius
        setColor(theme.clipboardEntryColor)
        if (theme.isWindowsPhone) {
            val border = if (theme.isDark) 0xFF444444.toInt() else 0xFFCCCCCC.toInt()
            setStroke(ctx.dp(1), border)
        }
    }

    override val root = object : CustomGestureView(ctx) {
        init {
            isClickable = true
            minimumHeight = dp(38)
            val r = if (theme.isWindowsPhone) 0f else radius
            foreground = if (theme.isWindowsPhone) {
                StateListDrawable().apply {
                    addState(
                        intArrayOf(android.R.attr.state_pressed),
                        ColorDrawable(theme.accentKeyBackgroundColor and 0x55FFFFFF)
                    )
                }
            } else {
                RippleDrawable(
                    ColorStateList.valueOf(theme.keyPressHighlightColor), null,
                    GradientDrawable().apply {
                        cornerRadius = r
                        setColor(Color.WHITE)
                    }
                )
            }
            background = cardBg
            add(layout, lParams(matchParent, matchParent))
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (theme.isWindowsPhone) {
                WpMetroTilt.applyTouch(this, event, maxTiltDeg = 4.0f, pressScale = 0.97f)
            }
            return super.onTouchEvent(event)
        }
    }

    fun setEntry(text: String, pinned: Boolean) {
        textView.text = text
        pin.visibility = if (pinned) View.VISIBLE else View.GONE
        pinStrip.visibility = if (pinned && theme.isWindowsPhone) View.VISIBLE else View.GONE
        if (theme.isWindowsPhone) {
            val border = when {
                pinned -> theme.accentKeyBackgroundColor and 0x88FFFFFF.toInt()
                theme.isDark -> 0xFF444444.toInt()
                else -> 0xFFCCCCCC.toInt()
            }
            cardBg.setStroke(ctx.dp(1), border)
        }
    }
}
