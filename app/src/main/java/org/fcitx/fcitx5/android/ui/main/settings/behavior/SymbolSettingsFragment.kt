/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2025 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.behavior

import android.content.Intent
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceFragment
import org.fcitx.fcitx5.android.input.wp.WpCustomPickerActivity
import org.fcitx.fcitx5.android.input.wp.WpCustomPickerStore

class SymbolSettingsFragment : ManagedPreferenceFragment(AppPrefs.getInstance().symbols) {

    private var customPref: Preference? = null

    override fun onPreferenceUiCreated(screen: PreferenceScreen) {
        val ctx = screen.context
        customPref = Preference(ctx).apply {
            key = "wp_custom_picker_manage"
            setTitle(R.string.wp_custom_picker_title)
            isIconSpaceReserved = false
            setOnPreferenceClickListener {
                startActivity(Intent(ctx, WpCustomPickerActivity::class.java))
                true
            }
        }.also { screen.addPreference(it) }
        refreshSummary()
    }

    override fun onResume() {
        super.onResume()
        refreshSummary()
    }

    private fun refreshSummary() {
        val ctx = context ?: return
        val kCount = WpCustomPickerStore.getCustomKaomoji(ctx).size
        val eCount = WpCustomPickerStore.getCustomEmojis(ctx).size
        customPref?.summary = "已自定义 $kCount 条颜文字 · $eCount 条 Emoji（点击添加或删除）"
    }
}
