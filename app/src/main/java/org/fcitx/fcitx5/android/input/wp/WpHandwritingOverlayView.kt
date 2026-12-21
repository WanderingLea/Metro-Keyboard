/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Transparent direct-on-keyboard Chinese handwriting ink overlay + pure-black Metro candidate strip.
 * Supports smooth quadratic Bezier ink rendering, live multi-stroke recognition, auto-commit after
 * pause (with instant 1-tap replacement from the candidate strip), and zero interference when idle.
 */
package org.fcitx.fcitx5.android.input.wp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import java.util.concurrent.Executors
import kotlin.math.roundToInt

@SuppressLint("ViewConstructor")
class WpHandwritingOverlayView(
    context: Context,
    private var accentColor: Int,
    private var isDarkTheme: Boolean
) : FrameLayout(context) {

    var onCommitChar: ((String) -> Unit)? = null
    var onReplaceLastChar: ((String) -> Unit)? = null
    var pauseTimeoutMs: Long = 700L
    var autoCommitOnPause: Boolean = true

    private val density = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).roundToInt()

    private val executor = Executors.newSingleThreadExecutor()
    private val strokes = ArrayList<ArrayList<WpHandwritingEngine.StrokePoint>>()
    private val paths = ArrayList<Path>()
    private var activeStroke: ArrayList<WpHandwritingEngine.StrokePoint>? = null
    private var activePath: Path? = null
    private var lastPtX = 0f
    private var lastPtY = 0f

    private var recognitionSeq = 0
    private var currentCandidates: List<String> = emptyList()
    private var autoCommittedInCurrentBatch = false

    val isWritingWindowActive: Boolean
        get() = activeStroke != null || strokes.isNotEmpty()

    val isCandidateBarVisible: Boolean
        get() = candidateBar.visibility == View.VISIBLE

    private val inkView: InkCanvasView
    private val candidateBar: LinearLayout
    private val candidateStrip: LinearLayout

    private val pauseCommitRunnable = Runnable {
        if (strokes.isNotEmpty() && activeStroke == null) {
            if (autoCommitOnPause && currentCandidates.isNotEmpty()) {
                val top = currentCandidates[0]
                autoCommittedInCurrentBatch = true
                clearInkOnly()
                onCommitChar?.invoke(top)
                // Keep candidate strip visible for 3.2s so user can tap an alternate character to replace
                removeCallbacks(hideReplaceStripRunnable)
                postDelayed(hideReplaceStripRunnable, 3200L)
            } else {
                clearInkOnly()
            }
        }
    }

    private val hideReplaceStripRunnable = Runnable {
        if (strokes.isEmpty() && activeStroke == null) {
            clearAll()
        }
    }

    init {
        isClickable = false
        isFocusable = false

        inkView = InkCanvasView(context)
        addView(inkView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Compact pure-black Metro candidate bar docked at the top edge of the keyboard
        candidateBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(if (isDarkTheme) 0xF0111111.toInt() else 0xF0F2F2F2.toInt())
            visibility = View.GONE
            elevation = 8f * density
        }

        val scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        candidateStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), 0)
        }
        scroller.addView(candidateStrip)
        candidateBar.addView(scroller, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        val clearBtn = TextView(context).apply {
            text = "✕"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(if (isDarkTheme) 0xFFCCCCCC.toInt() else 0xFF333333.toInt())
            setPadding(dp(14), 0, dp(14), 0)
            background = WpMetroViews.pressHighlight(accentColor)
            setOnClickListener { clearAll() }
        }
        candidateBar.addView(clearBtn, LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT
        ))

        addView(candidateBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(40), Gravity.TOP))

        // Warm up model asynchronously once created so first stroke has zero cold start
        executor.execute { WpHandwritingEngine.ensureLoaded(context.applicationContext) }
    }

    fun setThemeStyle(accent: Int, dark: Boolean) {
        accentColor = accent
        isDarkTheme = dark
        inkView.updatePaints()
        candidateBar.setBackgroundColor(if (dark) 0xF0111111.toInt() else 0xF0F2F2F2.toInt())
        inkView.invalidate()
    }

    private var barDownX = 0f
    private var barDownY = 0f
    private var barConvertedToStroke = false

    fun isTouchInsideCandidateBar(ev: MotionEvent): Boolean {
        if (candidateBar.visibility != View.VISIBLE) return false
        return ev.y <= candidateBar.bottom && ev.y >= candidateBar.top
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!isTouchInsideCandidateBar(ev) && !barConvertedToStroke) {
            return super.onInterceptTouchEvent(ev)
        }
        val slopPx = 12f * density
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                barDownX = ev.x
                barDownY = ev.y
                barConvertedToStroke = false
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (barConvertedToStroke) return true
                val dx = ev.x - barDownX
                val dy = ev.y - barDownY
                // If the user drags downward or strongly across from the top row while writing,
                // convert into a handwriting stroke instead of accidentally tapping a candidate!
                if (dy > slopPx || (kotlin.math.hypot(dx.toDouble(), dy.toDouble()) > slopPx * 1.4 && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 0.5)) {
                    barConvertedToStroke = true
                    beginStroke(
                        listOf(
                            WpHandwritingEngine.StrokePoint(barDownX, barDownY),
                            WpHandwritingEngine.StrokePoint(ev.x, ev.y)
                        )
                    )
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                barConvertedToStroke = false
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!barConvertedToStroke) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                appendPoint(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                barConvertedToStroke = false
                endStroke()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                barConvertedToStroke = false
                clearAll()
                return true
            }
        }
        return true
    }

    fun beginStroke(initialPoints: List<WpHandwritingEngine.StrokePoint>) {
        if (initialPoints.isEmpty()) return
        removeCallbacks(pauseCommitRunnable)
        removeCallbacks(hideReplaceStripRunnable)
        if (autoCommittedInCurrentBatch) {
            autoCommittedInCurrentBatch = false
            currentCandidates = emptyList()
        }
        val st = ArrayList<WpHandwritingEngine.StrokePoint>(initialPoints.size + 16)
        val path = Path()
        val p0 = initialPoints[0]
        path.moveTo(p0.x, p0.y)
        st.add(p0)
        lastPtX = p0.x
        lastPtY = p0.y
        for (i in 1 until initialPoints.size) {
            val p = initialPoints[i]
            val midX = (lastPtX + p.x) * 0.5f
            val midY = (lastPtY + p.y) * 0.5f
            path.quadTo(lastPtX, lastPtY, midX, midY)
            st.add(p)
            lastPtX = p.x
            lastPtY = p.y
        }
        activeStroke = st
        activePath = path
        strokes.add(st)
        paths.add(path)
        inkView.invalidate()
    }

    fun appendPoint(x: Float, y: Float) {
        val st = activeStroke ?: return
        val path = activePath ?: return
        val dx = x - lastPtX
        val dy = y - lastPtY
        if (dx * dx + dy * dy < 4f) return
        val midX = (lastPtX + x) * 0.5f
        val midY = (lastPtY + y) * 0.5f
        path.quadTo(lastPtX, lastPtY, midX, midY)
        st.add(WpHandwritingEngine.StrokePoint(x, y))
        lastPtX = x
        lastPtY = y
        inkView.invalidate()
    }

    fun endStroke() {
        val path = activePath
        if (path != null) {
            path.lineTo(lastPtX, lastPtY)
        }
        activeStroke = null
        activePath = null
        inkView.invalidate()

        val snapshot = strokes.map { it.toList() }
        val seq = ++recognitionSeq
        val appCtx = context.applicationContext
        executor.execute {
            val results = WpHandwritingEngine.recognize(appCtx, snapshot, maxResults = 16)
            post {
                if (seq != recognitionSeq) return@post
                currentCandidates = results
                renderCandidateStrip(results, isReplacementMode = false)
                removeCallbacks(pauseCommitRunnable)
                if (strokes.isNotEmpty() && activeStroke == null) {
                    postDelayed(pauseCommitRunnable, pauseTimeoutMs.coerceIn(350L, 1400L))
                }
            }
        }
    }

    private fun renderCandidateStrip(candidates: List<String>, isReplacementMode: Boolean) {
        candidateStrip.removeAllViews()
        if (candidates.isEmpty()) {
            candidateBar.visibility = View.GONE
            return
        }
        val textColor = if (isDarkTheme) Color.WHITE else 0xFF1A1A1A.toInt()
        val font = WpMetroFonts.keyboardTypeface(context)
        candidates.forEachIndexed { idx, ch ->
            val tv = TextView(context).apply {
                text = ch
                textSize = 19f
                typeface = font
                gravity = Gravity.CENTER
                setTextColor(if (idx == 0 && !isReplacementMode) accentColor else textColor)
                setPadding(dp(12), 0, dp(12), 0)
                minimumWidth = dp(40)
                background = WpMetroViews.pressHighlight(accentColor)
                setOnClickListener {
                    removeCallbacks(pauseCommitRunnable)
                    removeCallbacks(hideReplaceStripRunnable)
                    if (autoCommittedInCurrentBatch) {
                        onReplaceLastChar?.invoke(ch)
                    } else {
                        onCommitChar?.invoke(ch)
                    }
                    clearAll()
                }
            }
            candidateStrip.addView(tv, LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT
            ))
        }
        candidateBar.visibility = View.VISIBLE
    }

    private fun clearInkOnly() {
        strokes.clear()
        paths.clear()
        activeStroke = null
        activePath = null
        inkView.invalidate()
    }

    fun clearAll() {
        removeCallbacks(pauseCommitRunnable)
        removeCallbacks(hideReplaceStripRunnable)
        recognitionSeq++
        clearInkOnly()
        currentCandidates = emptyList()
        autoCommittedInCurrentBatch = false
        candidateStrip.removeAllViews()
        candidateBar.visibility = View.GONE
    }

    private inner class InkCanvasView(ctx: Context) : View(ctx) {
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 6.2f * density
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 3.2f * density
        }

        init {
            updatePaints()
        }

        fun updatePaints() {
            glowPaint.color = ColorUtils.setAlphaComponent(accentColor, 95)
            strokePaint.color = if (isDarkTheme) Color.WHITE else ColorUtils.setAlphaComponent(accentColor, 245)
        }

        override fun onDraw(canvas: Canvas) {
            if (paths.isEmpty()) return
            for (i in 0 until paths.size) {
                val p = paths[i]
                canvas.drawPath(p, glowPaint)
                canvas.drawPath(p, strokePaint)
            }
        }
    }
}
