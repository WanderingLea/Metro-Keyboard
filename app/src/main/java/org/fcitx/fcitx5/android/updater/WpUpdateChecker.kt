/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.updater

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.BuildConfig
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.ui.main.MainActivity
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.utils.notificationManager
import org.json.JSONArray
import timber.log.Timber
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight, zero-background-residency GitHub Releases update checker for Metro Keyboard.
 *
 * - Periodic 48-hour scheduling is delegated entirely to Android's native [JobScheduler]
 *   with [JobInfo.NETWORK_TYPE_ANY], adding no resident background service, no foreground
 *   notification, no WakeLock, and no boot receiver.
 * - Notifications are posted on a dedicated [NotificationManager.IMPORTANCE_LOW] system channel
 *   (silent, no vibration, no heads-up) and can be independently toggled off by the user.
 */
object WpUpdateChecker {

    const val RELEASES_API_URL =
        "https://api.github.com/repos/WanderingLea/Metro-Keyboard/releases?per_page=10"
    const val RELEASES_WEB_URL =
        "https://github.com/WanderingLea/Metro-Keyboard/releases"

    const val CHECK_INTERVAL_MS = 48L * 60L * 60L * 1000L
    const val CHECK_FLEX_MS = 6L * 60L * 60L * 1000L
    const val MIN_AUTO_CHECK_GAP_MS = 44L * 60L * 60L * 1000L

    const val JOB_ID = 0x4D4B0048
    const val CHANNEL_ID = "app-update"
    const val NOTIFY_ID = 0x4D4B0100

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    data class ReleaseInfo(
        val tagName: String,
        val displayName: String,
        val htmlUrl: String,
        val body: String,
        val isPreRelease: Boolean,
        val publishedAt: String
    )

    sealed class CheckResult {
        data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : CheckResult()
        data class UpToDate(val currentVersion: String, val latestTag: String?) : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    fun currentVersion(): String = BuildConfig.VERSION_NAME

    fun lastCheckTimeMs(): Long =
        AppPrefs.getInstance().internal.wpUpdateLastCheckMs.getValue().toLongOrNull() ?: 0L

    fun getCachedUpdate(): ReleaseInfo? {
        val internal = AppPrefs.getInstance().internal
        val cachedTag = internal.wpUpdateLatestVersion.getValue().trim()
        if (cachedTag.isEmpty()) return null
        if (compareVersions(cachedTag, currentVersion()) <= 0) {
            clearCachedUpdate()
            return null
        }
        val url = internal.wpUpdateLatestUrl.getValue().ifBlank { RELEASES_WEB_URL }
        val notes = internal.wpUpdateLatestNotes.getValue()
        return ReleaseInfo(
            tagName = cachedTag,
            displayName = cachedTag,
            htmlUrl = url,
            body = notes,
            isPreRelease = isPreReleaseVersion(cachedTag),
            publishedAt = ""
        )
    }

    private fun clearCachedUpdate() {
        val internal = AppPrefs.getInstance().internal
        internal.wpUpdateLatestVersion.setValue("")
        internal.wpUpdateLatestUrl.setValue("")
        internal.wpUpdateLatestNotes.setValue("")
    }

    /**
     * Registers or cancels the 48-hour OS-managed [JobScheduler] task according to user preference.
     * Never starts a persistent service or spawns background threads.
     */
    fun syncSchedule(context: Context) {
        val appCtx = context.applicationContext ?: context
        ensureNotificationChannel(appCtx)
        val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        val enabled = runCatching {
            AppPrefs.getInstance().internal.wpAutoCheckUpdate.getValue()
        }.getOrDefault(true)

        if (!enabled) {
            scheduler.cancel(JOB_ID)
            Timber.d("WpUpdateChecker: auto-check disabled, JobScheduler job cancelled")
            return
        }

        val existing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            scheduler.getPendingJob(JOB_ID)
        } else {
            scheduler.allPendingJobs.firstOrNull { it.id == JOB_ID }
        }
        if (existing != null) {
            return
        }

        val component = ComponentName(appCtx, WpUpdateJobService::class.java)
        val builder = JobInfo.Builder(JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setRequiresCharging(false)
            .setRequiresDeviceIdle(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setPeriodic(CHECK_INTERVAL_MS, CHECK_FLEX_MS)
        } else {
            builder.setPeriodic(CHECK_INTERVAL_MS)
        }
        val res = runCatching { scheduler.schedule(builder.build()) }
            .onFailure { Timber.w(it, "WpUpdateChecker: failed to schedule 48h JobScheduler check") }
            .getOrDefault(JobScheduler.RESULT_FAILURE)
        Timber.d("WpUpdateChecker: scheduled 48h periodic JobScheduler check result=$res")
    }

    /**
     * Queries GitHub Releases API once over HTTPS, updates cached state, and posts a silent
     * low-priority system notification on automatic checks when a newer release is found.
     */
    suspend fun checkNow(context: Context, isManual: Boolean): CheckResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext ?: context
        val current = currentVersion()
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "Metro-Keyboard/$current")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val msg = when (code) {
                    403, 429 -> org.fcitx.fcitx5.android.input.wp.WpL10n.t(
                        appCtx,
                        "GitHub API 请求频率受限（HTTP $code），请稍后再试",
                        "GitHub API rate limit exceeded (HTTP $code). Please try again later"
                    )
                    404 -> org.fcitx.fcitx5.android.input.wp.WpL10n.t(
                        appCtx,
                        "未找到发布记录（HTTP 404）",
                        "No releases found (HTTP 404)"
                    )
                    else -> org.fcitx.fcitx5.android.input.wp.WpL10n.t(
                        appCtx,
                        "服务器返回异常（HTTP $code）",
                        "Server returned error (HTTP $code)"
                    )
                }
                return@withContext CheckResult.Error(msg)
            }
            val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val array = JSONArray(raw)
            val allReleases = ArrayList<ReleaseInfo>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue
                val tag = obj.optString("tag_name", "").trim()
                if (tag.isEmpty()) continue
                val name = obj.optString("name", "").trim().ifEmpty { tag }
                val htmlUrl = obj.optString("html_url", "").trim().ifEmpty { RELEASES_WEB_URL }
                val body = obj.optString("body", "").trim()
                val pre = obj.optBoolean("prerelease", false) || isPreReleaseVersion(tag)
                val publishedAt = obj.optString("published_at", "").trim()
                allReleases.add(ReleaseInfo(tag, name, htmlUrl, body, pre, publishedAt))
            }

            val internal = AppPrefs.getInstance().internal
            internal.wpUpdateLastCheckMs.setValue(System.currentTimeMillis().toString())

            if (allReleases.isEmpty()) {
                clearCachedUpdate()
                return@withContext CheckResult.UpToDate(current, null)
            }

            // If user runs a pre-release build, track both stable and pre-release versions.
            // If user runs a stable build, prefer stable releases (fallback to all if repo only has pre-releases).
            val candidates = if (isPreReleaseVersion(current)) {
                allReleases
            } else {
                allReleases.filter { !it.isPreRelease }.ifEmpty { allReleases }
            }

            val best = candidates.maxWithOrNull { a, b -> compareVersions(a.tagName, b.tagName) }
            if (best != null && compareVersions(best.tagName, current) > 0) {
                val summaryNotes = sanitizeReleaseNotes(best.body)
                internal.wpUpdateLatestVersion.setValue(best.tagName)
                internal.wpUpdateLatestUrl.setValue(best.htmlUrl)
                internal.wpUpdateLatestNotes.setValue(summaryNotes)

                if (!isManual && internal.wpUpdateNotification.getValue()) {
                    val lastNotified = internal.wpUpdateLastNotifiedVersion.getValue()
                    if (lastNotified != best.tagName) {
                        val posted = postLowPriorityUpdateNotification(appCtx, best.copy(body = summaryNotes))
                        if (posted) {
                            internal.wpUpdateLastNotifiedVersion.setValue(best.tagName)
                        }
                    }
                }
                CheckResult.UpdateAvailable(best.copy(body = summaryNotes), current)
            } else {
                clearCachedUpdate()
                cancelUpdateNotification(appCtx)
                CheckResult.UpToDate(current, best?.tagName)
            }
        } catch (e: Exception) {
            Timber.w(e, "WpUpdateChecker: check failed")
            val detail = e.localizedMessage?.take(80) ?: e.javaClass.simpleName
            CheckResult.Error(
                org.fcitx.fcitx5.android.input.wp.WpL10n.t(
                    appCtx,
                    "无法连接 GitHub：$detail",
                    "Cannot connect to GitHub: $detail"
                )
            )
        } finally {
            conn?.disconnect()
        }
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.wp_update_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.wp_update_channel_desc)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            }
            context.notificationManager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }
        return context.notificationManager.areNotificationsEnabled()
    }

    fun postLowPriorityUpdateNotification(context: Context, release: ReleaseInfo): Boolean {
        val appCtx = context.applicationContext ?: context
        if (!hasNotificationPermission(appCtx)) return false
        ensureNotificationChannel(appCtx)

        val openAboutIntent = Intent(appCtx, MainActivity::class.java).apply {
            action = Intent.ACTION_RUN
            putExtra(MainActivity.EXTRA_SETTINGS_ROUTE, SettingsRoute.About)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val contentPi = PendingIntent.getActivity(
            appCtx,
            NOTIFY_ID,
            openAboutIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openBrowserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val browserPi = PendingIntent.getActivity(
            appCtx,
            NOTIFY_ID + 1,
            openBrowserIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val shortText = appCtx.getString(R.string.wp_update_notify_text, currentVersion(), release.tagName)
        val expandedText = buildString {
            append(shortText)
            if (release.body.isNotBlank()) {
                append("\n")
                append(release.body.take(240))
            }
        }

        val notification = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wp_keyboard_24)
            .setContentTitle(appCtx.getString(R.string.wp_update_notify_title, release.tagName))
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, appCtx.getString(R.string.wp_update_open_release), browserPi)
            .build()

        return runCatching {
            appCtx.notificationManager.notify(NOTIFY_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelUpdateNotification(context: Context) {
        runCatching {
            (context.applicationContext ?: context).notificationManager.cancel(NOTIFY_ID)
        }
    }

    fun openNotificationChannelSettings(context: Context) {
        ensureNotificationChannel(context)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    private fun sanitizeReleaseNotes(raw: String): String {
        if (raw.isBlank()) return ""
        val lines = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("# ") && !it.startsWith("![") }
            .map { line ->
                line.replace(Regex("^#+\\s*"), "")
                    .replace("**", "")
                    .replace("`", "")
                    .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            }
            .take(6)
            .toList()
        return lines.joinToString("\n").take(500)
    }

    private val gitDescribeSuffix = Regex("-\\d+-g[0-9a-fA-F]+$")

    private fun normalizeVersion(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("v", ignoreCase = true)) s = s.substring(1)
        val plusIdx = s.indexOf('+')
        if (plusIdx >= 0) s = s.substring(0, plusIdx)
        s = s.replace(gitDescribeSuffix, "")
        if (s.endsWith("-debug", ignoreCase = true)) s = s.dropLast(6)
        if (s.endsWith("-release", ignoreCase = true)) s = s.dropLast(8)
        return s.trim()
    }

    fun isPreReleaseVersion(raw: String): Boolean {
        val norm = normalizeVersion(raw)
        val dashIdx = norm.indexOf('-')
        return dashIdx > 0 && dashIdx < norm.lastIndex
    }

    /**
     * Semantic version comparator supporting pre-release tags such as
     * `0.2.0 > 0.2.0-rc.1 > 0.2.0-beta.10 > 0.2.0-beta.2 > 0.2.0-beta.1 > 0.1.0-beta.2`.
     */
    fun compareVersions(a: String, b: String): Int {
        val na = normalizeVersion(a)
        val nb = normalizeVersion(b)
        if (na == nb) return 0

        val dashA = na.indexOf('-')
        val dashB = nb.indexOf('-')
        val coreA = if (dashA >= 0) na.substring(0, dashA) else na
        val coreB = if (dashB >= 0) nb.substring(0, dashB) else nb
        val preA = if (dashA >= 0) na.substring(dashA + 1) else null
        val preB = if (dashB >= 0) nb.substring(dashB + 1) else null

        val numsA = coreA.split('.').map { it.toIntOrNull() ?: 0 }
        val numsB = coreB.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(numsA.size, numsB.size, 3)
        for (i in 0 until maxLen) {
            val va = numsA.getOrElse(i) { 0 }
            val vb = numsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }

        // Core versions are equal: stable release > pre-release
        if (preA == null && preB == null) return 0
        if (preA == null) return 1
        if (preB == null) return -1

        val tokensA = preA.split('.', '-')
        val tokensB = preB.split('.', '-')
        val tLen = maxOf(tokensA.size, tokensB.size)
        for (i in 0 until tLen) {
            val ta = tokensA.getOrNull(i) ?: return -1
            val tb = tokensB.getOrNull(i) ?: return 1
            val ia = ta.toIntOrNull()
            val ib = tb.toIntOrNull()
            val cmp = when {
                ia != null && ib != null -> ia.compareTo(ib)
                ia != null -> -1
                ib != null -> 1
                else -> ta.compareTo(tb, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}
