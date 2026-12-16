/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data

import android.media.AudioManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceEnum
import org.fcitx.fcitx5.android.input.wp.WpSoundEngine
import org.fcitx.fcitx5.android.input.wp.WpSoundProfile
import org.fcitx.fcitx5.android.utils.appContext
import org.fcitx.fcitx5.android.utils.audioManager
import org.fcitx.fcitx5.android.utils.getSystemSettings
import org.fcitx.fcitx5.android.utils.vibrator

object InputFeedbacks {

    enum class InputFeedbackMode(override val stringRes: Int) : ManagedPreferenceEnum {
        FollowingSystem(R.string.following_system_settings),
        Enabled(R.string.enabled),
        Disabled(R.string.disabled);
    }

    enum class CaretHapticKind {
        /** Pressing down on the center dot to reveal the 4-way arrows. */
        HoldActivate,
        /** Stage 1 (single-arrow slow): crisp discrete single-step tick. */
        SlowStep,
        /** Crossing from Stage 1 into Stage 2 (double-arrow fast): distinct double-click mechanical snap. */
        TierUpshift,
        /** Dropping back from Stage 2 into Stage 1 (single-arrow slow): grounded downshift thump. */
        TierDownshift,
        /** Stage 2 (double-arrow fast): light, rapid rhythmic micro-pulse. */
        FastStep
    }

    private var systemSoundEffects = false
    private var systemHapticFeedback = false

    fun syncSystemPrefs() {
        systemSoundEffects = getSystemSettings<Int>(Settings.System.SOUND_EFFECTS_ENABLED) == 1
        // it says "Replaced by using android.os.VibrationAttributes.USAGE_TOUCH"
        // but gives no clue about how to use it, and this one still works
        @Suppress("DEPRECATION")
        systemHapticFeedback = getSystemSettings<Int>(Settings.System.HAPTIC_FEEDBACK_ENABLED) == 1
    }

    private val keyboardPrefs = AppPrefs.getInstance().keyboard

    private val soundOnKeyPress by keyboardPrefs.soundOnKeyPress
    private val wpSoundProfile by keyboardPrefs.wpSoundProfile
    private val soundOnKeyPressVolume by keyboardPrefs.soundOnKeyPressVolume
    private val hapticOnKeyPress by keyboardPrefs.hapticOnKeyPress
    private val hapticOnLongPress by keyboardPrefs.hapticOnLongPress
    private val hapticOnKeyUp by keyboardPrefs.hapticOnKeyUp
    private val wpJoystickHaptic by keyboardPrefs.wpJoystickHaptic
    private val buttonPressVibrationMilliseconds by keyboardPrefs.buttonPressVibrationMilliseconds
    private val buttonLongPressVibrationMilliseconds by keyboardPrefs.buttonLongPressVibrationMilliseconds
    private val buttonPressVibrationAmplitude by keyboardPrefs.buttonPressVibrationAmplitude
    private val buttonLongPressVibrationAmplitude by keyboardPrefs.buttonLongPressVibrationAmplitude

    private val vibrator = appContext.vibrator

    private val hasAmplitudeControl =
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) && vibrator.hasAmplitudeControl()

    private fun isKeyPressHapticAllowed(): Boolean = when (hapticOnKeyPress) {
        InputFeedbackMode.Enabled -> true
        InputFeedbackMode.Disabled -> false
        InputFeedbackMode.FollowingSystem -> systemHapticFeedback
    }

    private fun vibrateEffect(effect: VibrationEffect) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_TOUCH)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(effect)
            }
        }
    }

    fun hapticFeedback(view: View, longPress: Boolean = false, keyUp: Boolean = false) {
        val isLongPressTrigger = longPress && !keyUp
        if (isLongPressTrigger) {
            if (!hapticOnLongPress && !isKeyPressHapticAllowed()) return
        } else {
            if (!isKeyPressHapticAllowed()) return
            if (keyUp && !hapticOnKeyUp) return
        }

        val duration: Long
        val amplitude: Int
        val hfc: Int
        if (longPress) {
            duration = buttonLongPressVibrationMilliseconds.toLong()
            amplitude = buttonLongPressVibrationAmplitude
            hfc = HapticFeedbackConstants.LONG_PRESS
        } else {
            duration = buttonPressVibrationMilliseconds.toLong()
            amplitude = buttonPressVibrationAmplitude
            hfc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && keyUp) {
                HapticFeedbackConstants.KEYBOARD_RELEASE
            } else {
                HapticFeedbackConstants.KEYBOARD_TAP
            }
        }

        if (duration != 0L) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (hasAmplitudeControl && amplitude != 0) amplitude else VibrationEffect.DEFAULT_AMPLITUDE
                vibrateEffect(VibrationEffect.createOneShot(duration, amp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(duration)
            }
        } else {
            var flags = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            if (hapticOnKeyPress == InputFeedbackMode.Enabled || (isLongPressTrigger && hapticOnLongPress)) {
                @Suppress("DEPRECATION")
                flags = flags or HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            }
            val performed = view.performHapticFeedback(hfc, flags)
            // Fallback for devices where view-level LONG_PRESS is suppressed while user enabled long-press popup vibration
            if (!performed && isLongPressTrigger && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (hasAmplitudeControl) 185 else VibrationEffect.DEFAULT_AMPLITUDE
                vibrateEffect(VibrationEffect.createOneShot(22L, amp))
            }
        }
        if (isLongPressTrigger) {
            longPressAccentPickerSound()
        }
    }

    enum class SoundEffect {
        Standard, SpaceBar, Delete, Return
    }

    private val audioManager = appContext.audioManager

    fun soundEffect(effect: SoundEffect) {
        when (soundOnKeyPress) {
            InputFeedbackMode.Enabled -> {}
            InputFeedbackMode.Disabled -> return
            InputFeedbackMode.FollowingSystem -> if (!systemSoundEffects) return
        }
        val profile = wpSoundProfile
        if (profile != WpSoundProfile.SystemDefault) {
            if (WpSoundEngine.play(appContext, profile, effect, soundOnKeyPressVolume)) {
                return
            }
        }
        val fx = when (effect) {
            SoundEffect.Standard -> AudioManager.FX_KEYPRESS_STANDARD
            SoundEffect.SpaceBar -> AudioManager.FX_KEYPRESS_SPACEBAR
            SoundEffect.Delete -> AudioManager.FX_KEYPRESS_DELETE
            SoundEffect.Return -> AudioManager.FX_KEYPRESS_RETURN
        }
        val volume = soundOnKeyPressVolume
        if (volume == 0) {
            audioManager.playSoundEffect(fx, -1f)
        } else {
            audioManager.playSoundEffect(fx, volume / 100f)
        }
    }

    /**
     * Multi-tier tactile & authentic W10M audio detent feedback for the cursor pointing stick.
     */
    fun caretDetentFeedback(
        view: View,
        kind: CaretHapticKind = CaretHapticKind.SlowStep,
        vertical: Boolean = false,
        direction: Int = 0
    ) {
        if (wpJoystickHaptic) {
            playCaretHaptic(view, kind)
        }

        val soundAllowed = when (soundOnKeyPress) {
            InputFeedbackMode.Enabled -> true
            InputFeedbackMode.Disabled -> false
            InputFeedbackMode.FollowingSystem -> systemSoundEffects
        }
        if (soundAllowed) {
            val cue = when (kind) {
                CaretHapticKind.TierUpshift, CaretHapticKind.FastStep -> when {
                    !vertical -> WpSoundEngine.CaretSoundCue.FlickLR
                    direction < 0 -> WpSoundEngine.CaretSoundCue.FlickUp
                    else -> WpSoundEngine.CaretSoundCue.FlickDown
                }
                else -> when {
                    !vertical -> WpSoundEngine.CaretSoundCue.JoystickLR
                    direction < 0 -> WpSoundEngine.CaretSoundCue.JoystickUp
                    else -> WpSoundEngine.CaretSoundCue.JoystickDown
                }
            }
            WpSoundEngine.playCaretCue(appContext, cue, soundOnKeyPressVolume)
        }
    }

    fun longPressAccentPickerSound() {
        val soundAllowed = when (soundOnKeyPress) {
            InputFeedbackMode.Enabled -> true
            InputFeedbackMode.Disabled -> false
            InputFeedbackMode.FollowingSystem -> systemSoundEffects
        }
        if (soundAllowed && WpSoundEngine.hasCustomCaretCue(WpSoundEngine.CaretSoundCue.AccentPicker)) {
            WpSoundEngine.playCaretCue(appContext, WpSoundEngine.CaretSoundCue.AccentPicker, soundOnKeyPressVolume)
        }
    }

    private fun playCaretHaptic(view: View, kind: CaretHapticKind) {
        @Suppress("DEPRECATION")
        val viewFlags = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator.hasVibrator()) {
            val effect = when (kind) {
                CaretHapticKind.HoldActivate -> {
                    if (hasAmplitudeControl) {
                        VibrationEffect.createOneShot(10L, 110)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    } else {
                        VibrationEffect.createOneShot(10L, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                }
                CaretHapticKind.SlowStep -> {
                    if (hasAmplitudeControl) {
                        VibrationEffect.createOneShot(14L, 165)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    } else {
                        VibrationEffect.createOneShot(14L, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                }
                CaretHapticKind.TierUpshift -> {
                    // Unmistakable two-beat mechanical notch ("ka-dak!") when snapping into Stage 2 double-arrow fast mode
                    if (hasAmplitudeControl) {
                        VibrationEffect.createWaveform(
                            longArrayOf(0L, 18L, 26L, 26L),
                            intArrayOf(0, 210, 0, 255),
                            -1
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
                    } else {
                        VibrationEffect.createWaveform(longArrayOf(0L, 18L, 26L, 26L), -1)
                    }
                }
                CaretHapticKind.TierDownshift -> {
                    // Distinct single grounded thump when dropping back from fast double-arrow to slow single-arrow
                    if (hasAmplitudeControl) {
                        VibrationEffect.createOneShot(18L, 185)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                    } else {
                        VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                }
                CaretHapticKind.FastStep -> {
                    // Crisp, clearly perceptible rapid ratchet pulse on linear X-axis motors during Stage 2 fast travel
                    if (hasAmplitudeControl) {
                        VibrationEffect.createOneShot(12L, 205)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    } else {
                        VibrationEffect.createOneShot(12L, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                }
            }
            vibrateEffect(effect)
            return
        }

        // Fallback for pre-Android O devices
        val hfc = when (kind) {
            CaretHapticKind.HoldActivate -> HapticFeedbackConstants.CLOCK_TICK
            CaretHapticKind.SlowStep -> HapticFeedbackConstants.KEYBOARD_TAP
            CaretHapticKind.TierUpshift -> HapticFeedbackConstants.LONG_PRESS
            CaretHapticKind.TierDownshift -> HapticFeedbackConstants.CONTEXT_CLICK
            CaretHapticKind.FastStep -> HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(hfc, viewFlags)
    }

}