// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.plugin

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Build
import android.service.chooser.ChooserResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** Keep accepted sends alive across IME window changes. Reads use the same ordered queue. */
internal object StickerUsage {
    val storage = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + storage)
    private val events = MutableSharedFlow<String>()
    val changes = events.asSharedFlow()

    fun record(context: Context, addon: String, item: String, done: () -> Unit = {}) {
        val app = context.applicationContext
        scope.launch {
            try {
                MetroAddonManager.recordStickerUsage(app, addon, item)
                events.emit(addon)
            } catch (e: Exception) {
                timber.log.Timber.w(e, "Could not record sticker use")
            } finally {
                done()
            }
        }
    }

    fun callback(context: Context, addon: String, item: String): IntentSender {
        val intent = Intent(context, StickerChosenReceiver::class.java)
            .setAction(UUID.randomUUID().toString())
            .putExtra("addon", addon).putExtra("item", item)
        // The system fills in the chooser result. The explicit receiver is not exported.
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_ONE_SHOT or mutable).intentSender
    }
}

class StickerChosenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val addon = intent.getStringExtra("addon") ?: return
        val item = intent.getStringExtra("item") ?: return
        val result = if (Build.VERSION.SDK_INT >= 35)
            intent.getParcelableExtra(Intent.EXTRA_CHOOSER_RESULT, ChooserResult::class.java) else null
        if (result != null) {
            if (result.type != ChooserResult.CHOOSER_RESULT_SELECTED_COMPONENT) return
        } else if (!intent.hasExtra(Intent.EXTRA_CHOSEN_COMPONENT)) return
        val pending = goAsync()
        StickerUsage.record(context, addon, item) { pending.finish() }
    }
}
