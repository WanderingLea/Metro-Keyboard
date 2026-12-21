/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.behavior

import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceFragment

/**
 * Fallback base keyboard settings screen (all Metro & core keyboard options now live natively
 * inside WpSettingsCategoryFragment's Appearance & Input categories with zero duplication).
 */
class KeyboardSettingsFragment : ManagedPreferenceFragment(AppPrefs.getInstance().keyboard) {

    // All keys managed in our unified Metro category pages / dedicated activities (zero duplicates)
    private val movedKeys = setOf(
        "haptic_on_keypress",
        "haptic_on_long_press",
        "haptic_on_keyup",
        "haptic_on_repeat",
        "button_vibration_press_milliseconds",
        "button_vibration_press_amplitude",
        "sound_on_keypress",
        "wp_sound_profile",
        "button_sound_volume",
        "wp_caret_joystick",
        "wp_joystick_haptic",
        "wp_joystick_color",
        "wp_joystick_scale_portrait",
        "wp_joystick_halo_radius",
        "wp_joystick_dot_radius",
        "wp_joystick_touch_radius",
        "wp_joystick_arrow_distance",
        "wp_joystick_arrow_size",
        "wp_joystick_arrow_stroke",
        "wp_joystick_arrow_corner_radius",
        "wp_joystick_arrow_outline",
        "wp_joystick_stage2_extra",
        "wp_joystick_anim_mode",
        "wp_joystick_anim_duration",
        "wp_composing_cursor_at_end",
        "wp_joystick_move_composing",
        "wp_joystick_move_selection",
        "wp_joystick_double_tap_selection",
        "wp_keyboard_handwriting",
        "wp_handwriting_auto_commit",
        "wp_handwriting_pause_ms",
        "wp_english_auto_cap",
        "wp_double_space_period",
        "wp_numpad_symbol_strip",
        "wp_highlight_enter_key",
        "wp_remove_bottom_inset",
        "wp_custom_font_enabled",
        "wp_touch_calibration",
        "wp_space_swipe_switch_lang"
    )

    private val sizeKeys = setOf(
        "keyboard_height_percent_base",
        "keyboard_height_percent",
        "keyboard_side_padding",
        "keyboard_bottom_padding",
        "horizontal_candidate_style",
        "expanded_candidate_style",
        "expanded_candidate_grid_span_count"
    )

    private val gestureKeys = setOf(
        "swipe_symbol_behavior",
        "long_press_delay",
        "space_key_long_press_behavior",
        "space_swipe_move_cursor",
        "show_lang_switch_key",
        "lang_switch_key_behavior",
        "expand_keypress_area",
        "wp_touch_calibration"
    )

    override fun onPreferenceUiCreated(screen: PreferenceScreen) {
        val ctx = screen.context
        val existing = (0 until screen.preferenceCount).map { screen.getPreference(it) }
        screen.removeAll()

        fun addCategory(title: String): PreferenceCategory =
            PreferenceCategory(ctx).apply {
                this.title = title
                isIconSpaceReserved = false
                screen.addPreference(this)
            }

        val layoutCat = addCategory(org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "键盘尺寸与候选样式", "Dimensions & Candidates"))
        val gestureCat = addCategory(org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "手势与按键行为", "Gestures & Keys"))
        val displayCat = addCategory(org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "显示与辅助功能", "Display & Assistance"))

        existing.forEach { pref ->
            val k = pref.key ?: ""
            if (k in movedKeys) return@forEach
            pref.isIconSpaceReserved = false
            when (k) {
                in sizeKeys -> layoutCat.addPreference(pref)
                in gestureKeys -> gestureCat.addPreference(pref)
                else -> displayCat.addPreference(pref)
            }
        }
    }
}
