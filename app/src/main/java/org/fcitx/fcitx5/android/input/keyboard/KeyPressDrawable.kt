/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import android.animation.ValueAnimator
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.animation.AccelerateDecelerateInterpolator
import org.fcitx.fcitx5.android.data.prefs.AppPrefs

/**
 * Keep the base key visible and animate only its highlight. Changing a running
 * DrawableContainer exit duration to zero on a rapid re-press can divide by zero.
 */
internal class KeyPressDrawable(idle: Drawable, highlight: Drawable) :
    LayerDrawable(arrayOf(idle, highlight)) {

    private var pressed = false
    private var fade: ValueAnimator? = null

    init {
        paddingMode = PADDING_MODE_STACK
        highlight.alpha = 0
    }

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val changed = super.onStateChange(state)
        val down = android.R.attr.state_pressed in state
        if (down == pressed) return changed
        pressed = down
        fade?.cancel()
        val layer = getDrawable(1)
        if (down) {
            layer.alpha = 255
        } else if (isVisible && AppPrefs.getInstance().keyboard.keyReleaseFade.getValue()) {
            val animation = fade ?: ValueAnimator.ofInt(255, 0).apply {
                // A soft start keeps quick taps legible even at 0.5x animator scale.
                duration = 180L
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { layer.alpha = it.animatedValue as Int }
                fade = this
            }
            animation.start()
        } else {
            layer.alpha = 0
        }
        return true
    }

    override fun jumpToCurrentState() {
        super.jumpToCurrentState()
        fade?.cancel()
        getDrawable(1).alpha = if (pressed) 255 else 0
    }
}
