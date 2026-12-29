// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.plugin

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.File
import kotlin.system.exitProcess

/** Short-lived Shizuku user service. No caller-supplied paths or commands. */
class QQFavoritesService : IQQFavorites.Stub() {
    private val folder = File("/sdcard/Android/data/com.tencent.mobileqq/Tencent/QQ_Favorite")
    private var files = emptyList<File>()

    @Synchronized override fun scan(since: Long): Int {
        val children = folder.listFiles() ?: return -1
        files = children.filter {
            it.isFile && it.length() in 1..(64L * 1024 * 1024) &&
                (since == 0L || it.lastModified() >= since)
        }.sortedByDescending { it.lastModified() }
        return files.size
    }

    @Synchronized override fun openImage(index: Int): ParcelFileDescriptor? = runCatching {
        val file = files[index]
        val fd = Os.open(file.path, OsConstants.O_RDONLY or OsConstants.O_NOFOLLOW or
            OsConstants.O_NONBLOCK or OsConstants.O_CLOEXEC, 0)
        try {
            val stat = Os.fstat(fd)
            require(OsConstants.S_ISREG(stat.st_mode) && stat.st_size in 1..(64L * 1024 * 1024))
            ParcelFileDescriptor.dup(fd)
        } finally {
            Os.close(fd)
        }
    }.getOrNull()

    override fun destroy(): Unit = exitProcess(0)
}
