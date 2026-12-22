/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.data.clipboard.ClipboardManager
import org.fcitx.fcitx5.android.data.clipboard.db.ClipboardEntry
import org.fcitx.fcitx5.android.databinding.ActivityClipboardEditBinding
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroStyle
import org.fcitx.fcitx5.android.input.wp.WpMetroTilt
import org.fcitx.fcitx5.android.utils.clipboardManager
import org.fcitx.fcitx5.android.utils.inputMethodManager
import org.fcitx.fcitx5.android.utils.str
import kotlin.math.roundToInt

class ClipboardEditActivity : Activity() {

    private val scope: CoroutineScope = MainScope()

    private lateinit var editText: EditText

    private var entryId: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.attributes.gravity = Gravity.TOP
        val accent = WpMetroStyle.currentAccent()
        val d = resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()

        val binding = ActivityClipboardEditBinding.inflate(layoutInflater).apply {
            editText = clipboardEditText
            clipboardEditTitle.typeface = WpMetroFonts.semibold(this@ClipboardEditActivity)
            clipboardEditText.apply {
                typeface = WpMetroFonts.regular(this@ClipboardEditActivity)
                setTextColor(Color.WHITE)
                setHintTextColor(0xFF777777.toInt())
                val makeInputBg = { focused: Boolean ->
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 0f
                        setColor(0xFF0E0E0E.toInt())
                        setStroke(dp(1.5f), if (focused) accent else 0xFF555555.toInt())
                    }
                }
                background = makeInputBg(true)
                setOnFocusChangeListener { _, hasFocus ->
                    background = makeInputBg(hasFocus)
                }
            }

            fun styleBtn(btn: Button, primary: Boolean) {
                btn.typeface = WpMetroFonts.semibold(this@ClipboardEditActivity)
                btn.isAllCaps = false
                btn.setTextColor(Color.WHITE)
                val normalFill = if (primary) accent else 0xFF141414.toInt()
                val normalStroke = if (primary) accent else 0xFF666666.toInt()
                val pressedFill = if (primary) {
                    ColorUtils.blendARGB(accent, Color.WHITE, 0.22f)
                } else {
                    ColorUtils.setAlphaComponent(accent, 90)
                }
                btn.background = StateListDrawable().apply {
                    addState(
                        intArrayOf(android.R.attr.state_pressed),
                        GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 0f
                            setColor(pressedFill)
                            setStroke(dp(1.5f), accent)
                        }
                    )
                    addState(
                        intArrayOf(),
                        GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 0f
                            setColor(normalFill)
                            setStroke(dp(1.5f), normalStroke)
                        }
                    )
                }
                WpMetroTilt.attach(btn, maxTiltDeg = 2.4f, pressScale = 0.97f)
            }

            styleBtn(clipboardEditCopy, primary = false)
            styleBtn(clipboardEditCancel, primary = false)
            styleBtn(clipboardEditOk, primary = true)

            clipboardEditCancel.setOnClickListener { finish() }
            clipboardEditOk.setOnClickListener { finishEditing() }
            clipboardEditCopy.setOnClickListener { finishEditing(copy = true) }
        }
        setContentView(binding.root)
        window.setLayout(
            (resources.displayMetrics.widthPixels - dp(24f)).coerceAtMost(dp(420f)),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
        inputMethodManager.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
        processIntent(intent)
    }

    private fun finishEditing(copy: Boolean = false) {
        val str = editText.str
        scope.launch {
            ClipboardManager.updateText(entryId, str)
            if (copy) {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("", str))
            }
        }
        finish()
    }

    private fun setEntry(entry: ClipboardEntry) {
        entryId = entry.id
        editText.setText(entry.text)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        processIntent(intent)
    }

    private fun processIntent(intent: Intent) {
        scope.launch {
            intent.run {
                if (getBooleanExtra(LAST_ENTRY, false)) {
                    ClipboardManager.lastEntry
                } else {
                    ClipboardManager.get(getIntExtra(ENTRY_ID, -1))
                }
            }?.let { setEntry(it) }
        }
    }

    override fun onStop() {
        super.onStop()
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        const val ENTRY_ID = "id"
        const val LAST_ENTRY = "last_entry"
    }
}
