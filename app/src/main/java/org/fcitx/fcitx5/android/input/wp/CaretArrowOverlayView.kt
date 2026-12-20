/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Full-keyboard overlay replicating the classic Windows 10 Mobile cursor-stick visuals:
 * - Holding the dot immediately reveals four bold directional chevron arrowheads (^ v < >) around it.
 * - Stage 1 (slow): dragging toward a direction connects a luminous accent tether line from the dot
 *   center straight to that directional chevron.
 * - Stage 2 (fast): pushing further snaps past a tactile notch and pops a second lead chevron in
 *   front of the first (double arrowhead >> / << / ^^ / vv) for rapid cursor travel.
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.pow

class CaretArrowOverlayView(context: Context) : View(context) {

    private var held = false
    private var engaged = false
    private var originX = 0f
    private var originY = 0f
    private var dotRadiusPx = 0f
    private var haloRadiusPx = 0f
    private var rawOffsetX = 0f
    private var rawOffsetY = 0f
    private var dirX = 0f
    private var dirY = 0f
    private var tier = 0 // 0 = center, 1 = single-arrow slow, 2 = double-arrow fast
    private var tierProgress = 0f
    private var darkKeyboard = true
    private var baseRingDp = DEFAULT_BASE_RING_DP
    private var appearDurationMs = DEFAULT_APPEAR_DURATION_MS
    private var arrowSizeDp = DEFAULT_ARROW_SIZE_DP
    private var arrowStrokeDp = DEFAULT_ARROW_STROKE_DP
    private var arrowCornerRadiusDp = DEFAULT_ARROW_CORNER_DP
    private var arrowOutlineEnabled = false

    // Smooth tether extension & outer Stage-2 double-arrow reveal state
    // Note: all 4 primary directional chevrons stay strictly anchored at baseRing (never pushed outward).
    private var displayedReachPx = 0f
    private var targetReachPx = 0f
    private var secondChevronAlpha = 0f // animates 0..1 when materializing the 2nd chevron OUTSIDE the stationary arrow

    private var appearStartMs = 0L
    private var lastAnimMs = 0L
    private var pulseStartMs = 0L
    private var pulseSign = 1
    private var pulseStrong = false
    private var animating = false

    @ColorInt
    private var accentColor: Int = WpJoystickColorMode.THINKPAD_RED

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val chevronPath = Path()

    private val animFrame = object : Runnable {
        override fun run() {
            if (!held) {
                animating = false
                return
            }
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastAnimMs).coerceIn(1L, 48L)) / 1000f
            lastAnimMs = now

            // Fast crisp spring chase for tether & in-place double-arrow fade-in
            val alpha = 1f - 0.0002f.pow(dt)
            displayedReachPx += (targetReachPx - displayedReachPx) * alpha
            val targetSecond = if (engaged && tier >= 2) 1f else 0f
            secondChevronAlpha += (targetSecond - secondChevronAlpha) * alpha

            val stillChasing = (engaged && abs(targetReachPx - displayedReachPx) > 0.35f) ||
                abs(targetSecond - secondChevronAlpha) > 0.02f
            val stillPulsing = (now - pulseStartMs) < PULSE_DURATION_MS
            val stillAppearing = appearDurationMs > 0L && (now - appearStartMs) < appearDurationMs

            invalidate()
            if (stillChasing || stillPulsing || stillAppearing) {
                postOnAnimation(this)
            } else {
                displayedReachPx = targetReachPx
                secondChevronAlpha = targetSecond
                animating = false
            }
        }
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setThemeStyle(@ColorInt color: Int, isDarkKeyboard: Boolean) {
        if (accentColor == color && darkKeyboard == isDarkKeyboard) return
        accentColor = color
        darkKeyboard = isDarkKeyboard
        if (held) invalidate()
    }

    fun setArrowGeometry(
        ringDistanceDp: Float,
        popOutDurationMs: Long,
        sizeDp: Float = DEFAULT_ARROW_SIZE_DP,
        strokeDp: Float = DEFAULT_ARROW_STROKE_DP,
        cornerRadiusDp: Float = DEFAULT_ARROW_CORNER_DP,
        outlineEnabled: Boolean = false
    ) {
        val clampedRing = ringDistanceDp.coerceIn(24f, 80f)
        val clampedDur = popOutDurationMs.coerceIn(0L, 500L)
        val clampedSize = sizeDp.coerceIn(6f, 24f)
        val clampedStroke = strokeDp.coerceIn(1.0f, 6.0f)
        val clampedCorner = cornerRadiusDp.coerceIn(0f, 4.0f)
        if (baseRingDp == clampedRing &&
            appearDurationMs == clampedDur &&
            arrowSizeDp == clampedSize &&
            arrowStrokeDp == clampedStroke &&
            arrowCornerRadiusDp == clampedCorner &&
            arrowOutlineEnabled == outlineEnabled
        ) return
        baseRingDp = clampedRing
        appearDurationMs = clampedDur
        arrowSizeDp = clampedSize
        arrowStrokeDp = clampedStroke
        arrowCornerRadiusDp = clampedCorner
        arrowOutlineEnabled = outlineEnabled
        applyChevronCornerStyle()
        if (held) invalidate()
    }

    /** Returns the effective single-arrow ring radius in px for any anchor point so trigger logic matches visuals 1:1. */
    fun computeEffectiveRingPx(cx: Float, cy: Float, haloPx: Float): Float {
        val density = resources.displayMetrics.density
        val minClear = haloPx + 6f * density
        val ideal = maxOf(minClear, baseRingDp * density)
        if (width <= 0 || height <= 0) return ideal
        val bottomRoom = (height - cy - 10f * density).coerceAtLeast(minClear)
        val topRoom = (cy - 10f * density).coerceAtLeast(minClear)
        val leftRoom = (cx - 10f * density).coerceAtLeast(minClear)
        val rightRoom = (width - cx - 10f * density).coerceAtLeast(minClear)
        val minRoom = minOf(bottomRoom, topRoom, leftRoom, rightRoom)
        return ideal.coerceAtMost(minRoom).coerceAtLeast(minClear)
    }

    private fun applyChevronCornerStyle() {
        val density = resources.displayMetrics.density
        val cornerPx = arrowCornerRadiusDp * density
        val cap = if (arrowCornerRadiusDp <= 0.05f) Paint.Cap.BUTT else Paint.Cap.ROUND
        val join = if (arrowCornerRadiusDp <= 0.05f) Paint.Join.MITER else Paint.Join.ROUND
        val effect = if (cornerPx > 0.2f) CornerPathEffect(cornerPx) else null
        chevronPaint.strokeCap = cap
        chevronPaint.strokeJoin = join
        chevronPaint.pathEffect = effect
        outlinePaint.strokeCap = cap
        outlinePaint.strokeJoin = join
        outlinePaint.pathEffect = effect
        linePaint.strokeCap = cap
    }

    fun updateIndicator(
        isHeld: Boolean,
        isEngaged: Boolean,
        cx: Float,
        cy: Float,
        haloPx: Float,
        dotPx: Float,
        dxPx: Float,
        dyPx: Float,
        vertical: Boolean,
        direction: Int,
        activeTier: Int,
        progressToNext: Float
    ) {
        val wasHeld = held
        val wasEngaged = engaged
        val prevDirX = dirX
        val prevDirY = dirY

        held = isHeld
        if (!held) {
            engaged = false
            tier = 0
            tierProgress = 0f
            secondChevronAlpha = 0f
            stopAnim()
            displayedReachPx = 0f
            targetReachPx = 0f
            invalidate()
            return
        }

        originX = cx
        originY = cy
        haloRadiusPx = haloPx
        dotRadiusPx = dotPx
        rawOffsetX = dxPx
        rawOffsetY = dyPx

        if (!wasHeld) {
            appearStartMs = SystemClock.uptimeMillis()
        }

        engaged = isEngaged && direction != 0 && activeTier > 0
        if (engaged) {
            if (vertical) {
                dirX = 0f
                dirY = if (direction < 0) -1f else 1f
            } else {
                dirX = if (direction < 0) -1f else 1f
                dirY = 0f
            }
            tier = activeTier
            tierProgress = progressToNext.coerceIn(0f, 1f)

            val baseRing = computeBaseRingPx()
            // Tether extends from dot center right up to the stationary anchored arrow at baseRing
            targetReachPx = baseRing

            if (!wasEngaged || prevDirX != dirX || prevDirY != dirY) {
                displayedReachPx = (baseRing * 0.45f).coerceAtLeast(dotRadiusPx)
                secondChevronAlpha = 0f
            }
        } else {
            dirX = 0f
            dirY = 0f
            tier = 0
            tierProgress = 0f
            targetReachPx = 0f
            displayedReachPx = 0f
        }

        ensureAnimating()
        invalidate()
    }

    /**
     * Triggers a tactile visual snap/kick along the active axis when a step or tier shift fires.
     * [strong] is true when crossing between Stage 1 (single-arrow) and Stage 2 (double-arrow).
     */
    fun pulseDetent(stepSign: Int = 1, strong: Boolean = false) {
        pulseSign = if (stepSign >= 0) 1 else -1
        pulseStrong = strong
        pulseStartMs = SystemClock.uptimeMillis()
        ensureAnimating()
        invalidate()
    }

    fun clear() {
        if (!held && !animating) return
        held = false
        engaged = false
        tier = 0
        secondChevronAlpha = 0f
        stopAnim()
        displayedReachPx = 0f
        targetReachPx = 0f
        invalidate()
    }

    private fun ensureAnimating() {
        if (animating) return
        animating = true
        lastAnimMs = SystemClock.uptimeMillis()
        postOnAnimation(animFrame)
    }

    private fun stopAnim() {
        animating = false
        removeCallbacks(animFrame)
    }

    private fun computeBaseRingPx(): Float = computeEffectiveRingPx(originX, originY, haloRadiusPx)

    override fun onDraw(canvas: Canvas) {
        if (!held || width <= 0 || height <= 0) return

        val density = resources.displayMetrics.density
        val now = SystemClock.uptimeMillis()
        applyChevronCornerStyle()

        // Fast radial burst-out animation from the center dot with a subtle crisp overshoot
        val appearT = if (appearDurationMs <= 0L) {
            1f
        } else {
            val appearElapsed = (now - appearStartMs).coerceAtLeast(0L)
            (appearElapsed.toFloat() / appearDurationMs.toFloat()).coerceIn(0f, 1f)
        }
        val appearInv = 1f - appearT
        val appearPos = 1f - appearInv * appearInv * appearInv + (appearT * appearInv * appearInv * 0.42f)
        val appearScale = (0.36f + 0.64f * appearPos).coerceIn(0.36f, 1.06f)
        val appearAlpha = (appearT * 2.8f).coerceIn(0f, 1f)

        val pulseElapsed = now - pulseStartMs
        val pulseT = if (pulseElapsed in 0L until PULSE_DURATION_MS) {
            val norm = 1f - (pulseElapsed.toFloat() / PULSE_DURATION_MS.toFloat())
            norm * norm
        } else {
            0f
        }

        val baseRing = computeBaseRingPx()
        val startDist = dotRadiusPx * 0.4f
        val ringDist = startDist + (baseRing - startDist) * appearPos

        val passiveChevronColor = if (darkKeyboard) Color.WHITE else 0xFF1A1A1A.toInt()
        val contrastOutlineColor = if (darkKeyboard) {
            ColorUtils.setAlphaComponent(Color.BLACK, 185)
        } else {
            ColorUtils.setAlphaComponent(Color.WHITE, 195)
        }
        val passiveAlpha = ((if (engaged) 195 else 242) * appearAlpha).toInt().coerceIn(0, 255)

        val passiveStroke = arrowStrokeDp * density
        val passiveBack = arrowSizeDp * density
        val passiveSpread = (arrowSizeDp * 1.07f) * density

        // 1. Draw the 3 non-active directional chevrons (or all 4 when pressed inside dead zone)
        val directions = arrayOf(
            floatArrayOf(-1f, 0f), // Left
            floatArrayOf(1f, 0f),  // Right
            floatArrayOf(0f, -1f), // Up
            floatArrayOf(0f, 1f)   // Down
        )

        for (d in directions) {
            val dx = d[0]
            val dy = d[1]
            val isActiveDir = engaged && dx == dirX && dy == dirY
            if (isActiveDir) continue

            val tipX = originX + dx * ringDist
            val tipY = originY + dy * ringDist
            drawChevron(
                canvas = canvas,
                tipX = tipX,
                tipY = tipY,
                dx = dx,
                dy = dy,
                back = passiveBack * appearScale,
                spread = passiveSpread * appearScale,
                strokeWidth = passiveStroke * (0.75f + 0.25f * appearScale.coerceAtMost(1f)),
                color = ColorUtils.setAlphaComponent(passiveChevronColor, passiveAlpha),
                outlineColor = ColorUtils.setAlphaComponent(contrastOutlineColor, (passiveAlpha * 0.85f).toInt())
            )
        }

        // 2. If inside dead zone while held, draw crisp flat pre-tension stub from dot center (no glow)
        if (!engaged) {
            val deadPx = CaretRate.DEAD_DP * density
            val stubX = (rawOffsetX / deadPx).coerceIn(-1f, 1f) * (haloRadiusPx * 0.68f)
            val stubY = (rawOffsetY / deadPx).coerceIn(-1f, 1f) * (haloRadiusPx * 0.68f)
            if (abs(stubX) > 1.5f * density || abs(stubY) > 1.5f * density) {
                drawFlatTether(canvas, originX, originY, originX + stubX, originY + stubY)
            }
            drawFlatCenterDot(canvas, 0f)
            return
        }

        // 3. Active direction: primary arrow stays STRICTLY ANCHORED at ringDist (never pushed outward!)
        //    Connected arrow simply turns into the exact tether accentColor — zero glow/bloom!
        val tipX = originX + dirX * ringDist
        val tipY = originY + dirY * ringDist

        val animatedReach = displayedReachPx.coerceIn(dotRadiusPx, ringDist)
        val tetherEndX = originX + dirX * animatedReach
        val tetherEndY = originY + dirY * animatedReach
        drawFlatTether(canvas, originX, originY, tetherEndX, tetherEndY)

        // Subtle crisp in-place scale tick on detent without any glow or drift
        val scaleBoost = 1f + pulseT * (if (pulseStrong) 0.07f else 0.04f)
        val activeBack = passiveBack * scaleBoost
        val activeSpread = passiveSpread * scaleBoost
        val activeStroke = passiveStroke

        drawChevron(
            canvas = canvas,
            tipX = tipX,
            tipY = tipY,
            dx = dirX,
            dy = dirY,
            back = activeBack,
            spread = activeSpread,
            strokeWidth = activeStroke,
            color = accentColor,
            outlineColor = contrastOutlineColor
        )

        // Stage 2 (fast): second chevron materializes on the OUTSIDE of the stationary primary arrow (>> / << / ^^ / vv)
        if (secondChevronAlpha > 0.02f) {
            val outerGapPx = ((arrowSizeDp * 0.56f) + (arrowStrokeDp * 1.15f)).coerceAtLeast(8.5f) * density
            val margin = 4f * density
            val maxOuterDist = when {
                dirX > 0f -> (width - margin - originX).coerceAtLeast(ringDist + 4f * density)
                dirX < 0f -> (originX - margin).coerceAtLeast(ringDist + 4f * density)
                dirY > 0f -> (height - margin - originY).coerceAtLeast(ringDist + 4f * density)
                else -> (originY - margin).coerceAtLeast(ringDist + 4f * density)
            }
            val outerTipDist = (ringDist + outerGapPx).coerceAtMost(maxOuterDist)
            val ox = originX + dirX * outerTipDist
            val oy = originY + dirY * outerTipDist
            val secondAlphaInt = (255f * secondChevronAlpha).toInt().coerceIn(0, 255)
            val secondColor = ColorUtils.setAlphaComponent(accentColor, secondAlphaInt)
            val secondOutline = ColorUtils.setAlphaComponent(contrastOutlineColor, (secondAlphaInt * 0.85f).toInt())
            val secondScale = 0.86f + 0.14f * secondChevronAlpha
            drawChevron(
                canvas = canvas,
                tipX = ox,
                tipY = oy,
                dx = dirX,
                dy = dirY,
                back = activeBack * secondScale,
                spread = activeSpread * secondScale,
                strokeWidth = activeStroke,
                color = secondColor,
                outlineColor = secondOutline
            )
        }

        // Crisp flat center dot seamlessly matching the tether color (no glow)
        drawFlatCenterDot(canvas, pulseT)
    }

    private fun drawFlatTether(
        canvas: Canvas,
        sx: Float,
        sy: Float,
        ex: Float,
        ey: Float
    ) {
        val density = resources.displayMetrics.density
        linePaint.color = accentColor
        linePaint.strokeWidth = arrowStrokeDp.coerceIn(1.2f, 6.0f) * density
        canvas.drawLine(sx, sy, ex, ey, linePaint)
    }

    private fun drawFlatCenterDot(canvas: Canvas, pulseT: Float) {
        val density = resources.displayMetrics.density
        val r = (dotRadiusPx * (1.08f + pulseT * 0.10f)).coerceAtLeast(4.0f * density)
        dotPaint.color = accentColor
        canvas.drawCircle(originX, originY, r, dotPaint)
    }

    private fun drawChevron(
        canvas: Canvas,
        tipX: Float,
        tipY: Float,
        dx: Float,
        dy: Float,
        back: Float,
        spread: Float,
        strokeWidth: Float,
        @ColorInt color: Int,
        @ColorInt outlineColor: Int
    ) {
        val density = resources.displayMetrics.density
        val px = -dy
        val py = dx
        val x1 = tipX - dx * back + px * spread
        val y1 = tipY - dy * back + py * spread
        val x2 = tipX - dx * back - px * spread
        val y2 = tipY - dy * back - py * spread

        chevronPath.reset()
        chevronPath.moveTo(x1, y1)
        chevronPath.lineTo(tipX, tipY)
        chevronPath.lineTo(x2, y2)

        if (arrowOutlineEnabled) {
            outlinePaint.color = outlineColor
            outlinePaint.strokeWidth = strokeWidth + 2.8f * density
            canvas.drawPath(chevronPath, outlinePaint)
        }

        chevronPaint.color = color
        chevronPaint.strokeWidth = strokeWidth
        canvas.drawPath(chevronPath, chevronPaint)
    }

    companion object {
        const val DEFAULT_APPEAR_DURATION_MS = 165L
        const val DEFAULT_BASE_RING_DP = 40f
        const val DEFAULT_ARROW_SIZE_DP = 12f
        // W10M CaretStickDragIndicatorWidth = 2.67dp
        const val DEFAULT_ARROW_STROKE_DP = 2.7f
        const val DEFAULT_ARROW_CORNER_DP = 1.2f
        private const val PULSE_DURATION_MS = 140L
    }
}
