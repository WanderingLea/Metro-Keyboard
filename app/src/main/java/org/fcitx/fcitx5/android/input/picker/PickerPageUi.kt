/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.picker

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.FcitxKeyMapping
import org.fcitx.fcitx5.android.core.KeySym
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.AutoScaleTextView
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView.OnGestureListener
import org.fcitx.fcitx5.android.input.keyboard.ImageKeyView
import org.fcitx.fcitx5.android.input.keyboard.KeyAction.CommitAction
import org.fcitx.fcitx5.android.input.keyboard.KeyAction.SymAction
import org.fcitx.fcitx5.android.input.keyboard.KeyActionListener
import org.fcitx.fcitx5.android.input.keyboard.KeyActionListener.Source
import org.fcitx.fcitx5.android.input.keyboard.KeyDef
import org.fcitx.fcitx5.android.input.keyboard.KeyDef.Appearance
import org.fcitx.fcitx5.android.input.keyboard.KeyDef.Appearance.Border
import org.fcitx.fcitx5.android.input.keyboard.KeyDef.Appearance.Variant
import org.fcitx.fcitx5.android.input.keyboard.KeyView
import org.fcitx.fcitx5.android.input.keyboard.TextKeyView
import org.fcitx.fcitx5.android.input.popup.PopupAction
import org.fcitx.fcitx5.android.input.popup.PopupActionListener
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.matchParent

/**
 * Vertically scrollable grid page for Emoji, Kaomoji (Emoticon), and Symbol picker categories.
 * Users can scroll vertically through every item in a category while swiping horizontally on the
 * parent ViewPager2 to switch categories.
 */
class PickerPageUi(
    override val ctx: Context,
    private val theme: Theme,
    private val density: Density,
    private val bordered: Boolean = false
) : Ui {

    enum class Density(
        val pageSize: Int,
        val columnCount: Int,
        val rowCount: Int,
        val textSize: Float,
        val autoScale: Boolean,
        val showBackspace: Boolean
    ) {
        // symbol: 10 columns, vertical scroll, auto-scale multi-char punctuation like —— / ……, floating backspace
        High(28, 10, 3, 19f, true, true),

        // emoji: 7 columns, vertical scroll, floating backspace on bottom right
        Medium(20, 7, 3, 23.7f, false, true),

        // emoticon / A-island kaomoji: 4 columns, vertical scroll, no backspace
        Low(12, 4, 3, 19f, true, false)
    }

    private val popupOnKeyPress by AppPrefs.getInstance().keyboard.popupOnKeyPress

    var keyActionListener: KeyActionListener? = null
    var popupActionListener: PopupActionListener? = null

    private var currentItems: List<String> = emptyList()
    private var currentPolicy: PickerPolicy? = null
    private var itemCellHeightPx: Int = ctx.dp(54)

    private val keyAppearance = Appearance.Text(
        displayText = "",
        textSize = density.textSize,
        variant = Variant.Normal,
        border = if (bordered) Border.On else Border.Off
    )

    private val backspaceAppearance = Appearance.Image(
        src = R.drawable.ic_baseline_backspace_24,
        variant = Variant.Alternative,
        border = if (bordered) Border.On else Border.Off,
        viewId = R.id.button_backspace
    )

    private val backspaceKey by lazy {
        val backspaceAction = SymAction(KeySym(FcitxKeyMapping.FcitxKey_BackSpace))
        val action: (View) -> Unit = {
            keyActionListener?.onKeyAction(backspaceAction, Source.Keyboard)
        }
        val listener = View.OnClickListener { action.invoke(it) }
        ImageKeyView(ctx, theme, backspaceAppearance).apply {
            setOnClickListener(listener)
            repeatEnabled = true
            onRepeatListener = action
        }
    }

    private class ItemHolder(val keyView: TextKeyView) : RecyclerView.ViewHolder(keyView)

    private val gridAdapter = object : RecyclerView.Adapter<ItemHolder>() {
        override fun getItemCount(): Int = currentItems.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ItemHolder {
            val kv = TextKeyView(ctx, theme, keyAppearance).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    itemCellHeightPx
                )
                if (density.autoScale) {
                    mainText.apply {
                        scaleMode = AutoScaleTextView.Mode.Proportional
                        setPadding(hMargin, vMargin, hMargin, vMargin)
                    }
                }
            }
            return ItemHolder(kv)
        }

        override fun onBindViewHolder(holder: ItemHolder, position: Int) {
            val item = currentItems[position]
            val policy = currentPolicy
            holder.keyView.apply {
                if (layoutParams.height != itemCellHeightPx) {
                    layoutParams = layoutParams.apply { height = itemCellHeightPx }
                }
                isEnabled = true
                val isAdd = item == PickerPagesAdapter.ADD_CUSTOM_TOKEN
                mainText.setTextColor(if (isAdd) theme.accentKeyBackgroundColor else theme.keyTextColor)
                if (policy == null || isAdd) {
                    mainText.text = if (isAdd) "＋" else item
                    setOnClickListener { onItemClick(item) }
                    setOnLongClickListener(null)
                    swipeEnabled = false
                    onGestureListener = null
                } else {
                    val transformed = policy.transform(item)
                    mainText.text = transformed
                    setOnClickListener { onItemClick(transformed) }
                    val popupDef = policy.popup(item)
                    if (popupDef != null) {
                        setOnLongClickListener longClick@{ view ->
                            if (view !is KeyView) return@longClick false
                            onItemLongClick(view, popupDef)
                            false
                        }
                        swipeEnabled = true
                        onGestureListener = OnGestureListener { view, event ->
                            view as KeyView
                            when (event.type) {
                                CustomGestureView.GestureType.Down -> false
                                CustomGestureView.GestureType.Move ->
                                    onPopupChangeFocus(view.id, event.x, event.y)
                                CustomGestureView.GestureType.Up ->
                                    onPopupTrigger(view.id).also {
                                        onPopupAction(PopupAction.DismissAction(view.id))
                                    }
                            }
                        }
                    } else {
                        setOnLongClickListener(null)
                        swipeEnabled = false
                        onGestureListener = null
                    }
                }
            }
        }
    }

    private val recyclerView = RecyclerView(ctx).apply {
        layoutManager = GridLayoutManager(ctx, density.columnCount, RecyclerView.VERTICAL, false)
        adapter = gridAdapter
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        isVerticalScrollBarEnabled = true
        setHasFixedSize(false)
        setItemViewCacheSize(density.columnCount * 5)
        if (density.showBackspace) {
            clipToPadding = false
            setPadding(0, 0, 0, ctx.dp(54))
        }
    }

    override val root = FrameLayout(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(matchParent, matchParent)
        addView(recyclerView, FrameLayout.LayoutParams(matchParent, matchParent))
        if (density.showBackspace) {
            addView(
                backspaceKey,
                FrameLayout.LayoutParams(ctx.dp(58), ctx.dp(48), Gravity.BOTTOM or Gravity.END).apply {
                    setMargins(0, 0, ctx.dp(4), ctx.dp(4))
                }
            )
        }
        addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            val h = bottom - top
            if (h > 0 && h != (oldBottom - oldTop)) {
                val targetCellH = (h / density.rowCount).coerceIn(ctx.dp(42), ctx.dp(64))
                if (targetCellH != itemCellHeightPx) {
                    itemCellHeightPx = targetCellH
                    gridAdapter.notifyDataSetChanged()
                }
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setItems(items: List<String>) {
        currentItems = items
        currentPolicy = null
        gridAdapter.notifyDataSetChanged()
        recyclerView.scrollToPosition(0)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setItems(items: List<String>, policy: PickerPolicy) {
        currentItems = items
        currentPolicy = policy
        gridAdapter.notifyDataSetChanged()
        recyclerView.scrollToPosition(0)
    }

    private fun onItemClick(item: String) {
        keyActionListener?.onKeyAction(CommitAction(item), Source.Keyboard)
    }

    private fun onPopupAction(action: PopupAction) {
        popupActionListener?.onPopupAction(action)
    }

    private fun onItemLongClick(view: KeyView, popup: KeyDef.Popup.Keyboard) {
        if (!popupOnKeyPress) {
            view.updateBounds()
        } else {
            view.updateBounds()
        }
        onPopupAction(PopupAction.ShowKeyboardAction(view.id, popup, view.bounds))
    }

    private fun onPopupChangeFocus(viewId: Int, x: Float, y: Float): Boolean {
        val changeFocusAction = PopupAction.ChangeFocusAction(viewId, x, y)
        onPopupAction(changeFocusAction)
        return changeFocusAction.outResult
    }

    private fun onPopupTrigger(viewId: Int): Boolean {
        val triggerAction = PopupAction.TriggerAction(viewId)
        onPopupAction(triggerAction)
        val action = triggerAction.outAction ?: return false
        keyActionListener?.onKeyAction(action, Source.Popup)
        return true
    }
}
