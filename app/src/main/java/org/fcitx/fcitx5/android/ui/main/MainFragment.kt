/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Windows Phone / Windows 10 Mobile Metro Settings Hub home screen:
 * Reorganized into 6 clean top-level categories unifying custom Metro controls & fcitx5 settings.
 */
package org.fcitx.fcitx5.android.ui.main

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
import org.fcitx.fcitx5.android.input.wp.TouchCalibrationManager
import org.fcitx.fcitx5.android.input.wp.WpL10n
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroStyle
import org.fcitx.fcitx5.android.input.wp.WpMetroViews
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import kotlin.math.roundToInt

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
        fun tr(zh: String, en: String) = WpL10n.t(ctx, zh, en)

        root.removeAllViews()
        root.addView(WpMetroViews.pageHeader(ctx, "METRO KEYBOARD", tr("设置", "Settings"), accent, onBack = null))

        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(36))
        }

        val prefs = AppPrefs.getInstance()
        val kbd = prefs.keyboard
        val accentName = ctx.getString(ThemeManager.prefs.wpAccent.getValue().stringRes)
        val fontTag = if (kbd.wpCustomFontEnabled.getValue() && WpMetroFonts.hasCustomFont(ctx)) {
            tr("自定义字体", "Custom font")
        } else {
            "Selawik"
        }
        val soundName = ctx.getString(kbd.wpSoundProfile.getValue().stringRes)
        val ax = prefs.internal.wpJoystickAnchorX.getValue() / 10
        val ay = prefs.internal.wpJoystickAnchorY.getValue() / 10

        // 6 clean, distinct top-level categories
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_theme_24,
            tr("外观与排版", "Appearance & Layout"),
            tr(
                "主题与强调色 ($accentName) · 字体 ($fontTag) · 键盘尺寸与候选栏字号",
                "Theme & accent ($accentName) · Font ($fontTag) · Keyboard & candidates"
            ),
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_APPEARANCE))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_sound_24,
            tr("输入、手势与手感", "Input, Gestures & Typing"),
            tr(
                "音效 ($soundName) · 英文输入辅助 · 手写与手势 · ${TouchCalibrationManager.statusSummary(ctx)}",
                "Sound ($soundName) · English typing · Gestures & handwriting · ${TouchCalibrationManager.statusSummary(ctx)}"
            ),
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_INPUT))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_joystick_24,
            tr("光标与小红点摇杆", "Cursor & Pointing Stick"),
            tr(
                "锚点 ($ax%, $ay%) · 真键盘可视化调校 · 预输入光标与选区搬运 · 双击选区",
                "Anchor ($ax%, $ay%) · Live keyboard tuning · Composing & selection drag"
            ),
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_CURSOR))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_language_24,
            tr("拼音与词库", "Pinyin & Dictionaries"),
            tr(
                "输入法列表 · 本地与在线开源词库 · 导出个人词频与迁移",
                "Input methods · Local & online open-source dicts · Export typing habits"
            ),
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_PINYIN))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_emoji_24,
            tr("短语与表情", "Phrases & Expressions"),
            tr(
                "自定义短语 (多格式导入导出) · 快捷短语 · 自定义颜文字与 Emoji",
                "Custom phrases (import/export) · QuickPhrase · Custom kaomoji & Emoji"
            ),
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_PHRASE_EMOJI))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_clipboard_24,
            tr("剪贴板与系统", "Clipboard & System"),
            tr(
                "剪贴板历史 · Fcitx5 附加组件、全局与高级选项",
                "Clipboard history · Fcitx5 addons, global & advanced options"
            ),
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_SYSTEM))
        })

        body.addView(WpMetroViews.sectionHeader(ctx, tr("关于", "About"), accent, topMarginDp = 18))
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_info_24,
            tr("关于 Metro Keyboard", "About Metro Keyboard"),
            tr(
                "检查更新、开发者、开源项目致谢、GNU GPL-3.0 协议与社区政策",
                "Update checker, developers, open-source credits, GPL-3.0 & community policy"
            ),
            accent
        ) {
            navigateWithAnim(SettingsRoute.About)
        })

        root.addView(body)
    }
}
