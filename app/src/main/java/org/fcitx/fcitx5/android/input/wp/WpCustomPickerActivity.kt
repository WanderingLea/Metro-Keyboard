/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Unified AMOLED pure-black Windows Phone Metro manager for:
 * 1. Custom Phrases (with Fcitx5 / Rime Weasel / iFlytek multi-format import & export)
 * 2. Custom Kaomoji ("★ 我的")
 * 3. Custom Emoji ("★ 我的")
 */
package org.fcitx.fcitx5.android.input.wp

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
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
import org.fcitx.fcitx5.android.core.reloadPinyinCustomPhrase
import org.fcitx.fcitx5.android.daemon.FcitxConnection
import org.fcitx.fcitx5.android.daemon.FcitxDaemon
import org.fcitx.fcitx5.android.data.pinyin.CustomPhraseManager
import org.fcitx.fcitx5.android.data.pinyin.customphrase.CustomPhraseCodec
import org.fcitx.fcitx5.android.data.pinyin.customphrase.CustomPhraseFormat
import org.fcitx.fcitx5.android.data.pinyin.customphrase.PinyinCustomPhrase
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

class WpCustomPickerActivity : AppCompatActivity() {

    private enum class Tab { PHRASE, KAOMOJI, EMOJI }

    private val group by lazy { intent.getStringExtra("pickerCategory") }
    private val categoryName by lazy { intent.getStringExtra("pickerLabel").orEmpty() }

    private var currentTab = Tab.PHRASE
    private lateinit var tabPhrase: TextView
    private lateinit var tabKaomoji: TextView
    private lateinit var tabEmoji: TextView

    // Phrase form controls
    private lateinit var phraseFormBox: LinearLayout
    private lateinit var phraseKeyInput: EditText
    private lateinit var phraseOrderInput: EditText
    private lateinit var phraseValueInput: EditText

    // Kaomoji / Emoji single-line input controls
    private lateinit var pickerFormBox: LinearLayout
    private lateinit var pickerInputField: EditText

    private lateinit var countHint: TextView
    private lateinit var listContainer: LinearLayout

    private var accentColor: Int = WpAccent.Cyan.color
    private var fcitxConn: FcitxConnection? = null
    private val phrases = ArrayList<PinyinCustomPhrase>()
    private var pendingExportFormat: CustomPhraseFormat = CustomPhraseFormat.Fcitx5

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handleImportUri(uri)
    }

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) handleExportUri(uri, pendingExportFormat)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun tr(zh: String, en: String): String = WpL10n.t(this, zh, en)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        accentColor = ThemeManager.prefs.wpAccent.getValue().color
        fcitxConn = runCatching { FcitxDaemon.connect(javaClass.name) }.getOrNull()

        currentTab = when (intent.getStringExtra(EXTRA_MODE)) {
            MODE_KAOMOJI -> Tab.KAOMOJI
            MODE_EMOJI -> Tab.EMOJI
            else -> Tab.PHRASE
        }

        val loaded = runCatching { CustomPhraseManager.load() }.getOrNull()
        if (loaded != null) {
            phrases.clear()
            phrases.addAll(loaded)
        }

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
            tr("添加自定义短语与表情", "Custom Phrases & Emoji"),
            accentColor
        ) { finish() })

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(16))
        }

        // WP Pivot tabs: 短语 | 颜文字 | Emoji
        val pivotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(12))
        }
        fun makeTab(label: String, tab: Tab) = TextView(this).apply {
            text = label
            textSize = 20f
            typeface = WpMetroFonts.light(this@WpCustomPickerActivity)
            setPadding(0, dp(4), dp(22), dp(6))
            setOnClickListener {
                currentTab = tab
                refreshUi()
            }
        }
        tabPhrase = makeTab(tr("自定义短语", "Phrases"), Tab.PHRASE)
        tabKaomoji = makeTab(tr("颜文字", "Kaomoji"), Tab.KAOMOJI)
        tabEmoji = makeTab("Emoji", Tab.EMOJI)
        pivotRow.addView(tabPhrase)
        pivotRow.addView(tabKaomoji)
        pivotRow.addView(tabEmoji)
        if (group != null) {
            tabPhrase.visibility = View.GONE
            tabEmoji.visibility = if (currentTab == Tab.EMOJI) View.VISIBLE else View.GONE
            tabKaomoji.visibility = if (currentTab == Tab.KAOMOJI) View.VISIBLE else View.GONE
            (if (currentTab == Tab.EMOJI) tabEmoji else tabKaomoji).text = categoryName
        }
        content.addView(pivotRow)

        // === Phrase input form + multi-format import/export ===
        phraseFormBox = buildPhraseForm()
        content.addView(phraseFormBox)

        // === Kaomoji / Emoji quick-add form ===
        pickerFormBox = buildPickerForm()
        content.addView(pickerFormBox)

        countHint = TextView(this).apply {
            textSize = 12f
            typeface = WpMetroFonts.regular(this@WpCustomPickerActivity)
            setTextColor(0xFF999999.toInt())
            setPadding(0, dp(4), 0, dp(8))
        }
        content.addView(countHint)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(listContainer)
        content.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        root.addView(content, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
        refreshUi()
    }

    override fun onDestroy() {
        runCatching { FcitxDaemon.disconnect(javaClass.name) }
        super.onDestroy()
    }

    private fun styledEditText(hintText: String, numeric: Boolean = false): EditText = EditText(this).apply {
        hint = hintText
        setTextColor(Color.WHITE)
        setHintTextColor(0xFF707070.toInt())
        textSize = 14.5f
        typeface = WpMetroFonts.regular(this@WpCustomPickerActivity)
        isSingleLine = true
        if (numeric) {
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        setPadding(dp(11), dp(9), dp(11), dp(9))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 0f
            setColor(0xFF121212.toInt())
            setStroke(dp(1), 0xFF4A4A4A.toInt())
        }
    }

    private fun buildPhraseForm(): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(8))
        }

        val topInputs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        phraseKeyInput = styledEditText(tr("拼音编码（如 yx）", "Code (e.g. eml)"))
        phraseOrderInput = styledEditText(tr("位次", "Pos"), numeric = true).apply {
            setText("1")
        }
        topInputs.addView(phraseKeyInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })
        topInputs.addView(phraseOrderInput, LinearLayout.LayoutParams(dp(72), LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(topInputs, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        val valRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        phraseValueInput = styledEditText(tr("短语内容（如邮箱、地址、常用句）", "Phrase text (email, address, snippet)"))
        valRow.addView(phraseValueInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })
        valRow.addView(WpMetroViews.button(this, tr("添加", "Add"), filled = true, accent = accentColor) {
            addPhraseFromInputs()
        })
        box.addView(valRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        // Import / Export bar (Fcitx5, Rime/Weasel, iFlytek)
        val ioRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        ioRow.addView(WpMetroViews.button(this, tr("导入短语", "Import"), filled = false, accent = accentColor) {
            importLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })
        ioRow.addView(WpMetroViews.button(this, tr("导出短语", "Export"), filled = false, accent = accentColor) {
            showExportDialog()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(ioRow)

        return box
    }

    private fun buildPickerForm(): LinearLayout {
        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        pickerInputField = styledEditText("")
        addRow.addView(pickerInputField, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })
        addRow.addView(WpMetroViews.button(this, tr("添加", "Add"), filled = true, accent = accentColor) {
            val raw = pickerInputField.text?.toString().orEmpty()
            val ok = if (group != null) {
                WpCustomPickerStore.changeCategory(this@WpCustomPickerActivity, group!!, raw)
            } else if (currentTab == Tab.KAOMOJI) {
                WpCustomPickerStore.addCustomKaomoji(this@WpCustomPickerActivity, raw)
            } else {
                WpCustomPickerStore.addCustomEmoji(this@WpCustomPickerActivity, raw)
            }
            if (ok) {
                pickerInputField.setText("")
                refreshUi()
                Toast.makeText(
                    this@WpCustomPickerActivity,
                    if (group != null) tr("已添加到 $categoryName", "Added to $categoryName") else tr("已添加到「★ 我的」分组", "Added to ★ Favorites"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        })
        return addRow
    }

    private fun addPhraseFromInputs() {
        val key = phraseKeyInput.text?.toString()?.trim().orEmpty()
        val value = phraseValueInput.text?.toString().orEmpty()
        val order = phraseOrderInput.text?.toString()?.trim()?.toIntOrNull()?.coerceIn(1, 99) ?: 1

        if (key.isEmpty() || !key.all { it in 'a'..'z' || it in 'A'..'Z' }) {
            Toast.makeText(this, tr("编码请输入英文字母（如 yx）", "Code must contain letters only"), Toast.LENGTH_SHORT).show()
            return
        }
        if (value.isBlank()) {
            Toast.makeText(this, tr("请输入短语内容", "Please enter phrase text"), Toast.LENGTH_SHORT).show()
            return
        }

        val entry = PinyinCustomPhrase(key.lowercase(), order, value)
        phrases.add(0, entry)
        savePhrasesAndReload()
        phraseKeyInput.setText("")
        phraseValueInput.setText("")
        phraseOrderInput.setText("1")
        refreshUi()
        Toast.makeText(this, tr("已添加自定义短语", "Custom phrase added"), Toast.LENGTH_SHORT).show()
    }

    private fun showEditPhraseDialog(index: Int) {
        val item = phrases.getOrNull(index) ?: return
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }
        val keyEt = EditText(this).apply {
            hint = tr("编码", "Code")
            setText(item.key)
            isSingleLine = true
        }
        val orderEt = EditText(this).apply {
            hint = tr("候选位次 (1-99)", "Position (1-99)")
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(item.order.absoluteValue.toString())
            isSingleLine = true
        }
        val valEt = EditText(this).apply {
            hint = tr("短语内容", "Phrase")
            setText(item.value)
        }
        box.addView(keyEt)
        box.addView(orderEt)
        box.addView(valEt)

        AlertDialog.Builder(this)
            .setTitle(tr("编辑自定义短语", "Edit Custom Phrase"))
            .setView(box)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val newKey = keyEt.text?.toString()?.trim()?.lowercase().orEmpty()
                val newOrder = orderEt.text?.toString()?.trim()?.toIntOrNull()?.coerceIn(1, 99) ?: 1
                val newVal = valEt.text?.toString().orEmpty()
                if (newKey.isNotEmpty() && newKey.all { it in 'a'..'z' } && newVal.isNotBlank()) {
                    val signedOrder = if (item.enabled) newOrder else -newOrder
                    phrases[index] = PinyinCustomPhrase(newKey, signedOrder, newVal)
                    savePhrasesAndReload()
                    refreshUi()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun savePhrasesAndReload() {
        val snapshot = phrases.toTypedArray()
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { CustomPhraseManager.save(snapshot) }
            }
            runCatching {
                fcitxConn?.runOnReady { reloadPinyinCustomPhrase() }
            }
        }
    }

    private fun showExportDialog() {
        if (phrases.isEmpty()) {
            Toast.makeText(this, tr("当前没有可导出的自定义短语", "No custom phrases to export"), Toast.LENGTH_SHORT).show()
            return
        }
        val formats = CustomPhraseFormat.entries.toTypedArray()
        val labels = formats.map { fmt ->
            when (fmt) {
                CustomPhraseFormat.Fcitx5 -> tr("Fcitx5 原生格式 (key,order=phrase)", "Fcitx5 Native (key,order=phrase)")
                CustomPhraseFormat.Rime -> tr("小狼毫 / Rime 格式 (custom_phrase.txt)", "Rime / Weasel (custom_phrase.txt)")
                CustomPhraseFormat.Iflytek -> tr("讯飞输入法格式 (key,order=phrase)", "iFlytek (key,order=phrase)")
            }
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle(tr("选择导出格式", "Export Format"))
            .setItems(labels) { _, which ->
                pendingExportFormat = formats[which]
                exportLauncher.launch(pendingExportFormat.defaultFileName)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun handleImportUri(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        val text = CustomPhraseCodec.decodeBytes(stream.readBytes())
                        CustomPhraseCodec.importFromText(text)
                    }
                }.getOrNull()
            }
            if (result == null || result.entries.isEmpty()) {
                Toast.makeText(
                    this@WpCustomPickerActivity,
                    tr("未识别到有效自定义短语（支持 Fcitx5 / 小狼毫 Rime / 讯飞格式）", "No valid phrases found (Fcitx5 / Rime / iFlytek)"),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val fmtLabel = result.detectedFormats.joinToString(" / ") {
                when (it) {
                    CustomPhraseFormat.Fcitx5 -> "Fcitx5"
                    CustomPhraseFormat.Rime -> tr("小狼毫 Rime", "Rime")
                    CustomPhraseFormat.Iflytek -> tr("讯飞", "iFlytek")
                }
            }
            val msg = tr(
                "解析到 ${result.entries.size} 条短语（识别格式：$fmtLabel）。请选择导入方式：",
                "Parsed ${result.entries.size} phrases ($fmtLabel). Choose import mode:"
            )
            AlertDialog.Builder(this@WpCustomPickerActivity)
                .setTitle(tr("导入自定义短语", "Import Custom Phrases"))
                .setMessage(msg)
                .setPositiveButton(tr("合并追加", "Merge")) { _, _ ->
                    applyImportedPhrases(result.entries, replace = false)
                }
                .setNeutralButton(tr("覆盖替换", "Replace")) { _, _ ->
                    applyImportedPhrases(result.entries, replace = true)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun applyImportedPhrases(incoming: List<PinyinCustomPhrase>, replace: Boolean) {
        if (replace) {
            phrases.clear()
            phrases.addAll(incoming)
        } else {
            val existing = phrases.map { it.key to it.value }.toHashSet()
            incoming.forEach { item ->
                if (existing.add(item.key to item.value)) {
                    phrases.add(item)
                }
            }
        }
        savePhrasesAndReload()
        refreshUi()
        Toast.makeText(
            this,
            tr("已导入，当前共 ${phrases.size} 条自定义短语", "Imported (${phrases.size} total phrases)"),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun handleExportUri(uri: Uri, format: CustomPhraseFormat) {
        val snapshot = phrases.toList()
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = CustomPhraseCodec.exportToText(snapshot, format)
                    contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(text.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
            }
            Toast.makeText(
                this@WpCustomPickerActivity,
                if (ok) tr("已导出 ${snapshot.size} 条短语", "Exported ${snapshot.size} phrases")
                else tr("导出失败", "Export failed"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun refreshUi() {
        tabPhrase.setTextColor(if (currentTab == Tab.PHRASE) Color.WHITE else 0xFF666666.toInt())
        tabKaomoji.setTextColor(if (currentTab == Tab.KAOMOJI) Color.WHITE else 0xFF666666.toInt())
        tabEmoji.setTextColor(if (currentTab == Tab.EMOJI) Color.WHITE else 0xFF666666.toInt())

        phraseFormBox.visibility = if (currentTab == Tab.PHRASE) View.VISIBLE else View.GONE
        pickerFormBox.visibility = if (currentTab == Tab.PHRASE) View.GONE else View.VISIBLE

        listContainer.removeAllViews()

        when (currentTab) {
            Tab.PHRASE -> renderPhraseList()
            Tab.KAOMOJI -> {
                pickerInputField.hint = tr("输入或粘贴自定义颜文字（如 ᐕ)b）", "Enter or paste custom kaomoji (e.g. ᐕ)b)")
                renderPickerList(group?.let { WpCustomPickerStore.category(this, it) } ?: WpCustomPickerStore.getCustomKaomoji(this), isKaomoji = true)
            }
            Tab.EMOJI -> {
                pickerInputField.hint = tr("输入或粘贴自定义 Emoji 或组合符号", "Enter or paste custom Emoji or symbols")
                renderPickerList(group?.let { WpCustomPickerStore.category(this, it) } ?: WpCustomPickerStore.getCustomEmojis(this), isKaomoji = false)
            }
        }
    }

    private fun renderPhraseList() {
        countHint.text = tr(
            "当前共 ${phrases.size} 条自定义短语 · 支持 Fcitx5 / 小狼毫 Rime / 讯飞导入导出",
            "${phrases.size} custom phrases · Supports Fcitx5 / Rime / iFlytek import & export"
        )
        if (phrases.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = tr("暂无自定义短语，可在上方添加或导入外部短语文件", "No custom phrases yet. Add one above or import a file.")
                textSize = 14f
                typeface = WpMetroFonts.regular(this@WpCustomPickerActivity)
                setTextColor(0xFF777777.toInt())
                setPadding(0, dp(24), 0, dp(24))
            })
            return
        }

        phrases.forEachIndexed { idx, entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(11), dp(10), dp(11))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(0xFF0E0E0E.toInt())
                    setStroke(dp(1), 0xFF242424.toInt())
                }
                setOnClickListener { showEditPhraseDialog(idx) }
            }

            val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            textCol.addView(TextView(this).apply {
                text = entry.value
                textSize = 15.5f
                typeface = WpMetroFonts.regular(this@WpCustomPickerActivity)
                setTextColor(if (entry.enabled) Color.WHITE else 0xFF777777.toInt())
            })
            textCol.addView(TextView(this).apply {
                text = tr(
                    "编码：${entry.key} · 候选第 ${entry.order.absoluteValue} 位",
                    "Code: ${entry.key} · Pos #${entry.order.absoluteValue}"
                )
                textSize = 12f
                typeface = WpMetroFonts.regular(this@WpCustomPickerActivity)
                setTextColor(accentColor)
                setPadding(0, dp(2), 0, 0)
            })
            row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val del = TextView(this).apply {
                text = tr("删除", "Delete")
                textSize = 12.5f
                typeface = WpMetroFonts.regular(this@WpCustomPickerActivity)
                setTextColor(0xFFFF6666.toInt())
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setBackgroundColor(0xFF261212.toInt())
                setOnClickListener {
                    phrases.removeAt(idx)
                    savePhrasesAndReload()
                    refreshUi()
                }
            }
            row.addView(del)

            listContainer.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) })
        }
    }

    private fun renderPickerList(items: List<String>, isKaomoji: Boolean) {
        countHint.text = if (group != null) tr("$categoryName · 已添加 ${items.size} 条", "$categoryName · ${items.size} added") else tr(
            "当前已收藏 ${items.size} 条 · 键盘内进入对应面板「★」分类即可一键输入",
            "${items.size} saved · Open the ★ tab in the keyboard picker to insert"
        )
        if (items.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = tr("暂无自定义条目，请在上方输入后点击「添加」", "No custom items yet. Enter one above and tap Add.")
                textSize = 14f
                typeface = WpMetroFonts.regular(this@WpCustomPickerActivity)
                setTextColor(0xFF777777.toInt())
                setPadding(0, dp(24), 0, dp(24))
            })
            return
        }

        items.forEach { entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(11), dp(10), dp(11))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(0xFF0E0E0E.toInt())
                    setStroke(dp(1), 0xFF242424.toInt())
                }
            }
            row.addView(TextView(this).apply {
                text = entry
                textSize = 18f
                setTextColor(Color.WHITE)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val del = TextView(this).apply {
                text = tr("删除", "Delete")
                textSize = 12.5f
                typeface = WpMetroFonts.regular(this@WpCustomPickerActivity)
                setTextColor(0xFFFF6666.toInt())
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setBackgroundColor(0xFF261212.toInt())
                setOnClickListener {
                    if (group != null) {
                        WpCustomPickerStore.changeCategory(this@WpCustomPickerActivity, group!!, entry, true)
                    } else if (isKaomoji) {
                        WpCustomPickerStore.removeCustomKaomoji(this@WpCustomPickerActivity, entry)
                    } else {
                        WpCustomPickerStore.removeCustomEmoji(this@WpCustomPickerActivity, entry)
                    }
                    refreshUi()
                }
            }
            row.addView(del)

            listContainer.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) })
        }
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_PHRASE = "phrase"
        const val MODE_KAOMOJI = "kaomoji"
        const val MODE_EMOJI = "emoji"
    }
}
