/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2024 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.input.editing

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.MotionEvent
import androidx.annotation.DrawableRes
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView
import org.fcitx.fcitx5.android.input.keyboard.insetRadiusDrawable
import org.fcitx.fcitx5.android.input.keyboard.shadowedKeyBackgroundDrawable
import org.fcitx.fcitx5.android.input.wp.WpMetroTilt
import org.fcitx.fcitx5.android.utils.borderDrawable
import org.fcitx.fcitx5.android.utils.pressHighlightDrawable
import org.fcitx.fcitx5.android.utils.rippleDrawable
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.wrapContent
import splitties.views.gravityCenter
import splitties.views.imageResource
import kotlin.math.max

@SuppressLint("ViewConstructor")
class TextEditingButton(
    ctx: Context,
    private val theme: Theme,
    private val rippled: Boolean,
    private val bordered: Boolean,
    private val radius: Float,
    private val altStyle: Boolean = false
) : CustomGestureView(ctx) {

    private val isWp = theme.isWindowsPhone
    private val shadowWidth = if (isWp) 0 else dp(1)
    private val hInset = if (isWp) dp(2) else dp(4)
    private val vInset = if (isWp) dp(3) else dp(4)
    private val effectiveRadius = if (isWp) 0f else radius
    private val lineWidth = max(1, dp(1) / 2)

    private val normalTextColor = if (altStyle) theme.altKeyTextColor else theme.keyTextColor
    private var activatedEnabled = false

    private fun wpTileDrawable(color: Int) =
        InsetDrawable(ColorDrawable(color), hInset, vInset, hInset, vInset)

    init {
        if (isWp) {
            val baseColor = if (altStyle) theme.altKeyBackgroundColor else theme.keyBackgroundColor
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), wpTileDrawable(theme.accentKeyBackgroundColor))
                addState(intArrayOf(), wpTileDrawable(baseColor))
            }
            foreground = null
        } else if (bordered) {
            val bkgColor = if (altStyle) theme.altKeyBackgroundColor else theme.keyBackgroundColor
            background = shadowedKeyBackgroundDrawable(
                bkgColor, theme.keyShadowColor,
                effectiveRadius, shadowWidth, hInset, vInset
            )
            foreground = if (rippled) {
                RippleDrawable(
                    ColorStateList.valueOf(theme.keyPressHighlightColor), null,
                    insetRadiusDrawable(hInset, vInset, effectiveRadius)
                )
            } else {
                StateListDrawable().apply {
                    addState(
                        intArrayOf(android.R.attr.state_pressed),
                        insetRadiusDrawable(hInset, vInset, effectiveRadius, theme.keyPressHighlightColor)
                    )
                }
            }
        } else {
            background = borderDrawable(lineWidth, theme.dividerColor)
            foreground =
                if (rippled) rippleDrawable(theme.keyPressHighlightColor)
                else pressHighlightDrawable(theme.keyPressHighlightColor)
        }
    }

    val textView = textView {
        isClickable = false
        isFocusable = false
        background = null
        setTextColor(normalTextColor)
    }

    val imageView = imageView {
        isClickable = false
        isFocusable = false
        imageTintList = ColorStateList.valueOf(theme.altKeyTextColor)
    }

    fun setText(id: Int) {
        textView.setText(id)
        removeView(imageView)
        add(textView, lParams(wrapContent, wrapContent, gravityCenter))
    }

    fun setIcon(@DrawableRes icon: Int) {
        imageView.imageResource = icon
        removeView(textView)
        add(imageView, lParams(wrapContent, wrapContent, gravityCenter))
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        if (isWp && !activatedEnabled) {
            val active = isPressed
            textView.setTextColor(if (active) theme.accentKeyTextColor else normalTextColor)
            imageView.imageTintList = ColorStateList.valueOf(
                if (active) theme.accentKeyTextColor else theme.altKeyTextColor
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isWp) {
            WpMetroTilt.applyTouch(this, event, maxTiltDeg = 4.0f, pressScale = 0.97f)
        }
        return super.onTouchEvent(event)
    }

    fun enableActivatedState() {
        activatedEnabled = true
        textView.setTextColor(
            ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_pressed),
                    intArrayOf(android.R.attr.state_activated),
                    intArrayOf(android.R.attr.state_enabled)
                ),
                intArrayOf(
                    theme.accentKeyTextColor,
                    theme.genericActiveForegroundColor,
                    normalTextColor
                )
            )
        )
        imageView.imageTintList = ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_pressed),
                intArrayOf(android.R.attr.state_activated),
                intArrayOf(android.R.attr.state_enabled)
            ),
            intArrayOf(
                theme.accentKeyTextColor,
                theme.genericActiveForegroundColor,
                theme.altKeyTextColor
            )
        )
        background = if (isWp) {
            StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), wpTileDrawable(theme.accentKeyBackgroundColor))
                addState(intArrayOf(android.R.attr.state_activated), wpTileDrawable(theme.accentKeyBackgroundColor))
                addState(intArrayOf(), wpTileDrawable(theme.keyBackgroundColor))
            }
        } else if (bordered) {
            StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_activated),
                    shadowedKeyBackgroundDrawable(
                        theme.genericActiveBackgroundColor, theme.keyShadowColor,
                        effectiveRadius, shadowWidth, hInset, vInset
                    )
                )
                addState(
                    intArrayOf(android.R.attr.state_enabled),
                    shadowedKeyBackgroundDrawable(
                        theme.keyBackgroundColor, theme.keyShadowColor,
                        effectiveRadius, shadowWidth, hInset, vInset
                    )
                )
            }
        } else {
            StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_activated),
                    borderDrawable(
                        lineWidth,
                        theme.dividerColor,
                        theme.genericActiveBackgroundColor
                    )
                )
                addState(
                    intArrayOf(android.R.attr.state_enabled),
                    borderDrawable(lineWidth, theme.dividerColor)
                )
            }
        }
    }
}
