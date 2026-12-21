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
import android.provider.OpenableColumns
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.core.reloadPinyinDict
import org.fcitx.fcitx5.android.daemon.FcitxConnection
import org.fcitx.fcitx5.android.daemon.FcitxDaemon
import org.fcitx.fcitx5.android.data.pinyin.OnlineDictCatalog
import org.fcitx.fcitx5.android.data.pinyin.PinyinDictManager
import org.fcitx.fcitx5.android.data.pinyin.dict.BuiltinDictionary
import org.fcitx.fcitx5.android.data.pinyin.dict.LibIMEDictionary
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.updater.WpUpdateChecker
import org.fcitx.fcitx5.android.utils.formatDateTime
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Unified AMOLED pure-black Metro Dictionary Hub:
 * - First tab ("已安装"): manage all local dictionaries (enable/disable, delete, import local
 *   .dict / .scel / .txt / Rime .dict.yaml), showing both local update time and remote update time.
 * - Explore tabs: search, download, and update open-source GitHub dictionaries on demand.
 * - Entire control block (update card, search bar, category tabs) scrolls together with the list
 *   so the viewport stays unobstructed while browsing.
 */
class WpOnlineDictActivity : AppCompatActivity() {

    private var selectedCategory = OnlineDictCatalog.Category.INSTALLED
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

    private val importLocalDictLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        importLocalDictUri(uri)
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

        // Default to Installed tab when user already has local dicts, otherwise All to explore
        val hasUserDicts = PinyinDictManager.listDictionaries().any { it is LibIMEDictionary }
        selectedCategory = if (hasUserDicts) OnlineDictCatalog.Category.INSTALLED else OnlineDictCatalog.Category.ALL

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Keep only the compact page header fixed; everything else scrolls smoothly out of the way
        root.addView(WpMetroViews.pageHeader(
            this,
            "METRO KEYBOARD",
            tr("词库管理", "Dictionaries"),
            accent
        ) { finish() })

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        val scrollBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(36))
        }

        updateBarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollBody.addView(updateBarContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        val searchBox = EditText(this).apply {
            hint = tr("搜索已安装或在线词库（维基、雾凇、地名、人名、诗词…）", "Search installed or online dictionaries...")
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
        scrollBody.addView(searchBox, LinearLayout.LayoutParams(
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
        scrollBody.addView(tabScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollBody.addView(listContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        scroll.addView(scrollBody)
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

    override fun onDestroy() {
        runCatching { FcitxDaemon.disconnect(javaClass.name) }
        super.onDestroy()
    }

    private fun userDictCount(): Int =
        PinyinDictManager.listDictionaries().count { it is LibIMEDictionary }

    private fun renderUpdateBar() {
        updateBarContainer.removeAllViews()
        val installedOnline = OnlineDictCatalog.installedEntries()
        val updatable = OnlineDictCatalog.updatableEntries()
        val lastCheckMs = OnlineDictCatalog.lastCheckTimeMs()
        val localCount = userDictCount()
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
            updatable.isNotEmpty() -> tr(
                "本地共 $localCount 个词库 · 发现 ${updatable.size} 个在线词库有更新",
                "$localCount local dict(s) · ${updatable.size} online update(s) available"
            )
            lastCheckMs > 0L -> tr(
                "本地共 $localCount 个词库 · 上次抓取：${formatDateTime(lastCheckMs)}",
                "$localCount local dict(s) · Last checked: ${formatDateTime(lastCheckMs)}"
            )
            else -> tr(
                "本地共 $localCount 个词库（其中在线词库 ${installedOnline.size} 个）",
                "$localCount local dict(s) (${installedOnline.size} from online hub)"
            )
        }

        box.addView(TextView(this).apply {
            text = statusText
            textSize = 12.5f
            typeface = if (updatable.isNotEmpty()) WpMetroFonts.semibold(this@WpOnlineDictActivity)
            else WpMetroFonts.regular(this@WpOnlineDictActivity)
            setTextColor(if (updatable.isNotEmpty() || isCheckingUpdates || isBatchUpdating) accent else 0xFFD0D0D0.toInt())
        })

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(2))
        }

        val checkLabel = if (isCheckingUpdates) {
            tr("检查中…", "Checking...")
        } else {
            tr("检查更新", "Check Updates")
        }
        btnRow.addView(WpMetroViews.button(this, checkLabel, filled = false, accent = accent) {
            if (!isCheckingUpdates && !isBatchUpdating) {
                runCheckUpdates()
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        btnRow.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))

        if (updatable.isNotEmpty()) {
            val batchLabel = if (isBatchUpdating) {
                tr("更新中…", "Updating...")
            } else {
                tr("一键更新 (${updatable.size})", "Update All (${updatable.size})")
            }
            btnRow.addView(WpMetroViews.button(this, batchLabel, filled = true, accent = accent) {
                if (!isBatchUpdating && !isCheckingUpdates) {
                    runBatchUpdate(updatable)
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            btnRow.addView(WpMetroViews.button(this, tr("导入词库", "Import Dict"), filled = false, accent = accent) {
                importLocalDictLauncher.launch(arrayOf("*/*"))
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        box.addView(btnRow)

        val (wifiToggleRow, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("自动检查更新", "Auto-check updates"),
            summary = tr("每周 仅WiFi", "Weekly · Wi-Fi only"),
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

    private fun importLocalDictUri(uri: Uri) {
        val displayName = queryDisplayName(uri) ?: "imported.dict"
        Toast.makeText(
            this,
            tr("正在导入并编译：$displayName…", "Importing $displayName..."),
            Toast.LENGTH_SHORT
        ).show()

        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { input ->
                        PinyinDictManager.importFromInputStream(input, displayName).getOrThrow()
                    } ?: error(tr("无法读取所选文件", "Could not open file"))
                }
            }
            res.onSuccess { dict ->
                reloadEngineDicts()
                selectedCategory = OnlineDictCatalog.Category.INSTALLED
                renderUpdateBar()
                renderTabs()
                renderList()
                Toast.makeText(
                    this@WpOnlineDictActivity,
                    tr("已导入词库：${dict.name}", "Imported dictionary: ${dict.name}"),
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    this@WpOnlineDictActivity,
                    tr(
                        "导入失败（支持 .dict / .scel / .txt / .dict.yaml）：${err.localizedMessage ?: err.javaClass.simpleName}",
                        "Import failed: ${err.localizedMessage ?: err.javaClass.simpleName}"
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun runCheckUpdates() {
        isCheckingUpdates = true
        updateStatusOverride = tr("正在抓取远端词库更新时间…", "Fetching remote dictionary timestamps...")
        renderUpdateBar()

        lifecycleScope.launch {
            val summary = OnlineDictCatalog.checkUpdatesForInstalled(includeAllRemoteDates = true) { checked, total, current ->
                runOnUiThread {
                    updateStatusOverride = tr(
                        "正在抓取 ($checked/$total)：${current.nameZh}…",
                        "Checking ($checked/$total): ${current.nameEn}..."
                    )
                    renderUpdateBar()
                }
            }
            isCheckingUpdates = false
            updateStatusOverride = null
            renderUpdateBar()
            renderTabs()
            renderList()

            val msg = when {
                summary.updatableIds.isNotEmpty() -> tr(
                    "已抓取远端时间，发现 ${summary.updatableIds.size} 个已安装词库有更新",
                    "${summary.updatableIds.size} installed dictionary update(s) found"
                )
                summary.failedCount > 0 -> tr(
                    "抓取完成，有 ${summary.failedCount} 个词库连接失败",
                    "Finished; ${summary.failedCount} failed to connect"
                )
                else -> tr(
                    "已刷新全部 ${summary.checkedCount} 个词库的远端更新时间",
                    "Refreshed remote dates for ${summary.checkedCount} dictionaries"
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
            renderTabs()
            renderList()

            val msg = if (failCount == 0) {
                tr("已成功更新全部 $okCount 个词库", "Updated all $okCount dictionaries")
            } else {
                tr("更新完成：成功 $okCount 个，失败 $failCount 个", "Updated $okCount, failed $failCount")
            }
            Toast.makeText(this@WpOnlineDictActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun renderTabs() {
        tabRow.removeAllViews()
        val localCount = userDictCount()
        for (cat in OnlineDictCatalog.Category.entries) {
            val active = cat == selectedCategory
            val label = if (cat == OnlineDictCatalog.Category.INSTALLED) {
                "${tr(cat.zh, cat.en)} ($localCount)"
            } else {
                tr(cat.zh, cat.en)
            }
            val chip = TextView(this).apply {
                text = label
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
        if (selectedCategory == OnlineDictCatalog.Category.INSTALLED) {
            renderInstalledTab()
            return
        }

        val q = queryText.lowercase(Locale.ROOT)
        val filtered = OnlineDictCatalog.entries.filter { entry ->
            val catMatch = selectedCategory == OnlineDictCatalog.Category.ALL || entry.category == selectedCategory
            if (!catMatch) return@filter false
            if (q.isEmpty()) return@filter true
            entry.nameZh.lowercase(Locale.ROOT).contains(q) ||
                entry.nameEn.lowercase(Locale.ROOT).contains(q) ||
                entry.descZh.lowercase(Locale.ROOT).contains(q) ||
                entry.descEn.lowercase(Locale.ROOT).contains(q) ||
                entry.category.zh.lowercase(Locale.ROOT).contains(q) ||
                entry.category.en.lowercase(Locale.ROOT).contains(q)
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
            listContainer.addView(buildOnlineEntryCard(entry))
        }
    }

    private fun renderInstalledTab() {
        val q = queryText.lowercase(Locale.ROOT)
        val allLocal = PinyinDictManager.listDictionaries()
        val userDicts = allLocal.filterIsInstance<LibIMEDictionary>().filter { d ->
            if (q.isEmpty()) true else {
                val matched = OnlineDictCatalog.findByInstalledBaseName(d.name)
                d.name.lowercase(Locale.ROOT).contains(q) ||
                    (matched != null && (matched.nameZh.lowercase(Locale.ROOT).contains(q) || matched.nameEn.lowercase(Locale.ROOT).contains(q)))
            }
        }
        val builtinDicts = allLocal.filterIsInstance<BuiltinDictionary>().filter { d ->
            q.isEmpty() || d.name.lowercase(Locale.ROOT).contains(q)
        }

        if (userDicts.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = tr(
                    "当前暂无已安装的扩展词库，可点击上方「导入词库」或切到右侧分类下载开源词库。",
                    "No custom dictionaries installed yet. Use Import Dict above or browse online categories."
                )
                textSize = 13.5f
                typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
                setTextColor(0xFF888888.toInt())
                setLineSpacing(dp(3).toFloat(), 1f)
                setPadding(0, dp(16), 0, dp(20))
            })
        } else {
            for (dict in userDicts) {
                listContainer.addView(buildLocalDictCard(dict))
            }
        }

        if (builtinDicts.isNotEmpty()) {
            listContainer.addView(WpMetroViews.sectionHeader(
                this,
                tr("内置基础词库 (${builtinDicts.size})", "Built-in Dictionaries (${builtinDicts.size})"),
                accent,
                topMarginDp = 12
            ))
            for (b in builtinDicts) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(11), dp(14), dp(11))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 0f
                        setColor(0xFF0A0A0A.toInt())
                        setStroke(dp(1), 0xFF222222.toInt())
                    }
                }
                card.addView(TextView(this).apply {
                    text = b.name
                    textSize = 14.5f
                    typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
                    setTextColor(Color.WHITE)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                card.addView(TextView(this).apply {
                    text = "${formatFileSize(b.file)} · ${tr("内置启用", "Built-in")}"
                    textSize = 12f
                    typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
                    setTextColor(0xFF7A7A7A.toInt())
                })
                listContainer.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) })
            }
        }
    }

    private fun buildLocalDictCard(dict: LibIMEDictionary): View {
        val onlineEntry = OnlineDictCatalog.findByInstalledBaseName(dict.name)
        val meta = onlineEntry?.let { OnlineDictCatalog.getMeta(it) }
        val remoteSnap = onlineEntry?.let { OnlineDictCatalog.getRemoteSnapshot(it) }
        val hasUpdate = meta?.hasUpdate == true
        val progressMsg = onlineEntry?.let { activeDownloads[it.id] }

        val localMs = (meta?.installedAtMs ?: 0L).takeIf { it > 0L } ?: dict.file.lastModified()
        val remoteMs = (remoteSnap?.updatedAtMs ?: 0L).takeIf { it > 0L }
            ?: (meta?.remoteUpdatedAtMs ?: 0L)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), when {
                    hasUpdate -> 0xFFFFB900.toInt()
                    dict.isEnabled -> accent
                    else -> 0xFF262626.toInt()
                })
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleText = if (onlineEntry != null) tr(onlineEntry.nameZh, onlineEntry.nameEn) else dict.name
        headerRow.addView(TextView(this).apply {
            text = titleText
            textSize = 15.5f
            typeface = WpMetroFonts.semibold(this@WpOnlineDictActivity)
            setTextColor(if (dict.isEnabled) Color.WHITE else 0xFF888888.toInt())
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val badgeText = when {
            hasUpdate -> tr("有更新", "Update")
            onlineEntry != null -> tr("在线词库", "Online")
            else -> tr("本地导入", "Local")
        }
        headerRow.addView(TextView(this).apply {
            text = badgeText
            textSize = 11.5f
            typeface = WpMetroFonts.semibold(this@WpOnlineDictActivity)
            setTextColor(if (hasUpdate) 0xFFFFB900.toInt() else accent)
            setPadding(dp(8), 0, 0, 0)
        })
        card.addView(headerRow)

        // Size, local date, and remote date each on its own line
        val dateParts = mutableListOf<String>()
        dateParts.add(tr("文件大小：${formatFileSize(dict.file)}", "Size: ${formatFileSize(dict.file)}"))
        if (localMs > 0L) {
            dateParts.add(tr("本地更新：${OnlineDictCatalog.formatShortDate(localMs)}", "Local: ${OnlineDictCatalog.formatShortDate(localMs)}"))
        }
        if (onlineEntry != null) {
            val remoteLabel = when {
                remoteMs > 0L -> OnlineDictCatalog.formatShortDate(remoteMs)
                !remoteSnap?.versionLabel.isNullOrBlank() -> remoteSnap!!.versionLabel
                !meta?.latestVersionLabel.isNullOrBlank() -> meta!!.latestVersionLabel
                else -> ""
            }
            if (remoteLabel.isNotBlank()) {
                dateParts.add(tr("远端更新：$remoteLabel", "Remote: $remoteLabel"))
            }
        }
        card.addView(TextView(this).apply {
            text = dateParts.joinToString("\n")
            textSize = 12f
            typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
            setTextColor(0xFFA0A0A0.toInt())
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(4), 0, dp(4))
        })

        // Compact enable/disable toggle without redundant "启用此词库" title
        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(8))
        }
        val onLabel = tr("开", "On")
        val offLabel = tr("关", "Off")
        val stateLabel = TextView(this).apply {
            text = if (dict.isEnabled) onLabel else offLabel
            textSize = 14f
            typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
            setTextColor(if (dict.isEnabled) Color.WHITE else 0xFF9A9A9A.toInt())
            setPadding(dp(12), 0, 0, 0)
        }
        val toggle = WpMetroToggle(this, accent).apply {
            setChecked(dict.isEnabled, animated = false)
            onChanged = { enabled ->
                stateLabel.text = if (enabled) onLabel else offLabel
                stateLabel.setTextColor(if (enabled) Color.WHITE else 0xFF9A9A9A.toInt())
                if (enabled) dict.enable() else dict.disable()
                reloadEngineDicts()
                renderList()
            }
        }
        switchRow.addView(toggle)
        switchRow.addView(stateLabel)
        switchRow.setOnClickListener { toggle.performClick() }
        card.addView(switchRow)

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, 0)
        }
        if (progressMsg != null) {
            actionRow.addView(TextView(this).apply {
                text = progressMsg
                textSize = 12.5f
                typeface = WpMetroFonts.semibold(this@WpOnlineDictActivity)
                setTextColor(accent)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            if (onlineEntry != null) {
                val upLabel = if (hasUpdate) tr("立即更新", "Update Now") else tr("重新下载", "Re-download")
                actionRow.addView(WpMetroViews.button(this, upLabel, filled = hasUpdate, accent = accent) {
                    startDownload(onlineEntry)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                actionRow.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
            }
            actionRow.addView(WpMetroViews.button(this, tr("删除", "Delete"), filled = false, accent = 0xFFCC4444.toInt()) {
                if (onlineEntry != null) {
                    OnlineDictCatalog.uninstall(onlineEntry)
                } else {
                    dict.file.delete()
                }
                reloadEngineDicts()
                renderUpdateBar()
                renderTabs()
                renderList()
                Toast.makeText(this, tr("已删除：$titleText", "Deleted: $titleText"), Toast.LENGTH_SHORT).show()
            }, LinearLayout.LayoutParams(
                if (onlineEntry != null) LinearLayout.LayoutParams.WRAP_CONTENT else 0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                if (onlineEntry != null) 0f else 1f
            ))
        }
        card.addView(actionRow)

        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })
        return wrap
    }

    private fun buildOnlineEntryCard(entry: OnlineDictCatalog.DictEntry): View {
        val instFile = OnlineDictCatalog.installedFile(entry)
        val installed = instFile != null
        val meta = if (installed) OnlineDictCatalog.getMeta(entry) else null
        val remoteSnap = OnlineDictCatalog.getRemoteSnapshot(entry)
        val hasUpdate = installed && (meta?.hasUpdate == true)
        val progressMsg = activeDownloads[entry.id]

        val localMs = if (installed) {
            (meta?.installedAtMs ?: 0L).takeIf { it > 0L } ?: (instFile?.lastModified() ?: 0L)
        } else 0L
        val remoteMs = (remoteSnap?.updatedAtMs ?: 0L).takeIf { it > 0L }
            ?: (meta?.remoteUpdatedAtMs ?: 0L)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), when {
                    hasUpdate -> 0xFFFFB900.toInt()
                    installed -> accent
                    else -> 0xFF262626.toInt()
                })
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
            hasUpdate -> tr("有更新", "Update")
            installed -> tr("已安装", "Installed")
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

        // Explicit local & remote update date display
        val metaParts = mutableListOf(
            tr(entry.category.zh, entry.category.en),
            entry.sizeHint,
            entry.license
        )
        card.addView(TextView(this).apply {
            text = metaParts.joinToString(" · ")
            textSize = 11f
            typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
            setTextColor(0xFF707070.toInt())
        })

        val timeParts = mutableListOf<String>()
        val remoteDateStr = when {
            remoteMs > 0L -> OnlineDictCatalog.formatShortDate(remoteMs)
            !remoteSnap?.versionLabel.isNullOrBlank() -> remoteSnap!!.versionLabel
            !meta?.latestVersionLabel.isNullOrBlank() -> meta!!.latestVersionLabel
            else -> ""
        }
        if (remoteDateStr.isNotBlank()) {
            timeParts.add(tr("远端更新：$remoteDateStr", "Remote: $remoteDateStr"))
        }
        if (installed && localMs > 0L) {
            timeParts.add(tr("本地更新：${OnlineDictCatalog.formatShortDate(localMs)}", "Local: ${OnlineDictCatalog.formatShortDate(localMs)}"))
        }
        if (timeParts.isNotEmpty()) {
            card.addView(TextView(this).apply {
                text = timeParts.joinToString("\n")
                textSize = 11.5f
                typeface = WpMetroFonts.regular(this@WpOnlineDictActivity)
                setTextColor(if (hasUpdate) 0xFFFFCC66.toInt() else 0xFF9A9A9A.toInt())
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(0, dp(4), 0, 0)
            })
        }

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
                    renderTabs()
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

    private fun formatFileSize(file: File): String {
        val bytes = file.length()
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> "${bytes / 1024L} KB"
            else -> "$bytes B"
        }
    }

    private fun formatProgress(dl: Long, total: Long, phase: String): String = when (phase) {
        "resolve" -> tr("正在查询最新版本…", "Resolving latest release...")
        "compile" -> tr("正在编译转换为 .dict…", "Compiling to .dict...")
        else -> {
            val mbStr = String.format(Locale.US, "%.1f", dl / (1024.0 * 1024.0))
            if (total > 0) {
                val pct = ((dl * 100) / total).toInt().coerceIn(0, 100)
                tr("下载中 $pct% ($mbStr MB)…", "Downloading $pct% ($mbStr MB)...")
            } else {
                tr("下载中 $mbStr MB…", "Downloading $mbStr MB...")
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
            renderTabs()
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
