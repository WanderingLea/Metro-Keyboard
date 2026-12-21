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
import java.io.File
import kotlin.math.roundToInt

class WpAddonDetailActivity : AppCompatActivity() {

    private var accent = 0
    private var addonId: String = ""
    private lateinit var bodyContainer: LinearLayout

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun tr(zh: String, en: String): String = WpL10n.t(this, zh, en)

    private val addImagesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNullOrEmpty() || addonId.isBlank()) return@registerForActivityResult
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

        // Action bar: Export + Uninstall
        val actRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        actRow.addView(WpMetroViews.button(
            this,
            tr("导出为 .mkaddon", "Export .mkaddon"),
            filled = true,
            accent = accent
        ) {
            exportLauncher.launch("${addon.id}.mkaddon")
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
                .setMessage(tr("确定移除「${addon.name}」及其本地数据？", "Remove \"${addon.name}\" and its local files?"))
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

    private fun renderStickerBody(addon: MetroAddonManager.InstalledAddon) {
        bodyContainer.addView(WpMetroViews.button(
            this,
            tr("添加图片 / 动图到此表情包", "Add Images / GIFs to Pack"),
            filled = false,
            accent = accent
        ) {
            addImagesLauncher.launch(arrayOf("image/*"))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(14) })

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

        allStickers.take(120).forEach { (def, file) ->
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
        bodyContainer.addView(grid)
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
