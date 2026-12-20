/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.view.MotionEvent
import android.view.View
import androidx.annotation.Keep
import androidx.core.view.allViews
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.InputMethodEntry
import org.fcitx.fcitx5.android.core.KeyState
import org.fcitx.fcitx5.android.core.KeyStates
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreference
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.popup.PopupAction
import org.fcitx.fcitx5.android.input.wp.CaretArrowOverlayView
import org.fcitx.fcitx5.android.input.wp.CaretJoystickView
import org.fcitx.fcitx5.android.input.wp.WpJoystickAnimMode
import org.fcitx.fcitx5.android.input.wp.WpJoystickColorMode
import splitties.dimensions.dp
import splitties.views.imageResource
import kotlin.math.roundToInt

@SuppressLint("ViewConstructor")
class TextKeyboard(
    context: Context,
    theme: Theme
) : BaseKeyboard(context, theme, Layout) {

    enum class CapsState { None, Once, Lock }

    companion object {
        const val Name = "Text"

        val Layout: List<List<KeyDef>> = listOf(
            listOf(
                AlphabetKey("Q", "1"),
                AlphabetKey("W", "2"),
                AlphabetKey("E", "3"),
                AlphabetKey("R", "4"),
                AlphabetKey("T", "5"),
                AlphabetKey("Y", "6"),
                AlphabetKey("U", "7"),
                AlphabetKey("I", "8"),
                AlphabetKey("O", "9"),
                AlphabetKey("P", "0")
            ),
            listOf(
                AlphabetKey("A", "@"),
                AlphabetKey("S", "*"),
                AlphabetKey("D", "+"),
                AlphabetKey("F", "-"),
                AlphabetKey("G", "="),
                AlphabetKey("H", "/"),
                AlphabetKey("J", "#"),
                AlphabetKey("K", "("),
                AlphabetKey("L", ")")
            ),
            listOf(
                CapsKey(),
                AlphabetKey("Z", "'"),
                AlphabetKey("X", ":"),
                AlphabetKey("C", "\""),
                AlphabetKey("V", "?"),
                AlphabetKey("B", "!"),
                AlphabetKey("N", "~"),
                AlphabetKey("M", "\\"),
                BackspaceKey()
            ),
            listOf(
                // Symmetric left (0.13 + 0.09 + 0.09 = 0.31) and right (0.12 + 0.19 = 0.31)
                // so Spacebar (0.38, 0.31..0.69) sits dead-center at 50.0%
                LayoutSwitchKey("&123", "", percentWidth = 0.13f),
                EmojiPickerKey(0.09f, KeyDef.Appearance.Variant.Alternative),
                SymbolKey(",", 0.09f, KeyDef.Appearance.Variant.Normal),
                SpaceKey(),
                SymbolKey(".", 0.12f, KeyDef.Appearance.Variant.Normal),
                ReturnKey(0.19f)
            )
        )
    }

    val caps: ImageKeyView by lazy { findViewById(R.id.button_caps) }
    val backspace: ImageKeyView by lazy { findViewById(R.id.button_backspace) }
    val quickphrase: ImageKeyView by lazy { findViewById(R.id.button_quickphrase) }
    val lang: ImageKeyView? by lazy { findViewById(R.id.button_lang) }
    val space: TextKeyView by lazy { findViewById(R.id.button_space) }
    val `return`: ImageKeyView by lazy { findViewById(R.id.button_return) }

    private val showLangSwitchKey = AppPrefs.getInstance().keyboard.showLangSwitchKey

    @Keep
    private val showLangSwitchKeyListener = ManagedPreference.OnChangeListener<Boolean> { _, v ->
        updateLangSwitchKey(v)
    }

    private val keepLettersUppercase by AppPrefs.getInstance().keyboard.keepLettersUppercase
    private val wpCaretJoystickEnabled by AppPrefs.getInstance().keyboard.wpCaretJoystick
    private val wpJoystickColorMode by AppPrefs.getInstance().keyboard.wpJoystickColor
    private val wpJoystickCustomColor by AppPrefs.getInstance().internal.wpJoystickCustomColor
    private val wpJoystickScalePortrait by AppPrefs.getInstance().keyboard.wpJoystickScalePortrait
    private val wpJoystickScaleLandscape by AppPrefs.getInstance().keyboard.wpJoystickScaleLandscape
    private val wpJoystickHaloRadius by AppPrefs.getInstance().keyboard.wpJoystickHaloRadius
    private val wpJoystickDotRadius by AppPrefs.getInstance().keyboard.wpJoystickDotRadius
    private val wpJoystickTouchRadius by AppPrefs.getInstance().keyboard.wpJoystickTouchRadius
    private val wpJoystickArrowDistance by AppPrefs.getInstance().keyboard.wpJoystickArrowDistance
    private val wpJoystickArrowSize by AppPrefs.getInstance().keyboard.wpJoystickArrowSize
    private val wpJoystickArrowStroke by AppPrefs.getInstance().keyboard.wpJoystickArrowStroke
    private val wpJoystickArrowCornerRadius by AppPrefs.getInstance().keyboard.wpJoystickArrowCornerRadius
    private val wpJoystickArrowOutline by AppPrefs.getInstance().keyboard.wpJoystickArrowOutline
    private val wpJoystickStage2Extra by AppPrefs.getInstance().keyboard.wpJoystickStage2Extra
    private val wpJoystickAnimMode by AppPrefs.getInstance().keyboard.wpJoystickAnimMode
    private val wpJoystickAnimDuration by AppPrefs.getInstance().keyboard.wpJoystickAnimDuration
    private val wpJoystickAnchorX by AppPrefs.getInstance().internal.wpJoystickAnchorX
    private val wpJoystickAnchorY by AppPrefs.getInstance().internal.wpJoystickAnchorY

    override val supportsTouchCalibration: Boolean = true

    var joystickHorizontalHandler: ((Int) -> Int)? = null
        set(value) {
            field = value
            caretJoystick.onDragHorizontal = value
        }

    var joystickVerticalHandler: ((Int) -> Int)? = null
        set(value) {
            field = value
            caretJoystick.onDragVertical = value
        }

    var joystickDoubleTapHandler: (() -> Unit)? = null
        set(value) {
            field = value
            caretJoystick.onDoubleTap = value
        }

    private fun currentJoystickDotColor(): Int =
        WpJoystickColorMode.resolveDotColor(theme, wpJoystickColorMode, wpJoystickCustomColor)

    private var joystickCenterX = 0f
    private var joystickCenterY = 0f
    private var joystickHaloPx = 0f

    private fun currentArrowAnimDurationMs(): Long = when (wpJoystickAnimMode) {
        WpJoystickAnimMode.Default -> CaretArrowOverlayView.DEFAULT_APPEAR_DURATION_MS
        WpJoystickAnimMode.Custom -> wpJoystickAnimDuration.toLong()
    }

    private val caretArrowOverlay: CaretArrowOverlayView = CaretArrowOverlayView(context).apply {
        elevation = dp(6f)
        setThemeStyle(currentJoystickDotColor(), theme.isDark)
        setArrowGeometry(wpJoystickArrowDistance.toFloat(), currentArrowAnimDurationMs())
    }

    private val caretJoystick: CaretJoystickView = CaretJoystickView(
        context,
        groundColor = theme.keyboardColor,
        faceColor = theme.keyBackgroundColor,
        dotColor = currentJoystickDotColor()
    ).apply {
        elevation = dp(4f)
        visibility = if (AppPrefs.getInstance().keyboard.wpCaretJoystick.getValue()) View.VISIBLE else View.GONE
        onIndicatorUpdate = { held, engaged, haloPx, dotPx, offsetX, offsetY, vertical, direction, tier, tierProgress ->
            caretArrowOverlay.updateIndicator(
                isHeld = held,
                isEngaged = engaged,
                cx = joystickCenterX,
                cy = joystickCenterY,
                haloPx = haloPx,
                dotPx = dotPx,
                dxPx = offsetX,
                dyPx = offsetY,
                vertical = vertical,
                direction = direction,
                activeTier = tier,
                progressToNext = tierProgress
            )
        }
        onStepMoved = { stepSign, strong ->
            caretArrowOverlay.pulseDetent(stepSign, strong)
        }
        singleArrowRingPxProvider = {
            caretArrowOverlay.computeEffectiveRingPx(joystickCenterX, joystickCenterY, joystickHaloPx)
        }
    }

    init {
        updateLangSwitchKey(showLangSwitchKey.getValue())
        showLangSwitchKey.registerOnChangeListener(showLangSwitchKeyListener)
        addView(caretJoystick, LayoutParams(0, 0))
        addView(caretArrowOverlay, LayoutParams(0, 0))
    }

    override fun isTouchClaimedByOverlay(ev: MotionEvent): Boolean {
        if (!wpCaretJoystickEnabled || caretJoystick.visibility != View.VISIBLE) return false
        val lx = ev.x - caretJoystick.left
        val ly = ev.y - caretJoystick.top
        return caretJoystick.isPointInsideTouchCircle(lx, ly)
    }

    override fun onTypingKeyEvent() {
        caretJoystick.notifyTypingKeyEvent()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val w = right - left
        val h = bottom - top
        if (w <= 0 || h <= 0) return

        caretArrowOverlay.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        )
        caretArrowOverlay.layout(0, 0, w, h)

        if (!wpCaretJoystickEnabled || keyRows.size < 4) {
            caretJoystick.visibility = View.GONE
            caretArrowOverlay.clear()
            return
        }

        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val rowH = keyRows[2].height.toFloat().coerceAtLeast(h / 4f)
        val scalePct = (if (isLandscape) wpJoystickScaleLandscape else wpJoystickScalePortrait).coerceIn(50, 150)
        val baseMetric = if (isLandscape) {
            minOf(w / 10f, rowH * 0.86f)
        } else {
            minOf(w / 10f, rowH * 0.92f)
        }
        val metric = baseMetric * (scalePct / 100f)
        val haloFrac = wpJoystickHaloRadius / 100f
        val dotFrac = wpJoystickDotRadius / 100f
        val touchFrac = wpJoystickTouchRadius / 100f
        caretJoystick.setGeometry(metric, haloFrac, dotFrac, touchFrac)
        caretJoystick.setStage2ExtraDp(wpJoystickStage2Extra.toFloat())
        joystickHaloPx = metric * haloFrac

        val dotColor = currentJoystickDotColor()
        caretJoystick.setColors(
            ground = theme.keyboardColor,
            face = theme.keyBackgroundColor,
            dot = dotColor
        )
        caretArrowOverlay.setThemeStyle(dotColor, theme.isDark)
        caretArrowOverlay.setArrowGeometry(
            ringDistanceDp = wpJoystickArrowDistance.toFloat(),
            popOutDurationMs = currentArrowAnimDurationMs(),
            sizeDp = wpJoystickArrowSize.toFloat(),
            strokeDp = wpJoystickArrowStroke / 10f,
            cornerRadiusDp = wpJoystickArrowCornerRadius / 10f,
            outlineEnabled = wpJoystickArrowOutline
        )
        caretJoystick.visibility = View.VISIBLE

        val side = caretJoystick.desiredSidePx()
        val half = side / 2
        val anchorX = (wpJoystickAnchorX / 1000f).coerceIn(0.05f, 0.95f)
        val anchorY = (wpJoystickAnchorY / 1000f).coerceIn(0.08f, 0.94f)
        val cx = (w * anchorX).roundToInt()
        val cy = if (wpJoystickAnchorY == 750) keyRows[2].bottom else (h * anchorY).roundToInt()
        joystickCenterX = cx.toFloat()
        joystickCenterY = cy.toFloat()
        caretJoystick.measure(
            MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY)
        )
        caretJoystick.layout(cx - half, cy - half, cx + half, cy + half)
        caretJoystick.bringToFront()
        caretArrowOverlay.bringToFront()
    }

    override fun onDetach() {
        caretJoystick.cancelActiveGesture()
        caretArrowOverlay.clear()
        super.onDetach()
    }

    private val textKeys: List<TextKeyView> by lazy {
        allViews.filterIsInstance(TextKeyView::class.java).toList()
    }

    private var capsState: CapsState = CapsState.None

    private fun transformAlphabet(c: String): String {
        return when (capsState) {
            CapsState.None -> c.lowercase()
            else -> c.uppercase()
        }
    }

    private var punctuationMapping: Map<String, String> = mapOf()
    private fun transformPunctuation(p: String) = punctuationMapping.getOrDefault(p, p)

    override fun onAction(action: KeyAction, source: KeyActionListener.Source) {
        var transformed = action
        when (action) {
            is KeyAction.FcitxKeyAction -> when (source) {
                KeyActionListener.Source.Keyboard -> {
                    when (capsState) {
                        CapsState.None -> {
                            transformed = action.copy(act = action.act.lowercase())
                        }
                        CapsState.Once -> {
                            transformed = action.copy(
                                act = action.act.uppercase(),
                                states = KeyStates(KeyState.Virtual, KeyState.Shift)
                            )
                            switchCapsState()
                        }
                        CapsState.Lock -> {
                            transformed = action.copy(
                                act = action.act.uppercase(),
                                states = KeyStates(KeyState.Virtual, KeyState.CapsLock)
                            )
                        }
                    }
                }
                KeyActionListener.Source.Popup -> {
                    if (capsState == CapsState.Once) {
                        switchCapsState()
                    }
                }
            }
            is KeyAction.CapsAction -> switchCapsState(action.lock)
            else -> {}
        }
        super.onAction(transformed, source)
    }

    override fun onAttach() {
        capsState = CapsState.None
        updateCapsButtonIcon()
        updateAlphabetKeys()
    }

    override fun onReturnDrawableUpdate(returnDrawable: Int) {
        `return`.img.imageResource = returnDrawable
    }

    override fun onPunctuationUpdate(mapping: Map<String, String>) {
        punctuationMapping = mapping
        updatePunctuationKeys()
    }

    private var currentImeIsChinese = false
    private var isComposing = false

    private fun updateWpReturnKeyLabel() {
        if (theme.isWindowsPhone && currentImeIsChinese && isComposing) {
            `return`.setWpReturnText(context.getString(R.string.wp_return_confirm))
        } else {
            `return`.setWpReturnText(null)
        }
    }

    override fun onInputMethodUpdate(ime: InputMethodEntry) {
        currentImeIsChinese = ime.languageCode.startsWith("zh")
        val label = buildString {
            append(ime.displayName)
            ime.subMode.run { label.ifEmpty { name.ifEmpty { null } } }?.let { append(" ($it)") }
        }
        space.mainText.text = if (theme.isWindowsPhone) "< $label >" else label
        updateWpReturnKeyLabel()
        if (capsState != CapsState.None) {
            switchCapsState()
        }
    }

    override fun onPreeditEmptyStateUpdate(empty: Boolean) {
        isComposing = !empty
        updateWpReturnKeyLabel()
    }

    private fun transformPopupPreview(c: String): String {
        if (c.length != 1) return c
        if (c[0].isLetter()) return transformAlphabet(c)
        return transformPunctuation(c)
    }

    override fun onPopupAction(action: PopupAction) {
        val newAction = when (action) {
            is PopupAction.PreviewAction -> action.copy(content = transformPopupPreview(action.content))
            is PopupAction.PreviewUpdateAction -> action.copy(content = transformPopupPreview(action.content))
            is PopupAction.ShowKeyboardAction -> {
                when (action.keyboard) {
                    is KeyDef.Popup.Keyboard.Preset -> {
                        val label = action.keyboard.label
                        if (label.length == 1 && label[0].isLetter())
                            action.copy(
                                keyboard = action.keyboard.copy(label = transformAlphabet(label))
                            )
                        else action
                    }
                    is KeyDef.Popup.Keyboard.Explicit -> action
                }
            }
            else -> action
        }
        super.onPopupAction(newAction)
    }

    private fun switchCapsState(lock: Boolean = false) {
        capsState =
            if (lock) {
                when (capsState) {
                    CapsState.Lock -> CapsState.None
                    else -> CapsState.Lock
                }
            } else {
                when (capsState) {
                    CapsState.None -> CapsState.Once
                    else -> CapsState.None
                }
            }
        updateCapsButtonIcon()
        updateAlphabetKeys()
    }

    private fun updateCapsButtonIcon() {
        caps.img.apply {
            imageResource = when (capsState) {
                CapsState.None -> R.drawable.ic_capslock_none
                CapsState.Once -> R.drawable.ic_capslock_once
                CapsState.Lock -> R.drawable.ic_capslock_lock
            }
        }
    }

    private fun updateLangSwitchKey(visible: Boolean) {
        lang?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun updateAlphabetKeys() {
        textKeys.forEach {
            if (it.def !is KeyDef.Appearance.AltText) return
            it.mainText.text = it.def.displayText.let { str ->
                if (str.length != 1 || !str[0].isLetter()) return@forEach
                if (keepLettersUppercase) str.uppercase() else transformAlphabet(str)
            }
        }
    }

    private fun updatePunctuationKeys() {
        textKeys.forEach {
            if (it is AltTextKeyView) {
                it.def as KeyDef.Appearance.AltText
                it.altText.text = transformPunctuation(it.def.altText)
            } else {
                it.def as KeyDef.Appearance.Text
                it.mainText.text = it.def.displayText.let { str ->
                    if (str[0].run { isLetter() || isWhitespace() }) return@forEach
                    transformPunctuation(str)
                }
            }
        }
    }

}