/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Guided Chinese Pinyin touch-offset calibration screen in AMOLED pure-black WP Metro style.
 * Embeds the real TextKeyboard directly so sampling matches exact user font, theme, and key geometry.
 */
package org.fcitx.fcitx5.android.input.wp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.keyboard.TextKeyboard
import kotlin.math.hypot
import kotlin.math.roundToInt

class TouchCalibrationActivity : AppCompatActivity() {

    private val calibrator = GuidedTouchCalibrator()
    private lateinit var progressText: TextView
    private lateinit var zhHintText: TextView
    private lateinit var pinyinText: TextView
    private lateinit var resultText: TextView
    private lateinit var saveBtn: TextView
    private lateinit var resetBtn: TextView
    private lateinit var realKeyboard: TextKeyboard
    private lateinit var touchOverlay: CalibrationTouchOverlayView

    private var accentColor: Int = WpAccent.Cyan.color
    private var finalResult: CalibrationResult? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accentColor = WpMetroStyle.currentAccent()
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val theme = ThemeManager.activeTheme
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()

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

        root.addView(WpMetroViews.pageHeader(this, "METRO KEYBOARD", tr("手指落点校准", "Touch Calibration"), accentColor) {
            finish()
        })

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(12))
        }

        progressText = TextView(this).apply {
            textSize = 13f
            typeface = WpMetroFonts.regular(this@TouchCalibrationActivity)
            setTextColor(0xFFAAAAAA.toInt())
            setPadding(0, dp(2), 0, dp(10))
        }
        header.addView(progressText)

        zhHintText = TextView(this).apply {
            textSize = 22f
            typeface = WpMetroFonts.semibold(this@TouchCalibrationActivity)
            setTextColor(Color.WHITE)
            setPadding(0, dp(6), 0, dp(4))
        }
        header.addView(zhHintText)

        pinyinText = TextView(this).apply {
            textSize = 24f
            typeface = Typeface.MONOSPACE
            setTextColor(0xFF777777.toInt())
            setPadding(0, dp(4), 0, dp(10))
        }
        header.addView(pinyinText)

        resultText = TextView(this).apply {
            textSize = 13.5f
            typeface = WpMetroFonts.regular(this@TouchCalibrationActivity)
            setTextColor(0xFFCCCCCC.toInt())
            setPadding(0, dp(4), 0, dp(14))
        }
        header.addView(resultText)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        resetBtn = WpMetroViews.button(this, tr("清除校准", "Reset"), filled = false, accent = accentColor) {
            TouchCalibrationManager.resetAll()
            Toast.makeText(this@TouchCalibrationActivity, tr("已重置落点校准数据", "Touch calibration reset"), Toast.LENGTH_SHORT).show()
            finish()
        }
        btnRow.addView(resetBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(10) })

        saveBtn = WpMetroViews.button(this, tr("保存并应用", "Save & Apply"), filled = true, accent = accentColor) {
            if (!saveBtn.isEnabled) return@button
            val res = finalResult ?: calibrator.fit(min = 20)
            TouchCalibrationManager.saveGuidedBias(res?.bias)
            AppPrefs.getInstance().keyboard.wpTouchCalibration.setValue(true)
            val msg = if (res?.bias != null) {
                tr(
                    "校准已生效（平均误差 %.1fpx → %.1fpx）".format(res.errBeforePx, res.errAfterPx),
                    "Calibration applied (avg error %.1fpx -> %.1fpx)".format(res.errBeforePx, res.errAfterPx)
                )
            } else {
                tr("你的落点已经很准，已启用实时微调", "Your typing is already accurate; live adaptation enabled")
            }
            Toast.makeText(this@TouchCalibrationActivity, msg, Toast.LENGTH_LONG).show()
            finish()
        }.apply {
            isEnabled = false
            alpha = 0.4f
        }
        btnRow.addView(saveBtn)
        header.addView(btnRow)

        root.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // Embed the REAL TextKeyboard directly for 1:1 authentic geometry
        val kbdHeightPct = AppPrefs.getInstance().keyboard.keyboardHeightPercent.getValue().coerceIn(22, 48)
        val kbdHeightPx = (resources.displayMetrics.heightPixels * kbdHeightPct / 100f).roundToInt()

        realKeyboard = TextKeyboard(this, theme).apply {
            setBackgroundColor(theme.keyboardColor)
            setInternalJoystickHidden(true)
            setPreviewSpaceLabel(tr("< 拼音 >", "< English >"))
        }

        touchOverlay = CalibrationTouchOverlayView(this, accentColor, { realKeyboard.getLetterKeyBoxes() }) { rawX, rawY, keys, w, h, hitChar ->
            InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
            InputFeedbacks.hapticFeedback(touchOverlay)
            calibrator.tap(rawX, rawY, keys, w, h, hitChar)
            touchOverlay.activeBias = calibrator.liveBias
            refreshUi()
        }

        val realDeck = FrameLayout(this).apply {
            setBackgroundColor(theme.keyboardColor)
            addView(realKeyboard, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
            addView(touchOverlay, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }

        root.addView(realDeck, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, kbdHeightPx
        ))

        setContentView(root)
        refreshUi()
    }

    private fun refreshUi() {
        fun tr(zh: String, en: String) = WpL10n.t(this, zh, en)
        if (calibrator.done) {
            finalResult = calibrator.fit(min = 20)
            progressText.text = tr(
                "校准完成 · 共采样 ${calibrator.sampleCount} 次敲击",
                "Done · ${calibrator.sampleCount} taps sampled"
            )
            zhHintText.text = tr("校准已完成", "Calibration Complete")
            pinyinText.text = ""
            val r = finalResult
            resultText.text = if (r != null) {
                if (r.bias != null) {
                    tr(
                        "平均偏移: dx=%.1fpx, dy=%.1fpx\n纠偏前误差: %.1fpx (误触 %.1f%%)\n纠偏后误差: %.1fpx (误触 %.1f%%)".format(
                            r.meanDxPx, r.meanDyPx,
                            r.errBeforePx, r.missBefore * 100.0,
                            r.errAfterPx, r.missAfter * 100.0
                        ),
                        "Avg offset: dx=%.1fpx, dy=%.1fpx\nBefore: %.1fpx (miss %.1f%%)\nAfter: %.1fpx (miss %.1f%%)".format(
                            r.meanDxPx, r.meanDyPx,
                            r.errBeforePx, r.missBefore * 100.0,
                            r.errAfterPx, r.missAfter * 100.0
                        )
                    )
                } else {
                    tr(
                        "你的手指落点本来就很精准（平均误差 %.1fpx），无需额外偏置，可开启日常实时微调。".format(r.errBeforePx),
                        "Your taps are already accurate (avg %.1fpx). Live adaptation can still be enabled.".format(r.errBeforePx)
                    )
                }
            } else {
                tr("采样不足，请重新测试", "Not enough samples, please try again")
            }
            saveBtn.isEnabled = true
            saveBtn.alpha = 1f
        } else {
            val p = calibrator.currentPrompt
            progressText.text = tr(
                "第 ${calibrator.promptNumber}/${calibrator.promptCount} 句 · 已采集 ${calibrator.sampleCount} 次（像平时一样自然盲打即可）",
                "Sentence ${calibrator.promptNumber}/${calibrator.promptCount} · ${calibrator.sampleCount} taps (type naturally)"
            )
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
                resultText.text = tr(
                    "实时拟合中：误差 %.1fpx → %.1fpx".format(r.errBeforePx, r.errAfterPx),
                    "Live fit: error %.1fpx -> %.1fpx".format(r.errBeforePx, r.errAfterPx)
                )
                saveBtn.isEnabled = true
                saveBtn.alpha = 1f
            } else {
                resultText.text = tr(
                    "请按高亮字母顺序敲击下方真实键盘（敲错会自动记录偏差）",
                    "Tap the highlighted letters on the keyboard below naturally"
                )
            }
        }
    }

    /**
     * Transparent touch capture overlay directly over the real TextKeyboard.
     * Samples exact raw touch coordinates against real key bounding boxes and flashes an accent highlight.
     */
    @SuppressLint("ViewConstructor")
    private class CalibrationTouchOverlayView(
        context: Context,
        private val accent: Int,
        private val keyBoxesProvider: () -> List<KeyBox>,
        private val onTap: (Float, Float, List<KeyBox>, Int, Int, Char?) -> Unit
    ) : View(context) {

        var activeBias: DoubleArray? = null
        private var activeKeyBox: KeyBox? = null
        private var lastTapX = -1f
        private var lastTapY = -1f
        private val density = resources.displayMetrics.density

        private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ColorUtils.setAlphaComponent(accent, 115)
        }
        private val tapRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            color = ColorUtils.setAlphaComponent(accent, 220)
        }

        override fun onDraw(canvas: Canvas) {
            activeKeyBox?.let { kb ->
                canvas.drawRect(kb.left, kb.top, kb.right, kb.bottom, highlightPaint)
            }
            if (lastTapX >= 0f && lastTapY >= 0f) {
                canvas.drawCircle(lastTapX, lastTapY, 8f * density, tapRingPaint)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val x = event.x
                    val y = event.y
                    val boxes = keyBoxesProvider()
                    if (boxes.isEmpty()) return true
                    val hit = boxes.firstOrNull { x in it.left..it.right && y in it.top..it.bottom }
                        ?: boxes.minByOrNull { hypot((x - (it.left + it.right) * 0.5f).toDouble(), (y - (it.top + it.bottom) * 0.5f).toDouble()) }
                    activeKeyBox = hit
                    lastTapX = x
                    lastTapY = y
                    invalidate()
                    onTap(x, y, boxes, width, height, hit?.ch)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    activeKeyBox = null
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
