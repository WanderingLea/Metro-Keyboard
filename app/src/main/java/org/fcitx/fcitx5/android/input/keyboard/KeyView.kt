/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.FloatRange
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.updateLayoutParams
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.data.theme.ThemePrefs.PunctuationPosition
import org.fcitx.fcitx5.android.input.AutoScaleTextView
import org.fcitx.fcitx5.android.input.keyboard.KeyDef.Appearance.Border
import org.fcitx.fcitx5.android.input.keyboard.KeyDef.Appearance.Variant
import org.fcitx.fcitx5.android.utils.styledFloat
import org.fcitx.fcitx5.android.utils.unset
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.centerHorizontally
import splitties.views.dsl.constraintlayout.centerInParent
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.parentId
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.existingOrNewId
import splitties.views.imageResource
import splitties.views.padding
import kotlin.math.min
import kotlin.math.roundToInt

abstract class KeyView(ctx: Context, val theme: Theme, val def: KeyDef.Appearance) :
    CustomGestureView(ctx) {

    val bordered: Boolean
    val borderStroke: Boolean
    val rippled: Boolean
    val radius: Float
    val hMargin: Int
    val vMargin: Int

    init {
        val prefs = ThemeManager.prefs
        bordered = prefs.keyBorder.getValue()
        borderStroke = prefs.keyBorderStroke.getValue()
        rippled = prefs.keyRippleEffect.getValue()
        radius = dp(prefs.keyRadius.getValue().toFloat())
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val hMarginPref =
            if (landscape) prefs.keyHorizontalMarginLandscape else prefs.keyHorizontalMargin
        val vMarginPref =
            if (landscape) prefs.keyVerticalMarginLandscape else prefs.keyVerticalMargin
        hMargin = if (def.margin) dp(hMarginPref.getValue()) else 0
        vMargin = if (def.margin) dp(vMarginPref.getValue()) else 0
    }

    private val cachedLocation = intArrayOf(0, 0)
    private val cachedBounds = Rect()
    private var boundsValid = false
    val bounds: Rect
        get() = cachedBounds.also {
            if (!boundsValid) updateBounds()
        }

    /**
     * KeyView content left margin, in percentage of parent width
     */
    @FloatRange(0.0, 1.0)
    var layoutMarginLeft = 0f

    /**
     * KeyView content right margin, in percentage of parent width
     */
    @FloatRange(0.0, 1.0)
    var layoutMarginRight = 0f

    /**
     * [KeyView] contains 2 parts: `TouchEventView` and `AppearanceView`.
     *
     * `TouchEventView` is the outer [CustomGestureView] that handles touch events.
     *
     * `AppearanceView` in the inner [ConstraintLayout], it can be smaller than its parent,
     * and holds the [bounds] for popup.
     */
    protected val appearanceView = constraintLayout {
        // sync any state from parent
        isDuplicateParentStateEnabled = true
    }

    protected val effectiveVariant: Variant =
        if (theme.isWindowsPhone && def.variant == Variant.Accent && !AppPrefs.getInstance().keyboard.wpHighlightEnterKey.getValue()) {
            Variant.Alternative
        } else {
            def.variant
        }

    init {
        // trigger setEnabled(true)
        isEnabled = true
        isClickable = true
        isHapticFeedbackEnabled = false
        if (def.viewId > 0) {
            id = def.viewId
        }
        // key border
        if (theme.isWindowsPhone) {
            val bkgColor = when (effectiveVariant) {
                Variant.Normal, Variant.AltForeground -> theme.keyBackgroundColor
                Variant.Alternative -> theme.altKeyBackgroundColor
                Variant.Accent -> theme.accentKeyBackgroundColor
            }
            val pressedColor = if (effectiveVariant == Variant.Accent) {
                ColorUtils.blendARGB(theme.accentKeyBackgroundColor, theme.backgroundColor, 0.28f)
            } else {
                theme.accentKeyBackgroundColor
            }
            val wpRadius = 0f
            appearanceView.background = KeyPressDrawable(
                insetRadiusDrawable(hMargin, vMargin, wpRadius, bkgColor),
                insetRadiusDrawable(hMargin, vMargin, wpRadius, pressedColor)
            )
            appearanceView.foreground = null
        } else if ((bordered && def.border != Border.Off) || def.border == Border.On) {
            val bkgColor = when (def.variant) {
                Variant.Normal, Variant.AltForeground -> theme.keyBackgroundColor
                Variant.Alternative -> theme.altKeyBackgroundColor
                Variant.Accent -> theme.accentKeyBackgroundColor
            }
            val borderOrShadowWidth = dp(1)
            // background: key border
            appearanceView.background = if (borderStroke) borderedKeyBackgroundDrawable(
                bkgColor, theme.keyShadowColor,
                radius, borderOrShadowWidth, hMargin, vMargin
            ) else shadowedKeyBackgroundDrawable(
                bkgColor, theme.keyShadowColor,
                radius, borderOrShadowWidth, hMargin, vMargin
            )
            // foreground: press highlight or ripple
            setupPressHighlight()
        } else {
            // normal press highlight for keys without special background
            // special background is handled in `onSizeChanged()`
            if (def.border != Border.Special) {
                setupPressHighlight()
            }
        }
        add(appearanceView, lParams(matchParent, matchParent))
    }

    private var lastWpPressed = false

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        if (theme.isWindowsPhone) {
            val pressed = isPressed
            if (pressed != lastWpPressed) {
                lastWpPressed = pressed
                onWpPressedChanged(pressed)
            }
        }
    }

    protected open fun onWpPressedChanged(pressed: Boolean) {}

    private fun setupPressHighlight(mask: Drawable? = null) {
        appearanceView.foreground = if (rippled) {
            RippleDrawable(
                ColorStateList.valueOf(theme.keyPressHighlightColor), null,
                // ripple should be masked with an opaque color
                mask ?: highlightMaskDrawable(Color.WHITE)
            )
        } else if (bordered && borderStroke) {
            KeyPressDrawable(
                ColorDrawable(Color.TRANSPARENT),
                borderedKeyBackgroundDrawable(
                    Color.TRANSPARENT, theme.keyShadowColor,
                    radius, dp(2), hMargin, vMargin
                )
            )
        } else {
            KeyPressDrawable(
                ColorDrawable(Color.TRANSPARENT),
                mask ?: highlightMaskDrawable(theme.keyPressHighlightColor)
            )
        }
    }

    private fun highlightMaskDrawable(@ColorInt color: Int): Drawable {
        return if (bordered) insetRadiusDrawable(hMargin, vMargin, radius, color)
        else InsetDrawable(ColorDrawable(color), hMargin, vMargin, hMargin, vMargin)
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        appearanceView.alpha = if (enabled) 1f else styledFloat(android.R.attr.disabledAlpha)
    }

    fun updateBounds() {
        val (x, y) = cachedLocation.also { appearanceView.getLocationInWindow(it) }
        cachedBounds.set(x, y, x + appearanceView.width, y + appearanceView.height)
        boundsValid = true
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        boundsValid = false
        if (layoutMarginLeft != 0f || layoutMarginRight != 0f) {
            val w = right - left
            val h = bottom - top
            val layoutWidth = (w * (1f - layoutMarginLeft - layoutMarginRight)).roundToInt()
            appearanceView.updateLayoutParams<LayoutParams> {
                leftMargin = (w * layoutMarginLeft).roundToInt()
                rightMargin = (w * layoutMarginRight).roundToInt()
            }
            // sets `measuredWidth` and `measuredHeight` of `AppearanceView`
            // https://developer.android.com/guide/topics/ui/how-android-draws#measure
            appearanceView.measure(
                MeasureSpec.makeMeasureSpec(layoutWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
            )
        }
        super.onLayout(changed, left, top, right, bottom)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (bordered || theme.isWindowsPhone) return
        when (def.viewId) {
            R.id.button_space -> {
                val bkgRadius = dp(3f)
                val minHeight = dp(26)
                val hInset = dp(10)
                val vInset = if (h < minHeight) 0 else min((h - minHeight) / 2, dp(16))
                appearanceView.background = insetRadiusDrawable(
                    hInset, vInset, bkgRadius, theme.spaceBarColor
                )
                // InsetDrawable sets padding to container view; remove padding to prevent text from bing clipped
                appearanceView.padding = 0
                // apply press highlight for background area
                setupPressHighlight(
                    insetRadiusDrawable(
                        hInset, vInset, bkgRadius,
                        if (rippled) Color.WHITE else theme.keyPressHighlightColor
                    )
                )
            }
            R.id.button_return -> {
                val drawableSize = min(min(w, h), dp(35))
                val hInset = (w - drawableSize) / 2
                val vInset = (h - drawableSize) / 2
                appearanceView.background = insetOvalDrawable(
                    hInset, vInset, theme.accentKeyBackgroundColor
                )
                appearanceView.padding = 0
                setupPressHighlight(
                    insetOvalDrawable(
                        hInset, vInset, if (rippled) Color.WHITE else theme.keyPressHighlightColor
                    )
                )
            }
        }
    }
}

@SuppressLint("ViewConstructor")
open class TextKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.Text) :
    KeyView(ctx, theme, def) {
    private val isWpSpaceKey = theme.isWindowsPhone && def.viewId == R.id.button_space
    private val isWpSymbolSwitchKey = theme.isWindowsPhone && def.displayText == "&123"

    private var normalMainTextColor: Int = when {
        isWpSpaceKey -> theme.candidateCommentColor
        effectiveVariant == Variant.Normal -> theme.keyTextColor
        effectiveVariant == Variant.AltForeground || effectiveVariant == Variant.Alternative -> theme.altKeyTextColor
        else -> theme.accentKeyTextColor
    }

    val mainText = view(::AutoScaleTextView) {
        isClickable = false
        isFocusable = false
        background = null
        text = def.displayText
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, def.textSize)
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
        setTypeface(org.fcitx.fcitx5.android.input.wp.WpMetroFonts.keyboardTypeface(ctx), def.textStyle)
        setTextColor(normalMainTextColor)
    }

    // Picker cells are recycled. Keep their bound colour across press/release.
    fun bindPickerColor(color: Int) {
        normalMainTextColor = color
        mainText.setTextColor(if (isPressed) theme.accentKeyTextColor else color)
    }

    private var wpSpaceGripperPaint: Paint? = null
    private var wpSpaceGripperView: View? = null
    private var wpCornerDotsView: AutoScaleTextView? = null

    init {
        appearanceView.apply {
            add(mainText, lParams(wrapContent, wrapContent) {
                centerInParent()
            })
            if (isWpSpaceKey) {
                // W10M authentic subtle "=" gripper bars centered near top of spacebar
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = theme.candidateCommentColor
                    style = Paint.Style.FILL
                }
                wpSpaceGripperPaint = paint
                val gripper = object : View(ctx) {
                    override fun onDraw(canvas: Canvas) {
                        val barH = dp(1.2f).coerceAtLeast(1f)
                        canvas.drawRect(0f, 0f, width.toFloat(), barH, paint)
                        canvas.drawRect(0f, height - barH, width.toFloat(), height.toFloat(), paint)
                    }
                }.apply {
                    isClickable = false
                    isFocusable = false
                }
                wpSpaceGripperView = gripper
                add(gripper, lParams(dp(12), dp(4)) {
                    centerHorizontally()
                    topToTop = parentId
                    topMargin = vMargin + dp(4)
                })
            } else if (isWpSymbolSwitchKey) {
                // Swipe up for more symbols
                val dots = view(::AutoScaleTextView) {
                    isClickable = false
                    isFocusable = false
                    text = "↑"
                    setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f)
                    setTextColor(theme.candidateCommentColor)
                }
                wpCornerDotsView = dots
                add(dots, lParams(wrapContent, wrapContent) {
                    topToTop = parentId
                    leftToLeft = parentId
                    topMargin = vMargin + dp(1)
                    leftMargin = hMargin + dp(4)
                })
            }
        }
    }

    override fun onWpPressedChanged(pressed: Boolean) {
        val fg = if (pressed) theme.accentKeyTextColor else normalMainTextColor
        mainText.setTextColor(fg)
        wpSpaceGripperPaint?.let {
            it.color = if (pressed) theme.accentKeyTextColor else theme.candidateCommentColor
            wpSpaceGripperView?.invalidate()
        }
        wpCornerDotsView?.setTextColor(
            if (pressed) theme.accentKeyTextColor else theme.candidateCommentColor
        )
    }
}

@SuppressLint("ViewConstructor")
class AltTextKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.AltText) :
    TextKeyView(ctx, theme, def) {
    private val normalAltTextColor: Int = when {
        effectiveVariant == Variant.Accent -> theme.accentKeyTextColor
        theme.isWindowsPhone -> theme.candidateCommentColor
        else -> theme.altKeyTextColor
    }

    val altText = view(::AutoScaleTextView) {
        isClickable = false
        isFocusable = false
        // TODO hardcoded alt text size
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.666667f)
        setTypeface(org.fcitx.fcitx5.android.input.wp.WpMetroFonts.keyboardTypeface(ctx), Typeface.BOLD)
        text = def.altText
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
        setTextColor(normalAltTextColor)
    }

    init {
        appearanceView.apply {
            add(altText, lParams(wrapContent, wrapContent))
        }
        applyLayout(resources.configuration.orientation)
    }

    private fun applyTopRightAltTextPosition() {
        mainText.updateLayoutParams<ConstraintLayout.LayoutParams> {
            // reset
            topMargin = 0
            bottomToTop = unset
            // set
            topToTop = parentId
            bottomToBottom = parentId
        }
        altText.visibility = View.VISIBLE
        altText.updateLayoutParams<ConstraintLayout.LayoutParams> {
            // reset
            bottomToBottom = unset; bottomMargin = 0
            // set
            topToTop = parentId; topMargin = vMargin
            leftToLeft = unset
            rightToRight = parentId; rightMargin = hMargin + dp(4)
        }
    }

    private fun applyBottomAltTextPosition() {
        mainText.updateLayoutParams<ConstraintLayout.LayoutParams> {
            // reset
            bottomToBottom = unset
            // set
            topToTop = parentId; topMargin = vMargin
            bottomToTop = altText.existingOrNewId
        }
        altText.visibility = View.VISIBLE
        altText.updateLayoutParams<ConstraintLayout.LayoutParams> {
            // reset
            topToTop = unset; topMargin = 0
            rightMargin = 0
            // set
            leftToLeft = parentId
            rightToRight = parentId
            bottomToBottom = parentId; bottomMargin = vMargin + dp(2)
        }
    }

    private fun applyNoAltTextPosition() {
        mainText.updateLayoutParams<ConstraintLayout.LayoutParams> {
            // reset
            topMargin = 0
            bottomToTop = unset
            // set
            topToTop = parentId
            bottomToBottom = parentId
        }
        altText.visibility = View.GONE
    }

    private fun applyLayout(orientation: Int) {
        when (ThemeManager.prefs.punctuationPosition.getValue()) {
            PunctuationPosition.Bottom -> when (orientation) {
                Configuration.ORIENTATION_LANDSCAPE -> applyTopRightAltTextPosition()
                else -> applyBottomAltTextPosition()
            }
            PunctuationPosition.TopRight -> applyTopRightAltTextPosition()
            PunctuationPosition.None -> applyNoAltTextPosition()
        }
    }

    override fun onWpPressedChanged(pressed: Boolean) {
        super.onWpPressedChanged(pressed)
        altText.setTextColor(if (pressed) theme.accentKeyTextColor else normalAltTextColor)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        if (ThemeManager.prefs.punctuationPosition.getValue() == PunctuationPosition.TopRight) {
            return
        }
        applyLayout(newConfig.orientation)
    }
}

@SuppressLint("ViewConstructor")
class ImageKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.Image) :
    KeyView(ctx, theme, def) {
    val img = imageView { configure(theme, def.src, effectiveVariant) }

    init {
        appearanceView.apply {
            add(img, lParams(wrapContent, wrapContent) {
                centerInParent()
            })
        }
    }

    private val normalImgColor: Int = when (effectiveVariant) {
        Variant.Normal -> theme.keyTextColor
        Variant.AltForeground, Variant.Alternative -> theme.altKeyTextColor
        Variant.Accent -> theme.accentKeyTextColor
    }

    private val normalImgTint: ColorStateList = ColorStateList.valueOf(normalImgColor)

    private var pinyinHint: AutoScaleTextView? = null

    fun showPinyinHint(show: Boolean, composing: Boolean) {
        if (show && pinyinHint == null) {
            val hint = view(::AutoScaleTextView) {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.666667f)
                setTypeface(org.fcitx.fcitx5.android.input.wp.WpMetroFonts.keyboardTypeface(context), Typeface.BOLD)
                setTextColor(if (theme.isWindowsPhone) theme.candidateCommentColor else theme.altKeyTextColor)
            }
            appearanceView.apply {
                add(hint, lParams(wrapContent, wrapContent) {
                    topToTop = parentId
                    topMargin = vMargin
                    rightToRight = parentId
                    rightMargin = hMargin + dp(4)
                })
            }
            pinyinHint = hint
        }
        pinyinHint?.text = if (composing) {
            org.fcitx.fcitx5.android.input.wp.WpL10n.t(context, "分词", "Split")
        } else "'"
        pinyinHint?.visibility = if (show) View.VISIBLE else View.GONE
    }

    private var wpReturnTextView: AutoScaleTextView? = null

    /**
     * In W10M Chinese Pinyin mode, displays "确认" while composing instead of the Enter icon.
     */
    fun setWpReturnText(label: String?) {
        if (label.isNullOrEmpty()) {
            wpReturnTextView?.visibility = View.GONE
            img.visibility = View.VISIBLE
        } else {
            val tv = wpReturnTextView ?: view(::AutoScaleTextView) {
                isClickable = false
                isFocusable = false
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
                setTypeface(org.fcitx.fcitx5.android.input.wp.WpMetroFonts.keyboardTypeface(context), Typeface.NORMAL)
                setTextColor(if (isPressed) theme.accentKeyTextColor else normalImgColor)
            }.also {
                wpReturnTextView = it
                appearanceView.apply {
                    add(it, lParams(wrapContent, wrapContent) {
                        centerInParent()
                    })
                }
            }
            tv.text = label
            tv.visibility = View.VISIBLE
            img.visibility = View.GONE
        }
    }

    override fun onWpPressedChanged(pressed: Boolean) {
        img.imageTintList = if (pressed) {
            ColorStateList.valueOf(theme.accentKeyTextColor)
        } else {
            normalImgTint
        }
        wpReturnTextView?.setTextColor(if (pressed) theme.accentKeyTextColor else normalImgColor)
    }
}

private fun ImageView.configure(theme: Theme, @DrawableRes src: Int, variant: Variant) = apply {
    isClickable = false
    isFocusable = false
    imageTintList = ColorStateList.valueOf(
        when (variant) {
            Variant.Normal -> theme.keyTextColor
            Variant.AltForeground, Variant.Alternative -> theme.altKeyTextColor
            Variant.Accent -> theme.accentKeyTextColor
        }
    )
    imageResource = src
}

@SuppressLint("ViewConstructor")
class ImageTextKeyView(ctx: Context, theme: Theme, def: KeyDef.Appearance.ImageText) :
    TextKeyView(ctx, theme, def) {
    val img = imageView {
        configure(theme, def.src, effectiveVariant)
    }

    init {
        appearanceView.apply {
            add(img, lParams(dp(15), dp(15)))
        }
        // Pack smiley icon tightly above the comma symbol so there is no hollow gap between them
        img.updateLayoutParams<ConstraintLayout.LayoutParams> {
            centerHorizontally()
            topToTop = parentId
            bottomToTop = mainText.id
            verticalChainStyle = ConstraintLayout.LayoutParams.CHAIN_PACKED
        }
        mainText.updateLayoutParams<ConstraintLayout.LayoutParams> {
            centerHorizontally()
            topToBottom = img.id
            bottomToBottom = parentId
        }
        updateMargins(resources.configuration.orientation)
    }

    private fun updateMargins(orientation: Int) {
        when (orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> {
                img.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    bottomMargin = dp(0)
                    topMargin = dp(1)
                }
                mainText.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    topMargin = dp(-6)
                    bottomMargin = dp(1)
                }
            }
            else -> {
                img.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    bottomMargin = dp(0)
                    topMargin = dp(2)
                }
                mainText.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    topMargin = dp(-5)
                    bottomMargin = dp(2)
                }
            }
        }
    }

    private val normalIconTint: ColorStateList = ColorStateList.valueOf(
        when (effectiveVariant) {
            Variant.Normal -> theme.keyTextColor
            Variant.AltForeground, Variant.Alternative -> theme.altKeyTextColor
            Variant.Accent -> theme.accentKeyTextColor
        }
    )

    override fun onWpPressedChanged(pressed: Boolean) {
        super.onWpPressedChanged(pressed)
        img.imageTintList = if (pressed) {
            ColorStateList.valueOf(theme.accentKeyTextColor)
        } else {
            normalIconTint
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        updateMargins(newConfig.orientation)
    }
}
