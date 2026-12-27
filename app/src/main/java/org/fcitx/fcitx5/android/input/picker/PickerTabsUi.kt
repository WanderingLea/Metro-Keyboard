/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.picker

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.gravityCenter
import splitties.views.imageDrawable

class PickerTabsUi(override val ctx: Context, val theme: Theme) : Ui {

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

    var onMove: ((Int, Int) -> Unit)? = null

    private fun enableDrag(tab: TabUi) {
        val view = tab.root
        var dragging = false
        var grab = 0f
        var target = tab.position
        var lastX = 0f
        fun preview() {
            val x = lastX + scroller.scrollX - grab
            view.translationX = x.coerceIn(0f, (strip.width - view.width).coerceAtLeast(0).toFloat()) - view.left
            val center = view.x + view.width / 2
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
            dragging = true
            view.parent.requestDisallowInterceptTouchEvent(true)
            view.translationZ = ctx.dp(8).toFloat()
            view.setBackgroundColor(theme.accentKeyBackgroundColor)
            view.postOnAnimation(edgeScroll)
            true
        }
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    grab = event.x
                    lastX = view.left + grab - scroller.scrollX
                }
                MotionEvent.ACTION_MOVE -> if (dragging) {
                    lastX = view.x + event.x - scroller.scrollX
                    preview()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    dragging = false
                    view.removeCallbacks(edgeScroll)
                    view.translationZ = 0f
                    tabs.forEach { it.root.translationX = 0f }
                    tab.setActive(tab.position == selected)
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
        strip.removeAllViews()
        selected = -1
        // Use horizontally scrollable Pivot strip when text labels are present or count is large
        scrollableMode = categories.any { it.icon == 0 && it.label.length >= 2 }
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
            if (onMove != null) enableDrag(tabUi)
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
