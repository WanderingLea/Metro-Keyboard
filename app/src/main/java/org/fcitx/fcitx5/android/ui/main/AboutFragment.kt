/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 */
package org.fcitx.fcitx5.android.ui.main

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.BuildConfig
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.wp.WpMetroFonts
import org.fcitx.fcitx5.android.input.wp.WpMetroStyle
import org.fcitx.fcitx5.android.input.wp.WpMetroTilt
import org.fcitx.fcitx5.android.input.wp.WpMetroViews
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.updater.WpUpdateChecker
import org.fcitx.fcitx5.android.utils.Const
import org.fcitx.fcitx5.android.utils.formatDateTime
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import kotlin.math.roundToInt

/**
 * Windows 10 Mobile / Metro AMOLED Pure-Black About Page:
 * Displays Metro Keyboard branding, developers, build info, and complete attribution for all
 * upstream open-source projects, audio packs, emoji/kaomoji archives, and third-party libraries.
 */
class AboutFragment : Fragment() {

    private data class CreditItem(
        val name: String,
        val license: String,
        val role: String,
        val url: String? = null
    )

    private val requestNotifyPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            AppPrefs.getInstance().internal.needNotifications.setValue(true)
            WpUpdateChecker.ensureNotificationChannel(requireContext())
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val accent = WpMetroStyle.currentAccent()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()

        val scroll = ScrollView(ctx).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        scroll.addView(root)

        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Authentic W10M Metro oversized page header
        root.addView(
            WpMetroViews.pageHeader(ctx, "METRO KEYBOARD", "关于", accent) {
                findNavController().navigateUp()
            }
        )

        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(36))
        }

        // === Hero Card: Frameless 3D Fluent Icon + Name + Version ===
        val hero = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), 0xFF262626.toInt())
            }
        }
        val iconView = ImageView(ctx).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        hero.addView(iconView, LinearLayout.LayoutParams(dp(64), dp(64)).apply {
            marginEnd = dp(16)
        })
        val heroText = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        heroText.addView(TextView(ctx).apply {
            text = "Metro Keyboard"
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = WpMetroFonts.semibold(ctx)
        })
        heroText.addView(TextView(ctx).apply {
            text = "Windows Phone / W10M 风格中文拼音输入法"
            textSize = 13f
            setTextColor(0xFFAAAAAA.toInt())
            typeface = WpMetroFonts.regular(ctx)
            setPadding(0, dp(2), 0, dp(4))
        })
        heroText.addView(TextView(ctx).apply {
            text = "版本 ${Const.versionName}  ·  ${BuildConfig.APPLICATION_ID}"
            textSize = 11.5f
            setTextColor(accent)
            typeface = WpMetroFonts.regular(ctx)
        })
        hero.addView(heroText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        body.addView(hero, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(8)
        })

        // === 0. 软件更新（GitHub Releases，无后台驻留） ===
        body.addView(WpMetroViews.sectionHeader(ctx, "软件更新", accent, topMarginDp = 16))
        body.addView(buildUpdateSection(ctx, accent))

        // === 1. 开发者 ===
        body.addView(WpMetroViews.sectionHeader(ctx, "开发者", accent, topMarginDp = 16))
        body.addView(buildInfoRow(
            ctx,
            "鲤愚",
            "产品设计、交互标准与实机调校"
        ))
        body.addView(buildInfoRow(
            ctx,
            "谷同光（Google Gemini 4 Neon）",
            "架构实现、视觉图标重绘与工程协作"
        ))

        // === 2. 核心开源项目 ===
        body.addView(WpMetroViews.sectionHeader(ctx, "核心开源引擎与框架", accent, topMarginDp = 22))
        val coreCredits = listOf(
            CreditItem(
                name = "fcitx5-android",
                license = "LGPL-2.1-or-later",
                role = "Android 输入法主框架、UI 基础与 JNI 桥接（本项目基于其源码二次开发）",
                url = "https://github.com/fcitx5-android/fcitx5-android"
            ),
            CreditItem(
                name = "Fcitx5",
                license = "LGPL-2.1-or-later",
                role = "跨平台输入法核心引擎框架",
                url = "https://github.com/fcitx/fcitx5"
            ),
            CreditItem(
                name = "libime",
                license = "LGPL-2.1-or-later",
                role = "中文拼音 / 双拼 / 码表语言模型与词库引擎",
                url = "https://github.com/fcitx/libime"
            ),
            CreditItem(
                name = "fcitx5-chinese-addons",
                license = "LGPL-2.1-or-later",
                role = "中文拼音、双拼、标点、自定义短语、拆字与模糊音插件",
                url = "https://github.com/fcitx/fcitx5-chinese-addons"
            ),
            CreditItem(
                name = "fcitx5-lua",
                license = "LGPL-2.1-or-later",
                role = "Lua 脚本插件与 IME API 扩展支持",
                url = "https://github.com/fcitx/fcitx5-lua"
            ),
            CreditItem(
                name = "OpenCC (开放中文转换)",
                license = "Apache-2.0",
                role = "简繁转换引擎与内置词表（经 Fcitx5 中文扩展集成）",
                url = "https://github.com/BYVoid/OpenCC"
            )
        )
        for (item in coreCredits) {
            body.addView(buildCreditRow(ctx, item, accent))
        }

        // === 3. 音效、表情、颜文字与设计资产 ===
        body.addView(WpMetroViews.sectionHeader(ctx, "音效、词表与设计资产", accent, topMarginDp = 22))
        val assetCredits = listOf(
            CreditItem(
                name = "Microsoft Selawik 字体",
                license = "SIL OFL 1.1",
                role = "微软官方开源 Segoe UI 等度量替代字体（Light / Regular / Semibold）；亦支持用户自行导入本地 .ttf / .otf 字体",
                url = "https://github.com/microsoft/Selawik"
            ),
            CreditItem(
                name = "wayclick_soundpacks (dusklinux)",
                license = "社区开源 / 含 GPL-3.0 (Tealios V2)",
                role = "内置 6 套真实录制机械轴与轻触键盘音效：Minimal Tick、NK Cream、Kailh Box White、Cherry MX Brown/Red PBT、Tealios V2；亦支持用户自行导入外部 .zip 音效包",
                url = "https://github.com/dusklinux/wayclick_soundpacks"
            ),
            CreditItem(
                name = "MakeMeAHanzi 中文笔画库",
                license = "Arphic Public License / LGPL",
                role = "内置 9,574 简繁汉字离线笔画矢量数据（1.1 MB），驱动拼音键盘直接手写识别",
                url = "https://github.com/skishore/makemeahanzi"
            ),
            CreditItem(
                name = "Unicode Emoji / Google Noto Emoji 字符表",
                license = "Unicode License v3 / Apache-2.0",
                role = "全量标准 Emoji 分组字符索引，结合系统字体能力过滤防豆腐块",
                url = "https://github.com/googlefonts/noto-emoji"
            ),
            CreditItem(
                name = "A岛 / X岛匿名版颜文字归档",
                license = "社区公开整理",
                role = "10 大情感分类经典匿名版颜文字库（哈·开心、惊·震惊、怒·生气、悲·哭泣、無·无奈、躲·观察等）"
            ),
            CreditItem(
                name = "Metro / Fluent 设计风格致敬声明",
                license = "非商业开源致敬",
                role = "界面排版、38 枚纯白直角线框矢量图标与无框 3D 键盘图标致敬经典 Windows Phone / W10M 与 Fluent Design 交互理念；安装包不内置微软受版权保护的专有音效或专有字体。Windows 与 Segoe 商标归 Microsoft Corporation 所有，本项目与微软公司无隶属关系。"
            )
        )
        for (item in assetCredits) {
            body.addView(buildCreditRow(ctx, item, accent))
        }

        // === 4. 开源许可证与构建信息 ===
        body.addView(WpMetroViews.sectionHeader(ctx, "许可证与构建信息", accent, topMarginDp = 22))
        body.addView(WpMetroViews.button(ctx, "查看全部第三方开源库许可证清单", filled = true, accent = accent) {
            navigateWithAnim(SettingsRoute.License)
        })
        body.addView(View(ctx), LinearLayout.LayoutParams(1, dp(8)))
        body.addView(WpMetroViews.button(ctx, "查看 GNU GPL-3.0 开源许可文本", filled = false, accent = accent) {
            openUrl(Const.licenseUrl)
        })

        body.addView(buildInfoRow(
            ctx,
            "开源协议与社区政策说明",
            "Metro Keyboard 发行版整体遵循 GNU GPL-3.0-or-later（符合 OSI 通用开源定义，依据上游 fcitx5-android 的 LGPL-2.1-or-later 第 3/13 条合法转换）；内置 Selawik 字体遵循 SIL OFL 1.1；内置 Tealios V2 音效遵循 GPL-3.0。\n社区政策（AI_POLICY.md / CLAUDE.md）：维护者拒绝接收由 Claude / Anthropic 工具生成的贡献，并反对 Anthropic / Claude 读取、修改或训练本仓库（属于非法律约束的社区规范，不修改 GPLv3 授权）。"
        ))
        body.addView(buildInfoRow(
            ctx,
            "构建信息",
            "版本：${Const.versionName}\nGit 提交：${BuildConfig.BUILD_GIT_HASH}\n构建时间：${formatDateTime(BuildConfig.BUILD_TIME)}"
        ))

        root.addView(body)
        return scroll
    }

    private fun buildInfoRow(ctx: android.content.Context, title: String, subtitle: String): View {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
            addView(TextView(ctx).apply {
                text = title
                textSize = 17f
                setTextColor(Color.WHITE)
                typeface = WpMetroFonts.regular(ctx)
            })
            addView(TextView(ctx).apply {
                text = subtitle
                textSize = 13f
                setTextColor(0xFF9A9A9A.toInt())
                typeface = WpMetroFonts.regular(ctx)
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(0, dp(3), 0, 0)
            })
        }
    }

    private fun buildCreditRow(ctx: android.content.Context, item: CreditItem, accent: Int): View {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    ColorDrawable(ColorUtils.setAlphaComponent(accent, 55))
                )
                addState(intArrayOf(), ColorDrawable(0xFF0A0A0A.toInt()))
            }
            isClickable = item.url != null
            isFocusable = item.url != null
            if (item.url != null) {
                setOnClickListener { openUrl(item.url) }
                WpMetroTilt.attach(this, maxTiltDeg = 2.8f, pressScale = 0.985f)
            }
        }

        val topLine = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topLine.addView(TextView(ctx).apply {
            text = item.name
            textSize = 16f
            setTextColor(Color.WHITE)
            typeface = WpMetroFonts.semibold(ctx)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topLine.addView(TextView(ctx).apply {
            text = item.license
            textSize = 11f
            setTextColor(accent)
            typeface = WpMetroFonts.regular(ctx)
            setPadding(dp(8), 0, 0, 0)
        })
        row.addView(topLine)

        row.addView(TextView(ctx).apply {
            text = item.role
            textSize = 12.5f
            setTextColor(0xFFA0A0A0.toInt())
            typeface = WpMetroFonts.regular(ctx)
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(4), 0, 0)
        })

        if (item.url != null) {
            row.addView(TextView(ctx).apply {
                text = item.url.removePrefix("https://") + " ↗"
                textSize = 11.5f
                setTextColor(0xFF6B6B6B.toInt())
                typeface = WpMetroFonts.regular(ctx)
                setPadding(0, dp(4), 0, 0)
            })
        }

        // Sharp bottom hairline divider
        val wrap = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        wrap.addView(View(ctx).apply {
            setBackgroundColor(0xFF1D1D1D.toInt())
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
        return wrap
    }

    private fun buildUpdateSection(ctx: android.content.Context, accent: Int): View {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()
        val internal = AppPrefs.getInstance().internal

        val section = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Status card matching Hero Card sharp AMOLED Metro aesthetic
        val statusCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), 0xFF262626.toInt())
            }
        }

        val statusTitleTv = TextView(ctx).apply {
            textSize = 15.5f
            typeface = WpMetroFonts.semibold(ctx)
            setTextColor(Color.WHITE)
        }
        val statusSubTv = TextView(ctx).apply {
            textSize = 12.5f
            typeface = WpMetroFonts.regular(ctx)
            setTextColor(0xFF9A9A9A.toInt())
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(4), 0, 0)
        }
        val statusNotesTv = TextView(ctx).apply {
            textSize = 12f
            typeface = WpMetroFonts.regular(ctx)
            setTextColor(0xFFBDBDBD.toInt())
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(8), 0, 0)
            visibility = View.GONE
        }

        var currentDownloadUrl = WpUpdateChecker.RELEASES_WEB_URL
        val downloadBtn = WpMetroViews.button(ctx, "前往 GitHub 下载 ↗", filled = true, accent = accent) {
            openUrl(currentDownloadUrl)
        }.apply {
            visibility = View.GONE
        }

        val fallbackBrowserBtn = WpMetroViews.button(
            ctx,
            "在浏览器打开 Releases 页面 ↗",
            filled = false,
            accent = accent
        ) {
            openUrl(WpUpdateChecker.RELEASES_WEB_URL)
        }.apply {
            visibility = View.GONE
        }

        statusCard.addView(statusTitleTv)
        statusCard.addView(statusSubTv)
        statusCard.addView(statusNotesTv)
        statusCard.addView(downloadBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(10)
        })
        statusCard.addView(fallbackBrowserBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(10)
        })

        section.addView(statusCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(10)
        })

        fun formatLastCheckText(): String {
            val ts = WpUpdateChecker.lastCheckTimeMs()
            return if (ts > 0L) "上次检查：${formatDateTime(ts)}" else "尚未检查更新"
        }

        fun renderIdleState() {
            fallbackBrowserBtn.visibility = View.GONE
            val cached = WpUpdateChecker.getCachedUpdate()
            if (cached != null) {
                currentDownloadUrl = cached.htmlUrl
                statusTitleTv.text = "发现新版本 ${cached.tagName}"
                statusTitleTv.setTextColor(accent)
                statusSubTv.text = "当前版本 ${WpUpdateChecker.currentVersion()} · ${formatLastCheckText()}"
                if (cached.body.isNotBlank()) {
                    statusNotesTv.text = cached.body
                    statusNotesTv.visibility = View.VISIBLE
                } else {
                    statusNotesTv.visibility = View.GONE
                }
                downloadBtn.text = "前往 GitHub 下载 (${cached.tagName}) ↗"
                downloadBtn.visibility = View.VISIBLE
            } else {
                statusTitleTv.text = if (WpUpdateChecker.lastCheckTimeMs() > 0L) {
                    "当前已是最新版本（${WpUpdateChecker.currentVersion()}）"
                } else {
                    "当前版本 ${WpUpdateChecker.currentVersion()}"
                }
                statusTitleTv.setTextColor(Color.WHITE)
                statusSubTv.text = formatLastCheckText()
                statusNotesTv.visibility = View.GONE
                downloadBtn.visibility = View.GONE
            }
        }
        renderIdleState()

        var isChecking = false
        lateinit var checkBtn: TextView
        checkBtn = WpMetroViews.button(ctx, "立即检查更新", filled = false, accent = accent) {
            if (isChecking) return@button
            isChecking = true
            checkBtn.isEnabled = false
            checkBtn.alpha = 0.6f
            checkBtn.text = "正在检查更新…"
            statusTitleTv.text = "正在连接 GitHub Releases…"
            statusTitleTv.setTextColor(accent)
            statusSubTv.text = "仅发起单向版本查询请求，不上传任何个人或输入数据"
            statusNotesTv.visibility = View.GONE
            downloadBtn.visibility = View.GONE
            fallbackBrowserBtn.visibility = View.GONE

            viewLifecycleOwner.lifecycleScope.launch {
                val result = WpUpdateChecker.checkNow(ctx, isManual = true)
                if (!isAdded) return@launch
                isChecking = false
                checkBtn.isEnabled = true
                checkBtn.alpha = 1f
                checkBtn.text = "立即检查更新"

                when (result) {
                    is WpUpdateChecker.CheckResult.UpdateAvailable -> {
                        renderIdleState()
                    }
                    is WpUpdateChecker.CheckResult.UpToDate -> {
                        statusTitleTv.text = "当前已是最新版本（${result.currentVersion}）"
                        statusTitleTv.setTextColor(Color.WHITE)
                        val latestHint = result.latestTag?.let { " · 远端最新 $it" } ?: ""
                        statusSubTv.text = "${formatLastCheckText()}$latestHint"
                        statusNotesTv.visibility = View.GONE
                        downloadBtn.visibility = View.GONE
                        fallbackBrowserBtn.visibility = View.GONE
                    }
                    is WpUpdateChecker.CheckResult.Error -> {
                        statusTitleTv.text = "检查更新失败"
                        statusTitleTv.setTextColor(0xFFFF7A7A.toInt())
                        statusSubTv.text = "${result.message}\n${formatLastCheckText()}"
                        statusNotesTv.visibility = View.GONE
                        downloadBtn.visibility = View.GONE
                        fallbackBrowserBtn.visibility = View.VISIBLE
                    }
                }
            }
        }
        section.addView(checkBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(8)
        })

        // Toggle 1: 48-hour automatic check via OS JobScheduler (zero background residency)
        val (autoCheckRow, _) = WpMetroViews.toggleRow(
            context = ctx,
            title = "每 48 小时自动检查更新",
            summary = "交由系统 JobScheduler 每 48 小时按需调度，不增加后台驻留；仅访问 GitHub Releases",
            initial = internal.wpAutoCheckUpdate.getValue(),
            accent = accent
        ) { enabled ->
            internal.wpAutoCheckUpdate.setValue(enabled)
            WpUpdateChecker.syncSchedule(ctx)
        }
        section.addView(autoCheckRow)

        // Toggle 2: Low-priority system notification
        val (notifyRow, _) = WpMetroViews.toggleRow(
            context = ctx,
            title = "新版本低优先级通知",
            summary = "自动检查发现新版本时，通过系统低优先级渠道静默提醒（无声无震动，可随时关闭）",
            initial = internal.wpUpdateNotification.getValue(),
            accent = accent
        ) { enabled ->
            internal.wpUpdateNotification.setValue(enabled)
            if (!enabled) {
                WpUpdateChecker.cancelUpdateNotification(ctx)
            } else {
                WpUpdateChecker.ensureNotificationChannel(ctx)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !WpUpdateChecker.hasNotificationPermission(ctx)
                ) {
                    requestNotifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        section.addView(notifyRow)

        // System notification channel link (Android 8.0+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelLink = TextView(ctx).apply {
                text = "管理「软件更新」系统通知渠道 ↗"
                textSize = 13f
                typeface = WpMetroFonts.regular(ctx)
                setTextColor(accent)
                setPadding(0, dp(4), 0, dp(6))
                setOnClickListener { WpUpdateChecker.openNotificationChannelSettings(ctx) }
            }
            section.addView(channelLink)
        }

        return section
    }

    private fun openUrl(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }
}
