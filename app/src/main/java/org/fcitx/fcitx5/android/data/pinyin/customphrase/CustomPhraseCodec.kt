/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Multi-format custom phrase import/export codec supporting:
 * 1. Fcitx5 native format (key,order=value)
 * 2. Rime / Weasel (小狼毫) custom_phrase.txt format (value\tkey[\tweight])
 * 3. iFlytek (讯飞输入法) custom phrase text/ini format (key=value / key,order=value)
 */
package org.fcitx.fcitx5.android.data.pinyin.customphrase

import org.fcitx.fcitx5.android.core.FcitxUtils
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import kotlin.math.absoluteValue

enum class CustomPhraseFormat(val displayName: String, val defaultFileName: String) {
    Fcitx5("Fcitx5 原生格式 (key,order=phrase)", "metro_custom_phrase_fcitx5.txt"),
    Rime("小狼毫 / Rime 格式 (custom_phrase.txt)", "custom_phrase.txt"),
    Iflytek("讯飞输入法格式 (key=phrase)", "metro_custom_phrase_iflytek.txt")
}

data class CustomPhraseImportResult(
    val entries: List<PinyinCustomPhrase>,
    val detectedFormats: Set<CustomPhraseFormat>,
    val skippedLines: Int
)

object CustomPhraseCodec {

    private val asciiKeyRegex = Regex("^[A-Za-z]+$")
    private val fcitxHeaderRegex = Regex("^([A-Za-z]+),(-?\\d+)=(.*)$")
    private val plainKvRegex = Regex("^([A-Za-z]+)=(.*)$")

    /**
     * Decodes raw file bytes with BOM + strict UTF-8 detection, falling back to GB18030
     * (widely used by legacy Windows Weasel / iFlytek phrase exports).
     */
    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
            }
        }
        val utf8Decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            utf8Decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            val gb = runCatching { Charset.forName("GB18030") }.getOrDefault(StandardCharsets.UTF_8)
            String(bytes, gb)
        }
    }

    /**
     * Parses custom phrases from text, auto-detecting Fcitx5, Rime/Weasel, and iFlytek lines.
     */
    fun importFromText(rawText: String): CustomPhraseImportResult {
        val result = ArrayList<PinyinCustomPhrase>()
        val formats = LinkedHashSet<CustomPhraseFormat>()
        var skipped = 0

        rawText.lineSequence().forEach { originalLine ->
            val line = originalLine.trimEnd('\r')
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach

            // Skip section headers such as [ShortPhrase] or [CustomPhrase]
            if (trimmed.startsWith("[") && trimmed.endsWith("]") && !trimmed.contains("=")) {
                return@forEach
            }

            // Check disabled Fcitx5 entry `#key,order=value` vs regular comment `#...` / `;...`
            if (trimmed.startsWith("#")) {
                val body = trimmed.substring(1).trimStart()
                val m = fcitxHeaderRegex.matchEntire(body)
                if (m != null) {
                    val key = m.groupValues[1].lowercase()
                    val order = (m.groupValues[2].toIntOrNull()?.absoluteValue ?: 1).coerceAtLeast(1)
                    val value = unescapeValue(m.groupValues[3])
                    if (value.isNotEmpty()) {
                        result += PinyinCustomPhrase(key, -order, value)
                        formats += CustomPhraseFormat.Fcitx5
                        return@forEach
                    }
                }
                return@forEach
            }
            if (trimmed.startsWith(";") || trimmed.startsWith("//") || trimmed.startsWith("---")) {
                return@forEach
            }

            // 1. Rime / Weasel TSV: `phrase\tcode[\tweight]`
            if (line.contains('\t')) {
                val parts = line.split('\t')
                if (parts.size >= 2) {
                    val candidateValue = parts[0]
                    val candidateKey = parts[1].trim()
                    if (candidateValue.isNotEmpty() && asciiKeyRegex.matches(candidateKey)) {
                        val weight = parts.getOrNull(2)?.trim()?.toIntOrNull()
                        // Map Rime weight (higher = earlier) or default to position 1
                        val order = when {
                            weight == null -> 1
                            weight <= 0 -> 1
                            weight <= 99 -> weight
                            else -> 1
                        }
                        result += PinyinCustomPhrase(
                            key = candidateKey.lowercase(),
                            order = order,
                            value = unescapeValue(candidateValue)
                        )
                        formats += CustomPhraseFormat.Rime
                        return@forEach
                    }
                }
            }

            // 2. Fcitx5 / iFlytek with explicit order: `key,order=value`
            val fcitxMatch = fcitxHeaderRegex.matchEntire(line)
            if (fcitxMatch != null) {
                val key = fcitxMatch.groupValues[1].lowercase()
                val rawOrder = fcitxMatch.groupValues[2].toIntOrNull() ?: 1
                val order = if (rawOrder == 0) 1 else rawOrder
                val value = unescapeValue(fcitxMatch.groupValues[3])
                if (value.isNotEmpty()) {
                    result += PinyinCustomPhrase(key, order, value)
                    formats += CustomPhraseFormat.Fcitx5
                    return@forEach
                }
            }

            // 3. iFlytek simple format: `key=value`
            val plainMatch = plainKvRegex.matchEntire(line)
            if (plainMatch != null) {
                val key = plainMatch.groupValues[1].lowercase()
                val value = unescapeValue(plainMatch.groupValues[2])
                if (value.isNotEmpty()) {
                    result += PinyinCustomPhrase(key, 1, value)
                    formats += CustomPhraseFormat.Iflytek
                    return@forEach
                }
            }

            skipped++
        }

        return CustomPhraseImportResult(result, formats, skipped)
    }

    /**
     * Exports custom phrases to the selected format (UTF-8 text).
     */
    fun exportToText(entries: List<PinyinCustomPhrase>, format: CustomPhraseFormat): String {
        val sb = StringBuilder()
        when (format) {
            CustomPhraseFormat.Fcitx5 -> {
                sb.append("# Metro Keyboard / Fcitx5 Custom Phrases\n")
                sb.append("# Format: key,order=phrase (prefix # to disable)\n")
                entries.forEach { e ->
                    if (!e.enabled) sb.append('#')
                    sb.append(e.serialize()).append('\n')
                }
            }
            CustomPhraseFormat.Rime -> {
                sb.append("# Rime / Weasel (小狼毫) custom_phrase.txt exported by Metro Keyboard\n")
                sb.append("# encoding: utf-8\n")
                sb.append("# Format: phrase<Tab>code<Tab>weight\n")
                entries.forEach { e ->
                    val singleLineValue = e.value.replace("\t", " ").replace("\r\n", "\\n").replace("\n", "\\n")
                    if (!e.enabled) sb.append("# ")
                    sb.append(singleLineValue).append('\t')
                        .append(e.key).append('\t')
                        .append(e.order.absoluteValue.coerceAtLeast(1))
                        .append('\n')
                }
            }
            CustomPhraseFormat.Iflytek -> {
                sb.append("; iFlytek (讯飞输入法) Custom Phrases exported by Metro Keyboard\n")
                sb.append("; Format: key,order=phrase\n")
                entries.forEach { e ->
                    val encoded = e.value.replace("\r\n", "\\n").replace("\n", "\\n")
                    if (!e.enabled) sb.append(';')
                    sb.append(e.key).append(',')
                        .append(e.order.absoluteValue.coerceAtLeast(1))
                        .append('=').append(encoded).append('\n')
                }
            }
        }
        return sb.toString()
    }

    private fun unescapeValue(raw: String): String {
        if (!raw.contains('\\')) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> { out.append('\n'); i += 2 }
                    'r' -> { out.append('\r'); i += 2 }
                    't' -> { out.append('\t'); i += 2 }
                    '\\' -> { out.append('\\'); i += 2 }
                    else -> { out.append(next); i += 2 }
                }
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString()
    }
}
