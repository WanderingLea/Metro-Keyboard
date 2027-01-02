/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Native AMOLED Metro in-keyboard sticker/media panel supporting both:
 * 1) Installed .mkaddon (type = sticker_pack) local archives served via FileProvider, with
 *    local usage.json frequency ranking ("常用" tab) and system share fallback;
 * 2) External MKP v1 ContentProvider apps.
 */
package org.fcitx.fcitx5.android.input.wp

import org.fcitx.fcitx5.android.input.picker.PickerData
import org.fcitx.fcitx5.android.input.picker.PickerSheet
import org.fcitx.fcitx5.android.input.picker.PickerTabsUi
import org.fcitx.fcitx5.android.plugin.StickerLibrary
import org.fcitx.fcitx5.android.plugin.StickerUsage
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.input.bar.ui.ToolButton
import org.fcitx.fcitx5.android.input.dependency.inputMethodService
import org.fcitx.fcitx5.android.input.dependency.theme
import org.fcitx.fcitx5.android.input.wm.InputWindow
import org.fcitx.fcitx5.android.plugin.MetroAddonManager
import org.fcitx.fcitx5.android.plugin.MetroPluginDescriptor
import org.fcitx.fcitx5.android.plugin.MetroPluginManager
import timber.log.Timber
import java.io.File
import kotlin.math.roundToInt

class WpPluginStickerWindow(
    private val plugin: MetroPluginDescriptor
) : InputWindow.ExtendedInputWindow<WpPluginStickerWindow>() {

    private val service: FcitxInputMethodService by manager.inputMethodService()
    private val theme by manager.theme()

    private data class StickerCategory(val id: String, val name: String)
    private data class StickerItem(
        val id: String,
        val uri: Uri,
        val thumbUri: Uri?,
        val localFile: File?,
        val mimeType: String,
        val label: String
    )

    private var categories: List<StickerCategory> = emptyList()
    private var selectedCategoryId: String = ""
    private val items = mutableListOf<StickerItem>()
    private var localRows = emptyList<Pair<MetroAddonManager.StickerItemDef, File>>()
    private var nextOffset: Int? = null

    private val decoder = Dispatchers.IO.limitedParallelism(4)

    private var loadJob: Job? = null

    private var pivot: PickerTabsUi? = null
    private var sheet: GroupSheet? = null
    private var preview: android.widget.PopupWindow? = null
    private val storage = StickerUsage.storage
    private var usageJob: Job? = null
    private var expanded = false
    private lateinit var tabRow: LinearLayout
    private lateinit var recycler: RecyclerView
    private lateinit var emptyView: TextView

    private val thumbCache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).roundToInt()
    private fun tr(zh: String, en: String): String = WpL10n.t(context, zh, en)

    private val adapter = object : RecyclerView.Adapter<StickerHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StickerHolder {
            val cols = plugin.runtime?.columns ?: if (parent.measuredWidth > dp(520)) 6 else 4
            val size = (parent.measuredWidth / cols).coerceIn(dp(72), dp(104))
            val cell = FrameLayout(context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
                if (plugin.pickerTabs) {
                    background = org.fcitx.fcitx5.android.input.keyboard.KeyPressDrawable(
                        android.graphics.drawable.ColorDrawable(theme.keyBackgroundColor),
                        android.graphics.drawable.ColorDrawable(theme.accentKeyBackgroundColor))
                } else setBackgroundColor(0xFF121212.toInt())
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
            val iv = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            cell.addView(iv)
            return StickerHolder(cell, iv)
        }

        override fun onViewRecycled(holder: StickerHolder) {
            holder.decode?.cancel()
            holder.image.setImageDrawable(null)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: StickerHolder, position: Int) {
            val item = items[position]
            holder.decode?.cancel()
            holder.boundId = item.id
            holder.image.setImageBitmap(null)
            holder.image.contentDescription = item.label

            val cached = thumbCache.get(item.id)
            if (cached != null) {
                holder.image.setImageBitmap(cached)
            } else {
                holder.decode = service.lifecycleScope.launch(decoder) {
                    val bmp = if (item.localFile != null) {
                        decodeLocalThumb(item.localFile)
                    } else {
                        decodeUriThumb(item.thumbUri ?: item.uri)
                    }
                    if (bmp != null) {
                        thumbCache.put(item.id, bmp)
                        withContext(Dispatchers.Main) {
                            if (holder.boundId == item.id) {
                                holder.image.setImageBitmap(bmp)
                            }
                        }
                    }
                }
            }

            if (plugin.manualShare || plugin.runtime?.preview != null) holder.itemView.setOnLongClickListener {
                if (plugin.pickerTabs) showPreview(it, item) else shareSticker(item)
                true
            }
            holder.itemView.setOnClickListener {
                if (plugin.shareOnTap) shareSticker(item) else sendSticker(item)
            }
        }
    }

    private class StickerHolder(val cell: FrameLayout, val image: ImageView) : RecyclerView.ViewHolder(cell) {
        var boundId: String = ""
        var decode: Job? = null
    }

    private var pasteMode = false
    private var dispatchJob: Job? = null
    private var trialButton: ToolButton? = null

    private companion object {
        @Volatile
        var c3ModeEnabled: Boolean = true
    }

    private fun setTrialEnabled(enabled: Boolean) {
        c3ModeEnabled = enabled
        trialButton?.isSelected = enabled
    }

    override val title: String get() = plugin.name

    override fun onCreateBarExtension(): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val button = ToolButton(context, R.drawable.ic_c3_penguin, theme).apply {
                val pressFeedback = background
                background = android.graphics.drawable.StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_selected),
                        android.graphics.drawable.ColorDrawable(WpMetroStyle.currentAccent()))
                    addState(intArrayOf(), pressFeedback)
                }
                isSelected = c3ModeEnabled
                contentDescription = tr("C3 · 直发开关", "C3 · Direct send toggle")
                setOnClickListener {
                    setTrialEnabled(!c3ModeEnabled)
                }
            }
            trialButton = button
            addView(button, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(ToolButton(context, R.drawable.ic_baseline_expand_less_24, theme).apply {
                fun updateIcon() {
                    iconRotation = if (expanded) 180f else 0f
                    contentDescription = if (expanded) tr("收起图库", "Collapse gallery")
                        else tr("展开图库", "Expand gallery")
                }
                updateIcon()
                setOnClickListener {
                    pivot?.dismissMenu()
                    expanded = !expanded
                    service.setGalleryExpanded(expanded)
                    updateIcon()
                }
            }, LinearLayout.LayoutParams(dp(40), dp(40)))
            if (plugin.pasteFallback) addView(ToolButton(context, R.drawable.ic_clipboard, theme).apply {
                contentDescription = tr("粘贴模式（会覆盖剪贴板）", "Paste mode (replaces clipboard)")
                setOnClickListener {
                    pasteMode = !pasteMode
                    setBackgroundColor(if (pasteMode) WpMetroStyle.currentAccent() else Color.TRANSPARENT)
                    val message = if (pasteMode) tr("直插失败时将覆盖剪贴板并尝试粘贴图片",
                        "If insertion fails, replace the clipboard and try pasting the image")
                    else tr("已关闭粘贴模式", "Paste mode off")
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(ToolButton(context, R.drawable.ic_baseline_settings_24, theme).apply {
                contentDescription = tr("扩展设置", "Add-on Settings")
                setOnClickListener {
                    MetroPluginManager.openPluginSettings(context, plugin)
                }
            }, LinearLayout.LayoutParams(dp(40), dp(40)))
        }
    }

    override fun onCreateView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }

        if (plugin.pickerTabs) {
            root.setBackgroundColor(theme.keyboardColor)
            pivot = PickerTabsUi(context, theme, filledAddButton = false).apply {
                this.root.setBackgroundColor(theme.backgroundColor)
                if (plugin.runtime?.editableGroups == true) onAddGroup = { sheet?.create() }
                canDelete = { plugin.runtime?.editableGroups == true && categories[it].custom }
                onDeleteAt = { position ->
                    val id = categories[position].id
                    modify { StickerLibrary.deleteGroup(context, plugin.id, id); null }
                }
                if (plugin.runtime?.reorder == true) onMove = { from, to ->
                    val ids = categories.map { it.id }.toMutableList()
                    ids.add(to, ids.removeAt(from))
                    modify { StickerLibrary.reorder(context, plugin.id, ids); null }
                }
                setOnTabClickListener { index ->
                    sheet?.close()
                    selectedCategoryId = categories[index].id
                    activateTab(index)
                    loadJob?.cancel()
                    loadJob = service.lifecycleScope.launch { loadStickersForCategory(selectedCategoryId) }
                }
            }
            root.addView(pivot!!.root, LinearLayout.LayoutParams(-1, dp(44)))
        } else {
            val tabScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                setBackgroundColor(0xFF0A0A0A.toInt())
            }
            tabRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(8), dp(6), dp(8), dp(6))
            }
            tabScroll.addView(tabRow)
            root.addView(tabScroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))

        }
        val contentFrame = FrameLayout(context)
        if (plugin.runtime?.editableGroups == true) sheet = GroupSheet(contentFrame)
        recycler = RecyclerView(context).apply {
            val isWide = context.resources.displayMetrics.widthPixels > dp(520)
            layoutManager = GridLayoutManager(context, plugin.runtime?.columns ?: if (isWide) 6 else 4)
            adapter = this@WpPluginStickerWindow.adapter
            setPadding(dp(4), dp(4), dp(4), dp(8))
            clipToPadding = false
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    if (dy >= 0) requestMoreIfNeeded()
                }
            })
        }
        emptyView = TextView(context).apply {
            text = tr("正在加载 ${plugin.name}…", "Loading ${plugin.name}...")
            textSize = 13.5f
            typeface = WpMetroFonts.regular(context)
            setTextColor(0xFF888888.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        contentFrame.addView(recycler, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        contentFrame.addView(emptyView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.addView(contentFrame, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        return root
    }

    override fun onAttached() {
        usageJob?.cancel()
        if (plugin.isLibrary) usageJob = service.lifecycleScope.launch {
            StickerUsage.changes.collect { addon ->
                val active = selectedCategoryId
                if (addon == plugin.id && (active == MetroAddonManager.CATEGORY_FREQUENT || active == StickerLibrary.RECENT)) {
                    loadJob?.cancel()
                    loadJob = service.lifecycleScope.launch { loadStickersForCategory(active) }
                }
            }
        }
        loadCategoriesAndStickers()
    }

    override fun onDetached() {
        dispatchJob?.cancel()
        dispatchJob = null
        trialButton = null
        if (expanded) {
            expanded = false
            service.setGalleryExpanded(false)
        }
        usageJob?.cancel()
        usageJob = null
        preview?.dismiss()
        pivot?.dismissMenu()
        sheet?.close()
        loadJob?.cancel()
        loadJob = null
        nextOffset = null
        thumbCache.evictAll()
    }

    private fun loadCategoriesAndStickers() {
        loadJob?.cancel()
        loadJob = service.lifecycleScope.launch {
            val loadedCats = withContext(Dispatchers.IO) {
                if (plugin.isMkAddon) {
                    MetroAddonManager.loadStickerCategories(context, plugin.id).map {
                        StickerCategory(it.id, it.name)
                    }
                } else {
                    val auth = plugin.providerAuthority ?: return@withContext emptyList()
                    queryExternalCategories(auth)
                }
            }
            categories = if (loadedCats.isNotEmpty()) {
                loadedCats
            } else {
                listOf(StickerCategory(MetroAddonManager.CATEGORY_ALL, tr("全部", "All")))
            }
            if (categories.none { it.id == selectedCategoryId }) {
                selectedCategoryId = categories.first().id
            }
            renderTabs()
            loadStickersForCategory(selectedCategoryId)
        }
    }

    private fun requestMoreIfNeeded() {
        val offset = nextOffset ?: return
        val layout = recycler.layoutManager as? GridLayoutManager ?: return
        if (layout.findLastVisibleItemPosition() < items.size - layout.spanCount * 3) return
        val rows = localRows
        nextOffset = null
        loadJob = service.lifecycleScope.launch {
            val page = withContext(Dispatchers.IO) { localPage(rows, offset) }
            val start = items.size
            items.addAll(page)
            nextOffset = (offset + batch).takeIf { it < rows.size }
            if (page.isNotEmpty()) adapter.notifyItemRangeInserted(start, page.size)
            if (nextOffset != null) recycler.post { requestMoreIfNeeded() }
        }
    }

    private val batch = 40

    private fun localPage(rows: List<Pair<MetroAddonManager.StickerItemDef, File>>, offset: Int) =
        rows.subList(offset, minOf(rows.size, offset + batch)).mapNotNull { (def, file) ->
            val uri = runCatching { MetroAddonManager.getFileContentUri(context, file) }.getOrNull()
                ?: return@mapNotNull null
            StickerItem(def.id, uri, null, file, MetroAddonManager.mimeTypeForFile(file), def.label)
        }

    private suspend fun loadStickersForCategory(catId: String) {
        nextOffset = null
        localRows = emptyList()
        items.clear()
        adapter.notifyDataSetChanged()
        emptyView.text = tr("正在加载…", "Loading…")
        emptyView.visibility = View.VISIBLE
        if (plugin.isMkAddon) {
            val rows = withContext(storage) {
                MetroAddonManager.loadStickersForCategory(context, plugin.id, catId)
            }
            localRows = rows
            items.addAll(withContext(Dispatchers.IO) { localPage(rows, 0) })
            nextOffset = batch.takeIf { it < rows.size }
        } else {
            val auth = plugin.providerAuthority ?: return
            items.addAll(withContext(Dispatchers.IO) { queryExternalStickers(auth, catId) })
        }
        recycler.scrollToPosition(0)
        adapter.notifyDataSetChanged()
        if (items.isEmpty()) {
            emptyView.visibility = View.VISIBLE
            emptyView.text = if (plugin.isLibrary && catId == MetroAddonManager.CATEGORY_FREQUENT)
                tr("使用过的表情会出现在这里", "Stickers you use will appear here.")
            else tr(
                "当前分组暂无图片，可点击右上角设置管理或添加",
                "No stickers here. Tap Settings above to manage or add images."
            )
        } else {
            emptyView.visibility = View.GONE
        }
    }

    private val StickerCategory.custom get() = id != StickerLibrary.UNGROUPED && !id.startsWith("__")

    private inner class GroupSheet(host: FrameLayout) : PickerSheet(host, this@WpPluginStickerWindow.theme) {
        fun move(item: String) {
            val groups = categories.filter { (it.custom || it.id == StickerLibrary.UNGROUPED) && it.id != selectedCategoryId }
            val labels = groups.map { PickerData.Category(it.name) }
            destinations(open(), labels, { create(item) }) { label ->
                val id = groups[labels.indexOfFirst { it === label }].id
                dismiss()
                modify { StickerLibrary.assign(context, plugin.id, item, id) }
            }
        }

        fun create(item: String? = null) = draft(tr("新分组名称", "New group name")) { name ->
            when {
                name.codePointCount(0, name.length) > 16 ->
                    message(tr("分组名最多 16 个字符", "Use up to 16 characters"))
                categories.any { it.name == name } -> message(tr("分组已存在", "Group already exists"))
                else -> {
                    modify { StickerLibrary.assign(context, plugin.id, item, null, name) }
                    return@draft true
                }
            }
            false
        }
    }

    private fun modify(action: () -> String?) {
        service.lifecycleScope.launch {
            val result = withContext(storage) { runCatching(action) }
            if (!recycler.isAttachedToWindow) return@launch
            if (result.isFailure) {
                Toast.makeText(context, tr("未能保存更改", "Could not save changes"), Toast.LENGTH_SHORT).show()
            } else {
                result.getOrNull()?.let { selectedCategoryId = it }
                loadCategoriesAndStickers()
            }
        }
    }

    private fun renderTabs() {
        pivot?.let { tabs ->
            tabs.setTabs(categories.map { PickerData.Category(it.name) })
            tabs.activateTab(categories.indexOfFirst { it.id == selectedCategoryId })
            return
        }
        val accent = WpMetroStyle.currentAccent()
        tabRow.removeAllViews()
        for (cat in categories) {
            val active = cat.id == selectedCategoryId
            val chip = TextView(context).apply {
                text = cat.name
                textSize = 12.5f
                typeface = if (active) WpMetroFonts.semibold(context) else WpMetroFonts.regular(context)
                setTextColor(if (active) Color.WHITE else 0xFFA0A0A0.toInt())
                setPadding(dp(12), dp(5), dp(12), dp(5))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(if (active) accent else 0xFF181818.toInt())
                    setStroke(dp(1), if (active) accent else 0xFF303030.toInt())
                }
                setOnClickListener {
                    selectedCategoryId = cat.id
                    renderTabs()
                    loadJob?.cancel()
                    loadJob = service.lifecycleScope.launch {
                        loadStickersForCategory(cat.id)
                    }
                }
            }
            tabRow.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) })
        }
    }

    private fun queryExternalCategories(authority: String): List<StickerCategory> {
        val out = mutableListOf<StickerCategory>()
        runCatching {
            val uri = Uri.parse("content://$authority/categories")
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndex("id")
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    val id = if (idIdx >= 0) c.getString(idIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else id
                    if (id.isNotBlank()) out.add(StickerCategory(id, name.ifBlank { id }))
                }
            }
        }.onFailure { Timber.w(it, "WpPluginStickerWindow: queryCategories failed for $authority") }
        return out
    }

    private fun queryExternalStickers(authority: String, catId: String): List<StickerItem> {
        val out = mutableListOf<StickerItem>()
        runCatching {
            val uri = Uri.parse("content://$authority/stickers")
                .buildUpon()
                .appendQueryParameter("category", catId)
                .appendQueryParameter("limit", "160")
                .build()
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndex("id")
                val uriIdx = c.getColumnIndex("uri")
                val thumbIdx = c.getColumnIndex("thumb_uri")
                val mimeIdx = c.getColumnIndex("mime_type")
                val labelIdx = c.getColumnIndex("label")
                while (c.moveToNext()) {
                    val id = if (idIdx >= 0) c.getString(idIdx).orEmpty() else ""
                    val uriStr = if (uriIdx >= 0) c.getString(uriIdx).orEmpty() else ""
                    if (id.isBlank() || uriStr.isBlank()) continue
                    val thumbStr = if (thumbIdx >= 0) c.getString(thumbIdx) else null
                    val mime = (if (mimeIdx >= 0) c.getString(mimeIdx) else null)
                        ?.takeIf { it.isNotBlank() } ?: "image/png"
                    val label = (if (labelIdx >= 0) c.getString(labelIdx) else null).orEmpty()
                    out.add(
                        StickerItem(
                            id = id,
                            uri = Uri.parse(uriStr),
                            thumbUri = thumbStr?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
                            localFile = null,
                            mimeType = mime,
                            label = label.ifBlank { id }
                        )
                    )
                }
            }
        }.onFailure { Timber.w(it, "WpPluginStickerWindow: queryStickers failed for $authority") }
        return out
    }

    private fun decodeLocalThumb(file: File): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / (sample * 2) >= 192 && sample < 32) {
            sample *= 2
        }
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
            inSampleSize = sample
        })
    }.getOrNull()

    private fun decodeUriThumb(uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / (sample * 2) >= 192 && sample < 32) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }.getOrNull()

    private fun showPreview(anchor: View, item: StickerItem) {
        val file = item.localFile ?: return
        preview?.dismiss()
        preview = StickerPreview.show(anchor, file, theme, service.lifecycleScope,
            config = plugin.runtime?.preview ?: return,
            insert = { sendSticker(item) },
            share = { shareSticker(item) },
            group = { sheet?.move(item.id) },
            front = {
                modify {
                    StickerLibrary.moveFirst(context, plugin.id, item.id)
                    if (selectedCategoryId in listOf(MetroAddonManager.CATEGORY_FREQUENT, StickerLibrary.RECENT)) MetroAddonManager.CATEGORY_ALL else null
                }
            },
            delete = {
                modify {
                    check(MetroAddonManager.removeStickerFromAddon(context, plugin.id, item.id))
                    null
                }
            },
            closed = { preview = null })
    }

    private fun shareSticker(item: StickerItem) {
        val shared = runCatching {
            require(plugin.isMkAddon)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, item.uri)
                clipData = android.content.ClipData(item.label, arrayOf(item.mimeType), android.content.ClipData.Item(item.uri))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val callback = if (plugin.isLibrary) StickerUsage.callback(context, plugin.id, item.id) else null
            val chooser = Intent.createChooser(share, tr("发送表情", "Share sticker"), callback).apply {
                // The keyboard's own import activity rejects its own FileProvider URIs.
                if (android.os.Build.VERSION.SDK_INT >= 24) {
                    putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,
                        arrayOf(android.content.ComponentName(context, LibraryShareActivity::class.java)))
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            if (!plugin.isLibrary && !plugin.manualShare) MetroAddonManager.recordStickerUsage(context, plugin.id, item.id)
        }
        if (shared.isFailure) Toast.makeText(context, tr("无法分享这张图片", "Unable to share this image"),
            Toast.LENGTH_SHORT).show()
    }

    private fun sendSticker(item: StickerItem) {
        if (dispatchJob?.isActive == true) return
        val editor = service.currentInputEditorInfo
        if (c3ModeEnabled && editor != null && editor.packageName == QqTrialProvider.QQ) {
            val file = item.localFile
            val app = context.applicationContext
            val addon = plugin.id
            val id = item.id
            val original = service.currentInputConnection
            if (file != null && original != null) {
                dispatchJob = service.lifecycleScope.launch {
                    val dispatched = QqTrialProvider.send(app, file, connection = {
                        original.takeIf {
                            c3ModeEnabled && editor === service.currentInputEditorInfo &&
                                editor.packageName == QqTrialProvider.QQ &&
                                service.currentInputConnection === original && service.isInputViewShown
                        }
                    }, read = { StickerUsage.record(app, addon, id) })
                    val message = if (dispatched) tr("C3 · 已提交请求，请核对 QQ", "C3 · Request dispatched, check QQ")
                        else tr("C3 · 未提交，请检查图片格式和输入框", "C3 · Not submitted. Check image and editor.")
                    Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
                }
                return
            }
        }
        val committed = service.commitMediaContent(item.uri, item.mimeType, item.label)
        if (committed) {
            if (plugin.isMkAddon) {
                StickerUsage.record(context, plugin.id, item.id)
            } else service.lifecycleScope.launch(storage) {
                val auth = plugin.providerAuthority ?: return@launch
                runCatching {
                    context.contentResolver.call(
                        Uri.parse("content://$auth"),
                        MetroPluginManager.METHOD_RECORD_USAGE, item.id, null
                    )
                }
            }
            return
        }

        if (plugin.isLibrary) {
            if (plugin.pasteFallback && pasteMode) {
                val copied = runCatching {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    val clip = android.content.ClipData(item.label, arrayOf(item.mimeType), android.content.ClipData.Item(item.uri))
                    checkNotNull(clipboard).setPrimaryClip(clip)
                }.isSuccess
                if (copied) {
                    if (service.currentInputConnection?.performContextMenuAction(android.R.id.paste) == true) {
                        StickerUsage.record(context, plugin.id, item.id)
                    }
                    return
                }
            }
            Toast.makeText(context, tr("无法直接插图，可开启粘贴模式或长按分享",
                "Cannot insert here. Try paste mode or hold to share."), Toast.LENGTH_SHORT).show()
            return
        }
        if (plugin.isMkAddon) {
            shareSticker(item)
            return
        }

        val auth = plugin.providerAuthority
        val fallbackHandled = if (!auth.isNullOrBlank()) {
            runCatching {
                val res = context.contentResolver.call(
                    Uri.parse("content://$auth"),
                    MetroPluginManager.METHOD_FALLBACK_SEND,
                    item.id,
                    Bundle().apply {
                        putString("uri", item.uri.toString())
                        putString("mime_type", item.mimeType)
                    }
                )
                res?.getBoolean("handled", false) == true
            }.getOrDefault(false)
        } else false

        if (!fallbackHandled) {
            Toast.makeText(
                context,
                tr("当前输入框不支持直接发送图片", "Current input field does not accept direct image insertion"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
