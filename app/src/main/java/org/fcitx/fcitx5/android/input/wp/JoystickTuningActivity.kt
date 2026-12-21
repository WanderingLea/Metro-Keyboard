/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * AMOLED pure-black WP Metro visual live-tuning screen for W10M pointing stick:
 * - Embeds the REAL TextKeyboard directly underneath (exact theme, font, margins & key layout)
 * - Grouped sliders (4 clean categories) with compact 18dp pure-white wireframe legend icons
 * - Live drag-to-place anchor with magnetic key-corner snapping & real-time trigger/arrow overlay
 * - Built-in live typing & joystick test EditText so users can summon the real IME and test right here
 */
package org.fcitx.fcitx5.android.input.wp

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.keyboard.TextKeyboard
import kotlin.math.hypot
import kotlin.math.roundToInt

class JoystickTuningActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var previewView: JoystickTuningOverlayView

    private lateinit var touchLabel: TextView
    private lateinit var arrowDistLabel: TextView
    private lateinit var stage2ExtraLabel: TextView
    private lateinit var arrowSizeLabel: TextView
    private lateinit var arrowStrokeLabel: TextView
    private lateinit var arrowCornerLabel: TextView
    private lateinit var haloLabel: TextView
    private lateinit var dotLabel: TextView
    private lateinit var scaleLabel: TextView
    private lateinit var animLabel: TextView

    private lateinit var touchBar: WpMetroSlider
    private lateinit var arrowDistBar: WpMetroSlider
    private lateinit var stage2ExtraBar: WpMetroSlider
    private lateinit var arrowSizeBar: WpMetroSlider
    private lateinit var arrowStrokeBar: WpMetroSlider
    private lateinit var arrowCornerBar: WpMetroSlider
    private lateinit var arrowOutlineCheck: CheckBox
    private lateinit var haloBar: WpMetroSlider
    private lateinit var dotBar: WpMetroSlider
    private lateinit var scaleBar: WpMetroSlider
    private lateinit var customAnimCheck: CheckBox
    private lateinit var animBar: WpMetroSlider
    private lateinit var animContainer: LinearLayout
    private lateinit var snapCheck: CheckBox

    private var isLandscape = false

    private enum class LegendGlyph {
        TOUCH_RADIUS,
        HALO_RING,
        CENTER_DOT,
        SCALE_SIZE,
        ARROW_DISTANCE,
        STAGE2_DOUBLE_ARROW,
        ARROW_SIZE,
        ARROW_STROKE,
        ARROW_CORNER,
        ANIM_PULSE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        )
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val prefs = AppPrefs.getInstance()
        val kbd = prefs.keyboard
        val internal = prefs.internal
        val theme = ThemeManager.activeTheme
        val accentColor = WpMetroStyle.currentAccent()
        val dotColor = WpJoystickColorMode.resolveDotColor(
            theme,
            kbd.wpJoystickColor.getValue(),
            internal.wpJoystickCustomColor.getValue()
        )

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(0, dp(if (isLandscape) 8 else 28), 0, 0)
            isFocusableInTouchMode = true
            requestFocus()
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.BLACK)
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(10))
        }

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun tr(zh: String, en: String) = WpL10n.t(this, zh, en)
        val title = TextView(this).apply {
            text = tr("摇杆可视化调校", "Pointing Stick Tuning")
            textSize = if (isLandscape) 19f else 24f
            setTextColor(Color.WHITE)
            typeface = WpMetroFonts.light(this@JoystickTuningActivity)
        }
        titleRow.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        snapCheck = CheckBox(this).apply {
            text = tr("边角吸附", "Snap corners")
            isChecked = true
            typeface = WpMetroFonts.regular(this@JoystickTuningActivity)
            setTextColor(0xFFCCCCCC.toInt())
        }
        titleRow.addView(snapCheck)
        controls.addView(titleRow)

        controls.addView(View(this).apply {
            setBackgroundColor(accentColor)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2)).apply {
            topMargin = dp(4)
            bottomMargin = dp(6)
        })

        // Built-in live typing & joystick test box: tapping summons the real IME keyboard immediately
        val testBox = EditText(this).apply {
            setText(tr(
                "Windows Phone 10 键盘实测输入框\n点此呼出真实键盘，直接打字或拖动小红点测试手感。",
                "Live keyboard test box\nTap here to summon the real keyboard and test typing or the pointing stick."
            ))
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF777777.toInt())
            hint = tr("点击此处呼出真实键盘测试打字与小红点...", "Tap here to test the live keyboard...")
            textSize = 13.5f
            maxLines = 2
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF101010.toInt())
                setStroke(dp(1), 0xFF444444.toInt())
            }
            setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    persistCurrentSettings(silent = true)
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
                }
            }
            setOnClickListener { v ->
                persistCurrentSettings(silent = true)
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
            }
        }
        controls.addView(testBox, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(4) })

        statusText = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFFAAAAAA.toInt())
            setPadding(0, dp(2), 0, dp(6))
        }
        controls.addView(statusText)

        fun addGroupHeader(groupTitle: String, topMarginDp: Int = 10) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(topMarginDp), 0, dp(4))
            }
            row.addView(View(this).apply {
                setBackgroundColor(accentColor)
            }, LinearLayout.LayoutParams(dp(3), dp(12)).apply { marginEnd = dp(8) })
            row.addView(TextView(this).apply {
                text = groupTitle
                textSize = 12.5f
                typeface = WpMetroFonts.semibold(this@JoystickTuningActivity)
                setTextColor(accentColor)
                letterSpacing = 0.04f
            })
            controls.addView(row)
        }

        fun addSlider(
            glyph: LegendGlyph,
            minVal: Int,
            maxVal: Int,
            initialVal: Int,
            parent: LinearLayout = controls,
            onUpdate: (Int) -> Unit
        ): Pair<TextView, WpMetroSlider> {
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val icon = TuningGlyphView(this, glyph, accentColor)
            headerRow.addView(icon, LinearLayout.LayoutParams(dp(18), dp(18)).apply {
                marginEnd = dp(8)
            })
            val label = TextView(this).apply {
                textSize = 13f
                typeface = WpMetroFonts.regular(this@JoystickTuningActivity)
                setTextColor(Color.WHITE)
            }
            headerRow.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val span = (maxVal - minVal).coerceAtLeast(1)
            val bar = WpMetroSlider(this, accentColor).apply {
                value = ((initialVal - minVal).toFloat() / span).coerceIn(0f, 1f)
                onValueChanged = { frac ->
                    onUpdate((minVal + (frac * span).roundToInt()).coerceIn(minVal, maxVal))
                }
                onValueCommitted = {
                    persistCurrentSettings(silent = true)
                }
            }
            parent.addView(headerRow)
            parent.addView(bar, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(3) })
            return label to bar
        }

        val initTouch = kbd.wpJoystickTouchRadius.getValue()
        val initArrowDist = kbd.wpJoystickArrowDistance.getValue()
        val initStage2Extra = kbd.wpJoystickStage2Extra.getValue()
        val initArrowSize = kbd.wpJoystickArrowSize.getValue()
        val initArrowStroke = kbd.wpJoystickArrowStroke.getValue()
        val initArrowCorner = kbd.wpJoystickArrowCornerRadius.getValue()
        val initArrowOutline = kbd.wpJoystickArrowOutline.getValue()
        val initHalo = kbd.wpJoystickHaloRadius.getValue()
        val initDot = kbd.wpJoystickDotRadius.getValue()
        val initScale = if (isLandscape) {
            kbd.wpJoystickScaleLandscape.getValue()
        } else {
            kbd.wpJoystickScalePortrait.getValue()
        }
        val initAnimCustom = kbd.wpJoystickAnimMode.getValue() == WpJoystickAnimMode.Custom
        val initAnimMs = kbd.wpJoystickAnimDuration.getValue()

        // === Group 1: 触发与定位 ===
        addGroupHeader(tr("1. 触发与定位", "1. Trigger & Positioning"), topMarginDp = 4)
        val (tl, tb) = addSlider(LegendGlyph.TOUCH_RADIUS, 25, 75, initTouch) { v ->
            previewView.touchPct = v
            refreshLabels()
        }
        touchLabel = tl; touchBar = tb

        // === Group 2: 圆点与尺寸 ===
        addGroupHeader(tr("2. 圆点与尺寸", "2. Dot & Size"), topMarginDp = 8)
        val (hl, hb) = addSlider(LegendGlyph.HALO_RING, 22, 48, initHalo) { v ->
            previewView.haloPct = v
            refreshLabels()
        }
        haloLabel = hl; haloBar = hb

        val (dl, db) = addSlider(LegendGlyph.CENTER_DOT, 7, 20, initDot) { v ->
            previewView.dotPct = v
            refreshLabels()
        }
        dotLabel = dl; dotBar = db

        val (sl, sb) = addSlider(LegendGlyph.SCALE_SIZE, 50, 150, initScale) { v ->
            previewView.scalePct = v
            refreshLabels()
        }
        scaleLabel = sl; scaleBar = sb

        // === Group 3: 四向箭头与二段加速 ===
        addGroupHeader(tr("3. 四向箭头与二段加速", "3. 4-Way Arrows & Stage-2"), topMarginDp = 8)
        val (adl, adb) = addSlider(LegendGlyph.ARROW_DISTANCE, 24, 80, initArrowDist) { v ->
            previewView.arrowDistanceDp = v
            refreshLabels()
        }
        arrowDistLabel = adl; arrowDistBar = adb

        val (s2l, s2b) = addSlider(LegendGlyph.STAGE2_DOUBLE_ARROW, 4, 44, initStage2Extra) { v ->
            previewView.stage2ExtraDp = v
            refreshLabels()
        }
        stage2ExtraLabel = s2l; stage2ExtraBar = s2b

        val (asl, asb) = addSlider(LegendGlyph.ARROW_SIZE, 6, 24, initArrowSize) { v ->
            previewView.arrowSizeDp = v
            refreshLabels()
        }
        arrowSizeLabel = asl; arrowSizeBar = asb

        val (astl, astb) = addSlider(LegendGlyph.ARROW_STROKE, 10, 60, initArrowStroke) { v ->
            previewView.arrowStrokeTenthsDp = v
            refreshLabels()
        }
        arrowStrokeLabel = astl; arrowStrokeBar = astb

        val (acl, acb) = addSlider(LegendGlyph.ARROW_CORNER, 0, 40, initArrowCorner) { v ->
            previewView.arrowCornerTenthsDp = v
            refreshLabels()
        }
        arrowCornerLabel = acl; arrowCornerBar = acb

        arrowOutlineCheck = CheckBox(this).apply {
            text = tr("滑动箭头外描边（关闭为纯平线框）", "Arrow outer outline (off = flat wireframe)")
            isChecked = initArrowOutline
            typeface = WpMetroFonts.regular(this@JoystickTuningActivity)
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, checked ->
                previewView.arrowOutlineEnabled = checked
                persistCurrentSettings(silent = true)
            }
        }
        controls.addView(arrowOutlineCheck, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(2) })

        // === Group 4: 呼出动画 ===
        addGroupHeader(tr("4. 呼出动画", "4. Burst Animation"), topMarginDp = 8)
        val animRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(2))
        }
        customAnimCheck = CheckBox(this).apply {
            text = tr("自定义箭头呼出动画时长", "Custom arrow burst duration")
            isChecked = initAnimCustom
            typeface = WpMetroFonts.regular(this@JoystickTuningActivity)
            setTextColor(Color.WHITE)
        }
        animRow.addView(customAnimCheck, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val replayBtn = WpMetroViews.button(this, tr("重播呼出", "Replay"), filled = false, accent = accentColor) {
            previewView.replayArrowBurst()
        }
        animRow.addView(replayBtn)
        controls.addView(animRow)

        animContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (initAnimCustom) View.VISIBLE else View.GONE
        }
        val (al, ab) = addSlider(LegendGlyph.ANIM_PULSE, 0, 500, initAnimMs, parent = animContainer) { v ->
            previewView.animDurationMs = v.toLong()
            refreshLabels()
        }
        animLabel = al; animBar = ab
        controls.addView(animContainer)

        customAnimCheck.setOnCheckedChangeListener { _, checked ->
            previewView.useCustomAnimDuration = checked
            animContainer.visibility = if (checked) View.VISIBLE else View.GONE
            refreshLabels()
            previewView.replayArrowBurst()
            persistCurrentSettings(silent = true)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(8), 0, dp(4))
        }
        val resetBtn = WpMetroViews.button(this, tr("恢复默认", "Reset"), filled = false, accent = accentColor) {
            previewView.anchorX = 0.25f
            previewView.anchorY = 0.75f
            previewView.snappedLabel = tr("Z / X / 表情 / 逗号 交界", "Z / X / Emoji / Comma cross")
            touchBar.value = (48 - 25) / 50f
            arrowDistBar.value = (40 - 24) / 56f
            stage2ExtraBar.value = (18 - 4) / 40f
            arrowSizeBar.value = (12 - 6) / 18f
            arrowStrokeBar.value = (27 - 10) / 50f
            arrowCornerBar.value = 12 / 40f
            arrowOutlineCheck.isChecked = false
            haloBar.value = (36 - 22) / 26f
            dotBar.value = (11 - 7) / 13f
            val defScale = if (isLandscape) 68 else 100
            scaleBar.value = (defScale - 50) / 100f
            customAnimCheck.isChecked = false
            animBar.value = 165 / 500f
            previewView.touchPct = 48
            previewView.arrowDistanceDp = 40
            previewView.stage2ExtraDp = 18
            previewView.arrowSizeDp = 12
            previewView.arrowStrokeTenthsDp = 27
            previewView.arrowCornerTenthsDp = 12
            previewView.arrowOutlineEnabled = false
            previewView.haloPct = 36
            previewView.dotPct = 11
            previewView.scalePct = defScale
            previewView.useCustomAnimDuration = false
            previewView.animDurationMs = CaretArrowOverlayView.DEFAULT_APPEAR_DURATION_MS
            previewView.replayArrowBurst()
            refreshLabels()
            persistCurrentSettings(silent = true)
        }
        btnRow.addView(resetBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(10) })

        val saveBtn = WpMetroViews.button(this, tr("保存并应用", "Save & Apply"), filled = true, accent = accentColor) {
            persistCurrentSettings(silent = false)
            finish()
        }
        btnRow.addView(saveBtn)
        controls.addView(btnRow)

        scroll.addView(controls)
        outer.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // === Real TextKeyboard embedded directly at the bottom + live transparent tuning overlay ===
        val kbdHeightPct = if (isLandscape) {
            kbd.keyboardHeightPercentLandscape.getValue().coerceIn(32, 56)
        } else {
            kbd.keyboardHeightPercent.getValue().coerceIn(24, 46)
        }
        val kbdHeightPx = (resources.displayMetrics.heightPixels * kbdHeightPct / 100f).roundToInt()

        val realKeyboard = TextKeyboard(this, theme).apply {
            setBackgroundColor(theme.keyboardColor)
            setInternalJoystickHidden(true)
            setPreviewSpaceLabel(tr("< 拼音 >", "< English >"))
        }

        previewView = JoystickTuningOverlayView(
            context = this,
            theme = theme,
            dotColor = dotColor,
            isLandscape = isLandscape
        ).apply {
            anchorX = (internal.wpJoystickAnchorX.getValue() / 1000f).coerceIn(0.05f, 0.95f)
            anchorY = (internal.wpJoystickAnchorY.getValue() / 1000f).coerceIn(0.08f, 0.94f)
            touchPct = initTouch
            arrowDistanceDp = initArrowDist
            stage2ExtraDp = initStage2Extra
            arrowSizeDp = initArrowSize
            arrowStrokeTenthsDp = initArrowStroke
            arrowCornerTenthsDp = initArrowCorner
            arrowOutlineEnabled = initArrowOutline
            haloPct = initHalo
            dotPct = initDot
            scalePct = initScale
            useCustomAnimDuration = initAnimCustom
            animDurationMs = initAnimMs.toLong()
            snapEnabled = true
            onAnchorChanged = { refreshLabels() }
            onAnchorCommitted = { persistCurrentSettings(silent = true) }
            detectInitialSnapLabel()
        }

        snapCheck.setOnCheckedChangeListener { _, checked ->
            previewView.snapEnabled = checked
            previewView.invalidate()
        }

        val liveDeck = FrameLayout(this).apply {
            setBackgroundColor(theme.keyboardColor)
            addView(realKeyboard, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
            addView(previewView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }

        outer.addView(liveDeck, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, kbdHeightPx
        ))

        setContentView(outer)
        refreshLabels()
    }

    private fun persistCurrentSettings(silent: Boolean) {
        if (!::previewView.isInitialized) return
        val prefs = AppPrefs.getInstance()
        val kbd = prefs.keyboard
        val internal = prefs.internal
        internal.wpJoystickAnchorX.setValue((previewView.anchorX * 1000f).roundToInt().coerceIn(50, 950))
        internal.wpJoystickAnchorY.setValue((previewView.anchorY * 1000f).roundToInt().coerceIn(80, 940))
        kbd.wpJoystickTouchRadius.setValue(previewView.touchPct)
        kbd.wpJoystickArrowDistance.setValue(previewView.arrowDistanceDp)
        kbd.wpJoystickStage2Extra.setValue(previewView.stage2ExtraDp)
        kbd.wpJoystickArrowSize.setValue(previewView.arrowSizeDp)
        kbd.wpJoystickArrowStroke.setValue(previewView.arrowStrokeTenthsDp)
        kbd.wpJoystickArrowCornerRadius.setValue(previewView.arrowCornerTenthsDp)
        kbd.wpJoystickArrowOutline.setValue(previewView.arrowOutlineEnabled)
        kbd.wpJoystickHaloRadius.setValue(previewView.haloPct)
        kbd.wpJoystickDotRadius.setValue(previewView.dotPct)
        if (isLandscape) {
            kbd.wpJoystickScaleLandscape.setValue(previewView.scalePct)
        } else {
            kbd.wpJoystickScalePortrait.setValue(previewView.scalePct)
        }
        kbd.wpJoystickAnimMode.setValue(
            if (previewView.useCustomAnimDuration) WpJoystickAnimMode.Custom else WpJoystickAnimMode.Default
        )
        kbd.wpJoystickAnimDuration.setValue(previewView.animDurationMs.toInt().coerceIn(0, 500))
        if (!silent) {
            Toast.makeText(this, WpL10n.t(this, "已保存摇杆锚点、触发范围与箭头设置", "Pointing-stick tuning saved"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshLabels() {
        fun tr(zh: String, en: String) = WpL10n.t(this, zh, en)
        val ax = (previewView.anchorX * 100f).roundToInt()
        val ay = (previewView.anchorY * 100f).roundToInt()
        val snapDesc = previewView.snappedLabel?.let { tr("已吸附：$it", "Snapped: $it") } ?: tr("自由位置", "Free position")
        statusText.text = tr(
            "拖动下方真实键盘上的小红点调整锚点 · $snapDesc ($ax%, $ay%)",
            "Drag the dot on the live keyboard below · $snapDesc ($ax%, $ay%)"
        )

        touchLabel.text = tr("触发范围半径（内圈红虚线）：${previewView.touchPct}%", "Touch radius (inner red dashed): ${previewView.touchPct}%")
        arrowDistLabel.text = tr("四向箭头弹出距离：${previewView.arrowDistanceDp} dp", "Arrow ring distance: ${previewView.arrowDistanceDp} dp")
        stage2ExtraLabel.text = tr("双箭头触发阈值（外侧蓝虚线）：+${previewView.stage2ExtraDp} dp", "Stage-2 threshold (outer blue dashed): +${previewView.stage2ExtraDp} dp")
        arrowSizeLabel.text = tr("滑动箭头大小：${previewView.arrowSizeDp} dp", "Arrow size: ${previewView.arrowSizeDp} dp")
        arrowStrokeLabel.text = tr(
            String.format("滑动箭头线宽：%.1f dp", previewView.arrowStrokeTenthsDp / 10f),
            String.format("Arrow stroke width: %.1f dp", previewView.arrowStrokeTenthsDp / 10f)
        )
        arrowCornerLabel.text = if (previewView.arrowCornerTenthsDp == 0) {
            tr("滑动箭头圆角：0.0 dp（直角）", "Arrow corner radius: 0.0 dp (sharp)")
        } else {
            tr(
                String.format("滑动箭头圆角：%.1f dp", previewView.arrowCornerTenthsDp / 10f),
                String.format("Arrow corner radius: %.1f dp", previewView.arrowCornerTenthsDp / 10f)
            )
        }
        haloLabel.text = tr("外圈凹槽半径：${previewView.haloPct}%", "Halo ring radius: ${previewView.haloPct}%")
        dotLabel.text = tr("中心圆点半径：${previewView.dotPct}%", "Center dot radius: ${previewView.dotPct}%")
        val modeTag = if (isLandscape) tr("横屏", "Landscape") else tr("竖屏", "Portrait")
        scaleLabel.text = tr("摇杆整体大小（$modeTag）：${previewView.scalePct}%", "Overall scale ($modeTag): ${previewView.scalePct}%")
        animLabel.text = tr("自定义呼出动画时长：${previewView.animDurationMs} ms", "Custom burst duration: ${previewView.animDurationMs} ms")
    }

    /**
     * Compact 18x18dp pure-white wireframe legend icon drawn before each slider so the user
     * can tell at a glance which visual geometry parameter the slider controls.
     */
    @SuppressLint("ViewConstructor")
    private class TuningGlyphView(
        context: Context,
        private val glyph: LegendGlyph,
        private val accent: Int
    ) : View(context) {
        private val d = resources.displayMetrics.density
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 1.4f * d
            strokeCap = Paint.Cap.SQUARE
            strokeJoin = Paint.Join.MITER
        }
        private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = 1.4f * d
            strokeCap = Paint.Cap.SQUARE
            strokeJoin = Paint.Join.MITER
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val accentFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accent
        }
        private val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xFFFF6655.toInt()
            strokeWidth = 1.3f * d
            pathEffect = DashPathEffect(floatArrayOf(2.4f * d, 2.0f * d), 0f)
        }
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.42f

            when (glyph) {
                LegendGlyph.TOUCH_RADIUS -> {
                    canvas.drawCircle(cx, cy, r, dashedPaint)
                    canvas.drawCircle(cx, cy, r * 0.28f, accentFill)
                }
                LegendGlyph.HALO_RING -> {
                    canvas.drawCircle(cx, cy, r * 0.92f, strokePaint)
                    canvas.drawCircle(cx, cy, r * 0.26f, fillPaint)
                }
                LegendGlyph.CENTER_DOT -> {
                    strokePaint.alpha = 110
                    canvas.drawCircle(cx, cy, r * 0.92f, strokePaint)
                    strokePaint.alpha = 255
                    canvas.drawCircle(cx, cy, r * 0.46f, accentFill)
                }
                LegendGlyph.SCALE_SIZE -> {
                    // Diagonal resize arrows
                    canvas.drawLine(cx - r * 0.7f, cy + r * 0.7f, cx + r * 0.7f, cy - r * 0.7f, strokePaint)
                    path.reset()
                    path.moveTo(cx + r * 0.15f, cy - r * 0.7f)
                    path.lineTo(cx + r * 0.7f, cy - r * 0.7f)
                    path.lineTo(cx + r * 0.7f, cy - r * 0.15f)
                    canvas.drawPath(path, strokePaint)
                    path.reset()
                    path.moveTo(cx - r * 0.15f, cy + r * 0.7f)
                    path.lineTo(cx - r * 0.7f, cy + r * 0.7f)
                    path.lineTo(cx - r * 0.7f, cy + r * 0.15f)
                    canvas.drawPath(path, strokePaint)
                }
                LegendGlyph.ARROW_DISTANCE -> {
                    canvas.drawCircle(cx - r * 0.55f, cy, r * 0.22f, accentFill)
                    canvas.drawLine(cx - r * 0.25f, cy, cx + r * 0.45f, cy, accentPaint)
                    path.reset()
                    path.moveTo(cx + r * 0.2f, cy - r * 0.48f)
                    path.lineTo(cx + r * 0.75f, cy)
                    path.lineTo(cx + r * 0.2f, cy + r * 0.48f)
                    canvas.drawPath(path, strokePaint)
                }
                LegendGlyph.STAGE2_DOUBLE_ARROW -> {
                    path.reset()
                    path.moveTo(cx - r * 0.65f, cy - r * 0.5f)
                    path.lineTo(cx - r * 0.1f, cy)
                    path.lineTo(cx - r * 0.65f, cy + r * 0.5f)
                    canvas.drawPath(path, strokePaint)
                    path.reset()
                    path.moveTo(cx + r * 0.05f, cy - r * 0.5f)
                    path.lineTo(cx + r * 0.65f, cy)
                    path.lineTo(cx + r * 0.05f, cy + r * 0.5f)
                    canvas.drawPath(path, accentPaint)
                }
                LegendGlyph.ARROW_SIZE -> {
                    path.reset()
                    path.moveTo(cx - r * 0.45f, cy - r * 0.72f)
                    path.lineTo(cx + r * 0.52f, cy)
                    path.lineTo(cx - r * 0.45f, cy + r * 0.72f)
                    canvas.drawPath(path, strokePaint)
                }
                LegendGlyph.ARROW_STROKE -> {
                    val saved = strokePaint.strokeWidth
                    strokePaint.strokeWidth = 2.8f * d
                    path.reset()
                    path.moveTo(cx - r * 0.4f, cy - r * 0.58f)
                    path.lineTo(cx + r * 0.48f, cy)
                    path.lineTo(cx - r * 0.4f, cy + r * 0.58f)
                    canvas.drawPath(path, strokePaint)
                    strokePaint.strokeWidth = saved
                }
                LegendGlyph.ARROW_CORNER -> {
                    val savedEffect = strokePaint.pathEffect
                    strokePaint.pathEffect = CornerPathEffect(3.5f * d)
                    path.reset()
                    path.moveTo(cx - r * 0.5f, cy - r * 0.62f)
                    path.lineTo(cx + r * 0.55f, cy)
                    path.lineTo(cx - r * 0.5f, cy + r * 0.62f)
                    canvas.drawPath(path, strokePaint)
                    strokePaint.pathEffect = savedEffect
                }
                LegendGlyph.ANIM_PULSE -> {
                    canvas.drawCircle(cx, cy, r * 0.25f, accentFill)
                    strokePaint.alpha = 190
                    canvas.drawCircle(cx, cy, r * 0.6f, strokePaint)
                    strokePaint.alpha = 100
                    canvas.drawCircle(cx, cy, r * 0.95f, strokePaint)
                    strokePaint.alpha = 255
                }
            }
        }
    }

    private data class SnapPoint(
        val x: Float,
        val y: Float,
        val label: String
    )

    /**
     * Transparent interactive overlay placed directly over the real TextKeyboard.
     * Renders magnetic snap points, trigger circle, Stage-2 overshoot ring, pointing stick dot,
     * and stationary 4-way + outer double-arrow preview with live pop-out animation.
     */
    @SuppressLint("ViewConstructor")
    private class JoystickTuningOverlayView(
        context: Context,
        private val theme: Theme,
        private val dotColor: Int,
        private val isLandscape: Boolean
    ) : View(context) {

        var anchorX: Float = 0.25f
        var anchorY: Float = 0.75f
        var touchPct: Int = 48
            set(value) { field = value; invalidate() }
        var arrowDistanceDp: Int = 40
            set(value) { field = value; invalidate() }
        var stage2ExtraDp: Int = 18
            set(value) { field = value; invalidate() }
        var arrowSizeDp: Int = 12
            set(value) { field = value; invalidate() }
        var arrowStrokeTenthsDp: Int = 27
            set(value) { field = value; invalidate() }
        var arrowCornerTenthsDp: Int = 12
            set(value) { field = value; invalidate() }
        var arrowOutlineEnabled: Boolean = false
            set(value) { field = value; invalidate() }
        var haloPct: Int = 36
            set(value) { field = value; invalidate() }
        var dotPct: Int = 11
            set(value) { field = value; invalidate() }
        var scalePct: Int = 100
            set(value) { field = value; invalidate() }
        var useCustomAnimDuration: Boolean = false
        var animDurationMs: Long = CaretArrowOverlayView.DEFAULT_APPEAR_DURATION_MS
        var snapEnabled: Boolean = true
        var snappedLabel: String? = null
        var onAnchorChanged: (() -> Unit)? = null
        var onAnchorCommitted: (() -> Unit)? = null

        private var dragging = false
        private var lastSnapId: String? = null
        private var burstStartMs = 0L
        private var bursting = false

        private val burstTick = object : Runnable {
            override fun run() {
                val dur = effectiveAnimDurationMs()
                if (!bursting || dur <= 0L || (SystemClock.uptimeMillis() - burstStartMs) >= dur) {
                    bursting = false
                    invalidate()
                } else {
                    invalidate()
                    postOnAnimation(this)
                }
            }
        }

        private fun effectiveAnimDurationMs(): Long =
            if (useCustomAnimDuration) animDurationMs.coerceIn(0L, 500L)
            else CaretArrowOverlayView.DEFAULT_APPEAR_DURATION_MS

        fun replayArrowBurst() {
            removeCallbacks(burstTick)
            val dur = effectiveAnimDurationMs()
            if (dur <= 0L) {
                bursting = false
                invalidate()
                return
            }
            burstStartMs = SystemClock.uptimeMillis()
            bursting = true
            invalidate()
            postOnAnimation(burstTick)
        }

        private val density = resources.displayMetrics.density

        private val snapPoints: List<SnapPoint> = buildList {
            // Exact bottom-row & 4-way intersections matching TextKeyboard layout:
            // Row 2: [Shift 0.15][Z 0.10][X 0.10][C 0.10][V 0.10][B 0.10][N 0.10][M 0.10][⌫ 0.15]
            // Row 3: [&123 0.15][☺ 0.10][, 0.09][Space 0.32][. 0.09][↵ 0.25]
            add(SnapPoint(0.25f, 0.75f, WpL10n.t(context, "Z / X / 表情 / 逗号 四键交界", "Z / X / Emoji / Comma cross")))
            add(SnapPoint(0.15f, 0.75f, WpL10n.t(context, "Shift / Z / &123 / 表情 四键交界", "Shift / Z / &123 / Emoji cross")))
            add(SnapPoint(0.34f, 0.75f, WpL10n.t(context, "逗号 / 空格 交界", "Comma / Space seam")))
            add(SnapPoint(0.66f, 0.75f, WpL10n.t(context, "空格 / 句号 交界", "Space / Period seam")))
            add(SnapPoint(0.75f, 0.75f, WpL10n.t(context, "N / M / 句号 / 回车 四键交界", "N / M / Period / Enter cross")))
            add(SnapPoint(0.85f, 0.75f, WpL10n.t(context, "M / 退格 交界", "M / Backspace seam")))
            listOf(
                0.35f to "X / C",
                0.45f to "C / V",
                0.55f to "V / B",
                0.65f to "B / N"
            ).forEach { (x, name) ->
                add(SnapPoint(x, 0.75f, WpL10n.t(context, "$name 边角", "$name corner")))
            }
            listOf(0.15f, 0.25f, 0.35f, 0.45f, 0.55f, 0.65f, 0.75f, 0.85f).forEach { x ->
                add(SnapPoint(x, 0.50f, WpL10n.t(context, "中排按键交界", "Middle row seam")))
            }
            listOf(0.10f, 0.20f, 0.30f, 0.40f, 0.50f, 0.60f, 0.70f, 0.80f, 0.90f).forEach { x ->
                add(SnapPoint(x, 0.25f, WpL10n.t(context, "上排按键交界", "Top row seam")))
            }
        }

        private val snapDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            style = Paint.Style.FILL
        }
        private val snapActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF00E5FF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        private val touchFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ColorUtils.setAlphaComponent(dotColor, 54)
        }
        private val touchStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            color = ColorUtils.setAlphaComponent(dotColor, 225)
            pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
        }
        private val stage2RingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            color = 0xCC00B7FF.toInt()
            pathEffect = DashPathEffect(floatArrayOf(5f * density, 4f * density), 0f)
        }
        private val arrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = if (theme.isDark) 0xD8000000.toInt() else 0xD8FFFFFF.toInt()
        }
        private val arrowPreviewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = if (theme.isDark) 0xE6FFFFFF.toInt() else 0xD8202020.toInt()
        }
        private val doubleArrowPreviewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = ColorUtils.setAlphaComponent(dotColor, 225)
        }
        private val haloFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = theme.keyboardColor
        }
        private val haloRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
            color = ColorUtils.setAlphaComponent(theme.keyTextColor, 85)
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = dotColor
        }
        private val arrowPath = Path()

        fun detectInitialSnapLabel() {
            snappedLabel = snapPoints.firstOrNull {
                hypot((it.x - anchorX).toDouble(), (it.y - anchorY).toDouble()) < 0.015
            }?.label
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val rowH = h / 4f

            // Magnetic snap points shown lightly over the real keyboard corners
            if (snapEnabled) {
                for (sp in snapPoints) {
                    val sx = sp.x * w
                    val sy = sp.y * h
                    val isCurrent = snappedLabel == sp.label &&
                        hypot((sp.x - anchorX).toDouble(), (sp.y - anchorY).toDouble()) < 0.015
                    canvas.drawCircle(sx, sy, (if (dragging) 3.5f else 2.4f) * density, snapDotPaint)
                    if (isCurrent) {
                        canvas.drawCircle(sx, sy, 8f * density, snapActivePaint)
                    }
                }
            }

            // Compute exact same geometry as TextKeyboard.onLayout
            val baseMetric = if (isLandscape) {
                minOf(w / 10f, rowH * 0.86f)
            } else {
                minOf(w / 10f, rowH * 0.92f)
            }
            val metric = baseMetric * (scalePct / 100f)
            val haloR = metric * (haloPct / 100f)
            val dotR = metric * (dotPct / 100f)
            val touchR = maxOf(haloR + 3f * density, metric * (touchPct / 100f))

            val cx = anchorX * w
            val cy = anchorY * h

            // Trigger area circle (red/dot-color dashed)
            canvas.drawCircle(cx, cy, touchR, touchFillPaint)
            canvas.drawCircle(cx, cy, touchR, touchStrokePaint)

            // 4-way pop-out arrows & outer Stage-2 double-arrow preview
            val burstT = if (bursting) {
                val dur = effectiveAnimDurationMs().coerceAtLeast(1L).toFloat()
                val raw = ((SystemClock.uptimeMillis() - burstStartMs) / dur).coerceIn(0f, 1f)
                val inv = 1f - raw
                1f - inv * inv * inv
            } else {
                1f
            }

            val ringPx = maxOf(haloR + 12f * density, arrowDistanceDp * density)
            val stage2RingPx = ringPx + stage2ExtraDp * density
            canvas.drawCircle(cx, cy, stage2RingPx, stage2RingPaint)

            val arm = arrowSizeDp.coerceIn(6, 24) * density
            val strokePx = (arrowStrokeTenthsDp.coerceIn(10, 60) / 10f) * density
            val cornerPx = (arrowCornerTenthsDp.coerceIn(0, 40) / 10f) * density
            val effect = if (cornerPx > 0.25f) CornerPathEffect(cornerPx) else null
            arrowPreviewPaint.strokeWidth = strokePx
            arrowPreviewPaint.pathEffect = effect
            doubleArrowPreviewPaint.strokeWidth = strokePx
            doubleArrowPreviewPaint.pathEffect = effect
            arrowOutlinePaint.strokeWidth = strokePx + 2.4f * density
            arrowOutlinePaint.pathEffect = effect

            val curDist = ringPx * burstT
            val alpha = (230 * burstT).roundToInt().coerceIn(0, 230)
            arrowPreviewPaint.alpha = alpha
            arrowOutlinePaint.alpha = if (arrowOutlineEnabled) (190 * burstT).roundToInt().coerceIn(0, 190) else 0

            val dirs = arrayOf(1f to 0f, -1f to 0f, 0f to -1f, 0f to 1f)
            for ((dx, dy) in dirs) {
                val tx = cx + dx * curDist
                val ty = cy + dy * curDist
                drawPreviewChevron(canvas, tx, ty, dx, dy, arm, arrowPreviewPaint)
            }
            // Preview outer Stage-2 double arrow on the right direction
            if (burstT > 0.9f) {
                val gap = maxOf(arm * 0.85f, strokePx * 2.2f)
                drawPreviewChevron(canvas, cx + ringPx + gap, cy, 1f, 0f, arm, doubleArrowPreviewPaint)
            }

            // Pointing stick halo & center dot
            canvas.drawCircle(cx, cy, haloR, haloFillPaint)
            canvas.drawCircle(cx, cy, haloR, haloRimPaint)
            canvas.drawCircle(cx, cy, dotR, dotPaint)
        }

        private fun drawPreviewChevron(
            canvas: Canvas,
            tipX: Float,
            tipY: Float,
            dx: Float,
            dy: Float,
            arm: Float,
            paint: Paint
        ) {
            val bx = -dx
            val by = -dy
            val px = -dy
            val py = dx
            val leg = arm * 0.72f
            arrowPath.reset()
            arrowPath.moveTo(tipX + bx * leg + px * leg, tipY + by * leg + py * leg)
            arrowPath.lineTo(tipX, tipY)
            arrowPath.lineTo(tipX + bx * leg - px * leg, tipY + by * leg - py * leg)
            if (arrowOutlineEnabled) {
                canvas.drawPath(arrowPath, arrowOutlinePaint)
            }
            canvas.drawPath(arrowPath, paint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val w = width.toFloat().coerceAtLeast(1f)
            val h = height.toFloat().coerceAtLeast(1f)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    updateAnchorFromTouch(event.x / w, event.y / h)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging) {
                        updateAnchorFromTouch(event.x / w, event.y / h)
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        dragging = false
                        parent?.requestDisallowInterceptTouchEvent(false)
                        invalidate()
                        onAnchorCommitted?.invoke()
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun updateAnchorFromTouch(rawX: Float, rawY: Float) {
            var nx = rawX.coerceIn(0.05f, 0.95f)
            var ny = rawY.coerceIn(0.08f, 0.94f)
            var snapped: SnapPoint? = null

            if (snapEnabled) {
                var bestDist = 0.048
                for (sp in snapPoints) {
                    val dist = hypot((sp.x - nx).toDouble(), (sp.y - ny).toDouble())
                    if (dist < bestDist) {
                        bestDist = dist
                        snapped = sp
                    }
                }
                if (snapped != null) {
                    nx = snapped.x
                    ny = snapped.y
                }
            }

            anchorX = nx
            anchorY = ny
            snappedLabel = snapped?.label
            val snapId = snapped?.let { "${it.x},${it.y}" }
            if (snapId != null && snapId != lastSnapId) {
                InputFeedbacks.hapticFeedback(this)
            }
            lastSnapId = snapId
            invalidate()
            onAnchorChanged?.invoke()
        }
    }
}
