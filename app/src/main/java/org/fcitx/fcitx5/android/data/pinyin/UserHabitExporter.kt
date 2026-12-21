/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.data.pinyin

import org.fcitx.fcitx5.android.utils.appContext
import timber.log.Timber
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exports user-learned Chinese words (`user.dict`) and live typing frequency statistics
 * (`user.history`) into portable plain-text formats for migrating to Fcitx5 desktop,
 * Rime / Weasel, or any third-party IME converter (e.g. imewlconverter).
 */
object UserHabitExporter {

    enum class ExportFormat(
        val ext: String,
        val mime: String,
        val defaultFileName: String
    ) {
        LIBIME_TXT("txt", "text/plain", "metro_user_dict_fcitx5.txt"),
        RIME_YAML("yaml", "text/plain", "metro_user_dict.dict.yaml"),
        UNIVERSAL_TSV("tsv", "text/tab-separated-values", "metro_typing_habits.tsv")
    }

    data class HabitEntry(
        val word: String,
        val pinyin: String, // apostrophe-separated (e.g. `pin'yin`) or empty if history-only
        val freq: Int,
        val source: String  // "user.dict", "user.history", or "both"
    )

    data class ExportSummary(
        val userDictCount: Int,
        val historyWordCount: Int,
        val totalExported: Int
    )

    fun collectHabits(): Triple<List<HabitEntry>, Int, Int> {
        val cache = appContext.cacheDir
        val dictMap = LinkedHashMap<String, Pair<String, Int>>() // word -> (pinyin, weight)
        val historyFreq = LinkedHashMap<String, Int>() // word -> frequency count

        // 1. Dump user.dict via libime JNI
        val userDictFile = PinyinDictManager.userDictFile()
        if (userDictFile.exists() && userDictFile.length() > 0L) {
            val tmpDict = File(cache, "export_user_dict.txt")
            try {
                PinyinDictManager.exportUserDictText(userDictFile.absolutePath, tmpDict.absolutePath)
                tmpDict.forEachLine(Charsets.UTF_8) { rawLine ->
                    val line = rawLine.trim()
                    if (line.isEmpty()) return@forEachLine
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 2) {
                        val word = parts[0]
                        val py = parts[1]
                        val w = parts.getOrNull(2)?.toIntOrNull() ?: 1
                        val existing = dictMap[word]
                        if (existing == null || w > existing.second) {
                            dictMap[word] = py to w
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "Failed to dump user.dict")
            } finally {
                tmpDict.delete()
            }
        }

        // 2. Dump user.history via libime HistoryBigram::dump JNI
        val historyFile = PinyinDictManager.userHistoryFile()
        if (historyFile.exists() && historyFile.length() > 0L) {
            val tmpHist = File(cache, "export_user_history.txt")
            try {
                PinyinDictManager.exportUserHistoryText(historyFile.absolutePath, tmpHist.absolutePath)
                parseHistoryDump(tmpHist, historyFreq)
            } catch (e: Exception) {
                Timber.w(e, "Failed to dump user.history")
            } finally {
                tmpHist.delete()
            }
        }

        // Merge user.dict + user.history into a frequency-sorted list
        val merged = ArrayList<HabitEntry>(dictMap.size + historyFreq.size)
        val seenWords = HashSet<String>(dictMap.size + historyFreq.size)

        for ((word, pair) in dictMap) {
            val hCount = historyFreq[word]
            val finalFreq = maxOf(pair.second, hCount ?: 0, 1)
            val src = if (hCount != null) "both" else "user.dict"
            merged.add(HabitEntry(word, pair.first, finalFreq, src))
            seenWords.add(word)
        }
        for ((word, count) in historyFreq) {
            if (word !in seenWords) {
                merged.add(HabitEntry(word, "", count.coerceAtLeast(1), "user.history"))
            }
        }

        merged.sortWith(compareByDescending<HabitEntry> { it.freq }.thenBy { it.word })
        return Triple(merged, dictMap.size, historyFreq.size)
    }

    /**
     * Parses `libime::HistoryBigram::dump()` plain-text output.
     * Each pool dumps sentence lines (`word1 word2 ...` or `word|code ...`) and/or unigram counts.
     */
    private fun parseHistoryDump(file: File, outFreq: MutableMap<String, Int>) {
        val ignoredTokens = setOf("<s>", "</s>", "<unk>", "")
        file.forEachLine(Charsets.UTF_8) { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("[")) return@forEachLine
            val tokens = line.split(Regex("\\s+"))
            for (tok in tokens) {
                // HistoryBigram dump may append `|code` when code-aware; strip after `|`
                val clean = tok.substringBefore('|').trim()
                if (clean in ignoredTokens) continue
                // Skip pure numeric metadata lines
                if (clean.all { it.isDigit() || it == '.' || it == '-' }) continue
                // Only keep meaningful words (CJK or mixed words, at least 1 CJK char)
                if (clean.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) {
                    outFreq[clean] = (outFreq[clean] ?: 0) + 1
                }
            }
        }
    }

    fun exportToStream(format: ExportFormat, dest: OutputStream): Result<ExportSummary> = runCatching {
        val (entries, dictCount, histCount) = collectHabits()
        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val sb = StringBuilder(entries.size * 28 + 256)
        var exportedCount = 0

        when (format) {
            ExportFormat.LIBIME_TXT -> {
                // libime_pinyindict requires valid pinyin column; export all entries with pinyin
                for (e in entries) {
                    if (e.pinyin.isBlank()) continue
                    sb.append(e.word).append(' ').append(e.pinyin).append(' ').append(e.freq).append('\n')
                    exportedCount++
                }
            }
            ExportFormat.RIME_YAML -> {
                sb.append("# Rime user dictionary exported by Metro Keyboard ($nowStr)\n")
                sb.append("---\n")
                sb.append("name: metro_user_dict\n")
                sb.append("version: \"$nowStr\"\n")
                sb.append("sort: by_weight\n")
                sb.append("...\n")
                for (e in entries) {
                    if (e.pinyin.isBlank()) continue
                    val spacePinyin = e.pinyin.replace('\'', ' ')
                    sb.append(e.word).append('\t').append(spacePinyin).append('\t').append(e.freq).append('\n')
                    exportedCount++
                }
            }
            ExportFormat.UNIVERSAL_TSV -> {
                sb.append("# Metro Keyboard Personal Words & Typing Frequency Export ($nowStr)\n")
                sb.append("# Columns: word<TAB>pinyin<TAB>frequency<TAB>source\n")
                for (e in entries) {
                    val spacePinyin = e.pinyin.replace('\'', ' ')
                    sb.append(e.word).append('\t')
                        .append(spacePinyin).append('\t')
                        .append(e.freq).append('\t')
                        .append(e.source).append('\n')
                    exportedCount++
                }
            }
        }

        dest.write(sb.toString().toByteArray(Charsets.UTF_8))
        dest.flush()
        ExportSummary(dictCount, histCount, exportedCount)
    }
}
