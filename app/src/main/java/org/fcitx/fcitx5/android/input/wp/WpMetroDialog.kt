/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Unified Windows Phone / Windows 10 Mobile Metro Dialog builder & styling helper.
 * Works both inside InputMethodService.showDialog(dialog) and in Activity/Fragment contexts.
 */
package org.fcitx.fcitx5.android.input.wp

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import org.fcitx.fcitx5.android.R
import kotlin.math.roundToInt

object WpMetroDialog {

    data class Action(
        val label: CharSequence,
        val primary: Boolean = false,
        val autoDismiss: Boolean = true,
        val onClick: ((Dialog) -> Unit)? = null
    )

    fun create(
        ctx: Context,
        title: CharSequence? = null,
        message: CharSequence? = null,
        contentView: View? = null,
        positive: Action? = null,
        negative: Action? = null,
        neutral: Action? = null,
        cancelable: Boolean = true
    ): Dialog {
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()

        @ColorInt val accent = WpMetroStyle.currentAccent()

        val dialog = Dialog(ctx, R.style.Theme_WpMetroDialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(cancelable)
        dialog.setCanceledOnTouchOutside(cancelable)

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(Color.BLACK)
                setStroke(dp(1.5f), 0xFF555555.toInt())
            }
            setPadding(dp(20f), dp(18f), dp(20f), dp(16f))
        }

        if (!title.isNullOrEmpty()) {
            val titleView = TextView(ctx).apply {
                text = title
                textSize = 19f
                typeface = WpMetroFonts.semibold(ctx)
                setTextColor(Color.WHITE)
            }
            root.addView(
                titleView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10f)
                }
            )
        }

        if (!message.isNullOrEmpty()) {
            val msgView = TextView(ctx).apply {
                text = message
                textSize = 14.5f
                typeface = WpMetroFonts.regular(ctx)
                setTextColor(0xFFCCCCCC.toInt())
                setLineSpacing(dp(2f).toFloat(), 1.0f)
            }
            root.addView(
                msgView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(14f)
                }
            )
        }

        if (contentView != null) {
            root.addView(
                contentView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    bottomMargin = dp(12f)
                }
            )
        }

        val actions = listOfNotNull(neutral, negative, positive)
        if (actions.isNotEmpty()) {
            val btnBar = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }

            fun makeMetroBtn(act: Action, isLeftMostNeutral: Boolean): TextView {
                return TextView(ctx).apply {
                    text = act.label
                    textSize = 14.5f
                    typeface = WpMetroFonts.semibold(ctx)
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    minWidth = dp(76f)
                    setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
                    val normalFill = if (act.primary) accent else 0xFF141414.toInt()
                    val normalStroke = if (act.primary) accent else 0xFF666666.toInt()
                    val pressedFill = if (act.primary) {
                        ColorUtils.blendARGB(accent, Color.WHITE, 0.22f)
                    } else {
                        ColorUtils.setAlphaComponent(accent, 90)
                    }
                    background = StateListDrawable().apply {
                        addState(
                            intArrayOf(android.R.attr.state_pressed),
                            GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 0f
                                setColor(pressedFill)
                                setStroke(dp(1.5f), accent)
                            }
                        )
                        addState(
                            intArrayOf(),
                            GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 0f
                                setColor(normalFill)
                                setStroke(dp(1.5f), normalStroke)
                            }
                        )
                    }
                    WpMetroTilt.attach(this, maxTiltDeg = 2.4f, pressScale = 0.97f)
                    setOnClickListener {
                        act.onClick?.invoke(dialog)
                        if (act.autoDismiss) dialog.dismiss()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (!isLeftMostNeutral) marginStart = dp(10f)
                    }
                }
            }

            if (neutral != null) {
                btnBar.addView(makeMetroBtn(neutral, isLeftMostNeutral = true))
                btnBar.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            }
            if (negative != null) {
                btnBar.addView(makeMetroBtn(negative, isLeftMostNeutral = neutral == null))
            }
            if (positive != null) {
                btnBar.addView(makeMetroBtn(positive, isLeftMostNeutral = neutral == null && negative == null))
            }

            root.addView(
                btnBar,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(4f)
                }
            )
        }

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.72f)
            val screenW = ctx.resources.displayMetrics.widthPixels
            val targetW = (screenW - dp(32f)).coerceAtMost(dp(360f))
            setLayout(targetW, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        return dialog
    }

    fun create(
        ctx: Context,
        @StringRes titleRes: Int,
        @StringRes messageRes: Int? = null,
        contentView: View? = null,
        positive: Action? = null,
        negative: Action? = null,
        neutral: Action? = null,
        cancelable: Boolean = true
    ): Dialog = create(
        ctx = ctx,
        title = ctx.getString(titleRes),
        message = messageRes?.let(ctx::getString),
        contentView = contentView,
        positive = positive,
        negative = negative,
        neutral = neutral,
        cancelable = cancelable
    )
}
