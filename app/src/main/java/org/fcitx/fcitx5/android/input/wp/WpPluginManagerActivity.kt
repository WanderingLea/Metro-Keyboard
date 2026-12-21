/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Centralized AMOLED pure-black Metro Plugin Manager:
 * - Tab 1: Metro Keyboard Open Plugins (MKP v1) — installed plugins, placement (Quick Toolbar /
 *          Secondary Menu / Hidden), privacy permission, plugin settings, and Official Curated Catalog.
 * - Tab 2: Fcitx5 Native Engine Plugins — compatible with both Metro Keyboard and upstream
 *          fcitx5-android engine plugins (Rime, Anthy, Hangul, Chewing, Jyutping, ClearURLs, etc.).
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.data.DataManager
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

        // WP Pivot tabs: Metro 扩展 (MKP) | Fcitx5 引擎插件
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
        tabMetro = makeTab(tr("Metro 扩展", "Metro Plugins"), Tab.METRO)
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

        // Top action bar: rescan + protocol link
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        topRow.addView(WpMetroViews.button(this, tr("重新扫描插件", "Rescan Plugins"), filled = false, accent = accent) {
            renderContent()
            Toast.makeText(
                this,
                tr("已扫描到 ${MetroPluginManager.getPlugins(false, this).size} 个 Metro 扩展", "Found ${MetroPluginManager.getPlugins(false, this).size} Metro plugin(s)"),
                Toast.LENGTH_SHORT
            ).show()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        topRow.addView(WpMetroViews.button(this, tr("MKP v1 协议 ↗", "MKP v1 Spec ↗"), filled = false, accent = accent) {
            openUrl("https://github.com/WanderingLea/Metro-Keyboard/blob/main/docs/PLUGIN_PROTOCOL.md")
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bodyContainer.addView(topRow)

        bodyContainer.addView(WpMetroViews.sectionHeader(
            this,
            tr("已安装的 Metro 扩展 (${installed.size})", "Installed Metro Plugins (${installed.size})"),
            accent,
            topMarginDp = 6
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
                text = tr("当前尚未安装 Metro Keyboard 扩展插件", "No Metro Keyboard plugins installed yet")
                textSize = 15f
                typeface = WpMetroFonts.semibold(this@WpPluginManagerActivity)
                setTextColor(Color.WHITE)
            })
            emptyCard.addView(TextView(this).apply {
                text = tr(
                    "Metro 开放插件协议（MKP v1）支持外部应用按需接入表情包/图库面板（直接发图）、工具栏快捷动作、文本转换与扩展能力，无需悬浮球或常驻后台。安装兼容应用后会自动出现在这里。",
                    "The Metro Open Plugin Protocol (MKP v1) lets compatible apps add sticker/media panels (direct image insertion), toolbar actions, and text transforms with zero background residency."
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

        // === Official Curated Registry ===
        bodyContainer.addView(WpMetroViews.sectionHeader(
            this,
            tr("官方收录与生态兼容库", "Official Curated Catalog"),
            accent,
            topMarginDp = 18
        ))
        bodyContainer.addView(TextView(this).apply {
            text = tr(
                "完成 MKP v1 兼容并经官方收录的应用，将自动获得一套贴合 Metro Keyboard 纯白线框风格的专属图标，并在此展示。",
                "Apps adopting MKP v1 and curated here receive a custom pure-white Metro wireframe icon matching the keyboard UI."
            )
            textSize = 12f
            typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
            setTextColor(0xFF8E8E8E.toInt())
            setPadding(0, 0, 0, dp(10))
        })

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

            val footer = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            footer.addView(TextView(this).apply {
                text = entry.capabilities.joinToString(" · ") { tr(it.labelZh, it.labelEn) }
                textSize = 11f
                typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                setTextColor(0xFF777777.toInt())
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            footer.addView(TextView(this).apply {
                text = "GitHub ↗"
                textSize = 12f
                typeface = WpMetroFonts.regular(this@WpPluginManagerActivity)
                setTextColor(accent)
                setPadding(dp(8), dp(4), 0, dp(4))
                setOnClickListener { openUrl(entry.repoUrl) }
            })
            card.addView(footer)

            bodyContainer.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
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

        // Header: icon + title + official badge + version
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(this).apply {
            val icon = MetroPluginManager.resolveIconDrawable(this@WpPluginManagerActivity, plugin)
            setImageDrawable(icon)
            setColorFilter(Color.WHITE)
        }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(12) })

        val metaCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val badge = if (plugin.isOfficialCurated) tr(" · 官方收录", " · Official") else ""
        metaCol.addView(TextView(this).apply {
            text = "${plugin.name}$badge"
            textSize = 16f
            typeface = WpMetroFonts.semibold(this@WpPluginManagerActivity)
            setTextColor(Color.WHITE)
        })
        metaCol.addView(TextView(this).apply {
            val caps = plugin.capabilities.joinToString(" / ") { tr(it.labelZh, it.labelEn) }
            text = "${plugin.packageName}  ·  v${plugin.versionName.ifBlank { "1" }}  ·  $caps"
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

        // Enable toggle
        card.addView(WpMetroViews.toggleRow(
            this,
            tr("启用此插件", "Enable plugin"),
            null,
            cfg.enabled,
            accent
        ) { now ->
            cfg = cfg.copy(enabled = now)
            MetroPluginManager.saveUserConfig(plugin, cfg, this)
            renderContent()
        }.first)

        // Entry placement selector: 快捷栏 | 二级菜单 | 仅管理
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

        // Optional privacy permission toggle for candidate augmentation plugins
        if (plugin.hasCandidateAugment) {
            card.addView(WpMetroViews.toggleRow(
                this,
                tr("允许接收输入关键词以联想", "Allow receiving typing keywords"),
                tr("默认关闭 · 仅在需要打字联想出图/内容时开启", "Off by default · Only enable for keyword-triggered suggestions"),
                cfg.allowInputKeywords,
                accent
            ) { now ->
                cfg = cfg.copy(allowInputKeywords = now)
                MetroPluginManager.saveUserConfig(plugin, cfg, this)
            }.first)
        }

        // Official vs plugin custom icon toggle (if officially curated and plugin also ships its own icon)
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

        // Open Plugin Settings button
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        btnRow.addView(WpMetroViews.button(
            this,
            tr("打开插件设置 ↗", "Open Plugin Settings ↗"),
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
                "兼容 Metro Keyboard 专属插件以及原版 fcitx5-android 引擎插件（如 Rime 中州韵、日语 Anthy、韩语 Hangul、注音、粤拼、剪贴板链接清洗等）。",
                "Compatible with both Metro Keyboard plugins and upstream fcitx5-android engine plugins (Rime, Anthy, Hangul, Chewing, Jyutping, ClearURLs, etc.)."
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
