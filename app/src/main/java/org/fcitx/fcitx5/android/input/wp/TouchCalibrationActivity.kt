/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Guided Chinese Pinyin touch-offset calibration screen in Windows Phone Metro style.
 */
package org.fcitx.fcitx5.android.input.wp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import kotlin.math.hypot
import kotlin.math.roundToInt

class TouchCalibrationActivity : AppCompatActivity() {

    private val calibrator = GuidedTouchCalibrator()
    private lateinit var progressText: TextView
    private lateinit var zhHintText: TextView
    private lateinit var pinyinText: TextView
    private lateinit var resultText: TextView
    private lateinit var saveBtn: Button
    private lateinit var resetBtn: Button
    private lateinit var padView: CalibrationKeyboardView

    private var accentColor: Int = WpAccent.Cyan.color
    private var finalResult: CalibrationResult? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accentColor = ThemeManager.prefs.wpAccent.getValue().color

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0E0E0E.toInt())
            setPadding(0, dp(36), 0, dp(16))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }

        val title = TextView(this).apply {
            text = "手指落点自动矫正"
            textSize = 24f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        header.addView(title)

        progressText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFAAAAAA.toInt())
            setPadding(0, dp(6), 0, dp(12))
        }
        header.addView(progressText)

        zhHintText = TextView(this).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, dp(4))
        }
        header.addView(zhHintText)

        pinyinText = TextView(this).apply {
            textSize = 24f
            typeface = Typeface.MONOSPACE
            setTextColor(0xFF888888.toInt())
            setPadding(0, dp(4), 0, dp(12))
        }
        header.addView(pinyinText)

        resultText = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFCCCCCC.toInt())
            setPadding(0, dp(6), 0, dp(12))
        }
        header.addView(resultText)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        resetBtn = Button(this).apply {
            text = "清除校准"
            setBackgroundColor(0xFF2B2B2B.toInt())
            setTextColor(Color.WHITE)
            setOnClickListener {
                TouchCalibrationManager.resetAll()
                Toast.makeText(this@TouchCalibrationActivity, "已重置落点校准数据", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        btnRow.addView(resetBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(12) })

        saveBtn = Button(this).apply {
            text = "保存并应用"
            setBackgroundColor(accentColor)
            setTextColor(Color.WHITE)
            isEnabled = false
            alpha = 0.4f
            setOnClickListener {
                val res = finalResult ?: calibrator.fit(min = 20)
                TouchCalibrationManager.saveGuidedBias(res?.bias)
                AppPrefs.getInstance().keyboard.wpTouchCalibration.setValue(true)
                val msg = if (res?.bias != null) {
                    "校准已生效（平均误差 %.1fpx → %.1fpx）".format(res.errBeforePx, res.errAfterPx)
                } else {
                    "你的落点已经很准，已启用实时微调"
                }
                Toast.makeText(this@TouchCalibrationActivity, msg, Toast.LENGTH_LONG).show()
                finish()
            }
        }
        btnRow.addView(saveBtn)
        header.addView(btnRow)

        root.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val kbdHeightPct = AppPrefs.getInstance().keyboard.keyboardHeightPercent.getValue().coerceIn(22, 48)
        val kbdHeightPx = (resources.displayMetrics.heightPixels * kbdHeightPct / 100f).roundToInt()

        padView = CalibrationKeyboardView(this, accentColor) { rawX, rawY, keys, w, h, hitChar ->
            InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
            InputFeedbacks.hapticFeedback(padView)
            calibrator.tap(rawX, rawY, keys, w, h, hitChar)
            padView.activeBias = calibrator.liveBias
            refreshUi()
        }
        root.addView(padView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, kbdHeightPx
        ))

        setContentView(root)
        refreshUi()
    }

    private fun refreshUi() {
        if (calibrator.done) {
            finalResult = calibrator.fit(min = 20)
            progressText.text = "校准完成 · 共采样 ${calibrator.sampleCount} 次敲击"
            zhHintText.text = "校准已完成"
            pinyinText.text = ""
            val r = finalResult
            resultText.text = if (r != null) {
                if (r.bias != null) {
                    "平均偏移: dx=%.1fpx, dy=%.1fpx\n纠偏前误差: %.1fpx (误触 %.1f%%)\n纠偏后误差: %.1fpx (误触 %.1f%%)".format(
                        r.meanDxPx, r.meanDyPx,
                        r.errBeforePx, r.missBefore * 100.0,
                        r.errAfterPx, r.missAfter * 100.0
                    )
                } else {
                    "你的手指落点本来就很精准（平均误差 %.1fpx），无需额外偏置，可开启日常实时微调。".format(r.errBeforePx)
                }
            } else {
                "采样不足，请重新测试"
            }
            saveBtn.isEnabled = true
            saveBtn.alpha = 1f
        } else {
            val p = calibrator.currentPrompt
            progressText.text = "第 ${calibrator.promptNumber}/${calibrator.promptCount} 句 · 已采集 ${calibrator.sampleCount} 次（像平时一样自然盲打即可）"
            zhHintText.text = p.zhHint
            val span = SpannableString(p.pinyin)
            val pos = calibrator.position.coerceIn(0, p.pinyin.length)
            if (pos > 0) {
                span.setSpan(ForegroundColorSpan(accentColor), 0, pos, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (pos < p.pinyin.length) {
                span.setSpan(ForegroundColorSpan(Color.WHITE), pos, pos + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            pinyinText.text = span
            val r = calibrator.fit(min = 25)
            if (r != null) {
                resultText.text = "实时拟合中：误差 %.1fpx → %.1fpx".format(r.errBeforePx, r.errAfterPx)
                saveBtn.isEnabled = true
                saveBtn.alpha = 1f
            } else {
                resultText.text = "请按高亮字母顺序敲击下方键盘（敲错会自动记录偏差）"
            }
        }
    }

    @SuppressLint("ViewConstructor")
    private class CalibrationKeyboardView(
        context: Context,
        private val accent: Int,
        private val onTap: (Float, Float, List<KeyBox>, Int, Int, Char?) -> Unit
    ) : View(context) {

        private val rows = listOf(
            "qwertyuiop",
            "asdfghjkl",
            "zxcvbnm"
        )
        private val keyBoxes = ArrayList<KeyBox>(26)
        private var pressedChar: Char? = null
        var activeBias: DoubleArray? = null

        private val bgPaint = Paint().apply { color = 0xFF1A1A1A.toInt() }
        private val keyPaint = Paint()
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        private val textBounds = Rect()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            keyBoxes.clear()
            if (w <= 0 || h <= 0) return
            val rowH = h / 4f // match 4-row TextKeyboard proportions
            val keyW = w / 10f
            rows.forEachIndexed { rIdx, chars ->
                val top = rIdx * rowH
                val bottom = top + rowH
                val startX = when (rIdx) {
                    0 -> 0f
                    1 -> keyW * 0.5f
                    else -> keyW * 1.5f
                }
                chars.forEachIndexed { cIdx, ch ->
                    val left = startX + cIdx * keyW
                    keyBoxes += KeyBox(ch, left, top, left + keyW, bottom)
                }
            }
            textPaint.textSize = (rowH * 0.42f).coerceIn(28f, 64f)
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            val gapX = 2f * resources.displayMetrics.density
            val gapY = 3f * resources.displayMetrics.density
            for (k in keyBoxes) {
                keyPaint.color = if (k.ch == pressedChar) accent else 0xFF383838.toInt()
                canvas.drawRect(k.left + gapX, k.top + gapY, k.right - gapX, k.bottom - gapY, keyPaint)
                val label = k.ch.toString()
                textPaint.getTextBounds(label, 0, 1, textBounds)
                canvas.drawText(
                    label,
                    k.centerX,
                    k.centerY - (textBounds.top + textBounds.bottom) * 0.5f,
                    textPaint
                )
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val ref = keyBoxes.firstOrNull() ?: return false
                    val (cx, cy) = TouchBias.correct(
                        event.x, event.y, width, height, ref.width, ref.height, activeBias
                    )
                    val hit = keyBoxes.minByOrNull { hypot(cx - it.centerX, cy - it.centerY) }
                    pressedChar = hit?.ch
                    invalidate()
                    onTap(event.x, event.y, keyBoxes.toList(), width, height, hit?.ch)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pressedChar = null
                    invalidate()
                    return true
                }
            }
            return true
        }
    }
}
