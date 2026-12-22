/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.ColorUtils
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.picker.PickerWindow
import org.fcitx.fcitx5.android.input.popup.PopupAction
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroStyle
import splitties.dimensions.dp
import splitties.views.imageResource
import kotlin.math.roundToInt

/**
 * 10-key Numeric Keypad supporting two layouts:
 * 1. Default (`wpNumpadSymbolStrip = false`): Authentic Windows 10 Mobile 4x4 numeric SIP grid
 *    (`1 2 3 ⌫ / 4 5 6 - / 7 8 9 ␣ / ABC 0 . ↵`, long-press ABC -> Symbol picker).
 * 2. Scrollable Symbol Strip (`wpNumpadSymbolStrip = true`): iFlytek-style vertical scrollable
 *    symbol roller along the left column (`+ - * / , . = : ...` with crisp hairline dividers).
 */
@SuppressLint("ViewConstructor")
class NumberKeyboard(
    context: Context,
    theme: Theme,
    private val useSymbolStrip: Boolean = AppPrefs.getInstance().keyboard.wpNumpadSymbolStrip.getValue()
) : BaseKeyboard(context, theme, if (useSymbolStrip) StripLayout else W10mDefaultLayout) {

    companion object {
        const val Name = "Number"

        private val RollerSymbols = listOf(
            "+", "-", "*", "/", ",", ".", "=", ":", ";",
            "(", ")", "%", "@", "#", "?", "!", "_", "~", "￥", "$"
        )

        /**
         * Authentic Windows 10 Mobile 4x4 numeric SIP layout:
         * 3 equal digit columns (0.26 each) + 1 function column (0.22).
         * Long-pressing ABC jumps directly to the Symbol picker.
         */
        val W10mDefaultLayout: List<List<KeyDef>> = listOf(
            listOf(
                NumPadKey("1", 0xffb1, 30f, 0.26f),
                NumPadKey("2", 0xffb2, 30f, 0.26f),
                NumPadKey("3", 0xffb3, 30f, 0.26f),
                BackspaceKey(0.22f)
            ),
            listOf(
                NumPadKey("4", 0xffb4, 30f, 0.26f),
                NumPadKey("5", 0xffb5, 30f, 0.26f),
                NumPadKey("6", 0xffb6, 30f, 0.26f),
                NumPadKey("-", 0xffad, 26f, 0.22f, KeyDef.Appearance.Variant.Alternative)
            ),
            listOf(
                NumPadKey("7", 0xffb7, 30f, 0.26f),
                NumPadKey("8", 0xffb8, 30f, 0.26f),
                NumPadKey("9", 0xffb9, 30f, 0.26f),
                MiniSpaceKey(0.22f)
            ),
            listOf(
                LayoutSwitchKey(
                    "ABC",
                    TextKeyboard.Name,
                    percentWidth = 0.26f,
                    longPressTo = PickerWindow.Key.Symbol.name
                ),
                NumPadKey("0", 0xffb0, 30f, 0.26f),
                NumPadKey(".", 0xffae, 26f, 0.26f, KeyDef.Appearance.Variant.Alternative),
                ReturnKey(0.22f)
            )
        )

        /**
         * Scrollable-strip numeric layout:
         * Left column (0.18, rows 0..2) is overlaid with a vertical scrollable symbol roller;
         * middle 3 columns (0.2133 each) hold 1-9 & 0; right column (0.18) holds ⌫, ␣, !?#, ↵.
         */
        val StripLayout: List<List<KeyDef>> = listOf(
            listOf(
                NumPadKey("+", 0xffab, 22f, 0.18f, KeyDef.Appearance.Variant.Alternative),
                NumPadKey("1", 0xffb1, 30f, 0.2133f),
                NumPadKey("2", 0xffb2, 30f, 0.2134f),
                NumPadKey("3", 0xffb3, 30f, 0.2133f),
                BackspaceKey(0.18f)
            ),
            listOf(
                NumPadKey("-", 0xffad, 22f, 0.18f, KeyDef.Appearance.Variant.Alternative),
                NumPadKey("4", 0xffb4, 30f, 0.2133f),
                NumPadKey("5", 0xffb5, 30f, 0.2134f),
                NumPadKey("6", 0xffb6, 30f, 0.2133f),
                MiniSpaceKey(0.18f)
            ),
            listOf(
                NumPadKey("*", 0xffaa, 22f, 0.18f, KeyDef.Appearance.Variant.Alternative),
                NumPadKey("7", 0xffb7, 30f, 0.2133f),
                NumPadKey("8", 0xffb8, 30f, 0.2134f),
                NumPadKey("9", 0xffb9, 30f, 0.2133f),
                LayoutSwitchKey("!?#", PickerWindow.Key.Symbol.name, 0.18f, KeyDef.Appearance.Variant.Alternative)
            ),
            listOf(
                LayoutSwitchKey(
                    "ABC",
                    TextKeyboard.Name,
                    percentWidth = 0.18f,
                    longPressTo = PickerWindow.Key.Symbol.name
                ),
                NumPadKey("0", 0xffb0, 30f, 0.4267f),
                NumPadKey(".", 0xffae, 26f, 0.2133f, KeyDef.Appearance.Variant.Alternative),
                ReturnKey(0.18f)
            )
        )
    }

    val backspace: ImageKeyView by lazy { findViewById(R.id.button_backspace) }
    val space: TextKeyView by lazy { findViewById(R.id.button_mini_space) }
    val `return`: ImageKeyView by lazy { findViewById(R.id.button_return) }

    private var symbolStripScroll: ScrollView? = null

    init {
        if (useSymbolStrip) {
            attachLeftSymbolRoller(context, theme)
        }
    }

    private fun attachLeftSymbolRoller(ctx: Context, theme: Theme) {
        // Hide the 3 placeholder keys in rows 0..2 col 0 so they never peek through the key seams
        // or intercept touch events underneath the roller.
        for (rowIdx in 0..2) {
            keyRows.getOrNull(rowIdx)?.getChildAt(0)?.apply {
                visibility = View.INVISIBLE
                isClickable = false
                isEnabled = false
            }
        }

        val accent = WpMetroStyle.currentAccent()
        val isDark = theme.isDark
        val themePrefs = ThemeManager.prefs
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val hMargin = dp(
            (if (landscape) themePrefs.keyHorizontalMarginLandscape else themePrefs.keyHorizontalMargin).getValue()
        )
        val vMargin = dp(
            (if (landscape) themePrefs.keyVerticalMarginLandscape else themePrefs.keyVerticalMargin).getValue()
        )
        val cornerRadiusPx = if (theme.isWindowsPhone) 0f else dp(themePrefs.keyRadius.getValue().toFloat())

        // Match the exact alternative function key color & optional border stroke of surrounding keys (ABC / ⌫ / ␣ / !?#)
        val stripBg = theme.altKeyBackgroundColor
        val textColor = theme.altKeyTextColor
        val dividerColor = ColorUtils.setAlphaComponent(textColor, if (isDark) 46 else 48)
        val pressedColor = ColorUtils.setAlphaComponent(accent, if (isDark) 160 else 100)

        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        val itemHeight = dp(44)
        val dividerHeight = (1f * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)

        RollerSymbols.forEachIndexed { idx, sym ->
            val cell = TextView(ctx).apply {
                text = sym
                textSize = 20f
                gravity = Gravity.CENTER
                setTextColor(textColor)
                typeface = WpMetroFonts.keyboardTypeface(ctx)
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(pressedColor))
                    addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
                }
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    InputFeedbacks.soundEffect(InputFeedbacks.SoundEffect.Standard)
                    InputFeedbacks.hapticFeedback(this)
                    onAction(KeyAction.CommitAction(sym), KeyActionListener.Source.Keyboard)
                }
            }
            column.addView(cell, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                itemHeight
            ))
            if (idx < RollerSymbols.lastIndex) {
                column.addView(View(ctx).apply {
                    setBackgroundColor(dividerColor)
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dividerHeight
                ).apply {
                    marginStart = dp(10)
                    marginEnd = dp(10)
                })
            }
        }

        val roller = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerRadiusPx
                setColor(stripBg)
                if (themePrefs.keyBorder.getValue() && themePrefs.keyBorderStroke.getValue()) {
                    setStroke(dp(1), theme.keyShadowColor)
                }
            }
            clipToOutline = cornerRadiusPx > 0f
            addView(column, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }

        // Outer slot matches the exact 0.18 x 0.75 cell grid of rows 0..2 col 0 with ZERO ConstraintLayout margins;
        // inset the roller inside via FrameLayout margins = (hMargin, vMargin, hMargin, vMargin) so all 4 seams
        // align pixel-for-pixel with ABC below and 1 / 4 / 7 on the right.
        val slotWrapper = FrameLayout(ctx).apply {
            addView(
                roller,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ).apply {
                    setMargins(hMargin, vMargin, hMargin, vMargin)
                }
            )
        }

        val lp = ConstraintLayout.LayoutParams(0, 0).apply {
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            horizontalBias = 0f
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            verticalBias = 0f
            matchConstraintPercentWidth = 0.18f
            matchConstraintPercentHeight = 0.75f
        }
        addView(slotWrapper, lp)
        symbolStripScroll = roller
    }

    override fun onReturnDrawableUpdate(returnDrawable: Int) {
        `return`.img.imageResource = returnDrawable
    }

    @SuppressLint("MissingSuperCall")
    override fun onPopupAction(action: PopupAction) {
        // leave empty on purpose to disable popup in NumberKeyboard
    }
}
