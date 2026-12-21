/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Windows Phone / Windows 10 Mobile Metro Settings Hub home screen:
 * Reorganized into 5 clean top-level categories unifying custom Metro controls & fcitx5 settings.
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

        root.removeAllViews()
        root.addView(WpMetroViews.pageHeader(ctx, "METRO KEYBOARD", "设置", accent, onBack = null))

        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(36))
        }

        val prefs = AppPrefs.getInstance()
        val kbd = prefs.keyboard
        val accentName = ctx.getString(ThemeManager.prefs.wpAccent.getValue().stringRes)
        val fontTag = if (kbd.wpCustomFontEnabled.getValue() && WpMetroFonts.hasCustomFont(ctx)) {
            "自定义字体"
        } else {
            "Selawik"
        }
        val soundName = ctx.getString(kbd.wpSoundProfile.getValue().stringRes)
        val ax = prefs.internal.wpJoystickAnchorX.getValue() / 10
        val ay = prefs.internal.wpJoystickAnchorY.getValue() / 10

        // 5 clean, consolidated top-level categories
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_theme_24,
            "外观与排版",
            "主题与强调色 ($accentName) · 字体 ($fontTag) · 键盘尺寸与候选栏字号",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_APPEARANCE))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_sound_24,
            "输入、手势与手感",
            "音效 ($soundName) · 分级振动 · 空格滑切与上滑符号 · ${TouchCalibrationManager.statusSummary()}",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_INPUT))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_joystick_24,
            "光标与小红点摇杆",
            "锚点 ($ax%, $ay%) · 真键盘可视化调校 · 预输入光标与选区搬运 · 双击选区",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_CURSOR))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_language_24,
            "拼音、词库与短语",
            "输入法与双拼 · 自定义短语 (原生/小狼毫/讯飞导入导出) · 词库与快捷短语",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_PINYIN))
        })

        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_system_24,
            "剪贴板、表情与系统",
            "剪贴板历史 · 自定义颜文字与 Emoji · Fcitx5 附加组件、全局与高级选项",
            accent
        ) {
            navigateWithAnim(SettingsRoute.Category(WpSettingsCategoryFragment.CATEGORY_SYSTEM))
        })

        body.addView(WpMetroViews.sectionHeader(ctx, "关于", accent, topMarginDp = 18))
        body.addView(WpMetroViews.hubItem(
            ctx,
            R.drawable.ic_wp_system_24,
            "关于 Metro Keyboard",
            "开发者、开源项目致谢、GNU GPL-3.0 协议与社区政策",
            accent
        ) {
            navigateWithAnim(SettingsRoute.About)
        })

        root.addView(body)
    }
}
