/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Metro Keyboard Contributors
 *
 * Pure-black AMOLED Metro confirmation screen triggered when opening any .mkaddon file
 * via system file managers, chat apps (ACTION_VIEW / ACTION_SEND), or the in-app picker.
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.plugin.MetroAddonManager
import kotlin.math.roundToInt

class WpAddonImportActivity : AppCompatActivity() {

    private var accent = 0
    private var targetUri: Uri? = null
    private var openedFromInsideApp = false
    private lateinit var bodyContainer: LinearLayout

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun tr(zh: String, en: String): String = WpL10n.t(this, zh, en)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        accent = WpMetroStyle.currentAccent()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        root.addView(WpMetroViews.pageHeader(
            this,
            "METRO KEYBOARD · .MKADDON",
            tr("导入功能扩展", "Import Add-on"),
            accent
        ) { finish() })

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(32))
        }
        scroll.addView(bodyContainer)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        openedFromInsideApp = intent?.getBooleanExtra(EXTRA_FROM_MANAGER, false) == true
        targetUri = extractUri(intent)
        val uri = targetUri
        if (uri == null) {
            renderError(tr("未收到有效的 .mkaddon 文件", "No valid .mkaddon file received"))
            return
        }
        renderLoading()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                MetroAddonManager.inspectAddonUri(this@WpAddonImportActivity, uri)
            }
            result.fold(
                onSuccess = { preview -> renderPreview(preview, uri) },
                onFailure = { err ->
                    renderError(err.message ?: tr("解析 .mkaddon 扩展包失败", "Failed to read .mkaddon package"))
                }
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun extractUri(intent: Intent?): Uri? {
        if (intent == null) return null
        intent.data?.let { return it }
        if (intent.action == Intent.ACTION_SEND) {
            val stream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (stream != null) return stream
        }
        intent.clipData?.let { clip ->
            if (clip.itemCount > 0) return clip.getItemAt(0).uri
        }
        return null
    }

    private fun renderLoading() {
        bodyContainer.removeAllViews()
        bodyContainer.addView(TextView(this).apply {
            text = tr("正在检查 .mkaddon 扩展包…", "Inspecting .mkaddon package...")
            textSize = 15f
            typeface = WpMetroFonts.regular(this@WpAddonImportActivity)
            setTextColor(0xFFA0A0A0.toInt())
            setPadding(0, dp(24), 0, dp(24))
        })
    }

    private fun renderError(message: String) {
        bodyContainer.removeAllViews()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF140A0A.toInt())
                setStroke(dp(1), 0xFFCC4444.toInt())
            }
        }
        card.addView(TextView(this).apply {
            text = tr("无法导入此文件", "Cannot Import File")
            textSize = 17f
            typeface = WpMetroFonts.semibold(this@WpAddonImportActivity)
            setTextColor(0xFFFF7777.toInt())
        })
        card.addView(TextView(this).apply {
            text = message
            textSize = 13.5f
            typeface = WpMetroFonts.regular(this@WpAddonImportActivity)
            setTextColor(0xFFD0D0D0.toInt())
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(8), 0, 0)
        })
        bodyContainer.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(20) })

        bodyContainer.addView(WpMetroViews.button(this, tr("关闭", "Close"), filled = false, accent = accent) {
            finish()
        })
    }

    private fun renderPreview(preview: MetroAddonManager.AddonPreview, uri: Uri) {
        bodyContainer.removeAllViews()

        val typeLabel = when (preview.type) {
            MetroAddonManager.TYPE_STICKER_PACK -> tr("表情包扩展 · .mkaddon", "Sticker Pack · .mkaddon")
            MetroAddonManager.TYPE_ACTION_PANEL -> tr("快捷工具扩展 · .mkaddon", "Action Panel · .mkaddon")
            else -> ".mkaddon"
        }

        // Metadata summary card
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF0C0C0C.toInt())
                setStroke(dp(1), accent)
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(this).apply {
            if (preview.iconBitmap != null) {
                setImageBitmap(preview.iconBitmap)
            } else {
                val res = if (preview.type == MetroAddonManager.TYPE_STICKER_PACK) {
                    R.drawable.ic_wp_sticker_24
                } else {
                    R.drawable.ic_wp_tool_24
                }
                setImageResource(res)
                setColorFilter(Color.WHITE)
            }
        }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(14) })

        val metaCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        metaCol.addView(TextView(this).apply {
            text = preview.name
            textSize = 20f
            typeface = WpMetroFonts.semibold(this@WpAddonImportActivity)
            setTextColor(Color.WHITE)
        })
        metaCol.addView(TextView(this).apply {
            text = typeLabel
            textSize = 12f
            typeface = WpMetroFonts.regular(this@WpAddonImportActivity)
            setTextColor(accent)
            setPadding(0, dp(2), 0, 0)
        })
        header.addView(metaCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(header)

        val metaParts = mutableListOf<String>()
        metaParts.add("v${preview.version}")
        if (preview.author.isNotBlank()) metaParts.add(preview.author)
        metaParts.add(
            if (preview.type == MetroAddonManager.TYPE_STICKER_PACK) {
                tr("${preview.itemCount} 张图片 · ${preview.categoryCount} 个分组", "${preview.itemCount} images · ${preview.categoryCount} group(s)")
            } else {
                tr("${preview.itemCount} 个快捷工具", "${preview.itemCount} action(s)")
            }
        )
        card.addView(TextView(this).apply {
            text = metaParts.joinToString("  ·  ")
            textSize = 12.5f
            typeface = WpMetroFonts.regular(this@WpAddonImportActivity)
            setTextColor(0xFF9A9A9A.toInt())
            setPadding(0, dp(10), 0, 0)
        })

        if (preview.description.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = preview.description
                textSize = 13.5f
                typeface = WpMetroFonts.regular(this@WpAddonImportActivity)
                setTextColor(0xFFD0D0D0.toInt())
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(0, dp(8), 0, 0)
            })
        }

        if (preview.library) {
            card.addView(TextView(this).apply {
                text = tr("独立图库插件 · 更新保留个人图片。仅导出插件时不含用户数据。",
                    "Library plugin · updates keep your images. Plugin exports exclude user data.")
                textSize = 12f
                setTextColor(0xFFBBBBBB.toInt())
                setPadding(0, dp(8), 0, 0)
            })
        }

        if (preview.existingVersion != null) {
            card.addView(TextView(this).apply {
                text = tr(
                    "已安装同 ID 扩展（v${preview.existingVersion}），确认后将覆盖更新为 v${preview.version}",
                    "Already installed (v${preview.existingVersion}); confirming updates to v${preview.version}"
                )
                textSize = 12f
                typeface = WpMetroFonts.regular(this@WpAddonImportActivity)
                setTextColor(0xFFFFCC66.toInt())
                setPadding(0, dp(10), 0, 0)
            })
        }

        bodyContainer.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(16) })

        // Content preview section
        if (preview.type == MetroAddonManager.TYPE_STICKER_PACK && preview.previewThumbs.isNotEmpty()) {
            bodyContainer.addView(WpMetroViews.sectionHeader(
                this, tr("内容预览", "Preview"), accent, topMarginDp = 4
            ))
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            preview.previewThumbs.forEachIndexed { idx, bmp ->
                val iv = ImageView(this).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setBackgroundColor(0xFF141414.toInt())
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                }
                row.addView(iv, LinearLayout.LayoutParams(0, dp(76), 1f).apply {
                    if (idx < preview.previewThumbs.lastIndex) marginEnd = dp(6)
                })
            }
            bodyContainer.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(20) })
        } else if (preview.type == MetroAddonManager.TYPE_ACTION_PANEL && preview.actionLabels.isNotEmpty()) {
            bodyContainer.addView(WpMetroViews.sectionHeader(
                this, tr("包含工具", "Included Tools"), accent, topMarginDp = 4
            ))
            preview.actionLabels.forEach { label ->
                bodyContainer.addView(TextView(this).apply {
                    text = "·  $label"
                    textSize = 14f
                    typeface = WpMetroFonts.regular(this@WpAddonImportActivity)
                    setTextColor(0xFFD8D8D8.toInt())
                    setPadding(0, dp(3), 0, dp(3))
                })
            }
            bodyContainer.addView(View(this), LinearLayout.LayoutParams(1, dp(16)))
        }

        // Action buttons
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val confirmBtn = WpMetroViews.button(
            this,
            if (preview.existingVersion != null) tr("确认更新", "Update") else tr("确认导入", "Import"),
            filled = true,
            accent = accent
        ) {
            doInstall(uri)
        }
        val cancelBtn = WpMetroViews.button(
            this,
            tr("取消", "Cancel"),
            filled = false,
            accent = accent
        ) {
            finish()
        }
        btnRow.addView(confirmBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        btnRow.addView(View(this), LinearLayout.LayoutParams(dp(10), 1))
        btnRow.addView(cancelBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bodyContainer.addView(btnRow)
    }

    private fun doInstall(uri: Uri) {
        bodyContainer.removeAllViews()
        bodyContainer.addView(TextView(this).apply {
            text = tr("正在导入扩展…", "Importing add-on...")
            textSize = 15f
            typeface = WpMetroFonts.regular(this@WpAddonImportActivity)
            setTextColor(0xFFA0A0A0.toInt())
            setPadding(0, dp(24), 0, dp(24))
        })

        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                MetroAddonManager.installAddonUri(this@WpAddonImportActivity, uri)
            }
            res.fold(
                onSuccess = { installed ->
                    Toast.makeText(
                        this@WpAddonImportActivity,
                        tr("已导入：${installed.name}", "Imported: ${installed.name}"),
                        Toast.LENGTH_SHORT
                    ).show()
                    if (installed.library != null) {
                        startActivity(Intent(this@WpAddonImportActivity, WpAddonDetailActivity::class.java)
                            .putExtra(WpAddonDetailActivity.EXTRA_ADDON_ID, installed.id))
                    } else if (!openedFromInsideApp) {
                        startActivity(Intent(this@WpAddonImportActivity, WpPluginManagerActivity::class.java))
                    }
                    setResult(RESULT_OK)
                    finish()
                },
                onFailure = { err ->
                    renderError(err.message ?: tr("导入失败", "Import failed"))
                }
            )
        }
    }

    companion object {
        const val EXTRA_FROM_MANAGER = "from_manager"
    }
}
