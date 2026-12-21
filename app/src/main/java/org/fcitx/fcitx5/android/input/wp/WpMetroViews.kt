/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Authentic Windows Phone 8.1 / Windows 10 Mobile Metro UI component kit:
 * - Segoe UI font family (Light / Regular / Semibold)
 * - Hand-drawn MetroToggle (smooth sliding sharp rectangle switch + On/Off text)
 * - Hand-drawn MetroSlider (3dp accent track + sharp vertical white bar thumb)
 * - MetroPageHeader (uppercase micro-header + large Segoe Light title + back arrow)
 * - MetroSectionHeader, MetroHubItem, MetroRadioRow, MetroButton
 */
package org.fcitx.fcitx5.android.input.wp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import org.fcitx.fcitx5.android.R
import kotlin.math.roundToInt

/**
 * Open-source Selawik (Microsoft SIL OFL 1.1 Segoe UI replacement) + optional user-imported
 * local custom font (.ttf / .otf) loader for Metro UI and virtual keyboard keys.
 */
object WpMetroFonts {
    private const val FONT_DIR_NAME = "wp_custom_fonts"
    private const val CUSTOM_FONT_FILE = "custom_font.ttf"

    private var lightCache: Typeface? = null
    private var regularCache: Typeface? = null
    private var semiboldCache: Typeface? = null
    private var customCache: Typeface? = null
    private var customLoadedVersion: Int = -1

    fun customFontFile(context: Context): java.io.File {
        val dir = java.io.File(context.applicationContext.filesDir, FONT_DIR_NAME).apply { mkdirs() }
        return java.io.File(dir, CUSTOM_FONT_FILE)
    }

    fun hasCustomFont(context: Context): Boolean =
        customFontFile(context).let { it.exists() && it.length() > 1024L }

    fun importCustomFont(context: Context, uri: android.net.Uri): String? {
        val appCtx = context.applicationContext ?: context
        val dir = java.io.File(appCtx.filesDir, FONT_DIR_NAME).apply { mkdirs() }
        val tmp = java.io.File(dir, "custom_font.tmp")
        val ok = runCatching {
            appCtx.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (tmp.length() <= 1024L) return null
            // Validate font binary before accepting
            val parsed = Typeface.createFromFile(tmp)
            parsed != null && parsed != Typeface.DEFAULT
        }.getOrDefault(false)
        if (!ok) {
            runCatching { tmp.delete() }
            return null
        }
        val target = customFontFile(appCtx)
        runCatching { target.delete() }
        if (!tmp.renameTo(target)) {
            runCatching {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }.onFailure { return null }
        }
        var displayName = "custom_font.ttf"
        runCatching {
            appCtx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val n = c.getString(idx)
                        if (!n.isNullOrBlank()) displayName = n
                    }
                }
            }
        }
        customCache = null
        customLoadedVersion = -1
        val prefs = org.fcitx.fcitx5.android.data.prefs.AppPrefs.getInstance()
        prefs.internal.wpCustomFontName.setValue(displayName)
        prefs.keyboard.wpCustomFontEnabled.setValue(true)
        prefs.internal.wpCustomFontVersion.setValue(prefs.internal.wpCustomFontVersion.getValue() + 1)
        return displayName
    }

    fun clearCustomFont(context: Context) {
        val appCtx = context.applicationContext ?: context
        runCatching { customFontFile(appCtx).delete() }
        customCache = null
        customLoadedVersion = -1
        val prefs = org.fcitx.fcitx5.android.data.prefs.AppPrefs.getInstance()
        prefs.internal.wpCustomFontName.setValue("")
        prefs.keyboard.wpCustomFontEnabled.setValue(false)
        prefs.internal.wpCustomFontVersion.setValue(prefs.internal.wpCustomFontVersion.getValue() + 1)
    }

    private fun resolveCustomTypeface(context: Context): Typeface? {
        val prefs = runCatching { org.fcitx.fcitx5.android.data.prefs.AppPrefs.getInstance() }.getOrNull() ?: return null
        if (!prefs.keyboard.wpCustomFontEnabled.getValue()) return null
        val ver = prefs.internal.wpCustomFontVersion.getValue()
        if (customLoadedVersion == ver && customCache != null) return customCache
        val f = customFontFile(context)
        if (!f.exists() || f.length() <= 1024L) return null
        val loaded = runCatching { Typeface.createFromFile(f) }.getOrNull()
        customCache = loaded
        customLoadedVersion = ver
        return loaded
    }

    fun keyboardTypeface(context: Context): Typeface =
        resolveCustomTypeface(context) ?: regular(context)

    fun light(context: Context): Typeface =
        resolveCustomTypeface(context) ?: lightCache ?: runCatching {
            ResourcesCompat.getFont(context, R.font.selawik_light)
        }.getOrNull().also { lightCache = it } ?: Typeface.create("sans-serif-light", Typeface.NORMAL)

    fun regular(context: Context): Typeface =
        resolveCustomTypeface(context) ?: regularCache ?: runCatching {
            ResourcesCompat.getFont(context, R.font.selawik_regular)
        }.getOrNull().also { regularCache = it } ?: Typeface.create("sans-serif", Typeface.NORMAL)

    fun semibold(context: Context): Typeface =
        resolveCustomTypeface(context)?.let { Typeface.create(it, Typeface.BOLD) }
            ?: semiboldCache ?: runCatching {
                ResourcesCompat.getFont(context, R.font.selawik_semibold)
            }.getOrNull().also { semiboldCache = it } ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

/**
 * Hand-drawn Windows Phone 8.1 / W10M toggle switch:
 * Sharp 46x20dp rectangle track (accent fill when ON, hollow outline when OFF) + smooth sliding white bar.
 */
@SuppressLint("ViewConstructor")
class WpMetroToggle(
    context: Context,
    @ColorInt private var accent: Int = WpMetroStyle.currentAccent()
) : View(context) {

    var onChanged: ((Boolean) -> Unit)? = null
    private var checked = false
    private var travel = 0f
    private var animator: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        isClickable = true
        setOnClickListener {
            setChecked(!checked, animated = true)
            onChanged?.invoke(checked)
        }
        WpMetroTilt.attach(this, maxTiltDeg = 4f, pressScale = 0.96f)
    }

    fun isChecked(): Boolean = checked

    fun setAccent(@ColorInt color: Int) {
        accent = color
        invalidate()
    }

    fun setChecked(value: Boolean, animated: Boolean = false) {
        if (checked == value && animator == null) {
            travel = if (value) 1f else 0f
            invalidate()
            return
        }
        checked = value
        animator?.cancel()
        val target = if (value) 1f else 0f
        if (!animated) {
            animator = null
            travel = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(travel, target).apply {
            duration = 140L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                travel = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animator = null
                }
            })
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        setMeasuredDimension(
            resolveSize((48f * d).roundToInt(), widthMeasureSpec),
            resolveSize((22f * d).roundToInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val border = 2f * d
        val trackW = (46f * d).coerceAtMost(width.toFloat())
        val trackH = (20f * d).coerceAtMost(height.toFloat())
        val left = (width - trackW) / 2f
        val top = (height - trackH) / 2f

        paint.style = Paint.Style.FILL
        paint.color = ColorUtils.blendARGB(Color.BLACK, accent, travel)
        canvas.drawRect(left, top, left + trackW, top + trackH, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = border
        paint.color = ColorUtils.blendARGB(0xFFA8A8A8.toInt(), accent, travel)
        canvas.drawRect(
            left + border / 2f,
            top + border / 2f,
            left + trackW - border / 2f,
            top + trackH - border / 2f,
            paint
        )

        val inset = border * 1.85f
        val barW = 12f * d
        val runway = (trackW - inset * 2f - barW).coerceAtLeast(0f)
        val barLeft = left + inset + runway * travel
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRect(barLeft, top + inset, barLeft + barW, top + trackH - inset, paint)
    }
}

/**
 * Hand-drawn Windows Phone / W10M flat slider:
 * Thin 3dp horizontal track filled with accent to thumb + crisp 10x24dp vertical white rectangle thumb.
 */
@SuppressLint("ViewConstructor")
class WpMetroSlider(
    context: Context,
    @ColorInt private var accent: Int = WpMetroStyle.currentAccent()
) : View(context) {

    var onValueChanged: ((Float) -> Unit)? = null
    var onValueCommitted: ((Float) -> Unit)? = null

    var value: Float = 0f
        set(v) {
            val clamped = v.coerceIn(0f, 1f)
            if (clamped == field) return
            field = clamped
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var draggingThumb = false
    private var grabOffsetX = 0f

    fun setAccent(@ColorInt color: Int) {
        accent = color
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            (40f * d).roundToInt()
        )
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val trackH = 3f * d
        val baseThumbW = 10f * d
        val drawThumbW = if (draggingThumb) 12f * d else baseThumbW
        val drawThumbH = if (draggingThumb) 26f * d else 24f * d
        val left = baseThumbW / 2f
        val right = width - baseThumbW / 2f
        val cy = height / 2f
        val x = left + (right - left) * value

        paint.color = 0xFF333333.toInt()
        canvas.drawRect(left, cy - trackH / 2f, right, cy + trackH / 2f, paint)

        paint.color = accent
        canvas.drawRect(left, cy - trackH / 2f, x, cy + trackH / 2f, paint)

        paint.color = Color.WHITE
        canvas.drawRect(x - drawThumbW / 2f, cy - drawThumbH / 2f, x + drawThumbW / 2f, cy + drawThumbH / 2f, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        val baseThumbW = 10f * d
        val left = baseThumbW / 2f
        val right = width - baseThumbW / 2f
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (right <= left) return false
                val thumbX = left + (right - left) * value
                val grabHalfW = 24f * d
                if (kotlin.math.abs(event.x - thumbX) > grabHalfW) {
                    // Touch landed on empty track — do not jump thumb; let parent ScrollView scroll vertically
                    draggingThumb = false
                    return false
                }
                draggingThumb = true
                grabOffsetX = event.x - thumbX
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!draggingThumb) return false
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromX(event.x - grabOffsetX)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!draggingThumb) return false
                draggingThumb = false
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    onValueCommitted?.invoke(value)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateFromX(touchX: Float) {
        val thumbW = 10f * resources.displayMetrics.density
        val left = thumbW / 2f
        val right = width - thumbW / 2f
        if (right <= left) return
        val next = ((touchX - left) / (right - left)).coerceIn(0f, 1f)
        if (next != value) {
            value = next
            onValueChanged?.invoke(next)
        }
    }
}

/**
 * Factory builders for cohesive AMOLED pure-black Windows Phone / W10M Settings screens.
 */
object WpMetroViews {

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).roundToInt()

    fun pressHighlight(@ColorInt accent: Int): StateListDrawable = StateListDrawable().apply {
        addState(
            intArrayOf(android.R.attr.state_pressed),
            ColorDrawable(ColorUtils.setAlphaComponent(accent, 52))
        )
        addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
    }

    /**
     * Authentic WP8.1 / W10M page header: small uppercase eyebrow + optional back arrow + huge Segoe UI Light title.
     */
    fun pageHeader(
        context: Context,
        eyebrow: String,
        title: String,
        @ColorInt accent: Int = WpMetroStyle.currentAccent(),
        onBack: (() -> Unit)? = null
    ): LinearLayout {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(context, 20), dp(context, 14), dp(context, 20), dp(context, 10))
        }
        box.addView(TextView(context).apply {
            text = eyebrow.uppercase()
            textSize = 11.5f
            letterSpacing = 0.08f
            typeface = WpMetroFonts.semibold(context)
            setTextColor(accent)
            includeFontPadding = false
        })

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 4), 0, 0)
        }
        if (onBack != null) {
            val back = ImageView(context).apply {
                setImageResource(R.drawable.ic_baseline_arrow_back_24)
                setColorFilter(Color.WHITE)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(context, 4), dp(context, 6), dp(context, 10), dp(context, 6))
                background = pressHighlight(accent)
                setOnClickListener { onBack() }
            }
            WpMetroTilt.attach(back, maxTiltDeg = 6f, pressScale = 0.94f)
            row.addView(back, LinearLayout.LayoutParams(dp(context, 38), dp(context, 40)).apply {
                marginEnd = dp(context, 4)
            })
        }

        val titleTv = TextView(context).apply {
            text = title
            textSize = if (onBack == null) 36f else 30f
            typeface = WpMetroFonts.light(context)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        }
        row.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(row)

        // Subtle WP entrance slide-up fade
        box.translationY = dp(context, 12).toFloat()
        box.alpha = 0f
        box.animate().translationY(0f).alpha(1f).setDuration(220L)
            .setInterpolator(DecelerateInterpolator()).start()
        return box
    }

    /** Clean accent section header with generous WP vertical breathing room. */
    fun sectionHeader(
        context: Context,
        title: String,
        @ColorInt accent: Int = WpMetroStyle.currentAccent(),
        topMarginDp: Int = 22
    ): TextView = TextView(context).apply {
        text = title
        textSize = 14f
        typeface = WpMetroFonts.semibold(context)
        setTextColor(accent)
        setPadding(0, dp(context, topMarginDp), 0, dp(context, 8))
    }

    /** Classic WP Metro Settings Hub row: accent outline icon + large Light title + concise grey subtitle. */
    fun hubItem(
        context: Context,
        @DrawableRes iconRes: Int,
        title: String,
        subtitle: String,
        @ColorInt accent: Int = WpMetroStyle.currentAccent(),
        onClick: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            background = pressHighlight(accent)
            setPadding(dp(context, 4), dp(context, 13), dp(context, 4), dp(context, 13))
            setOnClickListener { onClick() }
        }
        WpMetroTilt.attach(row, maxTiltDeg = 3.2f, pressScale = 0.985f)

        val icon = ImageView(context).apply {
            ContextCompat.getDrawable(context, iconRes)?.mutate()?.let { d ->
                // Authentic Windows 10 Mobile Dark Mode Settings: crisp pure-white thin wireframe icons
                d.setTint(Color.WHITE)
                setImageDrawable(d)
            }
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(context, 28), dp(context, 28)).apply {
            marginEnd = dp(context, 16)
        })

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        textCol.addView(TextView(context).apply {
            text = title
            textSize = 21f
            typeface = WpMetroFonts.light(context)
            setTextColor(Color.WHITE)
            includeFontPadding = false
        })
        textCol.addView(TextView(context).apply {
            text = subtitle
            textSize = 12.5f
            typeface = WpMetroFonts.regular(context)
            setTextColor(0xFF909090.toInt())
            setPadding(0, dp(context, 3), 0, 0)
        })
        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    /**
     * W10M authentic ToggleSwitch row: title + optional summary, then ToggleSwitch + explicit "开 / 关" state text.
     */
    fun toggleRow(
        context: Context,
        title: String,
        summary: String? = null,
        initial: Boolean,
        @ColorInt accent: Int = WpMetroStyle.currentAccent(),
        onChanged: (Boolean) -> Unit
    ): Pair<LinearLayout, WpMetroToggle> {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 10), 0, dp(context, 12))
        }
        container.addView(TextView(context).apply {
            text = title
            textSize = 16f
            typeface = WpMetroFonts.regular(context)
            setTextColor(Color.WHITE)
        })
        if (!summary.isNullOrEmpty()) {
            container.addView(TextView(context).apply {
                text = summary
                textSize = 12.5f
                typeface = WpMetroFonts.regular(context)
                setTextColor(0xFF909090.toInt())
                setPadding(0, dp(context, 2), 0, dp(context, 8))
            })
        } else {
            container.addView(View(context), LinearLayout.LayoutParams(1, dp(context, 6)))
        }

        val switchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val onLabel = WpL10n.t(context, "开", "On")
        val offLabel = WpL10n.t(context, "关", "Off")
        val stateLabel = TextView(context).apply {
            text = if (initial) onLabel else offLabel
            textSize = 14f
            typeface = WpMetroFonts.regular(context)
            setTextColor(if (initial) Color.WHITE else 0xFF9A9A9A.toInt())
            setPadding(dp(context, 12), 0, 0, 0)
        }
        val toggle = WpMetroToggle(context, accent).apply {
            setChecked(initial, animated = false)
            this.onChanged = { now ->
                stateLabel.text = if (now) onLabel else offLabel
                stateLabel.setTextColor(if (now) Color.WHITE else 0xFF9A9A9A.toInt())
                onChanged(now)
            }
        }
        switchRow.addView(toggle)
        switchRow.addView(stateLabel)
        switchRow.setOnClickListener { toggle.performClick() }
        container.addView(switchRow)
        return container to toggle
    }

    /** Flat sharp-cornered Metro button (accent solid fill or 2dp white border outline). */
    fun button(
        context: Context,
        text: String,
        filled: Boolean = true,
        @ColorInt accent: Int = WpMetroStyle.currentAccent(),
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        this.text = text
        textSize = 14.5f
        typeface = WpMetroFonts.semibold(context)
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 0f
            if (filled) {
                setColor(accent)
            } else {
                setColor(0xFF141414.toInt())
                setStroke(dp(context, 2), 0xFF777777.toInt())
            }
        }
        setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10))
        WpMetroTilt.attach(this, maxTiltDeg = 4.5f, pressScale = 0.96f)
        setOnClickListener { onClick() }
    }

    /** Authentic WP radio marker drawable (hollow circle OFF, accent ring + solid dot ON). */
    fun radioMarkerDrawable(context: Context, @ColorInt accent: Int, selected: Boolean): android.graphics.drawable.Drawable {
        val d = context.resources.displayMetrics.density
        val ring = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke((2f * d).roundToInt(), if (selected) accent else 0xFF888888.toInt())
        }
        if (!selected) return ring
        val dot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
        }
        val inset = (5f * d).roundToInt()
        return android.graphics.drawable.LayerDrawable(arrayOf(ring, dot)).apply {
            setLayerInset(1, inset, inset, inset, inset)
        }
    }

    /** Slider row with title + accent live value text + hand-drawn WpMetroSlider. */
    fun sliderRow(
        context: Context,
        title: String,
        minVal: Int,
        maxVal: Int,
        initialVal: Int,
        unit: String,
        @ColorInt accent: Int = WpMetroStyle.currentAccent(),
        valueFormatter: ((Int) -> String)? = null,
        onLiveChange: (Int) -> Unit,
        onCommit: (Int) -> Unit = onLiveChange
    ): Triple<LinearLayout, WpMetroSlider, TextView> {
        fun fmt(v: Int) = valueFormatter?.invoke(v) ?: "$v$unit"
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 8), 0, dp(context, 8))
        }
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(TextView(context).apply {
            text = title
            textSize = 15f
            typeface = WpMetroFonts.regular(context)
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val valTv = TextView(context).apply {
            text = fmt(initialVal)
            textSize = 14f
            typeface = WpMetroFonts.semibold(context)
            setTextColor(accent)
        }
        top.addView(valTv)
        box.addView(top)

        val span = (maxVal - minVal).coerceAtLeast(1)
        val slider = WpMetroSlider(context, accent).apply {
            value = ((initialVal - minVal).toFloat() / span).coerceIn(0f, 1f)
            onValueChanged = { frac ->
                val v = (minVal + (frac * span).roundToInt()).coerceIn(minVal, maxVal)
                valTv.text = fmt(v)
                onLiveChange(v)
            }
            onValueCommitted = { frac ->
                val v = (minVal + (frac * span).roundToInt()).coerceIn(minVal, maxVal)
                valTv.text = fmt(v)
                onCommit(v)
            }
        }
        box.addView(slider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return Triple(box, slider, valTv)
    }
}
