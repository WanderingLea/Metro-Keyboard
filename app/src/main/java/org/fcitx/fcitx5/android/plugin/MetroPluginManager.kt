/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Discovery, preference persistence, icon resolution, and runtime action dispatching
 * for Metro Keyboard Open Plugins (MKP v1).
 */
package org.fcitx.fcitx5.android.plugin

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.input.wm.InputWindowManager
import org.fcitx.fcitx5.android.input.wp.WpAddonDetailActivity
import org.fcitx.fcitx5.android.input.wp.WpL10n
import org.fcitx.fcitx5.android.input.wp.WpPluginActionWindow
import org.fcitx.fcitx5.android.input.wp.WpPluginStickerWindow
import org.fcitx.fcitx5.android.utils.appContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import timber.log.Timber
import java.io.File

object MetroPluginManager {

    const val PROTOCOL_VERSION = 1
    const val ACTION_MANIFEST = "org.metrokeyboard.plugin.MANIFEST"
    const val ACTION_PROVIDER = "org.metrokeyboard.plugin.PROVIDER"
    const val ACTION_SERVICE = "org.metrokeyboard.plugin.SERVICE"
    const val META_MANIFEST_XML = "org.metrokeyboard.plugin.manifest"

    // Standard MKP v1 ContentProvider contract methods
    const val METHOD_RECORD_USAGE = "record_usage"
    const val METHOD_FALLBACK_SEND = "fallback_send"
    const val METHOD_TRANSFORM_TEXT = "transform_text"
    const val METHOD_PING = "ping"

    private const val PREFS_NAME = "wp_metro_plugins"
    private const val KEY_ADDON_REV = "__addon_revision__"

    @Volatile
    private var cachedPlugins: List<MetroPluginDescriptor> = emptyList()

    @Volatile
    private var cachedRevision: Long = -1L

    private fun prefs(ctx: Context = appContext) =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun notifyAddonsChanged(ctx: Context = appContext) {
        val next = prefs(ctx).getLong(KEY_ADDON_REV, 0L) + 1L
        prefs(ctx).edit().putLong(KEY_ADDON_REV, next).apply()
        cachedRevision = -1L
    }

    fun removeUserConfig(pluginId: String, ctx: Context = appContext) {
        prefs(ctx).edit().remove(pluginId).apply()
    }

    data class PluginUserConfig(
        val enabled: Boolean = true,
        val placement: PluginPlacement = PluginPlacement.MORE_MENU,
        val allowInputKeywords: Boolean = false,
        val useOfficialIcon: Boolean = true
    )

    fun getUserConfig(plugin: MetroPluginDescriptor, ctx: Context = appContext): PluginUserConfig {
        val raw = prefs(ctx).getString(plugin.id, null)
            ?: return PluginUserConfig(
                enabled = true,
                placement = plugin.defaultPlacement,
                allowInputKeywords = false,
                useOfficialIcon = true
            )
        return runCatching {
            val obj = JSONObject(raw)
            PluginUserConfig(
                enabled = obj.optBoolean("enabled", true),
                placement = PluginPlacement.fromWireId(obj.optString("placement", plugin.defaultPlacement.wireId)),
                allowInputKeywords = obj.optBoolean("allowInputKeywords", false),
                useOfficialIcon = obj.optBoolean("useOfficialIcon", true)
            )
        }.getOrDefault(PluginUserConfig(placement = plugin.defaultPlacement))
    }

    fun saveUserConfig(plugin: MetroPluginDescriptor, config: PluginUserConfig, ctx: Context = appContext) {
        val obj = JSONObject().apply {
            put("enabled", config.enabled)
            put("placement", config.placement.wireId)
            put("allowInputKeywords", config.allowInputKeywords)
            put("useOfficialIcon", config.useOfficialIcon)
        }
        prefs(ctx).edit().putString(plugin.id, obj.toString()).apply()
    }

    fun getPlugins(forceRefresh: Boolean = false, ctx: Context = appContext): List<MetroPluginDescriptor> {
        val rev = prefs(ctx).getLong(KEY_ADDON_REV, 0L)
        if (forceRefresh || cachedRevision != rev) {
            cachedPlugins = discoverPlugins(ctx)
            cachedRevision = rev
        }
        return cachedPlugins
    }

    fun getEnabledPlugins(placement: PluginPlacement? = null, ctx: Context = appContext): List<MetroPluginDescriptor> {
        return getPlugins(forceRefresh = false, ctx = ctx).filter { plugin ->
            val cfg = getUserConfig(plugin, ctx)
            cfg.enabled && (placement == null || cfg.placement == placement)
        }
    }

    /**
     * Scans installed packages declaring MKP v1 manifests via Activity, ContentProvider, or Service intents.
     * Strictly read-only discovery: does not wake up or start any plugin process during scan.
     */
    @SuppressLint("QueryPermissionsNeeded")
    fun discoverPlugins(ctx: Context = appContext): List<MetroPluginDescriptor> {
        val pm = ctx.packageManager
        val discovered = LinkedHashMap<String, MetroPluginDescriptor>()

        // 0. Load installed .mkaddon functional packages first
        for (addon in MetroAddonManager.listInstalledAddons(ctx)) {
            val cap = when (addon.type) {
                MetroAddonManager.TYPE_STICKER_PACK -> MetroPluginCapability.STICKER_PANEL
                MetroAddonManager.TYPE_ACTION_PANEL -> MetroPluginCapability.ACTION_PANEL
                else -> continue
            }
            val officialIcon = when (addon.type) {
                MetroAddonManager.TYPE_STICKER_PACK -> R.drawable.ic_wp_sticker_24
                MetroAddonManager.TYPE_ACTION_PANEL -> R.drawable.ic_wp_tool_24
                else -> R.drawable.ic_wp_plugin_24
            }
            discovered["mkaddon:${addon.id}"] = MetroPluginDescriptor(
                id = addon.id,
                packageName = "mkaddon",
                name = addon.name,
                versionName = addon.version,
                description = addon.description,
                apiVersion = PROTOCOL_VERSION,
                capabilities = setOf(cap),
                providerAuthority = null,
                settingsAction = null,
                settingsActivity = null,
                actionIntent = null,
                defaultPlacement = addon.defaultPlacement,
                pluginIconResId = 0,
                officialIconRes = officialIcon,
                isOfficialCurated = false,
                source = PluginSource.MKADDON,
                author = addon.author,
                addonType = addon.type,
                manualShare = addon.library?.optString("hold") == "share" || addon.runtime?.preview?.tap == "share",
                isLibrary = addon.library != null,
                runtime = addon.runtime,
                shareOnTap = addon.library?.optString("tap") == "share",
                pasteFallback = addon.library?.optString("fallback") == "paste",
                customIconPath = addon.iconFile?.absolutePath,
                directExecute = addon.directExecute,
                itemCount = addon.itemCount
            )
        }

        fun parsePackage(pkgName: String, metaData: Bundle?, fallbackAuthority: String?) {
            if (pkgName.isBlank() || pkgName == ctx.packageName) return
            if (discovered.containsKey(pkgName)) return
            val descriptor = parseDescriptor(pm, pkgName, metaData, fallbackAuthority) ?: return
            discovered[pkgName] = descriptor
        }

        // 1. Scan ContentProviders advertising ACTION_PROVIDER (recommended for EmoteLib / sticker libs)
        runCatching {
            val providers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentContentProviders(
                    Intent(ACTION_PROVIDER),
                    PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentContentProviders(Intent(ACTION_PROVIDER), PackageManager.GET_META_DATA)
            }
            for (ri in providers) {
                val pi = ri.providerInfo ?: continue
                parsePackage(pi.packageName, pi.metaData, pi.authority?.substringBefore(';'))
            }
        }.onFailure { Timber.w(it, "MetroPluginManager: provider scan failed") }

        // 2. Scan Activities advertising ACTION_MANIFEST
        runCatching {
            val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    Intent(ACTION_MANIFEST),
                    PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(Intent(ACTION_MANIFEST), PackageManager.GET_META_DATA)
            }
            for (ri in activities) {
                val ai = ri.activityInfo ?: continue
                parsePackage(ai.packageName, ai.metaData, null)
            }
        }.onFailure { Timber.w(it, "MetroPluginManager: activity scan failed") }

        // 3. Scan Services advertising ACTION_SERVICE
        runCatching {
            val services = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentServices(
                    Intent(ACTION_SERVICE),
                    PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentServices(Intent(ACTION_SERVICE), PackageManager.GET_META_DATA)
            }
            for (ri in services) {
                val si = ri.serviceInfo ?: continue
                parsePackage(si.packageName, si.metaData, null)
            }
        }.onFailure { Timber.w(it, "MetroPluginManager: service scan failed") }

        val list = discovered.values.sortedWith(
            compareByDescending<MetroPluginDescriptor> { it.isMkAddon }
                .thenByDescending { it.isOfficialCurated }
                .thenBy { it.name.lowercase() }
        )
        cachedPlugins = list
        return list
    }

    @SuppressLint("DiscouragedApi")
    private fun parseDescriptor(
        pm: PackageManager,
        pkgName: String,
        componentMeta: Bundle?,
        fallbackAuthority: String?
    ): MetroPluginDescriptor? {
        return runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkgName, PackageManager.GET_META_DATA)
            }
            val appInfo = pkgInfo.applicationInfo
            val res = pm.getResourcesForApplication(pkgName)
            val appLabel = appInfo?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkgName

            val xmlResId = componentMeta?.getInt(META_MANIFEST_XML, 0)?.takeIf { it != 0 }
                ?: appInfo?.metaData?.getInt(META_MANIFEST_XML, 0)?.takeIf { it != 0 }
                ?: res.getIdentifier("metro_plugin", "xml", pkgName)

            var id = pkgName
            var name = appLabel
            var description = ""
            var apiVersion = PROTOCOL_VERSION
            var capabilitiesRaw = ""
            var providerAuthority = fallbackAuthority
            var settingsAction: String? = null
            var settingsActivity: String? = null
            var actionIntent: String? = null
            var defaultPlacementRaw: String? = null
            var iconResName: String? = null

            fun resolveStringRef(raw: String?): String {
                if (raw.isNullOrBlank()) return ""
                if (raw.startsWith("@string/")) {
                    val key = raw.substring(8)
                    val rid = res.getIdentifier(key, "string", pkgName)
                    if (rid != 0) return res.getString(rid)
                }
                return raw
            }

            if (xmlResId != 0) {
                val parser = res.getXml(xmlResId)
                try {
                    var eventType = parser.eventType
                    var text: String? = null
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        when (eventType) {
                            XmlPullParser.TEXT -> text = parser.text?.trim()
                            XmlPullParser.END_TAG -> when (parser.name) {
                                "id" -> if (!text.isNullOrBlank()) id = text
                                "apiVersion" -> apiVersion = text?.toIntOrNull() ?: PROTOCOL_VERSION
                                "name" -> resolveStringRef(text).takeIf { it.isNotBlank() }?.let { name = it }
                                "description" -> description = resolveStringRef(text)
                                "capabilities" -> capabilitiesRaw = text.orEmpty()
                                "providerAuthority" -> if (!text.isNullOrBlank()) providerAuthority = text
                                "settingsAction" -> if (!text.isNullOrBlank()) settingsAction = text
                                "settingsActivity" -> if (!text.isNullOrBlank()) settingsActivity = text
                                "actionIntent" -> if (!text.isNullOrBlank()) actionIntent = text
                                "defaultPlacement" -> defaultPlacementRaw = text
                                "icon" -> if (!text.isNullOrBlank()) iconResName = text
                            }
                        }
                        eventType = parser.next()
                    }
                } finally {
                    parser.close()
                }
            } else {
                // Allow minimal manifest-only meta-data registration without an XML file
                val meta = componentMeta ?: appInfo?.metaData
                meta?.getString("org.metrokeyboard.plugin.id")?.takeIf { it.isNotBlank() }?.let { id = it }
                meta?.getString("org.metrokeyboard.plugin.name")?.takeIf { it.isNotBlank() }?.let { name = it }
                meta?.getString("org.metrokeyboard.plugin.description")?.let { description = it }
                meta?.getString("org.metrokeyboard.plugin.capabilities")?.let { capabilitiesRaw = it }
                meta?.getString("org.metrokeyboard.plugin.authority")?.takeIf { it.isNotBlank() }?.let { providerAuthority = it }
                meta?.getString("org.metrokeyboard.plugin.settings_action")?.let { settingsAction = it }
                meta?.getString("org.metrokeyboard.plugin.settings_activity")?.let { settingsActivity = it }
                meta?.getString("org.metrokeyboard.plugin.default_placement")?.let { defaultPlacementRaw = it }
            }

            if (apiVersion != PROTOCOL_VERSION) {
                Timber.w("MetroPluginManager: skipping $pkgName (apiVersion=$apiVersion != $PROTOCOL_VERSION)")
                return null
            }

            val caps = MetroPluginCapability.parseCsv(capabilitiesRaw).ifEmpty {
                if (!providerAuthority.isNullOrBlank()) setOf(MetroPluginCapability.STICKER_PANEL)
                else setOf(MetroPluginCapability.TOOLBAR_ACTION)
            }

            val pluginIconResId = if (!iconResName.isNullOrBlank()) {
                val clean = iconResName!!.removePrefix("@drawable/")
                res.getIdentifier(clean, "drawable", pkgName)
            } else 0

            val official = OfficialPluginCatalog.findByPackageOrId(pkgName, id)
            MetroPluginDescriptor(
                id = id,
                packageName = pkgName,
                name = name,
                versionName = pkgInfo.versionName ?: "",
                description = description.ifBlank { official?.descZh ?: "" },
                apiVersion = apiVersion,
                capabilities = caps,
                providerAuthority = providerAuthority,
                settingsAction = settingsAction,
                settingsActivity = settingsActivity,
                actionIntent = actionIntent,
                defaultPlacement = PluginPlacement.fromWireId(defaultPlacementRaw),
                pluginIconResId = pluginIconResId,
                officialIconRes = official?.officialIconRes,
                isOfficialCurated = official != null
            )
        }.onFailure {
            Timber.w(it, "MetroPluginManager: failed to parse descriptor for $pkgName")
        }.getOrNull()
    }

    /**
     * Resolves the icon to render in Metro Keyboard's toolbar, secondary menu, and plugin manager.
     * Officially curated plugins default to our pure-white Metro wireframe icon; others can provide
     * their own drawable or fall back to the default plug icon.
     */
    fun resolveIconDrawable(ctx: Context, plugin: MetroPluginDescriptor): Drawable? {
        val cfg = getUserConfig(plugin, ctx)
        if (plugin.isMkAddon) {
            if (!plugin.customIconPath.isNullOrBlank()) {
                val f = File(plugin.customIconPath)
                if (f.isFile) {
                    runCatching {
                        BitmapFactory.decodeFile(f.absolutePath)?.let { bmp ->
                            return BitmapDrawable(ctx.resources, bmp).mutate()
                        }
                    }
                }
            }
            val resId = when (plugin.addonType) {
                MetroAddonManager.TYPE_STICKER_PACK -> R.drawable.ic_wp_sticker_24
                MetroAddonManager.TYPE_ACTION_PANEL -> R.drawable.ic_wp_tool_24
                else -> R.drawable.ic_wp_plugin_24
            }
            return ContextCompat.getDrawable(ctx, resId)?.mutate()
        }
        if (plugin.officialIconRes != null && cfg.useOfficialIcon) {
            return ContextCompat.getDrawable(ctx, plugin.officialIconRes)?.mutate()
        }
        if (plugin.pluginIconResId != 0) {
            runCatching {
                val res = ctx.packageManager.getResourcesForApplication(plugin.packageName)
                @Suppress("DEPRECATION")
                return res.getDrawable(plugin.pluginIconResId)?.mutate()
            }
        }
        val fallbackRes = when {
            MetroPluginCapability.STICKER_PANEL in plugin.capabilities -> R.drawable.ic_wp_sticker_24
            MetroPluginCapability.ACTION_PANEL in plugin.capabilities -> R.drawable.ic_wp_tool_24
            else -> R.drawable.ic_wp_plugin_24
        }
        return ContextCompat.getDrawable(ctx, fallbackRes)?.mutate()
    }

    /**
     * Opens the plugin's own Settings screen if declared, or launches the plugin app as fallback.
     */
    fun openPluginSettings(ctx: Context, plugin: MetroPluginDescriptor): Boolean {
        if (plugin.isMkAddon) {
            return runCatching {
                ctx.startActivity(Intent(ctx, WpAddonDetailActivity::class.java).apply {
                    putExtra(WpAddonDetailActivity.EXTRA_ADDON_ID, plugin.id)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                true
            }.getOrDefault(false)
        }
        val intents = buildList {
            if (!plugin.settingsActivity.isNullOrBlank()) {
                val cls = if (plugin.settingsActivity.startsWith(".")) {
                    plugin.packageName + plugin.settingsActivity
                } else {
                    plugin.settingsActivity
                }
                add(Intent().apply {
                    component = ComponentName(plugin.packageName, cls)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            if (!plugin.settingsAction.isNullOrBlank()) {
                add(Intent(plugin.settingsAction).apply {
                    setPackage(plugin.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            ctx.packageManager.getLaunchIntentForPackage(plugin.packageName)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                add(it)
            }
        }
        for (intent in intents) {
            if (runCatching { ctx.startActivity(intent) }.isSuccess) return true
        }
        Toast.makeText(
            ctx,
            WpL10n.t(ctx, "无法打开插件设置页面", "Could not open plugin settings"),
            Toast.LENGTH_SHORT
        ).show()
        return false
    }

    /**
     * Invoked when the user taps a Metro plugin entry from the keyboard Quick Toolbar or Secondary Menu.
     */
    fun invokePlugin(
        ctx: Context,
        service: FcitxInputMethodService,
        windowManager: InputWindowManager,
        plugin: MetroPluginDescriptor
    ) {
        when {
            plugin.hasStickerPanel -> {
                windowManager.attachWindow(WpPluginStickerWindow(plugin))
            }
            plugin.hasActionPanel -> {
                if (plugin.directExecute) {
                    val actions = MetroAddonManager.loadActions(ctx, plugin.id)
                    if (actions.size == 1) {
                        MetroAddonManager.executeAction(ctx, service, actions.first())
                        return
                    }
                }
                windowManager.attachWindow(WpPluginActionWindow(plugin))
            }
            plugin.hasTextTransform -> {
                val auth = plugin.providerAuthority ?: return
                val selected = service.currentInputConnection?.getSelectedText(0)?.toString().orEmpty()
                val result = runCatching {
                    val extras = Bundle().apply {
                        putString("text", selected)
                    }
                    ctx.contentResolver.call(
                        android.net.Uri.parse("content://$auth"),
                        METHOD_TRANSFORM_TEXT,
                        selected,
                        extras
                    )?.getString("result")
                }.getOrNull()
                if (!result.isNullOrEmpty()) {
                    service.commitText(result)
                } else {
                    Toast.makeText(
                        ctx,
                        WpL10n.t(ctx, "插件未返回转换内容", "Plugin returned no transformed text"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            !plugin.actionIntent.isNullOrBlank() -> {
                val intent = Intent(plugin.actionIntent).apply {
                    setPackage(plugin.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { ctx.startActivity(intent) }.isFailure) {
                    openPluginSettings(ctx, plugin)
                }
            }
            else -> openPluginSettings(ctx, plugin)
        }
    }
}
