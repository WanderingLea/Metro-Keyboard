/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2023 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.pinyin

import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.data.DataManager
import org.fcitx.fcitx5.android.data.pinyin.dict.BuiltinDictionary
import org.fcitx.fcitx5.android.data.pinyin.dict.DictWeightNormalizer
import org.fcitx.fcitx5.android.data.pinyin.dict.LibIMEDictionary
import org.fcitx.fcitx5.android.data.pinyin.dict.PinyinDictionary
import org.fcitx.fcitx5.android.data.pinyin.dict.RimeYamlDictionary
import org.fcitx.fcitx5.android.data.pinyin.dict.TextDictionary
import org.fcitx.fcitx5.android.utils.appContext
import org.fcitx.fcitx5.android.utils.errorArg
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.InputStream

object PinyinDictManager {

    private val pinyinDataDir = File(
        appContext.getExternalFilesDir(null)!!, "data/pinyin"
    ).also { it.mkdirs() }

    private val pinyinDicDir = File(
        pinyinDataDir, "dictionaries"
    ).also { it.mkdirs() }

    fun pinyinDictionariesDir(): File = pinyinDicDir.also { it.mkdirs() }

    fun userDictFile(): File = File(pinyinDataDir, "user.dict")

    fun userHistoryFile(): File = File(pinyinDataDir, "user.history")

    private val builtinPinyinDictDir = File(
        DataManager.dataDir, "usr/share/fcitx5/pinyin/dictionaries"
    )

    private val nativeDir = File(appContext.applicationInfo.nativeLibraryDir)

    private val scel2org5 by lazy { File(nativeDir, scel2org5Name) }

    fun listDictionaries(): List<PinyinDictionary> {
        val builtin = mutableListOf<PinyinDictionary>()
        builtinPinyinDictDir.listFiles()?.forEach {
            if (it.extension == PinyinDictionary.Type.LibIME.ext) {
                builtin.add(BuiltinDictionary(it))
            }
        }
        builtin.sortBy { it.name }
        val user = mutableListOf<PinyinDictionary>()
        pinyinDicDir.listFiles()?.forEach {
            PinyinDictionary.new(it)?.let { dict ->
                if (dict is LibIMEDictionary) {
                    user.add(dict)
                }
            }
        }
        user.sortBy { it.name }
        return builtin + user
    }

    fun importFromFile(
        file: File,
        tier: DictWeightNormalizer.WeightTier = DictWeightNormalizer.WeightTier.GENERAL
    ): Result<LibIMEDictionary> = runCatching {
        val raw =
            PinyinDictionary.new(file) ?: errorArg(R.string.exception_dict_filename, file.path)
        // convert to libime format in dictionaries dir
        // preserve original file name (strip `.dict.yaml` cleanly)
        val baseName = raw.name
        val destFile = File(
            pinyinDicDir,
            baseName + ".${PinyinDictionary.Type.LibIME.ext}"
        )
        val new = when (raw) {
            is RimeYamlDictionary -> raw.toLibIMEDictionary(destFile, tier)
            is TextDictionary -> raw.toLibIMEDictionary(destFile, tier)
            else -> raw.toLibIMEDictionary(destFile)
        }
        // Mandatory admission gate for precompiled binary .dict & .scel imports as well
        if (raw !is RimeYamlDictionary && raw !is TextDictionary) {
            DictWeightNormalizer.normalizeBinaryDictInPlace(new.file, tier)
        }
        Timber.d("Converted $raw to $new (tier=$tier)")
        new
    }

    fun importFromInputStream(stream: InputStream, name: String): Result<LibIMEDictionary> {
        val tempFile = File(appContext.cacheDir, name)
        tempFile.outputStream().use {
            stream.copyTo(it)
        }
        val new = importFromFile(tempFile)
        tempFile.delete()
        return new
    }

    fun sougouDictConv(src: String, dest: String) {
        val process = Runtime.getRuntime()
            .exec(
                arrayOf(scel2org5.absolutePath, "-o", dest, src),
                arrayOf("LD_LIBRARY_PATH=${nativeDir.absolutePath}")
            )
        process.waitFor()
        if (process.exitValue() != 0) {
            throw IOException(process.errorStream.bufferedReader().readText())
        }
    }

    @JvmStatic
    external fun pinyinDictConv(src: String, dest: String, mode: Boolean)

    @JvmStatic
    external fun exportUserDictText(src: String, dest: String)

    @JvmStatic
    external fun exportUserHistoryText(src: String, dest: String)

    const val MODE_BIN_TO_TXT = true
    const val MODE_TXT_TO_BIN = false
    private const val scel2org5Name = "libscel2org5.so"

}