/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.data.pinyin

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.BuildConfig
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.wp.WpL10n
import org.fcitx.fcitx5.android.input.wp.WpOnlineDictActivity
import org.fcitx.fcitx5.android.updater.WpDictUpdateJobService
import org.fcitx.fcitx5.android.updater.WpUpdateChecker
import org.fcitx.fcitx5.android.utils.appContext
import org.json.JSONObject
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Curated on-demand catalog of verified open-source Chinese Pinyin dictionaries on GitHub.
 * Zero background network traffic: requests only happen when the user explicitly downloads a pack.
 */
object OnlineDictCatalog {

    enum class Category(val zh: String, val en: String) {
        INSTALLED("已安装", "Installed"),
        ALL("全部", "All"),
        GENERAL("百科综合", "General"),
        PEOPLE_PLACES("人名地名", "People & Places"),
        SPECIALTY("专业学科", "Specialty"),
        CULTURE("诗词人文", "Culture"),
        ACG_SLANG("ACG / 热词", "ACG & Slang")
    }

    sealed class Source {
        /** Direct raw file URL (`.dict` or `.dict.yaml`). */
        data class DirectUrl(val url: String, val fileExt: String) : Source()

        /** Dynamically resolves the latest GitHub Release asset matching [assetPrefix] & `.dict`. */
        data class GitHubReleaseAsset(
            val repo: String,
            val assetPrefix: String
        ) : Source()
    }

    data class DictEntry(
        val id: String,
        val category: Category,
        val nameZh: String,
        val nameEn: String,
        val descZh: String,
        val descEn: String,
        val sizeHint: String,
        val license: String,
        val repoUrl: String,
        val source: Source
    ) {
        /** Installed filename base inside `data/pinyin/dictionaries/<id>.dict`. */
        val installedBaseName: String get() = id
    }

    val entries: List<DictEntry> = listOf(
        // === 百科与综合 ===
        DictEntry(
            id = "zhwiki",
            category = Category.GENERAL,
            nameZh = "中文维基百科词库 (zhwiki)",
            nameEn = "Chinese Wikipedia (zhwiki)",
            descZh = "覆盖大量人名、地名、历史、科技术语与百科专有名词，自动编译最新 Release",
            descEn = "Comprehensive proper nouns, people, places, history & science from zh.wikipedia",
            sizeHint = "~34 MB",
            license = "CC BY-SA / LGPL",
            repoUrl = "https://github.com/felixonmars/fcitx5-pinyin-zhwiki",
            source = Source.GitHubReleaseAsset("felixonmars/fcitx5-pinyin-zhwiki", "zhwiki-")
        ),
        DictEntry(
            id = "rime_ice_base",
            category = Category.GENERAL,
            nameZh = "雾凇拼音 · 基础现代词库",
            nameEn = "Rime-Ice Core Vocabulary",
            descZh = "社区维护的现代中文核心词汇，整合清华 THUOCL 与现代常用词表",
            descEn = "Modern Chinese core vocabulary curated by iDvel/rime-ice (includes THUOCL)",
            sizeHint = "~12 MB",
            license = "GPL-3.0",
            repoUrl = "https://github.com/iDvel/rime-ice",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/iDvel/rime-ice/main/cn_dicts/base.dict.yaml",
                "dict.yaml"
            )
        ),
        DictEntry(
            id = "rime_ice_ext",
            category = Category.GENERAL,
            nameZh = "雾凇拼音 · 扩展词库",
            nameEn = "Rime-Ice Extended Vocabulary",
            descZh = "涵盖常见人名、地名、机构、古诗词与现代高频短语扩展",
            descEn = "Extended phrases covering places, names, organizations & modern expressions",
            sizeHint = "~4 MB",
            license = "GPL-3.0",
            repoUrl = "https://github.com/iDvel/rime-ice",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/iDvel/rime-ice/main/cn_dicts/ext.dict.yaml",
                "dict.yaml"
            )
        ),
        DictEntry(
            id = "zhwiktionary",
            category = Category.GENERAL,
            nameZh = "中文维基词典 (zhwiktionary)",
            nameEn = "Chinese Wiktionary",
            descZh = "源自维基词典的标准词语、成语与书面语词条",
            descEn = "Standard dictionary entries, idioms & formal words from zh.wiktionary",
            sizeHint = "~5 MB",
            license = "CC BY-SA",
            repoUrl = "https://github.com/felixonmars/fcitx5-pinyin-zhwiki",
            source = Source.GitHubReleaseAsset("felixonmars/fcitx5-pinyin-zhwiki", "zhwiktionary-")
        ),
        DictEntry(
            id = "custom_pinyin_dict",
            category = Category.GENERAL,
            nameZh = "CustomPinyinDictionary 综合高频",
            nameEn = "CustomPinyinDictionary All-in-One",
            descZh = "社区整合的大规模通用中文拼音扩展词库",
            descEn = "Large community-compiled all-in-one extended Pinyin dictionary",
            sizeHint = "~28 MB",
            license = "Open Source",
            repoUrl = "https://github.com/wuhgit/CustomPinyinDictionary",
            source = Source.GitHubReleaseAsset("wuhgit/CustomPinyinDictionary", "CustomPinyinDictionary_Fcitx")
        ),
        DictEntry(
            id = "rime_ice_tencent",
            category = Category.GENERAL,
            nameZh = "雾凇拼音 · 腾讯语料大词库",
            nameEn = "Rime-Ice Tencent Corpus",
            descZh = "基于腾讯词向量整理的大规模互联网现代中文词组（下载编译需稍候）",
            descEn = "Large modern internet Chinese word list from Tencent AI Lab corpus",
            sizeHint = "~18 MB",
            license = "GPL-3.0",
            repoUrl = "https://github.com/iDvel/rime-ice",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/iDvel/rime-ice/main/cn_dicts/tencent.dict.yaml",
                "dict.yaml"
            )
        ),

        // === 人名与地名 ===
        DictEntry(
            id = "wanxiang_diming",
            category = Category.PEOPLE_PLACES,
            nameZh = "全国行政区划与地名词库",
            nameEn = "Chinese Administrative Places & Geography",
            descZh = "覆盖省市区县、乡镇街道、山川地标等地理名称（源自万象拼音开源词库）",
            descEn = "Provinces, cities, counties, towns & geographic landmarks (rime-wanxiang)",
            sizeHint = "~3.2 MB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/diming.dict.yaml",
                "dict.yaml"
            )
        ),
        DictEntry(
            id = "wanxiang_mingren",
            category = Category.PEOPLE_PLACES,
            nameZh = "历史与当代名人词库",
            nameEn = "Historical & Notable People Names",
            descZh = "常见历史人物、学者、作家、公众人物姓名词库",
            descEn = "Historical figures, scholars, authors & notable personal names",
            sizeHint = "~660 KB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/mingren.dict.yaml",
                "dict.yaml"
            )
        ),
        DictEntry(
            id = "wanxiang_yiren",
            category = Category.PEOPLE_PLACES,
            nameZh = "演艺界与艺人姓名词库",
            nameEn = "Actors, Musicians & Entertainers",
            descZh = "影视、音乐与演艺圈常见人物姓名",
            descEn = "Common actor, singer & entertainment figure names",
            sizeHint = "~415 KB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/yiren.dict.yaml",
                "dict.yaml"
            )
        ),

        // === 专业学科 ===
        DictEntry(
            id = "wanxiang_yixue",
            category = Category.SPECIALTY,
            nameZh = "医学临床与解剖术语",
            nameEn = "Medical & Clinical Terminology",
            descZh = "疾病名称、临床检验、解剖结构与医学专业词汇",
            descEn = "Diseases, anatomy, diagnostics & clinical terminology",
            sizeHint = "~1.1 MB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/yixue.dict.yaml",
                "dict.yaml"
            )
        ),
        DictEntry(
            id = "wanxiang_yaopin",
            category = Category.SPECIALTY,
            nameZh = "常见中西药与药品名录",
            nameEn = "Pharmaceutical & Drug Names",
            descZh = "通用药名、处方药、中成药与常见医疗制剂名称",
            descEn = "Generic & common pharmaceutical drug names",
            sizeHint = "~880 KB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/yaopin.dict.yaml",
                "dict.yaml"
            )
        ),
        DictEntry(
            id = "wanxiang_huaxue",
            category = Category.SPECIALTY,
            nameZh = "化学物质与材料术语",
            nameEn = "Chemistry & Materials Science",
            descZh = "化合物名称、元素反应与化工专业词汇",
            descEn = "Chemical compounds, elements & materials terminology",
            sizeHint = "~1.4 MB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/huaxue.dict.yaml",
                "dict.yaml"
            )
        ),
        DictEntry(
            id = "wanxiang_wuzhong",
            category = Category.SPECIALTY,
            nameZh = "生物物种与动植物名录",
            nameEn = "Biological Species (Flora & Fauna)",
            descZh = "动植物分类学名、珍稀物种与常见自然生物词汇",
            descEn = "Animals, plants & biological species nomenclature",
            sizeHint = "~2.3 MB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/wuzhong.dict.yaml",
                "dict.yaml"
            )
        ),

        // === 诗词与人文 ===
        DictEntry(
            id = "wanxiang_shici",
            category = Category.CULTURE,
            nameZh = "古典诗词名句词库",
            nameEn = "Classical Chinese Poetry & Verses",
            descZh = "唐诗宋词元曲常见名句、典故与古汉语短语",
            descEn = "Classical poetry lines, literary idioms & phrases",
            sizeHint = "~15.7 MB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/shici.dict.yaml",
                "dict.yaml"
            )
        ),
        DictEntry(
            id = "wanxiang_fangyan",
            category = Category.CULTURE,
            nameZh = "各地方言特色词汇",
            nameEn = "Regional Chinese Dialects",
            descZh = "各地常见口语方言词条补充",
            descEn = "Common regional colloquial dialect expressions",
            sizeHint = "~9 KB",
            license = "CC BY 4.0",
            repoUrl = "https://github.com/amzxyz/rime-wanxiang-data",
            source = Source.DirectUrl(
                "https://raw.githubusercontent.com/amzxyz/rime-wanxiang-data/wanxiang/dicts/fangyan.dict.yaml",
                "dict.yaml"
            )
        ),

        // === ACG 与流行语 ===
        DictEntry(
            id = "moegirl",
            category = Category.ACG_SLANG,
            nameZh = "萌娘百科词库 (moegirl)",
            nameEn = "Moegirlpedia (ACG & Gaming)",
            descZh = "动漫、游戏、轻小说、虚拟主播、影视与亚文化词条",
            descEn = "Anime, games, light novels, subculture & internet memes from Moegirlpedia",
            sizeHint = "~2.7 MB",
            license = "CC BY-NC-SA",
            repoUrl = "https://github.com/outloudvi/mw2fcitx",
            source = Source.GitHubReleaseAsset("outloudvi/mw2fcitx", "moegirl")
        ),
        DictEntry(
            id = "web_slang",
            category = Category.ACG_SLANG,
            nameZh = "中文网络流行语词库",
            nameEn = "Chinese Internet Slang",
            descZh = "日常高频网络热词与社区常用简称",
            descEn = "Frequently used modern Chinese internet slang & memes",
            sizeHint = "~10 KB",
            license = "CC BY-SA",
            repoUrl = "https://github.com/felixonmars/fcitx5-pinyin-zhwiki",
            source = Source.GitHubReleaseAsset("felixonmars/fcitx5-pinyin-zhwiki", "web-slang-")
        )
    )

    private const val PREF_NAME = "wp_online_dict_meta"
    private const val KEY_RIME_WEIGHT_REPAIR_V1 = "__dict_weight_admission_v3_done__"
    private const val DICT_UPDATE_JOB_ID = 0x4D4B00D1
    private const val DICT_UPDATE_NOTIFY_ID = 0x4D4B0102
    private const val WEEKLY_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val WEEKLY_FLEX_MS = 12L * 60L * 60L * 1000L

    data class InstalledMeta(
        val installedAtMs: Long = 0L,
        val remoteFingerprint: String = "",
        val versionLabel: String = "",
        val hasUpdate: Boolean = false,
        val latestVersionLabel: String = "",
        val remoteUpdatedAtMs: Long = 0L
    )

    data class RemoteSnapshot(
        val updatedAtMs: Long = 0L,
        val versionLabel: String = "",
        val fetchedAtMs: Long = 0L
    )

    data class UpdateCheckSummary(
        val checkedCount: Int,
        val updatableIds: List<String>,
        val failedCount: Int
    )

    private data class ResolvedRelease(
        val downloadUrl: String,
        val fingerprint: String,
        val versionLabel: String,
        val publishedAtMs: Long
    )

    private data class RemoteHeadInfo(
        val fingerprint: String,
        val versionLabel: String,
        val lastModifiedMs: Long
    )

    private fun metaPrefs() = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun findByInstalledBaseName(baseName: String): DictEntry? =
        entries.firstOrNull { it.installedBaseName.equals(baseName, ignoreCase = true) }

    fun tierFor(entry: DictEntry): org.fcitx.fcitx5.android.data.pinyin.dict.DictWeightNormalizer.WeightTier =
        when {
            entry.id == "zhwiki" -> org.fcitx.fcitx5.android.data.pinyin.dict.DictWeightNormalizer.WeightTier.SPECIALIZED
            entry.category == Category.GENERAL -> org.fcitx.fcitx5.android.data.pinyin.dict.DictWeightNormalizer.WeightTier.GENERAL
            else -> org.fcitx.fcitx5.android.data.pinyin.dict.DictWeightNormalizer.WeightTier.SPECIALIZED
        }

    fun getRemoteSnapshot(entry: DictEntry): RemoteSnapshot? {
        val raw = metaPrefs().getString("remote_${entry.id}", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            RemoteSnapshot(
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
                versionLabel = obj.optString("versionLabel", ""),
                fetchedAtMs = obj.optLong("fetchedAtMs", 0L)
            )
        }.getOrNull()
    }

    private fun saveRemoteSnapshot(entry: DictEntry, updatedAtMs: Long, versionLabel: String) {
        val obj = JSONObject().apply {
            put("updatedAtMs", updatedAtMs)
            put("versionLabel", versionLabel)
            put("fetchedAtMs", System.currentTimeMillis())
        }
        metaPrefs().edit().putString("remote_${entry.id}", obj.toString()).apply()
    }

    fun getMeta(entry: DictEntry): InstalledMeta? {
        val raw = metaPrefs().getString(entry.id, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            InstalledMeta(
                installedAtMs = obj.optLong("installedAtMs", 0L),
                remoteFingerprint = obj.optString("remoteFingerprint", ""),
                versionLabel = obj.optString("versionLabel", ""),
                hasUpdate = obj.optBoolean("hasUpdate", false),
                latestVersionLabel = obj.optString("latestVersionLabel", ""),
                remoteUpdatedAtMs = obj.optLong("remoteUpdatedAtMs", 0L)
            )
        }.getOrNull()
    }

    private fun saveMeta(entry: DictEntry, meta: InstalledMeta) {
        val obj = JSONObject().apply {
            put("installedAtMs", meta.installedAtMs)
            put("remoteFingerprint", meta.remoteFingerprint)
            put("versionLabel", meta.versionLabel)
            put("hasUpdate", meta.hasUpdate)
            put("latestVersionLabel", meta.latestVersionLabel)
            put("remoteUpdatedAtMs", meta.remoteUpdatedAtMs)
        }
        metaPrefs().edit().putString(entry.id, obj.toString()).apply()
    }

    private fun clearMeta(entry: DictEntry) {
        metaPrefs().edit().remove(entry.id).apply()
    }

    fun installedFile(entry: DictEntry): File? {
        val dir = PinyinDictManager.pinyinDictionariesDir()
        val f1 = File(dir, "${entry.installedBaseName}.dict")
        if (f1.exists()) return f1
        val f2 = File(dir, "${entry.installedBaseName}.dict.disable")
        if (f2.exists()) return f2
        return null
    }

    fun isInstalled(entry: DictEntry): Boolean = installedFile(entry) != null

    fun installedEntries(): List<DictEntry> = entries.filter { isInstalled(it) }

    fun updatableEntries(): List<DictEntry> = entries.filter {
        isInstalled(it) && (getMeta(it)?.hasUpdate == true)
    }

    fun lastCheckTimeMs(): Long =
        AppPrefs.getInstance().internal.wpDictUpdateLastCheckMs.getValue().toLongOrNull() ?: 0L

    fun uninstall(entry: DictEntry): Boolean {
        val dir = PinyinDictManager.pinyinDictionariesDir()
        val f1 = File(dir, "${entry.installedBaseName}.dict")
        val f2 = File(dir, "${entry.installedBaseName}.dict.disable")
        var deleted = false
        if (f1.exists()) deleted = f1.delete() || deleted
        if (f2.exists()) deleted = f2.delete() || deleted
        clearMeta(entry)
        return deleted
    }

    /**
     * Schedules or cancels the optional weekly Wi-Fi-only JobScheduler dictionary update check.
     * Strictly zero background residency: no persistent service, no WakeLock, no boot receiver.
     */
    fun syncWeeklyWifiSchedule(context: Context) {
        val appCtx = context.applicationContext ?: context
        val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val enabled = AppPrefs.getInstance().internal.wpAutoCheckDictUpdate.getValue()
        if (!enabled) {
            scheduler.cancel(DICT_UPDATE_JOB_ID)
            return
        }
        val existing = scheduler.allPendingJobs.firstOrNull { it.id == DICT_UPDATE_JOB_ID }
        if (existing != null) return
        val info = JobInfo.Builder(
            DICT_UPDATE_JOB_ID,
            ComponentName(appCtx, WpDictUpdateJobService::class.java)
        )
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setPeriodic(WEEKLY_INTERVAL_MS, WEEKLY_FLEX_MS)
            .setPersisted(false)
            .build()
        val res = runCatching { scheduler.schedule(info) }.getOrDefault(JobScheduler.RESULT_FAILURE)
        Timber.i("OnlineDictCatalog: weekly Wi-Fi job schedule result=$res")
    }

    fun postDictUpdateNotification(context: Context, updatable: List<DictEntry>) {
        if (updatable.isEmpty()) return
        val appCtx = context.applicationContext ?: context
        if (!WpUpdateChecker.hasNotificationPermission(appCtx)) return
        WpUpdateChecker.ensureNotificationChannel(appCtx)

        val openIntent = Intent(appCtx, WpOnlineDictActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            appCtx,
            DICT_UPDATE_NOTIFY_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val names = updatable.take(3).joinToString("、") {
            WpL10n.t(appCtx, it.nameZh, it.nameEn)
        }
        val title = WpL10n.t(
            appCtx,
            "发现 ${updatable.size} 个开源词库有更新",
            "${updatable.size} open-source dictionary updates available"
        )
        val text = WpL10n.t(
            appCtx,
            "$names 等 · 点击前往词库中心一键更新",
            "$names — tap to update in Dictionary Hub"
        )

        val notification = NotificationCompat.Builder(appCtx, WpUpdateChecker.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wp_keyboard_24)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(DICT_UPDATE_NOTIFY_ID, notification)
        }
    }

    fun cancelDictUpdateNotification(context: Context) {
        runCatching {
            val nm = (context.applicationContext ?: context)
                .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(DICT_UPDATE_NOTIFY_ID)
        }
    }

    /**
     * Checks remote metadata (GitHub Release tag or HTTP HEAD ETag/Last-Modified) for all installed
     * online dictionaries. Only touches installed dictionaries; deduplicates per GitHub repo.
     */
    suspend fun checkUpdatesForInstalled(
        includeAllRemoteDates: Boolean = false,
        onProgress: (checked: Int, total: Int, current: DictEntry) -> Unit = { _, _, _ -> }
    ): UpdateCheckSummary = withContext(Dispatchers.IO) {
        val targets = if (includeAllRemoteDates) entries else installedEntries()
        if (targets.isEmpty()) {
            AppPrefs.getInstance().internal.wpDictUpdateLastCheckMs.setValue(System.currentTimeMillis().toString())
            return@withContext UpdateCheckSummary(0, emptyList(), 0)
        }

        val releaseCache = HashMap<String, JSONObject>()
        val updatable = mutableListOf<String>()
        var checkedInstalled = 0
        var failed = 0

        targets.forEachIndexed { idx, entry ->
            onProgress(idx + 1, targets.size, entry)
            val isInst = isInstalled(entry)
            if (isInst) checkedInstalled++
            val existingMeta = if (isInst) getMeta(entry) else null
            val localFileMs = if (isInst) installedFile(entry)?.lastModified() ?: 0L else 0L
            val result = runCatching {
                when (val src = entry.source) {
                    is Source.GitHubReleaseAsset -> {
                        val json = releaseCache.getOrPut(src.repo) {
                            fetchLatestReleaseJson(src.repo)
                        }
                        val resolved = parseReleaseAsset(json, src.repo, src.assetPrefix)
                        saveRemoteSnapshot(entry, resolved.publishedAtMs, resolved.versionLabel)
                        if (!isInst) return@runCatching false
                        val isNewer = if (existingMeta != null && existingMeta.remoteFingerprint.isNotBlank()) {
                            existingMeta.remoteFingerprint != resolved.fingerprint
                        } else {
                            resolved.publishedAtMs > localFileMs + 60_000L
                        }
                        val baseMeta = existingMeta ?: InstalledMeta(
                            installedAtMs = localFileMs,
                            remoteFingerprint = if (isNewer) "" else resolved.fingerprint,
                            versionLabel = if (isNewer) formatShortDate(localFileMs) else resolved.versionLabel
                        )
                        saveMeta(
                            entry,
                            baseMeta.copy(
                                hasUpdate = isNewer,
                                latestVersionLabel = if (isNewer) resolved.versionLabel else "",
                                remoteUpdatedAtMs = resolved.publishedAtMs
                            )
                        )
                        isNewer
                    }
                    is Source.DirectUrl -> {
                        val head = fetchHeadInfo(src.url)
                        val remoteMs = if (head.lastModifiedMs > 0L) head.lastModifiedMs else fetchGitHubFileCommitDateMs(src.url)
                        val remoteLabel = if (remoteMs > 0L) formatShortDate(remoteMs) else head.versionLabel
                        saveRemoteSnapshot(entry, remoteMs, remoteLabel)
                        if (!isInst) return@runCatching false
                        val isNewer = if (existingMeta != null && existingMeta.remoteFingerprint.isNotBlank()) {
                            head.fingerprint.isNotBlank() && existingMeta.remoteFingerprint != head.fingerprint
                        } else {
                            remoteMs > localFileMs + 60_000L
                        }
                        val baseMeta = existingMeta ?: InstalledMeta(
                            installedAtMs = localFileMs,
                            remoteFingerprint = if (isNewer) "" else head.fingerprint,
                            versionLabel = if (isNewer) formatShortDate(localFileMs) else remoteLabel
                        )
                        saveMeta(
                            entry,
                            baseMeta.copy(
                                hasUpdate = isNewer,
                                latestVersionLabel = if (isNewer) remoteLabel else "",
                                remoteUpdatedAtMs = remoteMs
                            )
                        )
                        isNewer
                    }
                }
            }
            result.onSuccess { hasNewer ->
                if (hasNewer) updatable.add(entry.id)
            }.onFailure { err ->
                Timber.w(err, "OnlineDictCatalog: update check failed for ${entry.id}")
                failed++
            }
        }

        AppPrefs.getInstance().internal.wpDictUpdateLastCheckMs.setValue(System.currentTimeMillis().toString())
        UpdateCheckSummary(if (includeAllRemoteDates) targets.size else checkedInstalled, updatable, failed)
    }

    /**
     * Downloads an open-source dictionary on demand and imports/compiles it into `data/pinyin/dictionaries/`.
     * Records remote version/ETag metadata so future update checks can detect real changes accurately.
     */
    suspend fun downloadAndInstall(
        entry: DictEntry,
        onProgress: (downloadedBytes: Long, totalBytes: Long, phase: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            var resolvedFingerprint = ""
            var resolvedVersionLabel = ""
            var resolvedRemoteMs = 0L

            val (downloadUrl, ext) = when (val src = entry.source) {
                is Source.DirectUrl -> src.url to src.fileExt
                is Source.GitHubReleaseAsset -> {
                    onProgress(0L, -1L, "resolve")
                    val json = fetchLatestReleaseJson(src.repo)
                    val resolved = parseReleaseAsset(json, src.repo, src.assetPrefix)
                    resolvedFingerprint = resolved.fingerprint
                    resolvedVersionLabel = resolved.versionLabel
                    resolvedRemoteMs = resolved.publishedAtMs
                    resolved.downloadUrl to "dict"
                }
            }

            val tmpFile = File(appContext.cacheDir, "${entry.installedBaseName}.$ext")
            try {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 12_000
                        readTimeout = 30_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Metro-Keyboard/${BuildConfig.VERSION_NAME}")
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IllegalStateException("HTTP $code")
                    }
                    if (resolvedFingerprint.isBlank()) {
                        val etag = conn.getHeaderField("ETag")?.trim().orEmpty()
                        val lastMod = conn.getHeaderField("Last-Modified")?.trim().orEmpty()
                        val len = conn.contentLengthLong
                        resolvedFingerprint = when {
                            etag.isNotBlank() -> etag
                            lastMod.isNotBlank() -> lastMod
                            len > 0 -> "len:$len"
                            else -> ""
                        }
                        val lastModMs = conn.lastModified
                        resolvedRemoteMs = if (lastModMs > 0L) lastModMs else fetchGitHubFileCommitDateMs(downloadUrl)
                        resolvedVersionLabel = if (resolvedRemoteMs > 0L) {
                            formatShortDate(resolvedRemoteMs)
                        } else {
                            formatShortDate(System.currentTimeMillis())
                        }
                    }
                    val total = conn.contentLengthLong
                    var downloaded = 0L
                    var lastReport = 0L
                    BufferedInputStream(conn.inputStream).use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReport >= 150L) {
                                    lastReport = now
                                    onProgress(downloaded, total, "download")
                                }
                            }
                        }
                    }
                    onProgress(downloaded, total, "compile")
                } finally {
                    conn?.disconnect()
                }

                // Remove older file with same id before importing
                val dir = PinyinDictManager.pinyinDictionariesDir()
                File(dir, "${entry.installedBaseName}.dict").delete()
                File(dir, "${entry.installedBaseName}.dict.disable").delete()

                val imported = PinyinDictManager.importFromFile(tmpFile, tierFor(entry)).getOrThrow()
                val now = System.currentTimeMillis()
                if (resolvedRemoteMs > 0L) {
                    saveRemoteSnapshot(entry, resolvedRemoteMs, resolvedVersionLabel.ifBlank { formatShortDate(resolvedRemoteMs) })
                }
                saveMeta(
                    entry,
                    InstalledMeta(
                        installedAtMs = now,
                        remoteFingerprint = resolvedFingerprint,
                        versionLabel = resolvedVersionLabel.ifBlank { formatShortDate(now) },
                        hasUpdate = false,
                        latestVersionLabel = "",
                        remoteUpdatedAtMs = resolvedRemoteMs
                    )
                )
                imported.file
            } finally {
                tmpFile.delete()
            }
        }.onFailure {
            Timber.w(it, "OnlineDictCatalog: failed to install ${entry.id}")
        }
    }

    private fun fetchLatestReleaseJson(repo: String): JSONObject {
        val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Metro-Keyboard/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API HTTP $code")
            }
            val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            return JSONObject(raw)
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseReleaseAsset(json: JSONObject, repo: String, prefix: String): ResolvedRelease {
        val tag = json.optString("tag_name", "").trim()
        val publishedStr = json.optString("published_at", "").trim()
        val publishedMs = parseIso8601Utc(publishedStr)
        val assets = json.optJSONArray("assets")
            ?: throw IllegalStateException("No assets in latest release of $repo")
        for (i in 0 until assets.length()) {
            val obj = assets.optJSONObject(i) ?: continue
            val name = obj.optString("name", "")
            if (name.startsWith(prefix, ignoreCase = true) && name.endsWith(".dict", ignoreCase = true)) {
                val dl = obj.optString("browser_download_url", "")
                val assetUpdated = obj.optString("updated_at", "").trim()
                val assetId = obj.optLong("id", 0L)
                if (dl.isNotBlank()) {
                    val fp = when {
                        tag.isNotBlank() && assetId > 0L -> "$tag#$assetId"
                        tag.isNotBlank() -> tag
                        assetUpdated.isNotBlank() -> assetUpdated
                        else -> dl
                    }
                    val assetUpdatedMs = parseIso8601Utc(assetUpdated)
                    val effectiveMs = if (assetUpdatedMs > 0L) assetUpdatedMs else publishedMs
                    val label = tag.ifBlank {
                        if (effectiveMs > 0L) formatShortDate(effectiveMs) else ""
                    }
                    return ResolvedRelease(dl, fp, label, effectiveMs)
                }
            }
        }
        throw IllegalStateException("Asset '$prefix*.dict' not found in $repo")
    }

    private fun fetchHeadInfo(url: String): RemoteHeadInfo {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Metro-Keyboard/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val etag = conn.getHeaderField("ETag")?.trim().orEmpty()
            val lastMod = conn.getHeaderField("Last-Modified")?.trim().orEmpty()
            val len = conn.contentLengthLong
            val fp = when {
                etag.isNotBlank() -> etag
                lastMod.isNotBlank() -> lastMod
                len > 0 -> "len:$len"
                else -> ""
            }
            val lastModMs = conn.lastModified
            val label = if (lastModMs > 0L) formatShortDate(lastModMs) else ""
            return RemoteHeadInfo(fp, label, lastModMs)
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchGitHubFileCommitDateMs(rawUrl: String): Long {
        // Parse https://raw.githubusercontent.com/<owner>/<repo>/<branch>/<path>
        val match = Regex("^https://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/([^/]+)/(.+)$").find(rawUrl)
            ?: return 0L
        val (owner, repo, branch, filePath) = match.destructured
        val encodedPath = java.net.URLEncoder.encode(filePath, "UTF-8")
        val apiUrl = "https://api.github.com/repos/$owner/$repo/commits?sha=$branch&path=$encodedPath&per_page=1"
        var conn: HttpURLConnection? = null
        return runCatching {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Metro-Keyboard/${BuildConfig.VERSION_NAME}")
            }
            if (conn!!.responseCode !in 200..299) return@runCatching 0L
            val raw = BufferedReader(InputStreamReader(conn!!.inputStream, Charsets.UTF_8)).use { it.readText() }
            val arr = org.json.JSONArray(raw)
            if (arr.length() == 0) return@runCatching 0L
            val dateStr = arr.optJSONObject(0)
                ?.optJSONObject("commit")
                ?.optJSONObject("committer")
                ?.optString("date", "")
                .orEmpty()
            parseIso8601Utc(dateStr)
        }.getOrDefault(0L).also {
            conn?.disconnect()
        }
    }

    private fun parseIso8601Utc(str: String): Long {
        if (str.isBlank()) return 0L
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(str)?.time ?: 0L
        }.getOrDefault(0L)
    }

    fun formatShortDate(ms: Long): String {
        if (ms <= 0L) return ""
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
    }

    /**
     * One-time automatic repair for `.dict` files compiled by earlier builds where Rime integer
     * frequencies (> 0) were passed verbatim into libime's log-prob cost column.
     * Scans user dictionaries, resets any positive cost entries to neutral `0`, and recompiles in place.
     */
    fun repairPoisonedDictWeightsIfNeeded(): Int {
        val prefs = metaPrefs()
        if (prefs.getBoolean(KEY_RIME_WEIGHT_REPAIR_V1, false)) return 0
        val dir = PinyinDictManager.pinyinDictionariesDir()
        val files = dir.listFiles()?.filter {
            it.isFile && (it.name.endsWith(".dict") || it.name.endsWith(".dict.disable"))
        } ?: emptyList()
        if (files.isEmpty()) {
            prefs.edit().putBoolean(KEY_RIME_WEIGHT_REPAIR_V1, true).apply()
            return 0
        }

        var repairedCount = 0
        var allProcessed = true
        for (dictFile in files) {
            try {
                val baseName = dictFile.name.removeSuffix(".dict.disable").removeSuffix(".dict")
                val tier = findByInstalledBaseName(baseName)?.let { tierFor(it) }
                    ?: org.fcitx.fcitx5.android.data.pinyin.dict.DictWeightNormalizer.WeightTier.GENERAL
                val stats = org.fcitx.fcitx5.android.data.pinyin.dict.DictWeightNormalizer
                    .normalizeBinaryDictInPlace(dictFile, tier)
                if (stats.rewritten) {
                    repairedCount++
                    Timber.i(
                        "OnlineDictCatalog: migrated weights in ${dictFile.name} tier=${tier.name} (positive=${stats.positiveCount}, maxW=${stats.maxPositiveWeight})"
                    )
                }
            } catch (t: Throwable) {
                allProcessed = false
                Timber.w(t, "OnlineDictCatalog: failed to migrate weights for ${dictFile.name}")
            }
        }
        if (allProcessed) {
            prefs.edit().putBoolean(KEY_RIME_WEIGHT_REPAIR_V1, true).apply()
        }
        return repairedCount
    }
}
