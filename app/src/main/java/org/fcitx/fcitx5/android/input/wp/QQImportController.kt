// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.input.wp

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.fcitx.fcitx5.android.plugin.LibraryPackage
import org.fcitx.fcitx5.android.plugin.StickerLibrary
import org.fcitx.fcitx5.android.plugin.IQQFavorites
import org.fcitx.fcitx5.android.plugin.QQFavoritesService
import rikka.shizuku.Shizuku

internal class QQImportController(private val host: AppCompatActivity, private val key: String, private val refresh: () -> Unit) :
    DefaultLifecycleObserver {
    private fun tr(zh: String, en: String) = WpL10n.t(host, zh, en)
    private var pending: Boolean? = null
    private var running = false
    private var dialog: AlertDialog? = null
    private val permission = Shizuku.OnRequestPermissionResultListener { code, grant ->
        if (code == 4201) pending?.let { full ->
            pending = null
            if (grant == PackageManager.PERMISSION_GRANTED) start(full)
            else message(tr("授权未通过。仍可从相册或文件导入。", "Access denied. You can still import from files."))
        }
    }

    init {
        host.lifecycle.addObserver(this)
        Shizuku.addRequestPermissionResultListener(permission)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        pending = null
        Shizuku.removeRequestPermissionResultListener(permission)
        dialog?.dismiss()
    }

    private fun message(text: String) {
        dialog = AlertDialog.Builder(host).setTitle("Metro Keyboard · QQ").setMessage(text)
            .setPositiveButton(android.R.string.ok, null).show()
    }

    fun choose() {
        if (running || pending != null) return
        if (!Shizuku.pingBinder()) {
            message(tr("请先安装并启动 Shizuku，再返回这里重试。也可直接从相册或文件添加。",
                "Start Shizuku and try again, or import from photos or files."))
            return
        }
        val incremental = LibraryPackage.command(host, key, "qq.favorites").optBoolean("incremental")
        val prompt = AlertDialog.Builder(host).setTitle(tr("导入 QQ 表情收藏", "Import QQ favorites"))
            .setMessage(tr("通过 Shizuku 只读访问本机 QQ 表情收藏目录，复制到当前插件。首次导入和完整扫描可能包含已删除的旧表情。授权对象为 Metro Keyboard，可在 Shizuku 中撤销。",
                "Copy local QQ favorites into this library. First import and full scans can include deleted stickers. You can revoke Metro Keyboard access in Shizuku."))
            .setNegativeButton(android.R.string.cancel, null)
        if (incremental) {
            prompt.setPositiveButton(tr("导入新增", "Import new")) { _, _ -> request(false) }
            prompt.setNeutralButton(tr("完整扫描", "Full scan")) { _, _ -> request(true) }
        } else prompt.setPositiveButton(tr("完整扫描", "Full scan")) { _, _ -> request(true) }
        dialog = prompt.show()
    }

    private fun request(full: Boolean) {
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) start(full)
            else {
                pending = full
                Shizuku.requestPermission(4201)
            }
        } catch (_: Exception) {
            pending = null
            unavailable()
        }
    }

    private fun unavailable() = message(tr("未能连接 Shizuku，请检查服务和授权后重试。",
        "Check Shizuku and authorization, then retry."))

    private fun start(full: Boolean) {
        running = true
        val progress = AlertDialog.Builder(host).setTitle("Metro Keyboard · QQ")
            .setMessage(tr("正在连接 Shizuku…", "Connecting to Shizuku…")).setCancelable(false).show()
        dialog = progress
        host.lifecycleScope.launch {
            val args = Shizuku.UserServiceArgs(ComponentName(host, QQFavoritesService::class.java))
                .daemon(false).processNameSuffix("qq_import").version(1)
            val ready = CompletableDeferred<IQQFavorites>()
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                    ready.complete(IQQFavorites.Stub.asInterface(binder))
                }
                override fun onServiceDisconnected(name: ComponentName) {
                    ready.completeExceptionally(IllegalStateException())
                }
            }
            try {
                Shizuku.bindUserService(args, connection)
                val service = withTimeoutOrNull(12000) { ready.await() } ?: error("Timeout")
                val result = withContext(Dispatchers.IO) {
                    StickerLibrary.importQQ(host.applicationContext, key, service, full) { i, total ->
                        if (i == 1 || i % 10 == 0 || i == total) host.runOnUiThread {
                            if (progress.isShowing) progress.setMessage(tr("正在导入", "Importing") + "  $i / $total")
                        }
                    }
                }
                refresh()
                val (n, d, f) = result
                message(tr("新增 $n 张 · 重复 $d 张 · 失败 $f 张", "$n added · $d duplicates · $f failed"))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: java.io.FileNotFoundException) {
                message(tr("无法读取本机 QQ 表情收藏目录。请检查是否已在 QQ 中收藏表情，或从相册添加。",
                    "QQ favorites folder unavailable. Save stickers in QQ first or import photos."))
            } catch (_: java.io.IOException) {
                message(tr("写入失败，请检查剩余空间。", "Could not save. Check available space."))
            } catch (_: Exception) {
                unavailable()
            } finally {
                running = false
                progress.dismiss()
                runCatching { Shizuku.unbindUserService(args, connection, true) }
            }
        }
    }
}
