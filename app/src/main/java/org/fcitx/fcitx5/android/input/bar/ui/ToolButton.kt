/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.bar.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.view.MotionEvent
import android.view.ViewPropertyAnimator
import android.widget.ImageView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView
import org.fcitx.fcitx5.android.input.wp.WpMetroTilt
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.wrapContent
import splitties.views.gravityCenter
import splitties.views.imageResource
import splitties.views.padding

class ToolButton(context: Context) : CustomGestureView(context) {

    companion object {
        val disableAnimation by AppPrefs.getInstance().advanced.disableAnimation
    }

    private var normalIconTint: ColorStateList? = null
    private var pressedIconTint: ColorStateList? = null

    private val image = imageView {
        isClickable = false
        isFocusable = false
        padding = dp(1)
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    var iconRotation: Float
        get() = image.rotation
        set(value) {
            image.rotation = value
        }

    constructor(context: Context, @DrawableRes icon: Int, theme: Theme) : this(context) {
        normalIconTint = ColorStateList.valueOf(theme.altKeyTextColor)
        pressedIconTint = ColorStateList.valueOf(theme.accentKeyTextColor)
        image.imageTintList = normalIconTint
        setIcon(icon)
        // Sharp flat Metro square press highlight (accent fill on WP themes, zero circular ripple)
        setPressHighlightColor(
            if (theme.isWindowsPhone) theme.accentKeyBackgroundColor else theme.keyPressHighlightColor
        )
        add(image, lParams(dp(26), dp(26), gravityCenter))
    }

    fun iconAnimate(): ViewPropertyAnimator = image.animate()

    fun setIcon(@DrawableRes icon: Int) {
        image.imageResource = icon
    }

    fun setIconDrawable(drawable: android.graphics.drawable.Drawable?) {
        image.setImageDrawable(drawable)
    }

    fun setPressHighlightColor(@ColorInt color: Int) {
        // Sharp rectangular Metro tile press highlight — no circle / no round ripple
        background = StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                InsetDrawable(ColorDrawable(color), dp(2), dp(3), dp(2), dp(3))
            )
        }
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val normal = normalIconTint ?: return
        val pressed = pressedIconTint ?: return
        image.imageTintList = if (isPressed) pressed else normal
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!disableAnimation) {
            WpMetroTilt.applyTouch(this, event, maxTiltDeg = 5.0f, pressScale = 0.95f)
        }
        return super.onTouchEvent(event)
    }
}
