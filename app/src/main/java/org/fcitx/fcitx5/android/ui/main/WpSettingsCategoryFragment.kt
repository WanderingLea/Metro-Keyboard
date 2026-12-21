/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Unified AMOLED pure-black Metro category detail pages that merge custom Metro Keyboard
 * controls directly with upstream fcitx5-android engine settings under 5 clean top-level hubs.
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.wp.TouchCalibrationActivity
import org.fcitx.fcitx5.android.input.wp.TouchCalibrationManager
import org.fcitx.fcitx5.android.input.wp.WpCustomPickerActivity
import org.fcitx.fcitx5.android.input.wp.WpFontSettingsActivity
import org.fcitx.fcitx5.android.input.wp.WpJoystickSettingsActivity
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroStyle
import org.fcitx.fcitx5.android.input.wp.WpMetroViews
import org.fcitx.fcitx5.android.input.wp.WpSoundHapticActivity
import org.fcitx.fcitx5.android.input.wp.JoystickTuningActivity
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.utils.lazyRoute
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import kotlin.math.roundToInt

class WpSettingsCategoryFragment : Fragment() {

    private val route: SettingsRoute.Category by lazyRoute()
    private var rootContainer: LinearLayout? = null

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

    private fun renderCategory(root: LinearLayout) {
        val ctx = context ?: return
        val accent = WpMetroStyle.currentAccent()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()

        val prefs = AppPrefs.getInstance()
        val kbd = prefs.keyboard

        root.removeAllViews()
        val pageTitle = when (route.id) {
            CATEGORY_APPEARANCE -> "外观与排版"
            CATEGORY_INPUT -> "输入、手势与手感"
            CATEGORY_CURSOR -> "光标与小红点"
            CATEGORY_PINYIN -> "拼音、词库与短语"
            else -> "剪贴板、表情与系统"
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
                body.addView(WpMetroViews.sectionHeader(ctx, "主题与字体", accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_theme_24,
                    "主题与 20 色强调色",
                    "当前强调色：${ctx.getString(ThemeManager.prefs.wpAccent.getValue().stringRes)} · 切换 W10M 深/浅色与背景",
                    accent
                ) { navigateWithAnim(SettingsRoute.Theme) })

                val fontSummary = if (kbd.wpCustomFontEnabled.getValue() && WpMetroFonts.hasCustomFont(ctx)) {
                    "当前：自定义字体 (${prefs.internal.wpCustomFontName.getValue()})"
                } else {
                    "当前：开源字体 Selawik · 支持导入本地 .ttf / .otf"
                }
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_font_24,
                    "字体设置与导入",
                    fontSummary,
                    accent
                ) { startActivity(Intent(ctx, WpFontSettingsActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, "键盘外观快捷开关", accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "去除键盘底部空白垫高",
                    "消除 Android 15/16 手势栏底部留白，让键盘紧贴屏幕底边",
                    kbd.wpRemoveBottomInset.getValue(),
                    accent
                ) { kbd.wpRemoveBottomInset.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "回车键强调色高亮",
                    "默认关闭（W10M 原版纯色功能键）；开启后回车键常亮强调色",
                    kbd.wpHighlightEnterKey.getValue(),
                    accent
                ) { kbd.wpHighlightEnterKey.setValue(it) }.first)

                body.addView(WpMetroViews.sectionHeader(ctx, "尺寸、边距与候选栏", accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_keyboard_24,
                    "键盘高度、键距与按键样式",
                    "竖/横屏高度百分比、底部边距、数字行、键帽弹窗等全部细项",
                    accent
                ) { navigateWithAnim(SettingsRoute.VirtualKeyboard) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_candidates_24,
                    "候选词窗口与字号",
                    "当前字号 ${prefs.candidates.fontSize.getValue()}sp · 网格展开样式与内边距",
                    accent
                ) { navigateWithAnim(SettingsRoute.CandidatesWindow) })
            }

            CATEGORY_INPUT -> {
                val soundName = ctx.getString(kbd.wpSoundProfile.getValue().stringRes)
                body.addView(WpMetroViews.sectionHeader(ctx, "声音、振动与校准", accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_sound_24,
                    "声音与分级触感",
                    "当前：$soundName · 实时试听、导入 .zip 音效包与按键/长按/摇杆振动",
                    accent
                ) { startActivity(Intent(ctx, WpSoundHapticActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_calibrate_24,
                    "手指落点引导校准（真键盘实采）",
                    TouchCalibrationManager.statusSummary(),
                    accent
                ) { startActivity(Intent(ctx, TouchCalibrationActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, "常用输入手势开关", accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "手指落点自动矫正",
                    "日常盲打中按拇指弧度自动纠偏，不移动键位",
                    kbd.wpTouchCalibration.getValue(),
                    accent
                ) { kbd.wpTouchCalibration.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "左右滑动空格切换语言",
                    "原版 W10M 体验，空格键左右滑动直接切中英文（关闭恢复滑空格移光标）",
                    kbd.wpSpaceSwipeSwitchLang.getValue(),
                    accent
                ) { kbd.wpSpaceSwipeSwitchLang.setValue(it) }.first)

                body.addView(WpMetroViews.sectionHeader(ctx, "中文手写与键盘直接手写（离线）", accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "拼音键盘直接手写",
                    "中文模式下在字母区直接书写汉字，自动避让小红点、空格与上滑输符号（内置 9,500+ 简繁汉字离线引擎）",
                    kbd.wpKeyboardHandwriting.getValue(),
                    accent
                ) { kbd.wpKeyboardHandwriting.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "手写停顿自动上屏首位候选",
                    "写完停顿后自动上屏首字，同时保留候选条 3 秒可一键点选替换",
                    kbd.wpHandwritingAutoCommit.getValue(),
                    accent
                ) { kbd.wpHandwritingAutoCommit.setValue(it) }.first)

                body.addView(WpMetroViews.sliderRow(
                    ctx,
                    "手写识别停顿时长",
                    400,
                    1200,
                    kbd.wpHandwritingPauseMs.getValue(),
                    " ms",
                    accent,
                    onLiveChange = {},
                    onCommit = { kbd.wpHandwritingPauseMs.setValue(it) }
                ).first)

                body.addView(WpMetroViews.sectionHeader(ctx, "更多键盘行为与手势", accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_keyboard_24,
                    "上滑符号、长按延迟与语音按键",
                    "上滑方向、长按触发时间、空格长按动作等基底键盘行为",
                    accent
                ) { navigateWithAnim(SettingsRoute.VirtualKeyboard) })
            }

            CATEGORY_CURSOR -> {
                val ax = prefs.internal.wpJoystickAnchorX.getValue() / 10
                val ay = prefs.internal.wpJoystickAnchorY.getValue() / 10
                body.addView(WpMetroViews.sectionHeader(ctx, "小红点开关与真键盘调校", accent, topMarginDp = 6))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "启用 W10M 光标小红点摇杆",
                    "按住呼出四向箭头，轻拖渐进加速、越过外侧双箭头高速移动",
                    kbd.wpCaretJoystick.getValue(),
                    accent
                ) { kbd.wpCaretJoystick.setValue(it) }.first)

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_joystick_24,
                    "可视化调校（真键盘 + 分组图例）",
                    "当前锚点 ($ax%, $ay%) · 拖拽吸附、触发圈、四向与双箭头参数",
                    accent
                ) { startActivity(Intent(ctx, JoystickTuningActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_theme_24,
                    "配色、动画与完整摇杆参数",
                    "动态取色 / ThinkPad 红 / 自定义调色盘、呼出动画与分档振动",
                    accent
                ) { startActivity(Intent(ctx, WpJoystickSettingsActivity::class.java)) })

                body.addView(WpMetroViews.sectionHeader(ctx, "光标、预输入与选区逻辑", accent, topMarginDp = 22))
                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "预输入时光标跟随在后方",
                    "拼音未选字时，光标随预输入内容向后跑，而非锁定在预输入前方",
                    kbd.wpComposingCursorAtEnd.getValue(),
                    accent
                ) { kbd.wpComposingCursorAtEnd.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "摇杆整体搬运预输入内容",
                    "输入过程中拖动小红点，将光标连同未确认预输入内容整体移到不同位置",
                    kbd.wpJoystickMoveComposing.getValue(),
                    accent
                ) { kbd.wpJoystickMoveComposing.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "选中文字时用摇杆搬运选区",
                    "当前选中一段内容时，拖动摇杆将整段文字连同光标一起平移搬运",
                    kbd.wpJoystickMoveSelection.getValue(),
                    accent
                ) { kbd.wpJoystickMoveSelection.setValue(it) }.first)

                body.addView(WpMetroViews.toggleRow(
                    ctx,
                    "双击小红点取消选择 / 全选",
                    "已选中内容时双击取消选择；未选中内容时双击全选全部文字",
                    kbd.wpJoystickDoubleTapSelection.getValue(),
                    accent
                ) { kbd.wpJoystickDoubleTapSelection.setValue(it) }.first)
            }

            CATEGORY_PINYIN -> {
                body.addView(WpMetroViews.sectionHeader(ctx, "输入法与拼音引擎", accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_language_24,
                    "输入法列表与拼音 / 双拼配置",
                    "管理中英文输入法、双拼方案、模糊音、简繁与候选行为",
                    accent
                ) { navigateWithAnim(SettingsRoute.InputMethodList) })

                body.addView(WpMetroViews.sectionHeader(ctx, "词库与自定义短语", accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_clipboard_24,
                    "自定义短语（支持导入 / 导出）",
                    "直达编辑 · 支持 Fcitx5 原生、小狼毫 Rime、讯飞输入法三格式互通",
                    accent
                ) { navigateWithAnim(SettingsRoute.PinyinCustomPhrase) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_addons_24,
                    "拼音词库管理",
                    "导入 / 启停本地 `.dict` 与细胞词库",
                    accent
                ) { navigateWithAnim(SettingsRoute.PinyinDict()) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_symbols_24,
                    "快捷短语（QuickPhrase）",
                    "管理 `;` 触发的符号与模板快捷短语表",
                    accent
                ) { navigateWithAnim(SettingsRoute.QuickPhraseList) })
            }

            else -> {
                body.addView(WpMetroViews.sectionHeader(ctx, "剪贴板与表情面板", accent, topMarginDp = 6))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_clipboard_24,
                    "剪贴板历史",
                    "历史条数上限、自动建议与敏感内容保护",
                    accent
                ) { navigateWithAnim(SettingsRoute.Clipboard) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_emoji_24,
                    "自定义颜文字与 Emoji",
                    "管理「★ 我的」收藏 · 面板内置全量 Emoji 与 10 大情感分类颜文字",
                    accent
                ) { startActivity(Intent(ctx, WpCustomPickerActivity::class.java)) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_symbols_24,
                    "表情与符号显示选项",
                    "自动隐藏系统不支持的表情（防豆腐块）、默认肤色",
                    accent
                ) { navigateWithAnim(SettingsRoute.Symbol) })

                body.addView(WpMetroViews.sectionHeader(ctx, "Fcitx5 底层引擎与系统", accent, topMarginDp = 22))
                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_addons_24,
                    "附加组件（Addons）",
                    "中文标点、拆字、云拼音、Lua 等底层引擎组件管理",
                    accent
                ) { navigateWithAnim(SettingsRoute.AddonList) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_global_24,
                    "Fcitx5 全局选项",
                    "快捷键、分页与输入法核心参数",
                    accent
                ) { navigateWithAnim(SettingsRoute.GlobalConfig) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_global_24,
                    "高级与调试选项",
                    "运行日志、剪贴板后台监听与底层兼容开关",
                    accent
                ) { navigateWithAnim(SettingsRoute.Advanced) })

                body.addView(WpMetroViews.hubItem(
                    ctx,
                    R.drawable.ic_wp_system_24,
                    "关于 Metro Keyboard",
                    "开发者信息、开源项目致谢、GPL-3.0 协议与社区政策",
                    accent
                ) { navigateWithAnim(SettingsRoute.About) })
            }
        }

        root.addView(body)
    }

    companion object {
        const val CATEGORY_APPEARANCE = "appearance"
        const val CATEGORY_INPUT = "input"
        const val CATEGORY_CURSOR = "cursor"
        const val CATEGORY_PINYIN = "pinyin"
        const val CATEGORY_SYSTEM = "system"
    }
}
