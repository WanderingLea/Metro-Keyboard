/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * AMOLED pure-black Windows Phone Metro manager for user-added custom kaomoji and emojis.
 */
package org.fcitx.fcitx5.android.input.wp

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import kotlin.math.roundToInt

class WpCustomPickerActivity : AppCompatActivity() {

    private var editingKaomoji = true
    private lateinit var tabKaomoji: TextView
    private lateinit var tabEmoji: TextView
    private lateinit var inputField: EditText
    private lateinit var listContainer: LinearLayout
    private lateinit var countHint: TextView
    private var accentColor: Int = WpAccent.Cyan.color

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        editingKaomoji = intent.getStringExtra(EXTRA_MODE) != MODE_EMOJI
        accentColor = ThemeManager.prefs.wpAccent.getValue().color

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(20), dp(36), dp(20), dp(20))
        }

        // WP Metro uppercase micro header + light large title
        root.addView(TextView(this).apply {
            text = "WINDOWS PHONE · CUSTOM PICKER"
            textSize = 11f
            setTextColor(accentColor)
            letterSpacing = 0.08f
        })
        root.addView(TextView(this).apply {
            text = WpL10n.t(this@WpCustomPickerActivity, "自定义颜文字与 Emoji", "Custom Kaomoji & Emoji")
            textSize = 26f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(0, dp(2), 0, dp(14))
        })

        // WP Pivot tabs (Kaomoji / Emoji)
        val pivotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(12))
        }
        tabKaomoji = TextView(this).apply {
            text = WpL10n.t(this@WpCustomPickerActivity, "颜文字", "Kaomoji")
            textSize = 20f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(0, dp(4), dp(22), dp(6))
            setOnClickListener {
                editingKaomoji = true
                refreshUi()
            }
        }
        tabEmoji = TextView(this).apply {
            text = "Emoji"
            textSize = 20f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(0, dp(4), dp(22), dp(6))
            setOnClickListener {
                editingKaomoji = false
                refreshUi()
            }
        }
        pivotRow.addView(tabKaomoji)
        pivotRow.addView(tabEmoji)
        root.addView(pivotRow)

        // Square Metro input box + solid accent add button
        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        inputField = EditText(this).apply {
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF777777.toInt())
            textSize = 16f
            isSingleLine = true
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(0xFF141414.toInt())
                setStroke(dp(2), 0xFF666666.toInt())
            }
        }
        addRow.addView(inputField, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(10)
        })

        val addBtn = Button(this).apply {
            text = WpL10n.t(this@WpCustomPickerActivity, "添加", "Add")
            setTextColor(Color.WHITE)
            setBackgroundColor(accentColor)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setOnClickListener {
                val raw = inputField.text?.toString().orEmpty()
                val ok = if (editingKaomoji) {
                    WpCustomPickerStore.addCustomKaomoji(this@WpCustomPickerActivity, raw)
                } else {
                    WpCustomPickerStore.addCustomEmoji(this@WpCustomPickerActivity, raw)
                }
                if (ok) {
                    inputField.setText("")
                    refreshUi()
                    Toast.makeText(
                        this@WpCustomPickerActivity,
                        WpL10n.t(this@WpCustomPickerActivity, "已添加到「★ 我的」分组", "Added to ★ Favorites"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        addRow.addView(addBtn)
        root.addView(addRow)

        countHint = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFF999999.toInt())
            setPadding(0, 0, 0, dp(10))
        }
        root.addView(countHint)

        val scroll = ScrollView(this)
        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(listContainer)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val closeBtn = Button(this).apply {
            text = WpL10n.t(this@WpCustomPickerActivity, "完成返回", "Done")
            setTextColor(Color.WHITE)
            setBackgroundColor(0xFF222222.toInt())
            setOnClickListener { finish() }
        }
        root.addView(closeBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        setContentView(root)
        refreshUi()
    }

    private fun refreshUi() {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).roundToInt()

        tabKaomoji.setTextColor(if (editingKaomoji) Color.WHITE else 0xFF666666.toInt())
        tabEmoji.setTextColor(if (!editingKaomoji) Color.WHITE else 0xFF666666.toInt())
        inputField.hint = if (editingKaomoji) {
            WpL10n.t(this, "输入或粘贴自定义颜文字（如 ᐕ)b）", "Enter or paste custom kaomoji (e.g. ᐕ)b)")
        } else {
            WpL10n.t(this, "输入或粘贴自定义 Emoji 或组合符号", "Enter or paste custom Emoji or symbols")
        }

        val items = if (editingKaomoji) {
            WpCustomPickerStore.getCustomKaomoji(this)
        } else {
            WpCustomPickerStore.getCustomEmojis(this)
        }
        countHint.text = WpL10n.t(
            this,
            "当前已收藏 ${items.size} 条（键盘内进入对应面板「★」分类即可一键输入）",
            "${items.size} saved (open the ★ tab in the keyboard picker to insert)"
        )

        listContainer.removeAllViews()
        if (items.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = WpL10n.t(this@WpCustomPickerActivity, "暂无自定义条目，请在上方输入后点击「添加」", "No custom items yet. Enter one above and tap Add.")
                textSize = 14f
                setTextColor(0xFF777777.toInt())
                setPadding(0, dp(24), 0, dp(24))
            })
            return
        }

        items.forEach { entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(0xFF141414.toInt())
                setPadding(dp(14), dp(12), dp(10), dp(12))
            }
            row.addView(TextView(this).apply {
                text = entry
                textSize = 18f
                setTextColor(Color.WHITE)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val del = TextView(this).apply {
                text = WpL10n.t(this@WpCustomPickerActivity, "删除", "Delete")
                textSize = 13f
                setTextColor(0xFFFF6666.toInt())
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setBackgroundColor(0xFF261212.toInt())
                setOnClickListener {
                    if (editingKaomoji) {
                        WpCustomPickerStore.removeCustomKaomoji(this@WpCustomPickerActivity, entry)
                    } else {
                        WpCustomPickerStore.removeCustomEmoji(this@WpCustomPickerActivity, entry)
                    }
                    refreshUi()
                }
            }
            row.addView(del)

            listContainer.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) })
        }
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_KAOMOJI = "kaomoji"
        const val MODE_EMOJI = "emoji"
    }
}
