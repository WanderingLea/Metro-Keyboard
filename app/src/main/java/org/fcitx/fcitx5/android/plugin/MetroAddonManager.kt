/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Metro Keyboard Add-on (.mkaddon) v1 engine:
 * Strictly scoped to functional keyboard extensions (sticker_pack & action_panel).
 * Sound packs, fonts, dictionaries, custom phrases, and kaomoji keep their dedicated settings entries.
 */
package org.fcitx.fcitx5.android.plugin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.FileProvider
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.input.wp.WpL10n
import org.fcitx.fcitx5.android.utils.appContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.random.Random

object MetroAddonManager {

    const val FORMAT_VERSION = 1
    const val TYPE_STICKER_PACK = "sticker_pack"
    const val TYPE_ACTION_PANEL = "action_panel"
    const val CATEGORY_FREQUENT = "__frequent__"
    const val CATEGORY_ALL = "__all__"

    private const val MANIFEST_FILE = "addon.json"
    private const val USAGE_FILE = "usage.json"
    private const val MAX_ENTRIES = 1000
    private const val MAX_TOTAL_BYTES = 150L * 1024L * 1024L

    private val SUPPORTED_IMAGE_EXTS = setOf("png", "webp", "gif", "jpg", "jpeg")

    data class StickerCategoryDef(val id: String, val name: String)

    data class StickerItemDef(
        val id: String,
        val fileRelPath: String,
        val categoryId: String,
        val label: String,
        val tags: List<String> = emptyList(),
        val alsoIn: List<String> = emptyList(),
        val animated: Boolean = false,
        val sourceCount: Int = 0
    )

    data class ActionItemDef(
        val id: String,
        val label: String,
        val subtitle: String,
        val kind: String, // "template" | "transform" | "open_url"
        val template: String = "",
        val mode: String = "",
        val prefix: String = "",
        val suffix: String = "",
        val pattern: String = "",
        val replacement: String = "",
        val url: String = ""
    )

    data class InstalledAddon(
        val id: String,
        val type: String,
        val name: String,
        val version: String,
        val author: String,
        val description: String,
        val defaultPlacement: PluginPlacement,
        val directExecute: Boolean,
        val dir: File,
        val iconFile: File?,
        val itemCount: Int,
        val categoryCount: Int,
        val runtime: AddonRuntime? = null,
        val library: JSONObject? = null
    )

    data class AddonPreview(
        val id: String,
        val type: String,
        val name: String,
        val version: String,
        val author: String,
        val description: String,
        val defaultPlacement: PluginPlacement,
        val itemCount: Int,
        val categoryCount: Int,
        val iconBitmap: Bitmap?,
        val previewThumbs: List<Bitmap>,
        val actionLabels: List<String>,
        val existingVersion: String?,
        val library: Boolean = false
    )

    fun addonsRoot(ctx: Context = appContext): File =
        File(ctx.filesDir, "mkaddons").apply { mkdirs() }

    fun addonDir(ctx: Context, id: String): File =
        File(addonsRoot(ctx), sanitizeId(id))

    fun getFileContentUri(ctx: Context, file: File): Uri =
        FileProvider.getUriForFile(ctx, "${ctx.packageName}.addon.fileprovider", file)

    fun mimeTypeForFile(file: File): String = when (file.extension.lowercase(Locale.ROOT)) {
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "image/png"
    }

    fun sanitizeId(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]"), "_")
        return cleaned.trim('_', '.').ifBlank { "addon_${System.currentTimeMillis()}" }.take(64)
    }

    fun listInstalledAddons(ctx: Context = appContext): List<InstalledAddon> {
        val root = addonsRoot(ctx)
        val dirs = root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".tmp_") } ?: return emptyList()
        val result = mutableListOf<InstalledAddon>()
        for (dir in dirs) {
            parseInstalledAddonDir(dir)?.let { result.add(it) }
        }
        return result.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    fun getInstalledAddon(ctx: Context, id: String): InstalledAddon? {
        val dir = addonDir(ctx, id)
        return if (dir.isDirectory) parseInstalledAddonDir(dir) else null
    }

    private fun parseInstalledAddonDir(dir: File): InstalledAddon? {
        val manifestFile = File(dir, MANIFEST_FILE)
        if (!manifestFile.isFile) return null
        return runCatching {
            val obj = JSONObject(manifestFile.readText(Charsets.UTF_8))
            val format = obj.optInt("format_version", FORMAT_VERSION)
            if (format !in 1..3) return null
            val program = if (LibraryPackage.isLibrary(obj)) LibraryPackage.validate(obj) else null
            val library = program?.library
            val runtime = program?.runtime ?: if (format == 3) AddonRuntime.compile(obj) else null
            val type = obj.optString("type", "").trim().lowercase(Locale.ROOT)
            if (type != TYPE_STICKER_PACK && type != TYPE_ACTION_PANEL) return null
            val id = sanitizeId(obj.optString("id", dir.name))
            val name = obj.optString("name", id).ifBlank { id }
            val version = obj.optString("version", "1.0.0").ifBlank { "1.0.0" }
            val author = obj.optString("author", "").trim()
            val desc = obj.optString("description", "").trim()
            val placement = PluginPlacement.fromWireId(obj.optString("default_placement", "toolbar"))
            val directExecute = obj.optBoolean("direct_execute", false)
            val iconRel = obj.optString("icon", "").trim()
            val iconFile = iconRel.takeIf { it.isNotBlank() }?.let { safeChild(dir, it) }?.takeIf { it.isFile }

            val (itemCount, catCount) = when (type) {
                TYPE_STICKER_PACK -> {
                    val data = if (library == null) dir else LibraryPackage.data(dir)
                    val index = if (library == null) obj else LibraryPackage.index(data, id)
                    val (cats, items) = resolveStickersFromManifestAndDir(data, index)
                    items.size to cats.size
                }
                TYPE_ACTION_PANEL -> {
                    val actions = parseActionsArray(obj.optJSONArray("actions"))
                    actions.size to 1
                }
                else -> 0 to 0
            }

            InstalledAddon(
                id = id,
                type = type,
                name = name,
                version = version,
                author = author,
                description = desc,
                defaultPlacement = placement,
                directExecute = directExecute,
                dir = dir,
                iconFile = iconFile,
                itemCount = itemCount,
                categoryCount = catCount,
                runtime = runtime,
                library = library
            )
        }.onFailure { Timber.w(it, "MetroAddonManager: failed to parse addon dir ${dir.name}") }.getOrNull()
    }

    private fun safeChild(baseDir: File, relPath: String): File? {
        val clean = relPath.replace('\\', '/').trimStart('/')
        if (clean.isBlank() || clean.contains("..")) return null
        val target = File(baseDir, clean)
        val baseCanon = runCatching { baseDir.canonicalPath }.getOrNull() ?: return null
        val targetCanon = runCatching { target.canonicalPath }.getOrNull() ?: return null
        return if (targetCanon == baseCanon || targetCanon.startsWith(baseCanon + File.separator)) target else null
    }

    /**
     * Inspects a .mkaddon file without modifying installed data.
     */
    fun inspectAddonUri(ctx: Context, uri: Uri): Result<AddonPreview> = runCatching {
        var manifestJson: JSONObject? = null
        var iconRel = ""
        val imageEntries = LinkedHashMap<String, ByteArray>()
        var totalImageCount = 0
        val discoveredDirs = LinkedHashSet<String>()

        ctx.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zis ->
                var entries = 0
                var totalRead = 0L
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entries++
                    if (entries > MAX_ENTRIES) error("Too many files in .mkaddon archive")
                    val name = entry.name.replace('\\', '/').trimStart('/')
                    if (entry.isDirectory || name.contains("..") || name.startsWith("__MACOSX/")) {
                        zis.closeEntry()
                        continue
                    }
                    when {
                        name.equals(MANIFEST_FILE, ignoreCase = true) -> {
                            val bytes = readBounded(zis, 1024 * 1024)
                            totalRead += bytes.size
                            manifestJson = JSONObject(String(bytes, Charsets.UTF_8))
                            iconRel = manifestJson!!.optString("icon", "").trim().replace('\\', '/').trimStart('/')
                        }
                        isSupportedImageName(name) -> {
                            val isIcon = iconRel.isNotBlank() && name.equals(iconRel, ignoreCase = true)
                            if (!isIcon) {
                                totalImageCount++
                                val parent = name.substringBeforeLast('/', "")
                                if (parent.isNotBlank()) discoveredDirs.add(parent)
                            }
                            if (isIcon || imageEntries.size < 6) {
                                val bytes = readBounded(zis, 8 * 1024 * 1024)
                                totalRead += bytes.size
                                imageEntries[name] = bytes
                            } else {
                                skipBounded(zis, MAX_TOTAL_BYTES - totalRead)
                            }
                        }
                        else -> {
                            skipBounded(zis, MAX_TOTAL_BYTES - totalRead)
                        }
                    }
                    if (totalRead > MAX_TOTAL_BYTES) error("Archive exceeds maximum supported size")
                    zis.closeEntry()
                }
            }
        } ?: error(WpL10n.t(ctx, "无法读取该文件", "Could not open file"))

        val obj = manifestJson ?: error(
            WpL10n.t(
                ctx,
                "未找到 addon.json，不是有效的 .mkaddon 功能扩展包",
                "Missing addon.json: not a valid .mkaddon package"
            )
        )
        val format = obj.optInt("format_version", FORMAT_VERSION)
        if (LibraryPackage.isLibrary(obj)) LibraryPackage.validate(obj)
        else if (format == 3) AddonRuntime.compile(obj)
        if (format !in 1..3) {
            error(WpL10n.t(ctx, "不支持的 .mkaddon 格式版本：$format", "Unsupported .mkaddon format version: $format"))
        }
        val type = obj.optString("type", "").trim().lowercase(Locale.ROOT)
        if (type != TYPE_STICKER_PACK && type != TYPE_ACTION_PANEL) {
            error(
                WpL10n.t(
                    ctx,
                    "不支持的扩展类型 \"$type\"（.mkaddon 仅用于表情包面板与快捷工具拓展）",
                    "Unsupported add-on type \"$type\" (.mkaddon is strictly for sticker packs and action panels)"
                )
            )
        }

        val id = sanitizeId(obj.optString("id", ""))
        val name = obj.optString("name", id).ifBlank { id }
        val version = obj.optString("version", "1.0.0").ifBlank { "1.0.0" }
        val author = obj.optString("author", "").trim()
        val description = obj.optString("description", "").trim()
        val placement = PluginPlacement.fromWireId(obj.optString("default_placement", "toolbar"))

        val iconBitmap = if (iconRel.isNotBlank()) {
            imageEntries.entries.firstOrNull { it.key.equals(iconRel, ignoreCase = true) }?.value?.let {
                decodeSampledBytes(it, 128)
            }
        } else null

        val thumbs = mutableListOf<Bitmap>()
        val actionLabels = mutableListOf<String>()
        val itemCount: Int
        val catCount: Int

        if (type == TYPE_STICKER_PACK) {
            val declaredStickers = obj.optJSONArray("stickers")
            val declaredCats = obj.optJSONArray("categories")
            itemCount = if (declaredStickers != null && declaredStickers.length() > 0) {
                declaredStickers.length()
            } else {
                totalImageCount
            }
            catCount = when {
                declaredCats != null && declaredCats.length() > 0 -> declaredCats.length()
                discoveredDirs.isNotEmpty() -> discoveredDirs.size
                else -> 1
            }
            for ((path, bytes) in imageEntries) {
                if (iconRel.isNotBlank() && path.equals(iconRel, ignoreCase = true)) continue
                decodeSampledBytes(bytes, 160)?.let { thumbs.add(it) }
                if (thumbs.size >= 4) break
            }
        } else {
            val actions = parseActionsArray(obj.optJSONArray("actions"))
            if (actions.isEmpty()) {
                error(WpL10n.t(ctx, "快捷工具扩展包未包含任何可用动作", "Action panel add-on contains no actions"))
            }
            itemCount = actions.size
            catCount = 1
            actions.take(8).forEach { actionLabels.add(it.label) }
        }

        val existing = getInstalledAddon(ctx, id)
        AddonPreview(
            id = id,
            type = type,
            name = name,
            version = version,
            author = author,
            description = description,
            defaultPlacement = placement,
            itemCount = itemCount,
            categoryCount = catCount,
            iconBitmap = iconBitmap,
            previewThumbs = thumbs,
            actionLabels = actionLabels,
            library = LibraryPackage.isLibrary(obj),
            existingVersion = existing?.version
        )
    }

    /**
     * Unpacks and installs a .mkaddon archive atomically into filesDir/mkaddons/<id>/.
     */
    @Synchronized fun installAddonUri(ctx: Context, uri: Uri): Result<InstalledAddon> = runCatching {
        val preview = inspectAddonUri(ctx, uri).getOrThrow()
        val root = addonsRoot(ctx)
        val tmpDir = File(root, ".tmp_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            var entries = 0
            var totalBytes = 0L
            ctx.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(BufferedInputStream(raw)).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        entries++
                        if (entries > MAX_ENTRIES) error("Too many files in archive")
                        val name = entry.name.replace('\\', '/').trimStart('/')
                        if (entry.isDirectory || name.contains("..") || name.startsWith("__MACOSX/")) {
                            zis.closeEntry()
                            continue
                        }
                        val allowed = name.equals(MANIFEST_FILE, ignoreCase = true) ||
                            isSupportedImageName(name)
                        if (!allowed) {
                            zis.closeEntry()
                            continue
                        }
                        val outFile = safeChild(tmpDir, name) ?: error("Invalid archive entry path: $name")
                        outFile.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val r = zis.read(buf)
                                if (r <= 0) break
                                totalBytes += r
                                if (totalBytes > MAX_TOTAL_BYTES) error("Archive exceeds size limit")
                                bos.write(buf, 0, r)
                            }
                        }
                        zis.closeEntry()
                    }
                }
            } ?: error("Could not read archive stream")

            // Preserve existing usage.json when upgrading an existing sticker pack
            val targetDir = addonDir(ctx, preview.id)
            val incoming = JSONObject(File(tmpDir, MANIFEST_FILE).readText())
            require(sanitizeId(incoming.getString("id")) == preview.id && incoming.getString("type") == preview.type)
            val existing = getInstalledAddon(ctx, preview.id)
            val format = incoming.optInt("format_version", FORMAT_VERSION)
            require(format in 1..3)
            if (format == 3) {
                AddonRuntime.compile(incoming)
                require(entries == 1 && totalBytes <= 1024 * 1024 && tmpDir.listFiles()?.size == 1)
            }
            if (LibraryPackage.isLibrary(incoming)) {
                LibraryPackage.validate(incoming)
                require(preview.library && entries == 1 && totalBytes <= 1024 * 1024 && tmpDir.listFiles()?.size == 1)
                LibraryPackage.install(targetDir, tmpDir, existing)
                StickerLibrary.syncReceiver(ctx)
                MetroPluginManager.notifyAddonsChanged(ctx)
                return@runCatching checkNotNull(getInstalledAddon(ctx, preview.id))
            }
            require(!preview.library && existing?.library == null && !LibraryPackage.legacy(preview.id)) {
                "Install the new library package first, then restore the old file as data."
            }
            val existingUsage = File(targetDir, USAGE_FILE)
            if (existingUsage.isFile) {
                runCatching { existingUsage.copyTo(File(tmpDir, USAGE_FILE), overwrite = true) }
            }

            if (targetDir.exists()) {
                targetDir.deleteRecursively()
            }
            if (!tmpDir.renameTo(targetDir)) {
                tmpDir.copyRecursively(targetDir, overwrite = true)
                tmpDir.deleteRecursively()
            }

            val installed = parseInstalledAddonDir(targetDir)
                ?: error(WpL10n.t(ctx, "解包后未能解析扩展清单", "Failed to parse unpacked add-on manifest"))
            MetroPluginManager.notifyAddonsChanged(ctx)
            installed
        } catch (t: Throwable) {
            tmpDir.deleteRecursively()
            throw t
        }
    }

    /**
     * Creates a local sticker_pack .mkaddon directly from any SAF folder (including 1-level subfolders as categories).
     */
    fun createStickerAddonFromFolder(
        ctx: Context,
        treeUri: Uri,
        customName: String? = null
    ): Result<InstalledAddon> = runCatching {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootMeta = queryDocMeta(ctx, DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId))
        val folderName = customName?.trim().takeIf { !it.isNullOrBlank() }
            ?: rootMeta?.first?.trim().takeIf { !it.isNullOrBlank() }
            ?: WpL10n.t(ctx, "本地表情包", "Local Stickers")

        val baseId = sanitizeId("stickers_${folderName}_${System.currentTimeMillis() % 10000}")
        val targetDir = addonDir(ctx, baseId).apply { mkdirs() }

        try {
            val categories = mutableListOf<StickerCategoryDef>()
            val stickers = mutableListOf<StickerItemDef>()
            var count = 0

            fun copyDocImage(docUri: Uri, rawName: String, catId: String, subDirName: String) {
                if (count >= 400) return
                val ext = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext !in SUPPORTED_IMAGE_EXTS) return
                val safeFileName = "${count.toString().padStart(4, '0')}_${rawName.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]"), "_")}"
                val relPath = "images/$subDirName/$safeFileName"
                val dest = File(targetDir, relPath)
                dest.parentFile?.mkdirs()
                ctx.contentResolver.openInputStream(docUri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: return
                val label = rawName.substringBeforeLast('.')
                stickers.add(
                    StickerItemDef(
                        id = "st_$count",
                        fileRelPath = relPath,
                        categoryId = catId,
                        label = label,
                        tags = listOf(label)
                    )
                )
                count++
            }

            val children = listTreeChildren(ctx, treeUri, rootDocId)
            val rootImages = children.filter { !it.isDir && isSupportedImageName(it.name) }
            val subDirs = children.filter { it.isDir && !it.name.startsWith(".") }

            if (rootImages.isNotEmpty()) {
                val catId = "default"
                categories.add(StickerCategoryDef(catId, WpL10n.t(ctx, "默认", "Default")))
                rootImages.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { child ->
                    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.docId)
                    copyDocImage(uri, child.name, catId, "default")
                }
            }
            subDirs.sortedBy { it.name.lowercase(Locale.ROOT) }.forEachIndexed { idx, sub ->
                val subName = sub.name.trim().ifBlank { "group_$idx" }
                val subImages = listTreeChildren(ctx, treeUri, sub.docId)
                    .filter { !it.isDir && isSupportedImageName(it.name) }
                if (subImages.isNotEmpty()) {
                    val catId = sanitizeId("cat_${idx}_$subName")
                    categories.add(StickerCategoryDef(catId, subName))
                    subImages.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { child ->
                        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.docId)
                        copyDocImage(uri, child.name, catId, catId)
                    }
                }
            }

            if (stickers.isEmpty()) {
                error(WpL10n.t(ctx, "该文件夹中未找到 PNG / WebP / GIF / JPG 图片", "No PNG / WebP / GIF / JPG images found in folder"))
            }

            val manifest = buildStickerManifestJson(
                id = baseId,
                name = folderName,
                version = "1.0.0",
                author = "",
                description = WpL10n.t(ctx, "从本地文件夹导入的表情包扩展", "Sticker pack imported from local folder"),
                categories = categories,
                stickers = stickers
            )
            File(targetDir, MANIFEST_FILE).writeText(manifest.toString(2), Charsets.UTF_8)

            val installed = parseInstalledAddonDir(targetDir) ?: error("Manifest validation failed")
            MetroPluginManager.notifyAddonsChanged(ctx)
            installed
        } catch (t: Throwable) {
            targetDir.deleteRecursively()
            throw t
        }
    }

    private data class TreeChild(val docId: String, val name: String, val isDir: Boolean)

    private fun queryDocMeta(ctx: Context, docUri: Uri): Pair<String, Boolean>? = runCatching {
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        ctx.contentResolver.query(docUri, cols, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val name = c.getString(0).orEmpty()
                val isDir = c.getString(1) == DocumentsContract.Document.MIME_TYPE_DIR
                name to isDir
            } else null
        }
    }.getOrNull()

    private fun listTreeChildren(ctx: Context, treeUri: Uri, parentDocId: String): List<TreeChild> {
        val out = mutableListOf<TreeChild>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        runCatching {
            ctx.contentResolver.query(childrenUri, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1).orEmpty()
                    val isDir = c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR
                    out.add(TreeChild(id, name, isDir))
                }
            }
        }
        return out
    }

    /**
     * Appends selected images (single or multiple) into an existing sticker_pack addon.
     */
    fun addImagesToStickerAddon(
        ctx: Context,
        addonId: String,
        imageUris: List<Uri>,
        categoryName: String? = null
    ): Result<Int> = runCatching {
        val dir = addonDir(ctx, addonId)
        val manifestFile = File(dir, MANIFEST_FILE)
        if (!manifestFile.isFile) error("Add-on not found")
        val obj = JSONObject(manifestFile.readText(Charsets.UTF_8))
        if (obj.optString("type") != TYPE_STICKER_PACK) error("Not a sticker pack")

        val (existingCats, existingItems) = resolveStickersFromManifestAndDir(dir, obj)
        val cats = existingCats.toMutableList()
        val items = existingItems.toMutableList()

        val targetCat = if (!categoryName.isNullOrBlank()) {
            cats.firstOrNull { it.name == categoryName } ?: StickerCategoryDef(
                sanitizeId("cat_${cats.size}_$categoryName"),
                categoryName
            ).also { cats.add(it) }
        } else {
            cats.firstOrNull() ?: StickerCategoryDef("default", WpL10n.t(ctx, "默认", "Default")).also { cats.add(it) }
        }

        var added = 0
        for (uri in imageUris) {
            val rawName = queryDisplayName(ctx, uri) ?: "img_${System.currentTimeMillis()}_$added.png"
            val ext = rawName.substringAfterLast('.', "png").lowercase(Locale.ROOT)
                .let { if (it in SUPPORTED_IMAGE_EXTS) it else "png" }
            val stem = rawName.substringBeforeLast('.').ifBlank { "sticker_$added" }
            val fileName = "${System.currentTimeMillis()}_${added}_${stem.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]"), "_").take(32)}.$ext"
            val relPath = "images/${targetCat.id}/$fileName"
            val dest = File(dir, relPath)
            dest.parentFile?.mkdirs()
            val copied = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                    true
                } ?: false
            }.getOrDefault(false)
            if (copied) {
                items.add(
                    StickerItemDef(
                        id = "st_${System.currentTimeMillis()}_$added",
                        fileRelPath = relPath,
                        categoryId = targetCat.id,
                        label = stem,
                        tags = listOf(stem)
                    )
                )
                added++
            }
        }

        if (added > 0) {
            val updated = buildStickerManifestJson(
                id = obj.optString("id", addonId),
                name = obj.optString("name", addonId),
                version = obj.optString("version", "1.0.0"),
                author = obj.optString("author", ""),
                description = obj.optString("description", ""),
                categories = cats,
                stickers = items,
                iconRel = obj.optString("icon", ""),
                defaultPlacement = obj.optString("default_placement", "toolbar")
            )
            manifestFile.writeText(updated.toString(2), Charsets.UTF_8)
            MetroPluginManager.notifyAddonsChanged(ctx)
        }
        added
    }

    /**
     * Removes a single sticker from an installed sticker_pack addon.
     */
    @Synchronized fun removeStickerFromAddon(ctx: Context, addonId: String, stickerId: String): Boolean {
        val packageDir = addonDir(ctx, addonId)
        val library = LibraryPackage.program(packageDir)
        val dir = if (library == null) packageDir else LibraryPackage.data(packageDir)
        val manifestFile = File(dir, MANIFEST_FILE)
        if (!manifestFile.isFile) return false
        return runCatching {
            val obj = JSONObject(manifestFile.readText(Charsets.UTF_8))
            val (cats, items) = resolveStickersFromManifestAndDir(dir, obj)
            val target = items.firstOrNull { it.id == stickerId } ?: return false
            if (library != null) {
                val rows = obj.getJSONArray("stickers")
                rows.remove((0 until rows.length()).first { rows.getJSONObject(it).getString("id") == stickerId })
                StickerLibrary.write(manifestFile, obj)
                safeChild(dir, target.fileRelPath)?.delete()
                val usage = readUsageMap(dir)
                if (stickerId in usage) StickerLibrary.write(File(dir, USAGE_FILE), JSONObject(usage - stickerId))
                val recent = StickerLibrary.recent(ctx, addonId) - stickerId
                StickerLibrary.prefs(ctx, addonId).edit().putString("ids", recent.joinToString(",")).apply()
                MetroPluginManager.notifyAddonsChanged(ctx)
                return true
            }
            safeChild(dir, target.fileRelPath)?.delete()
            val remaining = items.filterNot { it.id == stickerId }
            val updated = buildStickerManifestJson(
                id = obj.optString("id", addonId),
                name = obj.optString("name", addonId),
                version = obj.optString("version", "1.0.0"),
                author = obj.optString("author", ""),
                description = obj.optString("description", ""),
                categories = cats,
                stickers = remaining,
                iconRel = obj.optString("icon", ""),
                defaultPlacement = obj.optString("default_placement", "toolbar")
            )
            manifestFile.writeText(updated.toString(2), Charsets.UTF_8)
            MetroPluginManager.notifyAddonsChanged(ctx)
            true
        }.getOrDefault(false)
    }

    /**
     * Exports an installed .mkaddon back into a shareable .mkaddon ZIP archive (excluding local usage.json).
     */
    @Synchronized fun exportAddonToUri(ctx: Context, addonId: String, destUri: Uri): Result<Unit> = runCatching {
        val dir = addonDir(ctx, addonId)
        if (!dir.isDirectory) error("Add-on directory not found")
        val library = LibraryPackage.program(dir)
        require(library != null || !LibraryPackage.legacy(addonId)) { "Install the updated library package before exporting" }
        val baseCanon = dir.canonicalPath + File.separator
        ctx.contentResolver.openOutputStream(destUri)?.use { raw ->
            ZipOutputStream(BufferedOutputStream(raw)).use { zos ->
                dir.walkTopDown().forEach { file ->
                    if (!file.isFile) return@forEach
                    if (file.name.equals(USAGE_FILE, ignoreCase = true)) return@forEach
                    val rel = file.canonicalPath.removePrefix(baseCanon).replace('\\', '/')
                    if (library != null && rel != MANIFEST_FILE) return@forEach
                    zos.putNextEntry(ZipEntry(rel))
                    FileInputStream(file).use { fis -> fis.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        } ?: error("Could not open destination output stream")
    }

    @Synchronized fun deleteAddon(ctx: Context, addonId: String): Boolean {
        val dir = addonDir(ctx, addonId)
        val ok = if (dir.exists()) dir.deleteRecursively() else false
        if (ok) StickerLibrary.syncReceiver(ctx)
        MetroPluginManager.removeUserConfig(addonId, ctx)
        MetroPluginManager.notifyAddonsChanged(ctx)
        return ok
    }

    // === Runtime Sticker Panel Queries ===

    fun loadStickerCategories(ctx: Context, addonId: String): List<StickerCategoryDef> {
        val packageDir = addonDir(ctx, addonId)
        val library = LibraryPackage.program(packageDir)
        val dir = if (library == null) packageDir else LibraryPackage.data(packageDir)
        val manifestFile = File(dir, MANIFEST_FILE)
        if (!manifestFile.isFile) return emptyList()
        val obj = runCatching { JSONObject(manifestFile.readText(Charsets.UTF_8)) }.getOrNull() ?: return emptyList()
        val (cats, _) = resolveStickersFromManifestAndDir(dir, obj)
        val out = mutableListOf<StickerCategoryDef>()
        if (library != null) {
            val tabs = library.library.getJSONArray("tabs")
            for (i in 0 until tabs.length()) when (tabs.getString(i)) {
                "all" -> out.add(StickerCategoryDef(CATEGORY_ALL, WpL10n.t(ctx, "全部", "All")))
                "recent" -> out.add(StickerCategoryDef(StickerLibrary.RECENT, WpL10n.t(ctx, "最近", "Recent")))
                "frequent" -> out.add(StickerCategoryDef(CATEGORY_FREQUENT, WpL10n.t(ctx, "常用", "Frequent")))
                "groups" -> out.addAll(cats.filterNot { it.id == StickerLibrary.UNGROUPED })
                "animated" -> out.add(StickerCategoryDef(StickerLibrary.ANIM, WpL10n.t(ctx, "动图", "Animated")))
                "still" -> out.add(StickerCategoryDef(StickerLibrary.STILL, WpL10n.t(ctx, "静图", "Still")))
                "unsorted" -> out.add(StickerCategoryDef(StickerLibrary.UNGROUPED, WpL10n.t(ctx, "未分类", "Unsorted")))
            }
            if (library.runtime?.reorder == false) return out
            val order = obj.optJSONArray("tab_order") ?: return out
            val rank = (0 until order.length()).associateBy { order.optString(it) }
            return out.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
        }
        if (readUsageMap(dir).isNotEmpty()) {
            out.add(StickerCategoryDef(CATEGORY_FREQUENT, WpL10n.t(ctx, "常用", "Recent")))
        }
        if (cats.size > 1) {
            out.add(StickerCategoryDef(CATEGORY_ALL, WpL10n.t(ctx, "全部", "All")))
        }
        out.addAll(cats)
        return out
    }

    @Synchronized fun loadStickersForCategory(
        ctx: Context,
        addonId: String,
        categoryId: String
    ): List<Pair<StickerItemDef, File>> {
        val packageDir = addonDir(ctx, addonId)
        val library = LibraryPackage.program(packageDir)
        val dir = if (library == null) packageDir else LibraryPackage.data(packageDir)
        val manifestFile = File(dir, MANIFEST_FILE)
        if (!manifestFile.isFile) return emptyList()
        val obj = runCatching { JSONObject(manifestFile.readText(Charsets.UTF_8)) }.getOrNull() ?: return emptyList()
        val (_, allItems) = resolveStickersFromManifestAndDir(dir, obj)
        val resolved = allItems.mapNotNull { item ->
            val f = safeChild(dir, item.fileRelPath)?.takeIf { it.isFile } ?: return@mapNotNull null
            item to f
        }
        if (library != null) {
            val ordered = if (library.library.optString("all_order") == "newest") resolved.asReversed() else resolved
            when (categoryId) {
                CATEGORY_ALL -> return ordered
                StickerLibrary.ANIM -> return ordered.filter { it.first.animated }
                StickerLibrary.STILL -> return ordered.filterNot { it.first.animated }
                StickerLibrary.RECENT -> {
                    val lookup = resolved.associateBy { it.first.id }
                    return StickerLibrary.recent(ctx, addonId).mapNotNull(lookup::get)
                }

                CATEGORY_FREQUENT -> {
                    val usage = readUsageMap(dir)
                    val recent = StickerLibrary.recent(ctx, addonId)
                    val rank = library.runtime?.ranking
                        ?: AddonRuntime.Ranking()
                    fun count(item: StickerItemDef) = item.sourceCount.toLong() + (usage[item.id] ?: 0)
                    return rank.apply(resolved, recent, { it.first.id }, { count(it.first) })
                }
                else -> return ordered.filter { it.first.categoryId == categoryId || categoryId in it.first.alsoIn }
            }
        }
        return when (categoryId) {
            CATEGORY_FREQUENT -> {
                val usage = readUsageMap(dir)
                resolved.filter { (usage[it.first.id] ?: 0) > 0 }
                    .sortedByDescending { usage[it.first.id] ?: 0 }
            }
            CATEGORY_ALL -> resolved
            else -> resolved.filter { it.first.categoryId == categoryId || categoryId in it.first.alsoIn }
        }
    }

    @Synchronized fun recordStickerUsage(ctx: Context, addonId: String, stickerId: String) {
        val packageDir = addonDir(ctx, addonId)
        val library = LibraryPackage.program(packageDir)
        val dir = if (library == null) packageDir else LibraryPackage.data(packageDir)
        if (!dir.isDirectory) return
        runCatching {
            val map = readUsageMap(dir).toMutableMap()
            map[stickerId] = (map[stickerId] ?: 0) + 1
            val json = JSONObject()
            map.forEach { (k, v) -> json.put(k, v) }
            StickerLibrary.write(File(dir, USAGE_FILE), json)
            if (library != null) StickerLibrary.record(ctx, addonId, stickerId, library.library.optInt("recent_limit", 48))
        }.onFailure { Timber.w(it, "Could not persist sticker usage") }
    }

    // === Runtime Action Panel Queries & Execution ===

    fun loadActions(ctx: Context, addonId: String): List<ActionItemDef> {
        val dir = addonDir(ctx, addonId)
        val manifestFile = File(dir, MANIFEST_FILE)
        if (!manifestFile.isFile) return emptyList()
        return runCatching {
            val obj = JSONObject(manifestFile.readText(Charsets.UTF_8))
            parseActionsArray(obj.optJSONArray("actions"))
        }.getOrDefault(emptyList())
    }

    fun executeAction(ctx: Context, service: FcitxInputMethodService, action: ActionItemDef): Boolean {
        val ic = service.currentInputConnection
        val selected by lazy { ic?.getSelectedText(0)?.toString().orEmpty() }
        val clipboard by lazy { readClipboardText(ctx) }

        return when (action.kind.lowercase(Locale.ROOT)) {
            "template" -> {
                val rendered = expandTemplate(action.template,
                    if ("{{selection}}" in action.template) selected else "",
                    if ("{{clipboard}}" in action.template) clipboard else "")
                if (rendered.isNotEmpty()) {
                    service.commitText(rendered)
                    true
                } else false
            }
            "transform" -> {
                val source = selected.ifEmpty { clipboard }
                if (source.isEmpty()) {
                    Toast.makeText(
                        ctx,
                        WpL10n.t(ctx, "请先选中文字或复制内容", "Select text or copy content first"),
                        Toast.LENGTH_SHORT
                    ).show()
                    return false
                }
                val transformed = applyTransform(source, action)
                service.commitText(transformed)
                true
            }
            "open_url" -> {
                val targetUrl = expandTemplate(
                    action.url,
                    URLEncoder.encode(selected, "UTF-8"),
                    URLEncoder.encode(clipboard, "UTF-8")
                )
                if (targetUrl.isBlank()) return false
                runCatching {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                    true
                }.getOrDefault(false)
            }
            else -> false
        }
    }

    private fun expandTemplate(raw: String, selection: String, clipboard: String): String {
        val now = Date()
        var out = raw
            .replace("{{selection}}", selection)
            .replace("{{clipboard}}", clipboard)
            .replace("{{timestamp}}", (now.time / 1000L).toString())
            .replace("{{timestamp_ms}}", now.time.toString())
            .replace("{{uuid}}", UUID.randomUUID().toString())
            .replace("{{date}}", SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now))
            .replace("{{time}}", SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now))

        out = Regex("\\{\\{date:([^}]+)\\}\\}").replace(out) { m ->
            runCatching { SimpleDateFormat(m.groupValues[1], Locale.getDefault()).format(now) }.getOrDefault(m.value)
        }
        out = Regex("\\{\\{time:([^}]+)\\}\\}").replace(out) { m ->
            runCatching { SimpleDateFormat(m.groupValues[1], Locale.getDefault()).format(now) }.getOrDefault(m.value)
        }
        out = Regex("\\{\\{random:(\\d+)-(\\d+)\\}\\}").replace(out) { m ->
            val lo = m.groupValues[1].toIntOrNull() ?: 0
            val hi = m.groupValues[2].toIntOrNull() ?: 100
            if (hi >= lo) Random.nextLong(lo.toLong(), hi.toLong() + 1).toString() else lo.toString()
        }
        return out
    }

    private fun applyTransform(source: String, action: ActionItemDef): String = when (action.mode.lowercase(Locale.ROOT)) {
        "upper" -> source.uppercase(Locale.getDefault())
        "lower" -> source.lowercase(Locale.getDefault())
        "title" -> source.split(Regex("\\s+")).joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
        "trim" -> source.lines().joinToString("\n") { it.trim() }.trim()
        "strip_spaces" -> source.replace(Regex("[ \\t]+"), "")
        "reverse" -> source.reversed()
        "full_to_half" -> buildString(source.length) {
            for (ch in source) {
                when {
                    ch == '\u3000' -> append(' ')
                    ch in '\uFF01'..'\uFF5E' -> append((ch.code - 0xFEE0).toChar())
                    else -> append(ch)
                }
            }
        }
        "half_to_full" -> buildString(source.length) {
            for (ch in source) {
                when {
                    ch == ' ' -> append('\u3000')
                    ch in '!'..'~' -> append((ch.code + 0xFEE0).toChar())
                    else -> append(ch)
                }
            }
        }
        "wrap" -> "${action.prefix}$source${action.suffix}"
        "regex_replace" -> runCatching {
            Regex(action.pattern).replace(source, action.replacement)
        }.getOrDefault(source)
        else -> source
    }

    private fun readClipboardText(ctx: Context): String {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        val clip: ClipData = cm.primaryClip ?: return ""
        if (clip.itemCount <= 0) return ""
        return clip.getItemAt(0).coerceToText(ctx)?.toString().orEmpty()
    }

    // === Internal Helpers ===

    private fun resolveStickersFromManifestAndDir(
        dir: File,
        obj: JSONObject
    ): Pair<List<StickerCategoryDef>, List<StickerItemDef>> {
        val iconRel = obj.optString("icon", "").trim().replace('\\', '/').trimStart('/')
        val cats = mutableListOf<StickerCategoryDef>()
        val catArr = obj.optJSONArray("categories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val c = catArr.optJSONObject(i) ?: continue
                val cid = c.optString("id", "").trim()
                val cname = c.optString("name", cid).ifBlank { cid }
                if (cid.isNotBlank()) cats.add(StickerCategoryDef(cid, cname))
            }
        }

        val items = mutableListOf<StickerItemDef>()
        val stArr = obj.optJSONArray("stickers")
        if (stArr != null && stArr.length() > 0) {
            for (i in 0 until stArr.length()) {
                val s = stArr.optJSONObject(i) ?: continue
                val fileRel = s.optString("file", "").trim().replace('\\', '/').trimStart('/')
                if (fileRel.isBlank()) continue
                val sid = s.optString("id", "st_$i").ifBlank { "st_$i" }
                val cid = s.optString("category", cats.firstOrNull()?.id ?: "default").ifBlank { "default" }
                val label = s.optString("label", fileRel.substringAfterLast('/').substringBeforeLast('.'))
                val tags = mutableListOf<String>()
                s.optJSONArray("tags")?.let { ta ->
                    for (j in 0 until ta.length()) {
                        ta.optString(j).takeIf { it.isNotBlank() }?.let { tags.add(it) }
                    }
                }
                val more = s.optJSONArray("also_in")
                items.add(StickerItemDef(sid, fileRel, cid, label, tags,
                    more?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty(),
                    s.optBoolean("animated", fileRel.endsWith(".gif", true)),
                    s.optInt("source_count", 0).coerceAtLeast(0)))
            }
            if (cats.isEmpty()) {
                val distinctIds = items.map { it.categoryId }.distinct()
                distinctIds.forEach { cid ->
                    cats.add(StickerCategoryDef(cid, if (cid == "default") "默认" else cid))
                }
            }
            return cats to items
        }

        // Auto-discover image files inside dir if manifest didn't enumerate stickers explicitly
        val baseCanon = dir.canonicalPath + File.separator
        val discoveredFiles = dir.walkTopDown()
            .filter { it.isFile && isSupportedImageName(it.name) }
            .sortedBy { it.canonicalPath.lowercase(Locale.ROOT) }
            .toList()
        val catMap = LinkedHashMap<String, StickerCategoryDef>()
        cats.forEach { catMap[it.id] = it }

        discoveredFiles.forEachIndexed { idx, file ->
            val rel = file.canonicalPath.removePrefix(baseCanon).replace('\\', '/')
            if (iconRel.isNotBlank() && rel.equals(iconRel, ignoreCase = true)) return@forEachIndexed
            val parts = rel.split('/')
            val rawGroup = if (parts.size >= 2) parts[parts.size - 2] else "default"
            val cid = if (rawGroup.equals("images", ignoreCase = true)) "default" else sanitizeId(rawGroup)
            if (!catMap.containsKey(cid)) {
                catMap[cid] = StickerCategoryDef(cid, if (cid == "default") "默认" else rawGroup)
            }
            items.add(
                StickerItemDef(
                    id = "auto_$idx",
                    fileRelPath = rel,
                    categoryId = cid,
                    label = file.nameWithoutExtension
                )
            )
        }
        return catMap.values.toList() to items
    }

    private fun parseActionsArray(arr: JSONArray?): List<ActionItemDef> {
        if (arr == null) return emptyList()
        val out = mutableListOf<ActionItemDef>()
        for (i in 0 until arr.length()) {
            val a = arr.optJSONObject(i) ?: continue
            val kind = a.optString("kind", "").trim().lowercase(Locale.ROOT)
            if (kind !in setOf("template", "transform", "open_url")) continue
            val label = a.optString("label", "").trim()
            if (label.isBlank()) continue
            out.add(
                ActionItemDef(
                    id = a.optString("id", "act_$i").ifBlank { "act_$i" },
                    label = label,
                    subtitle = a.optString("subtitle", "").trim(),
                    kind = kind,
                    template = a.optString("template", ""),
                    mode = a.optString("mode", ""),
                    prefix = a.optString("prefix", ""),
                    suffix = a.optString("suffix", ""),
                    pattern = a.optString("pattern", ""),
                    replacement = a.optString("replacement", ""),
                    url = a.optString("url", "")
                )
            )
        }
        return out
    }

    private fun buildStickerManifestJson(
        id: String,
        name: String,
        version: String,
        author: String,
        description: String,
        categories: List<StickerCategoryDef>,
        stickers: List<StickerItemDef>,
        iconRel: String = "",
        defaultPlacement: String = "toolbar"
    ): JSONObject = JSONObject().apply {
        put("format_version", FORMAT_VERSION)
        put("id", id)
        put("type", TYPE_STICKER_PACK)
        put("name", name)
        put("version", version)
        if (author.isNotBlank()) put("author", author)
        if (description.isNotBlank()) put("description", description)
        put("default_placement", defaultPlacement)
        if (iconRel.isNotBlank()) put("icon", iconRel)
        put("categories", JSONArray().apply {
            categories.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                })
            }
        })
        put("stickers", JSONArray().apply {
            stickers.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("file", s.fileRelPath)
                    put("category", s.categoryId)
                    put("label", s.label)
                    if (s.alsoIn.isNotEmpty() || s.animated || s.sourceCount > 0) {
                        put("also_in", JSONArray(s.alsoIn))
                        put("animated", s.animated)
                        put("source_count", s.sourceCount)
                    }
                    if (s.tags.isNotEmpty()) {
                        put("tags", JSONArray(s.tags))
                    }
                })
            }
        })
    }

    private fun readUsageMap(dir: File): Map<String, Int> {
        val f = File(dir, USAGE_FILE)
        if (!f.isFile) return emptyMap()
        return runCatching {
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            val out = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = obj.optInt(k, 0)
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun isSupportedImageName(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in SUPPORTED_IMAGE_EXTS
    }

    private fun readBounded(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val r = zis.read(buf)
            if (r <= 0) break
            total += r
            if (total > maxBytes) error("File entry too large")
            baos.write(buf, 0, r)
        }
        return baos.toByteArray()
    }

    private fun skipBounded(zis: ZipInputStream, maxBytes: Long) {
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val r = zis.read(buf)
            if (r <= 0) break
            total += r
            if (total > maxBytes) error("Archive exceeds size limit")
        }
    }

    private fun decodeSampledBytes(bytes: ByteArray, targetMaxPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / (sample * 2) >= targetMaxPx && sample < 32) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
        })
    }.getOrNull()

    private fun queryDisplayName(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
