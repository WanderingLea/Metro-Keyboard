// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.plugin

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import android.util.AtomicFile
import android.util.Base64
import org.fcitx.fcitx5.android.input.wp.LibraryShareActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/** Import into a native sticker_pack. Only the platform document picker or a confirmed share supplies URIs. */
internal object StickerLibrary {
    const val RECENT = "__recent__"
    const val ANIM = "__animated__"
    const val STILL = "__still__"
    const val UNGROUPED = "local"

    fun targets(ctx: Context) = MetroAddonManager.listInstalledAddons(ctx).filter {
        it.library?.optBoolean("receive_images") == true
    }

    fun syncReceiver(ctx: Context) {
        val enabled = targets(ctx).isNotEmpty()
        ctx.packageManager.setComponentEnabledSetting(ComponentName(ctx, LibraryShareActivity::class.java),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP)
    }

    fun prefs(ctx: Context, key: String) = ctx.getSharedPreferences(
        if (LibraryPackage.legacy(key)) "${key}_history" else "mkdata_history_$key", Context.MODE_PRIVATE)
    fun recent(ctx: Context, key: String) = prefs(ctx, key).getString("ids", "").orEmpty().split(',').filter { it.isNotEmpty() }
    fun record(ctx: Context, key: String, id: String, limit: Int) {
        prefs(ctx, key).edit().putString("ids", (listOf(id) + recent(ctx, key)).distinct().take(limit.coerceIn(1, 500)).joinToString(",")).apply()
    }
    fun clear(ctx: Context, key: String) { prefs(ctx, key).edit().clear().apply() }

    private data class Source(val uri: Uri?, val name: String, val size: Long,
        val open: (() -> java.io.InputStream)? = null)
    private class Input {
        val images = mutableListOf<Source>()
        val groups = mutableMapOf<String, MutableList<String>>()
        val frames = mutableMapOf<String, Int>()
        var counts: JSONObject? = null
    }

    data class Report(val added: Int, val duplicates: Int, val failed: Int)

    private fun readFolder(ctx: Context, tree: Uri, mapping: JSONObject): Input {
        fun spec(name: String) = mapping.optJSONArray(name)?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()
        val groupsSpec = spec("groups")
        val framesSpec = spec("frames")
        val usageSpec = spec("usage")
        val sources = listOf(groupsSpec, framesSpec, usageSpec).mapNotNull { it.firstOrNull() }
        val input = Input()
        val metadata = mutableMapOf<String, Uri>()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        checkNotNull(ctx.contentResolver.query(children, columns, null, null, null)).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
                when (val key = name.lowercase()) {
                    in sources -> metadata[key] = uri
                    else -> if (c.getString(2)?.startsWith("image/") == true) {
                        input.images.add(Source(uri, name, c.getLong(3)))
                    }
                }
            }
        }
        fun json(name: String) = metadata[name]?.let { uri ->
            checkNotNull(ctx.contentResolver.openInputStream(uri)).use { stream ->
                val bytes = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    require(bytes.size() + n <= 8 * 1024 * 1024)
                    bytes.write(buf, 0, n)
                }
                JSONObject(bytes.toString("UTF-8"))
            }
        }
        if (groupsSpec.size == 4) json(groupsSpec[0])?.optJSONArray(groupsSpec[1])?.let { groups ->
            for (i in 0 until groups.length()) {
                val group = groups.optJSONObject(i) ?: continue
                val name = group.optString(groupsSpec[2]).trim()
                if (name.isEmpty()) continue
                val names = group.optJSONArray(groupsSpec[3]) ?: continue
                for (j in 0 until names.length()) {
                    input.groups.getOrPut(names.optString(j)) { mutableListOf() }.add(name)
                }
            }
        }
        if (framesSpec.size == 4) json(framesSpec[0])?.optJSONArray(framesSpec[1])?.let { items ->
            for (i in 0 until items.length()) {
                val row = items.optJSONObject(i) ?: continue
                input.frames[row.optString(framesSpec[2])] = row.optInt(framesSpec[3], 1)
            }
        }
        if (usageSpec.size == 2) input.counts = json(usageSpec[0])?.optJSONObject(usageSpec[1])
        return input
    }

    private fun copy(ctx: Context, image: Source, tmp: File): Pair<String, String> {
        require(image.open != null || image.uri?.scheme == "content")
        val digest = MessageDigest.getInstance("SHA-256")
        (image.open?.invoke() ?: checkNotNull(ctx.contentResolver.openInputStream(checkNotNull(image.uri)))).use { stream ->
            tmp.outputStream().buffered().use { out ->
                val buf = ByteArray(32768)
                var total = 0L
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    total += n
                    require(total <= 64L * 1024 * 1024)
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
                check(total > 0 && (image.size <= 0 || image.size == total))
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.path, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0)
        val ext = when (bounds.outMimeType) {
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            else -> error("Unsupported image")
        }
        val id = Base64.encodeToString(digest.digest(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return id to ext
    }

    fun write(file: File, data: JSONObject) {
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try {
            out.write(data.toString().toByteArray())
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
    }

    fun importImages(ctx: Context, key: String, uris: List<Uri> = emptyList(), tree: Uri? = null) = runCatching {
        val input = tree?.let { readFolder(ctx, it, LibraryPackage.command(ctx, key, "folder").optJSONObject("mapping") ?: JSONObject()) } ?: Input().apply {
            for (uri in uris.distinct()) {
                require(uri.scheme == "content")
                val name = runCatching {
                    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                }.getOrNull()
                images.add(Source(uri, name ?: "image", 0))
            }
        }
        save(ctx, key, input)
    }

    fun importQQ(ctx: Context, key: String, service: IQQFavorites, full: Boolean, progress: (Int, Int) -> Unit): Report {
        val command = LibraryPackage.command(ctx, key, "qq.favorites")
        val group = command.getString("group")
        val start = System.currentTimeMillis()
        val count = service.scan(if (full || !command.optBoolean("incremental")) 0 else prefs(ctx, key).getLong("qq_since", 0))
        if (count < 0) throw java.io.FileNotFoundException()
        val input = Input()
        repeat(count) { i ->
            val label = "$group " + (i + 1)
            input.groups[label] = mutableListOf(group)
            input.images.add(Source(null, label, 0) {
                progress(count - i, count)
                android.os.ParcelFileDescriptor.AutoCloseInputStream(checkNotNull(service.openImage(i)))
            })
        }
        // QQ scans newest first. The data index appends new rows in insertion order.
        input.images.reverse()
        val result = save(ctx, key, input)
        if (result.failed == 0) prefs(ctx, key).edit().putLong("qq_since", start - 1000).apply()
        return result
    }

    private fun editIndex(ctx: Context, key: String, change: (JSONObject) -> Unit) =
        synchronized(MetroAddonManager) {
            val pkg = MetroAddonManager.addonDir(ctx, key)
            require(LibraryPackage.program(pkg)?.runtime != null)
            val file = File(LibraryPackage.data(pkg), "addon.json")
            val index = JSONObject(file.readText())
            change(index)
            write(file, index)
        }

    fun moveFirst(ctx: Context, key: String, item: String) = editIndex(ctx, key) { index ->
        val rows = index.getJSONArray("stickers")
        val position = rows.rows().indexOfFirst { it.getString("id") == item }
        require(position >= 0)
        rows.put(rows.remove(position))
    }

    fun reorder(ctx: Context, key: String, ids: List<String>) = editIndex(ctx, key) {
        it.put("tab_order", JSONArray(ids))
    }

    private fun JSONArray.rows() = List(length()) { getJSONObject(it) }

    fun deleteGroup(ctx: Context, key: String, id: String) = editIndex(ctx, key) { index ->
        val cats = index.getJSONArray("categories")
        require(id != UNGROUPED)
        cats.remove(cats.rows().indexOfFirst { it.getString("id") == id }.also { require(it >= 0) })
        index.optJSONArray("tab_order")?.let { order ->
            for (i in order.length() - 1 downTo 0) if (order.optString(i) == id) order.remove(i)
        }
        for (row in index.getJSONArray("stickers").rows()) {
            val extra = row.optJSONArray("also_in") ?: JSONArray()
            for (i in extra.length() - 1 downTo 0) if (extra.optString(i) == id) extra.remove(i)
            if (row.getString("category") == id) {
                row.put("category", if (extra.length() > 0) extra.remove(0) else UNGROUPED)
            }
        }
    }

    fun assign(ctx: Context, key: String, item: String?, target: String?, name: String? = null): String {
        val id = target ?: "group_" + java.util.UUID.randomUUID()
        editIndex(ctx, key) { index ->
            val cats = index.getJSONArray("categories")
            if (target == null) {
                require(!name.isNullOrBlank() && cats.rows().none { it.getString("name") == name })
                cats.put(JSONObject().put("id", id).put("name", name))
                index.optJSONArray("tab_order")?.put(id)
            } else require(cats.rows().any { it.getString("id") == id })
            if (item != null) {
                val row = index.getJSONArray("stickers").rows().single { it.getString("id") == item }
                row.put("category", id).remove("also_in")
            }
        }
        return id
    }

    private fun save(ctx: Context, key: String, input: Input): Report = synchronized(MetroAddonManager) {
        val pkg = MetroAddonManager.addonDir(ctx, key)
        checkNotNull(LibraryPackage.program(pkg))
        val dir = LibraryPackage.data(pkg)
        val manifest = File(dir, "addon.json")
        val obj = JSONObject(manifest.readText())
        check(obj.getString("id") == key && obj.getString("type") == MetroAddonManager.TYPE_STICKER_PACK)
        val items = obj.getJSONArray("stickers")
        val cats = obj.getJSONArray("categories")
        val byId = (0 until items.length()).associate { items.getJSONObject(it).let { row -> row.getString("id") to row } }.toMutableMap()
        val byName = (0 until cats.length()).associate { cats.getJSONObject(it).let { row -> row.getString("name") to row.getString("id") } }.toMutableMap()
        val folder = File(dir, "images").apply { mkdirs() }
        val tmp = File.createTempFile("emote", ".tmp", ctx.cacheDir)
        val added = mutableListOf<File>()
        var failed = 0
        var duplicates = 0
        try {
            for (image in input.images) {
                val result = try {
                    copy(ctx, image, tmp)
                } catch (e: android.os.RemoteException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (result == null) { failed++; continue }
                val (id, ext) = result
                val row = byId[id] ?: JSONObject().apply {
                    put("id", id)
                    put("file", "images/$id.$ext")
                    put("label", image.name)
                    put("category", UNGROUPED)
                }
                if (id !in byId) {
                    val dest = File(folder, "$id.$ext")
                    check(tmp.renameTo(dest))
                    added.add(dest)
                    byId[id] = row
                    items.put(row)
                } else duplicates++
                val frames = input.frames[image.name]
                if (frames != null || !row.has("animated")) row.put("animated", frames?.let { it > 1 } ?: (ext == "gif"))
                val names = input.groups[image.name].orEmpty()
                if (names.isNotEmpty()) {
                    val ids = names.map { name ->
                        byName.getOrPut(name) {
                            val key = "group_" + java.util.UUID.randomUUID()
                            cats.put(JSONObject().put("id", key).put("name", name))
                            key
                        }
                    }.toMutableSet()
                    row.optJSONArray("also_in")?.let { arr -> for (i in 0 until arr.length()) ids.add(arr.getString(i)) }
                    row.optString("category").takeUnless { it == UNGROUPED }?.let { ids.add(it) }
                    row.put("category", ids.first()).put("also_in", JSONArray(ids.drop(1)))
                }
                val count = input.counts?.optInt(image.name) ?: 0
                if (count > 0) row.put("source_count", maxOf(count, row.optInt("source_count")))
            }
            write(manifest, obj)
        } catch (e: Exception) {
            added.forEach { it.delete() }
            throw e
        } finally {
            tmp.delete()
        }
        MetroPluginManager.notifyAddonsChanged(ctx)
        return Report(added.size, duplicates, failed)
    }
}
