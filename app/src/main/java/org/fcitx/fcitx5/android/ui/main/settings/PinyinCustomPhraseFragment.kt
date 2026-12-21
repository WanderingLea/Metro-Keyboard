/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings

import android.app.AlertDialog
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.reloadPinyinCustomPhrase
import org.fcitx.fcitx5.android.data.pinyin.CustomPhraseManager
import org.fcitx.fcitx5.android.data.pinyin.customphrase.CustomPhraseCodec
import org.fcitx.fcitx5.android.data.pinyin.customphrase.CustomPhraseFormat
import org.fcitx.fcitx5.android.data.pinyin.customphrase.PinyinCustomPhrase
import org.fcitx.fcitx5.android.input.wp.WpMetroStyle
import org.fcitx.fcitx5.android.input.wp.WpMetroViews
import org.fcitx.fcitx5.android.ui.common.BaseDynamicListUi
import org.fcitx.fcitx5.android.ui.common.OnItemChangedListener
import org.fcitx.fcitx5.android.ui.main.EditDeleteMenuProvider
import org.fcitx.fcitx5.android.ui.main.MainViewModel
import org.fcitx.fcitx5.android.ui.main.MainViewModel.ButtonMode
import org.fcitx.fcitx5.android.utils.NaiveDustman
import org.fcitx.fcitx5.android.utils.materialTextInput
import org.fcitx.fcitx5.android.utils.onPositiveButtonClick
import org.fcitx.fcitx5.android.utils.str
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.verticalLayout
import splitties.views.setPaddingDp
import kotlin.math.absoluteValue
import kotlin.math.min

class PinyinCustomPhraseFragment : Fragment(), OnItemChangedListener<PinyinCustomPhrase> {

    private val viewModel: MainViewModel by activityViewModels()

    private lateinit var ui: BaseDynamicListUi<PinyinCustomPhrase>

    private val dustman = NaiveDustman<PinyinCustomPhrase>()

    private val initialItems = CustomPhraseManager.load() ?: emptyArray()

    private var keyLabel = KEY
    private var orderLabel = ORDER
    private var phraseLabel = PHRASE

    private var pendingExportFormat: CustomPhraseFormat = CustomPhraseFormat.Fcitx5

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handleImportUri(uri)
    }

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) handleExportUri(uri, pendingExportFormat)
    }

    private fun handleImportUri(uri: Uri) {
        val ctx = context ?: return
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { stream ->
                        val text = CustomPhraseCodec.decodeBytes(stream.readBytes())
                        CustomPhraseCodec.importFromText(text)
                    }
                }.getOrNull()
            }
            if (result == null || result.entries.isEmpty()) {
                Toast.makeText(
                    ctx,
                    org.fcitx.fcitx5.android.input.wp.WpL10n.t(
                        ctx,
                        "未识别到有效自定义短语（支持 Fcitx5 / 小狼毫 Rime / 讯飞格式）",
                        "No valid custom phrases found (supports Fcitx5 / Rime / iFlytek)"
                    ),
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val fmtLabel = result.detectedFormats.joinToString(" / ") {
                when (it) {
                    CustomPhraseFormat.Fcitx5 -> "Fcitx5"
                    CustomPhraseFormat.Rime -> org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "小狼毫 Rime", "Rime / Weasel")
                    CustomPhraseFormat.Iflytek -> org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "讯飞", "iFlytek")
                }
            }
            val msg = org.fcitx.fcitx5.android.input.wp.WpL10n.t(
                ctx,
                "解析到 ${result.entries.size} 条短语（识别格式：$fmtLabel" +
                    (if (result.skippedLines > 0) "，忽略 ${result.skippedLines} 行" else "") +
                    "）。请选择导入方式：",
                "Parsed ${result.entries.size} phrases (format: $fmtLabel" +
                    (if (result.skippedLines > 0) ", skipped ${result.skippedLines} lines" else "") +
                    "). Choose import mode:"
            )
            AlertDialog.Builder(ctx)
                .setTitle(org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "导入自定义短语", "Import Custom Phrases"))
                .setMessage(msg)
                .setPositiveButton(org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "合并追加", "Merge")) { _, _ ->
                    applyImportedPhrases(result.entries, replaceExisting = false)
                }
                .setNeutralButton(org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "覆盖全部", "Overwrite")) { _, _ ->
                    applyImportedPhrases(result.entries, replaceExisting = true)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun applyImportedPhrases(imported: List<PinyinCustomPhrase>, replaceExisting: Boolean) {
        val ctx = context ?: return
        val existing = if (replaceExisting) emptyList() else ui.entries.toList()
        val seen = HashSet<String>(existing.size + imported.size)
        val merged = ArrayList<PinyinCustomPhrase>(existing.size + imported.size)
        existing.forEach { e ->
            seen.add("${e.key}\u0000${e.value}")
            merged.add(e)
        }
        var addedCount = 0
        imported.forEach { e ->
            val sig = "${e.key}\u0000${e.value}"
            if (seen.add(sig)) {
                merged.add(e)
                addedCount++
            }
        }
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                CustomPhraseManager.save(merged.toTypedArray())
            }
            viewModel.fcitx.runOnReady {
                reloadPinyinCustomPhrase()
            }
            // Refresh UI list cleanly
            for (i in ui.entries.size - 1 downTo 0) {
                ui.removeItem(i)
            }
            merged.forEach { ui.addItem(item = it) }
            resetDustman()
            viewModel.toolbarButton.value =
                if (ui.entries.isNotEmpty()) ButtonMode.EDIT else ButtonMode.NONE
            Toast.makeText(
                ctx,
                if (replaceExisting) {
                    org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "已覆盖导入 ${merged.size} 条短语", "Replaced with ${merged.size} phrases")
                } else {
                    org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "已新增 $addedCount 条短语（共 ${merged.size} 条）", "Added $addedCount phrases (${merged.size} total)")
                },
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun showExportDialog() {
        val ctx = context ?: return
        if (ui.entries.isEmpty()) {
            Toast.makeText(ctx, org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "当前没有可导出的自定义短语", "No custom phrases to export"), Toast.LENGTH_SHORT).show()
            return
        }
        val formats = CustomPhraseFormat.entries.toTypedArray()
        val labels = formats.map { it.displayName }.toTypedArray()
        AlertDialog.Builder(ctx)
            .setTitle(org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "选择导出格式", "Choose Export Format"))
            .setItems(labels) { _, which ->
                pendingExportFormat = formats[which]
                exportLauncher.launch(pendingExportFormat.defaultFileName)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun handleExportUri(uri: Uri, format: CustomPhraseFormat) {
        val ctx = context ?: return
        val snapshot = ui.entries.toList()
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = CustomPhraseCodec.exportToText(snapshot, format)
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
            }
            Toast.makeText(
                ctx,
                if (ok) {
                    org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "已导出 ${snapshot.size} 条短语（${format.displayName}）", "Exported ${snapshot.size} phrases (${format.displayName})")
                } else {
                    org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "导出失败", "Export failed")
                },
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        lifecycleScope.launch {
            viewModel.fcitx.runOnReady {
                keyLabel = translate(KEY, CHINESE_ADDONS_DOMAIN)
                orderLabel = translate(ORDER, CHINESE_ADDONS_DOMAIN)
                phraseLabel = translate(PHRASE, CHINESE_ADDONS_DOMAIN)
            }
        }
        val initialEntries = initialItems.toList()
        ui = object : BaseDynamicListUi<PinyinCustomPhrase>(
            requireContext(),
            Mode.FreeAdd("", converter = { PinyinCustomPhrase("", 1, "") }),
            initialItems.toList(),
            enableOrder = true,
            initCheckBox = { entry ->
                isChecked = entry.enabled
                setOnCheckedChangeListener { _, checked ->
                    ui.updateItem(ui.indexItem(entry), entry.copyEnabled(checked))
                }
            }
        ) {
            override fun showEntry(x: PinyinCustomPhrase): String {
                val s = x.serialize()
                val firstLF = s.indexOf('\n')
                val endIndex = min(if (firstLF > 0) firstLF else s.length, 20)
                return if (endIndex == s.length) {
                    s
                } else {
                    s.take(endIndex) + "…"
                }
            }

            override fun showEditDialog(
                title: String,
                entry: PinyinCustomPhrase?,
                block: (PinyinCustomPhrase) -> Unit
            ) {
                val (keyLayout, keyField) = materialTextInput {
                    hint = keyLabel
                }
                keyField.apply {
                    isSingleLine = true
                    filters = arrayOf(
                        InputFilter { source, _, _, _, _, _ ->
                            source.filter { it.code in 'A'.code..'Z'.code || it.code in 'a'.code..'z'.code }
                        }
                    )
                    imeOptions = EditorInfo.IME_ACTION_NEXT
                    inputType =
                        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                }
                val (orderLayout, orderField) = materialTextInput {
                    hint = orderLabel
                }
                orderField.apply {
                    isSingleLine = true
                    inputType =
                        InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_NORMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
                    imeOptions = EditorInfo.IME_ACTION_NEXT
                }
                val (phraseLayout, phraseField) = materialTextInput {
                    hint = phraseLabel
                }
                phraseField.apply {
                    isSingleLine = false
                    maxLines = 8
                }
                entry?.apply {
                    keyField.setText(key)
                    orderField.setText(order.absoluteValue.toString(10))
                    phraseField.setText(value)
                }
                val layout = verticalLayout {
                    setPaddingDp(20, 10, 20, 0)
                    add(keyLayout, lParams(matchParent))
                    add(orderLayout, lParams(matchParent))
                    add(phraseLayout, lParams(matchParent))
                }
                AlertDialog.Builder(context)
                    .setTitle(title)
                    .setView(layout)
                    .setPositiveButton(android.R.string.ok, null)
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                    .onPositiveButtonClick onClick@{
                        val key = keyField.str
                        if (key.isBlank()) {
                            keyField.error = getString(R.string._cannot_be_empty, keyLabel)
                            keyField.requestFocus()
                            return@onClick false
                        } else {
                            keyField.error = null
                        }
                        val order = orderField.str.toIntOrNull() ?: 1
                        val phrase = phraseField.str
                        if (phrase.isEmpty()) {
                            phraseField.error = getString(R.string._cannot_be_empty, phraseLabel)
                            phraseField.requestFocus()
                            return@onClick false
                        } else {
                            phraseField.error = null
                        }
                        block(PinyinCustomPhrase(key, order, phrase))
                        return@onClick true
                    }
                    .setCanceledOnTouchOutside(false)
            }
        }
        ui.addOnItemChangedListener(this)
        ui.addTouchCallback()
        resetDustman()
        ui.setViewModel(viewModel)

        val ctx = requireContext()
        val accent = WpMetroStyle.currentAccent()
        val d = resources.displayMetrics.density
        val padH = (16 * d).toInt()
        val padV = (10 * d).toInt()
        val gap = (10 * d).toInt()

        val actionBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.BLACK)
            setPadding(padH, padV, padH, padV)
            addView(
                WpMetroViews.button(
                    ctx,
                    org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "导入 (原生/小狼毫/讯飞)", "Import (Fcitx5/Rime/iFlytek)"),
                    filled = true,
                    accent = accent
                ) {
                    importLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = gap
                }
            )
            addView(
                WpMetroViews.button(
                    ctx,
                    org.fcitx.fcitx5.android.input.wp.WpL10n.t(ctx, "导出短语", "Export"),
                    filled = false,
                    accent = accent
                ) {
                    showExportDialog()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
        }

        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(actionBar, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            addView(ui.root, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ))
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.toolbarButton.value =
            if (ui.entries.isNotEmpty()) ButtonMode.EDIT else ButtonMode.NONE
        requireActivity().addMenuProvider(
            EditDeleteMenuProvider(
                buttonMode = viewModel.toolbarButton,
                editButtonAction = { ui.enterMultiSelect(requireActivity().onBackPressedDispatcher) },
                deleteButtonAction = { ui.deleteSelected(); ui.exitMultiSelect() },
                menuHost = requireActivity(),
                lifecycleOwner = viewLifecycleOwner,
            ),
            viewLifecycleOwner,
            Lifecycle.State.STARTED
        )
    }

    override fun onItemAdded(idx: Int, item: PinyinCustomPhrase) {
        dustman.addOrUpdate(item.serialize(), item)
    }

    override fun onItemRemoved(idx: Int, item: PinyinCustomPhrase) {
        dustman.remove(item.serialize())
    }

    override fun onItemRemovedBatch(indexed: List<Pair<Int, PinyinCustomPhrase>>) {
        batchRemove(indexed)
    }

    override fun onItemUpdated(idx: Int, old: PinyinCustomPhrase, new: PinyinCustomPhrase) {
        dustman.remove(old.serialize())
        dustman.addOrUpdate(new.serialize(), new)
    }

    private fun saveConfig() {
        if (!dustman.dirty) return
        resetDustman()
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                CustomPhraseManager.save(ui.entries.toTypedArray())
            }
            viewModel.fcitx.runOnReady {
                reloadPinyinCustomPhrase()
            }
        }
    }

    private fun resetDustman() {
        dustman.reset(ui.entries.associateBy { it.serialize() })
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            val title = viewModel.fcitx.runOnReady {
                translate(MANAGE_CUSTOM_PHRASE, CHINESE_ADDONS_DOMAIN)
            }
            viewModel.setToolbarTitle(title)
        }
    }

    override fun onStop() {
        saveConfig()
        ui.exitMultiSelect()
        super.onStop()
    }

    override fun onDestroy() {
        ui.removeItemChangedListener()
        super.onDestroy()
    }

    companion object {
        const val CHINESE_ADDONS_DOMAIN = "fcitx5-chinese-addons"
        const val KEY = "Key"
        const val ORDER = "Order"
        const val PHRASE = "Phrase"
        const val MANAGE_CUSTOM_PHRASE = "Manage Custom Phrase"
    }

}
