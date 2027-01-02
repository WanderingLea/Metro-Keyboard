// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.plugin

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** V2 programs use a closed vocabulary. Never execute code or paths supplied by an archive. */
internal object LibraryPackage {
    fun legacy(id: String) = id == "emotelib"
    fun data(pkg: File) = File(File(pkg.parentFile!!.parentFile, "mkdata"), pkg.name)
    data class Program(val library: JSONObject, val runtime: AddonRuntime?)

    fun program(pkg: File): Program? {
        val manifest = File(pkg, "addon.json")
        if (!manifest.isFile) return null
        val obj = JSONObject(manifest.readText())
        return if (isLibrary(obj)) validate(obj) else null
    }

    fun isLibrary(obj: JSONObject) = obj.optInt("format_version") == 2 ||
        (obj.optInt("format_version") == 3 && obj.optString("type") == "sticker_pack")

    fun menu(program: JSONObject): List<JSONObject> {
        val ops = program.getJSONArray("menu")
        return List(ops.length()) { ops.getJSONObject(it) }
    }

    fun command(ctx: Context, id: String, source: String) =
        menu(checkNotNull(program(MetroAddonManager.addonDir(ctx, id))).library).single { it.getString("source") == source }

    fun validate(obj: JSONObject): Program {
        val id = obj.getString("id")
        require(id == MetroAddonManager.sanitizeId(id) && obj.getString("type") == "sticker_pack")
        require(isLibrary(obj) && obj.optJSONArray("stickers")?.length() in listOf(null, 0))
        val runtime = if (obj.getInt("format_version") == 3) AddonRuntime.compile(obj) else null
        val lib = obj.getJSONObject("library")
        val actions = menu(lib)
        require(actions.size in 1..3 && actions.distinctBy { it.getString("source") }.size == actions.size)
        actions.forEach {
            require(it.getString("op") == "import" && it.getString("source") in setOf("folder", "photos", "qq.favorites"))
            require(it.getString("zh").isNotBlank() && it.getString("en").isNotBlank())
            if (it.getString("source") == "qq.favorites") require(it.getString("group").isNotBlank())
        }
        require(lib.getString("tap") in setOf("insert", "share") && lib.optString("hold") in listOf("", "share"))
        require(lib.optString("fallback") in listOf("", "paste") && lib.optInt("recent_limit", 48) in 1..500)
        val tabs = lib.getJSONArray("tabs")
        val names = List(tabs.length()) { tabs.getString(it) }
        require(names.firstOrNull() == "all" && names.distinct() == names &&
            names.all { it in setOf("all", "groups", "recent", "frequent", "animated", "still", "unsorted") })
        require(lib.optString("tab_style") in listOf("", "picker"))
        require(lib.optString("all_order") in listOf("", "newest"))
        if (lib.optString("tab_style") == "picker") require("groups" in names)
        val plan = runtime ?: AddonRuntime.legacyPicker.takeIf { lib.optString("tab_style") == "picker" }
        return Program(lib, plan)
    }

    fun index(dir: File, id: String): JSONObject {
        val file = File(dir, "addon.json")
        if (file.isFile) return JSONObject(file.readText())
        return JSONObject().put("id", id).put("type", "sticker_pack")
            .put("categories", JSONArray().put(JSONObject().put("id","local").put("name","未分类")))
            .put("stickers", JSONArray())
    }

    // Move the v1 library without duplicating hundreds of MB. Roll back failed switches.
    fun install(pkg: File, tmp: File, old: MetroAddonManager.InstalledAddon?) {
        val dir = data(pkg)
        dir.parentFile!!.mkdirs()
        val migrate = old != null && old.library == null
        if (migrate) require(legacy(pkg.name) && !dir.exists() && old?.type == "sticker_pack")
        val previous = if (migrate) dir else File(pkg.parentFile, ".tmp_old_${pkg.name}")
        if (pkg.exists()) {
            require(old != null && !previous.exists())
            check(pkg.renameTo(previous))
        }
        try {
            if (!dir.exists()) {
                check(dir.mkdirs())
                StickerLibrary.write(File(dir, "addon.json"), index(dir, pkg.name))
            }
            require(index(dir, pkg.name).getString("id") == pkg.name)
            check(tmp.renameTo(pkg))
        } catch (e: Exception) {
            if (previous.exists()) check(previous.renameTo(pkg))
            throw e
        }
        if (!migrate) previous.deleteRecursively()
    }

    private const val TOTAL = 8L * 1024 * 1024 * 1024
    private const val IMAGE = 64L * 1024 * 1024
    private const val JSON = 64L * 1024 * 1024
    private val imageName = Regex("images/[a-zA-Z0-9_-]{43}[.](png|jpg|gif|webp)")

    private fun clean(obj: JSONObject) = JSONObject().put("id", obj.getString("id"))
        .put("type","sticker_pack").put("categories", obj.getJSONArray("categories"))
        .put("stickers", obj.getJSONArray("stickers"))
        .putOpt("tab_order", obj.optJSONArray("tab_order"))

    fun backup(ctx: Context, id: String, uri: Uri, full: Boolean) = synchronized(MetroAddonManager) {
        val pkg = MetroAddonManager.addonDir(ctx, id)
        checkNotNull(program(pkg))
        val dir = data(pkg)
        val obj = clean(index(dir, id))
        val prefs = StickerLibrary.prefs(ctx, id)
        obj.put("data_version", 1).put("recent", prefs.getString("ids", ""))
            .put("since", prefs.getLong("qq_since", 0))
        val usage = File(dir, "usage.json")
        if (usage.isFile) obj.put("usage", JSONObject(usage.readText()))
        val entries = obj.getJSONArray("stickers")
        val files = List(entries.length()) {
            val name = entries.getJSONObject(it).getString("file")
            require(imageName.matches(name))
            File(dir, name).also { f -> require(f.isFile && f.length() in 1..IMAGE) }
        }
        val meta = obj.toString().toByteArray()
        require(meta.size <= JSON && files.size <= 100000 && files.sumOf { it.length() } <= TOTAL)
        ZipOutputStream(checkNotNull(ctx.contentResolver.openOutputStream(uri, "wt")).buffered()).use { zip ->
            fun add(name: String, file: File) {
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            if (full) add("package.json", File(pkg, "addon.json"))
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(meta)
            zip.closeEntry()
            zip.setLevel(0)
            files.forEach { add("images/" + it.name, it) }
        }
    }

    private fun swap(ctx: Context, id: String, stage: File) {
        val dir = data(MetroAddonManager.addonDir(ctx, id))
        val old = File(dir.parentFile, ".previous-$id")
        require(!old.exists())
        check(dir.renameTo(old))
        if (!stage.renameTo(dir)) {
            check(old.renameTo(dir))
            error("Cannot replace library")
        }
        old.deleteRecursively()
        StickerLibrary.clear(ctx, id)
    }

    fun clear(ctx: Context, id: String) = synchronized(MetroAddonManager) {
        val pkg = MetroAddonManager.addonDir(ctx, id)
        checkNotNull(program(pkg))
        val stage = File(data(pkg).parentFile, ".clear-" + java.util.UUID.randomUUID())
        check(stage.mkdir())
        StickerLibrary.write(File(stage, "addon.json"), index(stage, id))
        swap(ctx, id, stage)
        MetroPluginManager.notifyAddonsChanged(ctx)
    }

    // Only the explicit full-backup flow may bootstrap a missing package.
    fun previewBackup(ctx: Context, uri: Uri): JSONObject {
        return java.util.zip.ZipInputStream(checkNotNull(ctx.contentResolver.openInputStream(uri)).buffered()).use { zip ->
            require(zip.nextEntry?.name == "package.json")
            val bytes = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = zip.read(buffer)
                if (n < 0) break
                require(bytes.size() + n <= 1024 * 1024)
                bytes.write(buffer, 0, n)
            }
            JSONObject(bytes.toString("UTF-8")).also { validate(it) }
        }
    }

    // Data-only restores must never install or change the program.
    fun restore(ctx: Context, id: String, uri: Uri, approved: JSONObject? = null): Int = synchronized(MetroAddonManager) {
        val pkg = MetroAddonManager.addonDir(ctx, id)
        if (approved == null || pkg.exists()) checkNotNull(program(pkg))
        else require(approved.getString("id") == id && validate(approved).library.length() > 0)
        val dir = data(pkg)
        val stage = File(dir.parentFile, ".restore-" + java.util.UUID.randomUUID())
        check(File(stage, "images").mkdirs())
        val archive = File.createTempFile("library", ".zip", ctx.cacheDir)
        try {
            checkNotNull(ctx.contentResolver.openInputStream(uri)).use { input ->
                archive.outputStream().use { out ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        require(out.channel.position() + n <= TOTAL + 2 * JSON)
                        out.write(buf, 0, n)
                    }
                }
            }
            ZipFile(archive).use { zip ->
                require(zip.size() <= 100003)
                val names = mutableSetOf<String>()
                for (entry in zip.entries()) require(names.add(entry.name))
                if (approved != null) {
                    val packageEntry = requireNotNull(zip.getEntry("package.json"))
                    require(packageEntry.size in 1..1048576)
                    val manifest = JSONObject(zip.getInputStream(packageEntry).bufferedReader().use { it.readText() })
                    require(manifest.toString() == approved.toString())
                }
                val oldFormat = "data.json" !in names
                val meta = if (oldFormat) "addon.json" else "data.json"
                val header = requireNotNull(zip.getEntry(meta))
                require(header.size in 1..JSON)
                val obj = JSONObject(zip.getInputStream(header).bufferedReader().use { it.readText() })
                require(obj.getString("id") == id && obj.getString("type") == "sticker_pack")
                if (oldFormat) require(legacy(id) && obj.getInt("format_version") == 1 && obj.getJSONArray("stickers").length() > 0)
                else require(obj.getInt("data_version") == 1)
                val rows = obj.getJSONArray("stickers")
                val expected = mutableSetOf(meta)
                if (!oldFormat && "package.json" in names) expected.add("package.json")
                var total = 0L
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val name = row.getString("file")
                    require(imageName.matches(name) && expected.add(name))
                    val entry = requireNotNull(zip.getEntry(name))
                    require(entry.size in 1..IMAGE)
                    total += entry.size
                    require(total <= TOTAL)
                    val file = File(stage, name)
                    val digest = MessageDigest.getInstance("SHA-256")
                    zip.getInputStream(entry).use { input ->
                        file.outputStream().use { output ->
                            val buf = ByteArray(32768)
                            var written = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                written += n
                                require(written <= entry.size)
                                digest.update(buf, 0, n)
                                output.write(buf, 0, n)
                            }
                            require(written == entry.size)
                        }
                    }
                    val hash = Base64.encodeToString(digest.digest(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                    require(hash == row.getString("id") && file.nameWithoutExtension == hash)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, bounds)
                    require(bounds.outWidth > 0 && bounds.outHeight > 0)
                }
                require(expected == names)
                val cats = obj.getJSONArray("categories")
                val groups = (0 until cats.length()).map { cats.getJSONObject(it).getString("id") }.toSet()
                for (i in 0 until rows.length()) {
                    val item = rows.getJSONObject(i)
                    require(item.getString("category") in groups || item.getString("category") == "local")
                    item.optJSONArray("also_in")?.let { other ->
                        for (j in 0 until other.length()) require(other.getString(j) in groups)
                    }
                }
                StickerLibrary.write(File(stage, "addon.json"), clean(obj))
                obj.optJSONObject("usage")?.let { StickerLibrary.write(File(stage, "usage.json"), it) }
                if (!pkg.exists() && approved != null) {
                    val tmp = File(pkg.parentFile, ".tmp_" + java.util.UUID.randomUUID())
                    try {
                        check(tmp.mkdir())
                        StickerLibrary.write(File(tmp, "addon.json"), approved)
                        install(pkg, tmp, null)
                    } finally {
                        tmp.deleteRecursively()
                    }
                }
                swap(ctx, id, stage)
                StickerLibrary.syncReceiver(ctx)
                StickerLibrary.prefs(ctx, id).edit().putString("ids",obj.optString("recent"))
                    .putLong("qq_since",obj.optLong("since")).apply()
                MetroPluginManager.notifyAddonsChanged(ctx)
                rows.length()
            }
        } finally {
            archive.delete()
            stage.deleteRecursively()
        }
    }
}
