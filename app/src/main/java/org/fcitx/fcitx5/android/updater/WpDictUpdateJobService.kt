/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.updater

import android.app.job.JobParameters
import android.app.job.JobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.data.pinyin.OnlineDictCatalog
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import timber.log.Timber

/**
 * Zero-residency Android JobService for optional weekly Wi-Fi-only online dictionary update checks.
 * Only inspects lightweight HTTP HEAD / GitHub Release metadata for already-installed dictionaries;
 * never auto-downloads large dictionary files in the background.
 */
class WpDictUpdateJobService : JobService() {

    private var scope: CoroutineScope? = null
    private var checkJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val internal = AppPrefs.getInstance().internal
        if (!internal.wpAutoCheckDictUpdate.getValue()) {
            OnlineDictCatalog.syncWeeklyWifiSchedule(this)
            return false
        }
        val installed = OnlineDictCatalog.installedEntries()
        if (installed.isEmpty()) {
            return false
        }

        val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = jobScope
        checkJob = jobScope.launch {
            var needReschedule = false
            try {
                val summary = OnlineDictCatalog.checkUpdatesForInstalled()
                if (summary.updatableIds.isNotEmpty() && internal.wpUpdateNotification.getValue()) {
                    val updatable = OnlineDictCatalog.entries.filter { it.id in summary.updatableIds }
                    OnlineDictCatalog.postDictUpdateNotification(applicationContext, updatable)
                } else if (summary.failedCount > 0 && summary.checkedCount == summary.failedCount) {
                    needReschedule = true
                }
            } catch (t: Throwable) {
                Timber.w(t, "WpDictUpdateJobService: check failed")
                needReschedule = true
            } finally {
                jobFinished(params, needReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        checkJob?.cancel()
        scope?.cancel()
        scope = null
        return true
    }
}
