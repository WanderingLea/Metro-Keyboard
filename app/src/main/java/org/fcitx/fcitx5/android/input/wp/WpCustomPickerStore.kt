/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * UTF-8 JSON persistence for user-defined custom emojis and kaomoji (safe for backslashes, asterisks,
 * quotes, and rare Unicode characters).
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import org.fcitx.fcitx5.android.input.picker.PickerWindow
import org.json.JSONArray
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

object WpCustomPickerStore {

    private const val DIR_NAME = "wp_custom_picker"
    private const val EMOJI_FILE = "custom_emojis.json"
    private const val KAOMOJI_FILE = "custom_kaomoji.json"

    private fun favoritesFile(key: PickerWindow.Key) = when (key) {
        PickerWindow.Key.Symbol -> "custom_symbols.json"
        PickerWindow.Key.Emoji -> EMOJI_FILE
        PickerWindow.Key.Emoticon -> KAOMOJI_FILE
    }

    fun favorites(context: Context, key: PickerWindow.Key): List<String> =
        loadList(context, favoritesFile(key))

    @Synchronized
    fun changeFavorite(context: Context, key: PickerWindow.Key, item: String, remove: Boolean): Boolean {
        val file = favoritesFile(key)
        val items = loadList(context, file)
        items.remove(item)
        if (!remove) items.add(0, item)
        return saveList(context, file, items)
    }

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
        return saveList(context, categoryFile(group), items)
    }

    @Synchronized
    fun archiveCategory(context: Context, group: String, key: PickerWindow.Key): Boolean {
        val extra = category(context, group)
        if (extra.isEmpty()) return true
        val favorites = favoritesFile(key)
        if (!saveList(context, favorites, (loadList(context, favorites) + extra).distinct())) return false
        return saveList(context, categoryFile(group), emptyList())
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
    private fun saveList(context: Context, fileName: String, list: List<String>): Boolean {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        runCatching {
            fileFor(context, fileName).writeText(arr.toString(), Charsets.UTF_8)
        }.getOrElse { return false }
        versionCounter.incrementAndGet()
        return true
    }

    fun getCustomEmojis(context: Context): List<String> = loadList(context, EMOJI_FILE)

    fun getCustomKaomoji(context: Context): List<String> = loadList(context, KAOMOJI_FILE)

    fun addCustomEmoji(context: Context, item: String): Boolean =
        item.trim().let { it.isNotEmpty() && changeFavorite(context, PickerWindow.Key.Emoji, it, false) }

    fun removeCustomEmoji(context: Context, item: String) {
        changeFavorite(context, PickerWindow.Key.Emoji, item, true)
    }

    fun addCustomKaomoji(context: Context, item: String): Boolean {
        val cleaned = item.replace("\r", "").replace("\n", "").trim()
        return cleaned.isNotEmpty() && changeFavorite(context, PickerWindow.Key.Emoticon, cleaned, false)
    }

    fun removeCustomKaomoji(context: Context, item: String) {
        changeFavorite(context, PickerWindow.Key.Emoticon, item, true)
    }
}
