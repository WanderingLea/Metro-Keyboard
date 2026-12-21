/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.data.pinyin.dict

import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.data.DataManager
import org.fcitx.fcitx5.android.data.pinyin.PinyinDictManager
import org.fcitx.fcitx5.android.utils.appContext
import org.fcitx.fcitx5.android.utils.errorArg
import timber.log.Timber
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.lang.ref.SoftReference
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
        var charPinyinMap: Map<Int, String>? = null
        val declaredColumns = mutableListOf<String>()

        BufferedReader(InputStreamReader(FileInputStream(file), Charsets.UTF_8)).use { reader ->
            BufferedWriter(OutputStreamWriter(FileOutputStream(dest), Charsets.UTF_8)).use { writer ->
                var sawFrontMatterStart = false
                var inFrontMatter = false
                var inColumnsBlock = false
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
                            inColumnsBlock = false
                        } else if (trimmed.startsWith("columns:")) {
                            inColumnsBlock = true
                        } else if (inColumnsBlock) {
                            if (trimmed.startsWith("-")) {
                                val colName = trimmed.removePrefix("-").trim().lowercase()
                                if (colName.isNotEmpty()) declaredColumns.add(colName)
                            } else if (trimmed.contains(":")) {
                                inColumnsBlock = false
                            }
                        }
                        continue
                    }
                    if (trimmed == "...") continue

                    val cols = line.split('\t')
                    if (cols.isEmpty()) continue
                    val word = cols[0].trim()
                    if (word.isEmpty() || word.any { it.isWhitespace() }) continue

                    val declaredNoCode = declaredColumns.isNotEmpty() && "code" !in declaredColumns
                    var normalizedSyllables: String? = null
                    var rawWeight = 0.0

                    if (!declaredNoCode && cols.size >= 2) {
                        val col1 = cols[1].trim()
                        // If col1 is a pure number (e.g. `word\t100`), treat as weight without explicit pinyin
                        val col1AsNum = col1.toDoubleOrNull()
                        if (col1AsNum == null && col1.isNotEmpty()) {
                            normalizedSyllables = normalizePinyinToLibime(col1)
                            if (normalizedSyllables != null) {
                                rawWeight = cols.getOrNull(2)?.trim()?.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.0
                            }
                        } else if (col1AsNum != null) {
                            rawWeight = col1AsNum.coerceAtLeast(0.0)
                        }
                    } else if (declaredNoCode) {
                        val wIdx = declaredColumns.indexOf("weight")
                        if (wIdx >= 1) {
                            rawWeight = cols.getOrNull(wIdx)?.trim()?.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.0
                        } else if (cols.size >= 2) {
                            rawWeight = cols[1].trim().toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.0
                        }
                    }

                    // Auto-annotate pinyin-less Rime entries (e.g. rime-ice tencent.dict.yaml) using
                    // built-in libime sc.dict + extb.dict primary character pronunciations
                    if (normalizedSyllables == null) {
                        val isLikelyPinyinLess = declaredNoCode || cols.size == 1 ||
                            (cols.size == 2 && cols[1].trim().toDoubleOrNull() != null)
                        if (!isLikelyPinyinLess) continue
                        val map = charPinyinMap ?: loadBuiltinPrimaryCharPinyinMap().also { charPinyinMap = it }
                        normalizedSyllables = annotateWordWithCharMap(word, map) ?: continue
                    }

                    // Write raw Rime weight into intermediate text; the mandatory DictWeightNormalizer
                    // admission pipeline inside TextDictionary.toLibIMEDictionary() will log-map
                    // positive frequencies into libime's safe [-0.8, 0.0] / [-1.2, -0.35] cost band.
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

        @Volatile
        private var cachedPrimaryCharMap: SoftReference<Map<Int, String>>? = null

        private fun loadBuiltinPrimaryCharPinyinMap(): Map<Int, String> {
            cachedPrimaryCharMap?.get()?.let { return it }
            synchronized(this) {
                cachedPrimaryCharMap?.get()?.let { return it }
                runCatching { System.loadLibrary("native-lib") }
                val bestPinyin = HashMap<Int, String>(28000)
                val bestScore = HashMap<Int, Float>(28000)
                bestPinyin['〇'.code] = "ling"
                bestScore['〇'.code] = 0f

                fun ingestDict(dictFile: File, onlyFillMissing: Boolean) {
                    if (!dictFile.isFile) return
                    val tmpTxt = File(appContext.cacheDir, "char_py_${System.nanoTime()}_${dictFile.name}.txt")
                    try {
                        PinyinDictManager.pinyinDictConv(
                            dictFile.absolutePath,
                            tmpTxt.absolutePath,
                            PinyinDictManager.MODE_BIN_TO_TXT
                        )
                        tmpTxt.bufferedReader(Charsets.UTF_8).use { reader ->
                            while (true) {
                                val line = reader.readLine() ?: break
                                val sp1 = line.indexOf(' ')
                                if (sp1 <= 0) continue
                                val hanzi = line.substring(0, sp1)
                                if (hanzi.codePointCount(0, hanzi.length) != 1) continue
                                val cp = hanzi.codePointAt(0)
                                if (onlyFillMissing && bestPinyin.containsKey(cp)) continue
                                val sp2 = line.indexOf(' ', sp1 + 1)
                                val py = (if (sp2 > sp1) line.substring(sp1 + 1, sp2) else line.substring(sp1 + 1)).trim()
                                if (py.isEmpty() || !py.all { it in 'a'..'z' }) continue
                                val score = if (sp2 > sp1) {
                                    line.substring(sp2 + 1).trim().toFloatOrNull() ?: 0f
                                } else 0f
                                val prev = bestScore[cp]
                                if (prev == null || score > prev) {
                                    bestScore[cp] = score
                                    bestPinyin[cp] = py
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        Timber.w(t, "RimeYamlDictionary: failed to read char map from ${dictFile.name}")
                    } finally {
                        tmpTxt.delete()
                    }
                }

                ingestDict(File(DataManager.dataDir, "usr/share/libime/sc.dict"), onlyFillMissing = false)
                ingestDict(File(DataManager.dataDir, "usr/share/libime/extb.dict"), onlyFillMissing = true)
                Timber.i("RimeYamlDictionary: built primary single-char pinyin table (${bestPinyin.size} chars)")
                cachedPrimaryCharMap = SoftReference(bestPinyin)
                return bestPinyin
            }
        }

        private fun annotateWordWithCharMap(word: String, charMap: Map<Int, String>): String? {
            val sb = StringBuilder(word.length * 4)
            var idx = 0
            while (idx < word.length) {
                val cp = word.codePointAt(idx)
                idx += Character.charCount(cp)
                val py = charMap[cp] ?: return null
                if (sb.isNotEmpty()) sb.append('\'')
                sb.append(py)
            }
            return if (sb.isNotEmpty()) sb.toString() else null
        }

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
