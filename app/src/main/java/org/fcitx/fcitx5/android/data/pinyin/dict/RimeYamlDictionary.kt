/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.data.pinyin.dict

import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.pinyin.PinyinDictManager
import org.fcitx.fcitx5.android.utils.errorArg
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.Normalizer

/**
 * Imports Rime / Weasel / Rime-Ice / Wanxiang `.dict.yaml` dictionaries into native libime `.dict`.
 * Supports:
 * - Standard `word<TAB>pinyin[<TAB>weight]` rows after YAML `...` header (or raw without header)
 * - Plain ASCII pinyin (`ni hao`), tone-numbered (`ni3 hao3`), and Unicode tone-marked (`ā bà`, `lǜ`)
 * - Optional auxiliary shape codes after `;` (e.g. `ai;x` -> `ai`)
 */
class RimeYamlDictionary(file: File) : PinyinDictionary() {
    override var file: File = file
        private set

    override val type: Type = Type.RimeYaml

    override val name: String
        get() = file.name.removeSuffix(".dict.yaml").removeSuffix(".yaml")

    init {
        ensureFileExists()
        if (!file.name.endsWith(".yaml", ignoreCase = true)) {
            errorArg(R.string.exception_text_dict_filename, file.name)
        }
    }

    override fun toTextDictionary(dest: File): TextDictionary {
        ensureTxt(dest)
        var written = 0
        BufferedReader(InputStreamReader(FileInputStream(file), Charsets.UTF_8)).use { reader ->
            BufferedWriter(OutputStreamWriter(FileOutputStream(dest), Charsets.UTF_8)).use { writer ->
                var sawFrontMatterStart = false
                var inFrontMatter = false
                var lineNum = 0
                while (true) {
                    var line = reader.readLine() ?: break
                    if (lineNum == 0 && line.startsWith("\uFEFF")) {
                        line = line.substring(1)
                    }
                    lineNum++
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) continue

                    if (trimmed == "---" && !sawFrontMatterStart && written == 0) {
                        sawFrontMatterStart = true
                        inFrontMatter = true
                        continue
                    }
                    if (inFrontMatter) {
                        if (trimmed == "...") {
                            inFrontMatter = false
                        }
                        continue
                    }
                    if (trimmed == "...") continue

                    val cols = line.split('\t')
                    if (cols.size < 2) continue
                    val word = cols[0].trim()
                    if (word.isEmpty() || word.any { it.isWhitespace() }) continue
                    val rawPinyin = cols[1].trim()
                    if (rawPinyin.isEmpty()) continue

                    val normalizedSyllables = normalizePinyinToLibime(rawPinyin) ?: continue
                    val rawWeight = cols.getOrNull(2)?.trim()?.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.0

                    // Write raw Rime weight into intermediate text; the mandatory DictWeightNormalizer
                    // admission pipeline inside TextDictionary.toLibIMEDictionary() will log-map
                    // positive frequencies into libime's safe [-1.5, 0.0] cost band.
                    writer.write(word)
                    writer.write(' '.code)
                    writer.write(normalizedSyllables)
                    writer.write(' '.code)
                    writer.write(if (rawWeight == 0.0) "0" else rawWeight.toLong().toString())
                    writer.newLine()
                    written++
                }
            }
        }
        if (written == 0) {
            dest.delete()
            throw IllegalArgumentException("No valid Rime pinyin entries found in ${file.name}")
        }
        return TextDictionary(dest)
    }

    override fun toLibIMEDictionary(dest: File): LibIMEDictionary =
        toLibIMEDictionary(dest, DictWeightNormalizer.WeightTier.GENERAL)

    fun toLibIMEDictionary(
        dest: File,
        tier: DictWeightNormalizer.WeightTier
    ): LibIMEDictionary {
        val txtDict = toTextDictionary()
        return try {
            txtDict.toLibIMEDictionary(dest, tier)
        } finally {
            txtDict.file.delete()
        }
    }

    companion object {
        private val combiningMarks = Regex("\\p{InCombiningDiacriticalMarks}+")

        /**
         * Normalizes a Rime pinyin field like `ā bà`, `lv4 se4`, `pin yin`, or `ai;x ba;y`
         * into libime apostrophe-separated ASCII syllables (`a'ba`, `lv'se`, `pin'yin`, `ai'ba`).
         */
        fun normalizePinyinToLibime(raw: String): String? {
            val tokens = raw.split(' ', '\'', '’')
            val out = ArrayList<String>(tokens.size)
            for (tok in tokens) {
                var s = tok.trim()
                if (s.isEmpty()) continue
                // Strip optional auxiliary shape code (e.g. `ai;x` or `ai[x`)
                val semi = s.indexOf(';')
                if (semi >= 0) s = s.substring(0, semi)
                val brk = s.indexOf('[')
                if (brk >= 0) s = s.substring(0, brk)
                if (s.isEmpty()) continue

                // Map ü and accented ü vowels to 'v' BEFORE stripping diacritics
                s = s.lowercase()
                    .replace('ü', 'v')
                    .replace('ǖ', 'v')
                    .replace('ǘ', 'v')
                    .replace('ǚ', 'v')
                    .replace('ǜ', 'v')
                // Strip remaining Unicode tone diacritics (ā -> a, é -> e, etc.)
                s = Normalizer.normalize(s, Normalizer.Form.NFD)
                s = combiningMarks.replace(s, "")
                // Strip trailing tone digits (1-5)
                s = s.trimEnd { it in '0'..'9' }
                // libime pinyin only accepts pure lowercase ASCII a-z syllables
                if (s.isEmpty() || !s.all { it in 'a'..'z' }) return null
                out.add(s)
            }
            if (out.isEmpty()) return null
            return out.joinToString("'")
        }
    }
}
