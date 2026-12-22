/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.input.clipboard

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayout
import org.fcitx.fcitx5.android.data.clipboard.db.ClipboardEntry
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.wp.WpL10n
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui
import java.text.BreakIterator
import java.util.Locale

/**
 * In-keyboard Windows Phone Metro Big-Bang ("拆词") panel for Clipboard entries.
 * Splits a clipboard item into natural words (ICU Chinese word BreakIterator) or individual
 * characters, letting users tap segments to commit or copy directly without leaving the chat app.
 */
class ClipboardSplitUi(
    override val ctx: Context,
    private val theme: Theme
) : Ui {

    private var currentEntry: ClipboardEntry? = null
    private var charMode = false
    private var segments: List<String> = emptyList()
    private val selectedIndices = linkedSetOf<Int>()

    var onCommit: ((String) -> Unit)? = null
    var onCopy: ((String) -> Unit)? = null
    var onEdit: ((ClipboardEntry) -> Unit)? = null
    var onClose: (() -> Unit)? = null

    private fun tr(zh: String, en: String) = WpL10n.t(ctx, zh, en)

    private val isDark = theme.isDark
    private val surfaceBg = if (isDark) 0xFF1F1F1F.toInt() else 0xFFDCDCDC.toInt()
    private val chipNormalBg = if (isDark) 0xFF333333.toInt() else 0xFFFFFFFF.toInt()
    private val chipNormalBorder = if (isDark) 0xFF4C4C4C.toInt() else 0xFFB8B8B8.toInt()
    private val chipTextNormal = theme.keyTextColor
    private val accent = theme.accentKeyBackgroundColor
    private val accentText = theme.accentKeyTextColor

    private val modeWordBtn = makeMiniTab(tr("按词", "Words")) {
        if (charMode) {
            charMode = false
            rebuildSegments()
        }
    }

    private val modeCharBtn = makeMiniTab(tr("按字", "Chars")) {
        if (!charMode) {
            charMode = true
            rebuildSegments()
        }
    }

    private val selectAllBtn = makeMiniAction(tr("全选", "All")) {
        if (selectedIndices.size == segments.size) {
            selectedIndices.clear()
        } else {
            selectedIndices.clear()
            for (i in segments.indices) selectedIndices.add(i)
        }
        renderChips()
    }

    private val closeBtn = makeMiniAction(tr("返回", "Back")) {
        onClose?.invoke()
    }

    private val chipsBox = FlexboxLayout(ctx).apply {
        flexWrap = FlexWrap.WRAP
        setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(8))
    }

    private val scroller = ScrollView(ctx).apply {
        isVerticalScrollBarEnabled = true
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        addView(
            chipsBox,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private val commitBtn = makeBottomButton(tr("上屏所选", "Insert"), filled = true) {
        val out = buildSelectedText()
        if (out.isNotEmpty()) onCommit?.invoke(out)
    }

    private val copyBtn = makeBottomButton(tr("复制", "Copy"), filled = false) {
        val out = buildSelectedText()
        if (out.isNotEmpty()) onCopy?.invoke(out)
    }

    private val editBtn = makeBottomButton(tr("编辑", "Edit"), filled = false) {
        currentEntry?.let { onEdit?.invoke(it) }
    }

    override val root: LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(surfaceBg)

        // Top compact control strip
        val topBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(4))
            addView(modeWordBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = ctx.dp(4) })
            addView(modeCharBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = ctx.dp(8) })
            addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            addView(selectAllBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = ctx.dp(6) })
            addView(closeBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        addView(topBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // Scrollable segmented chips area
        addView(scroller, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        // Bottom Metro action row
        val bottomBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(6))
            addView(commitBtn, LinearLayout.LayoutParams(0, ctx.dp(38), 1.6f).apply {
                marginEnd = ctx.dp(6)
            })
            addView(copyBtn, LinearLayout.LayoutParams(0, ctx.dp(38), 1f).apply {
                marginEnd = ctx.dp(6)
            })
            addView(editBtn, LinearLayout.LayoutParams(0, ctx.dp(38), 0.9f))
        }
        addView(bottomBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    fun bindEntry(entry: ClipboardEntry) {
        currentEntry = entry
        charMode = false
        rebuildSegments()
    }

    private fun rebuildSegments() {
        val text = currentEntry?.text ?: ""
        selectedIndices.clear()
        segments = if (charMode) segmentByChar(text) else segmentByWord(text)
        updateModeTabStyles()
        renderChips()
        scroller.scrollTo(0, 0)
    }

    private fun updateModeTabStyles() {
        styleTab(modeWordBtn, !charMode)
        styleTab(modeCharBtn, charMode)
    }

    private fun styleTab(tv: TextView, active: Boolean) {
        tv.setTextColor(if (active) accentText else chipTextNormal)
        tv.typeface = if (active) WpMetroFonts.semibold(ctx) else WpMetroFonts.regular(ctx)
        tv.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 0f
            setColor(if (active) accent else chipNormalBg)
            setStroke(ctx.dp(1), if (active) accent else chipNormalBorder)
        }
    }

    private fun renderChips() {
        chipsBox.removeAllViews()
        val padH = ctx.dp(10)
        val padV = ctx.dp(6)
        val gap = ctx.dp(5)

        segments.forEachIndexed { idx, seg ->
            val isSelected = selectedIndices.contains(idx)
            val chip = TextView(ctx).apply {
                text = seg
                textSize = 14.5f
                typeface = if (isSelected) WpMetroFonts.semibold(ctx) else WpMetroFonts.regular(ctx)
                setTextColor(if (isSelected) accentText else chipTextNormal)
                setPadding(padH, padV, padH, padV)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(if (isSelected) accent else chipNormalBg)
                    setStroke(ctx.dp(1), if (isSelected) accent else chipNormalBorder)
                }
                setOnClickListener {
                    if (selectedIndices.contains(idx)) {
                        selectedIndices.remove(idx)
                    } else {
                        selectedIndices.add(idx)
                    }
                    renderChips()
                }
            }
            val lp = FlexboxLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, gap, gap)
            }
            chipsBox.addView(chip, lp)
        }

        val count = selectedIndices.size
        commitBtn.text = if (count > 0) {
            tr("上屏所选 ($count)", "Insert ($count)")
        } else {
            tr("点选词块上屏", "Tap chips")
        }
        commitBtn.alpha = if (count > 0) 1f else 0.45f
        copyBtn.alpha = if (count > 0) 1f else 0.45f
        selectAllBtn.text = if (segments.isNotEmpty() && count == segments.size) {
            tr("清空", "Clear")
        } else {
            tr("全选", "All")
        }
    }

    private fun buildSelectedText(): String {
        if (selectedIndices.isEmpty()) return ""
        val ordered = selectedIndices.sorted()
        val sb = StringBuilder()
        ordered.forEachIndexed { pos, idx ->
            val token = segments.getOrNull(idx) ?: return@forEachIndexed
            if (pos > 0 && sb.isNotEmpty()) {
                val prevLast = sb.last()
                val curFirst = token.first()
                // Insert a single space when joining two adjacent ASCII alphanumeric tokens
                if (prevLast.isAsciiWord() && curFirst.isAsciiWord()) {
                    sb.append(' ')
                }
            }
            sb.append(token)
        }
        return sb.toString()
    }

    private fun Char.isAsciiWord(): Boolean =
        this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

    private fun segmentByWord(input: String): List<String> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return emptyList()
        val result = ArrayList<String>()
        // Keep URLs / emails as atomic tokens before ICU word breaking
        val urlRegex = Regex("""https?://\S+|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
        var cursor = 0
        for (m in urlRegex.findAll(trimmed)) {
            if (m.range.first > cursor) {
                appendIcuWords(trimmed.substring(cursor, m.range.first), result)
            }
            result.add(m.value)
            cursor = m.range.last + 1
        }
        if (cursor < trimmed.length) {
            appendIcuWords(trimmed.substring(cursor), result)
        }
        return result.take(180)
    }

    private fun appendIcuWords(chunk: String, out: MutableList<String>) {
        val iter = BreakIterator.getWordInstance(Locale.CHINA)
        iter.setText(chunk)
        var start = iter.first()
        var end = iter.next()
        while (end != BreakIterator.DONE) {
            val token = chunk.substring(start, end).trim()
            if (token.isNotEmpty()) {
                out.add(token)
            }
            start = end
            end = iter.next()
        }
    }

    private fun segmentByChar(input: String): List<String> {
        val result = ArrayList<String>()
        var i = 0
        while (i < input.length && result.size < 220) {
            val cp = input.codePointAt(i)
            val charCount = Character.charCount(cp)
            val s = input.substring(i, i + charCount)
            if (!s.isBlank()) {
                result.add(s)
            }
            i += charCount
        }
        return result
    }

    private fun makeMiniTab(label: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
        text = label
        textSize = 12.5f
        gravity = Gravity.CENTER
        setPadding(ctx.dp(10), ctx.dp(4), ctx.dp(10), ctx.dp(4))
        setOnClickListener { onClick() }
    }

    private fun makeMiniAction(label: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
        text = label
        textSize = 12.5f
        typeface = WpMetroFonts.regular(ctx)
        setTextColor(chipTextNormal)
        gravity = Gravity.CENTER
        setPadding(ctx.dp(10), ctx.dp(4), ctx.dp(10), ctx.dp(4))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 0f
            setColor(chipNormalBg)
            setStroke(ctx.dp(1), chipNormalBorder)
        }
        setOnClickListener { onClick() }
    }

    private fun makeBottomButton(label: String, filled: Boolean, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            text = label
            textSize = 13.5f
            gravity = Gravity.CENTER
            typeface = if (filled) WpMetroFonts.semibold(ctx) else WpMetroFonts.regular(ctx)
            setTextColor(if (filled) accentText else chipTextNormal)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(if (filled) accent else chipNormalBg)
                setStroke(ctx.dp(1), if (filled) accent else chipNormalBorder)
            }
            setOnClickListener { onClick() }
        }
}
