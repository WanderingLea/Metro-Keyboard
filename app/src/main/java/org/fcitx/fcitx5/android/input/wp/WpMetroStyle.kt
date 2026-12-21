/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Windows Phone 8.1 / Windows 10 Mobile Metro UI styling helpers:
 * - Authentic sharp rectangular WP ToggleSwitch, CheckBox, SeekBar & square FAB styling
 * - AMOLED pure-black preference & list row styling with unified Metro fonts and Tilt feedback
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.appcompat.widget.SwitchCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.shape.ShapeAppearanceModel
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import kotlin.math.roundToInt

object WpMetroStyle {

    @ColorInt
    fun currentAccent(): Int = ThemeManager.prefs.wpAccent.getValue().color

    fun stylePreferenceRow(itemView: View) {
        val ctx = itemView.context
        val accent = currentAccent()
        itemView.background = StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                ColorDrawable(ColorUtils.setAlphaComponent(accent, 55))
            )
            addState(intArrayOf(), ColorDrawable(Color.BLACK))
        }

        val titleView = itemView.findViewById<TextView?>(android.R.id.title)
        val summaryView = itemView.findViewById<TextView?>(android.R.id.summary)
        val widgetFrame = itemView.findViewById<ViewGroup?>(android.R.id.widget_frame)

        // PreferenceCategory rows have no icon/widget and are non-clickable section headers
        val isCategoryHeader = !itemView.isClickable && titleView != null
        if (isCategoryHeader) {
            titleView?.setTextColor(accent)
            titleView?.typeface = WpMetroFonts.semibold(ctx)
            titleView?.textSize = 14.5f
        } else {
            WpMetroTilt.attach(itemView, maxTiltDeg = 2.6f, pressScale = 0.988f)
            titleView?.setTextColor(Color.WHITE)
            titleView?.typeface = WpMetroFonts.regular(ctx)
            titleView?.textSize = 16.5f
            summaryView?.setTextColor(0xFF9A9A9A.toInt())
            summaryView?.typeface = WpMetroFonts.regular(ctx)
            summaryView?.textSize = 13f
        }

        if (widgetFrame != null) {
            styleControlsRecursively(widgetFrame, accent)
        }
        if (itemView is ViewGroup) {
            styleControlsRecursively(itemView, accent)
        }
    }

    fun styleControlsRecursively(group: ViewGroup, @ColorInt accent: Int = currentAccent()) {
        for (i in 0 until group.childCount) {
            when (val child = group.getChildAt(i)) {
                is SwitchCompat -> applyMetroSwitchCompat(child, accent)
                is Switch -> applyMetroPlatformSwitch(child, accent)
                is CheckBox -> applyMetroCheckBox(child, accent)
                is SeekBar -> applyMetroSeekBar(child, accent)
                is ViewGroup -> styleControlsRecursively(child, accent)
            }
        }
    }

    fun applyMetroCheckBox(cb: CheckBox, @ColorInt accent: Int = currentAccent()) {
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        )
        val colors = intArrayOf(accent, 0xFFB8B8B8.toInt())
        cb.buttonTintList = ColorStateList(states, colors)
        cb.setTextColor(Color.WHITE)
        cb.typeface = WpMetroFonts.regular(cb.context)
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    fun applyMetroSeekBar(sb: SeekBar, @ColorInt accent: Int = currentAccent()) {
        sb.progressTintList = ColorStateList.valueOf(accent)
        sb.progressBackgroundTintList = ColorStateList.valueOf(0xFF444444.toInt())
        sb.thumbTintList = ColorStateList.valueOf(Color.WHITE)

        var draggingThumb = false
        sb.setOnTouchListener { v, event ->
            val d = v.resources.displayMetrics.density
            val usableW = (v.width - v.paddingLeft - v.paddingRight).coerceAtLeast(1)
            val minVal = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) sb.min else 0
            val span = (sb.max - minVal).coerceAtLeast(1)
            val frac = ((sb.progress - minVal).toFloat() / span).coerceIn(0f, 1f)
            val thumbX = v.paddingLeft + usableW * frac
            val grabHalfW = 24f * d
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    if (kotlin.math.abs(event.x - thumbX) <= grabHalfW) {
                        draggingThumb = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        false // let SeekBar handle smooth drag
                    } else {
                        draggingThumb = false
                        true // swallow track tap without snapping thumb; parent ScrollView can still intercept vertical drag
                    }
                }
                android.view.MotionEvent.ACTION_MOVE -> !draggingThumb
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = draggingThumb
                    draggingThumb = false
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    !wasDragging
                }
                else -> !draggingThumb
            }
        }
    }

    fun styleSquareFab(fab: FloatingActionButton, @ColorInt accent: Int = currentAccent()) {
        fab.backgroundTintList = ColorStateList.valueOf(accent)
        fab.imageTintList = ColorStateList.valueOf(Color.WHITE)
        fab.compatElevation = 0f
        fab.elevation = 0f
        fab.shapeAppearanceModel = ShapeAppearanceModel.builder()
            .setAllCornerSizes(0f)
            .build()
    }

    private class WpToggleTrackDrawable(
        context: Context,
        @ColorInt private val accent: Int
    ) : Drawable() {
        private val density = context.resources.displayMetrics.density
        private val strokePx = 2f * density
        private val w = (50f * density).roundToInt()
        private val h = (22f * density).roundToInt()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
        }
        private val rect = RectF()
        private var checked = false

        override fun isStateful(): Boolean = true

        override fun onStateChange(state: IntArray): Boolean {
            val nowChecked = android.R.attr.state_checked in state
            if (nowChecked != checked) {
                checked = nowChecked
                invalidateSelf()
                return true
            }
            return false
        }

        override fun getIntrinsicWidth(): Int = w
        override fun getIntrinsicHeight(): Int = h

        override fun draw(canvas: Canvas) {
            val b = bounds
            val inset = strokePx * 0.5f
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
            if (checked) {
                fillPaint.color = accent
                strokePaint.color = accent
            } else {
                fillPaint.color = Color.BLACK
                strokePaint.color = 0xFFB8B8B8.toInt()
            }
            canvas.drawRect(rect, fillPaint)
            canvas.drawRect(rect, strokePaint)
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            strokePaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            strokePaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    private fun buildSwitchThumb(context: Context): LayerDrawable {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()
        val thumb = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 0f
            setColor(Color.WHITE)
            setSize(dp(12f), dp(14f))
        }
        return LayerDrawable(arrayOf(thumb)).apply {
            setLayerInset(0, dp(3.5f), dp(4f), dp(3.5f), dp(4f))
        }
    }

    fun applyMetroSwitchCompat(sw: SwitchCompat, @ColorInt accent: Int = currentAccent()) {
        val d = sw.resources.displayMetrics.density
        sw.trackTintList = null
        sw.thumbTintList = null
        sw.switchMinWidth = (50f * d).roundToInt()
        sw.trackDrawable = WpToggleTrackDrawable(sw.context, accent)
        sw.thumbDrawable = buildSwitchThumb(sw.context)
        sw.showText = false
        sw.refreshDrawableState()
    }

    fun applyMetroPlatformSwitch(sw: Switch, @ColorInt accent: Int = currentAccent()) {
        val d = sw.resources.displayMetrics.density
        sw.trackTintList = null
        sw.thumbTintList = null
        sw.switchMinWidth = (50f * d).roundToInt()
        sw.trackDrawable = WpToggleTrackDrawable(sw.context, accent)
        sw.thumbDrawable = buildSwitchThumb(sw.context)
        sw.showText = false
        sw.refreshDrawableState()
    }
}
