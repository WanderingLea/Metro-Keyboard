/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import android.os.Build
import java.util.Locale

/**
 * Lightweight bilingual UI helper for custom Metro screens.
 * Respects Android per-app and system locale configurations cleanly.
 */
object WpL10n {

    fun isChinese(context: Context? = null): Boolean {
        val locale = if (context != null) {
            val cfg = context.resources.configuration
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                cfg.locales[0]
            } else {
                @Suppress("DEPRECATION")
                cfg.locale
            }
        } else {
            Locale.getDefault()
        }
        return locale?.language.equals("zh", ignoreCase = true)
    }

    fun t(context: Context?, zh: String, en: String): String =
        if (isChinese(context)) zh else en

    fun t(zh: String, en: String): String =
        if (isChinese(null)) zh else en
}
