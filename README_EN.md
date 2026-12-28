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
[![Policy: No Claude / Anthropic](https://img.shields.io/badge/Policy-No%20Claude%20%2F%20Anthropic-C50F1F?style=flat-square&logo=anthropic&logoColor=white)](AI_POLICY.md)
[![In Solidarity with MITNC-1.1 (Non-binding)](https://img.shields.io/badge/Solidarity-MITNC--1.1%20(Non--binding)-D83B01?style=flat-square&logo=github&logoColor=white)](https://github.com/the-shop/mitnc/releases/tag/v1.1)

</div>

---

Metro Keyboard is a fork of [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android) that brings a Windows 10 Mobile styled layout, virtual cursor pointing stick, offline Chinese Pinyin & handwriting input, English keyboard with offline word hints, and a dark AMOLED Metro settings UI to Android.

- **Current Version**: `0.4.0-rc.11` (Release Candidate)
- **Repository**: [WanderingLea/Metro-Keyboard](https://github.com/WanderingLea/Metro-Keyboard)
- **License**: **GNU GPL-3.0-or-later** ([LICENSE](LICENSE)) with a separate non-binding community policy ([AI_POLICY.md](AI_POLICY.md))
- **Package Name**: `org.metrokeyboard.android` (debug builds use `org.metrokeyboard.android.debug` and can coexist with upstream fcitx5-android)
- **Developers**: [WanderingLea (鲤愚)](https://github.com/WanderingLea), Google Gemini 4 Neon (谷同光)
- **Code contributor**: OpenAI Codex

---

## Features

### 1. Virtual Cursor Pointing Stick
- **Two-Stage Cursor Movement**: Press and hold the pointing stick to reveal four stationary directional arrows. Drag toward an arrow for single-step cursor movement; drag past the outer threshold to display a double arrow for faster movement.
- **Composing & Selection Relocation**: During Pinyin composition, the cursor stays at the end of preedit text by default. Dragging the pointing stick can move unconfirmed preedit text or an active text selection block horizontally or across lines.
- **Double-Tap Action**: Double-tap the pointing stick to clear the current selection, or select all text when nothing is selected. Each cursor behavior can be toggled individually.
- **Live Visual Tuning**: Adjust anchor position (with key-corner snapping), touch radius, dot size, arrow size/stroke/outline/corner radius, ring distance, Stage-2 threshold, and animation duration directly over the real keyboard.
- **Haptics & Color**: Separate vibration feedback for hold, Stage-1 step, and Stage-2 fast movement. Dot color supports dynamic system accent, ThinkPad red, WP accent, or custom hex color.

### 2. Layout, Numeric Keypad, Gestures & Handwriting
- **W10M Dark Layout, One-Handed Mode & 4-Key Intersection**: Bottom row `[&123 15%] [☺ 10%] [, 9%] [Space 32% centered] [. 9%] [↵ 25%]` keeps comma and period equal width, centers the spacebar, and places the default pointing stick `(25%, 75%)` directly on the `Z / X / ☺ / ,` 4-way seam. Supports W10M left/right docked one-handed mode with side gutter expand and swap buttons, and removes excess bottom gesture-bar padding on Android 15/16.
- **Dual-Mode 10-Key Numeric Keypad**: Tap `&123` to open the 10-key numeric keypad; swipe up on `&123` to open the special symbol picker. Defaults to the Windows 10 Mobile 1709 4×4 numeric layout (`1 2 3 ⌫ / 4 5 6 - / 7 8 9 ␣ / ABC 0 . ↵`), with an optional setting (**Scrollable Numpad Symbol Strip**) that replaces the left column with a vertically scrollable symbol roller.
- **Quick Gestures**: Choose a long press or an upward swipe on the spacebar to switch between Pinyin and English. Horizontal switching is also available in long-press mode. Swipe up on letter keys to enter the secondary digit or symbol shown on the keycap.
- **English Typing Assistants**: Includes sentence-start auto-capitalization (on by default), double-space to insert `". "` (on by default), auto-space after accepting an English word suggestion (on by default), and localized English touch calibration sentences.
- **Offline Chinese Handwriting (Optional, Off by Default)**: Bundles a compact ~1.13 MB stroke recognizer compiled from MakeMeAHanzi (9,574 simplified and traditional characters). Can be enabled in settings for direct handwriting over the letter area in Chinese mode without conflicting with the pointing stick or swipe-up symbols.
- **Touch Offset Calibration**: Guided touch calibration plus gradual live offset adaptation without shifting visual key positions.

### 3. Dictionaries, User Habit Export, Phrases & Picker
- **Offline Engines & Multi-Format Dictionary Import**: Powered by Fcitx5, libime, and OpenCC for Chinese Pinyin, Shuangpin, clipboard history, and English word hints (`en_dict.fscd`). Supports local import of Fcitx5 `.dict`, Sogou `.scel`, plain `.txt`, and **Rime / Rime-Ice / Wanxiang `.dict.yaml`** dictionaries.
- **Online Open-Source Dictionary Hub (On-Demand Download & Updates)**: Browse, search, and install 17 curated open-source GitHub dictionaries (Wikipedia, Wiktionary, Moegirl, CustomPinyinDictionary, Rime-Ice, and Wanxiang topic packs) directly inside the app, with lightweight `ETag` / GitHub Release update checking, one-tap Update All, and an optional weekly Wi-Fi-only `JobScheduler` update check (off by default, never auto-downloads large files).
- **Universal User Habit Export**: Exports your local learned dictionary and word-frequency history (`user.dict` + `user.history`) sorted by frequency to **Universal TSV**, **Rime `.dict.yaml`**, or **Fcitx5 `.txt`** for migration to other IMEs.
- **Custom Phrase Import / Export**: Auto-detects and imports/exports Fcitx5 native, Rime / Weasel (`custom_phrase.txt`), and iFlytek phrase formats with UTF-8 / GB18030 support.
- **Chinese Punctuation, Emoji/Kaomoji Picker & Clipboard Segmentation**: Includes a dedicated Chinese full-width punctuation tab, vertical scrolling Emoji (filtered via `Paint.hasGlyph()`) and representative-kaomoji-tabbed Kaomoji picker with favorites, plus a Metro clipboard drawer featuring top-bar quick paste, pinning, editing, and long-press in-keyboard word/character segmentation (Big-Bang).

### 4. Plugins, Bilingual Settings, Fonts, Sound Packs & Update Checker
- **Dual-Track Functional Extensions (`.mkaddon` + Fcitx5 Engine Plugins)**: Dedicated top-level **Plugins** hub supporting zero-APK, launcher-free **`.mkaddon` functional packages** ([spec](docs/MKADDON_SPEC.md)) for in-keyboard sticker/GIF panels (`FileProvider` + `commitContent`) and declarative quick-action/text-transform panels (with folder-to-pack creation and `.mkaddon` export), alongside upstream `fcitx5-android` engine plugins (Rime, Anthy, Hangul, Chewing, Jyutping, ClearURLs, etc.) and external [MKP v1](docs/PLUGIN_PROTOCOL.md) apps.
- **Unified Dark Metro Settings**: Organizes Metro controls and upstream Fcitx5 settings into Appearance & Layout, Input & Gestures (including Clipboard History and Typing Adaptation), Cursor & Pointing Stick, Pinyin & Dictionaries, Phrases & Expressions (with a unified 3-tab Custom Phrases / Kaomoji / Emoji manager), Fcitx5 Settings, Plugins, and About on pure-black AMOLED surfaces with 41 white wireframe vector icons. Full Chinese and English localization follows the system locale.
- **Open-Source Fonts & Sound Packs**: Ships with Microsoft's open-source [Selawik](https://github.com/microsoft/Selawik) (`SIL OFL 1.1`) and 6 recorded open-source mechanical/tick sound packs from [dusklinux/wayclick_soundpacks](https://github.com/dusklinux/wayclick_soundpacks). Users can also import local `.ttf` / `.otf` fonts and external `.zip` sound packs or single audio files.
- **Zero-Residency Update Checker**: Manual update checks in the About page plus 48-hour automatic checks scheduled via Android's native `JobScheduler` (no persistent background service, foreground notification, or boot receiver). Uses a dedicated low-priority silent notification channel (`IMPORTANCE_LOW`) and can be disabled independently. Network access is used solely for GitHub Releases queries and user-initiated online dictionary downloads; all typing remains offline.

---

## English Usage Notes

Metro Keyboard provides full English UI localization across its custom Metro settings screens and upstream Fcitx5 screens, along with offline English word hints (`en_dict.fscd`), auto-capitalization, double-space-to-period, auto-space after English word selection, long-press diacritics, swipe-up digits/symbols, and the pointing stick. Swipe/glide typing is not currently implemented.

---

## Installation

1. Download the APK matching your device architecture from [Releases](https://github.com/WanderingLea/Metro-Keyboard/releases) (`arm64-v8a` for most modern Android phones).
2. Open **System Settings → System → Languages & input → On-screen keyboard** and enable **Metro Keyboard**.
3. Switch to **Metro Keyboard** from the Android input method picker.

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
- **Community Policy (Non-binding)**: See [AI_POLICY.md](AI_POLICY.md), [CONTRIBUTING.md](CONTRIBUTING.md), and [CLAUDE.md](CLAUDE.md). Maintainers do not accept contributions generated by Claude / Anthropic tools, express opposition to Anthropic / Claude reading, modifying, or training on this repository, and stand in solidarity with [MITNC-1.1 (MIT + No Capture)](https://github.com/the-shop/mitnc/releases/tag/v1.1) and its principle of reciprocal openness, opposing asymmetric restrictions on lawful public research and privileged-only access to frontier capabilities after training on public knowledge. These are non-binding community norms and author statements, not additional legal restrictions on GNU GPLv3.

> **Disclaimer**: This repository contains no proprietary Microsoft audio or font binaries. Windows, Windows Phone, and Segoe are trademarks of Microsoft Corporation. This project is an independent open-source project not affiliated with Microsoft.
