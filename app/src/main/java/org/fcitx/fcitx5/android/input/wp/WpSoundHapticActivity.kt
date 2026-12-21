/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Dedicated AMOLED pure-black WP Metro settings screen for Sound & Haptics:
 * - Authentic recorded sound pack picker with per-row live preview play buttons & auto-play on select
 * - Custom local audio (.wav/.ogg/.mp3) import & volume MetroSlider
 * - Clear 3-tier haptic toggles (joystick detent, long-press popup, optional typing vibration)
 */
package org.fcitx.fcitx5.android.input.wp

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import kotlin.math.roundToInt

class WpSoundHapticActivity : AppCompatActivity() {

    private data class SoundPackMeta(
        val profile: WpSoundProfile,
        val titleZh: String,
        val titleEn: String,
        val subtitleZh: String,
        val subtitleEn: String
    )

    private val soundPacks = listOf(
        SoundPackMeta(
            WpSoundProfile.MinimalTick,
            "Minimal Tick（极简清脆 · 默认）",
            "Minimal Tick (Default)",
            "开源实录 · 极简短促的高频轻击，贴近轻快触屏打字手感",
            "Open-source recording · Crisp short tap for light touchscreen typing"
        ),
        SoundPackMeta(
            WpSoundProfile.NkCream,
            "NovelKeys Cream（麻将音）",
            "NovelKeys Cream",
            "开源实录 · 醇厚脆爽的 PBT 麻将音轴体",
            "Open-source recording · Deep clacky PBT linear switch sound"
        ),
        SoundPackMeta(
            WpSoundProfile.KailhBoxWhite,
            "Kailh Box White（凯华白轴）",
            "Kailh Box White",
            "开源实录 · 清脆利落的扭簧段落咔哒声",
            "Open-source recording · Crisp click-bar tactile sound"
        ),
        SoundPackMeta(
            WpSoundProfile.CherryMxBrown,
            "Cherry MX 茶轴 PBT",
            "Cherry MX Brown PBT",
            "开源实录 · 轻度段落感、柔和耐听",
            "Open-source recording · Mild tactile bump, soft and balanced"
        ),
        SoundPackMeta(
            WpSoundProfile.CherryMxRed,
            "Cherry MX 红轴 PBT",
            "Cherry MX Red PBT",
            "开源实录 · 顺滑轻盈的直上直下触底声",
            "Open-source recording · Light smooth linear bottom-out"
        ),
        SoundPackMeta(
            WpSoundProfile.TealiosV2,
            "Tealios V2（蒂芙尼轴）",
            "Tealios V2",
            "开源实录 · 干净紧致的高端线性轴手感",
            "Open-source recording · Clean tight linear switch sound"
        ),
        SoundPackMeta(
            WpSoundProfile.CustomFile,
            "本地自定义音效包 / 音频",
            "Custom Sound Pack / Audio",
            "支持导入 .zip 多音效包（含按键与四向摇杆）或单个 .wav / .ogg / .mp3",
            "Import a .zip multi-cue pack or a single .wav / .ogg / .mp3 file"
        ),
        SoundPackMeta(
            WpSoundProfile.SystemDefault,
            "Android 系统默认音效",
            "Android System Default",
            "跟随当前设备的系统内置按键音",
            "Use the device's built-in system key click sound"
        )
    )

    private val radioViews = HashMap<WpSoundProfile, View>()
    private lateinit var customStatusText: TextView
    private var accentColor: Int = WpAccent.Cyan.color
    private var zeroVolToastShown = false

    private fun playAudition(profile: WpSoundProfile, volumePercent: Int) {
        val am = getSystemService(AUDIO_SERVICE) as? AudioManager
        if (profile != WpSoundProfile.SystemDefault && am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            if (!zeroVolToastShown) {
                zeroVolToastShown = true
                Toast.makeText(
                    this,
                    WpL10n.t(this, "当前手机媒体音量为 0，请按音量+键调大后再试听", "Media volume is 0; raise volume to preview sounds"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            zeroVolToastShown = false
        }
        WpSoundEngine.preview(this, profile, volumePercent)
    }

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val imported = WpSoundEngine.importCustomSoundOrPack(this, uri)
        if (imported > 0) {
            val kbd = AppPrefs.getInstance().keyboard
            kbd.wpSoundProfile.setValue(WpSoundProfile.CustomFile)
            kbd.soundOnKeyPress.setValue(InputFeedbacks.InputFeedbackMode.Enabled)
            refreshSelection()
            playAudition(WpSoundProfile.CustomFile, kbd.soundOnKeyPressVolume.getValue())
            val msg = if (imported > 1) {
                WpL10n.t(this, "已导入外部音效包（共 $imported 枚音频）并启用", "Imported sound pack ($imported cues) & enabled")
            } else {
                WpL10n.t(this, "已导入自定义音频文件并启用", "Imported custom audio file & enabled")
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                this,
                WpL10n.t(this, "导入失败，请选择有效的 .zip 音效包或 .wav / .ogg / .mp3 音频", "Import failed. Select a valid .zip pack or .wav/.ogg/.mp3 file"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        WpSoundEngine.preloadAll(this)
        accentColor = WpMetroStyle.currentAccent()
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val kbd = AppPrefs.getInstance().keyboard
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).roundToInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        fun tr(zh: String, en: String) = WpL10n.t(this, zh, en)

        root.addView(WpMetroViews.pageHeader(this, "METRO KEYBOARD", tr("声音与触感", "Sound & Haptics"), accentColor) {
            finish()
        })

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK) }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(28))
        }

        // --- Section 1: Sound Master & Volume ---
        body.addView(WpMetroViews.sectionHeader(this, tr("按键声音", "Keypress Sound"), accentColor, topMarginDp = 8))

        val soundEnabledNow = kbd.soundOnKeyPress.getValue() != InputFeedbacks.InputFeedbackMode.Disabled
        val (soundToggleView, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("启用按键与摇杆音效", "Enable keyboard & pointing-stick sounds"),
            summary = tr("开启后打字、长按选符及小红点拖动都会播放真实采样音效", "Play recorded sounds on typing, popups and pointing-stick movement"),
            initial = soundEnabledNow,
            accent = accentColor
        ) { on ->
            kbd.soundOnKeyPress.setValue(
                if (on) InputFeedbacks.InputFeedbackMode.Enabled else InputFeedbacks.InputFeedbackMode.Disabled
            )
            if (on) {
                playAudition(kbd.wpSoundProfile.getValue(), kbd.soundOnKeyPressVolume.getValue())
            }
        }
        body.addView(soundToggleView)

        val initVol = kbd.soundOnKeyPressVolume.getValue().let { if (it <= 0) 75 else it }
        val (volRow, _, _) = WpMetroViews.sliderRow(
            context = this,
            title = tr("按键音音量", "Sound volume"),
            minVal = 10,
            maxVal = 100,
            initialVal = initVol,
            unit = "%",
            accent = accentColor,
            onLiveChange = { kbd.soundOnKeyPressVolume.setValue(it) },
            onCommit = { v ->
                kbd.soundOnKeyPressVolume.setValue(v)
                playAudition(kbd.wpSoundProfile.getValue(), v)
            }
        )
        body.addView(volRow)

        // --- Section 2: Authentic Sound Packs with Play Preview ---
        body.addView(WpMetroViews.sectionHeader(this, tr("真实按键音效包（选中即试听）", "Recorded Sound Packs (Tap to Preview)"), accentColor, topMarginDp = 20))

        radioViews.clear()
        soundPacks.forEach { meta ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                background = WpMetroViews.pressHighlight(accentColor)
                setPadding(dp(2), dp(11), dp(2), dp(11))
                setOnClickListener {
                    kbd.wpSoundProfile.setValue(meta.profile)
                    if (kbd.soundOnKeyPress.getValue() == InputFeedbacks.InputFeedbackMode.Disabled) {
                        kbd.soundOnKeyPress.setValue(InputFeedbacks.InputFeedbackMode.Enabled)
                    }
                    refreshSelection()
                    playAudition(meta.profile, kbd.soundOnKeyPressVolume.getValue())
                }
            }
            WpMetroTilt.attach(row, maxTiltDeg = 2.8f, pressScale = 0.985f)

            val radio = View(this)
            radioViews[meta.profile] = radio
            row.addView(radio, LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(14)
            })

            val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            textCol.addView(TextView(this).apply {
                text = tr(meta.titleZh, meta.titleEn)
                textSize = 15.5f
                typeface = WpMetroFonts.regular(this@WpSoundHapticActivity)
                setTextColor(Color.WHITE)
            })
            textCol.addView(TextView(this).apply {
                text = tr(meta.subtitleZh, meta.subtitleEn)
                textSize = 12f
                typeface = WpMetroFonts.regular(this@WpSoundHapticActivity)
                setTextColor(0xFF8C8C8C.toInt())
                setPadding(0, dp(2), 0, 0)
            })
            row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            })

            // Explicit sharp square preview play button on every row
            val playBtn = TextView(this).apply {
                text = tr("▶ 试听", "▶ Play")
                textSize = 12.5f
                typeface = WpMetroFonts.semibold(this@WpSoundHapticActivity)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(0xFF141414.toInt())
                    setStroke(dp(1), accentColor)
                }
                WpMetroTilt.attach(this, maxTiltDeg = 6f, pressScale = 0.94f)
                setOnClickListener {
                    playAudition(meta.profile, kbd.soundOnKeyPressVolume.getValue())
                }
            }
            row.addView(playBtn)
            body.addView(row)
        }

        // Custom audio import block
        customStatusText = TextView(this).apply {
            textSize = 12.5f
            typeface = WpMetroFonts.regular(this@WpSoundHapticActivity)
            setTextColor(0xFF9A9A9A.toInt())
            setPadding(0, dp(10), 0, dp(8))
        }
        body.addView(customStatusText)

        val importBtn = WpMetroViews.button(
            context = this,
            text = tr("导入外部音效包 (.zip) 或单文件 (.wav / .ogg / .mp3)", "Import Sound Pack (.zip) or Audio (.wav / .ogg / .mp3)"),
            filled = false,
            accent = accentColor
        ) {
            pickAudio.launch(arrayOf("application/zip", "application/x-zip-compressed", "audio/*", "application/octet-stream"))
        }
        body.addView(importBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // --- Section 3: Tiered Haptics ---
        body.addView(WpMetroViews.sectionHeader(this, tr("分级振动反馈", "Tiered Haptic Feedback"), accentColor, topMarginDp = 26))

        val (joyHapticRow, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("小红点拖动段落振动", "Pointing-stick detent vibration"),
            summary = tr("默认开启 · 按住待命、慢速逐格、切入快速双箭头触发不同振动波形", "Default on · Distinct vibration cues for hold, step and fast Stage-2"),
            initial = kbd.wpJoystickHaptic.getValue(),
            accent = accentColor
        ) { on ->
            kbd.wpJoystickHaptic.setValue(on)
        }
        body.addView(joyHapticRow)

        val (lpHapticRow, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("长按呼出更多选项振动", "Long-press popup vibration"),
            summary = tr("默认开启 · 长按字母/符号键弹出扩展字符时振动提示", "Default on · Vibrates when long-pressing keys for extra characters"),
            initial = kbd.hapticOnLongPress.getValue(),
            accent = accentColor
        ) { on ->
            kbd.hapticOnLongPress.setValue(on)
        }
        body.addView(lpHapticRow)

        val typingHapticOn = kbd.hapticOnKeyPress.getValue() != InputFeedbacks.InputFeedbackMode.Disabled
        val (typingHapticRow, _) = WpMetroViews.toggleRow(
            context = this,
            title = tr("普通打字按键振动（可选）", "Keypress typing vibration (optional)"),
            summary = tr("默认关闭 · 每次敲击普通字母或功能键时触发振动", "Default off · Vibrates on regular key taps"),
            initial = typingHapticOn,
            accent = accentColor
        ) { on ->
            kbd.hapticOnKeyPress.setValue(
                if (on) InputFeedbacks.InputFeedbackMode.Enabled else InputFeedbacks.InputFeedbackMode.Disabled
            )
        }
        body.addView(typingHapticRow)

        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
        refreshSelection()
    }

    private fun refreshSelection() {
        val current = AppPrefs.getInstance().keyboard.wpSoundProfile.getValue()
        radioViews.forEach { (profile, view) ->
            view.background = WpMetroViews.radioMarkerDrawable(this, accentColor, profile == current)
        }
        val packCount = WpSoundEngine.customPackFileCount(this)
        customStatusText.text = when {
            packCount > 0 -> WpL10n.t(
                this,
                "当前已导入外部多音效包（含 $packCount 枚采样，含按键与摇杆音效；点击上方即可试听）",
                "Custom sound pack imported ($packCount audio cues; tap above to preview)"
            )
            WpSoundEngine.hasCustomSound(this) -> WpL10n.t(
                this,
                "当前已导入单个自定义音频文件（点击上方「本地自定义音效包 / 音频」试听）",
                "Single custom audio file imported (tap Custom Sound Pack above to preview)"
            )
            else -> WpL10n.t(
                this,
                "尚未导入外部音效包；可将自备的 .zip 音效包或单曲音频导入此项",
                "No custom sound imported yet; import a .zip pack or audio file here"
            )
        }
    }
}
