/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.prefs

import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.InputFeedbacks.InputFeedbackMode
import org.fcitx.fcitx5.android.input.candidates.expanded.ExpandedCandidateStyle
import org.fcitx.fcitx5.android.input.candidates.floating.FloatingCandidatesMode
import org.fcitx.fcitx5.android.input.candidates.floating.FloatingCandidatesOrientation
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateMode
import org.fcitx.fcitx5.android.input.keyboard.KeyboardHeightPercentBase
import org.fcitx.fcitx5.android.input.keyboard.LangSwitchBehavior
import org.fcitx.fcitx5.android.input.keyboard.SpaceLongPressBehavior
import org.fcitx.fcitx5.android.input.keyboard.SwipeSymbolDirection
import org.fcitx.fcitx5.android.input.picker.PickerWindow
import org.fcitx.fcitx5.android.input.popup.EmojiModifier
import org.fcitx.fcitx5.android.input.wp.WpJoystickAnimMode
import org.fcitx.fcitx5.android.input.wp.WpJoystickColorMode
import org.fcitx.fcitx5.android.input.wp.WpSoundProfile
import org.fcitx.fcitx5.android.utils.DeviceUtil
import org.fcitx.fcitx5.android.utils.appContext
import org.fcitx.fcitx5.android.utils.vibrator

class AppPrefs(private val sharedPreferences: SharedPreferences) {

    inner class Internal : ManagedPreferenceInternal(sharedPreferences) {
        val firstRun = bool("first_run", true)
        val lastSymbolLayout = string("last_symbol_layout", PickerWindow.Key.Symbol.name)
        val lastPickerType = string("last_picker_type", PickerWindow.Key.Emoji.name)
        val verboseLog = bool("verbose_log", false)
        val pid = int("pid", 0)
        val editorInfoInspector = bool("editor_info_inspector", false)
        val needNotifications = bool("need_notifications", true)
        val wpTouchBias = string("wp_touch_bias", "")
        val wpLiveCalibration = string("wp_live_calibration", "")
        val wpJoystickCustomColor = int("wp_joystick_custom_color", WpJoystickColorMode.THINKPAD_RED)
        // Stored as thousandths (0..1000); default (250, 750) = intersection of Z / X / Comma / Globe
        val wpJoystickAnchorX = int("wp_joystick_anchor_x_x1000", 250)
        val wpJoystickAnchorY = int("wp_joystick_anchor_y_x1000", 750)
        val wpCustomFontName = string("wp_custom_font_name", "")
        val wpCustomFontVersion = int("wp_custom_font_version", 0)
        val wpAutoCheckUpdate = bool("wp_auto_check_update", true)
        val wpUpdateNotification = bool("wp_update_notification", true)
        val wpUpdateLastCheckMs = string("wp_update_last_check_ms", "0")
        val wpUpdateLatestVersion = string("wp_update_latest_version", "")
        val wpUpdateLatestUrl = string("wp_update_latest_url", "")
        val wpUpdateLatestNotes = string("wp_update_latest_notes", "")
        val wpUpdateLastNotifiedVersion = string("wp_update_last_notified_version", "")
        val wpAutoCheckDictUpdate = bool("wp_auto_check_dict_update", false)
        val wpDictUpdateLastCheckMs = string("wp_dict_update_last_check_ms", "0")
        // 0 = Off (Full width), 1 = Left-handed (dock left, gutter right), 2 = Right-handed (dock right, gutter left)
        val wpOneHandedMode = int("wp_one_handed_mode", 0)
    }

    inner class Advanced : ManagedPreferenceCategory(R.string.advanced, sharedPreferences) {
        val ignoreSystemCursor = switch(R.string.ignore_sys_cursor, "ignore_system_cursor", false)
        val hideKeyConfig = switch(R.string.hide_key_config, "hide_key_config", true)
        val disableAnimation = switch(R.string.disable_animation, "disable_animation", false)
        val vivoKeypressWorkaround = switch(
            R.string.vivo_keypress_workaround,
            "vivo_keypress_workaround",
            // there's some feedback that this workaround is no longer necessary on Origin OS 4, which based on Android 14
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && DeviceUtil.isVivoOriginOS
        )
        val ignoreSystemWindowInsets = switch(
            R.string.ignore_system_window_insets, "ignore_system_window_insets", true
        )
        val keyboardHeightPercentBase = enumList(
            R.string.keyboard_height_percent_base,
            "keyboard_height_percent_base",
            KeyboardHeightPercentBase.DisplayMetrics
        )
    }

    inner class Keyboard : ManagedPreferenceCategory(R.string.virtual_keyboard, sharedPreferences) {
        val hapticOnKeyPress =
            enumList(
                R.string.button_haptic_feedback,
                "haptic_on_keypress",
                InputFeedbackMode.Disabled
            )
        val hapticOnLongPress = switch(
            R.string.haptic_on_long_press,
            "haptic_on_long_press",
            true,
            summary = R.string.haptic_on_long_press_summary
        )
        val hapticOnKeyUp = switch(
            R.string.button_up_haptic_feedback,
            "haptic_on_keyup",
            false
        ) { hapticOnKeyPress.getValue() != InputFeedbackMode.Disabled }
        val hapticOnRepeat = switch(R.string.haptic_on_repeat, "haptic_on_repeat", false)

        val buttonPressVibrationMilliseconds: ManagedPreference.PInt
        val buttonLongPressVibrationMilliseconds: ManagedPreference.PInt

        init {
            val (primary, secondary) = twinInt(
                R.string.button_vibration_milliseconds,
                R.string.button_press,
                "button_vibration_press_milliseconds",
                0,
                R.string.button_long_press,
                "button_vibration_long_press_milliseconds",
                0,
                0,
                100,
                "ms",
                defaultLabel = R.string.system_default
            ) { hapticOnKeyPress.getValue() != InputFeedbackMode.Disabled || hapticOnLongPress.getValue() }
            buttonPressVibrationMilliseconds = primary
            buttonLongPressVibrationMilliseconds = secondary
        }

        val buttonPressVibrationAmplitude: ManagedPreference.PInt
        val buttonLongPressVibrationAmplitude: ManagedPreference.PInt

        init {
            val (primary, secondary) = twinInt(
                R.string.button_vibration_amplitude,
                R.string.button_press,
                "button_vibration_press_amplitude",
                0,
                R.string.button_long_press,
                "button_vibration_long_press_amplitude",
                0,
                0,
                255,
                defaultLabel = R.string.system_default
            ) {
                (hapticOnKeyPress.getValue() != InputFeedbackMode.Disabled || hapticOnLongPress.getValue())
                        // hide this if using default duration
                        && (buttonPressVibrationMilliseconds.getValue() != 0 || buttonLongPressVibrationMilliseconds.getValue() != 0)
                        && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appContext.vibrator.hasAmplitudeControl())
            }
            buttonPressVibrationAmplitude = primary
            buttonLongPressVibrationAmplitude = secondary
        }

        val soundOnKeyPress = enumList(
            R.string.button_sound,
            "sound_on_keypress",
            InputFeedbackMode.Enabled
        )
        val wpSoundProfile = enumList(
            R.string.wp_sound_profile,
            "wp_sound_profile",
            WpSoundProfile.MinimalTick
        ) {
            soundOnKeyPress.getValue() != InputFeedbackMode.Disabled
        }
        val soundOnKeyPressVolume = int(
            R.string.button_sound_volume,
            "button_sound_volume",
            75,
            0,
            100,
            "%",
            defaultLabel = R.string.system_default
        ) {
            soundOnKeyPress.getValue() != InputFeedbackMode.Disabled
        }
        val wpCaretJoystick = switch(
            R.string.wp_caret_joystick,
            "wp_caret_joystick",
            true,
            summary = R.string.wp_caret_joystick_summary
        )
        val wpJoystickHaptic = switch(
            R.string.wp_joystick_haptic,
            "wp_joystick_haptic",
            true,
            summary = R.string.wp_joystick_haptic_summary
        ) { wpCaretJoystick.getValue() }
        val wpJoystickColor = enumList(
            R.string.wp_joystick_color,
            "wp_joystick_color",
            WpJoystickColorMode.DynamicSystem
        ) { wpCaretJoystick.getValue() }

        val wpJoystickScalePortrait: ManagedPreference.PInt
        val wpJoystickScaleLandscape: ManagedPreference.PInt

        init {
            val (primary, secondary) = twinInt(
                R.string.wp_joystick_size,
                R.string.portrait,
                "wp_joystick_scale_portrait",
                100,
                R.string.landscape,
                "wp_joystick_scale_landscape",
                68,
                50,
                150,
                "%",
                5
            ) { wpCaretJoystick.getValue() }
            wpJoystickScalePortrait = primary
            wpJoystickScaleLandscape = secondary
        }

        val wpJoystickHaloRadius = int(
            R.string.wp_joystick_halo_radius,
            "wp_joystick_halo_radius",
            36,
            22,
            48,
            "%",
            1
        ) { wpCaretJoystick.getValue() }

        val wpJoystickDotRadius = int(
            R.string.wp_joystick_dot_radius,
            "wp_joystick_dot_radius",
            11,
            7,
            20,
            "%",
            1
        ) { wpCaretJoystick.getValue() }

        val wpJoystickTouchRadius = int(
            R.string.wp_joystick_touch_radius,
            "wp_joystick_touch_radius",
            48,
            25,
            75,
            "%",
            1
        ) { wpCaretJoystick.getValue() }
        val wpJoystickArrowDistance = int(
            R.string.wp_joystick_arrow_distance,
            "wp_joystick_arrow_distance",
            40,
            24,
            80,
            "dp",
            2
        ) { wpCaretJoystick.getValue() }
        val wpJoystickArrowSize = int(
            R.string.wp_joystick_arrow_size,
            "wp_joystick_arrow_size",
            12,
            6,
            24,
            "dp",
            1
        ) { wpCaretJoystick.getValue() }
        // Stored in tenths of dp (10..60 => 1.0..6.0 dp; W10M CaretStickDragIndicatorWidth = 2.67dp)
        val wpJoystickArrowStroke = int(
            R.string.wp_joystick_arrow_stroke,
            "wp_joystick_arrow_stroke",
            27,
            10,
            60,
            "",
            1
        ) { wpCaretJoystick.getValue() }
        // Stored in tenths of dp (0..40 => 0.0..4.0 dp; 0 = razor-sharp WP angle)
        val wpJoystickArrowCornerRadius = int(
            R.string.wp_joystick_arrow_corner_radius,
            "wp_joystick_arrow_corner_radius",
            12,
            0,
            40,
            "",
            1
        ) { wpCaretJoystick.getValue() }
        val wpJoystickArrowOutline = switch(
            R.string.wp_joystick_arrow_outline,
            "wp_joystick_arrow_outline",
            false,
            summary = R.string.wp_joystick_arrow_outline_summary
        ) { wpCaretJoystick.getValue() }
        // Extra drag distance BEYOND the stationary single arrow before Stage-2 double arrow triggers
        val wpJoystickStage2Extra = int(
            R.string.wp_joystick_stage2_extra,
            "wp_joystick_stage2_extra",
            18,
            4,
            44,
            "dp",
            2
        ) { wpCaretJoystick.getValue() }
        val wpJoystickAnimMode = enumList(
            R.string.wp_joystick_anim_mode,
            "wp_joystick_anim_mode",
            WpJoystickAnimMode.Default
        ) { wpCaretJoystick.getValue() }
        val wpJoystickAnimDuration = int(
            R.string.wp_joystick_anim_duration,
            "wp_joystick_anim_duration",
            165,
            0,
            500,
            "ms",
            10
        ) { wpCaretJoystick.getValue() && wpJoystickAnimMode.getValue() == WpJoystickAnimMode.Custom }

        val wpComposingCursorAtEnd = switch(
            R.string.wp_composing_cursor_at_end,
            "wp_composing_cursor_at_end",
            true,
            summary = R.string.wp_composing_cursor_at_end_summary
        )
        val wpJoystickMoveComposing = switch(
            R.string.wp_joystick_move_composing,
            "wp_joystick_move_composing",
            false,
            summary = R.string.wp_joystick_move_composing_summary
        ) { wpCaretJoystick.getValue() }
        val wpJoystickMoveSelection = switch(
            R.string.wp_joystick_move_selection,
            "wp_joystick_move_selection",
            true,
            summary = R.string.wp_joystick_move_selection_summary
        ) { wpCaretJoystick.getValue() }
        val wpJoystickDoubleTapSelection = switch(
            R.string.wp_joystick_double_tap_selection,
            "wp_joystick_double_tap_selection",
            true,
            summary = R.string.wp_joystick_double_tap_selection_summary
        ) { wpCaretJoystick.getValue() }
        val wpKeyboardHandwriting = switch(
            R.string.wp_keyboard_handwriting,
            "wp_keyboard_handwriting",
            false,
            summary = R.string.wp_keyboard_handwriting_summary
        )
        val wpEnglishAutoCap = switch(
            R.string.wp_english_auto_cap,
            "wp_english_auto_cap",
            true,
            summary = R.string.wp_english_auto_cap_summary
        )
        val wpDoubleSpacePeriod = switch(
            R.string.wp_double_space_period,
            "wp_double_space_period",
            true,
            summary = R.string.wp_double_space_period_summary
        )
        val wpNumpadSymbolStrip = switch(
            R.string.wp_numpad_symbol_strip,
            "wp_numpad_symbol_strip",
            false,
            summary = R.string.wp_numpad_symbol_strip_summary
        )
        val wpHandwritingAutoCommit = switch(
            R.string.wp_handwriting_auto_commit,
            "wp_handwriting_auto_commit",
            true,
            summary = R.string.wp_handwriting_auto_commit_summary
        ) { wpKeyboardHandwriting.getValue() }
        val wpHandwritingPauseMs = int(
            R.string.wp_handwriting_pause_ms,
            "wp_handwriting_pause_ms",
            700,
            400,
            1200,
            "ms",
            50
        ) { wpKeyboardHandwriting.getValue() }

        val keyReleaseFade = switch(
            R.string.key_release_fade,
            "key_release_fade",
            false
        )
        val wpHighlightEnterKey = switch(
            R.string.wp_highlight_enter_key,
            "wp_highlight_enter_key",
            false,
            summary = R.string.wp_highlight_enter_key_summary
        )
        val wpRemoveBottomInset = switch(
            R.string.wp_remove_bottom_inset,
            "wp_remove_bottom_inset",
            true,
            summary = R.string.wp_remove_bottom_inset_summary
        )
        val wpCustomFontEnabled = switch(
            R.string.wp_custom_font_enabled,
            "wp_custom_font_enabled",
            false,
            summary = R.string.wp_custom_font_enabled_summary
        )
        val wpTouchCalibration = switch(
            R.string.wp_touch_calibration,
            "wp_touch_calibration",
            true,
            summary = R.string.wp_touch_calibration_summary
        )
        val focusChangeResetKeyboard =
            switch(R.string.reset_keyboard_on_focus_change, "reset_keyboard_on_focus_change", true)
        val expandToolbarByDefault =
            switch(R.string.expand_toolbar_by_default, "expand_toolbar_by_default", false)
        val inlineSuggestions = switch(R.string.inline_suggestions, "inline_suggestions", true)
        val toolbarNumRowOnPassword =
            switch(R.string.toolbar_num_row_on_password, "toolbar_num_row_on_password", true)
        val popupOnKeyPress = switch(R.string.popup_on_key_press, "popup_on_key_press", true)
        val keepLettersUppercase = switch(
            R.string.keep_keyboard_letters_uppercase,
            "keep_keyboard_letters_uppercase",
            false
        )

        val showVoiceInputButton =
            switch(R.string.show_voice_input_button, "show_voice_input_button", false)
        val preferredVoiceInput = voiceInputPreference(
            R.string.preferred_voice_input, "preferred_voice_input", ""
        ) { showVoiceInputButton.getValue() }

        val expandKeypressArea =
            switch(R.string.expand_keypress_area, "expand_keypress_area", false)
        val swipeSymbolDirection = enumList(
            R.string.swipe_symbol_behavior,
            "swipe_symbol_behavior",
            SwipeSymbolDirection.Up
        )
        val longPressDelay = int(
            R.string.keyboard_long_press_delay,
            "keyboard_long_press_delay",
            300,
            100,
            700,
            "ms",
            10
        )
        val spaceKeyLongPressBehavior = enumList(
            R.string.space_long_press_behavior,
            "space_long_press_behavior",
            SpaceLongPressBehavior.Enumerate
        )
        val spaceSwipeUp = switch(R.string.space_swipe_up, "space_swipe_up", false)
        val wpSpaceSwipeSwitchLang = switch(
            R.string.wp_space_swipe_switch_lang,
            "wp_space_swipe_switch_lang",
            true,
            summary = R.string.wp_space_swipe_switch_lang_summary
        )
        val spaceSwipeMoveCursor =
            switch(R.string.space_swipe_move_cursor, "space_swipe_move_cursor", true) {
                !wpSpaceSwipeSwitchLang.getValue()
            }
        val showLangSwitchKey =
            switch(R.string.show_lang_switch_key, "show_lang_switch_key", false)
        val langSwitchKeyBehavior = enumList(
            R.string.lang_switch_key_behavior,
            "lang_switch_key_behavior",
            LangSwitchBehavior.Enumerate
        ) { showLangSwitchKey.getValue() }

        val keyboardHeightPercent: ManagedPreference.PInt
        val keyboardHeightPercentLandscape: ManagedPreference.PInt

        init {
            val (primary, secondary) = twinInt(
                R.string.keyboard_height,
                R.string.portrait,
                "keyboard_height_percent",
                30,
                R.string.landscape,
                "keyboard_height_percent_landscape",
                49,
                10,
                90,
                "%"
            )
            keyboardHeightPercent = primary
            keyboardHeightPercentLandscape = secondary
        }

        val keyboardSidePadding: ManagedPreference.PInt
        val keyboardSidePaddingLandscape: ManagedPreference.PInt

        init {
            val (primary, secondary) = twinInt(
                R.string.keyboard_side_padding,
                R.string.portrait,
                "keyboard_side_padding",
                0,
                R.string.landscape,
                "keyboard_side_padding_landscape",
                0,
                0,
                300,
                "dp"
            )
            keyboardSidePadding = primary
            keyboardSidePaddingLandscape = secondary
        }

        val keyboardBottomPadding: ManagedPreference.PInt
        val keyboardBottomPaddingLandscape: ManagedPreference.PInt

        init {
            val (primary, secondary) = twinInt(
                R.string.keyboard_bottom_padding,
                R.string.portrait,
                "keyboard_bottom_padding",
                0,
                R.string.landscape,
                "keyboard_bottom_padding_landscape",
                0,
                0,
                100,
                "dp"
            )
            keyboardBottomPadding = primary
            keyboardBottomPaddingLandscape = secondary
        }

        val horizontalCandidateStyle = enumList(
            R.string.horizontal_candidate_style,
            "horizontal_candidate_style",
            HorizontalCandidateMode.AutoFillWidth
        )
        val expandedCandidateStyle = enumList(
            R.string.expanded_candidate_style,
            "expanded_candidate_style",
            ExpandedCandidateStyle.Grid
        )

        val expandedCandidateGridSpanCount: ManagedPreference.PInt
        val expandedCandidateGridSpanCountLandscape: ManagedPreference.PInt

        init {
            val (primary, secondary) = twinInt(
                R.string.expanded_candidate_grid_span_count,
                R.string.portrait,
                "expanded_candidate_grid_span_count_portrait",
                6,
                R.string.landscape,
                "expanded_candidate_grid_span_count_landscape",
                8,
                4,
                12,
            )
            expandedCandidateGridSpanCount = primary
            expandedCandidateGridSpanCountLandscape = secondary
        }

    }

    inner class Candidates :
        ManagedPreferenceCategory(R.string.candidates_window, sharedPreferences) {
        val mode = enumList(
            R.string.show_candidates_window,
            "show_candidates_window",
            FloatingCandidatesMode.InputDevice
        )

        val orientation = enumList(
            R.string.candidates_orientation,
            "candidates_window_orientation",
            FloatingCandidatesOrientation.Automatic
        )

        val windowMinWidth = int(
            R.string.candidates_window_min_width,
            "candidates_window_min_width",
            0,
            0,
            640,
            "dp",
            10
        )

        val windowPadding =
            int(R.string.candidates_window_padding, "candidates_window_padding", 4, 0, 32, "dp")

        val fontSize =
            int(R.string.candidates_font_size, "candidates_window_font_size", 20, 4, 64, "sp")

        val windowRadius =
            int(R.string.candidates_window_radius, "candidates_window_radius", 0, 0, 48, "dp")

        val itemPaddingVertical: ManagedPreference.PInt
        val itemPaddingHorizontal: ManagedPreference.PInt

        init {
            val (primary, secondary) = twinInt(
                R.string.candidates_padding,
                R.string.vertical,
                "candidates_item_padding_vertical",
                2,
                R.string.horizontal,
                "candidates_item_padding_horizontal",
                4,
                0,
                64,
                "dp"
            )
            itemPaddingVertical = primary
            itemPaddingHorizontal = secondary
        }
    }

    inner class Clipboard : ManagedPreferenceCategory(R.string.clipboard, sharedPreferences) {
        val clipboardListening = switch(R.string.clipboard_listening, "clipboard_enable", true)
        val clipboardHistoryLimit = int(
            R.string.clipboard_limit,
            "clipboard_limit",
            10,
        ) { clipboardListening.getValue() }
        val clipboardSuggestion = switch(
            R.string.clipboard_suggestion, "clipboard_suggestion", true
        ) { clipboardListening.getValue() }
        val clipboardItemTimeout = int(
            R.string.clipboard_suggestion_timeout,
            "clipboard_item_timeout",
            30,
            -1,
            Int.MAX_VALUE,
            "s"
        ) { clipboardListening.getValue() && clipboardSuggestion.getValue() }
        val clipboardReturnAfterPaste = switch(
            R.string.clipboard_return_after_paste, "clipboard_return_after_paste", false
        ) { clipboardListening.getValue() }
        val clipboardMaskSensitive = switch(
            R.string.clipboard_mask_sensitive, "clipboard_mask_sensitive", true
        ) { clipboardListening.getValue() }
    }

    inner class Symbols : ManagedPreferenceCategory(R.string.emoji_and_symbols, sharedPreferences) {
        val hideUnsupportedEmojis = switch(
            R.string.hide_unsupported_emojis,
            "hide_unsupported_emojis",
            true
        )

        val defaultEmojiSkinTone = enumList(
            R.string.default_emoji_skin_tone,
            "default_emoji_skin_tone",
            EmojiModifier.SkinTone.Default,
        )
    }

    private val providers = mutableListOf<ManagedPreferenceProvider>()

    fun <T : ManagedPreferenceProvider> registerProvider(
        providerF: (SharedPreferences) -> T
    ): T {
        val provider = providerF(sharedPreferences)
        providers.add(provider)
        return provider
    }

    private fun <T : ManagedPreferenceProvider> T.register() = this.apply {
        registerProvider { this }
    }

    val internal = Internal().register()
    val keyboard = Keyboard().register()
    val candidates = Candidates().register()
    val clipboard = Clipboard().register()
    val symbols = Symbols().register()
    val advanced = Advanced().register()

    @Keep
    private val onSharedPreferenceChangeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null) return@OnSharedPreferenceChangeListener
            providers.forEach {
                it.fireChange(key)
            }
        }

    @RequiresApi(Build.VERSION_CODES.N)
    fun syncToDeviceEncryptedStorage() {
        val ctx = appContext.createDeviceProtectedStorageContext()
        val sp = PreferenceManager.getDefaultSharedPreferences(ctx)
        sp.edit {
            listOf(
                internal.verboseLog,
                internal.editorInfoInspector,
                internal.wpTouchBias,
                internal.wpLiveCalibration,
                internal.wpJoystickCustomColor,
                internal.wpJoystickAnchorX,
                internal.wpJoystickAnchorY,
                internal.wpOneHandedMode,
                advanced.ignoreSystemCursor,
                advanced.disableAnimation,
                advanced.vivoKeypressWorkaround
            ).forEach {
                it.putValueTo(this@edit)
            }
            listOf(
                keyboard,
                candidates,
                clipboard
            ).forEach { category ->
                category.managedPreferences.forEach {
                    it.value.putValueTo(this@edit)
                }
            }
        }
    }

    companion object {
        private var instance: AppPrefs? = null

        /**
         * MUST call before use
         */
        fun init(sharedPreferences: SharedPreferences) {
            if (instance != null)
                return
            // One-time migrations for overwrite-installs from earlier builds
            val migVer = sharedPreferences.getInt("wp_prefs_migration_version", 0)
            if (migVer < 3) {
                sharedPreferences.edit {
                    if (migVer < 1) {
                        if (sharedPreferences.getString("swipe_symbol_behavior", null) == "Down") {
                            putString("swipe_symbol_behavior", SwipeSymbolDirection.Up.name)
                        }
                        if (sharedPreferences.getString("space_long_press_behavior", null) == "None") {
                            putString("space_long_press_behavior", SpaceLongPressBehavior.Enumerate.name)
                        }
                    }
                    if (migVer < 2) {
                        if (sharedPreferences.getString("wp_sound_profile", null) == "WpOriginal") {
                            putString("wp_sound_profile", WpSoundProfile.MinimalTick.name)
                        }
                    }
                    if (migVer < 3) {
                        putBoolean("wp_keyboard_handwriting", false)
                    }
                    putInt("wp_prefs_migration_version", 3)
                }
            }
            instance = AppPrefs(sharedPreferences)
            sharedPreferences.registerOnSharedPreferenceChangeListener(getInstance().onSharedPreferenceChangeListener)
        }

        fun getInstance() = instance!!
    }
}