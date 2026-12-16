/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Based on Windows Phone 8 official accent palette (MetroWin-Keyboard)
 */
package org.fcitx.fcitx5.android.input.wp

import androidx.annotation.ColorInt
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceEnum
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeMonet

enum class WpAccent(
    override val stringRes: Int,
    @ColorInt val color: Int
) : ManagedPreferenceEnum {
    Cyan(R.string.wp_accent_cyan, 0xFF1BA1E2.toInt()),
    Cobalt(R.string.wp_accent_cobalt, 0xFF0050EF.toInt()),
    Red(R.string.wp_accent_red, 0xFFE51400.toInt()),
    Crimson(R.string.wp_accent_crimson, 0xFFA20025.toInt()),
    Orange(R.string.wp_accent_orange, 0xFFFA6800.toInt()),
    Amber(R.string.wp_accent_amber, 0xFFF0A30A.toInt()),
    Emerald(R.string.wp_accent_emerald, 0xFF008A00.toInt()),
    Green(R.string.wp_accent_green, 0xFF60A917.toInt()),
    Lime(R.string.wp_accent_lime, 0xFFA4C400.toInt()),
    Teal(R.string.wp_accent_teal, 0xFF00ABA9.toInt()),
    Indigo(R.string.wp_accent_indigo, 0xFF6A00FF.toInt()),
    Violet(R.string.wp_accent_violet, 0xFFAA00FF.toInt()),
    Magenta(R.string.wp_accent_magenta, 0xFFD80073.toInt()),
    Pink(R.string.wp_accent_pink, 0xFFF472D0.toInt()),
    Yellow(R.string.wp_accent_yellow, 0xFFD8C100.toInt()),
    Brown(R.string.wp_accent_brown, 0xFF825A2C.toInt()),
    Olive(R.string.wp_accent_olive, 0xFF6D8764.toInt()),
    Steel(R.string.wp_accent_steel, 0xFF647687.toInt()),
    Mauve(R.string.wp_accent_mauve, 0xFF76608A.toInt()),
    Sienna(R.string.wp_accent_sienna, 0xFF7A3B3F.toInt());
}

enum class WpSoundProfile(override val stringRes: Int) : ManagedPreferenceEnum {
    MinimalTick(R.string.wp_sound_profile_minimal_tick),
    NkCream(R.string.wp_sound_profile_nk_cream),
    KailhBoxWhite(R.string.wp_sound_profile_kailh_box_white),
    CherryMxBrown(R.string.wp_sound_profile_cherry_brown),
    CherryMxRed(R.string.wp_sound_profile_cherry_red),
    TealiosV2(R.string.wp_sound_profile_tealios),
    CustomFile(R.string.wp_sound_profile_custom),
    SystemDefault(R.string.wp_sound_profile_system);
}

enum class WpJoystickAnimMode(override val stringRes: Int) : ManagedPreferenceEnum {
    Default(R.string.wp_joystick_anim_mode_default),
    Custom(R.string.wp_joystick_anim_mode_custom);
}

enum class WpJoystickColorMode(override val stringRes: Int) : ManagedPreferenceEnum {
    DynamicSystem(R.string.wp_joystick_color_dynamic),
    ThinkPadRed(R.string.wp_joystick_color_red),
    FollowAccent(R.string.wp_joystick_color_accent),
    Custom(R.string.wp_joystick_color_custom);

    companion object {
        const val THINKPAD_RED: Int = 0xFFE51400.toInt()

        @ColorInt
        fun resolveDotColor(
            theme: Theme,
            mode: WpJoystickColorMode,
            @ColorInt customColor: Int
        ): Int = when (mode) {
            DynamicSystem -> {
                val monet = if (theme.isDark) ThemeMonet.getDark() else ThemeMonet.getLight()
                monet.accentKeyBackgroundColor
            }
            ThinkPadRed -> THINKPAD_RED
            FollowAccent -> theme.accentKeyBackgroundColor
            Custom -> customColor
        }
    }
}
