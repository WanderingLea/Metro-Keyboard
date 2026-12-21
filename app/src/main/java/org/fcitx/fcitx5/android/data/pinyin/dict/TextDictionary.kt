/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.pinyin.dict

import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.pinyin.PinyinDictManager
import org.fcitx.fcitx5.android.utils.errorArg
import java.io.File

class TextDictionary(file: File) : PinyinDictionary() {
    override var file: File = file
        private set

    override val type: Type = Type.Text

    init {
        ensureFileExists()
        if (file.extension != type.ext)
            errorArg(R.string.exception_text_dict_filename, file.name)
    }

    override fun toTextDictionary(dest: File): TextDictionary {
        ensureTxt(dest)
        file.copyTo(dest)
        return TextDictionary(dest)
    }

    override fun toLibIMEDictionary(dest: File): LibIMEDictionary =
        toLibIMEDictionary(dest, DictWeightNormalizer.WeightTier.GENERAL)

    fun toLibIMEDictionary(
        dest: File,
        tier: DictWeightNormalizer.WeightTier
    ): LibIMEDictionary {
        ensureBin(dest)
        // Mandatory weight admission gate for all text-derived dictionaries (.txt, .scel, .dict.yaml)
        val normalizedTmp = File(dest.parentFile ?: file.parentFile, ".norm_${System.nanoTime()}_${file.name}")
        return try {
            val stats = DictWeightNormalizer.normalizeTextDictFile(file, normalizedTmp, tier)
            val compileInput = if (stats.rewritten) normalizedTmp else file
            PinyinDictManager.pinyinDictConv(
                compileInput.absolutePath,
                dest.absolutePath,
                PinyinDictManager.MODE_TXT_TO_BIN
            )
            LibIMEDictionary(dest)
        } finally {
            normalizedTmp.delete()
        }
    }
}