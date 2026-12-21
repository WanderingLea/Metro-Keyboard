/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Mandatory Dictionary Weight Admission & Tiered Migration Pipeline for Metro Keyboard.
 *
 * Background:
 *   In libime's PinyinDictionary, the 3rd column is a base-10 log-probability cost offset
 *   (float, neutral = 0.0, fuzzyCost = log10(0.5) ≈ -0.301, typo correction ≈ -3.01).
 *   External dictionaries (Rime .dict.yaml, raw frequency .txt, or third-party .dict files)
 *   often carry raw positive integer frequencies (e.g. 1..1,000,000). Feeding positive values
 *   directly into libime causes every fuzzy/adjacent-key penalty and KenLM language model
 *   score (-1..-12) to be overwhelmed.
 *
 * Tiered Admission Policy (strictly O(1) memory, two-pass streaming):
 *   - GENERAL tier     (ceiling =  0.00, floor = -0.80): modern core vocab & user local dicts.
 *   - SPECIALIZED tier (ceiling = -0.35, floor = -1.20): encyclopedia, poetry, medical, places,
 *     names, ACG, dialects — gently yields to everyday core vocabulary while still beating
 *     character-by-character composition when typing domain phrases.
 */
package org.fcitx.fcitx5.android.data.pinyin.dict

import org.fcitx.fcitx5.android.data.pinyin.PinyinDictManager
import org.fcitx.fcitx5.android.utils.appContext
import timber.log.Timber
import java.io.File
import java.util.Locale
import kotlin.math.ln

object DictWeightNormalizer {

    enum class WeightTier(val ceiling: Double, val floor: Double) {
        GENERAL(ceiling = 0.0, floor = -0.8),
        SPECIALIZED(ceiling = -0.35, floor = -1.2)
    }

    private const val EPSILON = 0.001f
    private const val NEGATIVE_FLOOR = -20.0f

    data class Stats(
        val totalEntries: Int,
        val positiveCount: Int,
        val maxPositiveWeight: Double,
        val rewritten: Boolean
    )

    /**
     * Runs the mandatory admission weight check & tiered migration on a libime text dictionary file.
     * Writes normalized output to [destTxt]. If already compliant for [tier], copies unchanged.
     */
    fun normalizeTextDictFile(
        srcTxt: File,
        destTxt: File,
        tier: WeightTier = WeightTier.GENERAL
    ): Stats {
        var total = 0
        var positiveCount = 0
        var aboveCeilingCount = 0
        var invalidCount = 0
        var maxPositive = 0.0
        val ceilingThreshold = tier.ceiling.toFloat() + EPSILON

        // Pass 1: inspect weight distribution in O(1) memory
        srcTxt.bufferedReader(Charsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                total++
                val w = extractTrailingWeight(line)
                if (w == null) {
                    // 2-column line implicitly defaults to 0.0 in libime
                    if (0f > ceilingThreshold) aboveCeilingCount++
                    continue
                }
                when {
                    w.isNaN() || w.isInfinite() -> invalidCount++
                    w > EPSILON -> {
                        positiveCount++
                        if (w.toDouble() > maxPositive) maxPositive = w.toDouble()
                    }
                    w > ceilingThreshold -> aboveCeilingCount++
                    w < NEGATIVE_FLOOR -> invalidCount++
                }
            }
        }

        if (positiveCount == 0 && aboveCeilingCount == 0 && invalidCount == 0) {
            if (srcTxt.canonicalPath != destTxt.canonicalPath) {
                srcTxt.copyTo(destTxt, overwrite = true)
            }
            return Stats(total, 0, 0.0, rewritten = false)
        }

        val logDenom = if (maxPositive > 0.0) ln(1.0 + maxPositive) else 1.0
        val span = tier.ceiling - tier.floor

        // Pass 2: stream-rewrite weights into [tier.floor, tier.ceiling]
        srcTxt.bufferedReader(Charsets.UTF_8).use { reader ->
            destTxt.bufferedWriter(Charsets.UTF_8).use { writer ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue
                    val sepIdx = findWeightSeparatorIndex(line)
                    if (sepIdx <= 0) {
                        // 2-column entry: append tier ceiling if non-zero
                        writer.write(line.trimEnd())
                        if (tier.ceiling < -0.0005) {
                            writer.write(' '.code)
                            writer.write(formatCost(tier.ceiling))
                        }
                        writer.newLine()
                        continue
                    }
                    val rawToken = line.substring(sepIdx + 1).trim()
                    val w = rawToken.toFloatOrNull()
                    if (w == null) {
                        writer.write(line)
                        writer.newLine()
                        continue
                    }
                    val newCostStr = when {
                        w.isNaN() || w.isInfinite() -> formatCost(tier.ceiling)
                        positiveCount > 0 -> {
                            val mapped = if (w > 0f) {
                                val ratio = (ln(1.0 + w.toDouble()) / logDenom).coerceIn(0.0, 1.0)
                                tier.floor + span * ratio
                            } else {
                                tier.floor
                            }
                            formatCost(mapped)
                        }
                        w > ceilingThreshold -> formatCost(tier.ceiling)
                        w < NEGATIVE_FLOOR -> formatCost(NEGATIVE_FLOOR.toDouble())
                        else -> rawToken
                    }
                    writer.write(line, 0, sepIdx)
                    writer.write(' '.code)
                    writer.write(newCostStr)
                    writer.newLine()
                }
            }
        }

        Timber.i(
            "DictWeightNormalizer: migrated ${srcTxt.name} tier=${tier.name} (entries=$total, positive=$positiveCount, aboveCeil=$aboveCeilingCount, maxW=$maxPositive -> [${tier.floor}, ${tier.ceiling}])"
        )
        return Stats(total, positiveCount, maxPositive, rewritten = true)
    }

    /**
     * Runs the mandatory admission check & tiered migration on a precompiled binary `.dict` file in place.
     * If all weights are already compliant for [tier], skips recompilation immediately.
     */
    fun normalizeBinaryDictInPlace(
        dictFile: File,
        tier: WeightTier = WeightTier.GENERAL
    ): Stats {
        runCatching { System.loadLibrary("native-lib") }
        val tmpTxt = File(appContext.cacheDir, "admit_${System.nanoTime()}_${dictFile.name}.txt")
        val tmpFixedTxt = File(appContext.cacheDir, "admit_${System.nanoTime()}_${dictFile.name}.fixed.txt")
        val tmpBin = File(dictFile.parentFile ?: appContext.cacheDir, ".admit_tmp_${dictFile.name}")
        try {
            PinyinDictManager.pinyinDictConv(
                dictFile.absolutePath,
                tmpTxt.absolutePath,
                PinyinDictManager.MODE_BIN_TO_TXT
            )
            val stats = normalizeTextDictFile(tmpTxt, tmpFixedTxt, tier)
            if (!stats.rewritten) {
                return stats
            }
            PinyinDictManager.pinyinDictConv(
                tmpFixedTxt.absolutePath,
                tmpBin.absolutePath,
                PinyinDictManager.MODE_TXT_TO_BIN
            )
            if (tmpBin.isFile && tmpBin.length() > 0L) {
                val origMod = dictFile.lastModified()
                if (!tmpBin.renameTo(dictFile)) {
                    tmpBin.copyTo(dictFile, overwrite = true)
                }
                if (origMod > 0L) dictFile.setLastModified(origMod)
            }
            return stats
        } finally {
            tmpTxt.delete()
            tmpFixedTxt.delete()
            tmpBin.delete()
        }
    }

    private fun findWeightSeparatorIndex(line: String): Int {
        val trimmedEnd = line.trimEnd()
        if (trimmedEnd.isEmpty()) return -1
        var i = trimmedEnd.length - 1
        while (i >= 0 && !trimmedEnd[i].isWhitespace()) i--
        if (i <= 0) return -1
        var j = i - 1
        while (j >= 0 && trimmedEnd[j].isWhitespace()) j--
        var hasEarlierSep = false
        while (j >= 0) {
            if (trimmedEnd[j].isWhitespace()) {
                hasEarlierSep = true
                break
            }
            j--
        }
        return if (hasEarlierSep) i else -1
    }

    private fun extractTrailingWeight(line: String): Float? {
        val idx = findWeightSeparatorIndex(line)
        if (idx <= 0) return null
        return line.substring(idx + 1).trim().toFloatOrNull()
    }

    private fun formatCost(value: Double): String {
        if (value > -0.0005) return "0"
        return String.format(Locale.US, "%.3f", value)
    }
}
