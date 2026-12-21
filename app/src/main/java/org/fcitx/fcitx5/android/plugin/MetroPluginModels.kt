/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Metro Keyboard Open Plugin Protocol (MKP v1) models & official curated icon registry.
 */
package org.fcitx.fcitx5.android.plugin

import androidx.annotation.DrawableRes
import org.fcitx.fcitx5.android.R

enum class MetroPluginCapability(
    val wireId: String,
    val labelZh: String,
    val labelEn: String
) {
    STICKER_PANEL("sticker_panel", "表情包面板", "Sticker Panel"),
    TOOLBAR_ACTION("toolbar_action", "快捷动作", "Quick Action"),
    TEXT_TRANSFORM("text_transform", "文本转换", "Text Transform"),
    CANDIDATE_AUGMENT("candidate_augment", "输入联想", "Candidate Augment"),
    THEME_PACK("theme_pack", "主题扩展", "Theme Pack"),
    SOUND_PACK("sound_pack", "音效扩展", "Sound Pack");

    companion object {
        fun parseCsv(raw: String?): Set<MetroPluginCapability> {
            if (raw.isNullOrBlank()) return emptySet()
            return raw.split(',', ';', ' ')
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .mapNotNull { id -> entries.firstOrNull { it.wireId == id } }
                .toSet()
        }
    }
}

enum class PluginPlacement(
    val wireId: String,
    val labelZh: String,
    val labelEn: String
) {
    TOOLBAR("toolbar", "快捷栏", "Toolbar"),
    MORE_MENU("more_menu", "二级菜单", "More Menu"),
    HIDDEN("hidden", "仅管理", "Hidden");

    companion object {
        fun fromWireId(raw: String?): PluginPlacement =
            entries.firstOrNull { it.wireId.equals(raw?.trim(), ignoreCase = true) } ?: MORE_MENU
    }
}

data class MetroPluginDescriptor(
    val id: String,
    val packageName: String,
    val name: String,
    val versionName: String,
    val description: String,
    val apiVersion: Int,
    val capabilities: Set<MetroPluginCapability>,
    val providerAuthority: String?,
    val settingsAction: String?,
    val settingsActivity: String?,
    val actionIntent: String?,
    val defaultPlacement: PluginPlacement,
    val pluginIconResId: Int,
    @DrawableRes val officialIconRes: Int?,
    val isOfficialCurated: Boolean
) {
    val hasStickerPanel: Boolean get() = MetroPluginCapability.STICKER_PANEL in capabilities && !providerAuthority.isNullOrBlank()
    val hasTextTransform: Boolean get() = MetroPluginCapability.TEXT_TRANSFORM in capabilities && !providerAuthority.isNullOrBlank()
    val hasCandidateAugment: Boolean get() = MetroPluginCapability.CANDIDATE_AUGMENT in capabilities && !providerAuthority.isNullOrBlank()
    val hasSettingsEntry: Boolean get() = !settingsActivity.isNullOrBlank() || !settingsAction.isNullOrBlank()
}

data class OfficialPluginEntry(
    val id: String,
    val packageName: String,
    val nameZh: String,
    val nameEn: String,
    val descZh: String,
    val descEn: String,
    val statusZh: String,
    val statusEn: String,
    val repoUrl: String,
    @DrawableRes val officialIconRes: Int,
    val capabilities: Set<MetroPluginCapability>
)

/**
 * Official curated Metro Keyboard plugin catalog.
 * Partner apps that adopt the MKP v1 protocol receive an official Metro wireframe icon drawn to match
 * Metro Keyboard's visual language and appear here with an "Official" badge.
 */
object OfficialPluginCatalog {
    val entries: List<OfficialPluginEntry> = listOf(
        OfficialPluginEntry(
            id = "emotelib",
            packageName = "com.lorem.picker",
            nameZh = "EmoteLib 表情库",
            nameEn = "EmoteLib Sticker Library",
            descZh = "快速收藏、管理与发送本地表情包及动图；兼容 MKP v1 后无需悬浮球即可在键盘内直接发图",
            descEn = "Collect and send local stickers & GIFs directly inside Metro Keyboard once MKP v1 support is added",
            statusZh = "协议对接中 · 已预留官方 Metro 图标",
            statusEn = "Protocol integration pending · Official Metro icon reserved",
            repoUrl = "https://github.com/executeRandom/emotelib",
            officialIconRes = R.drawable.ic_wp_sticker_24,
            capabilities = setOf(MetroPluginCapability.STICKER_PANEL)
        )
    )

    fun findByPackageOrId(packageName: String, id: String? = null): OfficialPluginEntry? =
        entries.firstOrNull {
            it.packageName.equals(packageName, ignoreCase = true) ||
                (!id.isNullOrBlank() && it.id.equals(id, ignoreCase = true))
        }
}
