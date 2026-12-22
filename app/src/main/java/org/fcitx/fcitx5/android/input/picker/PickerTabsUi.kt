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
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView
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

        override val root = view(::CustomGestureView) {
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
