/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Authentic recorded open-source sound asset engine:
 * - Real open-source recorded mechanical & tactile keyboard sound packs from wayclick_soundpacks
 *   (Minimal Tick, NK Cream, Kailh Box White, Cherry MX Brown/Red PBT, Tealios V2).
 * - Supports user local import of BOTH single audio files (.wav / .ogg / .mp3) AND multi-cue
 *   sound packs (.zip containing key tap, spacebar, function, accent picker, and 6 directional
 *   caret pointing-stick WAVs).
 * - Zero synthesized tones; zero proprietary audio assets bundled in repository.
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.fcitx.fcitx5.android.data.InputFeedbacks.SoundEffect
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipInputStream

object WpSoundEngine {

    enum class CaretSoundCue(val matchKeys: List<String>, val fallbackPitch: Float) {
        JoystickLR(listOf("kbdcaretjoysticklr", "joystick_lr", "caret_lr"), 1.0f),
        JoystickUp(listOf("kbdcaretjoystickup", "joystick_up", "caret_up"), 1.08f),
        JoystickDown(listOf("kbdcaretjoystickdown", "joystick_down", "caret_down"), 0.94f),
        FlickLR(listOf("kbdcaretflicklr", "flick_lr", "fast_lr"), 1.16f),
        FlickUp(listOf("kbdcaretflickup", "flick_up", "fast_up"), 1.24f),
        FlickDown(listOf("kbdcaretflickdown", "flick_down", "fast_down"), 1.10f),
        AccentPicker(listOf("kbdaccentpicker", "accent_picker", "popup"), 1.05f);
    }

    private const val MAX_STREAMS = 8
    private const val SOUND_DIR_NAME = "wp_custom_sounds"
    private const val PACK_DIR_NAME = "pack"
    private const val CUSTOM_SOUND_FILE = "custom_keypress.audio"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val previewRunnables = ArrayList<Runnable>(4)

    private var pool: SoundPool? = null
    private val presetIds = HashMap<Pair<WpSoundProfile, SoundEffect>, Int>(32)
    private val loadedProfiles = HashSet<WpSoundProfile>(8)

    // User-imported custom audio: either a single file or a multi-cue extracted .zip pack
    private var customSingleId: Int = 0
    private val customPackKeyIds = HashMap<SoundEffect, Int>(8)
    private val customPackCaretIds = HashMap<CaretSoundCue, Int>(8)

    private val readyIds = HashSet<Int>(64)
    private val pendingPlay = HashMap<Int, Pair<Float, Float>>(8)
    private var initialized = false

    private fun assetMapFor(profile: WpSoundProfile): Map<SoundEffect, String>? = when (profile) {
        WpSoundProfile.MinimalTick -> mapOf(
            SoundEffect.Standard to "sounds/minimal_tick/standard.wav",
            SoundEffect.SpaceBar to "sounds/minimal_tick/space.wav",
            SoundEffect.Delete to "sounds/minimal_tick/delete.wav",
            SoundEffect.Return to "sounds/minimal_tick/return.wav"
        )
        WpSoundProfile.NkCream -> mapOf(
            SoundEffect.Standard to "sounds/nk_cream/standard.wav",
            SoundEffect.SpaceBar to "sounds/nk_cream/space.wav",
            SoundEffect.Delete to "sounds/nk_cream/delete.wav",
            SoundEffect.Return to "sounds/nk_cream/return.wav"
        )
        WpSoundProfile.KailhBoxWhite -> mapOf(
            SoundEffect.Standard to "sounds/kailh_box_white/standard.wav",
            SoundEffect.SpaceBar to "sounds/kailh_box_white/space.wav",
            SoundEffect.Delete to "sounds/kailh_box_white/delete.wav",
            SoundEffect.Return to "sounds/kailh_box_white/return.wav"
        )
        WpSoundProfile.CherryMxBrown -> mapOf(
            SoundEffect.Standard to "sounds/cherry_mx_brown_pbt/standard.wav",
            SoundEffect.SpaceBar to "sounds/cherry_mx_brown_pbt/space.wav",
            SoundEffect.Delete to "sounds/cherry_mx_brown_pbt/delete.wav",
            SoundEffect.Return to "sounds/cherry_mx_brown_pbt/return.wav"
        )
        WpSoundProfile.CherryMxRed -> mapOf(
            SoundEffect.Standard to "sounds/cherry_mx_red_pbt/standard.wav",
            SoundEffect.SpaceBar to "sounds/cherry_mx_red_pbt/space.wav",
            SoundEffect.Delete to "sounds/cherry_mx_red_pbt/delete.wav",
            SoundEffect.Return to "sounds/cherry_mx_red_pbt/return.wav"
        )
        WpSoundProfile.TealiosV2 -> mapOf(
            SoundEffect.Standard to "sounds/tealios_v2/standard.wav",
            SoundEffect.SpaceBar to "sounds/tealios_v2/space.wav",
            SoundEffect.Delete to "sounds/tealios_v2/delete.wav",
            SoundEffect.Return to "sounds/tealios_v2/return.wav"
        )
        WpSoundProfile.CustomFile, WpSoundProfile.SystemDefault -> null
    }

    private fun soundRootDir(context: Context): File =
        File(context.filesDir, SOUND_DIR_NAME).apply { mkdirs() }

    private fun customPackDir(context: Context): File =
        File(soundRootDir(context), PACK_DIR_NAME)

    fun customSoundFile(context: Context): File {
        val target = File(soundRootDir(context), CUSTOM_SOUND_FILE)
        if (!target.exists()) {
            listOf(
                File(File(context.filesDir, "wp_sounds_v2"), "custom_keypress.wav"),
                File(File(context.filesDir, "wp_sounds"), "custom_keypress.wav")
            ).firstOrNull { it.exists() && it.length() > 44 }?.let { legacy ->
                runCatching { legacy.copyTo(target, overwrite = false) }
            }
        }
        return target
    }

    fun customPackFileCount(context: Context): Int {
        val dir = customPackDir(context)
        if (!dir.isDirectory) return 0
        return dir.listFiles()?.count { it.isFile && it.length() > 44 } ?: 0
    }

    fun hasCustomSound(context: Context): Boolean =
        customPackFileCount(context) > 0 ||
            customSoundFile(context).let { it.exists() && it.length() > 44 }

    fun hasCustomCaretCue(cue: CaretSoundCue): Boolean =
        (customPackCaretIds[cue] ?: 0) != 0

    @Synchronized
    fun ensureLoaded(context: Context, profile: WpSoundProfile = WpSoundProfile.MinimalTick) {
        val appCtx = context.applicationContext ?: context
        if (!initialized || pool == null) {
            val built = SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()

            built.setOnLoadCompleteListener { sp, sampleId, status ->
                if (status == 0) {
                    val queued = synchronized(readyIds) {
                        readyIds.add(sampleId)
                        pendingPlay.remove(sampleId)
                    }
                    if (queued != null) {
                        runCatching { sp.play(sampleId, queued.first, queued.first, 1, 0, queued.second) }
                    }
                } else {
                    Timber.w("WpSoundEngine: failed to decode sampleId=%d status=%d", sampleId, status)
                    synchronized(readyIds) { pendingPlay.remove(sampleId) }
                }
            }
            pool = built
            presetIds.clear()
            loadedProfiles.clear()
            synchronized(readyIds) {
                readyIds.clear()
                pendingPlay.clear()
            }

            // Always preload MinimalTick so caret fallback and default open-source sound are instant
            ensureProfileLoadedLocked(appCtx, WpSoundProfile.MinimalTick)
            reloadCustomLocked(appCtx)
            initialized = true
        }

        val resolved = if (profile == WpSoundProfile.CustomFile) WpSoundProfile.MinimalTick else profile
        if (resolved != WpSoundProfile.SystemDefault) {
            ensureProfileLoadedLocked(appCtx, resolved)
        }
    }

    /** Preloads all built-in open-source sound packs so preview buttons respond with zero lag. */
    @Synchronized
    fun preloadAll(context: Context) {
        val appCtx = context.applicationContext ?: context
        ensureLoaded(appCtx, WpSoundProfile.MinimalTick)
        for (p in WpSoundProfile.entries) {
            if (p != WpSoundProfile.CustomFile && p != WpSoundProfile.SystemDefault) {
                ensureProfileLoadedLocked(appCtx, p)
            }
        }
    }

    private fun loadAssetLocked(context: Context, sp: SoundPool, assetPath: String): Int {
        return runCatching {
            context.assets.openFd(assetPath).use { afd ->
                sp.load(afd, 1)
            }
        }.onFailure {
            Timber.w(it, "WpSoundEngine: openFd/load failed for %s", assetPath)
        }.getOrDefault(0)
    }

    private fun ensureProfileLoadedLocked(context: Context, profile: WpSoundProfile) {
        if (profile in loadedProfiles) return
        val sp = pool ?: return
        val map = assetMapFor(profile) ?: return
        for ((effect, assetPath) in map) {
            val id = loadAssetLocked(context, sp, assetPath)
            if (id != 0) presetIds[profile to effect] = id
        }
        loadedProfiles.add(profile)
    }

    /**
     * Imports either:
     * 1) A .zip multi-cue sound pack (e.g. W10M sound pack with KbdKeyTap, KbdSpacebar, KbdFunction,
     *    KbdCaretJoystick*, KbdCaretFlick*, KbdAccentPicker WAVs), OR
     * 2) A single local audio file (.wav / .ogg / .mp3).
     * Returns the number of imported audio files (>0 on success, 0 on failure).
     */
    @Synchronized
    fun importCustomSoundOrPack(context: Context, uri: Uri): Int {
        val rawBytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return 0
        if (rawBytes.size <= 44) return 0

        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() &&
            rawBytes[1] == 0x4B.toByte() &&
            (rawBytes[2] == 0x03.toByte() || rawBytes[2] == 0x05.toByte())

        val importedCount = if (isZip) {
            val packDir = customPackDir(context)
            runCatching { packDir.deleteRecursively() }
            packDir.mkdirs()
            runCatching { customSoundFile(context).delete() }

            var count = 0
            runCatching {
                ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (!entry.isDirectory) {
                            val baseName = File(entry.name).name
                            val lower = baseName.lowercase(Locale.ROOT)
                            if (lower.endsWith(".wav") || lower.endsWith(".ogg") || lower.endsWith(".mp3")) {
                                val safeName = baseName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                                val outFile = File(packDir, safeName)
                                outFile.outputStream().use { zis.copyTo(it) }
                                if (outFile.length() > 44) {
                                    count++
                                } else {
                                    outFile.delete()
                                }
                            }
                        }
                        zis.closeEntry()
                    }
                }
            }
            if (count == 0) {
                runCatching { packDir.deleteRecursively() }
            }
            count
        } else {
            runCatching { customPackDir(context).deleteRecursively() }
            val dest = customSoundFile(context)
            val ok = runCatching {
                dest.writeBytes(rawBytes)
                dest.length() > 44
            }.getOrDefault(false)
            if (ok) 1 else {
                runCatching { dest.delete() }
                0
            }
        }

        if (importedCount > 0 && pool != null) {
            reloadCustomLocked(context)
        }
        return importedCount
    }

    @Synchronized
    fun clearCustomSound(context: Context) {
        runCatching { customSoundFile(context).delete() }
        runCatching { customPackDir(context).deleteRecursively() }
        unloadCustomIdsLocked()
    }

    private fun unloadCustomIdsLocked() {
        val sp = pool
        val ids = HashSet<Int>()
        if (customSingleId != 0) ids.add(customSingleId)
        ids.addAll(customPackKeyIds.values)
        ids.addAll(customPackCaretIds.values)
        if (sp != null) {
            for (id in ids) {
                if (id != 0) runCatching { sp.unload(id) }
            }
        }
        synchronized(readyIds) { readyIds.removeAll(ids) }
        customSingleId = 0
        customPackKeyIds.clear()
        customPackCaretIds.clear()
    }

    private fun reloadCustomLocked(context: Context) {
        val sp = pool ?: return
        unloadCustomIdsLocked()

        // 1. Check multi-cue extracted pack directory first
        val packDir = customPackDir(context)
        val packFiles = if (packDir.isDirectory) {
            packDir.listFiles()?.filter { it.isFile && it.length() > 44 } ?: emptyList()
        } else {
            emptyList()
        }
        if (packFiles.isNotEmpty()) {
            val loadedByBase = HashMap<String, Int>(packFiles.size)
            for (f in packFiles) {
                val base = f.nameWithoutExtension.lowercase(Locale.ROOT)
                val id = runCatching { sp.load(f.absolutePath, 1) }.getOrDefault(0)
                if (id != 0) loadedByBase[base] = id
            }
            fun findFirst(vararg keys: String): Int {
                for (k in keys) {
                    loadedByBase[k]?.let { return it }
                    loadedByBase.entries.firstOrNull { it.key.contains(k) }?.value?.let { return it }
                }
                return 0
            }
            val std = findFirst("kbdkeytap", "standard", "keytap", "tap", "key")
                .let { if (it != 0) it else loadedByBase.values.firstOrNull() ?: 0 }
            val spc = findFirst("kbdspacebar", "spacebar", "space").let { if (it != 0) it else std }
            val fn = findFirst("kbdfunction", "function", "delete", "backspace").let { if (it != 0) it else std }
            val ret = findFirst("return", "enter", "kbdfunction", "function").let { if (it != 0) it else fn }

            if (std != 0) customPackKeyIds[SoundEffect.Standard] = std
            if (spc != 0) customPackKeyIds[SoundEffect.SpaceBar] = spc
            if (fn != 0) customPackKeyIds[SoundEffect.Delete] = fn
            if (ret != 0) customPackKeyIds[SoundEffect.Return] = ret

            for (cue in CaretSoundCue.entries) {
                val id = findFirst(*cue.matchKeys.toTypedArray())
                if (id != 0) customPackCaretIds[cue] = id
            }
            return
        }

        // 2. Otherwise check single imported custom audio file
        val custom = customSoundFile(context)
        if (custom.exists() && custom.length() > 44) {
            customSingleId = runCatching { sp.load(custom.absolutePath, 1) }.getOrDefault(0)
        }
    }

    private fun playOrQueue(id: Int, gain: Float, rate: Float, queueIfLoading: Boolean): Boolean {
        val sp = pool ?: return false
        if (id == 0) return false
        val ready = synchronized(readyIds) {
            if (id in readyIds) {
                true
            } else {
                if (queueIfLoading) pendingPlay[id] = gain to rate
                false
            }
        }
        if (!ready) return queueIfLoading
        val stream = runCatching { sp.play(id, gain, gain, 1, 0, rate) }.getOrDefault(0)
        return stream != 0
    }

    fun play(
        context: Context,
        profile: WpSoundProfile,
        effect: SoundEffect,
        volumePercent: Int,
        queueIfLoading: Boolean = false
    ): Boolean {
        if (profile == WpSoundProfile.SystemDefault) return false
        ensureLoaded(context, profile)
        val gain = if (volumePercent <= 0) 0.85f else (volumePercent / 100f).coerceIn(0.05f, 1.0f)

        if (profile == WpSoundProfile.CustomFile) {
            val packId = customPackKeyIds[effect]
            if (packId != null && packId != 0) {
                if (playOrQueue(packId, gain, 1.0f, queueIfLoading)) return true
            }
            if (customSingleId != 0) {
                val rate = when (effect) {
                    SoundEffect.Standard -> 1.0f
                    SoundEffect.SpaceBar -> 0.90f
                    SoundEffect.Delete -> 0.85f
                    SoundEffect.Return -> 0.82f
                }
                if (playOrQueue(customSingleId, gain, rate, queueIfLoading)) return true
            }
        }

        val resolved = if (profile == WpSoundProfile.CustomFile) WpSoundProfile.MinimalTick else profile
        ensureLoaded(context, resolved)
        val id = presetIds[resolved to effect] ?: return false
        return playOrQueue(id, gain, 1.0f, queueIfLoading)
    }

    /**
     * Plays a crisp 3-tap typing cadence (key -> key -> spacebar) so users hear the real character
     * of the pack even when the phone's smart speaker amplifier wakes up from standby.
     */
    fun preview(
        context: Context,
        profile: WpSoundProfile,
        volumePercent: Int,
        effect: SoundEffect = SoundEffect.Standard
    ) {
        val appCtx = context.applicationContext ?: context
        cancelPendingPreviews()
        if (profile == WpSoundProfile.SystemDefault) {
            val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val vol = if (volumePercent <= 0) -1f else (volumePercent / 100f)
            am.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, vol)
            return
        }
        play(appCtx, profile, effect, volumePercent, queueIfLoading = true)
        val r1 = Runnable { play(appCtx, profile, SoundEffect.Standard, volumePercent, queueIfLoading = true) }
        val r2 = Runnable { play(appCtx, profile, SoundEffect.SpaceBar, volumePercent, queueIfLoading = true) }
        previewRunnables.add(r1)
        previewRunnables.add(r2)
        mainHandler.postDelayed(r1, 115L)
        mainHandler.postDelayed(r2, 235L)
    }

    private fun cancelPendingPreviews() {
        for (r in previewRunnables) {
            mainHandler.removeCallbacks(r)
        }
        previewRunnables.clear()
    }

    /**
     * Plays directional caret joystick / flick / accent picker audio cues:
     * - Uses user-imported multi-cue pack WAVs (e.g. W10M sound pack) when present.
     * - Otherwise falls back cleanly to real open-source MinimalTick sample with subtle directional pitch.
     */
    fun playCaretCue(
        context: Context,
        cue: CaretSoundCue,
        volumePercent: Int
    ): Boolean {
        ensureLoaded(context, WpSoundProfile.MinimalTick)
        val gain = if (volumePercent <= 0) 0.85f else (volumePercent / 100f).coerceIn(0.05f, 1.0f)
        val customCueId = customPackCaretIds[cue]
        if (customCueId != null && customCueId != 0) {
            return playOrQueue(customCueId, gain, 1.0f, queueIfLoading = false)
        }
        val fallbackId = presetIds[WpSoundProfile.MinimalTick to SoundEffect.Standard] ?: return false
        return playOrQueue(fallbackId, (gain * 0.72f).coerceIn(0.05f, 1.0f), cue.fallbackPitch, queueIfLoading = false)
    }
}
