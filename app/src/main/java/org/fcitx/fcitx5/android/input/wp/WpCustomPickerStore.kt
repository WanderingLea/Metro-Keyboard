/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * UTF-8 JSON persistence for user-defined custom emojis and kaomoji (safe for backslashes, asterisks,
 * quotes, and rare Unicode characters).
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

object WpCustomPickerStore {

    private const val DIR_NAME = "wp_custom_picker"
    private const val EMOJI_FILE = "custom_emojis.json"
    private const val KAOMOJI_FILE = "custom_kaomoji.json"

    private val versionCounter = AtomicInteger(1)

    val version: Int get() = versionCounter.get()

    private fun categoryFile(group: String) =
        "category_" + android.net.Uri.encode(group) + ".json"

    fun category(context: Context, group: String) = loadList(context, categoryFile(group))

    @Synchronized
    fun changeCategory(context: Context, group: String, raw: String, remove: Boolean = false): Boolean {
        val item = raw.trim('\r', '\n')
        if (item.isBlank() || item == "+ 添加") return false
        val items = category(context, group)
        items.remove(item)
        if (!remove) items.add(0, item)
        saveList(context, categoryFile(group), items)
        return true
    }

    private fun fileFor(context: Context, name: String): File {
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        return File(dir, name)
    }

    @Synchronized
    private fun loadList(context: Context, fileName: String): MutableList<String> {
        val file = fileFor(context, fileName)
        if (!file.exists()) return mutableListOf()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            MutableList(arr.length()) { idx -> arr.getString(idx) }
        }.getOrElse { mutableListOf() }
    }

    @Synchronized
    private fun saveList(context: Context, fileName: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        runCatching {
            fileFor(context, fileName).writeText(arr.toString(), Charsets.UTF_8)
        }
        versionCounter.incrementAndGet()
    }

    fun getCustomEmojis(context: Context): List<String> = loadList(context, EMOJI_FILE)

    fun getCustomKaomoji(context: Context): List<String> = loadList(context, KAOMOJI_FILE)

    fun addCustomEmoji(context: Context, item: String): Boolean {
        val trimmed = item.trim()
        if (trimmed.isEmpty()) return false
        val list = loadList(context, EMOJI_FILE)
        list.remove(trimmed)
        list.add(0, trimmed)
        saveList(context, EMOJI_FILE, list)
        return true
    }

    fun removeCustomEmoji(context: Context, item: String) {
        val list = loadList(context, EMOJI_FILE)
        if (list.remove(item)) {
            saveList(context, EMOJI_FILE, list)
        }
    }

    fun addCustomKaomoji(context: Context, item: String): Boolean {
        // Preserve leading/trailing spaces inside kaomoji only if meaningful, trim newlines
        val cleaned = item.replace("\r", "").replace("\n", "").trim()
        if (cleaned.isEmpty()) return false
        val list = loadList(context, KAOMOJI_FILE)
        list.remove(cleaned)
        list.add(0, cleaned)
        saveList(context, KAOMOJI_FILE, list)
        return true
    }

    fun removeCustomKaomoji(context: Context, item: String) {
        val list = loadList(context, KAOMOJI_FILE)
        if (list.remove(item)) {
            saveList(context, KAOMOJI_FILE, list)
        }
    }
}
