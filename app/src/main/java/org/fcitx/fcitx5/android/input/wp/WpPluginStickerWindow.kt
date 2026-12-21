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
    private var items: List<StickerItem> = emptyList()
    private var loadJob: Job? = null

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
            val cols = if (parent.measuredWidth > dp(520)) 6 else 4
            val size = (parent.measuredWidth / cols).coerceIn(dp(72), dp(104))
            val cell = FrameLayout(context).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
                setBackgroundColor(0xFF121212.toInt())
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

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: StickerHolder, position: Int) {
            val item = items[position]
            holder.boundId = item.id
            holder.image.setImageBitmap(null)
            holder.image.contentDescription = item.label

            val cached = thumbCache.get(item.id)
            if (cached != null) {
                holder.image.setImageBitmap(cached)
            } else {
                service.lifecycleScope.launch(Dispatchers.IO) {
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

            holder.itemView.setOnClickListener {
                sendSticker(item)
            }
        }
    }

    private class StickerHolder(val cell: FrameLayout, val image: ImageView) : RecyclerView.ViewHolder(cell) {
        var boundId: String = ""
    }

    override val title: String get() = plugin.name

    override fun onCreateBarExtension(): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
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

        val contentFrame = FrameLayout(context)
        recycler = RecyclerView(context).apply {
            val isWide = context.resources.displayMetrics.widthPixels > dp(520)
            layoutManager = GridLayoutManager(context, if (isWide) 6 else 4)
            adapter = this@WpPluginStickerWindow.adapter
            setPadding(dp(4), dp(4), dp(4), dp(8))
            clipToPadding = false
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
        loadCategoriesAndStickers()
    }

    override fun onDetached() {
        loadJob?.cancel()
        loadJob = null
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

    private suspend fun loadStickersForCategory(catId: String) {
        val loaded = withContext(Dispatchers.IO) {
            if (plugin.isMkAddon) {
                MetroAddonManager.loadStickersForCategory(context, plugin.id, catId).mapNotNull { (def, file) ->
                    val contentUri = runCatching {
                        MetroAddonManager.getFileContentUri(context, file)
                    }.getOrNull() ?: return@mapNotNull null
                    StickerItem(
                        id = def.id,
                        uri = contentUri,
                        thumbUri = null,
                        localFile = file,
                        mimeType = MetroAddonManager.mimeTypeForFile(file),
                        label = def.label
                    )
                }
            } else {
                val auth = plugin.providerAuthority ?: return@withContext emptyList()
                queryExternalStickers(auth, catId)
            }
        }
        items = loaded
        adapter.notifyDataSetChanged()
        if (items.isEmpty()) {
            emptyView.visibility = View.VISIBLE
            emptyView.text = tr(
                "当前分组暂无图片，可点击右上角设置管理或添加",
                "No stickers here. Tap Settings above to manage or add images."
            )
        } else {
            emptyView.visibility = View.GONE
        }
    }

    private fun renderTabs() {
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

    private fun sendSticker(item: StickerItem) {
        val committed = service.commitMediaContent(item.uri, item.mimeType, item.label)
        if (committed) {
            service.lifecycleScope.launch(Dispatchers.IO) {
                if (plugin.isMkAddon) {
                    MetroAddonManager.recordStickerUsage(context, plugin.id, item.id)
                } else {
                    val auth = plugin.providerAuthority ?: return@launch
                    runCatching {
                        context.contentResolver.call(
                            Uri.parse("content://$auth"),
                            MetroPluginManager.METHOD_RECORD_USAGE,
                            item.id,
                            null
                        )
                    }
                }
            }
            return
        }

        if (plugin.isMkAddon) {
            // Fallback for apps that don't accept IME commitContent(): hand off via Android share sheet
            val shared = runCatching {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = item.mimeType
                    putExtra(Intent.EXTRA_STREAM, item.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(share, tr("发送表情", "Send Sticker")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                MetroAddonManager.recordStickerUsage(context, plugin.id, item.id)
                true
            }.getOrDefault(false)
            if (!shared) {
                Toast.makeText(
                    context,
                    tr("当前输入框不支持直接发送图片", "Current input field does not accept direct image insertion"),
                    Toast.LENGTH_SHORT
                ).show()
            }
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
