/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Classic Windows 10 Mobile cursor controller two-stage detent state machine:
 * - Stage 0 (center dead zone): 4-way guide arrows visible, cursor stationary.
 * - Stage 1 (single-arrow slow detent): immediate 1-step click on entry; holding in place
 *   repeats slowly one character/line at a time with crisp ticks.
 * - Stage 2 (double-arrow fast detent): pushing further past the notch snaps into fast repeat
 *   with a tactile click and double-chevron visual; pulling back clicks cleanly down to Stage 1.
 */
package org.fcitx.fcitx5.android.input.wp

import kotlin.math.abs

class CaretRate {

    data class UpdateResult(
        val steps: Int,
        val tierChanged: Boolean,
        val previousTier: Int,
        val currentTier: Int
    )

    private var across = true
    private var engagedAxis = false
    private var direction = 0
    private var currentTier = 0 // 0 = center, 1 = single-arrow slow, 2 = double-arrow fast
    private var holdCooldownSec = 0f
    private var stage1NextDelaySec = STAGE1_START_DELAY_X_SEC
    private var carry = 0f
    private var progressToFast = 0f

    val vertical: Boolean get() = !across
    val engaged: Boolean get() = engagedAxis && direction != 0 && currentTier > 0
    val tier: Int get() = currentTier
    val isFastTier: Boolean get() = currentTier >= 2
    val activeDirection: Int get() = direction

    /** Normalized tension [0f..1f] inside Stage 1 toward clicking into Stage 2 (double-arrow). */
    val tierProgress: Float get() = if (currentTier == 1) progressToFast else if (currentTier >= 2) 1f else 0f

    /**
     * Evaluates deflection in dp for the current frame.
     * [fastThresholdDp] is the exact drag distance from center (single-arrow ring distance +
     * user-configured extra overshoot distance) required to enter Stage-2 double-arrow fast mode.
     */
    fun update(
        dxDp: Float,
        dyDp: Float,
        seconds: Float,
        fastThresholdDp: Float = FAST_X_DP
    ): UpdateResult {
        val prevTier = currentTier
        val wasAcross = across
        val prevDir = direction

        val deflection = pickAxis(dxDp, dyDp)
        val dist = abs(deflection)

        if (dist < DEAD_DP) {
            val changed = currentTier != 0
            engagedAxis = false
            direction = 0
            currentTier = 0
            holdCooldownSec = 0f
            stage1NextDelaySec = STAGE1_START_DELAY_X_SEC
            carry = 0f
            progressToFast = 0f
            return UpdateResult(0, changed, prevTier, 0)
        }

        val dir = if (deflection < 0f) -1 else 1
        val minFastDp = DEAD_DP + 16f
        val fastDp = fastThresholdDp.coerceAtLeast(minFastDp)
        val fastExitDp = (fastDp - FAST_HYSTERESIS_DP).coerceAtLeast(DEAD_DP + 10f)

        // Fresh engagement, axis switch, or direction reversal: snap into Stage 1 and move 1 step immediately
        if (!engagedAxis || across != wasAcross || dir != prevDir) {
            engagedAxis = true
            direction = dir
            currentTier = if (dist >= fastDp) 2 else 1
            carry = 0f
            stage1NextDelaySec = if (across) STAGE1_START_DELAY_X_SEC else STAGE1_START_DELAY_Y_SEC
            holdCooldownSec = if (currentTier == 1) stage1NextDelaySec else 0f
            progressToFast = computeTierProgress(dist, fastDp)
            return UpdateResult(dir, true, prevTier, currentTier)
        }

        // Transition between Stage 1 (single-arrow slow) and Stage 2 (double-arrow fast) with clear hysteresis
        if (currentTier == 1 && dist >= fastDp) {
            currentTier = 2
            carry = 0f
            holdCooldownSec = 0f
            progressToFast = 1f
            // Immediate crisp step upon clicking into Stage 2
            return UpdateResult(dir, true, 1, 2)
        } else if (currentTier == 2 && dist < fastExitDp) {
            currentTier = 1
            carry = 0f
            stage1NextDelaySec = if (across) STAGE1_MIN_DELAY_X_SEC else STAGE1_MIN_DELAY_Y_SEC
            holdCooldownSec = DOWNSHIFT_PAUSE_SEC
            progressToFast = computeTierProgress(dist, fastDp)
            return UpdateResult(0, true, 2, 1)
        }

        progressToFast = if (currentTier == 1) computeTierProgress(dist, fastDp) else 1f

        // Stage 1 uses W10M progressive acceleration ramp:
        // starts deliberately (for crisp 1-step precision) and steps down toward 150ms/char (DxMinRepeatDelayTime)
        if (currentTier == 1) {
            holdCooldownSec -= seconds
            if (holdCooldownSec > 0f) {
                return UpdateResult(0, false, prevTier, currentTier)
            }
            val dec = if (across) STAGE1_DECREASE_X_SEC else STAGE1_DECREASE_Y_SEC
            val minDelay = if (across) STAGE1_MIN_DELAY_X_SEC else STAGE1_MIN_DELAY_Y_SEC
            stage1NextDelaySec = (stage1NextDelaySec - dec).coerceAtLeast(minDelay)
            holdCooldownSec = stage1NextDelaySec
            return UpdateResult(dir, false, prevTier, currentTier)
        }

        val rate = fastRate(dist, fastDp, across)

        carry += rate * seconds * dir
        val whole = carry.toInt()
        if (whole != 0) carry -= whole
        return UpdateResult(whole, false, prevTier, currentTier)
    }

    private fun computeTierProgress(distDp: Float, fastDp: Float): Float {
        val span = (fastDp - DEAD_DP).coerceAtLeast(10f)
        return ((distDp - DEAD_DP) / span).coerceIn(0f, 1f)
    }

    private fun pickAxis(dx: Float, dy: Float): Float {
        if (!engagedAxis) {
            across = abs(dx) >= abs(dy)
        } else {
            val holding = if (across) abs(dx) else abs(dy)
            val other = if (across) abs(dy) else abs(dx)
            if (other > maxOf(holding * SWITCH, DEAD_DP * 1.45f)) {
                across = !across
            }
        }
        return if (across) dx else dy
    }

    fun stalled() {
        carry = 0f
    }

    fun release() {
        engagedAxis = false
        direction = 0
        currentTier = 0
        holdCooldownSec = 0f
        stage1NextDelaySec = STAGE1_START_DELAY_X_SEC
        carry = 0f
        progressToFast = 0f
    }

    private fun fastRate(distDp: Float, fastDp: Float, sideways: Boolean): Float {
        val t = ((distDp - fastDp) / FAST_EXTRA_DP).coerceIn(0f, 1f)
        val minR = if (sideways) FAST_RATE_X_MIN else FAST_RATE_Y_MIN
        val maxR = if (sideways) FAST_RATE_X_MAX else FAST_RATE_Y_MAX
        return minR + (maxR - minR) * t
    }

    companion object {
        const val DEAD_DP = 11f
        const val FAST_X_DP = 54f
        const val FAST_Y_DP = 44f
        const val FAST_HYSTERESIS_DP = 8f
        const val FAST_EXTRA_DP = 56f
        const val SWITCH = 1.6f

        // W10M progressive Stage-1 repeat ramp (derived from FingerKB DxStart/Decrease/MinRepeatDelayTime)
        const val STAGE1_START_DELAY_X_SEC = 0.42f
        const val STAGE1_DECREASE_X_SEC = 0.09f
        const val STAGE1_MIN_DELAY_X_SEC = 0.15f
        const val STAGE1_START_DELAY_Y_SEC = 0.46f
        const val STAGE1_DECREASE_Y_SEC = 0.08f
        const val STAGE1_MIN_DELAY_Y_SEC = 0.22f
        const val DOWNSHIFT_PAUSE_SEC = 0.14f

        const val FAST_RATE_X_MIN = 11.5f
        const val FAST_RATE_X_MAX = 17.5f
        const val FAST_RATE_Y_MIN = 5.0f
        const val FAST_RATE_Y_MAX = 7.5f
    }
}
