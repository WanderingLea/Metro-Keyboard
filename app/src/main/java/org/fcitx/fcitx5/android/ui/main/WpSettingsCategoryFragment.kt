/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Unified AMOLED pure-black Metro category detail pages that merge custom Metro Keyboard
 * controls directly with upstream fcitx5-android engine settings under 6 clean top-level hubs.
 */
package org.fcitx.fcitx5.android.ui.main

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.RawConfig
import org.fcitx.fcitx5.android.data.pinyin.UserHabitExporter
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceEnum
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.candidates.expanded.ExpandedCandidateStyle
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateMode
import org.fcitx.fcitx5.android.input.keyboard.LangSwitchBehavior
import org.fcitx.fcitx5.android.input.keyboard.SpaceLongPressBehavior
import org.fcitx.fcitx5.android.input.keyboard.SwipeSymbolDirection
import org.fcitx.fcitx5.android.input.wp.JoystickTuningActivity
import org.fcitx.fcitx5.android.input.wp.TouchCalibrationActivity
import org.fcitx.fcitx5.android.input.wp.TouchCalibrationManager
import org.fcitx.fcitx5.android.input.wp.WpCustomPickerActivity
import org.fcitx.fcitx5.android.input.wp.WpFontSettingsActivity
import org.fcitx.fcitx5.android.input.wp.WpJoystickSettingsActivity
import org.fcitx.fcitx5.android.input.wp.WpL10n
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroStyle
import org.fcitx.fcitx5.android.input.wp.WpMetroViews
import org.fcitx.fcitx5.android.input.wp.WpOnlineDictActivity
import org.fcitx.fcitx5.android.input.wp.WpSoundHapticActivity
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.utils.lazyRoute
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import kotlin.math.roundToInt

class WpSettingsCategoryFragment : Fragment() {

    private val route: SettingsRoute.Category by lazyRoute()
    private val viewModel: MainViewModel by activityViewModels()
    private var rootContainer: LinearLayout? = null
    private var langPanelHost: LinearLayout? = null
    private var editingLandscapeDims = false
    private var selectedInputLangTab = 0 // 0 = Chinese (Pinyin), 1 = English (androidkeyboard)
    private var pinyinCfg: RawConfig? = null
    private var englishCfg: RawConfig? = null
    private var imConfigsLoaded = false
    private var pendingExportFormat: UserHabitExporter.ExportFormat = UserHabitExporter.ExportFormat.UNIVERSAL_TSV

    private val exportHabitLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val ctx = context ?: return@registerForActivityResult
        val format = pendingExportFormat
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val os = ctx.contentResolver.openOutputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Cannot open output stream"))
                os.use { UserHabitExporter.exportToStream(format, it) }
            }
            if (!isAdded) return@launch
            result.onSuccess { summary ->
                val msg = WpL10n.t(
                    ctx,
                    "导出成功：共 ${summary.totalExported} 条（自造词 ${summary.userDictCount}，高频习惯 ${summary.historyWordCount}）",
                    "Exported ${summary.totalExported} entries (${summary.userDictCount} user words, ${summary.historyWordCount} history words)"
                )
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                val msg = WpL10n.t(
                    ctx,
                    "导出失败：${err.localizedMessage ?: err.javaClass.simpleName}",
                    "Export failed: ${err.localizedMessage ?: err.javaClass.simpleName}"
                )
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val scroll = ScrollView(ctx).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        rootContainer = box
        scroll.addView(box)

        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        renderCategory(box)
        loadInputMethodConfigsIfNeeded()
        return scroll
    }

    override fun onResume() {
        super.onResume()
        rootContainer?.let { renderCategory(it) }
        loadInputMethodConfigsIfNeeded()
    }

    private fun loadInputMethodConfigsIfNeeded() {
        if (route.id != CATEGORY_INPUT) return
        viewLifecycleOwner.lifecycleScope.launch {
            val (py, en) = runCatching {
                viewModel.fcitx.runOnReady {
                    val pyCfg = runCatching { getImConfig("pinyin").findByName("cfg") }.getOrNull()
                    val enCfg = runCatching { getImConfig("keyboard-us").findByName("cfg") }.getOrNull()
                    pyCfg to enCfg
                }
            }.getOrDefault(null to null)
            if (!isAdded) return@launch
            pinyinCfg = py
            englishCfg = en
            imConfigsLoaded = true
            langPanelHost?.let { renderInputLanguagePanel(it) }
        }
    }

    private fun savePinyinCfg() {
        val cfg = pinyinCfg ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { viewModel.fcitx.runOnReady { setImConfig("pinyin", cfg) } }
        }
    }

    private fun saveEnglishCfg() {
        val cfg = englishCfg ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { viewModel.fcitx.runOnReady { setImConfig("keyboard-us", cfg) } }
        }
    }

    private fun cfgBool(cfg: RawConfig?, key: String, def: Boolean): Boolean =
        cfg?.findByName(key)?.value?.equals("True", ignoreCase = true) ?: def

    private fun setCfgBool(cfg: RawConfig?, key: String, value: Boolean) {
        cfg?.getOrCreate(key)?.value = if (value) "True" else "False"
    }

    private fun cfgInt(cfg: RawConfig?, key: String, def: Int): Int =
        cfg?.findByName(key)?.value?.toIntOrNull() ?: def

    private fun setCfgInt(cfg: RawConfig?, key: String, value: Int) {
        cfg?.getOrCreate(key)?.value = value.toString()
    }

    private fun cfgFuzzyBool(cfg: RawConfig?, key: String, def: Boolean): Boolean =
        cfg?.findByName("Fuzzy")?.findByName(key)?.value?.equals("True", ignoreCase = true) ?: def

    private fun setCfgFuzzyBool(cfg: RawConfig?, key: String, value: Boolean) {
        cfg?.getOrCreate("Fuzzy")?.getOrCreate(key)?.value = if (value) "True" else "False"
    }

    private fun cfgFuzzyStr(cfg: RawConfig?, key: String, def: String): String =
        cfg?.findByName("Fuzzy")?.findByName(key)?.value ?: def

    private fun setCfgFuzzyStr(cfg: RawConfig?, key: String, value: String) {
        cfg?.getOrCreate("Fuzzy")?.getOrCreate(key)?.value = value
    }

    private fun buildActionRow(
        ctx: android.content.Context,
        title: String,
        summary: String?,
        accent: Int,
        onClick: () -> Unit
    ): View {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(12))
            background = WpMetroViews.pressHighlight(accent)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        row.addView(TextView(ctx).apply {
            text = title
            textSize = 16f
            typeface = WpMetroFonts.regular(ctx)
            setTextColor(Color.WHITE)
        })
        if (!summary.isNullOrBlank()) {
            row.addView(TextView(ctx).apply {
                text = summary
                textSize = 13f
                typeface = WpMetroFonts.regular(ctx)
                setTextColor(accent)
                setPadding(0, dp(3), 0, 0)
            })
        }
        return row
    }

    private data class FuzzyOption(val key: String, val zh: String, val en: String, val defaultVal: Boolean)

    private val fuzzyOptions = listOf(
        FuzzyOption("VE_UE", "ue → ve（约/略等）", "ue → ve", true),
        FuzzyOption("NG_GN", "常见拼写纠错（ng / gn）", "Common typo (ng / gn)", true),
        FuzzyOption("Inner", "内部分词（xian → xi'an）", "Inner segment (xian → xi'an)", true),
        FuzzyOption("InnerShort", "短拼内部分词（qie → qi'e）", "Short inner segment (qie → qi'e)", true),
        FuzzyOption("PartialFinal", "部分韵母匹配（e → en/eng/ei）", "Partial finals (e → en/eng/ei)", true),
        FuzzyOption("C_CH", "c ↔ ch（平翘舌）", "c ↔ ch", false),
        FuzzyOption("S_SH", "s ↔ sh（平翘舌）", "s ↔ sh", false),
        FuzzyOption("Z_ZH", "z ↔ zh（平翘舌）", "z ↔ zh", false),
        FuzzyOption("F_H", "f ↔ h", "f ↔ h", false),
        FuzzyOption("L_N", "l ↔ n", "l ↔ n", false),
        FuzzyOption("L_R", "l ↔ r", "l ↔ r", false),
        FuzzyOption("AN_ANG", "an ↔ ang（前后鼻音）", "an ↔ ang", false),
        FuzzyOption("EN_ENG", "en ↔ eng（前后鼻音）", "en ↔ eng", false),
        FuzzyOption("IN_ING", "in ↔ ing（前后鼻音）", "in ↔ ing", false),
        FuzzyOption("IAN_IANG", "ian ↔ iang", "ian ↔ iang", false),
        FuzzyOption("UAN_UANG", "uan ↔ uang", "uan ↔ uang", false),
        FuzzyOption("V_U", "u ↔ v", "u ↔ v", false),
        FuzzyOption("U_OU", "u ↔ ou", "u ↔ ou", false)
    )

    private fun showFuzzyPinyinDialog(ctx: android.content.Context, host: LinearLayout) {
        val cfg = pinyinCfg ?: return
        val labels = fuzzyOptions.map { WpL10n.t(ctx, it.zh, it.en) }.toTypedArray()
        val checked = BooleanArray(fuzzyOptions.size) { idx ->
            val opt = fuzzyOptions[idx]
            cfgFuzzyBool(cfg, opt.key, opt.defaultVal)
        }
        AlertDialog.Builder(ctx)
            .setTitle(WpL10n.t(ctx, "模糊音与拼写容错", "Fuzzy Pinyin"))
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                fuzzyOptions.forEachIndexed { idx, opt ->
                    setCfgFuzzyBool(cfg, opt.key, checked[idx])
                }
                savePinyinCfg()
                renderInputLanguagePanel(host)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun renderInputLanguagePanel(host: LinearLayout) {
        val ctx = context ?: return
        val accent = WpMetroStyle.currentAccent()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()
        fun tr(zh: String, en: String) = WpL10n.t(ctx, zh, en)
        val kbd = AppPrefs.getInstance().keyboard

        host.removeAllViews()

        // Crisp 2-tab WP Metro switcher: 中文 | 英文
        val tabRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(10))
        }
        listOf(0 to tr("中文（拼音）", "Chinese (Pinyin)"), 1 to tr("英文", "English"))
            .forEachIndexed { idx, (tabId, label) ->
                val active = selectedInputLangTab == tabId
                val chip = TextView(ctx).apply {
                    text = label
                    textSize = 13.5f
                    gravity = Gravity.CENTER
                    typeface = if (active) WpMetroFonts.semibold(ctx) else WpMetroFonts.regular(ctx)
                    setTextColor(if (active) Color.WHITE else 0xFFA0A0A0.toInt())
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 0f
                        setColor(if (active) accent else 0xFF141414.toInt())
                        setStroke(dp(1), if (active) accent else 0xFF333333.toInt())
                    }
                    setOnClickListener {
                        if (selectedInputLangTab != tabId) {
                            selectedInputLangTab = tabId
                            renderInputLanguagePanel(host)
                        }
                    }
                }
                tabRow.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx == 0) marginEnd = dp(8)
                })
            }
        host.addView(tabRow)

        if (selectedInputLangTab == 0) {
            // === Chinese (Pinyin) Tab ===
            val py = pinyinCfg
            if (py != null) {
                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("显示英文候选", "Show English candidates"),
                    null,
                    cfgBool(py, "SpellEnabled", true),
                    accent
                ) { setCfgBool(py, "SpellEnabled", it); savePinyinCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("显示符号与表情候选", "Show symbol & emoji candidates"),
                    null,
                    cfgBool(py, "SymbolsEnabled", true),
                    accent
                ) { setCfgBool(py, "SymbolsEnabled", it); savePinyinCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("显示拆字候选", "Show Chaizi candidates"),
                    null,
                    cfgBool(py, "ChaiziEnabled", true),
                    accent
                ) { setCfgBool(py, "ChaiziEnabled", it); savePinyinCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("显示笔画候选", "Show stroke candidates"),
                    null,
                    cfgBool(py, "StrokeCandidateEnabled", true),
                    accent
                ) { setCfgBool(py, "StrokeCandidateEnabled", it); savePinyinCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("启用生僻字 (CJK 扩展 B)", "Enable rare CJK Extension B characters"),
                    null,
                    cfgBool(py, "ExtBEnabled", false),
                    accent
                ) { setCfgBool(py, "ExtBEnabled", it); savePinyinCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("启用联想预测", "Enable next-word prediction"),
                    null,
                    cfgBool(py, "Prediction", true),
                    accent
                ) { setCfgBool(py, "Prediction", it); savePinyinCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("保留上下文用于联想", "Keep context for prediction"),
                    null,
                    cfgBool(py, "KeepCurrentContext", true),
                    accent
                ) { setCfgBool(py, "KeepCurrentContext", it); savePinyinCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("词频自学习", "Learn typing frequency"),
                    null,
                    cfgBool(py, "Learning", true),
                    accent
                ) { setCfgBool(py, "Learning", it); savePinyinCfg() }.first)

                val cloudOn = cfgBool(py, "CloudPinyinEnabled", false)
                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("启用云拼音", "Enable Cloud Pinyin"),
                    null,
                    cloudOn,
                    accent
                ) {
                    setCfgBool(py, "CloudPinyinEnabled", it)
                    savePinyinCfg()
                    renderInputLanguagePanel(host)
                }.first)

                if (cloudOn) {
                    host.addView(buildActionRow(
                        ctx,
                        tr("云拼音服务配置", "Cloud Pinyin Backend"),
                        tr("选择云拼音后端与候选位置", "Configure Cloud Pinyin provider & candidate slot"),
                        accent
                    ) { navigateWithAnim(SettingsRoute.AddonConfig(tr("云拼音", "Cloud Pinyin"), "cloudpinyin")) })
                }

                val qwertyCorrectionOn = cfgFuzzyStr(py, "Correction", "Qwerty").equals("Qwerty", ignoreCase = true)
                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("键盘邻键纠错", "QWERTY adjacent-key correction"),
                    null,
                    qwertyCorrectionOn,
                    accent
                ) {
                    setCfgFuzzyStr(py, "Correction", if (it) "Qwerty" else "None")
                    savePinyinCfg()
                }.first)

                val enabledFuzzyCount = fuzzyOptions.count { opt -> cfgFuzzyBool(py, opt.key, opt.defaultVal) }
                host.addView(buildActionRow(
                    ctx,
                    tr("模糊音与拼写容错", "Fuzzy Pinyin"),
                    tr("已开启 $enabledFuzzyCount / ${fuzzyOptions.size} 项", "$enabledFuzzyCount / ${fuzzyOptions.size} enabled"),
                    accent
                ) { showFuzzyPinyinDialog(ctx, host) })

                host.addView(buildActionRow(
                    ctx,
                    tr("简繁转换", "Simplified / Traditional Conversion"),
                    tr("切换简繁输出引擎与规则", "Configure OpenCC / Simplified-Traditional output"),
                    accent
                ) { navigateWithAnim(SettingsRoute.AddonConfig(tr("简繁转换", "Simplified / Traditional"), "chttrans")) })

                host.addView(buildActionRow(
                    ctx,
                    tr("中文标点映射", "Chinese Punctuation Mapping"),
                    tr("自定义半角按键对应的中文全角标点", "Customize full-width punctuation mapping"),
                    accent
                ) { navigateWithAnim(SettingsRoute.Punctuation(tr("中文标点映射", "Chinese Punctuation"), "zh_CN")) })
            } else if (!imConfigsLoaded) {
                host.addView(TextView(ctx).apply {
                    text = tr("正在读取拼音引擎配置…", "Loading Pinyin engine configuration...")
                    textSize = 13f
                    typeface = WpMetroFonts.regular(ctx)
                    setTextColor(0xFF888888.toInt())
                    setPadding(0, dp(8), 0, dp(12))
                })
            }

            // Offline Chinese handwriting (default OFF)
            val hwEnabled = kbd.wpKeyboardHandwriting.getValue()
            host.addView(WpMetroViews.toggleRow(
                ctx,
                tr("拼音键盘直接手写", "Direct Chinese handwriting on Pinyin keyboard"),
                tr("实验性功能，中文模式下在字母区直接书写汉字", "Experimental: draw Chinese characters over the letter keys"),
                hwEnabled,
                accent
            ) {
                kbd.wpKeyboardHandwriting.setValue(it)
                renderInputLanguagePanel(host)
            }.first)

            if (hwEnabled) {
                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("手写停顿自动上屏首位候选", "Auto-commit top handwritten character"),
                    tr("上屏后 3 秒内可点选候选替换", "Tap another candidate within 3s to replace"),
                    kbd.wpHandwritingAutoCommit.getValue(),
                    accent
                ) { kbd.wpHandwritingAutoCommit.setValue(it) }.first)

                host.addView(WpMetroViews.sliderRow(
                    ctx,
                    tr("手写识别停顿时长", "Handwriting pause timeout"),
                    400,
                    1200,
                    kbd.wpHandwritingPauseMs.getValue(),
                    " ms",
                    accent,
                    onLiveChange = {},
                    onCommit = { kbd.wpHandwritingPauseMs.setValue(it) }
                ).first)
            }
        } else {
            // === English (androidkeyboard) Tab ===
            host.addView(WpMetroViews.toggleRow(
                ctx,
                tr("英文句首自动大写", "Auto-capitalization"),
                null,
                kbd.wpEnglishAutoCap.getValue(),
                accent
            ) { kbd.wpEnglishAutoCap.setValue(it) }.first)

            host.addView(WpMetroViews.toggleRow(
                ctx,
                tr("英文双击空格输入句号", "Double-space period"),
                null,
                kbd.wpDoubleSpacePeriod.getValue(),
                accent
            ) { kbd.wpDoubleSpacePeriod.setValue(it) }.first)

            val en = englishCfg
            if (en != null) {
                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("启用英文单词联想", "Enable word hints"),
                    null,
                    cfgBool(en, "EnableWordHint", true),
                    accent
                ) { setCfgBool(en, "EnableWordHint", it); saveEnglishCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("选词后自动插入空格", "Insert space after selecting a word"),
                    null,
                    cfgBool(en, "InsertSpace", true),
                    accent
                ) { setCfgBool(en, "InsertSpace", it); saveEnglishCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("按输入框属性自动关闭联想", "Disable word hints for passwords / URLs"),
                    null,
                    cfgBool(en, "EditorControlledWordHint", true),
                    accent
                ) { setCfgBool(en, "EditorControlledWordHint", it); saveEnglishCfg() }.first)

                host.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("外接实体键盘启用单词联想", "Enable word hints on physical keyboard"),
                    null,
                    cfgBool(en, "WordHintOnPhysicalKeyboard", false),
                    accent
                ) { setCfgBool(en, "WordHintOnPhysicalKeyboard", it); saveEnglishCfg() }.first)

                host.addView(WpMetroViews.sliderRow(
                    ctx,
                    tr("英文联想候选每页数量", "Word hint page size"),
                    3,
                    10,
                    cfgInt(en, "PageSize", 5).coerceIn(3, 10),
                    "",
                    accent,
                    onLiveChange = {},
                    onCommit = { setCfgInt(en, "PageSize", it); saveEnglishCfg() }
                ).first)
            } else if (!imConfigsLoaded) {
                host.addView(TextView(ctx).apply {
                    text = tr("正在读取英文引擎配置…", "Loading English engine configuration...")
                    textSize = 13f
                    typeface = WpMetroFonts.regular(ctx)
                    setTextColor(0xFF888888.toInt())
                    setPadding(0, dp(8), 0, dp(12))
                })
            }
        }
    }

    private fun showExportHabitDialog() {
        val ctx = requireContext()
        fun tr(zh: String, en: String) = WpL10n.t(ctx, zh, en)
        val labels = arrayOf(
            tr("通用词频表 (.tsv) — 含自造词 + 高频习惯，便于迁移其他输入法", "Universal TSV (.tsv) — Learned words + typing frequency"),
            tr("Rime / 小狼毫词库 (.dict.yaml) — 可直接导入 Rime / 雾凇拼音", "Rime / Weasel (.dict.yaml) — Ready for Rime"),
            tr("Fcitx5 / libime 文本词库 (.txt) — 可直接回导 Fcitx5 桌面/手机端", "Fcitx5 / libime text (.txt) — Re-import into Fcitx5")
        )
        val formats = arrayOf(
            UserHabitExporter.ExportFormat.UNIVERSAL_TSV,
            UserHabitExporter.ExportFormat.RIME_YAML,
            UserHabitExporter.ExportFormat.LIBIME_TXT
        )
        AlertDialog.Builder(ctx)
            .setTitle(tr("选择导出格式（自造词与高频习惯）", "Export Format (Learned Words & Habits)"))
            .setItems(labels) { _, which ->
                pendingExportFormat = formats[which]
                exportHabitLauncher.launch(pendingExportFormat.defaultFileName)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun <T> buildEnumChoiceRow(
        ctx: android.content.Context,
        title: String,
        current: T,
        entries: List<T>,
        accent: Int,
        onSelect: (T) -> Unit
    ): View where T : Enum<T>, T : ManagedPreferenceEnum {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(12))
            background = WpMetroViews.pressHighlight(accent)
            isClickable = true
            isFocusable = true
        }
        val titleTv = TextView(ctx).apply {
            text = title
            textSize = 16f
            typeface = WpMetroFonts.regular(ctx)
            setTextColor(Color.WHITE)
        }
        val valTv = TextView(ctx).apply {
            text = ctx.getString(current.stringRes)
            textSize = 13f
            typeface = WpMetroFonts.regular(ctx)
            setTextColor(accent)
            setPadding(0, dp(3), 0, 0)
        }
        row.addView(titleTv)
        row.addView(valTv)
        row.setOnClickListener {
            val labels = entries.map { ctx.getString(it.stringRes) }.toTypedArray()
            val curIdx = entries.indexOf(current).coerceAtLeast(0)
            AlertDialog.Builder(ctx)
                .setTitle(title)
                .setSingleChoiceItems(labels, curIdx) { dialog, which ->
                    val chosen = entries[which]
                    onSelect(chosen)
                    valTv.text = ctx.getString(chosen.stringRes)
                    dialog.dismiss()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        return row
    }

    private fun renderCategory(root: LinearLayout) {
        val ctx = context ?: return
        val accent = WpMetroStyle.currentAccent()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()
        fun tr(zh: String, en: String) = WpL10n.t(ctx, zh, en)

        val prefs = AppPrefs.getInstance()
        val kbd = prefs.keyboard

        root.removeAllViews()
        val pageTitle = when (route.id) {
            CATEGORY_APPEARANCE -> tr("外观与排版", "Appearance & Layout")
            CATEGORY_INPUT -> tr("输入与手势", "Input & Gestures")
            CATEGORY_CURSOR -> tr("光标与小红点", "Cursor & Stick")
            CATEGORY_PINYIN -> tr("拼音与词库", "Pinyin & Dicts")
            CATEGORY_PHRASE_EMOJI -> tr("短语与表情", "Phrases & Emoji")
            else -> tr("Fcitx5 设置", "Fcitx5 Settings")
        }
        root.addView(WpMetroViews.pageHeader(ctx, "METRO KEYBOARD", pageTitle, accent) {
            findNavController().navigateUp()
        })

        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(36))
        }

        when (route.id) {
            CATEGORY_APPEARANCE -> {
                body.addView(WpMetroViews.sectionHeader(ctx, tr("主题与字体", "Theme & Font"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_theme_24,
                    tr("主题", "Theme"),
                    tr(
                        "当前强调色：${ctx.getString(ThemeManager.prefs.wpAccent.getValue().stringRes)} · 切换 W10M 深/浅色与背景",
                        "Current accent: ${ctx.getString(ThemeManager.prefs.wpAccent.getValue().stringRes)} · Switch dark/light & backgrounds"
                    ),
                    accent
                ) { navigateWithAnim(SettingsRoute.Theme) })

                val fontSummary = if (kbd.wpCustomFontEnabled.getValue() && WpMetroFonts.hasCustomFont(ctx)) {
                    tr(
                        "当前：自定义字体 (${prefs.internal.wpCustomFontName.getValue()})",
                        "Current: Custom font (${prefs.internal.wpCustomFontName.getValue()})"
                    )
                } else {
                    tr(
                        "当前：开源字体 Selawik · 支持导入本地 .ttf / .otf",
                        "Current: Open-source Selawik · Supports local .ttf / .otf import"
                    )
                }
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_font_24,
                    tr("字体", "Font"),
                    fontSummary,
                    accent
                ) { startActivity(Intent(ctx, WpFontSettingsActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("键盘外观", "Keyboard Appearance"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("去除键盘底部空白垫高", "Remove bottom gesture-bar chin"),
                    tr("消除 Android 15/16 手势栏底部留白", "Removes extra bottom gesture padding on Android 15/16"),
                    kbd.wpRemoveBottomInset.getValue(),
                    accent
                ) { kbd.wpRemoveBottomInset.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("回车键强调色高亮", "Highlight Return key with accent"),
                    null,
                    kbd.wpHighlightEnterKey.getValue(),
                    accent
                ) { kbd.wpHighlightEnterKey.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.key_release_fade),
                    tr("松开时，主键盘和表情面板的按键高亮逐渐消失",
                        "Fade highlights on the keyboard and emoji panel when you lift your finger"),
                    kbd.keyReleaseFade.getValue(),
                    accent
                ) { kbd.keyReleaseFade.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.popup_on_key_press),
                    null,
                    kbd.popupOnKeyPress.getValue(),
                    accent
                ) { kbd.popupOnKeyPress.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.keep_keyboard_letters_uppercase),
                    null,
                    kbd.keepLettersUppercase.getValue(),
                    accent
                ) { kbd.keepLettersUppercase.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.expand_toolbar_by_default),
                    null,
                    kbd.expandToolbarByDefault.getValue(),
                    accent
                ) { kbd.expandToolbarByDefault.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.toolbar_num_row_on_password),
                    null,
                    kbd.toolbarNumRowOnPassword.getValue(),
                    accent
                ) { kbd.toolbarNumRowOnPassword.setValue(it) }.first)

                // === Dimensions & Margins (unified Portrait / Landscape switcher + Metro sliders) ===
                body.addView(WpMetroViews.sectionHeader(ctx, tr("尺寸与边距", "Dimensions & Margins"), accent, topMarginDp = 22))
                val orientRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(2), 0, dp(10))
                }
                listOf(false to ctx.getString(R.string.portrait), true to ctx.getString(R.string.landscape))
                    .forEachIndexed { idx, (isLand, label) ->
                        val active = editingLandscapeDims == isLand
                        val chip = TextView(ctx).apply {
                            text = label
                            textSize = 13f
                            gravity = Gravity.CENTER
                            typeface = if (active) WpMetroFonts.semibold(ctx) else WpMetroFonts.regular(ctx)
                            setTextColor(if (active) Color.WHITE else 0xFFA0A0A0.toInt())
                            setPadding(dp(12), dp(7), dp(12), dp(7))
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 0f
                                setColor(if (active) accent else 0xFF141414.toInt())
                                setStroke(dp(1), if (active) accent else 0xFF333333.toInt())
                            }
                            setOnClickListener {
                                if (editingLandscapeDims != isLand) {
                                    editingLandscapeDims = isLand
                                    renderCategory(root)
                                }
                            }
                        }
                        orientRow.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx == 0) marginEnd = dp(8)
                        })
                    }
                body.addView(orientRow)

                val heightPref = if (editingLandscapeDims) kbd.keyboardHeightPercentLandscape else kbd.keyboardHeightPercent
                val sidePref = if (editingLandscapeDims) kbd.keyboardSidePaddingLandscape else kbd.keyboardSidePadding
                val bottomPref = if (editingLandscapeDims) kbd.keyboardBottomPaddingLandscape else kbd.keyboardBottomPadding
                val spanPref = if (editingLandscapeDims) kbd.expandedCandidateGridSpanCountLandscape else kbd.expandedCandidateGridSpanCount

                body.addView(WpMetroViews.sliderRow(
                    ctx,
                    ctx.getString(R.string.keyboard_height),
                    10,
                    90,
                    heightPref.getValue(),
                    "%",
                    accent,
                    onLiveChange = {},
                    onCommit = { heightPref.setValue(it) }
                ).first)

                body.addView(WpMetroViews.sliderRow(
                    ctx,
                    ctx.getString(R.string.keyboard_side_padding),
                    0,
                    300,
                    sidePref.getValue(),
                    " dp",
                    accent,
                    onLiveChange = {},
                    onCommit = { sidePref.setValue(it) }
                ).first)

                body.addView(WpMetroViews.sliderRow(
                    ctx,
                    ctx.getString(R.string.keyboard_bottom_padding),
                    0,
                    100,
                    bottomPref.getValue(),
                    " dp",
                    accent,
                    onLiveChange = {},
                    onCommit = { bottomPref.setValue(it) }
                ).first)

                val oneHandedLabels = arrayOf(
                    tr("关闭（全宽）", "Off (Full width)"),
                    tr("靠左单手", "Left-handed"),
                    tr("靠右单手", "Right-handed")
                )
                val curOneHanded = prefs.internal.wpOneHandedMode.getValue().coerceIn(0, 2)
                body.addView(buildActionRow(
                    ctx,
                    tr("单手键盘模式", "One-handed keyboard mode"),
                    oneHandedLabels[curOneHanded],
                    accent
                ) {
                    AlertDialog.Builder(ctx)
                        .setTitle(tr("单手键盘模式", "One-handed keyboard mode"))
                        .setSingleChoiceItems(oneHandedLabels, curOneHanded) { dialog, which ->
                            prefs.internal.wpOneHandedMode.setValue(which)
                            dialog.dismiss()
                            renderCategory(root)
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("候选栏与字号", "Candidates & Font Size"), accent, topMarginDp = 22))
                body.addView(buildEnumChoiceRow(
                    ctx,
                    ctx.getString(R.string.horizontal_candidate_style),
                    kbd.horizontalCandidateStyle.getValue(),
                    HorizontalCandidateMode.entries,
                    accent
                ) { kbd.horizontalCandidateStyle.setValue(it) })

                body.addView(buildEnumChoiceRow(
                    ctx,
                    ctx.getString(R.string.expanded_candidate_style),
                    kbd.expandedCandidateStyle.getValue(),
                    ExpandedCandidateStyle.entries,
                    accent
                ) { kbd.expandedCandidateStyle.setValue(it) })

                body.addView(WpMetroViews.sliderRow(
                    ctx,
                    ctx.getString(R.string.expanded_candidate_grid_span_count),
                    4,
                    12,
                    spanPref.getValue(),
                    "",
                    accent,
                    onLiveChange = {},
                    onCommit = { spanPref.setValue(it) }
                ).first)

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_candidates_24,
                    tr("候选词窗口与字号", "Candidate Window & Font Size"),
                    tr(
                        "当前字号 ${prefs.candidates.fontSize.getValue()}sp · 悬浮候选样式与内边距",
                        "Current size ${prefs.candidates.fontSize.getValue()}sp · Floating candidates & padding"
                    ),
                    accent
                ) { navigateWithAnim(SettingsRoute.CandidatesWindow) })
            }

            CATEGORY_INPUT -> {
                val soundName = ctx.getString(kbd.wpSoundProfile.getValue().stringRes)
                body.addView(WpMetroViews.sectionHeader(ctx, tr("声音、振动与校准", "Sound, Haptics & Calibration"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_sound_24,
                    tr("声音与触感", "Sound & Haptics"),
                    tr(
                        "当前：$soundName · 实时试听、导入 .zip 音效包与按键/长按/摇杆振动",
                        "Current: $soundName · Live preview, .zip pack import & haptics"
                    ),
                    accent
                ) { startActivity(Intent(ctx, WpSoundHapticActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_calibrate_24,
                    tr("输入自适应", "Typing Adaptation"),
                    TouchCalibrationManager.statusSummary(ctx),
                    accent
                ) { startActivity(Intent(ctx, TouchCalibrationActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_clipboard_24,
                    tr("剪贴板历史", "Clipboard History"),
                    tr("历史条数上限、自动建议与敏感内容保护", "History limit, quick suggestions & sensitive content masking"),
                    accent
                ) { navigateWithAnim(SettingsRoute.Clipboard) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("中英文输入设置", "Chinese & English Input"), accent, topMarginDp = 22))
                val langHost = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                }
                langPanelHost = langHost
                renderInputLanguagePanel(langHost)
                body.addView(langHost)

                body.addView(WpMetroViews.sectionHeader(ctx, tr("通用按键与手势", "General Keys & Gestures"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("手指落点自动矫正", "Smart finger-landing auto correction"),
                    tr("日常打字自动纠偏，不移动键位", "Adapts to your thumb offset without shifting keys"),
                    kbd.wpTouchCalibration.getValue(),
                    accent
                ) { kbd.wpTouchCalibration.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.expand_keypress_area),
                    null,
                    kbd.expandKeypressArea.getValue(),
                    accent
                ) { kbd.expandKeypressArea.setValue(it) }.first)

                val swipeUp = kbd.spaceSwipeUp.getValue()
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.space_swipe_up),
                    tr("关闭时长按空格切换，开启时仅上滑切换", "Off: hold space. On: swipe up instead."),
                    swipeUp,
                    accent
                ) {
                    kbd.spaceSwipeUp.setValue(it)
                    renderCategory(root)
                }.first)

                if (!swipeUp) body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("左右滑动空格切换语言", "Swipe spacebar to switch language"),
                    tr("关闭后恢复滑动空格移动光标", "Turn off to restore spacebar cursor swipe"),
                    kbd.wpSpaceSwipeSwitchLang.getValue(),
                    accent
                ) {
                    kbd.wpSpaceSwipeSwitchLang.setValue(it)
                    renderCategory(root)
                }.first)

                if (swipeUp || !kbd.wpSpaceSwipeSwitchLang.getValue()) {
                    body.addView(WpMetroViews.toggleRow(
                        ctx,
                        ctx.getString(R.string.space_swipe_move_cursor),
                        null,
                        kbd.spaceSwipeMoveCursor.getValue(),
                        accent
                    ) { kbd.spaceSwipeMoveCursor.setValue(it) }.first)
                }

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("启用滑动条式小键盘符号输入", "Scrollable symbol strip on numpad"),
                    tr(
                        "开启后在数字小键盘左侧显示可滚动符号条",
                        "Adds a scrollable vertical symbol strip on the left of the numpad"
                    ),
                    kbd.wpNumpadSymbolStrip.getValue(),
                    accent
                ) { kbd.wpNumpadSymbolStrip.setValue(it) }.first)

                body.addView(buildEnumChoiceRow(
                    ctx,
                    ctx.getString(R.string.swipe_symbol_behavior),
                    kbd.swipeSymbolDirection.getValue(),
                    SwipeSymbolDirection.entries,
                    accent
                ) { kbd.swipeSymbolDirection.setValue(it) })

                body.addView(WpMetroViews.sliderRow(
                    ctx,
                    ctx.getString(R.string.keyboard_long_press_delay),
                    100,
                    700,
                    kbd.longPressDelay.getValue(),
                    " ms",
                    accent,
                    onLiveChange = {},
                    onCommit = { kbd.longPressDelay.setValue(it) }
                ).first)

                if (!swipeUp) body.addView(buildEnumChoiceRow(
                    ctx,
                    ctx.getString(R.string.space_long_press_behavior),
                    kbd.spaceKeyLongPressBehavior.getValue(),
                    SpaceLongPressBehavior.entries,
                    accent
                ) { kbd.spaceKeyLongPressBehavior.setValue(it) })

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.reset_keyboard_on_focus_change),
                    null,
                    kbd.focusChangeResetKeyboard.getValue(),
                    accent
                ) { kbd.focusChangeResetKeyboard.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.inline_suggestions),
                    null,
                    kbd.inlineSuggestions.getValue(),
                    accent
                ) { kbd.inlineSuggestions.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.show_lang_switch_key),
                    null,
                    kbd.showLangSwitchKey.getValue(),
                    accent
                ) {
                    kbd.showLangSwitchKey.setValue(it)
                    renderCategory(root)
                }.first)

                if (kbd.showLangSwitchKey.getValue()) {
                    body.addView(buildEnumChoiceRow(
                        ctx,
                        ctx.getString(R.string.lang_switch_key_behavior),
                        kbd.langSwitchKeyBehavior.getValue(),
                        LangSwitchBehavior.entries,
                        accent
                    ) { kbd.langSwitchKeyBehavior.setValue(it) })
                }

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    ctx.getString(R.string.show_voice_input_button),
                    null,
                    kbd.showVoiceInputButton.getValue(),
                    accent
                ) { kbd.showVoiceInputButton.setValue(it) }.first)
            }

            CATEGORY_CURSOR -> {
                val ax = prefs.internal.wpJoystickAnchorX.getValue() / 10
                val ay = prefs.internal.wpJoystickAnchorY.getValue() / 10
                body.addView(WpMetroViews.sectionHeader(ctx, tr("小红点开关与真键盘调校", "Pointing Stick & Live Tuning"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("启用光标小红点", "Enable virtual pointing stick"),
                    tr("按住呼出四向箭头，轻拖单格移动、外拖双箭头快速移动", "Hold for 4-way arrows; drag for step or Stage-2 fast movement"),
                    kbd.wpCaretJoystick.getValue(),
                    accent
                ) { kbd.wpCaretJoystick.setValue(it) }.first)

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_joystick_24,
                    tr("可视化调校", "Visual Tuning"),
                    tr(
                        "当前锚点 ($ax%, $ay%) · 拖拽吸附、触发圈与箭头参数",
                        "Anchor ($ax%, $ay%) · Snap grid, radius & arrows"
                    ),
                    accent
                ) { startActivity(Intent(ctx, JoystickTuningActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_theme_24,
                    tr("配色、动画与完整摇杆参数", "Colors, Animation & Parameters"),
                    tr("圆点配色、呼出动画与振动参数", "Dot colors, burst animation & haptics"),
                    accent
                ) { startActivity(Intent(ctx, WpJoystickSettingsActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("光标、预输入与选区逻辑", "Cursor, Composing & Selection"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("预输入时光标跟随在后方", "Keep cursor after composing text"),
                    null,
                    kbd.wpComposingCursorAtEnd.getValue(),
                    accent
                ) { kbd.wpComposingCursorAtEnd.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("摇杆整体搬运预输入内容", "Move unconfirmed text with stick"),
                    tr("关闭时左右拨动可在拼音中移动光标，上滑 ⇧ 插入分词。开启后整体移动预输入文字。", "Off: move within pinyin and swipe up on Shift to split. On: move the whole composition."),
                    kbd.wpJoystickMoveComposing.getValue(),
                    accent
                ) { kbd.wpJoystickMoveComposing.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("选中文字时用摇杆搬运选区", "Move selected text with stick"),
                    null,
                    kbd.wpJoystickMoveSelection.getValue(),
                    accent
                ) { kbd.wpJoystickMoveSelection.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("双击小红点取消选择 / 全选", "Double-tap dot to deselect / select all"),
                    tr("已选中时取消选择，未选中时全选", "Clears active selection, or selects all when nothing is selected"),
                    kbd.wpJoystickDoubleTapSelection.getValue(),
                    accent
                ) { kbd.wpJoystickDoubleTapSelection.setValue(it) }.first)
            }

            CATEGORY_PINYIN -> {
                body.addView(WpMetroViews.sectionHeader(ctx, tr("词库管理", "Dictionaries"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_addons_24,
                    tr("词库管理与在线开源词库", "Dictionaries & Online Hub"),
                    tr("统一管理已安装词库、导入本地 .dict/.scel/.txt/.dict.yaml，以及在线探索、下载与更新词库", "Manage installed dicts, import local files, and explore/update online open-source dicts"),
                    accent
                ) { startActivity(Intent(ctx, WpOnlineDictActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("个人词频与迁移导出", "Personal Words & Migration"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_clipboard_24,
                    tr("导出个人自造词与高频习惯", "Export Learned Words & Typing Habits"),
                    tr("把 user.dict 与 user.history 导出为通用 TSV / Rime .dict.yaml / Fcitx5 文本，方便迁移其他输入法", "Export user.dict & user.history as universal TSV, Rime YAML, or Fcitx5 text"),
                    accent
                ) { showExportHabitDialog() })
            }

            CATEGORY_PHRASE_EMOJI -> {
                body.addView(WpMetroViews.sectionHeader(ctx, tr("自定义内容", "Custom Content"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_emoji_24,
                    tr("添加自定义短语与表情", "Add Custom Phrases & Emoji"),
                    tr("统一管理自定义短语（含 Fcitx5 / 小狼毫 / 讯飞导入导出）、自定义颜文字与 Emoji 收藏", "Manage custom phrases (Fcitx5 / Rime / iFlytek import/export), kaomoji & Emoji favorites"),
                    accent
                ) {
                    startActivity(Intent(ctx, WpCustomPickerActivity::class.java).apply {
                        putExtra(WpCustomPickerActivity.EXTRA_MODE, WpCustomPickerActivity.MODE_PHRASE)
                    })
                })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("快捷短语与面板显示", "QuickPhrase & Display"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_symbols_24,
                    tr("快捷短语", "QuickPhrase Tables"),
                    tr("管理 ; 触发的符号与模板快捷短语表", "Manage semicolon-triggered symbol & template phrase lists"),
                    accent
                ) { navigateWithAnim(SettingsRoute.QuickPhraseList) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_symbols_24,
                    tr("表情与符号显示选项", "Emoji & Symbol Display Options"),
                    tr("自动隐藏系统不支持的表情、默认肤色", "Hide unsupported emoji glyphs & set default skin tone"),
                    accent
                ) { navigateWithAnim(SettingsRoute.Symbol) })
            }

            else -> {
                body.addView(WpMetroViews.sectionHeader(ctx, tr("Fcitx5 底层引擎与系统", "Fcitx5 Engine & System"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_language_24,
                    tr("Fcitx5 输入法列表", "Fcitx5 Input Methods"),
                    tr("管理双拼、Rime、五笔或其他已安装引擎", "Manage Shuangpin, Rime, Wubi or other installed engine plugins"),
                    accent
                ) { navigateWithAnim(SettingsRoute.InputMethodList) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_addons_24,
                    tr("附加组件", "Engine Addons"),
                    tr("中文标点、拆字、云拼音、Lua 等底层引擎组件管理", "Punctuation, Chaizi, CloudPinyin, Lua & core engine modules"),
                    accent
                ) { navigateWithAnim(SettingsRoute.AddonList) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_global_24,
                    tr("Fcitx5 全局选项", "Fcitx5 Global Options"),
                    tr("快捷键、分页与输入法核心参数", "Shortcuts, pagination & core Fcitx5 configuration"),
                    accent
                ) { navigateWithAnim(SettingsRoute.GlobalConfig) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_global_24,
                    tr("高级、备份与调试选项", "Advanced, Backup & Diagnostics"),
                    tr("完整备份/恢复、运行日志与底层兼容开关", "Full backup/restore, logs & compatibility flags"),
                    accent
                ) { navigateWithAnim(SettingsRoute.Advanced) })
            }
        }

        root.addView(body)
    }

    companion object {
        const val CATEGORY_APPEARANCE = "appearance"
        const val CATEGORY_INPUT = "input"
        const val CATEGORY_CURSOR = "cursor"
        const val CATEGORY_PINYIN = "pinyin"
        const val CATEGORY_PHRASE_EMOJI = "phrase_emoji"
        const val CATEGORY_SYSTEM = "system"
    }
}
