/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Classic Windows Phone / Windows 10 Mobile Metro Tilt Effect:
 * Pressing a tile/control subtly tilts it in 3D toward the touch point with damped spring release.
 */
package org.fcitx.fcitx5.android.input.wp

import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator

object WpMetroTilt {

    private val releaseInterpolator = DecelerateInterpolator(2.2f)

    fun applyTouch(view: View, event: MotionEvent, maxTiltDeg: Float = 6.5f, pressScale: Float = 0.965f) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val w = view.width.coerceAtLeast(1).toFloat()
                val h = view.height.coerceAtLeast(1).toFloat()
                val nx = ((event.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                val ny = ((event.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                view.cameraDistance = 6000f * view.resources.displayMetrics.density
                view.pivotX = w * 0.5f
                view.pivotY = h * 0.5f
                view.animate().cancel()
                view.rotationY = nx * maxTiltDeg
                view.rotationX = -ny * maxTiltDeg
                view.scaleX = pressScale
                view.scaleY = pressScale
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                view.animate()
                    .rotationX(0f)
                    .rotationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(140L)
                    .setInterpolator(releaseInterpolator)
                    .start()
            }
        }
    }

    fun attach(view: View, maxTiltDeg: Float = 5.5f, pressScale: Float = 0.975f) {
        view.setOnTouchListener { v, event ->
            applyTouch(v, event, maxTiltDeg, pressScale)
            false
        }
    }
}
