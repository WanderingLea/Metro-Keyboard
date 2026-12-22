/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.dialog

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroStyle
import org.fcitx.fcitx5.android.input.wp.WpMetroTilt
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui

class InputMethodEntryUi(override val ctx: Context) : Ui {

    private val accent = WpMetroStyle.currentAccent()

    private val accentBar = View(ctx).apply {
        setBackgroundColor(accent)
        visibility = View.INVISIBLE
    }

    private val radioBox = View(ctx).apply {
        val sz = ctx.dp(14)
        layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
            marginEnd = ctx.dp(12)
        }
    }

    private val labelView = TextView(ctx).apply {
        textSize = 15.5f
        typeface = WpMetroFonts.regular(ctx)
        setTextColor(Color.WHITE)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    override val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ctx.dp(46)
        isFocusable = true
        isClickable = true
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        addView(
            accentBar,
            LinearLayout.LayoutParams(ctx.dp(3), ViewGroup.LayoutParams.MATCH_PARENT)
        )
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(11), ctx.dp(10), ctx.dp(12), ctx.dp(10))
            addView(radioBox)
            addView(
                labelView,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        addView(
            inner,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        WpMetroTilt.attach(this, maxTiltDeg = 2.2f, pressScale = 0.985f)
    }

    fun bind(name: String, checked: Boolean) {
        labelView.text = name
        labelView.typeface = if (checked) WpMetroFonts.semibold(ctx) else WpMetroFonts.regular(ctx)
        labelView.setTextColor(if (checked) accent else Color.WHITE)
        accentBar.visibility = if (checked) View.VISIBLE else View.INVISIBLE

        radioBox.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 0f
            setColor(if (checked) accent else Color.TRANSPARENT)
            setStroke(ctx.dp(2), if (checked) accent else 0xFF888888.toInt())
        }

        root.background = StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                ColorDrawable(ColorUtils.setAlphaComponent(accent, 75))
            )
            addState(
                intArrayOf(),
                if (checked) ColorDrawable(ColorUtils.setAlphaComponent(accent, 28))
                else ColorDrawable(Color.TRANSPARENT)
            )
        }
    }
}
