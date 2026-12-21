/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * Dedicated AMOLED pure-black Metro UI screen for Keyboard & UI Font customization:
 * - Default open-source Microsoft Selawik (SIL OFL 1.1) Segoe UI replacement
 * - Toggle switch to enable/disable user-imported custom font (.ttf / .otf)
 * - Live typography preview (Chinese + English + Digits + Symbols)
 */
package org.fcitx.fcitx5.android.input.wp

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import kotlin.math.roundToInt

class WpFontSettingsActivity : AppCompatActivity() {

    private var accentColor: Int = WpAccent.Cyan.color
    private lateinit var fontToggle: WpMetroToggle
    private lateinit var statusText: TextView
    private lateinit var previewTitle: TextView
    private lateinit var previewSample: TextView
    private lateinit var previewKeyRow: TextView

    private val pickFont = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val importedName = WpMetroFonts.importCustomFont(this, uri)
        if (importedName != null) {
            refreshUi()
            Toast.makeText(this, WpL10n.t(this, "已导入自定义字体：$importedName", "Imported custom font: $importedName"), Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, WpL10n.t(this, "导入失败，请选择有效的 .ttf 或 .otf 字体文件", "Import failed. Please choose a valid .ttf or .otf font file"), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accentColor = WpMetroStyle.currentAccent()
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val kbd = AppPrefs.getInstance().keyboard
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        fun tr(zh: String, en: String) = WpL10n.t(this, zh, en)

        root.addView(WpMetroViews.pageHeader(this, "METRO KEYBOARD", tr("字体设置", "Font Settings"), accentColor) {
            finish()
        })

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK) }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(28))
        }

        // --- Section 1: Custom Font Switch ---
        body.addView(WpMetroViews.sectionHeader(this, tr("自定义输入法字体", "Custom Keyboard Font"), accentColor, topMarginDp = 8))

        val (toggleRow, toggle) = WpMetroViews.toggleRow(
            context = this,
            title = tr("启用自定义字体文件", "Enable custom font file"),
            summary = tr(
                "关闭时使用内置开源字体 Selawik（Microsoft SIL OFL 1.1）；开启后对键盘按键、候选词与设置界面生效",
                "Off uses built-in open-source Selawik (SIL OFL 1.1); on applies your font to keys, candidates and settings"
            ),
            initial = kbd.wpCustomFontEnabled.getValue(),
            accent = accentColor
        ) { on ->
            if (on && !WpMetroFonts.hasCustomFont(this)) {
                kbd.wpCustomFontEnabled.setValue(false)
                fontToggle.setChecked(false, animated = true)
                Toast.makeText(this, tr("请先点击下方按钮导入 .ttf / .otf 字体文件", "Please import a .ttf / .otf font file first"), Toast.LENGTH_SHORT).show()
            } else {
                kbd.wpCustomFontEnabled.setValue(on)
                refreshUi()
            }
        }
        fontToggle = toggle
        body.addView(toggleRow)

        statusText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF9A9A9A.toInt())
            setPadding(0, dp(6), 0, dp(12))
        }
        body.addView(statusText)

        body.addView(WpMetroViews.button(
            context = this,
            text = tr("导入本地字体文件 (.ttf / .otf)", "Import Local Font (.ttf / .otf)"),
            filled = true,
            accent = accentColor
        ) {
            pickFont.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*"))
        })

        body.addView(View(this), LinearLayout.LayoutParams(1, dp(10)))

        body.addView(WpMetroViews.button(
            context = this,
            text = tr("清除自定义字体并恢复开源 Selawik", "Clear Custom Font & Restore Selawik"),
            filled = false,
            accent = accentColor
        ) {
            WpMetroFonts.clearCustomFont(this)
            refreshUi()
            Toast.makeText(this, tr("已恢复默认开源字体 Selawik", "Restored default open-source Selawik font"), Toast.LENGTH_SHORT).show()
        })

        // --- Section 2: Live Font Preview ---
        body.addView(WpMetroViews.sectionHeader(this, tr("实时字体预览", "Live Font Preview"), accentColor, topMarginDp = 24))

        val previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0E0E0E.toInt())
                setStroke(dp(1), 0xFF2B2B2B.toInt())
            }
        }
        previewTitle = TextView(this).apply {
            text = "Metro Keyboard · 1234567890"
            textSize = 20f
            setTextColor(Color.WHITE)
        }
        previewSample = TextView(this).apply {
            text = "中文拼音候选词预览：敏捷的棕色狐狸跳过懒狗。\nThe quick brown fox jumps over the lazy dog."
            textSize = 14f
            setTextColor(0xFFCCCCCC.toInt())
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, dp(8), 0, dp(10))
        }
        previewKeyRow = TextView(this).apply {
            text = "q  w  e  r  t  y  u  i  o  p   ·   &123  ,  ."
            textSize = 16f
            setTextColor(accentColor)
        }
        previewCard.addView(previewTitle)
        previewCard.addView(previewSample)
        previewCard.addView(previewKeyRow)
        body.addView(previewCard)

        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
        refreshUi()
    }

    private fun refreshUi() {
        val prefs = AppPrefs.getInstance()
        val enabled = prefs.keyboard.wpCustomFontEnabled.getValue()
        val hasFile = WpMetroFonts.hasCustomFont(this)
        val name = prefs.internal.wpCustomFontName.getValue()
        fontToggle.setChecked(enabled && hasFile, animated = false)

        statusText.text = when {
            enabled && hasFile -> WpL10n.t(this, "当前生效：自定义字体 ($name)", "Active: Custom font ($name)")
            hasFile -> WpL10n.t(
                this,
                "已导入字体 ($name)，当前开关关闭，正在使用默认开源字体 Selawik",
                "Imported ($name), switch is off; currently using Selawik"
            )
            else -> WpL10n.t(
                this,
                "当前生效：内置开源字体 Selawik（Microsoft SIL OFL 1.1）",
                "Active: Built-in open-source Selawik (SIL OFL 1.1)"
            )
        }

        val tf = WpMetroFonts.keyboardTypeface(this)
        statusText.typeface = tf
        previewTitle.typeface = WpMetroFonts.semibold(this)
        previewSample.typeface = tf
        previewKeyRow.typeface = tf
    }
}
