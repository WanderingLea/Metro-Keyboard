/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Pure-black AMOLED Metro detail, content management, .mkaddon exporter, and uninstaller
 * for any installed .mkaddon functional extension.
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.plugin.MetroAddonManager
import org.fcitx.fcitx5.android.plugin.StickerLibrary
import org.fcitx.fcitx5.android.plugin.LibraryPackage
import java.io.File
import kotlin.math.roundToInt

class WpAddonDetailActivity : AppCompatActivity() {

    private var accent = 0
    private var addonId: String = ""
    private lateinit var bodyContainer: LinearLayout

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun tr(zh: String, en: String): String = WpL10n.t(this, zh, en)

    private val libraryLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null && MetroAddonManager.getInstalledAddon(this, addonId)?.library != null) importLibrary(tree = tree)
    }

    private var importing = false
    private val qq by lazy { QQImportController(this, addonId) { renderContent() } }

    private fun importLibrary(images: List<Uri> = emptyList(), tree: Uri? = null) {
        if (importing) return
        importing = true
        Toast.makeText(this, tr("正在复制到键盘表情库…", "Copying to keyboard…"), Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                StickerLibrary.importImages(this@WpAddonDetailActivity, addonId, images, tree)
            }
            importing = false
            showLibraryReport(result)
            renderContent()
        }
    }

    private val addImagesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNullOrEmpty() || addonId.isBlank()) return@registerForActivityResult
        if (MetroAddonManager.getInstalledAddon(this, addonId)?.library != null) {
            importLibrary(uris)
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                MetroAddonManager.addImagesToStickerAddon(this@WpAddonDetailActivity, addonId, uris)
            }
            res.fold(
                onSuccess = { added ->
                    Toast.makeText(
                        this@WpAddonDetailActivity,
                        tr("已添加 $added 张图片", "Added $added image(s)"),
                        Toast.LENGTH_SHORT
                    ).show()
                    renderContent()
                },
                onFailure = { err ->
                    Toast.makeText(
                        this@WpAddonDetailActivity,
                        err.message ?: tr("添加图片失败", "Failed to add images"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri == null || addonId.isBlank()) return@registerForActivityResult
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                MetroAddonManager.exportAddonToUri(this@WpAddonDetailActivity, addonId, destUri)
            }
            res.fold(
                onSuccess = {
                    Toast.makeText(
                        this@WpAddonDetailActivity,
                        tr("已导出为 .mkaddon 扩展包", "Exported as .mkaddon package"),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onFailure = { err ->
                    Toast.makeText(
                        this@WpAddonDetailActivity,
                        err.message ?: tr("导出失败", "Export failed"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        accent = WpMetroStyle.currentAccent()
        addonId = intent?.getStringExtra(EXTRA_ADDON_ID).orEmpty()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        root.addView(WpMetroViews.pageHeader(
            this,
            "METRO KEYBOARD · .MKADDON",
            tr("管理扩展", "Manage Add-on"),
            accent
        ) { finish() })

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(36))
        }
        scroll.addView(bodyContainer)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
        renderContent()
    }

    private fun renderContent() {
        bodyContainer.removeAllViews()
        val addon = MetroAddonManager.getInstalledAddon(this, addonId)
        if (addon == null) {
            bodyContainer.addView(TextView(this).apply {
                text = tr("未找到该扩展或已被卸载", "Add-on not found or already removed")
                textSize = 15f
                typeface = WpMetroFonts.regular(this@WpAddonDetailActivity)
                setTextColor(0xFF9A9A9A.toInt())
                setPadding(0, dp(24), 0, dp(24))
            })
            return
        }

        val typeLabel = when (addon.type) {
            MetroAddonManager.TYPE_STICKER_PACK -> tr("表情包扩展 · .mkaddon", "Sticker Pack · .mkaddon")
            MetroAddonManager.TYPE_ACTION_PANEL -> tr("快捷工具扩展 · .mkaddon", "Action Panel · .mkaddon")
            else -> ".mkaddon"
        }

        // Info card
        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), accent)
            }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(ImageView(this).apply {
            val bmp = addon.iconFile?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
            if (bmp != null) {
                setImageBitmap(bmp)
            } else {
                val res = if (addon.type == MetroAddonManager.TYPE_STICKER_PACK) {
                    R.drawable.ic_wp_sticker_24
                } else {
                    R.drawable.ic_wp_tool_24
                }
                setImageResource(res)
                setColorFilter(Color.WHITE)
            }
        }, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(12) })

        val meta = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        meta.addView(TextView(this).apply {
            text = addon.name
            textSize = 19f
            typeface = WpMetroFonts.semibold(this@WpAddonDetailActivity)
            setTextColor(Color.WHITE)
        })
        meta.addView(TextView(this).apply {
            text = typeLabel
            textSize = 12f
            typeface = WpMetroFonts.regular(this@WpAddonDetailActivity)
            setTextColor(accent)
        })
        top.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        infoCard.addView(top)

        val parts = mutableListOf("ID: ${addon.id}", "v${addon.version}")
        if (addon.author.isNotBlank()) parts.add(addon.author)
        infoCard.addView(TextView(this).apply {
            text = parts.joinToString("  ·  ")
            textSize = 12f
            typeface = WpMetroFonts.regular(this@WpAddonDetailActivity)
            setTextColor(0xFF8E8E8E.toInt())
            setPadding(0, dp(8), 0, 0)
        })
        if (addon.description.isNotBlank()) {
            infoCard.addView(TextView(this).apply {
                text = addon.description
                textSize = 13f
                typeface = WpMetroFonts.regular(this@WpAddonDetailActivity)
                setTextColor(0xFFC8C8C8.toInt())
                setPadding(0, dp(6), 0, 0)
            })
        }
        bodyContainer.addView(infoCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        if (addon.library == null && LibraryPackage.legacy(addon.id)) {
            renderStickerBody(addon)
            return
        }
        // Action bar: Export + Uninstall
        val actRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        actRow.addView(WpMetroViews.button(
            this,
            if (addon.library != null) tr("仅导出插件", "Export plugin only") else tr("导出为 .mkaddon", "Export .mkaddon"),
            filled = true,
            accent = accent
        ) {
            if (!importing) exportLauncher.launch("${addon.id}.mkaddon")
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actRow.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        actRow.addView(WpMetroViews.button(
            this,
            tr("卸载扩展", "Uninstall"),
            filled = false,
            accent = 0xFFCC4444.toInt()
        ) {
            AlertDialog.Builder(this)
                .setTitle(tr("卸载扩展", "Uninstall Add-on"))
                .setMessage(if (addon.library != null) tr("卸载插件，保留个人图库。重新安装同 ID 插件后可继续使用。", "Uninstall but keep the library for reinstalls with the same ID?") else tr("确定移除「${addon.name}」及其本地数据？", "Remove \"${addon.name}\" and its local files?"))
                .setNegativeButton(tr("取消", "Cancel"), null)
                .setPositiveButton(tr("卸载", "Uninstall")) { _, _ ->
                    MetroAddonManager.deleteAddon(this, addon.id)
                    Toast.makeText(this, tr("已卸载：${addon.name}", "Removed: ${addon.name}"), Toast.LENGTH_SHORT).show()
                    finish()
                }
                .show()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bodyContainer.addView(actRow)

        if (addon.type == MetroAddonManager.TYPE_STICKER_PACK) {
            renderStickerBody(addon)
        } else {
            renderActionBody(addon)
        }
    }

    private fun task(block: () -> String) {
        if (importing) return
        importing = true
        val progress = AlertDialog.Builder(this).setMessage(tr("正在处理图库…", "Processing library…"))
            .setCancelable(false).show()
        lifecycleScope.launch {
            try {
                val message = withContext(Dispatchers.IO) { runCatching(block) }.getOrElse {
                    tr("操作失败，请检查插件 ID、文件完整性、权限和剩余空间。", "Check package ID, archive integrity, access and free space.")
                }
                Toast.makeText(this@WpAddonDetailActivity, message, Toast.LENGTH_LONG).show()
                renderContent()
            } finally {
                importing = false
                progress.dismiss()
            }
        }
    }

    private fun backupLauncher(full: Boolean) = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) task {
            LibraryPackage.backup(this, addonId, uri, full)
            tr("备份完成，文件包含个人图片", "Backup saved with personal images")
        }
    }

    private val dataBackup = backupLauncher(false)
    private val fullBackup = backupLauncher(true)
    private val restore = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmReplace(false) {
            val n = LibraryPackage.restore(this, addonId, uri)
            tr("已恢复 $n 张图片", "Restored $n images")
        }
    }

    private fun confirmReplace(clear: Boolean, block: () -> String) {
        AlertDialog.Builder(this)
            .setTitle(if (clear) tr("清空本地图库", "Clear library") else tr("恢复并替换图库", "Restore library"))
            .setMessage(if (clear) tr("删除所有个人图片、分组和记录，保留插件。此操作无法撤销。", "Delete images, groups and history but keep the plugin? This cannot be undone.")
                else tr("验证通过后将替换当前图库和使用记录。请先备份。插件版本保持不变。", "Replace the library and history after validation? Back up first. The installed plugin stays unchanged."))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> task(block) }.show()
    }

    private fun renderLibrary(addon: MetroAddonManager.InstalledAddon) {
        val program = checkNotNull(addon.library)
        fun button(label: String, primary: Boolean = false, color: Int = accent, action: () -> Unit) {
            bodyContainer.addView(WpMetroViews.button(this, label, filled = primary, accent = color) {
                if (!importing) action()
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        val info = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            textSize = 13f
            setPadding(0, dp(4), 0, dp(10))
        }
        bodyContainer.addView(info)
        lifecycleScope.launch {
            val sizes = withContext(Dispatchers.IO) {
                listOf(addon.dir, LibraryPackage.data(addon.dir)).map { folder ->
                    android.text.format.Formatter.formatFileSize(this@WpAddonDetailActivity,
                        folder.walkTopDown().filter { it.isFile }.sumOf { it.length() })
                }
            }
            info.text = tr("插件 ${sizes[0]}  ·  用户数据 ${sizes[1]}  ·  ${addon.itemCount} 张",
                "Plugin ${sizes[0]}  ·  Data ${sizes[1]}  ·  ${addon.itemCount} images")
        }
        for (op in LibraryPackage.menu(program)) {
            val source = op.getString("source")
            val label = tr(op.getString("zh"), op.getString("en"))
            when (source) {
                "qq.favorites" -> if (android.os.Build.VERSION.SDK_INT >= 24) button(label, true) { qq.choose() }
                "folder" -> button(label) { libraryLauncher.launch(android.provider.DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:Download")) }
                "photos" -> button(label) { addImagesLauncher.launch(arrayOf("image/*")) }
            }
        }
        button(tr("备份用户数据 .mkdata", "Back up data .mkdata")) { dataBackup.launch("$addonId.mkdata") }
        button(tr("完整备份 .mkbackup", "Full backup .mkbackup")) { fullBackup.launch("$addonId.mkbackup") }
        button(tr("恢复数据或旧版混合包", "Restore data or legacy archive")) { restore.launch(arrayOf("*/*")) }
        button(tr("清空用户数据", "Clear data"), color = 0xFFCC4444.toInt()) {
            confirmReplace(true) {
                LibraryPackage.clear(this, addonId)
                tr("已清空图库", "Library cleared")
            }
        }
    }

    private fun renderStickerBody(addon: MetroAddonManager.InstalledAddon) {
        if (addon.library != null) renderLibrary(addon)
        else if (LibraryPackage.legacy(addon.id)) {
            bodyContainer.addView(TextView(this).apply {
                text = tr("请导入新版插件以分离并保留现有图库。", "Install the updated package to migrate your library.")
                setTextColor(Color.WHITE)
            })
        } else bodyContainer.addView(WpMetroViews.button(this,
            tr("添加图片 / 动图到此表情包", "Add images / GIFs"), filled = false, accent = accent
        ) { addImagesLauncher.launch(arrayOf("image/*")) })

        val allStickers = MetroAddonManager.loadStickersForCategory(
            this, addon.id, MetroAddonManager.CATEGORY_ALL
        )
        bodyContainer.addView(WpMetroViews.sectionHeader(
            this,
            tr("已收录图片 (${allStickers.size}) · 点击可移除", "Stickers (${allStickers.size}) · Tap to remove"),
            accent,
            topMarginDp = 4
        ))

        if (allStickers.isEmpty()) {
            bodyContainer.addView(TextView(this).apply {
                text = tr("当前暂无图片，点击上方按钮添加。", "No images yet. Tap above to add.")
                textSize = 13f
                typeface = WpMetroFonts.regular(this@WpAddonDetailActivity)
                setTextColor(0xFF777777.toInt())
                setPadding(0, dp(8), 0, dp(8))
            })
            return
        }

        val grid = GridLayout(this).apply {
            columnCount = 4
        }
        val cellSize = ((resources.displayMetrics.widthPixels - dp(40) - dp(24)) / 4).coerceAtLeast(dp(64))

        var offset = 0
        val more = WpMetroViews.button(this, tr("显示更多", "Show more"), filled = false, accent = accent) {}
        fun appendBatch() {
            val end = minOf(offset + 40, allStickers.size)
            allStickers.subList(offset, end).forEach { (def, file) ->
                val cell = FrameLayout(this).apply {
                    setBackgroundColor(0xFF141414.toInt())
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                }
                val iv = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                cell.addView(iv, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ))
                lifecycleScope.launch(Dispatchers.IO) {
                    val bmp = decodeThumb(file)
                    if (bmp != null) {
                        withContext(Dispatchers.Main) { iv.setImageBitmap(bmp) }
                    }
                }
                cell.setOnClickListener {
                    AlertDialog.Builder(this)
                        .setTitle(def.label)
                        .setMessage(tr("要从该表情包中移除这张图片吗？", "Remove this image from the pack?"))
                        .setNegativeButton(tr("取消", "Cancel"), null)
                        .setPositiveButton(tr("移除", "Remove")) { _, _ ->
                            MetroAddonManager.removeStickerFromAddon(this, addon.id, def.id)
                            renderContent()
                        }
                        .show()
                }
                val lp = GridLayout.LayoutParams().apply {
                    width = cellSize
                    height = cellSize
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
                grid.addView(cell, lp)
            }
            offset = end
            more.visibility = if (offset < allStickers.size) View.VISIBLE else View.GONE
        }
        more.setOnClickListener { appendBatch() }
        appendBatch()
        bodyContainer.addView(grid)
        bodyContainer.addView(more)
    }

    private fun renderActionBody(addon: MetroAddonManager.InstalledAddon) {
        val actions = MetroAddonManager.loadActions(this, addon.id)
        bodyContainer.addView(WpMetroViews.sectionHeader(
            this,
            tr("包含的快捷工具 (${actions.size})", "Included Actions (${actions.size})"),
            accent,
            topMarginDp = 6
        ))
        actions.forEach { act ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(0xFF0E0E0E.toInt())
                    setStroke(dp(1), 0xFF262626.toInt())
                }
            }
            card.addView(TextView(this).apply {
                text = act.label
                textSize = 15f
                typeface = WpMetroFonts.semibold(this@WpAddonDetailActivity)
                setTextColor(Color.WHITE)
            })
            val detail = buildString {
                append(when (act.kind) {
                    "template" -> tr("模板插入", "Template")
                    "transform" -> tr("文本转换", "Transform")
                    "open_url" -> tr("链接动作", "Open URI")
                    else -> act.kind
                })
                val spec = act.subtitle.ifBlank {
                    when (act.kind) {
                        "template" -> act.template
                        "transform" -> act.mode
                        "open_url" -> act.url
                        else -> ""
                    }
                }
                if (spec.isNotBlank()) append("  ·  ").append(spec)
            }
            card.addView(TextView(this).apply {
                text = detail
                textSize = 12f
                typeface = WpMetroFonts.regular(this@WpAddonDetailActivity)
                setTextColor(0xFF9A9A9A.toInt())
                setPadding(0, dp(3), 0, 0)
            })
            bodyContainer.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }
    }

    private fun decodeThumb(file: File): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / (sample * 2) >= 160 && sample < 32) {
            sample *= 2
        }
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    companion object {
        const val EXTRA_ADDON_ID = "addon_id"
    }
}
