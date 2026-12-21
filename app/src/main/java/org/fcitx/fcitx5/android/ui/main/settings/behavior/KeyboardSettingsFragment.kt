/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.behavior

import android.content.Intent
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceFragment
import org.fcitx.fcitx5.android.input.wp.TouchCalibrationActivity
import org.fcitx.fcitx5.android.input.wp.TouchCalibrationManager
import org.fcitx.fcitx5.android.input.wp.WpJoystickSettingsActivity
import org.fcitx.fcitx5.android.input.wp.WpSoundHapticActivity

/**
 * Cleanly grouped Keyboard Layout, Calibration & Gesture settings.
 * Sound/Haptics and Cursor Pointing Stick live in their dedicated WP Metro pages for clarity.
 */
class KeyboardSettingsFragment : ManagedPreferenceFragment(AppPrefs.getInstance().keyboard) {

    private var calibrationPref: Preference? = null

    // Keys managed in dedicated WpSoundHapticActivity / WpJoystickSettingsActivity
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
        "wp_joystick_anim_duration"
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

        // 1. Quick links to dedicated WP Metro sub-pages
        val quickCat = addCategory(org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "快捷入口", "Quick Links"))
        quickCat.addPreference(Preference(ctx).apply {
            key = "link_sound_haptic"
            title = org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "声音与触感", "Sound & Haptics")
            summary = org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "按键音效包、自定义导入与振动反馈", "Sound packs, import & haptics")
            isIconSpaceReserved = false
            setOnPreferenceClickListener {
                startActivity(Intent(ctx, WpSoundHapticActivity::class.java))
                true
            }
        })
        quickCat.addPreference(Preference(ctx).apply {
            key = "link_joystick"
            title = org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "光标小红点", "Pointing Stick")
            summary = org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "锚点、触发半径、箭头与配色", "Anchor, radius, arrows & colors")
            isIconSpaceReserved = false
            setOnPreferenceClickListener {
                startActivity(Intent(ctx, WpJoystickSettingsActivity::class.java))
                true
            }
        })
        calibrationPref = Preference(ctx).apply {
            key = "wp_run_calibration_action"
            setTitle(R.string.wp_run_calibration)
            summary = TouchCalibrationManager.statusSummary(ctx)
            isIconSpaceReserved = false
            setOnPreferenceClickListener {
                startActivity(Intent(ctx, TouchCalibrationActivity::class.java))
                true
            }
        }.also { quickCat.addPreference(it) }

        val layoutCat = addCategory("键盘尺寸与候选样式")
        val gestureCat = addCategory("矫正、手势与按键行为")
        val displayCat = addCategory("显示与辅助功能")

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

    override fun onResume() {
        super.onResume()
        calibrationPref?.summary = TouchCalibrationManager.statusSummary()
    }
}
