/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * AMOLED pure-black WP Metro visual live-tuning screen for W10M pointing stick:
 * - True-to-life keyboard preview matching TextKeyboard vector icons, sub-labels & compact comma/smiley key
 * - Live drag-to-place anchor with magnetic key-corner snapping & real-time trigger/arrow-distance overlay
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
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import kotlin.math.hypot
import kotlin.math.roundToInt

class JoystickTuningActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var previewView: JoystickPreviewKeyboardView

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
    private lateinit var snapCheck: CheckBox

    private var isLandscape = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep IME hidden initially until the user taps the test EditText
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
            setPadding(0, dp(if (isLandscape) 10 else 30), 0, dp(8))
            isFocusableInTouchMode = true
            requestFocus()
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.BLACK)
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(4), dp(18), dp(8))
        }

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "摇杆锚点与触发范围"
            textSize = if (isLandscape) 20f else 26f
            setTextColor(Color.WHITE)
            typeface = WpMetroFonts.light(this@JoystickTuningActivity)
        }
        titleRow.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        snapCheck = CheckBox(this).apply {
            text = "边角吸附"
            isChecked = true
            typeface = WpMetroFonts.regular(this@JoystickTuningActivity)
            setTextColor(0xFFCCCCCC.toInt())
        }
        titleRow.addView(snapCheck)
        controls.addView(titleRow)

        // Crisp WP accent divider
        controls.addView(View(this).apply {
            setBackgroundColor(accentColor)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2)).apply {
            topMargin = dp(4)
            bottomMargin = dp(6)
        })

        // Built-in live typing & joystick test box: tapping summons the real IME keyboard immediately
        val testBox = EditText(this).apply {
            setText("Windows Phone 10 键盘实测输入框\n点此呼出真实键盘，直接打字或拖动小红点测试手感。")
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF777777.toInt())
            hint = "点击此处呼出真实键盘测试打字与小红点..."
            textSize = 14f
            maxLines = 2
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF101010.toInt())
                setStroke(dp(1), 0xFF555555.toInt())
            }
            setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    // Persist current live settings so the real IME opens with the exact parameters being tuned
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
        ).apply { bottomMargin = dp(6) })

        statusText = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFFAAAAAA.toInt())
            setPadding(0, dp(2), 0, dp(6))
        }
        controls.addView(statusText)

        fun addSlider(
            minVal: Int,
            maxVal: Int,
            initialVal: Int,
            onUpdate: (Int) -> Unit
        ): Pair<TextView, WpMetroSlider> {
            val label = TextView(this).apply {
                textSize = 13.5f
                typeface = WpMetroFonts.regular(this@JoystickTuningActivity)
                setTextColor(Color.WHITE)
            }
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
            controls.addView(label)
            controls.addView(bar, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(2) })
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

        val (tl, tb) = addSlider(25, 75, initTouch) { v ->
            previewView.touchPct = v
            refreshLabels()
        }
        touchLabel = tl; touchBar = tb

        val (adl, adb) = addSlider(24, 80, initArrowDist) { v ->
            previewView.arrowDistanceDp = v
            refreshLabels()
        }
        arrowDistLabel = adl; arrowDistBar = adb

        val (s2l, s2b) = addSlider(4, 44, initStage2Extra) { v ->
            previewView.stage2ExtraDp = v
            refreshLabels()
        }
        stage2ExtraLabel = s2l; stage2ExtraBar = s2b

        val (asl, asb) = addSlider(6, 24, initArrowSize) { v ->
            previewView.arrowSizeDp = v
            refreshLabels()
        }
        arrowSizeLabel = asl; arrowSizeBar = asb

        val (astl, astb) = addSlider(10, 60, initArrowStroke) { v ->
            previewView.arrowStrokeTenthsDp = v
            refreshLabels()
        }
        arrowStrokeLabel = astl; arrowStrokeBar = astb

        val (acl, acb) = addSlider(0, 40, initArrowCorner) { v ->
            previewView.arrowCornerTenthsDp = v
            refreshLabels()
        }
        arrowCornerLabel = acl; arrowCornerBar = acb

        arrowOutlineCheck = CheckBox(this).apply {
            text = "滑动箭头外描边（关闭为纯平线框）"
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

        val (hl, hb) = addSlider(22, 48, initHalo) { v ->
            previewView.haloPct = v
            refreshLabels()
        }
        haloLabel = hl; haloBar = hb

        val (dl, db) = addSlider(7, 20, initDot) { v ->
            previewView.dotPct = v
            refreshLabels()
        }
        dotLabel = dl; dotBar = db

        val (sl, sb) = addSlider(50, 150, initScale) { v ->
            previewView.scalePct = v
            refreshLabels()
        }
        scaleLabel = sl; scaleBar = sb

        val animRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(2))
        }
        customAnimCheck = CheckBox(this).apply {
            text = "自定义箭头呼出动画时长"
            isChecked = initAnimCustom
            setTextColor(Color.WHITE)
        }
        animRow.addView(customAnimCheck, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val replayBtn = WpMetroViews.button(this, "预览呼出动画", filled = false, accent = accentColor) {
            previewView.replayArrowBurst()
        }
        animRow.addView(replayBtn)
        controls.addView(animRow)

        val (al, ab) = addSlider(0, 500, initAnimMs) { v ->
            previewView.animDurationMs = v.toLong()
            refreshLabels()
        }
        animLabel = al; animBar = ab
        animLabel.visibility = if (initAnimCustom) View.VISIBLE else View.GONE
        animBar.visibility = if (initAnimCustom) View.VISIBLE else View.GONE

        customAnimCheck.setOnCheckedChangeListener { _, checked ->
            previewView.useCustomAnimDuration = checked
            animLabel.visibility = if (checked) View.VISIBLE else View.GONE
            animBar.visibility = if (checked) View.VISIBLE else View.GONE
            refreshLabels()
            previewView.replayArrowBurst()
            persistCurrentSettings(silent = true)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(6), 0, dp(4))
        }
        val resetBtn = WpMetroViews.button(this, "恢复默认 (Z/X/表情/逗号)", filled = false, accent = accentColor) {
            previewView.anchorX = 0.25f
            previewView.anchorY = 0.75f
            previewView.snappedLabel = "Z / X / 表情 / 逗号 交界"
            touchBar.value = (48 - 25) / 50f
            arrowDistBar.value = (40 - 24) / 56f
            stage2ExtraBar.value = (18 - 4) / 40f
            arrowSizeBar.value = (12 - 6) / 18f
            arrowStrokeBar.value = (29 - 10) / 50f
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
            previewView.arrowStrokeTenthsDp = 29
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

        val saveBtn = WpMetroViews.button(this, "保存并应用", filled = true, accent = accentColor) {
            persistCurrentSettings(silent = false)
            finish()
        }
        btnRow.addView(saveBtn)
        controls.addView(btnRow)

        scroll.addView(controls)
        outer.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val kbdHeightPct = if (isLandscape) {
            kbd.keyboardHeightPercentLandscape.getValue().coerceIn(32, 56)
        } else {
            kbd.keyboardHeightPercent.getValue().coerceIn(24, 46)
        }
        val kbdHeightPx = (resources.displayMetrics.heightPixels * kbdHeightPct / 100f).roundToInt()

        previewView = JoystickPreviewKeyboardView(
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
            highlightEnterKey = kbd.wpHighlightEnterKey.getValue()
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

        outer.addView(previewView, LinearLayout.LayoutParams(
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
            Toast.makeText(this, "已保存摇杆锚点、触发范围与箭头设置", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshLabels() {
        val ax = (previewView.anchorX * 100f).roundToInt()
        val ay = (previewView.anchorY * 100f).roundToInt()
        val snapDesc = previewView.snappedLabel?.let { "已吸附：$it" } ?: "自由位置"
        statusText.text = "拖动下方键盘上的小红点调整锚点 · $snapDesc ($ax%, $ay%) · 调完可直接点上方输入框试打"

        touchLabel.text = "触发范围半径（内圈红虚线）：${previewView.touchPct}%"
        arrowDistLabel.text = "四向箭头弹出距离（白色单箭头）：${previewView.arrowDistanceDp} dp"
        stage2ExtraLabel.text = "双箭头触发阈值（越过单箭头外侧蓝虚线）：+${previewView.stage2ExtraDp} dp"
        arrowSizeLabel.text = "滑动箭头大小：${previewView.arrowSizeDp} dp"
        arrowStrokeLabel.text = String.format("滑动箭头描边粗细：%.1f dp", previewView.arrowStrokeTenthsDp / 10f)
        arrowCornerLabel.text = if (previewView.arrowCornerTenthsDp == 0) {
            "滑动箭头圆角：0.0 dp（直角）"
        } else {
            String.format("滑动箭头圆角：%.1f dp", previewView.arrowCornerTenthsDp / 10f)
        }
        haloLabel.text = "外圈边框半径（凹槽圆环）：${previewView.haloPct}%"
        dotLabel.text = "中心圆点半径：${previewView.dotPct}%"
        val modeTag = if (isLandscape) "横屏" else "竖屏"
        scaleLabel.text = "摇杆整体大小（$modeTag）：${previewView.scalePct}%"
        animLabel.text = "自定义呼出动画时长：${previewView.animDurationMs} ms"
    }

    private data class PreviewKey(
        val label: String,
        val altLabel: String = "",
        @DrawableRes val iconRes: Int = 0,
        val isSmileyComma: Boolean = false,
        val row: Int,
        val x0: Float,
        val x1: Float,
        val variant: Int // 0 = letter, 1 = alt, 2 = accent
    )

    private data class SnapPoint(
        val x: Float,
        val y: Float,
        val label: String
    )

    @SuppressLint("ViewConstructor")
    private class JoystickPreviewKeyboardView(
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
        var arrowStrokeTenthsDp: Int = 29
            set(value) { field = value; invalidate() }
        var arrowCornerTenthsDp: Int = 12
            set(value) { field = value; invalidate() }
        var arrowOutlineEnabled: Boolean = false
            set(value) { field = value; invalidate() }
        var highlightEnterKey: Boolean = false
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
                    return
                }
                invalidate()
                postOnAnimation(this)
            }
        }

        private fun effectiveAnimDurationMs(): Long =
            if (useCustomAnimDuration) animDurationMs else CaretArrowOverlayView.DEFAULT_APPEAR_DURATION_MS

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

        private val iconCache = HashMap<Int, Drawable?>()

        private fun getTintedIcon(@DrawableRes resId: Int, color: Int): Drawable? {
            val d = iconCache.getOrPut(resId) {
                ContextCompat.getDrawable(context, resId)?.mutate()
            } ?: return null
            d.setTint(color)
            return d
        }

        // Exact 1:1 visual parity with TextKeyboard.Layout (vector icons + sub-labels + compact comma/smiley)
        private val previewKeys: List<PreviewKey> = buildList {
            val row0Alts = "1234567890"
            "qwertyuiop".forEachIndexed { i, c ->
                add(PreviewKey(c.toString(), row0Alts[i].toString(), row = 0, x0 = i * 0.1f, x1 = (i + 1) * 0.1f, variant = 0))
            }
            val row1Alts = "@*+-/=#()"
            "asdfghjkl".forEachIndexed { i, c ->
                add(PreviewKey(c.toString(), row1Alts[i].toString(), row = 1, x0 = 0.05f + i * 0.1f, x1 = 0.15f + i * 0.1f, variant = 0))
            }
            add(PreviewKey("", iconRes = R.drawable.ic_capslock_none, row = 2, x0 = 0f, x1 = 0.15f, variant = 1))
            val row2Alts = "':\"?!~\\"
            "zxcvbnm".forEachIndexed { i, c ->
                add(PreviewKey(c.toString(), row2Alts[i].toString(), row = 2, x0 = 0.15f + i * 0.1f, x1 = 0.25f + i * 0.1f, variant = 0))
            }
            add(PreviewKey("", iconRes = R.drawable.ic_baseline_backspace_24, row = 2, x0 = 0.85f, x1 = 1f, variant = 1))
            add(PreviewKey("&123", row = 3, x0 = 0f, x1 = 0.13f, variant = 1))
            add(PreviewKey("", iconRes = R.drawable.ic_baseline_tag_faces_24, row = 3, x0 = 0.13f, x1 = 0.22f, variant = 1))
            add(PreviewKey(",", row = 3, x0 = 0.22f, x1 = 0.31f, variant = 0))
            add(PreviewKey("< 拼音 >", row = 3, x0 = 0.31f, x1 = 0.69f, variant = 0))
            add(PreviewKey(".", row = 3, x0 = 0.69f, x1 = 0.81f, variant = 0))
            add(PreviewKey("", iconRes = R.drawable.ic_baseline_keyboard_return_24, row = 3, x0 = 0.81f, x1 = 1f, variant = 2))
        }

        private val snapPoints: List<SnapPoint> = buildList {
            add(SnapPoint(0.25f, 0.75f, "Z / X / 表情 / 逗号 交界"))
            add(SnapPoint(0.15f, 0.75f, "Shift / Z / &123 交界"))
            add(SnapPoint(0.31f, 0.75f, "逗号 / 空格 交界"))
            add(SnapPoint(0.69f, 0.75f, "空格 / 句号 交界"))
            add(SnapPoint(0.85f, 0.75f, "M / 退格 / 回车 交界"))
            listOf(0.45f to "C / V 边角", 0.55f to "V / B 边角", 0.65f to "B / N 边角").forEach { (x, name) ->
                add(SnapPoint(x, 0.75f, name))
            }
            listOf(0.15f, 0.25f, 0.35f, 0.45f, 0.55f, 0.65f, 0.75f, 0.85f).forEach { x ->
                add(SnapPoint(x, 0.50f, "中排按键交界"))
            }
            listOf(0.10f, 0.20f, 0.30f, 0.40f, 0.50f, 0.60f, 0.70f, 0.80f, 0.90f).forEach { x ->
                add(SnapPoint(x, 0.25f, "上排按键交界"))
            }
        }

        private val bgPaint = Paint()
        private val keyPaint = Paint()
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        private val altTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val touchFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val touchStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val snapDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88FFFFFF.toInt()
        }
        private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val previewArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val previewArrowShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val arrowPath = Path()
        private val rectF = RectF()
        private val textBounds = Rect()

        fun detectInitialSnapLabel() {
            snappedLabel = snapPoints.firstOrNull {
                hypot((it.x - anchorX).toDouble(), (it.y - anchorY).toDouble()) < 0.008
            }?.label
        }

        private fun computeMetricPx(): Float {
            if (width <= 0 || height <= 0) return 0f
            val rowH = height / 4f
            val base = if (isLandscape) {
                minOf(width / 10f, rowH * 0.86f)
            } else {
                minOf(width / 10f, rowH * 0.92f)
            }
            return base * (scalePct / 100f)
        }

        override fun onDraw(canvas: Canvas) {
            if (width <= 0 || height <= 0) return
            val density = resources.displayMetrics.density
            val rowH = height / 4f
            val gapX = 2f * density
            val gapY = 3f * density

            // 1. Keyboard ground
            bgPaint.color = theme.keyboardColor
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            // 2. 4-row WP flat Metro keys with real vector icons matching TextKeyboard
            altTextPaint.color = if (theme.isWindowsPhone) theme.candidateCommentColor else theme.altKeyTextColor
            altTextPaint.textSize = (rowH * 0.16f).coerceIn(14f, 24f)

            for (k in previewKeys) {
                val top = k.row * rowH
                rectF.set(k.x0 * width + gapX, top + gapY, k.x1 * width - gapX, top + rowH - gapY)
                val effectiveVar = if (k.variant == 2 && !highlightEnterKey) 1 else k.variant
                keyPaint.color = when (effectiveVar) {
                    2 -> theme.accentKeyBackgroundColor
                    1 -> theme.altKeyBackgroundColor
                    else -> theme.keyBackgroundColor
                }
                canvas.drawRect(rectF, keyPaint)

                val fgColor = when (effectiveVar) {
                    2 -> theme.accentKeyTextColor
                    1 -> theme.altKeyTextColor
                    else -> theme.keyTextColor
                }

                if (k.isSmileyComma) {
                    // Tight packed smiley + comma matching updated ImageTextKeyView
                    val iconSize = (15f * density).roundToInt()
                    val half = iconSize / 2
                    val iconCx = rectF.centerX().roundToInt()
                    val iconCy = (rectF.centerY() - 7f * density).roundToInt()
                    getTintedIcon(k.iconRes, fgColor)?.apply {
                        setBounds(iconCx - half, iconCy - half, iconCx + half, iconCy + half)
                        draw(canvas)
                    }
                    textPaint.color = fgColor
                    textPaint.textSize = (rowH * 0.32f).coerceIn(20f, 44f)
                    textPaint.getTextBounds(k.label, 0, k.label.length, textBounds)
                    canvas.drawText(
                        k.label,
                        rectF.centerX(),
                        rectF.centerY() + 12f * density - (textBounds.top + textBounds.bottom) * 0.5f,
                        textPaint
                    )
                } else if (k.iconRes != 0) {
                    val iconSize = (22f * density).roundToInt().coerceAtMost((rowH * 0.52f).roundToInt())
                    val half = iconSize / 2
                    val icx = rectF.centerX().roundToInt()
                    val icy = rectF.centerY().roundToInt()
                    getTintedIcon(k.iconRes, fgColor)?.apply {
                        setBounds(icx - half, icy - half, icx + half, icy + half)
                        draw(canvas)
                    }
                } else {
                    textPaint.color = fgColor
                    val ts = if (k.label.length > 1) (rowH * 0.23f).coerceIn(18f, 34f) else (rowH * 0.34f).coerceIn(22f, 48f)
                    textPaint.textSize = ts
                    textPaint.getTextBounds(k.label, 0, k.label.length, textBounds)
                    canvas.drawText(
                        k.label,
                        rectF.centerX(),
                        rectF.centerY() - (textBounds.top + textBounds.bottom) * 0.5f,
                        textPaint
                    )
                    if (k.altLabel.isNotEmpty()) {
                        canvas.drawText(
                            k.altLabel,
                            rectF.centerX(),
                            rectF.bottom - 5f * density,
                            altTextPaint
                        )
                    }
                }
            }

            // 3. Magnetic anchor guides while dragging
            if (dragging && snapEnabled) {
                val r = 2.6f * density
                for (sp in snapPoints) {
                    canvas.drawCircle(sp.x * width, sp.y * height, r, snapDotPaint)
                }
            }

            val cx = anchorX * width
            val cy = anchorY * height
            val metric = computeMetricPx()
            val haloFrac = (haloPct / 100f).coerceIn(0.22f, 0.48f)
            val dotFrac = (dotPct / 100f).coerceIn(0.07f, (haloFrac * 0.62f).coerceAtLeast(0.08f))
            val touchFrac = (touchPct / 100f).coerceIn(0.25f, 0.75f)

            val idealFace = haloFrac * 0.64f
            val minFace = dotFrac * 1.38f
            val maxFace = haloFrac - 0.045f
            val faceFrac = idealFace.coerceIn(minFace.coerceAtMost(maxFace), maxFace)

            val haloR = metric * haloFrac
            val faceR = metric * faceFrac
            val dotR = metric * dotFrac
            val touchR = metric * touchFrac

            // 4. Trigger radius visualization
            touchFillPaint.color = ColorUtils.setAlphaComponent(dotColor, 46)
            canvas.drawCircle(cx, cy, touchR, touchFillPaint)

            touchStrokePaint.color = ColorUtils.setAlphaComponent(dotColor, 225)
            touchStrokePaint.strokeWidth = 1.8f * density
            touchStrokePaint.pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
            canvas.drawCircle(cx, cy, touchR, touchStrokePaint)
            touchStrokePaint.pathEffect = null

            // 5. Magnetic snap crosshair
            if (snappedLabel != null && dragging) {
                crosshairPaint.color = ColorUtils.setAlphaComponent(Color.WHITE, 190)
                crosshairPaint.strokeWidth = 1.2f * density
                val arm = touchR + 10f * density
                canvas.drawLine(cx - arm, cy, cx + arm, cy, crosshairPaint)
                canvas.drawLine(cx, cy - arm, cx, cy + arm, crosshairPaint)
            }

            // 6. Real-time 4-way popup arrow distance preview (with burst replay)
            val minClear = haloR + 6f * density
            val idealRing = maxOf(minClear, arrowDistanceDp * density)
            val maxRoom = minOf(
                (height - cy - 10f * density).coerceAtLeast(minClear),
                (cy - 10f * density).coerceAtLeast(minClear),
                (cx - 10f * density).coerceAtLeast(minClear),
                (width - cx - 10f * density).coerceAtLeast(minClear)
            )
            val finalRing = idealRing.coerceAtMost(maxRoom).coerceAtLeast(minClear)

            val animDur = effectiveAnimDurationMs()
            val burstT = if (bursting && animDur > 0L) {
                ((SystemClock.uptimeMillis() - burstStartMs).toFloat() / animDur.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            }
            val invT = 1f - burstT
            val burstPos = 1f - invT * invT * invT + (burstT * invT * invT * 0.42f)
            val burstScale = (0.36f + 0.64f * burstPos).coerceIn(0.36f, 1.06f)
            val curRing = dotR * 0.4f + (finalRing - dotR * 0.4f) * burstPos

            // 6b. Visual Stage-2 double-arrow trigger boundary (outer dashed ring beyond single arrow)
            val stage2Ring = finalRing + stage2ExtraDp * density
            touchStrokePaint.color = ColorUtils.setAlphaComponent(theme.accentKeyBackgroundColor, 200)
            touchStrokePaint.strokeWidth = 1.5f * density
            touchStrokePaint.pathEffect = DashPathEffect(floatArrayOf(8f * density, 5f * density), 0f)
            canvas.drawCircle(cx, cy, stage2Ring, touchStrokePaint)
            touchStrokePaint.pathEffect = null

            val arrowColor = if (theme.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 225)
            else ColorUtils.setAlphaComponent(0xFF1A1A1A.toInt(), 225)
            val arrowOutline = if (theme.isDark) ColorUtils.setAlphaComponent(Color.BLACK, 185)
            else ColorUtils.setAlphaComponent(Color.WHITE, 195)
            val strokeDp = (arrowStrokeTenthsDp / 10f).coerceIn(1.0f, 6.0f)
            val sizeDp = arrowSizeDp.toFloat().coerceIn(6f, 24f)
            val cornerDp = (arrowCornerTenthsDp / 10f).coerceIn(0f, 4.0f)
            val arrowStroke = strokeDp * density
            val wBack = sizeDp * density * burstScale
            val wSpread = (sizeDp * 1.07f) * density * burstScale

            val cap = if (cornerDp <= 0.05f) Paint.Cap.BUTT else Paint.Cap.ROUND
            val join = if (cornerDp <= 0.05f) Paint.Join.MITER else Paint.Join.ROUND
            val cornerEffect = if (cornerDp * density > 0.2f) CornerPathEffect(cornerDp * density) else null

            previewArrowShadow.strokeCap = cap
            previewArrowShadow.strokeJoin = join
            previewArrowShadow.pathEffect = cornerEffect
            previewArrowShadow.color = arrowOutline
            previewArrowShadow.strokeWidth = arrowStroke + 2.8f * density

            previewArrowPaint.strokeCap = cap
            previewArrowPaint.strokeJoin = join
            previewArrowPaint.pathEffect = cornerEffect
            previewArrowPaint.color = arrowColor
            previewArrowPaint.strokeWidth = arrowStroke

            for (dir in arrayOf(floatArrayOf(-1f, 0f), floatArrayOf(1f, 0f), floatArrayOf(0f, -1f), floatArrayOf(0f, 1f))) {
                val dx = dir[0]
                val dy = dir[1]
                val tipX = cx + dx * curRing
                val tipY = cy + dy * curRing
                val px = -dy
                val py = dx
                arrowPath.reset()
                arrowPath.moveTo(tipX - dx * wBack + px * wSpread, tipY - dy * wBack + py * wSpread)
                arrowPath.lineTo(tipX, tipY)
                arrowPath.lineTo(tipX - dx * wBack - px * wSpread, tipY - dy * wBack - py * wSpread)
                if (arrowOutlineEnabled) {
                    canvas.drawPath(arrowPath, previewArrowShadow)
                }
                canvas.drawPath(arrowPath, previewArrowPaint)
            }

            // Preview outer 2nd chevron on the right arrow so user sees the outer double-arrow spacing live
            val outerGapPx = ((sizeDp * 0.56f) + (strokeDp * 1.15f)).coerceAtLeast(8.5f) * density
            val ox = cx + curRing + outerGapPx
            val oy = cy
            if (ox < width - 4f * density) {
                arrowPath.reset()
                arrowPath.moveTo(ox - wBack, oy + wSpread)
                arrowPath.lineTo(ox, oy)
                arrowPath.lineTo(ox - wBack, oy - wSpread)
                previewArrowPaint.color = ColorUtils.setAlphaComponent(dotColor, 185)
                if (arrowOutlineEnabled) {
                    canvas.drawPath(arrowPath, previewArrowShadow)
                }
                canvas.drawPath(arrowPath, previewArrowPaint)
            }

            // 7. True-scale 3-circle pointing stick
            circlePaint.color = theme.keyboardColor
            canvas.drawCircle(cx, cy, haloR, circlePaint)

            circlePaint.color = if (dragging) {
                ColorUtils.blendARGB(theme.keyBackgroundColor, theme.keyboardColor, 0.34f)
            } else {
                theme.keyBackgroundColor
            }
            canvas.drawCircle(cx, cy, faceR, circlePaint)

            circlePaint.color = dotColor
            canvas.drawCircle(cx, cy, dotR, circlePaint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (width <= 0 || height <= 0) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        dragging = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    val rawX = (event.x / width).coerceIn(0.05f, 0.95f)
                    val rawY = (event.y / height).coerceIn(0.08f, 0.94f)
                    updateAnchorWithSnap(rawX, rawY)
                    invalidate()
                    onAnchorChanged?.invoke()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    invalidate()
                    onAnchorCommitted?.invoke()
                    return true
                }
            }
            return true
        }

        private fun updateAnchorWithSnap(rawX: Float, rawY: Float) {
            if (!snapEnabled) {
                anchorX = rawX
                anchorY = rawY
                snappedLabel = null
                lastSnapId = null
                return
            }
            val snapDistPx = 18f * resources.displayMetrics.density
            var best: SnapPoint? = null
            var bestDist = Float.MAX_VALUE
            val px = rawX * width
            val py = rawY * height
            for (sp in snapPoints) {
                val d = hypot(px - sp.x * width, py - sp.y * height)
                if (d <= snapDistPx && d < bestDist) {
                    bestDist = d
                    best = sp
                }
            }
            if (best != null) {
                anchorX = best.x
                anchorY = best.y
                snappedLabel = best.label
                val id = "${best.x},${best.y}"
                if (id != lastSnapId) {
                    lastSnapId = id
                    InputFeedbacks.caretDetentFeedback(
                        this,
                        kind = InputFeedbacks.CaretHapticKind.HoldActivate,
                        vertical = false,
                        direction = 0
                    )
                }
            } else {
                anchorX = rawX
                anchorY = rawY
                snappedLabel = null
                lastSnapId = null
            }
        }
    }
}
