/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.annotation.CallSuper
import androidx.annotation.DrawableRes
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import org.fcitx.fcitx5.android.core.FcitxKeyMapping
import org.fcitx.fcitx5.android.core.InputMethodEntry
import org.fcitx.fcitx5.android.core.KeyStates
import org.fcitx.fcitx5.android.core.KeySym
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreference
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView.GestureType
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView.OnGestureListener
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.popup.PopupAction
import org.fcitx.fcitx5.android.input.popup.PopupActionListener
import org.fcitx.fcitx5.android.input.wp.KeyBox
import org.fcitx.fcitx5.android.input.wp.TouchCalibrationManager
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.above
import splitties.views.dsl.constraintlayout.below
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.centerHorizontally
import splitties.views.dsl.constraintlayout.centerVertically
import splitties.views.dsl.constraintlayout.constraintLayout
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.leftOfParent
import splitties.views.dsl.constraintlayout.leftToRightOf
import splitties.views.dsl.constraintlayout.rightOfParent
import splitties.views.dsl.constraintlayout.rightToLeftOf
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.add
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

abstract class BaseKeyboard(
    context: Context,
    protected val theme: Theme,
    private val keyLayout: List<List<KeyDef>>
) : ConstraintLayout(context) {

    var keyActionListener: KeyActionListener? = null

    private val prefs = AppPrefs.getInstance()

    private val popupOnKeyPress by prefs.keyboard.popupOnKeyPress
    private val expandKeypressArea by prefs.keyboard.expandKeypressArea
    private val swipeSymbolDirection by prefs.keyboard.swipeSymbolDirection

    private val spaceSwipeMoveCursor = prefs.keyboard.spaceSwipeMoveCursor
    private val wpSpaceSwipeSwitchLang = prefs.keyboard.wpSpaceSwipeSwitchLang
    private val spaceSwipeUp = prefs.keyboard.spaceSwipeUp
    private val spaceKeys = mutableListOf<KeyView>()
    private var lastTypingKeyMs = 0L
    private var spaceLangSwipedInGesture = false

    private fun updateSpaceSwipeConfig(view: KeyView) {
        val vertical = spaceSwipeUp.getValue()
        view.setOnLongClickListener(if (vertical) null else View.OnLongClickListener {
            onAction(KeyAction.SpaceLongPressAction)
            true
        })
        if (vertical) {
            view.swipeEnabled = true
            view.swipeRepeatEnabled = false
            view.swipeThresholdX = if (spaceSwipeMoveCursor.getValue()) selectionSwipeThreshold else disabledSwipeThreshold
            view.swipeThresholdY = inputSwipeThreshold
        } else if (wpSpaceSwipeSwitchLang.getValue()) {
            view.swipeEnabled = true
            view.swipeRepeatEnabled = false
            view.swipeThresholdX = spaceLangSwipeThreshold
            view.swipeThresholdY = disabledSwipeThreshold
        } else {
            view.swipeEnabled = spaceSwipeMoveCursor.getValue()
            view.swipeRepeatEnabled = true
            view.swipeThresholdX = selectionSwipeThreshold
            view.swipeThresholdY = disabledSwipeThreshold
        }
    }

    private val spaceSwipeChangeListener = ManagedPreference.OnChangeListener<Boolean> { _, _ ->
        spaceKeys.forEach(::updateSpaceSwipeConfig)
    }

    private val vivoKeypressWorkaround by prefs.advanced.vivoKeypressWorkaround
    private val wpTouchCalibration by prefs.keyboard.wpTouchCalibration

    protected open val supportsTouchCalibration: Boolean = false

    protected open fun isTouchClaimedByOverlay(ev: MotionEvent): Boolean = false

    protected open fun onTypingKeyEvent() {}

    private val hapticOnRepeat by prefs.keyboard.hapticOnRepeat

    var popupActionListener: PopupActionListener? = null

    private val selectionSwipeThreshold = dp(10f)
    // W10M StigRegKey\FingerKB HorizontalDragThreshold_mm = 5mm (~34dp)
    private val spaceLangSwipeThreshold = dp(34f)
    private val inputSwipeThreshold = dp(32f)

    // a rather large threshold effectively disables swipe of the direction
    private val disabledSwipeThreshold = dp(800f)

    protected val keyRows: List<ConstraintLayout>

    init {
        isMotionEventSplittingEnabled = true
        keyRows = keyLayout.map { row ->
            val keyViews = row.map(::createKeyView)
            constraintLayout Row@{
                isMotionEventSplittingEnabled = true
                var totalWidth = 0f
                keyViews.forEachIndexed { index, view ->
                    add(view, lParams {
                        centerVertically()
                        if (index == 0) {
                            leftOfParent()
                            horizontalChainStyle = LayoutParams.CHAIN_PACKED
                        } else {
                            leftToRightOf(keyViews[index - 1])
                        }
                        if (index == keyViews.size - 1) {
                            rightOfParent()
                            // for RTL
                            horizontalChainStyle = LayoutParams.CHAIN_PACKED
                        } else {
                            rightToLeftOf(keyViews[index + 1])
                        }
                        val def = row[index]
                        matchConstraintPercentWidth = def.appearance.percentWidth
                    })
                    row[index].appearance.percentWidth.let {
                        // 0f means fill remaining space, thus does not need expanding
                        totalWidth += if (it != 0f) it else 1f
                    }
                }
                if (expandKeypressArea && totalWidth < 1f) {
                    val free = (1f - totalWidth) / 2f
                    keyViews.first().apply {
                        updateLayoutParams<LayoutParams> {
                            matchConstraintPercentWidth += free
                        }
                        layoutMarginLeft = free / (row.first().appearance.percentWidth + free)
                    }
                    keyViews.last().apply {
                        updateLayoutParams<LayoutParams> {
                            matchConstraintPercentWidth += free
                        }
                        layoutMarginRight = free / (row.last().appearance.percentWidth + free)
                    }
                }
            }
        }
        keyRows.forEachIndexed { index, row ->
            add(row, lParams {
                if (index == 0) topOfParent()
                else below(keyRows[index - 1])
                if (index == keyRows.size - 1) bottomOfParent()
                else above(keyRows[index + 1])
                centerHorizontally()
            })
        }
        spaceSwipeUp.registerOnChangeListener(spaceSwipeChangeListener)
        spaceSwipeMoveCursor.registerOnChangeListener(spaceSwipeChangeListener)
        wpSpaceSwipeSwitchLang.registerOnChangeListener(spaceSwipeChangeListener)
    }

    private fun createKeyView(def: KeyDef): KeyView {
        return when (def.appearance) {
            is KeyDef.Appearance.AltText -> AltTextKeyView(context, theme, def.appearance)
            is KeyDef.Appearance.ImageText -> ImageTextKeyView(context, theme, def.appearance)
            is KeyDef.Appearance.Text -> TextKeyView(context, theme, def.appearance)
            is KeyDef.Appearance.Image -> ImageKeyView(context, theme, def.appearance)
        }.apply {
            soundEffect = when (def) {
                is SpaceKey -> InputFeedbacks.SoundEffect.SpaceBar
                is MiniSpaceKey -> InputFeedbacks.SoundEffect.SpaceBar
                is BackspaceKey -> InputFeedbacks.SoundEffect.Delete
                is ReturnKey -> InputFeedbacks.SoundEffect.Return
                else -> InputFeedbacks.SoundEffect.Standard
            }
            if (def is SpaceKey) {
                var startX = 0f
                var startY = 0f
                spaceKeys.add(this)
                updateSpaceSwipeConfig(this)
                onGestureListener = OnGestureListener { view, event ->
                    when (event.type) {
                        GestureType.Down -> {
                            startX = event.x
                            startY = event.y
                            spaceLangSwipedInGesture = false
                            false
                        }
                        GestureType.Move -> {
                            val count = event.countX
                            val vertical = spaceSwipeUp.getValue()
                            val dy = startY - event.y
                            if (spaceLangSwipedInGesture) {
                                true
                            } else if (vertical && !event.consumed && dy > (event.x - startX).absoluteValue) {
                                if (dy < inputSwipeThreshold) return@OnGestureListener false
                                spaceLangSwipedInGesture = true
                                onAction(KeyAction.SpaceLongPressAction)
                                InputFeedbacks.hapticFeedback(view)
                                true
                            } else if (count == 0) {
                                false
                            } else if (!vertical && wpSpaceSwipeSwitchLang.getValue()) {
                                val sinceTyping = SystemClock.uptimeMillis() - lastTypingKeyMs
                                if (!spaceLangSwipedInGesture && sinceTyping >= SPACE_SWIPE_TYPING_GUARD_MS) {
                                    spaceLangSwipedInGesture = true
                                    onAction(KeyAction.SpaceLongPressAction)
                                    InputFeedbacks.hapticFeedback(view)
                                    true
                                } else {
                                    false
                                }
                            } else {
                                val sym =
                                    if (count > 0) FcitxKeyMapping.FcitxKey_Right else FcitxKeyMapping.FcitxKey_Left
                                val action = KeyAction.SymAction(KeySym(sym), KeyStates.Virtual)
                                repeat(count.absoluteValue) {
                                    onAction(action)
                                    if (hapticOnRepeat) InputFeedbacks.hapticFeedback(view)
                                }
                                true
                            }
                        }
                        GestureType.Up -> {
                            spaceLangSwipedInGesture = false
                            false
                        }
                    }
                }
            } else if (def is BackspaceKey) {
                swipeEnabled = true
                swipeRepeatEnabled = true
                swipeThresholdX = selectionSwipeThreshold
                swipeThresholdY = disabledSwipeThreshold
                onGestureListener = OnGestureListener { view, event ->
                    when (event.type) {
                        GestureType.Move -> {
                            val count = event.countX
                            if (count != 0) {
                                onAction(KeyAction.MoveSelectionAction(count))
                                if (hapticOnRepeat) InputFeedbacks.hapticFeedback(view)
                                true
                            } else false
                        }
                        GestureType.Up -> {
                            onAction(KeyAction.DeleteSelectionAction(event.totalX))
                            false
                        }
                        else -> false
                    }
                }
            }
            def.behaviors.forEach {
                when (it) {
                    is KeyDef.Behavior.Press -> {
                        setOnClickListener { _ ->
                            onAction(it.action)
                        }
                    }
                    is KeyDef.Behavior.LongPress -> {
                        if (def !is SpaceKey) setOnLongClickListener { _ ->
                            onAction(it.action)
                            true
                        }
                    }
                    is KeyDef.Behavior.Repeat -> {
                        repeatEnabled = true
                        onRepeatListener = { view ->
                            onAction(it.action)
                            if (hapticOnRepeat) InputFeedbacks.hapticFeedback(view)
                        }
                    }
                    is KeyDef.Behavior.Swipe -> {
                        swipeEnabled = true
                        swipeThresholdX = disabledSwipeThreshold
                        swipeThresholdY = inputSwipeThreshold
                        val oldOnGestureListener = onGestureListener ?: OnGestureListener.Empty
                        onGestureListener = OnGestureListener { view, event ->
                            when (event.type) {
                                GestureType.Up -> {
                                    if (!event.consumed && (it.direction ?: swipeSymbolDirection).checkY(event.totalY)) {
                                        onAction(it.action)
                                        true
                                    } else {
                                        false
                                    }
                                }
                                else -> false
                            } || oldOnGestureListener.onGesture(view, event)
                        }
                    }
                    is KeyDef.Behavior.DoubleTap -> {
                        doubleTapEnabled = true
                        onDoubleTapListener = { _ ->
                            onAction(it.action)
                        }
                    }
                }
            }
            def.popup?.forEach {
                when (it) {
                    // TODO: gesture processing middleware
                    is KeyDef.Popup.Menu -> {
                        setOnLongClickListener { view ->
                            view as KeyView
                            onPopupAction(PopupAction.ShowMenuAction(view.id, it, view.bounds))
                            // do not consume this LongClick gesture
                            false
                        }
                        val oldOnGestureListener = onGestureListener ?: OnGestureListener.Empty
                        swipeEnabled = true
                        onGestureListener = OnGestureListener { view, event ->
                            view as KeyView
                            when (event.type) {
                                GestureType.Move -> {
                                    onPopupChangeFocus(view.id, event.x, event.y)
                                }
                                GestureType.Up -> {
                                    onPopupTrigger(view.id)
                                }
                                else -> false
                            } || oldOnGestureListener.onGesture(view, event)
                        }
                    }
                    is KeyDef.Popup.Keyboard -> {
                        setOnLongClickListener { view ->
                            view as KeyView
                            onPopupAction(PopupAction.ShowKeyboardAction(view.id, it, view.bounds))
                            // do not consume this LongClick gesture
                            false
                        }
                        val oldOnGestureListener = onGestureListener ?: OnGestureListener.Empty
                        swipeEnabled = true
                        onGestureListener = OnGestureListener { view, event ->
                            view as KeyView
                            when (event.type) {
                                GestureType.Move -> {
                                    onPopupChangeFocus(view.id, event.x, event.y)
                                }
                                GestureType.Up -> {
                                    onPopupTrigger(view.id)
                                }
                                else -> false
                            } || oldOnGestureListener.onGesture(view, event)
                        }
                    }
                    is KeyDef.Popup.AltPreview -> {
                        val oldOnGestureListener = onGestureListener ?: OnGestureListener.Empty
                        onGestureListener = OnGestureListener { view, event ->
                            view as KeyView
                            if (popupOnKeyPress) {
                                when (event.type) {
                                    GestureType.Down -> onPopupAction(
                                        PopupAction.PreviewAction(view.id, it.content, view.bounds)
                                    )
                                    GestureType.Move -> {
                                        val triggered = swipeSymbolDirection.checkY(event.totalY)
                                        val text = if (triggered) it.alternative else it.content
                                        onPopupAction(
                                            PopupAction.PreviewUpdateAction(view.id, text)
                                        )
                                    }
                                    GestureType.Up -> {
                                        onPopupAction(PopupAction.DismissAction(view.id))
                                    }
                                }
                            }
                            // never consume gesture in preview popup
                            oldOnGestureListener.onGesture(view, event)
                        }
                    }
                    is KeyDef.Popup.Preview -> {
                        val oldOnGestureListener = onGestureListener ?: OnGestureListener.Empty
                        onGestureListener = OnGestureListener { view, event ->
                            view as KeyView
                            if (popupOnKeyPress) {
                                when (event.type) {
                                    GestureType.Down -> onPopupAction(
                                        PopupAction.PreviewAction(view.id, it.content, view.bounds)
                                    )
                                    GestureType.Up -> {
                                        onPopupAction(PopupAction.DismissAction(view.id))
                                    }
                                    else -> {}
                                }
                            }
                            // never consume gesture in preview popup
                            oldOnGestureListener.onGesture(view, event)
                        }
                    }
                }
            }
        }
    }

    private class TouchTarget(val view: KeyView, val hitRect: Rect)

    /**
     * HashMap of [PointerId (Int)][MotionEvent.getPointerId] to [TouchTarget]
     * for custom touch event dispatching
     */
    private val touchTargets = hashMapOf<Int, TouchTarget>()

    protected fun releaseAllTouchTargets() {
        touchTargets.forEach {
            val keyView = it.value.view
            keyView.cancelGestures()
            onPopupAction(PopupAction.DismissAction(keyView.id))
        }
        touchTargets.clear()
    }

    protected open fun wantsDirectHandwritingIntercept(): Boolean = false

    protected open fun onDirectHandwritingTouchEvent(event: MotionEvent): Boolean = false

    private fun shouldInterceptTouchDispatch(): Boolean =
        vivoKeypressWorkaround ||
            (supportsTouchCalibration && wpTouchCalibration) ||
            wantsDirectHandwritingIntercept()

    private fun extractLetterChar(view: KeyView): Char? {
        val def = view.def
        if (def is KeyDef.Appearance.AltText && def.displayText.length == 1) {
            val c = def.displayText[0]
            if (c in 'A'..'Z' || c in 'a'..'z') return c.lowercaseChar()
        }
        return null
    }

    private var cachedBoxesW: Int = -1
    private var cachedBoxesH: Int = -1
    private var cachedLetterBoxes: Pair<List<KeyBox>, Map<Char, TouchTarget>>? = null

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) {
            cachedLetterBoxes = null
        }
    }

    fun getLetterKeyBoxes(): List<KeyBox> = collectLetterKeyBoxes().first

    private fun collectLetterKeyBoxes(): Pair<List<KeyBox>, Map<Char, TouchTarget>> {
        val cached = cachedLetterBoxes
        if (cached != null && cachedBoxesW == width && cachedBoxesH == height) {
            return cached
        }
        val boxes = ArrayList<KeyBox>(26)
        val map = HashMap<Char, TouchTarget>(26)
        val rowRect = Rect()
        val keyRect = Rect()
        for (row in keyRows) {
            row.getHitRect(rowRect)
            for (child in row.children) {
                if (child !is KeyView) continue
                val ch = extractLetterChar(child) ?: continue
                child.getHitRect(keyRect)
                val absRect = Rect(
                    keyRect.left + rowRect.left,
                    keyRect.top + rowRect.top,
                    keyRect.right + rowRect.left,
                    keyRect.bottom + rowRect.top
                )
                boxes += KeyBox(
                    ch,
                    absRect.left.toFloat(),
                    absRect.top.toFloat(),
                    absRect.right.toFloat(),
                    absRect.bottom.toFloat()
                )
                map[ch] = TouchTarget(child, absRect)
            }
        }
        val result = boxes to map
        cachedBoxesW = width
        cachedBoxesH = height
        cachedLetterBoxes = result
        return result
    }

    private fun findTouchTarget(event: MotionEvent, pointerIndex: Int): TouchTarget? {
        val rawX = event.getX(pointerIndex)
        val rawY = event.getY(pointerIndex)
        val x0 = rawX.roundToInt()
        val y0 = rawY.roundToInt()
        val rowHitRect = Rect()
        val row = keyRows.find {
            it.getHitRect(rowHitRect)
            rowHitRect.contains(x0, y0)
        } ?: return null
        val x1 = x0 - rowHitRect.left
        val y1 = y0 - rowHitRect.top
        val keyHitRect = Rect()
        val key = row.children.filterIsInstance<KeyView>().find {
            it.getHitRect(keyHitRect)
            keyHitRect.contains(x1, y1)
        } ?: return null
        keyHitRect.offset(rowHitRect.left, rowHitRect.top)
        var target = TouchTarget(key, keyHitRect)

        if (supportsTouchCalibration && wpTouchCalibration) {
            if (key.id == R.id.button_backspace) {
                TouchCalibrationManager.recordBackspace()
            } else if (extractLetterChar(key) != null) {
                val (boxes, targetMap) = collectLetterKeyBoxes()
                val resolved = TouchCalibrationManager.resolveLetterKey(rawX, rawY, width, height, boxes)
                if (resolved != null) {
                    targetMap[resolved.ch]?.let { target = it }
                }
                val finalCh = extractLetterChar(target.view)
                val finalBox = boxes.firstOrNull { it.ch == finalCh }
                if (finalBox != null) {
                    TouchCalibrationManager.recordLetterTap(rawX, rawY, width, height, finalBox, boxes)
                }
            }
        }
        return target
    }

    private fun dispatchMotionEventToTarget(
        event: MotionEvent,
        action: Int,
        pointerIndex: Int,
        target: TouchTarget
    ) {
        val rawChildX = event.getX(pointerIndex) - target.hitRect.left
        val rawChildY = event.getY(pointerIndex) - target.hitRect.top
        val childX = if (action == MotionEvent.ACTION_DOWN) {
            rawChildX.coerceIn(1f, (target.hitRect.width() - 1).coerceAtLeast(1).toFloat())
        } else {
            rawChildX
        }
        val childY = if (action == MotionEvent.ACTION_DOWN) {
            rawChildY.coerceIn(1f, (target.hitRect.height() - 1).coerceAtLeast(1).toFloat())
        } else {
            rawChildY
        }
        val e = MotionEvent.obtain(
            event.downTime, event.eventTime, action,
            childX, childY, event.getPressure(pointerIndex), event.getSize(pointerIndex),
            event.metaState, event.xPrecision, event.yPrecision,
            event.deviceId, event.edgeFlags
        )
        target.view.dispatchTouchEvent(e)
        e.recycle()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (isTouchClaimedByOverlay(ev)) return false
        // intercept ACTION_DOWN and all following events will go to parent's onTouchEvent
        return if (shouldInterceptTouchDispatch() && ev.actionMasked == MotionEvent.ACTION_DOWN) true
        else super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onDirectHandwritingTouchEvent(event)) return true
        if (shouldInterceptTouchDispatch()) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    releaseAllTouchTargets()
                    val pid = event.getPointerId(0)
                    val target = findTouchTarget(event, 0) ?: return false
                    touchTargets[pid] = target
                    dispatchMotionEventToTarget(event, MotionEvent.ACTION_DOWN, 0, target)
                    return true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    val i = event.actionIndex
                    val pid = event.getPointerId(i)
                    val target = findTouchTarget(event, i) ?: return true
                    touchTargets[pid] = target
                    dispatchMotionEventToTarget(event, MotionEvent.ACTION_DOWN, i, target)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    for (i in 0 until event.pointerCount) {
                        val pid = event.getPointerId(i)
                        val target = touchTargets[pid] ?: continue
                        dispatchMotionEventToTarget(event, MotionEvent.ACTION_MOVE, i, target)
                    }
                    return true
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    val i = event.actionIndex
                    val pid = event.getPointerId(i)
                    val target = touchTargets[pid] ?: return true
                    dispatchMotionEventToTarget(event, MotionEvent.ACTION_UP, i, target)
                    touchTargets.remove(pid)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val pid = event.getPointerId(0)
                    val target = touchTargets[pid]
                    if (target == null) {
                        releaseAllTouchTargets()
                        return true
                    }
                    dispatchMotionEventToTarget(event, MotionEvent.ACTION_UP, 0, target)
                    touchTargets.remove(pid)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    releaseAllTouchTargets()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    @CallSuper
    protected open fun onAction(
        action: KeyAction,
        source: KeyActionListener.Source = KeyActionListener.Source.Keyboard
    ) {
        if (action is KeyAction.FcitxKeyAction ||
            (action is KeyAction.SymAction &&
                action.sym.sym != FcitxKeyMapping.FcitxKey_Left &&
                action.sym.sym != FcitxKeyMapping.FcitxKey_Right &&
                action.sym.sym != FcitxKeyMapping.FcitxKey_Up &&
                action.sym.sym != FcitxKeyMapping.FcitxKey_Down)
        ) {
            lastTypingKeyMs = SystemClock.uptimeMillis()
            onTypingKeyEvent()
        }
        keyActionListener?.onKeyAction(action, source)
    }

    @CallSuper
    protected open fun onPopupAction(action: PopupAction) {
        popupActionListener?.onPopupAction(action)
    }

    private fun onPopupChangeFocus(viewId: Int, x: Float, y: Float): Boolean {
        val changeFocusAction = PopupAction.ChangeFocusAction(viewId, x, y)
        popupActionListener?.onPopupAction(changeFocusAction)
        return changeFocusAction.outResult
    }

    private fun onPopupTrigger(viewId: Int): Boolean {
        val triggerAction = PopupAction.TriggerAction(viewId)
        // ask popup keyboard whether there's a pending KeyAction
        onPopupAction(triggerAction)
        val action = triggerAction.outAction ?: return false
        onAction(action, KeyActionListener.Source.Popup)
        onPopupAction(PopupAction.DismissAction(viewId))
        return true
    }

    open fun onAttach() {
        // do nothing by default
    }

    open fun onReturnDrawableUpdate(@DrawableRes returnDrawable: Int) {
        // do nothing by default
    }

    open fun onPunctuationUpdate(mapping: Map<String, String>) {
        // do nothing by default
    }

    open fun onInputMethodUpdate(ime: InputMethodEntry) {
        // do nothing by default
    }

    open fun onPreeditEmptyStateUpdate(empty: Boolean) {
        // do nothing by default
    }

    open fun onAutoCapsUpdate(capsMode: Int) {
        // do nothing by default
    }

    open fun onDetach() {
        releaseAllTouchTargets()
    }

    companion object {
        // Guard against accidental language swipe immediately after typing (W10M FingerKB horizontal drag delay)
        private const val SPACE_SWIPE_TYPING_GUARD_MS = 350L
    }

}