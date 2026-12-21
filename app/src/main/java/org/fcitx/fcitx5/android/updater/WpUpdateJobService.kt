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
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import timber.log.Timber

/**
 * OS-managed 48-hour periodic update check job.
 * Runs briefly inside Android's JobScheduler network batch window and immediately finishes
 * via [jobFinished], without keeping any resident service or background process alive.
 */
class WpUpdateJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val autoEnabled = runCatching {
            AppPrefs.getInstance().internal.wpAutoCheckUpdate.getValue()
        }.getOrDefault(false)

        if (!autoEnabled) {
            jobFinished(params, false)
            return false
        }

        // Skip redundant network calls if the user manually checked recently.
        val elapsed = System.currentTimeMillis() - WpUpdateChecker.lastCheckTimeMs()
        if (elapsed in 0 until WpUpdateChecker.MIN_AUTO_CHECK_GAP_MS) {
            Timber.d("WpUpdateJobService: skipped, last check was ${elapsed / 3600000L}h ago")
            jobFinished(params, false)
            return false
        }

        runningJob?.cancel()
        runningJob = scope.launch {
            try {
                WpUpdateChecker.checkNow(applicationContext, isManual = false)
            } catch (e: Exception) {
                Timber.w(e, "WpUpdateJobService: unexpected error")
            } finally {
                // Never trigger aggressive retry backoff loops on failure; wait for next 48h window.
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        runningJob?.cancel()
        runningJob = null
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
