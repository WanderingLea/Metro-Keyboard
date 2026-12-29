/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Centralized AMOLED pure-black Metro Plugin Manager:
 * - Tab 1: Metro Extensions (.mkaddon functional packages + MKP v1 external apps)
 *          Supports importing .mkaddon files, creating sticker packs from local folders,
 *          managing/exporting/uninstalling add-ons, and configuring keyboard placement.
 * - Tab 2: Fcitx5 Native Engine Plugins (Rime, Anthy, Hangul, Chewing, Jyutping, ClearURLs, etc.).
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.app.AlertDialog
import org.fcitx.fcitx5.android.plugin.LibraryPackage
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.data.DataManager
import org.fcitx.fcitx5.android.plugin.MetroAddonManager
import org.fcitx.fcitx5.android.plugin.MetroPluginDescriptor
import org.fcitx.fcitx5.android.plugin.MetroPluginManager
import org.fcitx.fcitx5.android.plugin.OfficialPluginCatalog
import org.fcitx.fcitx5.android.plugin.PluginPlacement
import kotlin.math.roundToInt

class WpPluginManagerActivity : AppCompatActivity() {

    private enum class Tab { METRO, FCITX5 }

    private var currentTab = Tab.METRO
    private lateinit var tabMetro: TextView
    private lateinit var tabFcitx: TextView
    private lateinit var bodyContainer: LinearLayout
    private var accent = 0

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun tr(zh: String, en: String): String = WpL10n.t(this, zh, en)

    private val importAddonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        startActivity(Intent(this, WpAddonImportActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = uri
            putExtra(WpAddonImportActivity.EXTRA_FROM_MANAGER, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }

    private val restoreBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val host = this
        lifecycleScope.launch {
            val manifest = withContext(Dispatchers.IO) {
                runCatching { LibraryPackage.previewBackup(host, uri) }.getOrNull()
            }
            if (manifest == null) {
                Toast.makeText(host, tr("请选择完整备份 .mkbackup", "Choose a full .mkbackup file"), Toast.LENGTH_LONG).show()
                return@launch
            }
            val id = manifest.getString("id")
            AlertDialog.Builder(host).setTitle(tr("恢复完整备份", "Restore full backup"))
                .setMessage(manifest.optString("name") + " · " + id + "\n\n" +
                    tr("将安装缺失的插件，保留已安装的版本，并替换同 ID 的本地图库。请确认来源可信。",
                        "Install if missing, keep the installed version and replace this ID’s library. Only restore trusted files."))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    val progress = AlertDialog.Builder(host).setMessage(tr("正在恢复…", "Restoring…")).setCancelable(false).show()
                    lifecycleScope.launch {
                        try {
                            val count = withContext(Dispatchers.IO) {
                                runCatching { LibraryPackage.restore(host, id, uri, manifest) }.getOrNull()
                            }
                            val msg = if (count != null) tr("已恢复 $count 张图片", "Restored $count images")
                                else tr("恢复失败，请检查备份和可用空间", "Restore failed. Check archive and free space.")
                            Toast.makeText(host, msg, Toast.LENGTH_LONG).show()
                            renderContent()
                        } finally {
                            progress.dismiss()
                        }
                    }
                }.show()
        }
    }

    private val folderToStickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri == null) return@registerForActivityResult
        Toast.makeText(
            this,
            tr("正在扫描文件夹并生成表情包扩展…", "Scanning folder to create sticker pack..."),
            Toast.LENGTH_SHORT
        ).show()
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                MetroAddonManager.createStickerAddonFromFolder(this@WpPluginManagerActivity, treeUri)
            }
            res.fold(
                onSuccess = { installed ->
                    Toast.makeText(
                        this@WpPluginManagerActivity,
                        tr(
                            "已创建「${installed.name}」（${installed.itemCount} 张图片）",
                            "Created \"${installed.name}\" (${installed.itemCount} images)"
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                    renderContent()
                },
                onFailure = { err ->
                    Toast.makeText(
                        this@WpPluginManagerActivity,
                        err.message ?: tr("创建失败", "Failed to create pack"),
                        Toast.LENGTH_LONG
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
            "METRO KEYBOARD",
            tr("插件管理", "Plugins"),
            accent
        ) { finish() })

        val pivotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), dp(2), dp(20), dp(10))
        }
        fun makeTab(label: String, tab: Tab) = TextView(this).apply {
            text = label
            textSize = 19f
            typeface = WpMetroFonts.light(this@WpPluginManagerActivity)
            setPadding(0, dp(4), dp(22), dp(6))
            setOnClickListener {
                currentTab = tab
                renderContent()
            }
        }
        tabMetro = makeTab(tr("Metro 扩展", "Metro Add-ons"), Tab.METRO)
        tabFcitx = makeTab(tr("Fcitx5 引擎插件", "Fcitx5 Plugins"), Tab.FCITX5)
        pivotRow.addView(tabMetro)
        pivotRow.addView(tabFcitx)
        root.addView(pivotRow)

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

    override fun onResume() {
        super.onResume()
        renderContent()
    }

    private fun renderContent() {
        tabMetro.setTextColor(if (currentTab == Tab.METRO) Color.WHITE else 0xFF666666.toInt())
        tabFcitx.setTextColor(if (currentTab == Tab.FCITX5) Color.WHITE else 0xFF666666.toInt())
        bodyContainer.removeAllViews()

        when (currentTab) {
            Tab.METRO -> renderMetroPluginsTab()
            Tab.FCITX5 -> renderFcitxPluginsTab()
        }
    }

    private fun renderMetroPluginsTab() {
        val installed = MetroPluginManager.getPlugins(forceRefresh = true, ctx = this)

        // Primary actions: Import .mkaddon | Create sticker pack from local folder
        val primaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        primaryRow.addView(WpMetroViews.button(
            this,
            tr("导入 .mkaddon", "Import .mkaddon"),
            filled = true,
            accent = accent
        ) {
            importAddonLauncher.launch(arrayOf("*/*"))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        primaryRow.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        primaryRow.addView(WpMetroViews.button(
            this,
            tr("从文件夹建表情包", "Folder → Stickers"),
            filled = false,
            accent = accent
        ) {
            folderToStickerLauncher.launch(null)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bodyContainer.addView(primaryRow)

        bodyContainer.addView(WpMetroViews.button(this,
            tr("恢复完整备份 .mkbackup", "Restore full backup .mkbackup"), filled = false, accent = accent
        ) { restoreBackup.launch(arrayOf("*/*")) })

        // Secondary links: Rescan & Specs
        val linkRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(10))
        }
        fun makeLink(text: String, onClick: () -> Unit) = TextView(this).apply {
            this.text = text
            textSize = 12.5f
            typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
            setTextColor(accent)
            setPadding(0, dp(4), dp(18), dp(4))
            setOnClickListener { onClick() }
        }
        linkRow.addView(makeLink(tr("重新扫描", "Rescan")) {
            renderContent()
            Toast.makeText(
                this,
                tr("当前共 ${MetroPluginManager.getPlugins(false, this).size} 个 Metro 扩展", "Found ${MetroPluginManager.getPlugins(false, this).size} Metro add-on(s)"),
                Toast.LENGTH_SHORT
            ).show()
        })
        linkRow.addView(makeLink(tr(".mkaddon 规范 ↗", ".mkaddon Spec ↗")) {
            openUrl("https://github.com/WanderingLea/Metro-Keyboard/blob/main/docs/MKADDON_SPEC.md")
        })
        linkRow.addView(makeLink(tr("MKP v1 ↗", "MKP v1 ↗")) {
            openUrl("https://github.com/WanderingLea/Metro-Keyboard/blob/main/docs/PLUGIN_PROTOCOL.md")
        })
        bodyContainer.addView(linkRow)

        bodyContainer.addView(WpMetroViews.sectionHeader(
            this,
            tr("已安装的扩展 (${installed.size})", "Installed Add-ons (${installed.size})"),
            accent,
            topMarginDp = 4
        ))

        if (installed.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(0xFF0C0C0C.toInt())
                    setStroke(dp(1), 0xFF262626.toInt())
                }
            }
            emptyCard.addView(TextView(this).apply {
                text = tr("当前尚未导入扩展", "No add-ons installed yet")
                textSize = 15f
                typeface = WpMetroFonts.semibold(this@WpPluginManagerActivity)
                setTextColor(Color.WHITE)
            })
            emptyCard.addView(TextView(this).apply {
                text = tr(
                    "直接打开 .mkaddon 扩展包或点击上方按钮导入，可为键盘添加表情包面板与快捷工具拓展，无需安装额外 APK。",
                    "Open any .mkaddon file or tap above to add sticker panels and quick action tools without installing extra APKs."
                )
                textSize = 12.5f
                typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                setTextColor(0xFF9A9A9A.toInt())
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(0, dp(6), 0, 0)
            })
            bodyContainer.addView(emptyCard, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) })
        } else {
            installed.forEach { plugin ->
                bodyContainer.addView(buildInstalledMetroPluginCard(plugin))
            }
        }

        if (OfficialPluginCatalog.entries.isNotEmpty()) {
            bodyContainer.addView(WpMetroViews.sectionHeader(
                this,
                tr("官方收录与生态兼容库", "Official Curated Catalog"),
                accent,
                topMarginDp = 18
            ))
            for (entry in OfficialPluginCatalog.entries) {
                val isInstalled = installed.any {
                    it.packageName.equals(entry.packageName, ignoreCase = true) || it.id == entry.id
                }
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 0f
                        setColor(0xFF0C0C0C.toInt())
                        setStroke(dp(1), if (isInstalled) accent else 0xFF262626.toInt())
                    }
                }
                val top = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                top.addView(ImageView(this).apply {
                    setImageResource(entry.officialIconRes)
                    setColorFilter(Color.WHITE)
                }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(12) })

                val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                titleCol.addView(TextView(this).apply {
                    text = tr(entry.nameZh, entry.nameEn)
                    textSize = 15.5f
                    typeface = WpMetroFonts.semibold(this@WpPluginManagerActivity)
                    setTextColor(Color.WHITE)
                })
                titleCol.addView(TextView(this).apply {
                    text = if (isInstalled) tr("已安装 · 官方收录", "Installed · Official") else tr(entry.statusZh, entry.statusEn)
                    textSize = 11.5f
                    typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                    setTextColor(accent)
                })
                top.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                card.addView(top)
                card.addView(TextView(this).apply {
                    text = tr(entry.descZh, entry.descEn)
                    textSize = 12.5f
                    typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                    setTextColor(0xFFA8A8A8.toInt())
                    setLineSpacing(dp(2).toFloat(), 1f)
                    setPadding(0, dp(6), 0, dp(8))
                })
                bodyContainer.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) })
            }
        }
    }

    private fun buildInstalledMetroPluginCard(plugin: MetroPluginDescriptor): View {
        var cfg = MetroPluginManager.getUserConfig(plugin, this)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), if (cfg.enabled) accent else 0xFF262626.toInt())
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(this).apply {
            val icon = MetroPluginManager.resolveIconDrawable(this@WpPluginManagerActivity, plugin)
            setImageDrawable(icon)
            if (plugin.customIconPath.isNullOrBlank()) {
                setColorFilter(Color.WHITE)
            }
        }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(12) })

        val metaCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val badge = when {
            plugin.isMkAddon -> " · .mkaddon"
            plugin.isOfficialCurated -> tr(" · 官方收录", " · Official")
            else -> ""
        }
        metaCol.addView(TextView(this).apply {
            text = "${plugin.name}$badge"
            textSize = 16f
            typeface = WpMetroFonts.semibold(this@WpPluginManagerActivity)
            setTextColor(Color.WHITE)
        })
        metaCol.addView(TextView(this).apply {
            val caps = plugin.capabilities.joinToString(" / ") { tr(it.labelZh, it.labelEn) }
            val parts = mutableListOf<String>()
            parts.add(caps)
            if (plugin.isMkAddon && plugin.itemCount > 0) {
                parts.add(
                    if (plugin.addonType == MetroAddonManager.TYPE_STICKER_PACK) {
                        tr("${plugin.itemCount} 张", "${plugin.itemCount} items")
                    } else {
                        tr("${plugin.itemCount} 项", "${plugin.itemCount} actions")
                    }
                )
            }
            parts.add("v${plugin.versionName.ifBlank { "1.0.0" }}")
            if (plugin.author.isNotBlank()) parts.add(plugin.author)
            else if (!plugin.isMkAddon) parts.add(plugin.packageName)
            text = parts.joinToString("  ·  ")
            textSize = 11.5f
            typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
            setTextColor(0xFF888888.toInt())
        })
        header.addView(metaCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(header)

        if (plugin.description.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = plugin.description
                textSize = 12.5f
                typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                setTextColor(0xFFA8A8A8.toInt())
                setPadding(0, dp(6), 0, dp(4))
            })
        }

        card.addView(WpMetroViews.toggleRow(
            this,
            tr("启用此扩展", "Enable add-on"),
            null,
            cfg.enabled,
            accent
        ) { now ->
            cfg = cfg.copy(enabled = now)
            MetroPluginManager.saveUserConfig(plugin, cfg, this)
            renderContent()
        }.first)

        card.addView(TextView(this).apply {
            text = tr("键盘入口位置", "Keyboard Entry Placement")
            textSize = 12f
            typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
            setTextColor(0xFF9A9A9A.toInt())
            setPadding(0, dp(2), 0, dp(6))
        })
        val placeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        PluginPlacement.entries.forEachIndexed { idx, p ->
            val selected = cfg.placement == p
            val chip = TextView(this).apply {
                text = tr(p.labelZh, p.labelEn)
                textSize = 12.5f
                gravity = Gravity.CENTER
                typeface = if (selected) WpMetroFonts.semibold(this@WpPluginManagerActivity)
                else WpMetroFonts.regular(this@WpPluginManagerActivity)
                setTextColor(if (selected) Color.WHITE else 0xFFA0A0A0.toInt())
                setPadding(dp(8), dp(7), dp(8), dp(7))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(if (selected) accent else 0xFF141414.toInt())
                    setStroke(dp(1), if (selected) accent else 0xFF333333.toInt())
                }
                setOnClickListener {
                    cfg = cfg.copy(placement = p)
                    MetroPluginManager.saveUserConfig(plugin, cfg, this@WpPluginManagerActivity)
                    renderContent()
                }
            }
            placeRow.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < PluginPlacement.entries.lastIndex) marginEnd = dp(6)
            })
        }
        card.addView(placeRow)

        if (plugin.hasCandidateAugment) {
            card.addView(WpMetroViews.toggleRow(
                this,
                tr("允许接收输入关键词以联想", "Allow receiving typing keywords"),
                tr("仅在需要打字联想出图或内容时开启", "Enable for keyword-triggered suggestions"),
                cfg.allowInputKeywords,
                accent
            ) { now ->
                cfg = cfg.copy(allowInputKeywords = now)
                MetroPluginManager.saveUserConfig(plugin, cfg, this)
            }.first)
        }

        if (plugin.isOfficialCurated && plugin.pluginIconResId != 0) {
            card.addView(WpMetroViews.toggleRow(
                this,
                tr("使用 Metro 官方线框图标", "Use official Metro wireframe icon"),
                null,
                cfg.useOfficialIcon,
                accent
            ) { now ->
                cfg = cfg.copy(useOfficialIcon = now)
                MetroPluginManager.saveUserConfig(plugin, cfg, this)
                renderContent()
            }.first)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        val manageLabel = if (plugin.isMkAddon) {
            tr("管理", "Manage")
        } else {
            tr("打开插件设置 ↗", "Open Plugin Settings ↗")
        }
        btnRow.addView(WpMetroViews.button(
            this,
            manageLabel,
            filled = false,
            accent = accent
        ) {
            MetroPluginManager.openPluginSettings(this, plugin)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        card.addView(btnRow)

        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })
        return wrap
    }

    private fun renderFcitxPluginsTab() {
        val pluginSet = DataManager.getSyncedPluginSet()
        val loaded = pluginSet.loaded.sortedBy { it.packageName }
        val failed = pluginSet.failed

        bodyContainer.addView(TextView(this).apply {
            text = tr(
                "兼容原版 fcitx5-android 引擎插件（如 Rime 中州韵、日语 Anthy、韩语 Hangul、注音、粤拼、剪贴板链接清洗等）。",
                "Compatible with upstream fcitx5-android engine plugins (Rime, Anthy, Hangul, Chewing, Jyutping, ClearURLs, etc.)."
            )
            textSize = 12.5f
            typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
            setTextColor(0xFF9A9A9A.toInt())
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, 0, 0, dp(10))
        })

        bodyContainer.addView(WpMetroViews.button(
            this,
            tr("重新同步 Fcitx5 引擎插件", "Resync Fcitx5 Engine Plugins"),
            filled = false,
            accent = accent
        ) {
            runCatching { DataManager.sync() }
            renderContent()
            Toast.makeText(this, tr("已重新同步插件列表", "Plugin list resynced"), Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        bodyContainer.addView(WpMetroViews.sectionHeader(
            this,
            tr("已加载的 Fcitx5 插件 (${loaded.size})", "Loaded Fcitx5 Plugins (${loaded.size})"),
            accent,
            topMarginDp = 4
        ))

        if (loaded.isEmpty()) {
            bodyContainer.addView(TextView(this).apply {
                text = tr(
                    "暂未检测到已安装的 Fcitx5 引擎插件。安装 Rime / 日语 / 韩语等 fcitx5-android 插件 APK 后点击上方同步即可加载。",
                    "No Fcitx5 engine plugins detected. Install any fcitx5-android plugin APK (e.g. Rime, Anthy, Hangul) and tap Resync."
                )
                textSize = 13f
                typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                setTextColor(0xFF777777.toInt())
                setPadding(0, dp(8), 0, dp(16))
            })
        } else {
            loaded.forEach { p ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 0f
                        setColor(0xFF0C0C0C.toInt())
                        setStroke(dp(1), accent)
                    }
                }
                card.addView(TextView(this).apply {
                    text = p.description.ifBlank { p.packageName }
                    textSize = 15.5f
                    typeface = WpMetroFonts.semibold(this@WpPluginManagerActivity)
                    setTextColor(Color.WHITE)
                })
                card.addView(TextView(this).apply {
                    text = "${p.packageName}  ·  v${p.versionName}  ·  API ${p.apiVersion}"
                    textSize = 12f
                    typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                    setTextColor(0xFF9A9A9A.toInt())
                    setPadding(0, dp(3), 0, 0)
                })
                bodyContainer.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) })
            }
        }

        if (failed.isNotEmpty()) {
            bodyContainer.addView(WpMetroViews.sectionHeader(
                this,
                tr("加载失败 (${failed.size})", "Failed to Load (${failed.size})"),
                0xFFFF6666.toInt(),
                topMarginDp = 16
            ))
            failed.forEach { (pkg, reason) ->
                bodyContainer.addView(TextView(this).apply {
                    text = "$pkg  ·  ${reason.javaClass.simpleName}"
                    textSize = 12.5f
                    typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                    setTextColor(0xFFFF8888.toInt())
                    setPadding(0, dp(4), 0, dp(4))
                })
            }
        }
    }

    private fun openUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
}
