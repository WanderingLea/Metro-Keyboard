/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.dialog

import android.app.Dialog
import android.content.Context
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.wp.WpMetroDialog
import org.fcitx.fcitx5.android.utils.AppUtil

object AddMoreInputMethodsPrompt {
    fun build(context: Context): Dialog {
        return WpMetroDialog.create(
            ctx = context,
            titleRes = R.string.no_more_input_methods,
            messageRes = R.string.add_more_input_methods,
            positive = WpMetroDialog.Action(
                label = context.getString(R.string.add),
                primary = true
            ) {
                AppUtil.launchMainToInputMethodList(context)
            },
            negative = WpMetroDialog.Action(
                label = context.getString(android.R.string.cancel),
                primary = false
            )
        )
    }
}
