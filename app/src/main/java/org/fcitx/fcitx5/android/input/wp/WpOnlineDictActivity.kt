/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.input.wp

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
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
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.core.reloadPinyinDict
import org.fcitx.fcitx5.android.daemon.FcitxConnection
import org.fcitx.fcitx5.android.daemon.FcitxDaemon
import org.fcitx.fcitx5.android.data.pinyin.OnlineDictCatalog
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.updater.WpUpdateChecker
import org.fcitx.fcitx5.android.utils.formatDateTime
import kotlin.math.roundToInt

/**
 * AMOLED pure-black Metro Online Open-Source Dictionary Hub.
 * Strictly on-demand by default, with lightweight HEAD/Release update checking, one-tap Update All,
 * and an optional weekly Wi-Fi-only JobScheduler check (default off, zero background residency).
 */
class WpOnlineDictActivity : AppCompatActivity() {

    private var selectedCategory = OnlineDictCatalog.Category.ALL
    private var queryText = ""
    private val activeDownloads = HashMap<String, String>() // entry.id -> status text
    private var isCheckingUpdates = false
    private var isBatchUpdating = false
    private var updateStatusOverride: String? = null
    private lateinit var updateBarContainer: LinearLayout
    private lateinit var listContainer: LinearLayout
    private lateinit var tabRow: LinearLayout
    private var accent = 0
    private var fcitxConn: FcitxConnection? = null

    private val requestNotifyPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            WpUpdateChecker.ensureNotificationChannel(this)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun tr(zh: String, en: String): String = WpL10n.t(this, zh, en)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        accent = WpMetroStyle.currentAccent()
        fcitxConn = runCatching { FcitxDaemon.connect(javaClass.name) }.getOrNull()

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
            tr("在线开源词库", "Online Dictionaries"),
            accent
        ) { finish() })

        // Transparent privacy note + update bar + search bar
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(8))
        }
        controls.addView(TextView(this).apply {
            text = tr(
                "按需从 GitHub 下载开源词库并自动编译为 .dict（无后台常驻，点击下载或检查更新才联网）",
                "Downloads open-source dictionaries from GitHub on demand and compiles to .dict (zero background residency)"
            )
            textSize = 12f
            typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
            setTextColor(0xFF9A9A9A.toInt())
            setPadding(0, 0, 0, dp(8))
        })

        updateBarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        controls.addView(updateBarContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        val searchBox = EditText(this).apply {
            hint = tr("搜索词库名称、地名、人名、医学、诗词…", "Search dictionaries (places, names, medical, poetry...)")
            setHintTextColor(0xFF6E6E6E.toInt())
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
            isSingleLine = true
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0E0E0E.toInt())
                setStroke(dp(1), 0xFF3A3A3A.toInt())
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    queryText = s?.toString()?.trim().orEmpty()
                    renderList()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        controls.addView(searchBox, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        val tabScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        tabScroll.addView(tabRow)
        controls.addView(tabScroll)
        root.addView(controls)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(36))
        }
        scroll.addView(listContainer)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        setContentView(root)
        OnlineDictCatalog.cancelDictUpdateNotification(this)
        renderUpdateBar()
        renderTabs()
        renderList()
    }

    private fun renderUpdateBar() {
        updateBarContainer.removeAllViews()
        val installed = OnlineDictCatalog.installedEntries()
        val updatable = OnlineDictCatalog.updatableEntries()
        val lastCheckMs = OnlineDictCatalog.lastCheckTimeMs()
        val internal = AppPrefs.getInstance().internal

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), if (updatable.isNotEmpty()) accent else 0xFF262626.toInt())
            }
        }

        val statusText = when {
            updateStatusOverride != null -> updateStatusOverride!!
            installed.isEmpty() -> tr(
                "尚未安装在线开源词库",
                "No online dictionaries installed yet"
            )
            updatable.isNotEmpty() -> tr(
                "已安装 ${installed.size} 个 · 发现 ${updatable.size} 个词库有新版本",
                "${installed.size} installed · ${updatable.size} update(s) available"
            )
            lastCheckMs > 0L -> tr(
                "已安装 ${installed.size} 个 · 均为最新（上次检查：${formatDateTime(lastCheckMs)}）",
                "${installed.size} installed · Up to date (last checked: ${formatDateTime(lastCheckMs)})"
            )
            else -> tr(
                "已安装 ${installed.size} 个在线词库 · 可通过 HEAD/Release 轻量比对更新",
                "${installed.size} installed · Lightweight HEAD/Release update check available"
            )
        }

        box.addView(TextView(this).apply {
            text = statusText
            textSize = 12.5f
            typeface = if (updatable.isNotEmpty()) WpMetroFonts.semibold(this@WpOnlineDictActivity)
            else WpMetroFonts.regular(this@WpOnlineDictActivity)
            setTextColor(if (updatable.isNotEmpty() || isCheckingUpdates || isBatchUpdating) accent else 0xFFD0D0D0.toInt())
        })

        if (installed.isNotEmpty()) {
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(4))
            }

            val checkLabel = if (isCheckingUpdates) {
                tr("正在检查…", "Checking...")
            } else {
                tr("检查词库更新", "Check Updates")
            }
            btnRow.addView(WpMetroViews.button(this, checkLabel, filled = false, accent = accent) {
                if (!isCheckingUpdates && !isBatchUpdating) {
                    runCheckUpdates()
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            if (updatable.isNotEmpty()) {
                btnRow.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
                val batchLabel = if (isBatchUpdating) {
                    tr("更新中…", "Updating...")
                } else {
                    tr("一键更新全部 (${updatable.size})", "Update All (${updatable.size})")
                }
                btnRow.addView(WpMetroViews.button(this, batchLabel, filled = true, accent = accent) {
                    if (!isBatchUpdating && !isCheckingUpdates) {
                        runBatchUpdate(updatable)
                    }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }

            box.addView(btnRow)
        }

        // Optional weekly Wi-Fi-only JobScheduler check toggle (default OFF, zero background residency)
        val (wifiToggleRow, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("每周仅 Wi-Fi 自动检查词库更新", "Weekly Wi-Fi-only dict update check"),
            summary = tr(
                "默认关闭 · 交由系统 JobScheduler 仅在 Wi-Fi 下做轻量元数据比对，不自动下载大文件、不常驻后台",
                "Off by default · Uses Android JobScheduler on Wi-Fi only for lightweight metadata checks (never auto-downloads)"
            ),
            initial = internal.wpAutoCheckDictUpdate.getValue(),
            accent = accent
        ) { enabled ->
            internal.wpAutoCheckDictUpdate.setValue(enabled)
            OnlineDictCatalog.syncWeeklyWifiSchedule(this)
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !WpUpdateChecker.hasNotificationPermission(this)
            ) {
                requestNotifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        box.addView(wifiToggleRow)

        updateBarContainer.addView(box)
    }

    private fun runCheckUpdates() {
        isCheckingUpdates = true
        updateStatusOverride = tr("正在比对已安装词库远端版本…", "Checking remote metadata for installed dictionaries...")
        renderUpdateBar()

        lifecycleScope.launch {
            val summary = OnlineDictCatalog.checkUpdatesForInstalled { checked, total, current ->
                runOnUiThread {
                    updateStatusOverride = tr(
                        "正在检查 ($checked/$total)：${current.nameZh}…",
                        "Checking ($checked/$total): ${current.nameEn}..."
                    )
                    renderUpdateBar()
                }
            }
            isCheckingUpdates = false
            updateStatusOverride = null
            renderUpdateBar()
            renderList()

            val msg = when {
                summary.checkedCount == 0 -> tr("当前未安装在线词库", "No online dictionaries installed")
                summary.updatableIds.isNotEmpty() -> tr(
                    "发现 ${summary.updatableIds.size} 个词库有更新，可点击「一键更新全部」",
                    "${summary.updatableIds.size} dictionary update(s) found"
                )
                summary.failedCount > 0 -> tr(
                    "检查完成，有 ${summary.failedCount} 个词库连接失败（请检查网络/代理）",
                    "Check finished; ${summary.failedCount} failed to connect"
                )
                else -> tr(
                    "已检查 ${summary.checkedCount} 个词库，均已是最新版本",
                    "All ${summary.checkedCount} installed dictionaries are up to date"
                )
            }
            Toast.makeText(this@WpOnlineDictActivity, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun runBatchUpdate(targets: List<OnlineDictCatalog.DictEntry>) {
        if (targets.isEmpty()) return
        isBatchUpdating = true
        renderUpdateBar()

        lifecycleScope.launch {
            var okCount = 0
            var failCount = 0
            targets.forEachIndexed { idx, entry ->
                updateStatusOverride = tr(
                    "正在更新 (${idx + 1}/${targets.size})：${entry.nameZh}…",
                    "Updating (${idx + 1}/${targets.size}): ${entry.nameEn}..."
                )
                activeDownloads[entry.id] = tr("准备更新…", "Preparing update...")
                renderUpdateBar()
                renderList()

                val res = OnlineDictCatalog.downloadAndInstall(entry) { dl, total, phase ->
                    runOnUiThread {
                        activeDownloads[entry.id] = formatProgress(dl, total, phase)
                        renderList()
                    }
                }
                activeDownloads.remove(entry.id)
                if (res.isSuccess) okCount++ else failCount++
                renderList()
            }

            isBatchUpdating = false
            updateStatusOverride = null
            if (okCount > 0) reloadEngineDicts()
            renderUpdateBar()
            renderList()

            val msg = if (failCount == 0) {
                tr("已成功更新全部 $okCount 个词库", "Updated all $okCount dictionaries")
            } else {
                tr("更新完成：成功 $okCount 个，失败 $failCount 个", "Updated $okCount, failed $failCount")
            }
            Toast.makeText(this@WpOnlineDictActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        runCatching { FcitxDaemon.disconnect(javaClass.name) }
        super.onDestroy()
    }

    private fun renderTabs() {
        tabRow.removeAllViews()
        for (cat in OnlineDictCatalog.Category.entries) {
            val active = cat == selectedCategory
            val chip = TextView(this).apply {
                text = tr(cat.zh, cat.en)
                textSize = 13f
                typeface = if (active) WpMetroFonts.semibold(this@WpOnlineDictActivity)
                else WpMetroFonts.regular(this@WpOnlineDictActivity)
                setTextColor(if (active) Color.WHITE else 0xFFA0A0A0.toInt())
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(if (active) accent else 0xFF141414.toInt())
                    setStroke(dp(1), if (active) accent else 0xFF333333.toInt())
                }
                setOnClickListener {
                    selectedCategory = cat
                    renderTabs()
                    renderList()
                }
            }
            tabRow.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) })
        }
    }

    private fun renderList() {
        listContainer.removeAllViews()
        val q = queryText.lowercase()
        val filtered = OnlineDictCatalog.entries.filter { entry ->
            val catMatch = selectedCategory == OnlineDictCatalog.Category.ALL || entry.category == selectedCategory
            if (!catMatch) return@filter false
            if (q.isEmpty()) return@filter true
            entry.nameZh.lowercase().contains(q) ||
                entry.nameEn.lowercase().contains(q) ||
                entry.descZh.lowercase().contains(q) ||
                entry.descEn.lowercase().contains(q) ||
                entry.category.zh.lowercase().contains(q) ||
                entry.category.en.lowercase().contains(q)
        }

        if (filtered.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = tr("未找到匹配的开源词库", "No matching open-source dictionaries found")
                textSize = 14f
                setTextColor(0xFF888888.toInt())
                setPadding(0, dp(24), 0, dp(24))
                gravity = Gravity.CENTER
            })
            return
        }

        for (entry in filtered) {
            listContainer.addView(buildEntryCard(entry))
        }
    }

    private fun buildEntryCard(entry: OnlineDictCatalog.DictEntry): View {
        val installed = OnlineDictCatalog.isInstalled(entry)
        val meta = if (installed) OnlineDictCatalog.getMeta(entry) else null
        val hasUpdate = installed && (meta?.hasUpdate == true)
        val progressMsg = activeDownloads[entry.id]

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), if (hasUpdate || installed) accent else 0xFF262626.toInt())
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow.addView(TextView(this).apply {
            text = tr(entry.nameZh, entry.nameEn)
            textSize = 15.5f
            typeface = WpMetroFonts.semibold(this@WpOnlineDictActivity)
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val badgeText = when {
            hasUpdate -> {
                val ver = meta?.latestVersionLabel.orEmpty()
                if (ver.isNotBlank()) tr("有更新 ($ver)", "Update ($ver)") else tr("有更新", "Update")
            }
            installed -> {
                val ver = meta?.versionLabel?.takeIf { it.isNotBlank() }
                    ?: OnlineDictCatalog.installedFile(entry)?.lastModified()?.let { OnlineDictCatalog.formatShortDate(it) }
                    ?: ""
                if (ver.isNotBlank()) tr("已安装 · $ver", "Installed · $ver") else tr("已安装", "Installed")
            }
            else -> entry.sizeHint
        }
        headerRow.addView(TextView(this).apply {
            text = badgeText
            textSize = 11.5f
            typeface = WpMetroFonts.semibold(this@WpOnlineDictActivity)
            setTextColor(
                when {
                    hasUpdate -> 0xFFFFB900.toInt()
                    installed -> accent
                    else -> 0xFF9A9A9A.toInt()
                }
            )
            setPadding(dp(8), 0, 0, 0)
        })
        card.addView(headerRow)

        card.addView(TextView(this).apply {
            text = tr(entry.descZh, entry.descEn)
            textSize = 12.5f
            typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
            setTextColor(0xFFA8A8A8.toInt())
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(4), 0, dp(4))
        })

        card.addView(TextView(this).apply {
            text = "${tr(entry.category.zh, entry.category.en)} · ${entry.sizeHint} · ${entry.license}"
            textSize = 11f
            typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
            setTextColor(0xFF707070.toInt())
        })

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }

        if (progressMsg != null) {
            actionRow.addView(TextView(this).apply {
                text = progressMsg
                textSize = 12.5f
                typeface = WpMetroFonts.semibold(this@WpOnlineDictActivity)
                setTextColor(accent)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            val primaryLabel = when {
                hasUpdate -> tr("立即更新", "Update Now")
                installed -> tr("重新下载", "Re-download")
                else -> tr("下载并安装", "Download & Install")
            }
            val filledPrimary = !installed || hasUpdate
            actionRow.addView(WpMetroViews.button(this, primaryLabel, filled = filledPrimary, accent = accent) {
                startDownload(entry)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            if (installed) {
                actionRow.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
                actionRow.addView(WpMetroViews.button(this, tr("卸载", "Remove"), filled = false, accent = accent) {
                    OnlineDictCatalog.uninstall(entry)
                    reloadEngineDicts()
                    renderUpdateBar()
                    renderList()
                    Toast.makeText(
                        this,
                        tr("已卸载 ${entry.nameZh}", "Removed ${entry.nameEn}"),
                        Toast.LENGTH_SHORT
                    ).show()
                })
            }

            actionRow.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
            actionRow.addView(TextView(this).apply {
                text = "GitHub ↗"
                textSize = 12f
                typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
                setTextColor(0xFF888888.toInt())
                setPadding(dp(6), dp(8), dp(4), dp(8))
                setOnClickListener {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entry.repoUrl))) }
                }
            })
        }

        card.addView(actionRow)

        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })
        return wrap
    }

    private fun formatProgress(dl: Long, total: Long, phase: String): String = when (phase) {
        "resolve" -> tr("正在查询最新版本…", "Resolving latest release...")
        "compile" -> tr("正在编译转换为 .dict…", "Compiling to .dict...")
        else -> {
            val mb = dl / (1024.0 * 1024.0)
            if (total > 0) {
                val pct = ((dl * 100) / total).toInt().coerceIn(0, 100)
                tr(
                    "下载中 $pct% (%.1f MB)…".format(mb),
                    "Downloading $pct% (%.1f MB)...".format(mb)
                )
            } else {
                tr("下载中 %.1f MB…".format(mb), "Downloading %.1f MB...".format(mb))
            }
        }
    }

    private fun startDownload(entry: OnlineDictCatalog.DictEntry) {
        if (activeDownloads.containsKey(entry.id) || isBatchUpdating) return
        activeDownloads[entry.id] = tr("正在连接 GitHub…", "Connecting to GitHub...")
        renderList()

        lifecycleScope.launch {
            val result = OnlineDictCatalog.downloadAndInstall(entry) { dl, total, phase ->
                runOnUiThread {
                    activeDownloads[entry.id] = formatProgress(dl, total, phase)
                    renderList()
                }
            }
            activeDownloads.remove(entry.id)
            result.onSuccess {
                reloadEngineDicts()
                Toast.makeText(
                    this@WpOnlineDictActivity,
                    tr("已安装并启用：${entry.nameZh}", "Installed & enabled: ${entry.nameEn}"),
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    this@WpOnlineDictActivity,
                    tr(
                        "下载失败（请检查网络/代理）：${err.localizedMessage ?: err.javaClass.simpleName}",
                        "Download failed: ${err.localizedMessage ?: err.javaClass.simpleName}"
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
            renderUpdateBar()
            renderList()
        }
    }

    private fun reloadEngineDicts() {
        lifecycleScope.launch {
            runCatching {
                fcitxConn?.runOnReady { reloadPinyinDict() }
            }
        }
    }
}
