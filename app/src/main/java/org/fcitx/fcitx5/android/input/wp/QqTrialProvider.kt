// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.inputmethod.InputConnection
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** QQ experiment. Only scratch copies, never grant an entire directory or a library original. */
class QqTrialProvider : FileProvider() {
    private class Ticket(val uid: Int, val read: () -> Unit) {
        val expires = SystemClock.elapsedRealtime() + 60_000L
        val opened = AtomicBoolean()
    }

    companion object {
        const val QQ = "com.tencent.mobileqq"
        private const val TAG = "MetroQQTrial"
        private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION
        private val tickets = ConcurrentHashMap<Uri, Ticket>()
        private val handler = Handler(Looper.getMainLooper())

        private fun prepare(src: File, dst: File): Boolean {
            require(src.isFile && src.length() in 1L..32L * 1024 * 1024)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(src.path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0)
            if (bounds.outMimeType == "image/gif") {
                src.inputStream().use { input -> dst.outputStream().use { input.copyTo(it) } }
                return false
            }
            if (bounds.outMimeType !in listOf("image/jpeg", "image/png")) {
                error("Unsupported input")
            }
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            // Keep common HD stickers (e.g. 1024x1024, 1080x1080) at full resolution; only cap >2048px.
            val maxPixels = 4_194_304.0
            val scale = minOf(1.0, 2048.0 / maxOf(origW, origH),
                kotlin.math.sqrt(maxPixels / (origW.toDouble() * origH.toDouble())))
            val targetW = (origW * scale).toInt().coerceAtLeast(1)
            val targetH = (origH * scale).toInt().coerceAtLeast(1)
            var sample = 1
            while (origW / (sample * 2) >= targetW && origH / (sample * 2) >= targetH) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inScaled = false
            }
            val raw = checkNotNull(BitmapFactory.decodeFile(src.path, opts))
            val bitmap = if (raw.width == targetW && raw.height == targetH) raw else {
                val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                if (scaled !== raw) raw.recycle()
                scaled
            }
            try {
                val width = bitmap.width
                val height = bitmap.height
                val argb = IntArray(width * height)
                bitmap.getPixels(argb, 0, width, 0, 0, width, height)
                dst.outputStream().buffered().use { StaticStickerGif.encode(it, width, height, argb) }
            } finally {
                bitmap.recycle()
            }
            return true
        }

        suspend fun send(app: Context, src: File, connection: () -> InputConnection?, read: () -> Unit): Boolean {
            val dir = File(app.cacheDir, "sticker-send/gif_output")
            val dst = File(dir, "static_v1_" + UUID.randomUUID().toString().replace("-", "") + ".gif")
            var scheduled = false
            var granted: Uri? = null
            fun expire() {
                granted?.let { uri ->
                    val entry = tickets.remove(uri)
                    runCatching { app.revokeUriPermission(uri, READ) }
                    Log.i(TAG, "C3 expired opened=" + entry?.opened?.get())
                }
                dst.delete()
            }
            return try {
                val (uri, uid) = withContext(Dispatchers.IO) {
                    check(dir.isDirectory || dir.mkdirs())
                    // Reap orphaned snapshots after a process restart.
                    dir.listFiles()?.filter { it.name.startsWith("static_v1_") &&
                        it.lastModified() < System.currentTimeMillis() - 300_000 }?.forEach { it.delete() }
                    val converted = prepare(src, dst)
                    val result = FileProvider.getUriForFile(app, app.packageName + ".sticker.provider", dst)
                    check(app.contentResolver.openFileDescriptor(result, "r")?.use {
                        it.statSize > 0 && it.statSize == dst.length()
                    } == true && app.contentResolver.getType(result) == "image/gif")
                    val target = app.packageManager.getApplicationInfo(QQ, 0).uid
                    Log.i(TAG, "C3 gif=true converted=$converted selfRead=true")
                    result to target
                }
                val ic = connection() ?: return false
                granted = uri
                val ticket = Ticket(uid, read)
                tickets[uri] = ticket
                app.grantUriPermission(QQ, uri, READ)
                check(app.checkUriPermission(uri, -1, uid, READ) == PackageManager.PERMISSION_GRANTED)
                // Compatibility with the QQ flow observed in SuzuEmojy Android 1.9.0.
                val data = Bundle().apply { putParcelable("EXP_PATH_URI", uri) }
                val batch = ic.beginBatchEdit()
                val sent = try {
                    ic.performPrivateCommand("com.sogou.inputmethod.exp.commit", data)
                } finally {
                    ic.endBatchEdit()
                }
                Log.i(TAG, "C3 grant=true batch=$batch dispatched=$sent")
                if (sent) {
                    scheduled = handler.postDelayed({ expire() }, 60_000)
                    handler.postDelayed({ Log.i(TAG, "C3 5s opened=" + ticket.opened.get()) }, 5000)
                }
                sent
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (e: Exception) {
                Log.w(TAG, "C3 error=" + e.javaClass.simpleName)
                false
            } finally {
                if (!scheduled) expire()
            }
        }
    }

    override fun getType(uri: Uri): String? {
        if (Binder.getCallingUid() != Process.myUid()) Log.i(TAG, "C3 external type query")
        return super.getType(uri)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        val caller = Binder.getCallingUid()
        if (caller == Process.myUid()) return super.openFile(uri, mode) ?: throw FileNotFoundException()
        val ticket = tickets[uri] ?: throw FileNotFoundException()
        if (caller != ticket.uid || SystemClock.elapsedRealtime() >= ticket.expires)
            throw FileNotFoundException()
        val fd = super.openFile(uri, mode) ?: throw FileNotFoundException()
        if (ticket.opened.compareAndSet(false, true)) {
            Log.i(TAG, "C3 opened=true")
            handler.post { ticket.read() }
        }
        return fd
    }
}
