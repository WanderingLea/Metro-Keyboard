/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.dialog

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.FcitxAPI
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.input.wp.WpMetroDialog
import org.fcitx.fcitx5.android.utils.AppUtil
import splitties.dimensions.dp
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.wrapContent
import splitties.views.dsl.recyclerview.recyclerView
import splitties.views.recyclerview.verticalLayoutManager

object InputMethodPickerDialog {
    suspend fun build(
        fcitx: FcitxAPI,
        service: FcitxInputMethodService,
        context: Context
    ): Dialog {
        val entries = InputMethodData.resolve(fcitx, service)
        val enabledIM = fcitx.inputMethodEntryCached.uniqueName
        val enabledIndex = entries.indexOfFirst { it.uniqueName == enabledIM }
        val dividerIndex = entries.indexOfFirst { it.ime }
        lateinit var dialog: Dialog
        val list = context.recyclerView {
            layoutParams = ViewGroup.LayoutParams(matchParent, wrapContent)
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            layoutManager = verticalLayoutManager()
            adapter = InputMethodListAdapter(entries, enabledIndex) {
                val (uniqueName, _, ime) = it
                if (ime) service.switchInputMethod(uniqueName)
                else service.lifecycleScope.launch { fcitx.activateIme(uniqueName) }
                dialog.dismiss()
            }
            if (dividerIndex > 0) {
                val divider = object : ColorDrawable(0xFF2E2E2E.toInt()) {
                    override fun getIntrinsicHeight(): Int = context.dp(1)
                }
                addItemDecoration(SingleDividerDecoration(divider, dividerIndex))
            }
        }
        dialog = WpMetroDialog.create(
            ctx = context,
            titleRes = R.string.choose_input_method,
            contentView = list,
            neutral = WpMetroDialog.Action(
                label = context.getString(R.string.input_methods),
                primary = false
            ) {
                AppUtil.launchMainToInputMethodList(context)
            },
            negative = WpMetroDialog.Action(
                label = context.getString(android.R.string.cancel),
                primary = false
            )
        )
        return dialog
    }
}
