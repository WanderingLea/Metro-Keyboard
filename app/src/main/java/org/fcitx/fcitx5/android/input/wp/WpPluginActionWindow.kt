/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Pure-black AMOLED Metro in-keyboard functional tool panel for .mkaddon (type = action_panel).
 * Renders declarative actions in a sharp 2-column tile grid and executes templates, text transforms,
 * or URI launches directly against the active InputConnection / clipboard.
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import org.fcitx.fcitx5.android.input.picker.PickerData
import org.fcitx.fcitx5.android.input.picker.PickerTabsUi
import org.fcitx.fcitx5.android.plugin.AddonRuntime
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.input.bar.ui.ToolButton
import org.fcitx.fcitx5.android.input.dependency.inputMethodService
import org.fcitx.fcitx5.android.input.dependency.theme
import org.fcitx.fcitx5.android.input.wm.InputWindow
import org.fcitx.fcitx5.android.plugin.MetroAddonManager
import org.fcitx.fcitx5.android.plugin.MetroPluginDescriptor
import org.fcitx.fcitx5.android.plugin.MetroPluginManager
import kotlin.math.roundToInt

class WpPluginActionWindow(
    private val plugin: MetroPluginDescriptor
) : InputWindow.ExtendedInputWindow<WpPluginActionWindow>() {

    private val service: FcitxInputMethodService by manager.inputMethodService()
    private val theme by manager.theme()

    private var actions: List<MetroAddonManager.ActionItemDef> = emptyList()
    private lateinit var recycler: RecyclerView
    private lateinit var emptyView: TextView

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).roundToInt()
    private fun tr(zh: String, en: String): String = WpL10n.t(context, zh, en)

    private class ActionHolder(
        val tile: LinearLayout,
        val title: TextView,
        val subtitle: TextView
    ) : RecyclerView.ViewHolder(tile)

    private val adapter = object : RecyclerView.Adapter<ActionHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ActionHolder {
            val tile = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
                minimumHeight = dp(58)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(0xFF141414.toInt())
                    setStroke(dp(1), 0xFF2C2C2C.toInt())
                }
            }
            val title = TextView(context).apply {
                textSize = 14.5f
                typeface = WpMetroFonts.semibold(context)
                setTextColor(Color.WHITE)
                maxLines = 1
            }
            val sub = TextView(context).apply {
                textSize = 11.5f
                typeface = WpMetroFonts.regular(context)
                setTextColor(0xFF8E8E8E.toInt())
                maxLines = 1
                setPadding(0, dp(2), 0, 0)
            }
            tile.addView(title)
            tile.addView(sub)
            return ActionHolder(tile, title, sub)
        }

        override fun getItemCount(): Int = actions.size

        override fun onBindViewHolder(holder: ActionHolder, position: Int) {
            val item = actions[position]
            holder.title.text = item.label
            val subText = item.subtitle.ifBlank {
                when (item.kind) {
                    "template" -> item.template
                    "transform" -> item.mode
                    "open_url" -> item.url
                    else -> ""
                }
            }
            if (subText.isNotBlank()) {
                holder.subtitle.visibility = View.VISIBLE
                holder.subtitle.text = subText
            } else {
                holder.subtitle.visibility = View.GONE
            }
            holder.tile.setOnClickListener {
                MetroAddonManager.executeAction(context, service, item)
            }
        }
    }

    override val title: String get() = plugin.name

    override fun onCreateBarExtension(): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ToolButton(context, R.drawable.ic_baseline_settings_24, theme).apply {
                contentDescription = tr("扩展设置", "Add-on Settings")
                setOnClickListener {
                    MetroPluginManager.openPluginSettings(context, plugin)
                }
            }, LinearLayout.LayoutParams(dp(40), dp(40)))
        }
    }

    override fun onCreateView(): View {
        val frame = FrameLayout(context).apply {
            setBackgroundColor(Color.BLACK)
        }
        recycler = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, plugin.runtime?.columns ?: 2)
            adapter = this@WpPluginActionWindow.adapter
            setPadding(dp(6), dp(6), dp(6), dp(8))
            clipToPadding = false
        }
        emptyView = TextView(context).apply {
            text = tr("当前扩展未定义可用快捷工具", "No actions defined in this add-on")
            textSize = 13.5f
            typeface = WpMetroFonts.regular(context)
            setTextColor(0xFF888888.toInt())
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        frame.addView(recycler, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        frame.addView(emptyView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val runtime = plugin.runtime ?: return frame
        val strip = PickerTabsUi(context, theme).apply {
            root.setBackgroundColor(theme.backgroundColor)
            if (runtime.reorder) onMove = { from, to ->
                val active = pages[current].id
                pages.add(to, pages.removeAt(from))
                prefs.edit().putString(plugin.id, pages.joinToString(",") { it.id }).apply()
                bindPages(pages.indexOfFirst { it.id == active })
            }
            setOnTabClickListener { selectPage(it) }
        }
        tabs = strip
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(strip.root, -1, dp(44))
            addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        }
    }

    private val prefs by lazy { context.getSharedPreferences("mk_action_tabs", Context.MODE_PRIVATE) }
    private var tabs: PickerTabsUi? = null
    private val pages = mutableListOf<AddonRuntime.Page>()
    private var current = 0
    private var byId = emptyMap<String, MetroAddonManager.ActionItemDef>()

    private fun bindPages(index: Int) {
        tabs?.setTabs(pages.map { PickerData.Category(it.label) })
        selectPage(index)
    }

    private fun selectPage(index: Int) {
        current = index
        tabs?.activateTab(index)
        actions = pages[index].actions.mapNotNull(byId::get)
        recycler.scrollToPosition(0)
        refresh()
    }

    override fun onAttached() {
        actions = MetroAddonManager.loadActions(context, plugin.id)
        val runtime = plugin.runtime ?: return refresh()
        byId = actions.associateBy { it.id }
        val order = if (runtime.reorder) prefs.getString(plugin.id, "").orEmpty().split(',') else emptyList()
        pages.clear()
        pages.addAll(runtime.pages.sortedBy { order.indexOf(it.id).takeIf { pos -> pos >= 0 } ?: Int.MAX_VALUE })
        if (pages.isNotEmpty()) bindPages(0) else refresh()
    }

    private fun refresh() {
        adapter.notifyDataSetChanged()
        emptyView.visibility = if (actions.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDetached() { tabs?.dismissMenu() }
}
