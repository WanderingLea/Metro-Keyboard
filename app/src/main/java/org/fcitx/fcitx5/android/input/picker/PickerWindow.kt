/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.picker

import android.widget.Toast
import org.fcitx.fcitx5.android.input.wp.WpL10n
import androidx.core.content.ContextCompat
import androidx.transition.Transition
import androidx.viewpager2.widget.ViewPager2
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.input.broadcast.ReturnKeyDrawableComponent
import org.fcitx.fcitx5.android.input.dependency.theme
import org.fcitx.fcitx5.android.input.keyboard.CommonKeyActionListener
import org.fcitx.fcitx5.android.input.keyboard.KeyAction
import org.fcitx.fcitx5.android.input.keyboard.KeyActionListener
import org.fcitx.fcitx5.android.input.keyboard.KeyDef
import org.fcitx.fcitx5.android.input.keyboard.KeyboardWindow
import org.fcitx.fcitx5.android.input.popup.PopupComponent
import org.fcitx.fcitx5.android.input.wm.EssentialWindow
import org.fcitx.fcitx5.android.input.wm.InputWindow
import org.fcitx.fcitx5.android.input.wm.InputWindowManager
import org.mechdancer.dependency.manager.must

class PickerWindow(
    override val key: Key,
    private val data: List<Pair<PickerData.Category, Array<String>>>,
    private val density: PickerPageUi.Density,
    private val switchKey: KeyDef,
    private val followKeyBorder: Boolean = true,
    private val policy: PickerPolicy = DefaultPickerPolicy()
) : InputWindow.ExtendedInputWindow<PickerWindow>(), EssentialWindow {

    enum class Key : EssentialWindow.Key {
        Symbol,
        Emoji,
        Emoticon
    }

    private val theme by manager.theme()
    private val windowManager: InputWindowManager by manager.must()
    private val commonKeyActionListener: CommonKeyActionListener by manager.must()
    private val popup: PopupComponent by manager.must()
    private val returnKeyDrawable: ReturnKeyDrawableComponent by manager.must()

    private val keyBorder by ThemeManager.prefs.keyBorder

    private var editor: PickerEditor? = null
    private lateinit var pickerLayout: PickerLayout
    private lateinit var pickerPagesAdapter: PickerPagesAdapter

    override fun enterAnimation(lastWindow: InputWindow): Transition? = null

    override fun exitAnimation(nextWindow: InputWindow): Transition? = null

    private val keyActionListener = KeyActionListener { it, source ->
        when (it) {
            is KeyAction.LayoutSwitchAction -> {
                // Switch to NumberKeyboard before attaching KeyboardWindow
                (windowManager.getEssentialWindow(KeyboardWindow) as KeyboardWindow)
                    .switchLayout(it.act)
                // The real switchLayout (detachCurrentLayout and attachLayout) in KeyboardWindow is postponed,
                // so we have to postpone attachWindow as well
                ContextCompat.getMainExecutor(context).execute {
                    windowManager.attachWindow(KeyboardWindow)
                }
            }

            is KeyAction.FcitxKeyAction -> {
                // we want the behavior of CommitAction (commit the character as-is),
                // but don't want to include it in recently used list
                commonKeyActionListener.listener.onKeyAction(KeyAction.CommitAction(it.act), source)
            }

            else -> {
                if (it is KeyAction.CommitAction) {
                    pickerPagesAdapter.insertRecent(it.text)
                }
                commonKeyActionListener.listener.onKeyAction(it, source)
            }
        }
    }

    override fun onCreateView() = PickerLayout(context, theme, switchKey).apply {
        pickerLayout = this
        val bordered = followKeyBorder && keyBorder
        pickerPagesAdapter = PickerPagesAdapter(
            theme, keyActionListener, data, density, key, context, bordered, policy
        )
        val panel = PickerEditor(this, theme, pickerPagesAdapter)
        editor = panel
        pickerPagesAdapter.onAdd = panel::add
        tabsUi.onAddGroup = panel::addGroup
        tabsUi.onDeleteGroup = { category ->
            val active = pickerPagesAdapter.getCategoryList()[pager.currentItem]
            if (pickerPagesAdapter.deleteGroup(category)) {
                panel.close()
                val groups = pickerPagesAdapter.getCategoryList()
                val index = groups.indexOf(active).takeIf { it >= 0 }
                    ?: pickerPagesAdapter.defaultCategoryIndex
                tabsUi.setTabs(groups)
                pager.setCurrentItem(index, false)
                tabsUi.activateTab(index)
            } else {
                Toast.makeText(context, WpL10n.t(context, "删除分组失败", "Could not delete group"),
                    Toast.LENGTH_SHORT).show()
            }
        }
        pickerPagesAdapter.onManage = panel::manage
        tabsUi.apply {
            onMove = { from, to ->
                editor?.close()
                val active = pickerPagesAdapter.getCategoryList()[pager.currentItem]
                pickerPagesAdapter.move(from, to)
                val cats = pickerPagesAdapter.getCategoryList()
                setTabs(cats)
                val index = cats.indexOf(active)
                pager.setCurrentItem(index, false)
                activateTab(index)
            }
            setTabs(pickerPagesAdapter.getCategoryList())
            setOnTabClickListener { i ->
                editor?.close()
                pager.setCurrentItem(pickerPagesAdapter.getRangeOfCategoryIndex(i).first, false)
            }
        }
        pager.apply {
            adapter = pickerPagesAdapter
            val defaultCat = pickerPagesAdapter.defaultCategoryIndex.coerceAtMost(
                (pickerPagesAdapter.getCategoryList().size - 1).coerceAtLeast(0)
            )
            val range = pickerPagesAdapter.getRangeOfCategoryIndex(defaultCat)
            setCurrentItem(range.first, false)
            tabsUi.activateTab(defaultCat)
            paginationUi.updatePageCount(range.run { last - first + 1 })
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageScrolled(
                    position: Int,
                    positionOffset: Float,
                    positionOffsetPixels: Int
                ) {
                    val range = pickerPagesAdapter.getCategoryRangeOfPage(position)
                    paginationUi.updatePageCount(range.run { last - first + 1 })
                    paginationUi.updateScrollProgress(position - range.first, positionOffset)
                }

                override fun onPageSelected(position: Int) {
                    tabsUi.activateTab(pickerPagesAdapter.getCategoryIndexOfPage(position))
                    popup.dismissAll()
                }
            })
        }
    }

    override fun onCreateBarExtension() = pickerLayout.tabsUi.root

    override fun onAttached() {
        pickerLayout.embeddedKeyboard.also {
            if (pickerPagesAdapter.refreshIfNeeded()) {
                pickerLayout.tabsUi.setTabs(pickerPagesAdapter.getCategoryList())
            }
            val recent = pickerPagesAdapter.defaultCategoryIndex
            pickerLayout.pager.setCurrentItem(recent, false)
            pickerLayout.tabsUi.activateTab(recent)
            pickerPagesAdapter.notifyItemChanged(recent)
            it.onReturnDrawableUpdate(returnKeyDrawable.resourceId)
            it.keyActionListener = keyActionListener
        }
    }

    override fun onDetached() {
        pickerLayout.tabsUi.dismissMenu()
        editor?.close()
        popup.dismissAll()
        pickerLayout.embeddedKeyboard.keyActionListener = null
    }

    override val showTitle = false
}