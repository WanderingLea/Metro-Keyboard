/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android & Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.input.bar.ui.idle

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroTilt
import org.fcitx.fcitx5.android.utils.rippleDrawable
import splitties.dimensions.dp
import splitties.resources.drawable
import splitties.views.dsl.constraintlayout.after
import splitties.views.dsl.constraintlayout.centerVertically
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.endOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.matchConstraints
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalMargin
import splitties.views.dsl.core.wrapContent
import splitties.views.imageDrawable

/**
 * Windows 10 Mobile styled top-bar quick-paste strip:
 * - Segoe MDL2 E77F wireframe Paste icon on the left
 * - Left-aligned spacious single-line snippet preview filling the available bar width
 * - Flat rectangular accent press highlight + subtle Metro tilt (zero Material circular ripple)
 */
class ClipboardSuggestionUi(override val ctx: Context, private val theme: Theme) : Ui {

    private val accentBar = View(ctx).apply {
        setBackgroundColor(theme.accentKeyBackgroundColor)
        visibility = if (theme.isWindowsPhone) View.VISIBLE else View.GONE
    }

    private val icon = imageView {
        imageDrawable = drawable(R.drawable.ic_wp_paste_24)!!.mutate().apply {
            setTint(theme.altKeyTextColor)
        }
    }

    val text = textView {
        isSingleLine = true
        textSize = 14.5f
        typeface = WpMetroFonts.regular(ctx)
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(theme.keyTextColor)
    }

    private val layout = constraintLayout {
        val spacing = dp(8)
        add(accentBar, lParams(dp(2), dp(18)) {
            startOfParent(dp(4))
            centerVertically()
        })
        add(icon, lParams(dp(20), dp(20)) {
            after(accentBar, dp(8))
            centerVertically()
        })
        add(text, lParams(matchConstraints, wrapContent) {
            after(icon, spacing)
            endOfParent(dp(8))
            centerVertically()
        })
    }

    val suggestionView = object : CustomGestureView(ctx) {
        init {
            add(layout, lParams(matchParent, matchParent))
            background = if (theme.isWindowsPhone) {
                StateListDrawable().apply {
                    addState(
                        intArrayOf(android.R.attr.state_pressed),
                        ColorDrawable(theme.accentKeyBackgroundColor and 0x55FFFFFF)
                    )
                }
            } else {
                rippleDrawable(theme.keyPressHighlightColor)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (theme.isWindowsPhone) {
                WpMetroTilt.applyTouch(layout, event, maxTiltDeg = 3.5f, pressScale = 0.98f)
            }
            return super.onTouchEvent(event)
        }
    }

    override val root = constraintLayout {
        add(suggestionView, lParams(matchConstraints, matchConstraints) {
            startOfParent()
            endOfParent()
            centerVertically()
            verticalMargin = dp(3)
        })
    }
}
