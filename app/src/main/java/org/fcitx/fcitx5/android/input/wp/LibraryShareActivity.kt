// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.input.wp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.plugin.StickerLibrary
import org.fcitx.fcitx5.android.plugin.MetroAddonManager

/** Enabled only while a library accepts shared images. Never ingest an unsolicited share. */
class LibraryShareActivity : AppCompatActivity() {
    private fun tr(zh: String, en: String) = WpL10n.t(this, zh, en)

    @Suppress("DEPRECATION")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val images = runCatching {
            val streams = when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                else -> emptyList()
            }
            val clip = intent.clipData
            streams.ifEmpty {
                (0 until (clip?.itemCount ?: 0)).mapNotNull { clip?.getItemAt(it)?.uri }
            }.filter { uri ->
                uri.scheme == "content" && !uri.authority.isNullOrEmpty() &&
                    packageManager.resolveContentProvider(uri.authority!!, 0)?.packageName != packageName
            }.distinct()
        }.getOrDefault(emptyList())
        val targets = StickerLibrary.targets(this)
        if (images.isEmpty() || targets.isEmpty()) {
            Toast.makeText(this, tr("未收到可读取的图片", "No readable images"), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (targets.size == 1) confirm(targets.first(), images)
        else AlertDialog.Builder(this).setTitle(tr("选择表情库", "Choose library"))
            .setItems(targets.map { it.name }.toTypedArray()) { _, i -> confirm(targets[i], images) }
            .setOnCancelListener { finish() }.show()
    }

    private fun confirm(target: MetroAddonManager.InstalledAddon, images: List<Uri>) {
        val n = images.size
        AlertDialog.Builder(this)
            .setTitle("${target.name} · Metro Keyboard")
            .setMessage(tr("将 $n 张图片复制到键盘表情库？", "Copy $n images to the keyboard library?"))
            .setOnCancelListener { finish() }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setPositiveButton(tr("添加", "Add")) { _, _ ->
                lifecycleScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        StickerLibrary.importImages(this@LibraryShareActivity, target.id, images)
                    }
                    showLibraryReport(result)
                    finish()
                }
            }.show()
    }
}

internal fun AppCompatActivity.showLibraryReport(result: Result<StickerLibrary.Report>) {
    val message = result.fold({ (added, repeated, failed) ->
        WpL10n.t(this, "新增 $added 张 · 重复 $repeated 张 · 失败 $failed 张",
            "$added added · $repeated duplicates · $failed failed")
    }, { WpL10n.t(this, "导入失败，请检查文件权限、格式和剩余空间",
        "Import failed. Check file access, format and available space.") })
    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
