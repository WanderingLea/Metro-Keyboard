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
import org.fcitx.fcitx5.android.core.FcitxKeyMapping
import org.fcitx.fcitx5.android.core.InputMethodEntry
import org.fcitx.fcitx5.android.core.KeyState
import org.fcitx.fcitx5.android.core.KeyStates
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreference
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.picker.PickerWindow
import org.fcitx.fcitx5.android.input.popup.PopupAction
import org.fcitx.fcitx5.android.input.wp.CaretArrowOverlayView
import org.fcitx.fcitx5.android.input.wp.CaretJoystickView
import org.fcitx.fcitx5.android.input.wp.WpHandwritingEngine
import org.fcitx.fcitx5.android.input.wp.WpHandwritingOverlayView
import org.fcitx.fcitx5.android.input.wp.WpJoystickAnimMode
import org.fcitx.fcitx5.android.input.wp.WpJoystickColorMode
import splitties.dimensions.dp
import splitties.views.imageResource
import kotlin.math.abs
import kotlin.math.hypot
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
                // Exact 4-key vertical seam alignment:
                // - x=0.15 aligns Shift|Z with &123|☺
                // - x=0.25 aligns Z|X with ☺|, (exact 4-way cross for Pointing Stick default 25%, 75%)
                // - x=0.75 aligns N|M with .|↵
                // - Equal Comma & Period (0.09 each), Spacebar (0.32, 0.34..0.66) dead-center at 50.0%
                // - Single tap &123 -> 10-key NumberKeyboard; Swipe up on &123 -> Symbol picker
                LayoutSwitchKey(
                    "&123",
                    NumberKeyboard.Name,
                    percentWidth = 0.15f,
                    swipeUpTo = PickerWindow.Key.Symbol.name
                ),
                EmojiPickerKey(0.10f, KeyDef.Appearance.Variant.Alternative),
                SymbolKey(",", 0.09f, KeyDef.Appearance.Variant.Normal),
                SpaceKey(),
                SymbolKey(".", 0.09f, KeyDef.Appearance.Variant.Normal),
                ReturnKey(0.25f)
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
    private val wpKeyboardHandwriting by AppPrefs.getInstance().keyboard.wpKeyboardHandwriting
    private val wpHandwritingAutoCommit by AppPrefs.getInstance().keyboard.wpHandwritingAutoCommit
    private val wpHandwritingPauseMs by AppPrefs.getInstance().keyboard.wpHandwritingPauseMs

    override val supportsTouchCalibration: Boolean = true

    var handwritingCommitHandler: ((String) -> Unit)? = null
        set(value) {
            field = value
            handwritingOverlay.onCommitChar = value
        }

    var handwritingReplaceHandler: ((String) -> Unit)? = null
        set(value) {
            field = value
            handwritingOverlay.onReplaceLastChar = value
        }

    var doubleSpacePeriodHandler: (() -> Boolean)? = null

    private val wpEnglishAutoCap by AppPrefs.getInstance().keyboard.wpEnglishAutoCap
    private val wpDoubleSpacePeriod by AppPrefs.getInstance().keyboard.wpDoubleSpacePeriod
    private var capsSetAutomatically = false
    private var lastSpaceTapMs = 0L
    private var lastKeyWasSpace = false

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

    private val handwritingOverlay: WpHandwritingOverlayView = WpHandwritingOverlayView(
        context,
        accentColor = currentJoystickDotColor(),
        isDarkTheme = theme.isDark
    ).apply {
        elevation = dp(7f)
        autoCommitOnPause = wpHandwritingAutoCommit
        pauseTimeoutMs = wpHandwritingPauseMs.toLong()
    }

    // Conflict-free direct handwriting gesture arbitration state
    private var hwTrackingPointerId = MotionEvent.INVALID_POINTER_ID
    private var hwInWritingGesture = false
    private var hwDownX = 0f
    private var hwDownY = 0f
    private var hwLastX = 0f
    private var hwLastY = 0f
    private var hwPathLen = 0f
    private val hwPendingPoints = ArrayList<WpHandwritingEngine.StrokePoint>(24)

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
        addView(handwritingOverlay, LayoutParams(0, 0))
    }

    override fun isTouchClaimedByOverlay(ev: MotionEvent): Boolean {
        if (handwritingOverlay.isTouchInsideCandidateBar(ev)) return true
        if (!wpCaretJoystickEnabled || caretJoystick.visibility != View.VISIBLE) return false
        val lx = ev.x - caretJoystick.left
        val ly = ev.y - caretJoystick.top
        return caretJoystick.isPointInsideTouchCircle(lx, ly)
    }

    override fun wantsDirectHandwritingIntercept(): Boolean =
        !internalJoystickHidden && wpKeyboardHandwriting && currentImeIsChinese

    private fun isInsideLetterZone(x: Float, y: Float): Boolean {
        if (keyRows.size < 4) return false
        // Exclude bottom Row 3 (spacebar, &123, emoji, comma, period, enter)
        if (y >= keyRows[2].bottom) return false
        val boxes = getLetterKeyBoxes()
        if (boxes.isEmpty()) return true
        return boxes.any { x in it.left..it.right && y in it.top..it.bottom }
    }

    override fun onDirectHandwritingTouchEvent(event: MotionEvent): Boolean {
        if (!wantsDirectHandwritingIntercept()) return false
        val density = resources.displayMetrics.density
        val minTriggerPx = 28f * density
        val maxSwipeUpGuardPx = 96f * density
        val swipeUpMinDyPx = 16f * density

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                hwTrackingPointerId = MotionEvent.INVALID_POINTER_ID
                hwInWritingGesture = false
                hwPendingPoints.clear()
                hwPathLen = 0f

                val x = event.x
                val y = event.y
                handwritingOverlay.autoCommitOnPause = wpHandwritingAutoCommit
                handwritingOverlay.pauseTimeoutMs = wpHandwritingPauseMs.toLong()

                // Continuation stroke while a character is actively being written: capture anywhere above Row 3
                if (handwritingOverlay.isWritingWindowActive && keyRows.size >= 4 && y < keyRows[2].bottom) {
                    hwTrackingPointerId = event.getPointerId(0)
                    hwInWritingGesture = true
                    releaseAllTouchTargets()
                    handwritingOverlay.beginStroke(listOf(WpHandwritingEngine.StrokePoint(x, y)))
                    return true
                }

                // Fresh gesture: only arm handwriting detection inside letter keys (protect Shift/Backspace/Row 3)
                if (isInsideLetterZone(x, y)) {
                    hwTrackingPointerId = event.getPointerId(0)
                    hwDownX = x
                    hwDownY = y
                    hwLastX = x
                    hwLastY = y
                    hwPendingPoints.add(WpHandwritingEngine.StrokePoint(x, y))
                }
                return false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // Multi-touch fast typing: abort pending handwriting probe unless already actively drawing
                if (!hwInWritingGesture) {
                    hwTrackingPointerId = MotionEvent.INVALID_POINTER_ID
                    hwPendingPoints.clear()
                }
                return hwInWritingGesture
            }

            MotionEvent.ACTION_MOVE -> {
                if (hwTrackingPointerId == MotionEvent.INVALID_POINTER_ID) return false
                val idx = event.findPointerIndex(hwTrackingPointerId)
                if (idx < 0) return hwInWritingGesture
                val x = event.getX(idx)
                val y = event.getY(idx)

                if (hwInWritingGesture) {
                    handwritingOverlay.appendPoint(x, y)
                    return true
                }

                val step = hypot(x - hwLastX, y - hwLastY)
                if (step >= 2f * density) {
                    hwPathLen += step
                    hwLastX = x
                    hwLastY = y
                    hwPendingPoints.add(WpHandwritingEngine.StrokePoint(x, y))
                }

                if (hwPathLen >= minTriggerPx) {
                    val dx = x - hwDownX
                    val dy = y - hwDownY
                    val straightDist = hypot(dx, dy).coerceAtLeast(1f)
                    val hasCorner = hwPathLen > straightDist * 1.24f
                    // Protect crisp vertical swipe-up gesture for quick symbol/digit input!
                    val isSwipeUpSymbol = dy < -swipeUpMinDyPx &&
                        abs(dx) < abs(dy) * 0.58f &&
                        !hasCorner &&
                        hwPathLen < maxSwipeUpGuardPx
                    if (!isSwipeUpSymbol) {
                        hwInWritingGesture = true
                        releaseAllTouchTargets()
                        handwritingOverlay.beginStroke(hwPendingPoints)
                        hwPendingPoints.clear()
                        return true
                    }
                }
                return false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasWriting = hwInWritingGesture
                hwTrackingPointerId = MotionEvent.INVALID_POINTER_ID
                hwInWritingGesture = false
                hwPendingPoints.clear()
                if (wasWriting) {
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        handwritingOverlay.endStroke()
                    } else {
                        handwritingOverlay.clearAll()
                    }
                    return true
                }
                return false
            }
        }
        return false
    }

    override fun onTypingKeyEvent() {
        caretJoystick.notifyTypingKeyEvent()
    }

    private var internalJoystickHidden = false

    /**
     * Allows settings screens (e.g. JoystickTuningActivity / TouchCalibrationActivity) to embed
     * the real TextKeyboard directly while drawing their own interactive overlay on top.
     */
    fun setInternalJoystickHidden(hidden: Boolean) {
        internalJoystickHidden = hidden
        if (hidden) {
            caretJoystick.visibility = View.GONE
            caretArrowOverlay.clear()
        }
        requestLayout()
    }

    fun setPreviewSpaceLabel(label: String) {
        space.mainText.text = label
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

        handwritingOverlay.setThemeStyle(currentJoystickDotColor(), theme.isDark)
        handwritingOverlay.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        )
        handwritingOverlay.layout(0, 0, w, h)

        if (internalJoystickHidden || !wpCaretJoystickEnabled || keyRows.size < 4) {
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
        handwritingOverlay.bringToFront()
    }

    override fun onDetach() {
        caretJoystick.cancelActiveGesture()
        handwritingOverlay.clearAll()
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
        if (action == KeyAction.PinyinSeparator) {
            // Send a key to the active composition, never commit punctuation directly.
            if (isPinyin && isComposing) super.onAction(action, source)
            return
        }
        val isSpaceTap = (action is KeyAction.SymAction && action.sym.sym == FcitxKeyMapping.FcitxKey_space) ||
            (action is KeyAction.FcitxKeyAction && action.act == " ")
        if (isSpaceTap && source == KeyActionListener.Source.Keyboard) {
            val now = android.os.SystemClock.uptimeMillis()
            if (!currentImeIsChinese && !isComposing && wpDoubleSpacePeriod &&
                lastKeyWasSpace && (now - lastSpaceTapMs) <= 450L
            ) {
                lastKeyWasSpace = false
                lastSpaceTapMs = 0L
                if (doubleSpacePeriodHandler?.invoke() == true) {
                    return
                }
            }
            lastKeyWasSpace = true
            lastSpaceTapMs = now
        } else if (action !is KeyAction.CapsAction) {
            lastKeyWasSpace = false
        }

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
            is KeyAction.CapsAction -> {
                capsSetAutomatically = false
                switchCapsState(action.lock || isPinyin)
            }
            else -> {}
        }
        super.onAction(transformed, source)
    }

    override fun onAutoCapsUpdate(capsMode: Int) {
        if (currentImeIsChinese || !wpEnglishAutoCap) {
            if (capsSetAutomatically && capsState == CapsState.Once) {
                capsSetAutomatically = false
                capsState = CapsState.None
                updateCapsButtonIcon()
                updateAlphabetKeys()
            }
            return
        }
        if (capsState == CapsState.Lock) return
        if (capsMode != 0) {
            if (capsState == CapsState.None) {
                capsSetAutomatically = true
                capsState = CapsState.Once
                updateCapsButtonIcon()
                updateAlphabetKeys()
            }
        } else if (capsSetAutomatically && capsState == CapsState.Once) {
            capsSetAutomatically = false
            capsState = CapsState.None
            updateCapsButtonIcon()
            updateAlphabetKeys()
        }
    }

    override fun onAttach() {
        capsState = CapsState.None
        capsSetAutomatically = false
        lastKeyWasSpace = false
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
    private var isPinyin = false
    private var isComposing = false

    private fun updateWpReturnKeyLabel() {
        if (theme.isWindowsPhone && currentImeIsChinese && isComposing) {
            `return`.setWpReturnText(context.getString(R.string.wp_return_confirm))
        } else {
            `return`.setWpReturnText(null)
        }
    }

    override fun onInputMethodUpdate(ime: InputMethodEntry) {
        isPinyin = ime.uniqueName in setOf("pinyin", "shuangpin") || ime.addon == "pinyin"
        caps.swipeEnabled = isPinyin
        caps.showPinyinHint(isPinyin, isComposing)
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
        caps.showPinyinHint(isPinyin, isComposing)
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
        capsSetAutomatically = false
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