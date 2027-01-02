/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.picker

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.widget.ImageButton
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.keyboard.KeyPressDrawable
import org.fcitx.fcitx5.android.input.wp.WpL10n
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewConfiguration
import org.fcitx.fcitx5.android.input.wp.WpMetroPopupMenu
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import org.fcitx.fcitx5.android.data.theme.Theme
import android.widget.FrameLayout
import android.view.MotionEvent
import org.fcitx.fcitx5.android.utils.alpha
import splitties.dimensions.dp
import splitties.resources.drawable
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.imageView
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.gravityCenter
import splitties.views.imageDrawable

class PickerTabsUi(
    override val ctx: Context,
    val theme: Theme,
    private val filledAddButton: Boolean = true
) : Ui {

    inner class TabUi : Ui {
        override val ctx = this@PickerTabsUi.ctx

        var position: Int = -1

        val label = textView {
            textSize = 14f // sp
            maxLines = 1
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(theme.keyTextColor)
            setPadding(dp(11), 0, dp(11), 0)
        }

        val icon = imageView()

        // Crisp WP Pivot bottom accent indicator bar (drawn via background so it always spans WRAP_CONTENT width cleanly)
        private val activeIndicatorBg by lazy {
            android.graphics.drawable.LayerDrawable(
                arrayOf(
                    ColorDrawable(theme.accentKeyBackgroundColor)
                )
            ).apply {
                setLayerGravity(0, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL)
                setLayerHeight(0, ctx.dp(3))
            }
        }

        override val root = view(::FrameLayout) {
            add(label, lParams(wrapContent, wrapContent) {
                gravity = gravityCenter
            })
            add(icon, lParams(wrapContent, wrapContent) {
                gravity = gravityCenter
            })
            foreground = StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    ColorDrawable(theme.accentKeyBackgroundColor.alpha(0.35f))
                )
            }
            setOnClickListener {
                onTabClick(this@TabUi)
            }
        }

        fun setLabel(str: String) {
            label.text = str
            icon.isVisible = false
            label.isVisible = true
        }

        fun setIcon(@DrawableRes src: Int) {
            icon.imageDrawable = ctx.drawable(src)!!.apply {
                setTint(theme.keyTextColor.alpha(0.5f))
            }
            label.isVisible = false
            icon.isVisible = true
        }

        fun setActive(active: Boolean) {
            val color = if (active) theme.keyTextColor else theme.keyTextColor.alpha(0.45f)
            label.setTextColor(color)
            icon.imageDrawable?.setTint(color)
            root.background = if (active) activeIndicatorBg else null
        }
    }

    var canDelete: (Int) -> Boolean = { true }
    var onDeleteAt: ((Int) -> Unit)? = null
    var onDeleteGroup: ((PickerData.Category) -> Unit)? = null
    private var groupMenu: WpMetroPopupMenu? = null

    fun dismissMenu() {
        groupMenu?.dismiss()
        groupMenu = null
    }

    private fun showDeleteMenu(tab: TabUi, category: PickerData.Category) {
        if (!canDelete(tab.position)) return
        if (onDeleteAt == null && (onDeleteGroup == null ||
                category == PickerData.RecentlyUsedCategory || category == PickerData.CustomCategory)) return
        dismissMenu()
        val menu = WpMetroPopupMenu(ctx, theme)
        menu.addItem(R.string.delete, R.drawable.ic_baseline_delete_24, destructive = true) {
            onDeleteAt?.invoke(tab.position) ?: onDeleteGroup?.invoke(category)
        }
        menu.setOnDismissListener {
            if (groupMenu === menu) groupMenu = null
            tab.setActive(tab.position == selected)
        }
        groupMenu = menu
        tab.setActive(true)
        menu.show(tab.root, fitContent = true, joinTab = true)
    }

    var onAddGroup: (() -> Unit)? = null
    var onMove: ((Int, Int) -> Unit)? = null

    private fun enableDrag(tab: TabUi, category: PickerData.Category) {
        val view = tab.root
        val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        var holding = false
        var dragging = false
        var grab = 0f
        var target = tab.position
        var lastX = 0f
        fun preview() {
            val x = lastX + scroller.scrollX - grab
            view.translationX = x.coerceIn(0f, (tabs.last().root.right - view.width).coerceAtLeast(0).toFloat()) - view.left
            // The painted tab stops before the add button, but the finger can
            // still cross the last tab's midpoint even when both widths match.
            val center = x + view.width / 2f
            target = tabs.count { it !== tab && it.root.left + it.root.width / 2 < center }
            for (other in tabs) {
                if (other === tab) continue
                other.root.translationX = when {
                    other.position in (tab.position + 1)..target -> -view.width.toFloat()
                    other.position in target until tab.position -> view.width.toFloat()
                    else -> 0f
                }
            }
        }
        val edgeScroll = object : Runnable {
            override fun run() {
                if (!dragging || !view.isAttachedToWindow) return
                val edge = ctx.dp(28)
                val dx = when {
                    lastX < edge -> -ctx.dp(5)
                    lastX > scroller.width - edge -> ctx.dp(5)
                    else -> 0
                }
                if (dx != 0) {
                    scroller.scrollBy(dx, 0)
                    preview()
                }
                view.postOnAnimation(this)
            }
        }
        view.setOnLongClickListener {
            holding = true
            view.parent.requestDisallowInterceptTouchEvent(true)
            showDeleteMenu(tab, category)
            true
        }
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    grab = event.x
                    lastX = view.left + grab - scroller.scrollX
                }
                MotionEvent.ACTION_MOVE -> if (holding) {
                    if (!dragging && kotlin.math.abs(event.x - grab) > slop) {
                        dragging = true
                        dismissMenu()
                        view.translationZ = ctx.dp(8).toFloat()
                        view.setBackgroundColor(theme.accentKeyBackgroundColor)
                        view.postOnAnimation(edgeScroll)
                    }
                    if (!dragging) return@setOnTouchListener false
                    lastX = view.x + event.x - scroller.scrollX
                    preview()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (holding) {
                    holding = false
                    dragging = false
                    if (event.actionMasked == MotionEvent.ACTION_CANCEL) dismissMenu()
                    view.removeCallbacks(edgeScroll)
                    view.translationZ = 0f
                    tabs.forEach { it.root.translationX = 0f }
                    if (groupMenu == null) tab.setActive(tab.position == selected)
                    view.parent.requestDisallowInterceptTouchEvent(false)
                    if (event.actionMasked == MotionEvent.ACTION_UP && target != tab.position)
                        onMove?.invoke(tab.position, target)
                    target = tab.position
                }
            }
            false
        }
    }

    private var tabs: Array<TabUi> = arrayOf()
    private var selected = -1
    private var scrollableMode = false

    private var onTabClick: (TabUi.(Int) -> Unit)? = null

    private val strip = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val scroller = HorizontalScrollView(ctx).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(strip, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override val root: View = scroller

    fun setTabs(categories: List<PickerData.Category>) {
        dismissMenu()
        strip.removeAllViews()
        selected = -1
        // Use horizontally scrollable Pivot strip when text labels are present or count is large
        scrollableMode = onMove != null || onAddGroup != null || categories.any { it.icon == 0 && it.label.length >= 2 }
        tabs = Array(categories.size) {
            val category = categories[it]
            TabUi().apply {
                position = it
                if (category.icon != 0) setIcon(category.icon)
                else setLabel(category.label)
                setActive(false)
            }
        }
        tabs.forEach { tabUi ->
            val lp = if (scrollableMode) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                    tabUi.root.minimumWidth = ctx.dp(42)
                }
            } else {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            strip.addView(tabUi.root, lp)
            if (onMove != null) enableDrag(tabUi, categories[tabUi.position])
            else if (onDeleteAt != null && canDelete(tabUi.position)) tabUi.root.setOnLongClickListener {
                showDeleteMenu(tabUi, categories[tabUi.position])
                true
            }
        }
        // This trailing action scrolls with the strip but is never a page or a drag target.
        onAddGroup?.let { addGroup ->
            val accent = theme.accentKeyBackgroundColor
            val button = ImageButton(ctx).apply {
                contentDescription = WpL10n.t(ctx, "新建分组", "New group")
                setImageResource(R.drawable.ic_baseline_plus_24)
                setColorFilter(if (filledAddButton) Color.WHITE else accent)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                backgroundTintList = null
                background = if (filledAddButton) KeyPressDrawable(
                    ColorDrawable(accent),
                    ColorDrawable(ColorUtils.blendARGB(accent, theme.backgroundColor, 0.30f))
                ) else KeyPressDrawable(
                    ColorDrawable(Color.TRANSPARENT),
                    ColorDrawable(ColorUtils.blendARGB(theme.backgroundColor, accent, 0.18f))
                )
                setPadding(0, 0, 0, 0)
                setOnClickListener { addGroup() }
            }
            strip.addView(button, LinearLayout.LayoutParams(ctx.dp(44), ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    fun activateTab(index: Int) {
        if (index == selected || index !in tabs.indices) return
        if (selected in tabs.indices) {
            tabs[selected].setActive(false)
        }
        val activeView = tabs[index].apply { setActive(true) }.root
        selected = index
        if (scrollableMode) {
            scroller.post {
                val targetX = (activeView.left + activeView.width / 2 - scroller.width / 2).coerceAtLeast(0)
                scroller.smoothScrollTo(targetX, 0)
            }
        }
    }

    private fun onTabClick(tabUi: TabUi) {
        onTabClick?.invoke(tabUi, tabUi.position)
    }

    fun setOnTabClickListener(listener: (TabUi.(Int) -> Unit)? = null) {
        onTabClick = listener
    }
}
