/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Unified AMOLED pure-black Metro category detail pages that merge custom Metro Keyboard
 * controls directly with upstream fcitx5-android engine settings under 6 clean top-level hubs.
 */
package org.fcitx.fcitx5.android.ui.main

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.pinyin.UserHabitExporter
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.ThemeManager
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
    private var rootContainer: LinearLayout? = null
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
        return scroll
    }

    override fun onResume() {
        super.onResume()
        rootContainer?.let { renderCategory(it) }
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
            CATEGORY_INPUT -> tr("输入、手势与手感", "Input & Gestures")
            CATEGORY_CURSOR -> tr("光标与小红点", "Cursor & Stick")
            CATEGORY_PINYIN -> tr("拼音与词库", "Pinyin & Dicts")
            CATEGORY_PHRASE_EMOJI -> tr("短语与表情", "Phrases & Emoji")
            else -> tr("剪贴板与系统", "Clipboard & System")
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
                    tr("主题与 20 色强调色", "Themes & 20 Accent Colors"),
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
                    tr("字体设置与导入", "Font Settings & Import"),
                    fontSummary,
                    accent
                ) { startActivity(Intent(ctx, WpFontSettingsActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("键盘外观快捷开关", "Quick Appearance Toggles"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("去除键盘底部空白垫高", "Remove bottom gesture-bar chin"),
                    tr("消除 Android 15/16 手势栏底部留白，让键盘紧贴屏幕底边", "Removes extra bottom gesture padding on Android 15/16"),
                    kbd.wpRemoveBottomInset.getValue(),
                    accent
                ) { kbd.wpRemoveBottomInset.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("回车键强调色高亮", "Highlight Return key with accent"),
                    tr("默认关闭（W10M 原版纯色功能键）；开启后回车键常亮强调色", "Off by default (authentic W10M solid function key); enables accent tint on Enter"),
                    kbd.wpHighlightEnterKey.getValue(),
                    accent
                ) { kbd.wpHighlightEnterKey.setValue(it) }.first)

                body.addView(WpMetroViews.sectionHeader(ctx, tr("尺寸、边距与候选栏", "Dimensions & Candidates"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_keyboard_24,
                    tr("键盘高度、键距与按键样式", "Keyboard Height, Spacing & Keys"),
                    tr("竖/横屏高度百分比、底部边距、数字行、键帽弹窗等全部细项", "Portrait/landscape height, margins, number row & key popups"),
                    accent
                ) { navigateWithAnim(SettingsRoute.VirtualKeyboard) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_candidates_24,
                    tr("候选词窗口与字号", "Candidate Bar & Font Size"),
                    tr(
                        "当前字号 ${prefs.candidates.fontSize.getValue()}sp · 网格展开样式与内边距",
                        "Current size ${prefs.candidates.fontSize.getValue()}sp · Grid layout & padding"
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
                    tr("声音与分级触感", "Sound & Tiered Haptics"),
                    tr(
                        "当前：$soundName · 实时试听、导入 .zip 音效包与按键/长按/摇杆振动",
                        "Current: $soundName · Live preview, .zip pack import & haptics"
                    ),
                    accent
                ) { startActivity(Intent(ctx, WpSoundHapticActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_calibrate_24,
                    tr("手指落点引导校准（真键盘实采）", "Guided Touch Calibration"),
                    TouchCalibrationManager.statusSummary(ctx),
                    accent
                ) { startActivity(Intent(ctx, TouchCalibrationActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("英文输入辅助", "English Typing Assistance"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("英文句首自动大写", "Auto-capitalization (English)"),
                    tr("英文模式下在句首、换行或句末标点后自动切为首字母大写", "Automatically capitalizes the first letter of each sentence in English mode"),
                    kbd.wpEnglishAutoCap.getValue(),
                    accent
                ) { kbd.wpEnglishAutoCap.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("英文双击空格输入句号", "Double-space period (English)"),
                    tr("英文模式下连续按两次空格自动替换为句号加空格（. ）", "Double-tapping Space after a word inserts a period and a space"),
                    kbd.wpDoubleSpacePeriod.getValue(),
                    accent
                ) { kbd.wpDoubleSpacePeriod.setValue(it) }.first)

                body.addView(WpMetroViews.sectionHeader(ctx, tr("常用输入手势开关", "Gestures & Typing"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("手指落点自动矫正", "Smart finger-landing auto correction"),
                    tr("日常盲打中按拇指弧度自动纠偏，不移动键位", "Adapts subtly to your thumb offset while typing without shifting keys"),
                    kbd.wpTouchCalibration.getValue(),
                    accent
                ) { kbd.wpTouchCalibration.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("左右滑动空格切换语言", "Swipe spacebar to switch language"),
                    tr("空格键左右滑动直接切中英文（关闭恢复滑空格移光标）", "Swipe left/right on spacebar to switch languages (off restores cursor swipe)"),
                    kbd.wpSpaceSwipeSwitchLang.getValue(),
                    accent
                ) { kbd.wpSpaceSwipeSwitchLang.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("启用滑动条式小键盘符号输入", "Scrollable symbol strip on numpad"),
                    tr(
                        "关闭为 Windows 10 Mobile 默认 4×4 数字小键盘；开启后在左侧集成可上下滑动的常用符号滚轮条",
                        "Off uses the default Windows 10 Mobile 4x4 numpad; on adds a scrollable vertical symbol strip on the left"
                    ),
                    kbd.wpNumpadSymbolStrip.getValue(),
                    accent
                ) { kbd.wpNumpadSymbolStrip.setValue(it) }.first)

                body.addView(WpMetroViews.sectionHeader(ctx, tr("中文手写与键盘直接手写（离线）", "Offline Chinese Handwriting"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("拼音键盘直接手写", "Direct Chinese handwriting on Pinyin keyboard"),
                    tr("中文模式下在字母区直接书写汉字，自动避让小红点、空格与上滑输符号（内置 9,500+ 简繁汉字）", "Draw Chinese characters over the letter keys in Chinese mode without conflicting with gestures"),
                    kbd.wpKeyboardHandwriting.getValue(),
                    accent
                ) { kbd.wpKeyboardHandwriting.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("手写停顿自动上屏首位候选", "Auto-commit top handwritten character"),
                    tr("写完停顿后自动上屏首字，同时保留候选条 3 秒可一键点选替换", "Inserts top candidate after pausing; tap another candidate within 3s to replace"),
                    kbd.wpHandwritingAutoCommit.getValue(),
                    accent
                ) { kbd.wpHandwritingAutoCommit.setValue(it) }.first)

                body.addView(WpMetroViews.sliderRow(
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

                body.addView(WpMetroViews.sectionHeader(ctx, tr("更多键盘行为与手势", "More Keyboard Behavior"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_keyboard_24,
                    tr("上滑符号、长按延迟与语音按键", "Swipe Symbols, Long-Press & Voice Key"),
                    tr("上滑方向、长按触发时间、空格长按动作等基底键盘行为", "Long-press delay, spacebar long-press action & base keyboard options"),
                    accent
                ) { navigateWithAnim(SettingsRoute.VirtualKeyboard) })
            }

            CATEGORY_CURSOR -> {
                val ax = prefs.internal.wpJoystickAnchorX.getValue() / 10
                val ay = prefs.internal.wpJoystickAnchorY.getValue() / 10
                body.addView(WpMetroViews.sectionHeader(ctx, tr("小红点开关与真键盘调校", "Pointing Stick & Live Tuning"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("启用 W10M 光标小红点摇杆", "Enable W10M virtual pointing stick"),
                    tr("按住呼出四向箭头，轻拖单格移动、越过外侧双箭头快速移动", "Hold for 4-way arrows; drag for step movement, drag further for fast Stage-2"),
                    kbd.wpCaretJoystick.getValue(),
                    accent
                ) { kbd.wpCaretJoystick.setValue(it) }.first)

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_joystick_24,
                    tr("可视化调校（真键盘 + 分组图例）", "Visual Tuning (Live Keyboard)"),
                    tr(
                        "当前锚点 ($ax%, $ay%) · 拖拽吸附、触发圈、四向与双箭头参数",
                        "Anchor ($ax%, $ay%) · Snap grid, radius, arrows & Stage-2 threshold"
                    ),
                    accent
                ) { startActivity(Intent(ctx, JoystickTuningActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_theme_24,
                    tr("配色、动画与完整摇杆参数", "Colors, Animation & Parameters"),
                    tr("动态取色 / ThinkPad 红 / 自定义调色盘、呼出动画与分档振动", "Dynamic / ThinkPad red / custom color, burst animation & haptics"),
                    accent
                ) { startActivity(Intent(ctx, WpJoystickSettingsActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("光标、预输入与选区逻辑", "Cursor, Composing & Selection"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("预输入时光标跟随在后方", "Keep cursor after composing text"),
                    tr("拼音未选字时，光标随预输入内容向后移动，而非锁定在预输入前方", "Places the cursor at the end of unconfirmed preedit text"),
                    kbd.wpComposingCursorAtEnd.getValue(),
                    accent
                ) { kbd.wpComposingCursorAtEnd.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("摇杆整体搬运预输入内容", "Move unconfirmed text with stick"),
                    tr("输入过程中拖动小红点，将光标连同未确认预输入内容整体移到不同位置", "Drag the pointing stick to relocate unconfirmed preedit text with the cursor"),
                    kbd.wpJoystickMoveComposing.getValue(),
                    accent
                ) { kbd.wpJoystickMoveComposing.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("选中文字时用摇杆搬运选区", "Move selected text with stick"),
                    tr("当前选中一段内容时，拖动摇杆将整段文字连同光标一起平移搬运", "Drag the pointing stick to relocate an active text selection across lines"),
                    kbd.wpJoystickMoveSelection.getValue(),
                    accent
                ) { kbd.wpJoystickMoveSelection.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    tr("双击小红点取消选择 / 全选", "Double-tap dot to deselect / select all"),
                    tr("已选中内容时双击取消选择；未选中内容时双击全选全部文字", "Clears active selection on double-tap, or selects all when nothing is selected"),
                    kbd.wpJoystickDoubleTapSelection.getValue(),
                    accent
                ) { kbd.wpJoystickDoubleTapSelection.setValue(it) }.first)
            }

            CATEGORY_PINYIN -> {
                body.addView(WpMetroViews.sectionHeader(ctx, tr("输入法与拼音引擎", "Input Methods & Engine"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_language_24,
                    tr("输入法列表与拼音 / 英文配置", "Input Methods (Pinyin / English)"),
                    tr("管理中英文输入法、双拼方案、模糊音、简繁与英文联想设置", "Manage English & Pinyin engines, Shuangpin, fuzzy pinyin & word hints"),
                    accent
                ) { navigateWithAnim(SettingsRoute.InputMethodList) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("词库管理与在线开源词库", "Local & Online Dictionaries"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_addons_24,
                    tr("在线开源词库中心（按需下载）", "Online Open-Source Dictionary Hub"),
                    tr("分类搜索下载维基、萌娘、雾凇拼音、人名、地名、诗词、医学等开源词库", "Browse & install zhwiki, Moegirl, Rime-Ice, places, names & specialty packs"),
                    accent
                ) { startActivity(Intent(ctx, WpOnlineDictActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_language_24,
                    tr("本地拼音词库管理", "Local Pinyin Dictionaries"),
                    tr("启停已安装词库 · 支持导入 .dict / .scel 搜狗细胞 / .txt / Rime .dict.yaml", "Enable/remove dicts · Import .dict, .scel, .txt & Rime .dict.yaml"),
                    accent
                ) { navigateWithAnim(SettingsRoute.PinyinDict()) })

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
                body.addView(WpMetroViews.sectionHeader(ctx, tr("自定义短语与快捷短语", "Custom & Quick Phrases"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_clipboard_24,
                    tr("自定义短语（支持多格式导入 / 导出）", "Custom Phrases (Import / Export)"),
                    tr("直达编辑 · 支持 Fcitx5 原生、小狼毫 Rime、讯飞输入法三格式互通", "Edit phrases · Supports Fcitx5, Rime/Weasel & iFlytek import/export"),
                    accent
                ) { navigateWithAnim(SettingsRoute.PinyinCustomPhrase) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_symbols_24,
                    tr("快捷短语（QuickPhrase）", "QuickPhrase Tables"),
                    tr("管理 ; 触发的符号与模板快捷短语表", "Manage semicolon-triggered symbol & template phrase lists"),
                    accent
                ) { navigateWithAnim(SettingsRoute.QuickPhraseList) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("颜文字、Emoji 与符号面板", "Kaomoji, Emoji & Symbols"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_emoji_24,
                    tr("自定义颜文字与 Emoji", "Custom Kaomoji & Emoji"),
                    tr("管理「★ 我的」收藏 · 面板内置全量 Emoji 与 10 大情感分类颜文字", "Manage ★ Favorites · Full Emoji catalog & 10-emotion kaomoji tabs"),
                    accent
                ) { startActivity(Intent(ctx, WpCustomPickerActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_symbols_24,
                    tr("表情与符号显示选项", "Emoji & Symbol Display Options"),
                    tr("自动隐藏系统不支持的表情（防豆腐块）、默认肤色", "Hide unsupported emoji glyphs & set default skin tone"),
                    accent
                ) { navigateWithAnim(SettingsRoute.Symbol) })
            }

            else -> {
                body.addView(WpMetroViews.sectionHeader(ctx, tr("剪贴板", "Clipboard"), accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_clipboard_24,
                    tr("剪贴板历史", "Clipboard History"),
                    tr("历史条数上限、自动建议与敏感内容保护", "History limit, quick suggestions & sensitive content masking"),
                    accent
                ) { navigateWithAnim(SettingsRoute.Clipboard) })

                body.addView(WpMetroViews.sectionHeader(ctx, tr("Fcitx5 底层引擎与系统", "Fcitx5 Engine & System"), accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_addons_24,
                    tr("附加组件（Addons）", "Engine Addons"),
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
