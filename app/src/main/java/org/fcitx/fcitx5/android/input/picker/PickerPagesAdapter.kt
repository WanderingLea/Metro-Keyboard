/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.picker

import android.annotation.SuppressLint
import org.fcitx.fcitx5.android.input.wp.WpCustomPickerStore
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.fcitx.fcitx5.android.data.RecentlyUsed
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.keyboard.KeyActionListener

class PickerPagesAdapter(
    val theme: Theme,
    private val keyActionListener: KeyActionListener,
    private val rawData: List<Pair<PickerData.Category, Array<String>>>,
    private val density: PickerPageUi.Density,
    val key: PickerWindow.Key,
    private val context: android.content.Context,
    private val bordered: Boolean,
    private val policy: PickerPolicy
) : RecyclerView.Adapter<PickerPagesAdapter.ViewHolder>() {

    private val recentlyUsedFileName = key.name

    class ViewHolder(val ui: PickerPageUi) : RecyclerView.ViewHolder(ui.root)

    var onAdd: (() -> Unit)? = null
    var onManage: ((String) -> Unit)? = null

    private fun change(cat: PickerData.Category, item: String, remove: Boolean): Boolean {
        if (cat == PickerData.CustomCategory) {
            return WpCustomPickerStore.changeFavorite(context, key, item, remove)
        } else {
            val builtin = rawData.any { (category, items) -> category == cat && item in items }
            if (cat == PickerData.RecentlyUsedCategory && remove) recentlyUsed.remove(item)
            if (builtin) {
                val key = "hidden:" + cat.label
                val set = prefs.getStringSet(key, emptySet()).orEmpty()
                prefs.edit().putStringSet(key, if (remove) set + item else set - item).apply()
            }
            return WpCustomPickerStore.changeCategory(context, "$recentlyUsedFileName:" + cat.label, item, remove || builtin)
        }
    }

    fun updateItem(item: String, from: PickerData.Category?, to: PickerData.Category?): Boolean {
        require(item.isNotBlank() && item != ADD_CUSTOM_TOKEN)
        if (to != null && !change(to, item, false)) return false
        val ok = from == null || from == to || change(from, item, true)
        dirty = true
        refreshIfNeeded()
        return ok
    }

    fun createGroup(name: String, from: PickerData.Category, item: String?): Boolean {
        if (name.isBlank() || name.codePointCount(0, name.length) > 16 ||
            categories.any { it.label == name } || from !in categories
        ) return false
        // Write the destination before removing the original item.
        if (item != null && !WpCustomPickerStore.changeCategory(context, "$recentlyUsedFileName:$name", item)) return false
        val names = prefs.getStringSet("userGroups", emptySet()).orEmpty()
        val builtin = rawData.any { it.first.label == name }
        val order = (categories.map { it.label } + name).joinToString("|") { android.net.Uri.encode(it) }
        prefs.edit()
            .putStringSet("userGroups", if (builtin) names else names + name)
            .putStringSet("hiddenGroups", hiddenGroups() - name)
            .putString("order", order).apply()
        if (item != null) change(from, item, true)
        dirty = true
        refreshIfNeeded()
        return true
    }

    private fun hiddenGroups() = prefs.getStringSet("hiddenGroups", emptySet()).orEmpty()

    fun canDeleteGroup(cat: PickerData.Category) = cat in categories &&
        cat != PickerData.CustomCategory && cat != PickerData.RecentlyUsedCategory

    fun deleteGroup(cat: PickerData.Category): Boolean {
        if (!canDeleteGroup(cat)) return false
        if (!WpCustomPickerStore.archiveCategory(
                context, "$recentlyUsedFileName:" + cat.label,
                key
            )) return false
        val names = prefs.getStringSet("userGroups", emptySet()).orEmpty()
        val order = categories.filterNot { it == cat }.joinToString("|") { android.net.Uri.encode(it.label) }
        val changes = prefs.edit().putString("order", order).putStringSet("userGroups", names - cat.label)
        if (rawData.any { it.first == cat }) {
            changes.putStringSet("hiddenGroups", hiddenGroups() + cat.label)
        }
        changes.apply()
        dirty = true
        refreshIfNeeded()
        return true
    }

    private val categories = mutableListOf<PickerData.Category>()
    private val pages = mutableListOf<List<String>>()
    private val recentlyUsed = RecentlyUsed(recentlyUsedFileName, maxOf(density.pageSize * 3, 60))
    private val prefs = context.getSharedPreferences("picker_$recentlyUsedFileName", 0)
    private var lastInvalidateKey = policy.invalidateKey()
    private var dirty = true
    val defaultCategoryIndex get() = categories.indexOf(PickerData.RecentlyUsedCategory)

    private fun rebuildCategories() {
        categories.clear()
        pages.clear()
        val entries = linkedMapOf(PickerData.RecentlyUsedCategory to recentlyUsed.items)
        entries[PickerData.CustomCategory] = WpCustomPickerStore.favorites(context, key)
        val hiddenCategories = hiddenGroups()
        rawData.forEach { (cat, arr) ->
            if (cat.label in hiddenCategories) return@forEach
            val items = arr.filter(policy::filter)
            entries[cat] = items
        }
        prefs.getStringSet("userGroups", emptySet()).orEmpty().forEach { name ->
            entries[PickerData.Category(name)] = emptyList()
        }
        val order = prefs.getString("order", "")!!.split('|').map(android.net.Uri::decode)
        categories.addAll(entries.keys.sortedBy { order.indexOf(it.label).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE })
        val counts = prefs.all
        for (cat in categories) {
            val base = entries.getValue(cat)
            val extra = if (cat == PickerData.CustomCategory) emptyList() else
                WpCustomPickerStore.category(context, "$recentlyUsedFileName:${cat.label}")
            val hidden = prefs.getStringSet("hidden:" + cat.label, emptySet()).orEmpty()
            val sorted = (base.filterNot { it in hidden } + extra).distinct().sortedByDescending {
                val value = display(cat, it)
                counts["uses:$value"] as? Int ?: 0
            }
            pages.add(sorted + ADD_CUSTOM_TOKEN)
        }
        dirty = false
    }

    init { rebuildCategories() }

    @SuppressLint("NotifyDataSetChanged")
    fun move(from: Int, to: Int) {
        if (from == to) return
        categories.add(to, categories.removeAt(from))
        pages.add(to, pages.removeAt(from))
        prefs.edit().putString("order", categories.joinToString("|") { android.net.Uri.encode(it.label) }).apply()
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun refreshIfNeeded(): Boolean {
        val newKey = policy.invalidateKey()
        if (!dirty && lastInvalidateKey == newKey) return false
        lastInvalidateKey = newKey
        rebuildCategories()
        notifyDataSetChanged()
        return true
    }

    fun insertRecent(text: String) {
        if (text.length == 1 && text[0].code.let { it in Digit || it in FullWidthDigit }) return
        recentlyUsed.insert(text)
        val key = "uses:$text"
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
        dirty = true
    }

    fun getCategoryList() = categories.toList()
    fun getCategoryIndexOfPage(page: Int) = page
    fun getCategoryRangeOfPage(page: Int) = page..page
    fun getRangeOfCategoryIndex(cat: Int) = cat..cat

    override fun getItemCount() = pages.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(PickerPageUi(parent.context, theme, density, bordered))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.ui.onAdd = onAdd
        holder.ui.onManage = onManage
        holder.ui.setItems(pages[position], if (usesPolicy(categories[position])) policy else null)
    }

    private fun usesPolicy(category: PickerData.Category) =
        category != PickerData.RecentlyUsedCategory && category != PickerData.CustomCategory

    fun display(category: PickerData.Category, item: String) =
        if (usesPolicy(category)) policy.transform(item) else item

    fun variants(item: String) = policy.variants(item)

    fun commit(value: String) {
        keyActionListener.onKeyAction(
            org.fcitx.fcitx5.android.input.keyboard.KeyAction.CommitAction(value),
            KeyActionListener.Source.Keyboard
        )
    }

    override fun onViewAttachedToWindow(holder: ViewHolder) {
        holder.ui.keyActionListener = keyActionListener
    }

    override fun onViewDetachedFromWindow(holder: ViewHolder) {
        holder.ui.keyActionListener = null
    }

    companion object {
        const val ADD_CUSTOM_TOKEN = "+ 添加"
        private val Digit = IntRange('0'.code, '9'.code)
        private val FullWidthDigit = IntRange('０'.code, '９'.code)
    }
}