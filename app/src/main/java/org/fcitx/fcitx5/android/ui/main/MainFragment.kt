/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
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
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import kotlin.math.roundToInt

/**
 * Windows Phone / Windows 10 Mobile Metro Settings Hub home screen:
 * Clean AMOLED pure-black canvas, Segoe UI Light oversized header, and clear functional sections.
 */
class MainFragment : Fragment() {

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
        buildMetroHub(box)
        return scroll
    }

    override fun onResume() {
        super.onResume()
        rootContainer?.let { buildMetroHub(it) }
    }

    private fun buildMetroHub(root: LinearLayout) {
        val ctx = context ?: return
        val accent = WpMetroStyle.currentAccent()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()

        root.removeAllViews()
        root.addView(WpMetroViews.pageHeader(ctx, "METRO KEYBOARD", "设置", accent, onBack = null))

        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(32))
        }

        val kbd = AppPrefs.getInstance().keyboard
        val soundName = ctx.getString(kbd.wpSoundProfile.getValue().stringRes)
        val ax = AppPrefs.getInstance().internal.wpJoystickAnchorX.getValue() / 10
        val ay = AppPrefs.getInstance().internal.wpJoystickAnchorY.getValue() / 10

        // --- 1. 交互与手感 ---
        body.addView(WpMetroViews.sectionHeader(ctx, "交互与手感", accent, topMarginDp = 6))
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_sound_24,
            "声音与触感",
            "当前：$soundName · 实时试听、自定义音频与分级振动",
            accent
        ) {
            startActivity(Intent(ctx, WpSoundHapticActivity::class.java))
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_joystick_24,
            "光标小红点摇杆",
            "锚点 ($ax%, $ay%) · 可视化调整、触发范围、四向箭头与配色",
            accent
        ) {
            startActivity(Intent(ctx, WpJoystickSettingsActivity::class.java))
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_calibrate_24,
            "手指落点校准",
            TouchCalibrationManager.statusSummary(),
            accent
        ) {
            startActivity(Intent(ctx, TouchCalibrationActivity::class.java))
        })

        // --- 2. 外观与键盘布局 ---
        body.addView(WpMetroViews.sectionHeader(ctx, "外观与布局", accent, topMarginDp = 22))
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_theme_24,
            "外观与主题",
            "Windows Phone 深/浅色主题、20 色强调色 (${ctx.getString(ThemeManager.prefs.wpAccent.getValue().stringRes)})",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Theme)
        })
        val fontSummary = if (kbd.wpCustomFontEnabled.getValue() && WpMetroFonts.hasCustomFont(ctx)) {
            "当前：自定义字体 (${AppPrefs.getInstance().internal.wpCustomFontName.getValue()})"
        } else {
            "当前：开源字体 Selawik · 支持导入本地 .ttf / .otf"
        }
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_font_24,
            "字体设置",
            fontSummary,
            accent
        ) {
            startActivity(Intent(ctx, WpFontSettingsActivity::class.java))
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_keyboard_24,
            "键盘尺寸与手势",
            "键盘高度、边距、数字行、滑行手势与全部细项",
            accent
        ) {
            navigateWithAnim(SettingsRoute.VirtualKeyboard)
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_candidates_24,
            "候选词窗口",
            "候选栏字号、网格展开样式与内边距",
            accent
        ) {
            navigateWithAnim(SettingsRoute.CandidatesWindow)
        })

        // --- 3. 中文拼音、效率与表情 ---
        body.addView(WpMetroViews.sectionHeader(ctx, "拼音、剪贴板与表情", accent, topMarginDp = 22))
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_language_24,
            "输入法与拼音词库",
            "拼音 / 双拼配置、自定义短语、导入词库与模糊音",
            accent
        ) {
            navigateWithAnim(SettingsRoute.InputMethodList)
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_clipboard_24,
            "剪贴板历史",
            "历史条数上限、自动建议与敏感内容保护",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Clipboard)
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_emoji_24,
            "自定义颜文字与 Emoji",
            "管理「★ 我的」收藏 · 面板内置全量 Emoji 与 A岛情感分类",
            accent
        ) {
            startActivity(Intent(ctx, WpCustomPickerActivity::class.java))
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_symbols_24,
            "表情和符号选项",
            "隐藏不支持的表情（防豆腐块）、默认肤色",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Symbol)
        })

        // --- 4. 引擎与高级 ---
        body.addView(WpMetroViews.sectionHeader(ctx, "引擎与系统", accent, topMarginDp = 22))
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_addons_24,
            "附加组件与全局选项",
            "Fcitx5 全局配置、快捷短语与中文插件管理",
            accent
        ) {
            navigateWithAnim(SettingsRoute.AddonList)
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_global_24,
            "全局选项",
            "按键行为、分页与输入法核心参数",
            accent
        ) {
            navigateWithAnim(SettingsRoute.GlobalConfig)
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_global_24,
            "高级选项",
            "调试日志、剪贴板监听与底层高级开关",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Advanced)
        })
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_system_24,
            "关于 Metro Keyboard",
            "开发者信息、开源项目致谢、资产版权与许可证",
            accent
        ) {
            navigateWithAnim(SettingsRoute.About)
        })

        root.addView(body)
    }
}
