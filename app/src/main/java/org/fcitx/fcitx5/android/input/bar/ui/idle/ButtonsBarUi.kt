/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.bar.ui.idle

import android.content.Context
import androidx.annotation.DrawableRes
import com.google.android.flexbox.AlignItems
import com.google.android.flexbox.FlexboxLayout
import com.google.android.flexbox.JustifyContent
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.bar.ui.ToolButton
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.view

class ButtonsBarUi(override val ctx: Context, private val theme: Theme) : Ui {

    override val root = view(::FlexboxLayout) {
        alignItems = AlignItems.CENTER
        justifyContent = JustifyContent.SPACE_AROUND
    }

    private fun toolButton(@DrawableRes icon: Int) = ToolButton(ctx, icon, theme).also {
        root.addView(it, FlexboxLayout.LayoutParams(ctx.dp(46), ctx.dp(40)))
    }

    val undoButton = toolButton(R.drawable.ic_baseline_undo_24).apply {
        contentDescription = ctx.getString(R.string.undo)
    }

    val redoButton = toolButton(R.drawable.ic_baseline_redo_24).apply {
        contentDescription = ctx.getString(R.string.redo)
    }

    val cursorMoveButton = toolButton(R.drawable.ic_cursor_move).apply {
        contentDescription = ctx.getString(R.string.text_editing)
    }

    val clipboardButton = toolButton(R.drawable.ic_clipboard).apply {
        contentDescription = ctx.getString(R.string.clipboard)
    }

    val moreButton = toolButton(R.drawable.ic_baseline_more_horiz_24).apply {
        contentDescription = ctx.getString(R.string.status_area)
    }

    private val dynamicPluginButtons = mutableListOf<ToolButton>()

    /**
     * Dynamically injects up to 2 user-pinned Metro Keyboard plugins directly into the Quick Toolbar
     * right before the More (`...`) button.
     */
    fun refreshPluginButtons(
        plugins: List<org.fcitx.fcitx5.android.plugin.MetroPluginDescriptor>,
        onPluginClick: (org.fcitx.fcitx5.android.plugin.MetroPluginDescriptor) -> Unit
    ) {
        dynamicPluginButtons.forEach { root.removeView(it) }
        dynamicPluginButtons.clear()

        val insertIdx = root.indexOfChild(moreButton).coerceAtLeast(0)
        plugins.take(2).forEachIndexed { offset, plugin ->
            val btn = ToolButton(ctx, R.drawable.ic_wp_plugin_24, theme).apply {
                contentDescription = plugin.name
                org.fcitx.fcitx5.android.plugin.MetroPluginManager.resolveIconDrawable(ctx, plugin)?.let {
                    setIconDrawable(it)
                }
                setOnClickListener { onPluginClick(plugin) }
            }
            root.addView(btn, insertIdx + offset, FlexboxLayout.LayoutParams(ctx.dp(44), ctx.dp(40)))
            dynamicPluginButtons.add(btn)
        }
    }

}
