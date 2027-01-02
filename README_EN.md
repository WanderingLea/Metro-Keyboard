<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Metro Keyboard" width="128" />

# Metro Keyboard

**A Windows Phone / Windows 10 Mobile styled Chinese & English keyboard for Android**

[中文（默认）](README.md) | **English**

[![Release](https://img.shields.io/github/v/release/WanderingLea/Metro-Keyboard?include_prereleases&style=flat-square&logo=github&label=Release&color=0078D7)](https://github.com/WanderingLea/Metro-Keyboard/releases)
[![Downloads](https://img.shields.io/github/downloads/WanderingLea/Metro-Keyboard/total?style=flat-square&logo=android&logoColor=white&label=Downloads&color=107C10)](https://github.com/WanderingLea/Metro-Keyboard/releases)
[![License](https://img.shields.io/github/license/WanderingLea/Metro-Keyboard?style=flat-square&logo=gnu&logoColor=white&label=License&color=2D2D2D)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%208%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#installation)

[![Co-developed with Google Gemini 4 Neon](https://img.shields.io/badge/Co--developed%20with-Google%20Gemini%204%20Neon-8E75B2?style=flat-square&logo=googlegemini&logoColor=white)](#license-community-policy--credits)
[![In Solidarity with MITNC-1.1 (Non-binding)](https://img.shields.io/badge/Solidarity-MITNC--1.1%20(Non--binding)-D83B01?style=flat-square&logo=github&logoColor=white)](https://github.com/the-shop/mitnc/releases/tag/v1.1)

</div>

---

The Windows Phone pointing stick comes to Android. Keep your thumb on the keyboard to move one character at a time, cross lines, or reposition a selection. Full Pinyin, Shuangpin and English suggestions work offline.

<table>
<tr><th>Nudge · one character</th><th>Push farther · fast repeat</th></tr>
<tr><td width="50%"><img src="docs/screenshots/precise.png" alt="Single arrow lit while nudging left" width="100%"></td><td width="50%"><img src="docs/screenshots/fast.png" alt="Double arrow while moving quickly to the right" width="100%"></td></tr>
</table>

Built on [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android).

> [!IMPORTANT]
> **Companion sticker plugin repository: [WanderingLea/emotelib-mkaddon](https://github.com/WanderingLea/emotelib-mkaddon) (EmoteLib for Metro Keyboard)**
> Sticker plugin (`.mkaddon`) downloads and updates are published there: [Get the latest plugin release](https://github.com/WanderingLea/emotelib-mkaddon/releases/latest). Requires Metro Keyboard `0.4.0-rc.13` or newer with MKAddon 3 support — download the package and import it in **Plugins (插件管理)**. No standalone app or floating window needed.

- **Current Version**: `0.4.0-rc.17` (Release Candidate)
- **Repository**: [WanderingLea/Metro-Keyboard](https://github.com/WanderingLea/Metro-Keyboard)
- **License**: **GNU GPL-3.0-or-later** ([LICENSE](LICENSE)) with a separate non-binding community policy ([AI_POLICY.md](AI_POLICY.md))
- **Package Name**: Releases ship in two package variants signed with the same release key: `org.metrokeyboard.android` (standard package) and `com.tencent.qqpinyin.metro` (QQ-targeted package). They can be installed side by side or updated in place (debug builds append `.debug`).
- **Developers / Contributors**: [WanderingLea (鲤愚)](https://github.com/WanderingLea), Google Gemini 4 Neon (谷同光), 橘皮糖 (OpenAI GPT 6.3 Astra), [MoonshotAI](https://github.com/MoonshotAI)

---

## Features

### 1. Virtual Cursor Pointing Stick
- **Two-Stage Cursor Movement**: Press and hold the pointing stick to reveal four stationary directional arrows. Drag toward an arrow for single-step cursor movement; drag past the outer threshold to display a double arrow for faster movement.
- **Edit Pinyin and move selections.** By default, move left or right within unconfirmed Pinyin and swipe up on Shift to split syllables. Enable “Move unconfirmed text with stick” to move the entire composition. You can also drag a selection across lines.
- **Double-Tap Action**: Double-tap the pointing stick to clear the current selection, or select all text when nothing is selected. Each cursor behavior can be toggled individually.
- **Live Visual Tuning**: Adjust anchor position (with key-corner snapping), touch radius, dot size, arrow size/stroke/outline/corner radius, ring distance, Stage-2 threshold, and animation duration directly over the real keyboard.
- **Haptics & Color**: Separate vibration feedback for hold, Stage-1 step, and Stage-2 fast movement. Dot color supports dynamic system accent, ThinkPad red, WP accent, or custom hex color.

Drag the dot on the live keyboard to a comfortable key intersection. Turn on corner snapping and try typing without leaving the calibration screen.

<table>
<tr><th>Live calibration</th><th>Cursor and selection</th><th>Dictionary manager</th></tr>
<tr><td width="33%"><img src="docs/screenshots/calibration.png" alt="Touch radius and snap points over the live keyboard" width="100%"></td><td width="33%"><img src="docs/screenshots/cursor.png" alt="Options for moving text and selections" width="100%"></td><td width="33%"><img src="docs/screenshots/dictionaries.png" alt="Search and install dictionaries by category" width="100%"></td></tr>
</table>

### 2. Layout, Numeric Keypad, Gestures & Handwriting
- **W10M Dark Layout, One-Handed Mode & 4-Key Intersection**: Bottom row `[&123 15%] [☺ 10%] [, 9%] [Space 32% centered] [. 9%] [↵ 25%]` keeps comma and period equal width, centers the spacebar, and places the default pointing stick `(25%, 75%)` directly on the `Z / X / ☺ / ,` 4-way seam. Supports W10M left/right docked one-handed mode with side gutter expand and swap buttons, and removes excess bottom gesture-bar padding on Android 15/16.
- **Dual-Mode 10-Key Numeric Keypad**: Tap `&123` to open the 10-key numeric keypad; swipe up on `&123` to open the special symbol picker. Defaults to the Windows 10 Mobile 1709 4×4 numeric layout (`1 2 3 ⌫ / 4 5 6 - / 7 8 9 ␣ / ABC 0 . ↵`), with an optional setting (**Scrollable Numpad Symbol Strip**) that replaces the left column with a vertically scrollable symbol roller.
- **Quick Gestures**: Choose a long press or an upward swipe on the spacebar to switch between Pinyin and English. Horizontal switching is also available in long-press mode. Swipe up on letter keys to enter the secondary digit or symbol shown on the keycap.
- **English Typing Assistants**: Includes sentence-start auto-capitalization (on by default), double-space to insert `". "` (on by default), auto-space after accepting an English word suggestion (on by default), and localized English touch calibration sentences.
- **Offline Chinese Handwriting (Optional, Off by Default)**: Bundles a compact ~1.13 MB stroke recognizer compiled from MakeMeAHanzi (9,574 simplified and traditional characters). Can be enabled in settings for direct handwriting over the letter area in Chinese mode without conflicting with the pointing stick or swipe-up symbols.
- **Touch Offset Calibration**: Guided touch calibration plus gradual live offset adaptation without shifting visual key positions.

### 3. Dictionaries, User Habit Export, Phrases & Picker

<table>
<tr><th>Kaomoji panel</th><th>Plugin manager</th></tr>
<tr><td width="50%"><img src="docs/screenshots/kaomoji.png" alt="Kaomoji grouped by expression" width="100%"></td><td width="50%"><img src="docs/screenshots/plugins.png" alt="Import a plugin, create a sticker pack from a folder or restore a full backup" width="100%"></td></tr>
</table>

Long-press a kaomoji to move or delete it. Hold and drag a tab to reorder categories. To turn your own images into a sticker pack, open **Plugins → Folder → Stickers**.

- **Offline Engines & Multi-Format Dictionary Import**: Powered by Fcitx5, libime, and OpenCC for Chinese Pinyin, Shuangpin, clipboard history, and English word hints (`en_dict.fscd`). Supports local import of Fcitx5 `.dict`, Sogou `.scel`, plain `.txt`, and **Rime / Rime-Ice / Wanxiang `.dict.yaml`** dictionaries.
- **Online Open-Source Dictionary Hub (On-Demand Download & Updates)**: Browse, search, and install 17 curated open-source GitHub dictionaries (Wikipedia, Wiktionary, Moegirl, CustomPinyinDictionary, Rime-Ice, and Wanxiang topic packs) directly inside the app, with lightweight `ETag` / GitHub Release update checking, one-tap Update All, and an optional weekly Wi-Fi-only `JobScheduler` update check (off by default, never auto-downloads large files).
- **Universal User Habit Export**: Exports your local learned dictionary and word-frequency history (`user.dict` + `user.history`) sorted by frequency to **Universal TSV**, **Rime `.dict.yaml`**, or **Fcitx5 `.txt`** for migration to other IMEs.
- **Custom Phrase Import / Export**: Auto-detects and imports/exports Fcitx5 native, Rime / Weasel (`custom_phrase.txt`), and iFlytek phrase formats with UTF-8 / GB18030 support.
- **Chinese Punctuation, Emoji/Kaomoji Picker & Clipboard Segmentation**: Includes a dedicated Chinese full-width punctuation tab, vertical scrolling Emoji (filtered via `Paint.hasGlyph()`) and representative-kaomoji-tabbed Kaomoji picker with favorites, plus a Metro clipboard drawer featuring top-bar quick paste, pinning, editing, and long-press in-keyboard word/character segmentation (Big-Bang).

### 4. Plugins, Settings, Fonts and Sounds

- **Plugins** imports `.mkaddon` files directly, with no separate APK. It also manages Fcitx5 engine plugins and external [MKP v1 apps](docs/PLUGIN_PROTOCOL.md).
- **Gallery data stays separate.** Export a v2 or v3 gallery plugin on its own, save personal data as `.mkdata`, or back up both as `.mkbackup`. Uninstalling the plugin keeps the gallery.
- **Unified Dark Metro Settings**: Organizes Metro controls and upstream Fcitx5 settings into Appearance & Layout, Input & Gestures (including Clipboard History and Typing Adaptation), Cursor & Pointing Stick, Pinyin & Dictionaries, Phrases & Expressions (with a unified 3-tab Custom Phrases / Kaomoji / Emoji manager), Fcitx5 Settings, Plugins, and About on pure-black AMOLED surfaces with 41 white wireframe vector icons. Full Chinese and English localization follows the system locale.
- **Open-Source Fonts & Sound Packs**: Ships with Microsoft's open-source [Selawik](https://github.com/microsoft/Selawik) (`SIL OFL 1.1`) and 6 recorded open-source mechanical/tick sound packs from [dusklinux/wayclick_soundpacks](https://github.com/dusklinux/wayclick_soundpacks). Users can also import local `.ttf` / `.otf` fonts and external `.zip` sound packs or single audio files.
- **Zero-Residency Update Checker**: Manual update checks in the About page plus 48-hour automatic checks scheduled via Android's native `JobScheduler` (no persistent background service, foreground notification, or boot receiver). Uses a dedicated low-priority silent notification channel (`IMPORTANCE_LOW`) and can be disabled independently. Network access is used solely for GitHub Releases queries and user-initiated online dictionary downloads; all typing remains offline.

---

## Building plugins with MKAddon 3

Starting with **0.4.0-rc.13**, plugins can reference the keyboard’s Metro components in `addon.json`. A quick-reply panel and a gallery can both use the same tab strip as the kaomoji panel. The manifest defines labels, button order and actions. The keyboard renders the controls and handles gestures.

| Interface | What it provides |
| --- | --- |
| `metro.actions@1` | A quick-action template for replies, dates, times and text transforms |
| `metro.gallery@1` | A gallery template with configurable columns, image order and frequency filters |
| `metro.tabs@1` | Shared tabs with optional long-press drag ordering |
| `metro.groups@1` | Controls to create and delete gallery groups and move images |
| `metro.preview@1` | Long-press image and animation previews with configurable taps and buttons |

Start with the [quick actions](docs/mkaddon/quick.json) or [gallery](docs/mkaddon/gallery.json) manifest. Choose your own ID and edit the contents. Run the following command from the repository root to package the quick actions example, then import the file in **Plugins**.

```sh
python docs/mkaddon/pack.py docs/mkaddon/quick.json Quick.mkaddon
```

Change component settings by updating only the plugin. New native capabilities require a keyboard update. v3 runs no third-party scripts. v1 and v2 packages remain supported. See the [component guide](docs/mkaddon/README.md) and [format specification](docs/MKADDON_SPEC.md).

## English Usage Notes

Metro Keyboard provides full English UI localization across its custom Metro settings screens and upstream Fcitx5 screens, along with offline English word hints (`en_dict.fscd`), auto-capitalization, double-space-to-period, auto-space after English word selection, long-press diacritics, swipe-up digits/symbols, and the pointing stick. Swipe/glide typing is not currently implemented.

---

## Installation

1. Download the APK matching your device architecture from [Releases](https://github.com/WanderingLea/Metro-Keyboard/releases) (`arm64-v8a` for most modern Android phones).
2. Open **System Settings → System → Languages & input → On-screen keyboard** and enable **Metro Keyboard**.
3. Switch to **Metro Keyboard** from the Android input method picker.

### Package Variants & QQ Sticker Direct Send

Referencing [SuzuEmojy](https://github.com/IxinorTyan/SuzuEmojy_Android), this release implements QQ sticker direct send in the build whose package name is **`com.tencent.qqpinyin.metro`**.

- **`com.tencent.qqpinyin.metro` (QQ-targeted package)**: Use this build for QQ sticker direct-send testing. Inside a QQ (`com.tencent.mobileqq`) chat with the penguin toggle on, tapping a sticker converts static PNG/JPEG to a single-frame GIF (native GIFs are copied as-is), grants a 60-second read-only URI permission through `com.tencent.qqpinyin.metro.sticker.provider`, and submits it via `EXP_PATH_URI` + `com.sogou.inputmethod.exp.commit` to the active `InputConnection`.
- **`org.metrokeyboard.android` (standard package)**: The original package name with the same C3 toggle behavior and standard feature set.
- **C3 penguin toggle behavior**: The penguin icon is always visible in the sticker gallery toolbar regardless of app or input field, and defaults to ON. It stays enabled after sending stickers and only changes state when you single-tap the penguin button itself, with no Toast prompts on enable, disable, or successful send. Outside QQ, tapping a sticker falls back to the normal commit/paste/share path. Static-to-GIF conversion uses an adaptive 255-color palette with Floyd–Steinberg dithering, and keeps full resolution for stickers like 1024×1024 / 1080×1080 (smooth scaling only above 2048px max side).

---

## Roadmap / TODO

Planned features and improvements grouped by area (no fixed delivery dates):

### Updates, Backup & CI
- [ ] **In-App Update Download & Install**: Download the matching-ABI APK directly inside the app, verify its SHA-256 checksum, and hand it off to the Android package installer without leaving for a browser.
- [ ] **All-in-One Config Backup & Migration**: Bundle Fcitx5 data together with Metro-specific preferences (pointing stick tuning, touch calibration offsets, custom kaomoji, imported font/sound mappings, and dictionary metadata) into a single exportable archive.
- [ ] **GitHub Actions Build Checks (CI)**: Automated compile checks for pull requests.

### Themes, Layout & Customization
- [ ] **Remaining Upstream Sub-Page Audit & UI Unification**: Audit remaining upstream preference screens (Clipboard Management, Candidates Window & Font Size, Fcitx5 Settings, etc.) for legacy controls, duplicate entries, and relocating dependent options such as preferred voice input.
- [ ] **Full Custom Theme Editor**: Custom background images (with blur and dim overlay), per-element key fill/opacity/border/corner radius, primary/secondary label and accent colors, additional light & Material You presets, and import/export sharing.
- [ ] **Floating & Split Layouts**: Extend the existing left/right docked one-handed mode with floating and split layouts for tablets and landscape mode.
- [ ] **Toolbar & Keycap Customization**: Reorderable quick toolbar actions, customizable long-press popup ordering, and finer candidate bar density controls.

### Input Features (Longer-Term)
- [ ] **Windows Phone Style Chinese T9 (12-Key Pinyin)**: Metro-styled 9-key Chinese Pinyin layout referencing W10M `Chs12Key` with a side scrollable syllable/symbol strip.
- [ ] **English Swipe / Glide Typing**: Optional glide typing isolated to English mode without conflicting with Chinese direct handwriting or swipe-up symbols.
- [ ] **Shuangpin Keycap Hints**: Optional display of Shuangpin finals on keycaps (Microsoft, Xiaohe, Ziranma, etc.) in place of secondary symbol labels.
- [ ] **Enhanced Offline Handwriting**: Smoother multi-character writing flow, customizable ink color/width, and pronunciation lookup hints for rare characters.

### Dictionaries, Clipboard & Device Compatibility
- [ ] **Custom Online Dictionary Subscriptions**: Allow adding user-supplied `.dict` or Rime `.dict.yaml` URLs alongside the built-in catalog under the same update checker.
- [ ] **Clipboard Grouping & Privacy Filters**: Pin protection, custom groups, verification code extraction, and password manager exclusion.
- [ ] **Device & ROM Polish**: Ongoing gesture-bar inset, high-refresh-rate animation, and linear haptic tuning across Android OEM skins (Nebula AIOS, HyperOS, ColorOS, OriginOS, OneUI, etc.).

---

## License, Community Policy & Credits

- **License**: Distributed under **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** — see [LICENSE](LICENSE).
- **Upstream**: Forked from [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android) (`LGPL-2.1-or-later`), converted to GPLv3 under LGPL-2.1 Sections 3 & 13. The verbatim upstream license is preserved at [licenses/LICENSE-LGPL-2.1.txt](licenses/LICENSE-LGPL-2.1.txt).
- **Bundled Assets**: Microsoft Selawik (`SIL OFL 1.1`), handwriting stroke data derived from [skishore/makemeahanzi](https://github.com/skishore/makemeahanzi) (`Arphic Public License` / `LGPL`), and recorded sound packs from [dusklinux/wayclick_soundpacks](https://github.com/dusklinux/wayclick_soundpacks) (`Tealios V2` under `GPL-3.0`). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full details.
- **AI contributions** — We review conduct and purpose under our [community policy](AI_POLICY.md), drawing on [MITNC-1.1](https://github.com/the-shop/mitnc/releases/tag/v1.1). Independent contributors may use temporary session inference with any provider. The [contribution guide](CONTRIBUTING.md) and [assistant guidance](CLAUDE.md) leave GPL rights unchanged.

> **Disclaimer**: This repository contains no proprietary Microsoft audio or font binaries. Windows, Windows Phone, and Segoe are trademarks of Microsoft Corporation. This project is an independent open-source project not affiliated with Microsoft.
