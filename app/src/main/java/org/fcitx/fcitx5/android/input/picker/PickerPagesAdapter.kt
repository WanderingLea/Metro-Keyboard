/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.picker

import android.annotation.SuppressLint
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.fcitx.fcitx5.android.data.RecentlyUsed
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.keyboard.KeyActionListener
import org.fcitx.fcitx5.android.input.popup.PopupActionListener

class PickerPagesAdapter(
    val theme: Theme,
    private val keyActionListener: KeyActionListener,
    private val popupActionListener: PopupActionListener,
    private val rawData: List<Pair<PickerData.Category, Array<String>>>,
    private val density: PickerPageUi.Density,
    private val recentlyUsedFileName: String,
    private val context: android.content.Context,
    private val bordered: Boolean,
    private val policy: PickerPolicy,
    private val customItemsProvider: (() -> List<String>)? = null
) : RecyclerView.Adapter<PickerPagesAdapter.ViewHolder>() {

    class ViewHolder(val ui: PickerPageUi) : RecyclerView.ViewHolder(ui.root)

    private val categories = mutableListOf<PickerData.Category>()
    private val pages = mutableListOf<List<String>>()
    private val recentlyUsed = RecentlyUsed(recentlyUsedFileName, maxOf(density.pageSize * 3, 60))
    private val prefs = context.getSharedPreferences("picker_$recentlyUsedFileName", 0)
    private val editable get() = customItemsProvider != null
    private var lastInvalidateKey = policy.invalidateKey()
    private var dirty = true
    val defaultCategoryIndex get() = if (editable) categories.indexOf(PickerData.RecentlyUsedCategory) else 1

    private fun rebuildCategories() {
        categories.clear()
        pages.clear()
        val entries = linkedMapOf(PickerData.RecentlyUsedCategory to recentlyUsed.items)
        customItemsProvider?.let { entries[PickerData.CustomCategory] = it() }
        rawData.forEach { (cat, arr) ->
            val items = arr.filter(policy::filter)
            if (editable || items.isNotEmpty()) entries[cat] = items
        }
        val order = prefs.getString("order", "")!!.split('|').map(android.net.Uri::decode)
        categories.addAll(entries.keys.sortedBy { order.indexOf(it.label).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE })
        val counts = prefs.all
        for (cat in categories) {
            val base = entries.getValue(cat)
            if (!editable) {
                pages.add(base)
                continue
            }
            val extra = if (cat == PickerData.CustomCategory) emptyList() else
                org.fcitx.fcitx5.android.input.wp.WpCustomPickerStore.category(context, "$recentlyUsedFileName:${cat.label}")
            val builtin = cat != PickerData.CustomCategory && cat != PickerData.RecentlyUsedCategory
            val sorted = (base + extra).distinct().sortedByDescending {
                val value = if (builtin) policy.transform(it) else it
                counts["uses:$value"] as? Int ?: 0
            }
            pages.add(sorted + ADD_CUSTOM_TOKEN)
        }
        dirty = false
    }

    init { rebuildCategories() }

    @SuppressLint("NotifyDataSetChanged")
    fun move(from: Int, to: Int) {
        if (!editable || from == to) return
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
        if (editable) {
            val key = "uses:$text"
            prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
            dirty = true
        }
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
        val cat = categories[position]
        if (cat == PickerData.RecentlyUsedCategory || cat == PickerData.CustomCategory) {
            holder.ui.setItems(if (editable) pages[position] else recentlyUsed.items)
            holder.ui.popupActionListener = null
        } else {
            holder.ui.setItems(pages[position], policy)
            holder.ui.popupActionListener = popupActionListener
        }
    }

    override fun onViewAttachedToWindow(holder: ViewHolder) {
        holder.ui.keyActionListener = keyActionListener
        val cat = categories.getOrNull(holder.bindingAdapterPosition)
        if (cat != PickerData.RecentlyUsedCategory && cat != PickerData.CustomCategory)
            holder.ui.popupActionListener = popupActionListener
    }

    override fun onViewDetachedFromWindow(holder: ViewHolder) {
        holder.ui.keyActionListener = null
        holder.ui.popupActionListener = null
    }

    companion object {
        const val ADD_CUSTOM_TOKEN = "+ 添加"
        private val Digit = IntRange('0'.code, '9'.code)
        private val FullWidthDigit = IntRange('０'.code, '９'.code)
    }
}