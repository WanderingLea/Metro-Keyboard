/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Dedicated AMOLED pure-black WP Metro settings screen for the W10M virtual cursor pointing stick:
 * Cleanly grouped into Visual Positioning, Color, Radii & Scale, and Arrow & Animation sections.
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import kotlin.math.roundToInt

class WpJoystickSettingsActivity : AppCompatActivity() {

    private var accentColor: Int = WpAccent.Cyan.color
    private val colorRadios = HashMap<WpJoystickColorMode, View>()
    private val animRadios = HashMap<WpJoystickAnimMode, View>()
    private lateinit var anchorSummaryTv: TextView
    private lateinit var customColorBtn: TextView
    private lateinit var customAnimSliderBox: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accentColor = WpMetroStyle.currentAccent()
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val prefs = AppPrefs.getInstance()
        val kbd = prefs.keyboard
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

        root.addView(WpMetroViews.pageHeader(this, "METRO KEYBOARD", tr("光标小红点", "Pointing Stick"), accentColor) {
            finish()
        })

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK) }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(30))
        }

        // --- Section 1: Enable & Visual Tuning ---
        body.addView(WpMetroViews.sectionHeader(this, tr("基础与可视化调整", "Basics & Visual Tuning"), accentColor, topMarginDp = 8))

        val (enableRow, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("显示 W10M 光标小红点摇杆", "Show W10M cursor pointing stick"),
            summary = tr("按住呼出四向箭头，轻拖慢移、越过单箭头外侧双箭头快移", "Hold for 4-way arrows; drag for step movement, drag past threshold for Stage-2"),
            initial = kbd.wpCaretJoystick.getValue(),
            accent = accentColor
        ) { on ->
            kbd.wpCaretJoystick.setValue(on)
        }
        body.addView(enableRow)

        anchorSummaryTv = TextView(this).apply {
            textSize = 12.5f
            typeface = WpMetroFonts.regular(this@WpJoystickSettingsActivity)
            setTextColor(0xFF9A9A9A.toInt())
            setPadding(0, dp(4), 0, dp(10))
        }
        body.addView(anchorSummaryTv)

        body.addView(
            WpMetroViews.button(this, tr("可视化拖拽锚点、触发范围与实测打字", "Open Live Visual Tuning & Test Box"), filled = true, accent = accentColor) {
                startActivity(Intent(this, JoystickTuningActivity::class.java))
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        // --- Section 1.5: Cursor, Composing & Selection Behavior ---
        body.addView(WpMetroViews.sectionHeader(this, tr("光标与选区操作逻辑", "Cursor & Selection Behavior"), accentColor, topMarginDp = 24))

        body.addView(WpMetroViews.toggleRow(
            context = this,
            title = tr("预输入时光标跟随在后方", "Keep cursor after composing text"),
            summary = tr("输入拼音未选候选字时，光标随预输入内容一起向后移动，而非锁在最前面", "Places the cursor at the end of unconfirmed composing text"),
            initial = kbd.wpComposingCursorAtEnd.getValue(),
            accent = accentColor
        ) { on -> kbd.wpComposingCursorAtEnd.setValue(on) }.first)

        body.addView(WpMetroViews.toggleRow(
            context = this,
            title = tr("摇杆整体搬运预输入内容", "Move unconfirmed text with stick"),
            summary = tr("拼音组词未确认时拖动摇杆，可将光标连同预输入文字整体移动到输入框不同位置", "Drag the stick while composing to relocate preedit text together with the cursor"),
            initial = kbd.wpJoystickMoveComposing.getValue(),
            accent = accentColor
        ) { on -> kbd.wpJoystickMoveComposing.setValue(on) }.first)

        body.addView(WpMetroViews.toggleRow(
            context = this,
            title = tr("选中内容时用摇杆搬运选区", "Move selected text with stick"),
            summary = tr("已选中一段文字时拖动摇杆，将选中的内容连同光标一起平移搬运；未选中时正常移动光标", "Drag the stick while text is selected to move the selection block"),
            initial = kbd.wpJoystickMoveSelection.getValue(),
            accent = accentColor
        ) { on -> kbd.wpJoystickMoveSelection.setValue(on) }.first)

        body.addView(WpMetroViews.toggleRow(
            context = this,
            title = tr("双击小红点取消选择 / 全选", "Double-tap dot to deselect / select all"),
            summary = tr("有选中文本时双击小红点取消选择；未选中时双击小红点全选全部文字", "Clears active selection on double-tap, or selects all when nothing is selected"),
            initial = kbd.wpJoystickDoubleTapSelection.getValue(),
            accent = accentColor
        ) { on -> kbd.wpJoystickDoubleTapSelection.setValue(on) }.first)

        // --- Section 2: Dot Color ---
        body.addView(WpMetroViews.sectionHeader(this, tr("摇杆圆点配色", "Pointing Stick Color"), accentColor, topMarginDp = 24))

        val colorModes = listOf(
            WpJoystickColorMode.DynamicSystem to tr("动态取色（跟随系统主题色）", "Dynamic system accent color"),
            WpJoystickColorMode.ThinkPadRed to tr("ThinkPad 经典小红点 (#E51400)", "ThinkPad Classic Red (#E51400)"),
            WpJoystickColorMode.FollowAccent to tr("跟随当前 WP 主题强调色", "Follow Metro theme accent"),
            WpJoystickColorMode.Custom to tr("自定义颜色", "Custom color")
        )
        colorRadios.clear()
        colorModes.forEach { (mode, label) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                background = WpMetroViews.pressHighlight(accentColor)
                setPadding(dp(2), dp(10), dp(2), dp(10))
                setOnClickListener {
                    kbd.wpJoystickColor.setValue(mode)
                    refreshDynamicUi()
                }
            }
            WpMetroTilt.attach(row, maxTiltDeg = 2.8f, pressScale = 0.985f)
            val radio = View(this)
            colorRadios[mode] = radio
            row.addView(radio, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(14) })
            row.addView(TextView(this).apply {
                text = label
                textSize = 15.5f
                typeface = WpMetroFonts.regular(this@WpJoystickSettingsActivity)
                setTextColor(Color.WHITE)
            })
            body.addView(row)
        }

        customColorBtn = WpMetroViews.button(this, tr("打开自定义调色盘", "Open Custom Color Picker"), filled = false, accent = accentColor) {
            showColorPickerDialog()
        }
        body.addView(customColorBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        // --- Section 3: Radii & Scale ---
        body.addView(WpMetroViews.sectionHeader(this, tr("半径与尺寸（用户自定义）", "Radii & Scale"), accentColor, topMarginDp = 26))

        body.addView(WpMetroViews.sliderRow(
            this, tr("触发范围半径", "Touch radius"), 25, 75, kbd.wpJoystickTouchRadius.getValue(), "%", accentColor,
            onLiveChange = {}, onCommit = { kbd.wpJoystickTouchRadius.setValue(it) }
        ).first)
        body.addView(WpMetroViews.sliderRow(
            this, tr("外圈边框半径（凹槽圆环）", "Outer halo ring radius"), 22, 48, kbd.wpJoystickHaloRadius.getValue(), "%", accentColor,
            onLiveChange = {}, onCommit = { kbd.wpJoystickHaloRadius.setValue(it) }
        ).first)
        body.addView(WpMetroViews.sliderRow(
            this, tr("中心圆点半径", "Center dot radius"), 7, 20, kbd.wpJoystickDotRadius.getValue(), "%", accentColor,
            onLiveChange = {}, onCommit = { kbd.wpJoystickDotRadius.setValue(it) }
        ).first)
        body.addView(WpMetroViews.sliderRow(
            this, tr("竖屏整体大小", "Portrait scale"), 50, 150, kbd.wpJoystickScalePortrait.getValue(), "%", accentColor,
            onLiveChange = {}, onCommit = { kbd.wpJoystickScalePortrait.setValue(it) }
        ).first)
        body.addView(WpMetroViews.sliderRow(
            this, tr("横屏整体大小", "Landscape scale"), 50, 150, kbd.wpJoystickScaleLandscape.getValue(), "%", accentColor,
            onLiveChange = {}, onCommit = { kbd.wpJoystickScaleLandscape.setValue(it) }
        ).first)

        // --- Section 4: 4-Way Arrows, Animation & Detent Haptics ---
        body.addView(WpMetroViews.sectionHeader(this, tr("四向箭头、呼出动画与段落振动", "4-Way Arrows, Animation & Haptics"), accentColor, topMarginDp = 24))

        body.addView(WpMetroViews.sliderRow(
            this, tr("四向箭头弹出距离", "Arrow ring distance"), 24, 80, kbd.wpJoystickArrowDistance.getValue(), " dp", accentColor,
            onLiveChange = {}, onCommit = { kbd.wpJoystickArrowDistance.setValue(it) }
        ).first)

        body.addView(WpMetroViews.sliderRow(
            this, tr("滑动箭头大小", "Arrow size"), 6, 24, kbd.wpJoystickArrowSize.getValue(), " dp", accentColor,
            onLiveChange = {}, onCommit = { kbd.wpJoystickArrowSize.setValue(it) }
        ).first)

        body.addView(WpMetroViews.sliderRow(
            this, tr("滑动箭头描边粗细", "Arrow stroke width"), 10, 60, kbd.wpJoystickArrowStroke.getValue(), " dp", accentColor,
            valueFormatter = { v -> String.format("%.1f dp", v / 10f) },
            onLiveChange = {}, onCommit = { kbd.wpJoystickArrowStroke.setValue(it) }
        ).first)

        body.addView(WpMetroViews.sliderRow(
            this, tr("滑动箭头圆角", "Arrow corner radius"), 0, 40, kbd.wpJoystickArrowCornerRadius.getValue(), " dp", accentColor,
            valueFormatter = { v -> if (v == 0) tr("0.0 dp（直角）", "0.0 dp (sharp)") else String.format("%.1f dp", v / 10f) },
            onLiveChange = {}, onCommit = { kbd.wpJoystickArrowCornerRadius.setValue(it) }
        ).first)

        body.addView(WpMetroViews.sliderRow(
            this, tr("双箭头触发距离（越过单箭头外侧）", "Stage-2 double-arrow extra distance"), 4, 44, kbd.wpJoystickStage2Extra.getValue(), " dp", accentColor,
            valueFormatter = { v -> "+$v dp" },
            onLiveChange = {}, onCommit = { kbd.wpJoystickStage2Extra.setValue(it) }
        ).first)

        val (outlineRow, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("滑动箭头外描边", "Arrow outer outline"),
            summary = tr("默认关闭（纯平极简线框）；开启后为箭头添加深色/浅色对比描边", "Default off (flat wireframe); enables contrasting outline around arrows"),
            initial = kbd.wpJoystickArrowOutline.getValue(),
            accent = accentColor
        ) { on ->
            kbd.wpJoystickArrowOutline.setValue(on)
        }
        body.addView(outlineRow)

        animRadios.clear()
        listOf(
            WpJoystickAnimMode.Default to tr("默认呼出动画时长（165 ms）", "Default burst animation (165 ms)"),
            WpJoystickAnimMode.Custom to tr("自定义呼出动画时长（0–500 ms）", "Custom burst animation (0–500 ms)")
        ).forEach { (mode, label) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                background = WpMetroViews.pressHighlight(accentColor)
                setPadding(dp(2), dp(10), dp(2), dp(10))
                setOnClickListener {
                    kbd.wpJoystickAnimMode.setValue(mode)
                    refreshDynamicUi()
                }
            }
            val radio = View(this)
            animRadios[mode] = radio
            row.addView(radio, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(14) })
            row.addView(TextView(this).apply {
                text = label
                textSize = 15.5f
                typeface = WpMetroFonts.regular(this@WpJoystickSettingsActivity)
                setTextColor(Color.WHITE)
            })
            body.addView(row)
        }

        val (animSliderRow, _, _) = WpMetroViews.sliderRow(
            this, tr("自定义呼出动画时长", "Custom animation duration"), 0, 500, kbd.wpJoystickAnimDuration.getValue(), " ms", accentColor,
            onLiveChange = {}, onCommit = { kbd.wpJoystickAnimDuration.setValue(it) }
        )
        customAnimSliderBox = animSliderRow
        body.addView(animSliderRow)

        val (joyHapticRow, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("小红点分档段落振动", "Tiered pointing-stick vibration"),
            summary = tr("按住、单箭头慢速、双箭头切档触发差异化振动反馈", "Distinct vibration cues for hold, Stage-1 step and Stage-2 fast mode"),
            initial = kbd.wpJoystickHaptic.getValue(),
            accent = accentColor
        ) { on ->
            kbd.wpJoystickHaptic.setValue(on)
        }
        body.addView(joyHapticRow)

        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
        refreshDynamicUi()
    }

    override fun onResume() {
        super.onResume()
        refreshDynamicUi()
    }

    private fun refreshDynamicUi() {
        val prefs = AppPrefs.getInstance()
        val kbd = prefs.keyboard
        val ax = prefs.internal.wpJoystickAnchorX.getValue() / 10
        val ay = prefs.internal.wpJoystickAnchorY.getValue() / 10
        val tr = kbd.wpJoystickTouchRadius.getValue()
        val ad = kbd.wpJoystickArrowDistance.getValue()
        anchorSummaryTv.text = WpL10n.t(
            this,
            "当前锚点 ($ax%, $ay%) · 触发半径 $tr% · 箭头距离 ${ad}dp",
            "Anchor ($ax%, $ay%) · Touch radius $tr% · Arrow distance ${ad}dp"
        )

        val curColorMode = kbd.wpJoystickColor.getValue()
        colorRadios.forEach { (mode, view) ->
            view.background = WpMetroViews.radioMarkerDrawable(this, accentColor, mode == curColorMode)
        }
        val hex = String.format("#%06X", 0xFFFFFF and prefs.internal.wpJoystickCustomColor.getValue())
        customColorBtn.text = WpL10n.t(this, "打开自定义调色盘（当前：$hex）", "Open Custom Color Picker ($hex)")

        val curAnimMode = kbd.wpJoystickAnimMode.getValue()
        animRadios.forEach { (mode, view) ->
            view.background = WpMetroViews.radioMarkerDrawable(this, accentColor, mode == curAnimMode)
        }
        customAnimSliderBox.visibility = if (curAnimMode == WpJoystickAnimMode.Custom) View.VISIBLE else View.GONE
    }

    private fun showColorPickerDialog() {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()

        var pickedColor = AppPrefs.getInstance().internal.wpJoystickCustomColor.getValue() or (0xFF shl 24)
        var updating = false

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val preview = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(pickedColor)
                setStroke(dp(2), Color.WHITE)
            }
        }
        topRow.addView(preview, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) })
        val hexInput = EditText(this).apply {
            setText(String.format("#%06X", 0xFFFFFF and pickedColor))
            setTextColor(Color.WHITE)
            isSingleLine = true
        }
        topRow.addView(hexInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        container.addView(topRow)

        val rBar = SeekBar(this).apply { max = 255; progress = Color.red(pickedColor) }
        val gBar = SeekBar(this).apply { max = 255; progress = Color.green(pickedColor) }
        val bBar = SeekBar(this).apply { max = 255; progress = Color.blue(pickedColor) }

        fun applyColor(c: Int, syncHex: Boolean, syncBars: Boolean) {
            pickedColor = c or (0xFF shl 24)
            (preview.background as? GradientDrawable)?.setColor(pickedColor)
            updating = true
            if (syncBars) {
                rBar.progress = Color.red(pickedColor)
                gBar.progress = Color.green(pickedColor)
                bBar.progress = Color.blue(pickedColor)
            }
            if (syncHex) {
                hexInput.setText(String.format("#%06X", 0xFFFFFF and pickedColor))
                hexInput.setSelection(hexInput.text.length)
            }
            updating = false
        }

        val presets = intArrayOf(
            0xFFE51400.toInt(), 0xFF1BA1E2.toInt(), 0xFF0050EF.toInt(), 0xFF00ABA9.toInt(),
            0xFF60A917.toInt(), 0xFFFA6800.toInt(), 0xFFD80073.toInt(), 0xFFFFFFFF.toInt()
        )
        val swatchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(12), 0, dp(10))
        }
        presets.forEach { preset ->
            val sq = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(preset)
                    setStroke(dp(1), 0x88FFFFFF.toInt())
                }
                setOnClickListener { applyColor(preset, syncHex = true, syncBars = true) }
            }
            swatchRow.addView(sq, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                marginStart = dp(4); marginEnd = dp(4)
            })
        }
        container.addView(swatchRow)

        fun addBar(ch: String, bar: SeekBar) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(TextView(this).apply { text = ch; setTextColor(Color.WHITE); width = dp(24) })
            row.addView(bar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            container.addView(row)
        }
        addBar("R", rBar); addBar("G", gBar); addBar("B", bBar)

        val l = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                if (!updating) applyColor(Color.rgb(rBar.progress, gBar.progress, bBar.progress), true, false)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        }
        rBar.setOnSeekBarChangeListener(l); gBar.setOnSeekBarChangeListener(l); bBar.setOnSeekBarChangeListener(l)
        hexInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (updating) return
                val raw = s?.toString()?.trim() ?: return
                val norm = if (raw.startsWith("#")) raw else "#$raw"
                if (norm.length == 7) runCatching { Color.parseColor(norm) }.getOrNull()?.let { applyColor(it, false, true) }
            }
        })

        AlertDialog.Builder(this)
            .setTitle(R.string.wp_joystick_custom_color_pick)
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                AppPrefs.getInstance().internal.wpJoystickCustomColor.setValue(pickedColor)
                AppPrefs.getInstance().keyboard.wpJoystickColor.setValue(WpJoystickColorMode.Custom)
                refreshDynamicUi()
                Toast.makeText(this, WpL10n.t(this, "已应用自定义摇杆颜色", "Custom pointing-stick color applied"), Toast.LENGTH_SHORT).show()
            }
            .show()
    }
}
