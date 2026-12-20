/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Windows 10 Mobile virtual precision pointing stick with customizable border/dot radii,
 * detent haptic feel, and extending directional polyline arrow feedback.
 */
package org.fcitx.fcitx5.android.input.wp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import org.fcitx.fcitx5.android.data.InputFeedbacks
import kotlin.math.hypot

@SuppressLint("ViewConstructor")
class CaretJoystickView(
    context: Context,
    @ColorInt private var groundColor: Int,
    @ColorInt private var faceColor: Int,
    @ColorInt private var dotColor: Int
) : View(context) {

    /** Horizontal caret delta (negative = left). Returns actual steps moved. */
    var onDragHorizontal: ((Int) -> Int)? = null

    /** Vertical caret delta (negative = up). Returns actual lines moved. */
    var onDragVertical: ((Int) -> Int)? = null

    /** Called when the user quickly double-taps the center dot (e.g. Select All text). */
    var onDoubleTap: (() -> Unit)? = null

    /** Callback driving the full-keyboard 4-way chevron & tether overlay. */
    var onIndicatorUpdate: ((
        held: Boolean,
        engaged: Boolean,
        haloPx: Float,
        dotPx: Float,
        offsetX: Float,
        offsetY: Float,
        vertical: Boolean,
        direction: Int,
        tier: Int,
        tierProgress: Float
    ) -> Unit)? = null

    /** Called on a discrete cursor step or tier shift: (sign: +1 outward / -1 inward, strong: tier shift). */
    var onStepMoved: ((Int, Boolean) -> Unit)? = null

    /** Returns the current single-arrow ring distance in px so Stage 2 triggers strictly beyond it. */
    var singleArrowRingPxProvider: (() -> Float)? = null

    private var stage2ExtraDp: Float = DEFAULT_STAGE2_EXTRA_DP

    fun setStage2ExtraDp(extraDp: Float) {
        stage2ExtraDp = extraDp.coerceIn(4f, 44f)
    }

    private var baseMetricPx = 0f
    private var haloRatio = DEFAULT_HALO
    private var dotRatio = DEFAULT_DOT
    private var touchRatio = DEFAULT_TOUCH
    private var held = false
    private var fromX = 0f
    private var fromY = 0f
    private var offsetX = 0f
    private var offsetY = 0f
    private var lastFrame = 0L
    private var dotPulseStartMs = 0L
    private var lastTickFeedbackMs = 0L
    private var downTimeMs = 0L
    private var lastTapUpMs = 0L
    private var lastTypingEventMs = 0L
    private var maxDragDistPx = 0f
    private var everEngaged = false

    /**
     * W10M DisableTimeCaret (300ms): temporarily inhibits accidental pointing-stick triggers
     * immediately after typing normal keys (e.g. fast thumb rollover across z / x / ,).
     */
    fun notifyTypingKeyEvent() {
        lastTypingEventMs = SystemClock.uptimeMillis()
    }

    private fun isBlockedByTypingGuard(): Boolean {
        if (held || lastTypingEventMs == 0L) return false
        return (SystemClock.uptimeMillis() - lastTypingEventMs) < TYPING_GUARD_MS
    }

    private val pace = CaretRate()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val ticker = object : Runnable {
        override fun run() {
            if (!held) return
            val now = SystemClock.uptimeMillis()
            val elapsed = (now - lastFrame).coerceIn(0L, MAX_FRAME_MS)
            lastFrame = now
            advance(elapsed / 1000f)
            if ((now - dotPulseStartMs) < DOT_PULSE_MS) {
                invalidate()
            }
            postOnAnimation(this)
        }
    }

    fun setColors(
        @ColorInt ground: Int,
        @ColorInt face: Int,
        @ColorInt dot: Int
    ) {
        groundColor = ground
        faceColor = face
        dotColor = dot
        invalidate()
    }

    fun setGeometry(metricPx: Float, haloFrac: Float, dotFrac: Float, touchFrac: Float = DEFAULT_TOUCH) {
        val clampedHalo = haloFrac.coerceIn(0.22f, 0.48f)
        val clampedDot = dotFrac.coerceIn(0.07f, (clampedHalo * 0.62f).coerceAtLeast(0.08f))
        val clampedTouch = touchFrac.coerceIn(0.25f, 0.75f)
        if (metricPx == baseMetricPx && clampedHalo == haloRatio &&
            clampedDot == dotRatio && clampedTouch == touchRatio
        ) return
        if (metricPx > 0f) baseMetricPx = metricPx
        haloRatio = clampedHalo
        dotRatio = clampedDot
        touchRatio = clampedTouch
        invalidate()
    }

    private fun faceRatio(): Float {
        // Keep the grey disc harmoniously framed between the center dot and the outer border ring
        val ideal = haloRatio * 0.64f
        val minFace = dotRatio * 1.38f
        val maxFace = haloRatio - 0.045f
        return ideal.coerceIn(minFace.coerceAtMost(maxFace), maxFace)
    }

    // W10M FontSizeCaretCenter (5.33pt) -> FontSizeCaretCenterExpanded (10.67pt)
    private fun dotHeldRatio(): Float = (dotRatio * 1.65f).coerceAtMost(faceRatio() * 0.96f)

    private fun touchRadiusPx(): Float = baseMetricPx * touchRatio

    fun desiredSidePx(): Int = (baseMetricPx * maxOf(touchRatio, haloRatio) * 2f).toInt().coerceAtLeast(1)

    fun isPointInsideTouchCircle(localX: Float, localY: Float): Boolean {
        if (baseMetricPx <= 0f || visibility != VISIBLE) return false
        if (isBlockedByTypingGuard()) return false
        return hypot(localX - width / 2f, localY - height / 2f) <= touchRadiusPx()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!isPointInsideTouchCircle(event.x, event.y)) return false
                val now = SystemClock.uptimeMillis()
                held = true
                fromX = event.rawX
                fromY = event.rawY
                offsetX = 0f
                offsetY = 0f
                downTimeMs = now
                maxDragDistPx = 0f
                everEngaged = false
                pace.release()
                lastFrame = now
                parent?.requestDisallowInterceptTouchEvent(true)
                InputFeedbacks.caretDetentFeedback(
                    this,
                    kind = InputFeedbacks.CaretHapticKind.HoldActivate,
                    vertical = false,
                    direction = 0
                )
                notifyOverlay()
                postOnAnimation(ticker)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!held) return false
                offsetX = event.rawX - fromX
                offsetY = event.rawY - fromY
                val dragDist = hypot(offsetX, offsetY)
                if (dragDist > maxDragDistPx) maxDragDistPx = dragDist
                // Evaluate immediately on finger movement so detent steps feel instant & crisp
                val now = SystemClock.uptimeMillis()
                val elapsed = (now - lastFrame).coerceIn(0L, MAX_FRAME_MS)
                lastFrame = now
                advance(elapsed / 1000f)
                if (pace.engaged) everEngaged = true
                notifyOverlay()
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!held) return false
                val now = SystemClock.uptimeMillis()
                val slopPx = TAP_SLOP_DP * resources.displayMetrics.density
                val isQuickTap = !everEngaged &&
                    maxDragDistPx <= slopPx &&
                    (now - downTimeMs) <= MAX_TAP_DURATION_MS
                release()
                if (isQuickTap) {
                    if (lastTapUpMs > 0L && (now - lastTapUpMs) <= DOUBLE_TAP_WINDOW_MS) {
                        lastTapUpMs = 0L
                        InputFeedbacks.caretDetentFeedback(
                            this,
                            kind = InputFeedbacks.CaretHapticKind.TierUpshift,
                            vertical = false,
                            direction = 0
                        )
                        onDoubleTap?.invoke()
                    } else {
                        lastTapUpMs = now
                    }
                } else {
                    lastTapUpMs = 0L
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (!held) return false
                lastTapUpMs = 0L
                release()
                return true
            }
        }
        return false
    }

    fun cancelActiveGesture() {
        if (held) release()
    }

    private fun release() {
        held = false
        offsetX = 0f
        offsetY = 0f
        pace.release()
        removeCallbacks(ticker)
        parent?.requestDisallowInterceptTouchEvent(false)
        onIndicatorUpdate?.invoke(false, false, 0f, 0f, 0f, 0f, false, 0, 0, 0f)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(ticker)
        if (held) {
            held = false
            onIndicatorUpdate?.invoke(false, false, 0f, 0f, 0f, 0f, false, 0, 0, 0f)
        }
    }

    private fun notifyOverlay() {
        val haloPx = baseMetricPx * haloRatio
        val dotPx = baseMetricPx * (if (held) dotHeldRatio() else dotRatio)
        onIndicatorUpdate?.invoke(
            held,
            held && pace.engaged,
            haloPx,
            dotPx,
            offsetX,
            offsetY,
            pace.vertical,
            pace.activeDirection,
            pace.tier,
            pace.tierProgress
        )
    }

    private fun advance(seconds: Float) {
        val density = resources.displayMetrics.density
        val ringDp = (singleArrowRingPxProvider?.invoke() ?: (CaretArrowOverlayView.DEFAULT_BASE_RING_DP * density)) / density
        val fastThresholdDp = (ringDp + stage2ExtraDp).coerceAtLeast(CaretRate.DEAD_DP + 16f)

        val result = pace.update(offsetX / density, offsetY / density, seconds, fastThresholdDp)
        val now = SystemClock.uptimeMillis()

        // Tier shift feedback (e.g., Stage 2 -> Stage 1 downshift) even when steps == 0
        if (result.tierChanged && result.steps == 0 && result.currentTier > 0) {
            val upshift = result.currentTier > result.previousTier
            dotPulseStartMs = now
            lastTickFeedbackMs = now
            InputFeedbacks.caretDetentFeedback(
                this,
                kind = if (upshift) InputFeedbacks.CaretHapticKind.TierUpshift else InputFeedbacks.CaretHapticKind.TierDownshift,
                vertical = pace.vertical,
                direction = pace.activeDirection
            )
            onStepMoved?.invoke(if (upshift) 1 else -1, true)
            notifyOverlay()
            invalidate()
            return
        }

        if (result.steps == 0) {
            if (held) notifyOverlay()
            return
        }

        val moved = (if (pace.vertical) onDragVertical else onDragHorizontal)?.invoke(result.steps) ?: 0
        val strongShift = result.tierChanged && result.currentTier >= 2
        if (moved == 0) {
            if (strongShift) {
                dotPulseStartMs = now
                lastTickFeedbackMs = now + 85L
                InputFeedbacks.caretDetentFeedback(
                    this,
                    kind = InputFeedbacks.CaretHapticKind.TierUpshift,
                    vertical = pace.vertical,
                    direction = pace.activeDirection
                )
                onStepMoved?.invoke(1, true)
                invalidate()
            }
            pace.stalled()
            notifyOverlay()
            return
        }

        dotPulseStartMs = now
        val minGap = if (result.currentTier >= 2) MIN_FAST_TICK_FEEDBACK_MS else MIN_TICK_FEEDBACK_MS
        if (result.tierChanged || (now - lastTickFeedbackMs) >= minGap) {
            // Give the two-beat TierUpshift waveform 85ms to complete before rapid Stage-2 FastStep ticks take over
            lastTickFeedbackMs = if (strongShift) now + 85L else now
            val kind = when {
                strongShift -> InputFeedbacks.CaretHapticKind.TierUpshift
                result.currentTier >= 2 -> InputFeedbacks.CaretHapticKind.FastStep
                else -> InputFeedbacks.CaretHapticKind.SlowStep
            }
            InputFeedbacks.caretDetentFeedback(
                this,
                kind = kind,
                vertical = pace.vertical,
                direction = pace.activeDirection
            )
        }
        onStepMoved?.invoke(1, strongShift)
        notifyOverlay()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (baseMetricPx <= 0f) return
        val cx = width / 2f
        val cy = height / 2f

        val haloR = baseMetricPx * haloRatio
        val faceR = baseMetricPx * faceRatio()
        val pulseElapsed = SystemClock.uptimeMillis() - dotPulseStartMs
        val pulseBoost = if (held && pulseElapsed in 0L until DOT_PULSE_MS) {
            val t = 1f - (pulseElapsed.toFloat() / DOT_PULSE_MS.toFloat())
            t * t * 0.18f
        } else {
            0f
        }
        val dotR = baseMetricPx * (if (held) dotHeldRatio() * (1f + pulseBoost) else dotRatio)

        // 1. Outer border ring in keyboard ground color carving circular space from adjacent keys
        paint.color = groundColor
        canvas.drawCircle(cx, cy, haloR, paint)

        // 2. Inner disc in key surface color, subtly sinking toward ground while held
        paint.color = if (held) {
            ColorUtils.blendARGB(faceColor, groundColor, 0.34f)
        } else {
            faceColor
        }
        canvas.drawCircle(cx, cy, faceR, paint)

        // 3. When idle, draw the center dot inside the ring; while held, the overlay draws
        //    the glowing center anchor seamlessly fused with the extending tether line.
        if (!held) {
            paint.color = dotColor
            canvas.drawCircle(cx, cy, dotR, paint)
        }
    }

    companion object {
        const val DEFAULT_HALO = 0.36f
        const val DEFAULT_DOT = 0.11f
        const val DEFAULT_TOUCH = 0.48f
        const val DEFAULT_STAGE2_EXTRA_DP = 18f
        const val MAX_FRAME_MS = 64L
        private const val DOT_PULSE_MS = 110L
        private const val MIN_TICK_FEEDBACK_MS = 68L
        private const val MIN_FAST_TICK_FEEDBACK_MS = 52L
        private const val TAP_SLOP_DP = 10f
        private const val MAX_TAP_DURATION_MS = 260L
        private const val DOUBLE_TAP_WINDOW_MS = 320L
        // W10M FingerKB\Options DisableTimeCaret = 300ms
        private const val TYPING_GUARD_MS = 300L
    }
}
