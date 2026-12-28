/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.input.picker

import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.popup.PopupPreset
import org.fcitx.fcitx5.android.input.popup.EmojiModifier
import org.fcitx.fcitx5.android.input.wp.WpCustomPickerStore

interface PickerPolicy {
    /**
     * Whether Picker should include this symbol
     */
    fun filter(raw: String): Boolean

    /**
     * Actual string to commit when this symbol was selected
     */
    fun transform(raw: String): String

    /**
     * Long press options for this symbol
     */
    fun variants(raw: String): Array<String>? = null

    /**
     * Return different value to make the Picker rebuild all pages on attach
     */
    fun invalidateKey(): Any
}

open class DefaultPickerPolicy : PickerPolicy {
    override fun filter(raw: String) = true
    override fun transform(raw: String) = raw
    override fun invalidateKey(): Any = WpCustomPickerStore.version
}

/**
 * Emoji policy: filter unsupported glyph, transform skintone, rebuild on preference changes
 */
class EmojiPickerPolicy : PickerPolicy {
    data class Prefs(
        val hideUnsupportedEmojis: Boolean,
        val defaultSkinTone: EmojiModifier.SkinTone,
        val customStoreVersion: Int
    )

    private val symbolPrefs = AppPrefs.getInstance().symbols
    private val hideUnsupportedEmojis by symbolPrefs.hideUnsupportedEmojis
    private val defaultSkinTone by symbolPrefs.defaultEmojiSkinTone

    private val prefs get() = Prefs(hideUnsupportedEmojis, defaultSkinTone, WpCustomPickerStore.version)

    override fun filter(raw: String): Boolean {
        return if (hideUnsupportedEmojis) EmojiModifier.isValidEmoji(raw) else true
    }

    override fun transform(raw: String): String {
        return EmojiModifier.getPreferredTone(raw, defaultSkinTone)
    }

    override fun variants(raw: String) = EmojiModifier.produceSkinTones(raw, defaultSkinTone)

    override fun invalidateKey(): Prefs = prefs
}

class SymbolPickerPolicy : DefaultPickerPolicy() {
    override fun variants(raw: String) = PopupPreset[raw]
}
