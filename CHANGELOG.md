# Changelog

## v0.4.0-rc.3 (Release Candidate)

### Changes since v0.4.0-rc.2
- **Virtual Keyboard Settings Consolidation & Native Metro UI Migration**:
  - Audited the legacy `虚拟键盘` (`KeyboardSettingsFragment`) page: removed 18 duplicated entries and migrated all 17 unique base settings into their home Metro categories using pure-black AMOLED native Metro controls (`WpMetroToggle`, native sliders, choice dialogs, and Portrait/Landscape switchers).
  - **外观与排版 (`Appearance & Layout`)**: integrated key-press popup, keep letters uppercase, expand toolbar by default, password numeric row, independent Portrait/Landscape keyboard height & margin sliders, horizontal/expanded candidate styles, and expanded grid column count.
  - **输入与手势 (`Input & Gestures`)**: integrated expand keypress area, swipe space to move cursor, swipe symbol direction, long-press delay (`100–700 ms`), spacebar long-press behavior, reset keyboard on focus change, inline autofill suggestions, language switch key & behavior, and voice input button.
  - Redirected the quick-bar keyboard settings shortcut to **外观与排版** and cleaned up legacy duplicates in `KeyboardSettingsFragment`.
- **Upstream `SwitchCompat` Proportions Fix**:
  - Fixed `SwitchCompat` / `Switch` minimum track width (`switchMinWidth = 50dp`) in `WpMetroStyle` so switches in remaining upstream preference screens match `WpMetroToggle` (`50dp × 22dp`) instead of squishing into squares.

## v0.4.0-rc.2 (Hotfix)

### Changes since v0.4.0-rc.1
- **Fix OOM Crash in `KawaiiBarComponent` (`idleUi` Lazy Recursion)**:
  - Fixed a bug introduced in `v0.4.0-rc.1` where calling `refreshToolbarPlugins()` inside `KawaiiBarComponent.idleUi`'s `lazy` initializer recursively re-entered `getIdleUi()`, causing unbounded view allocation and `OutOfMemoryError` when initializing the toolbar or opening `VirtualKeyboard` settings.
- **Settings UI Decluttering**:
  - Removed redundant `（可选）`, `默认开启`, and `默认关闭` labels from toggle switches (including `普通打字按键振动`) and trimmed repetitive explanations across Sound & Haptics, Appearance, Input & Gestures, Cursor, Online Dictionaries, Plugins, and About so controls speak for themselves.
  - Aligned remaining sub-page labels in `KeyboardSettingsFragment` with **声音与触感**, **光标小红点**, and **输入自适应**.

## v0.4.0-rc.1 (Release Candidate)

### Changes since v0.3.0-rc.1
- **Dual-Track Plugin Architecture & Plugin Manager (`插件管理`)**:
  - Added a dedicated top-level **Plugins** menu with a pure-white wireframe plug icon (`ic_wp_plugin_24`) hosting two tracks:
    - **Metro Open Plugin Protocol (`MKP v1`)**: On-demand `ContentProvider` / manifest discovery for third-party apps (zero background residency), per-plugin enable/disable, keyboard placement selector (`Toolbar` / `More Menu` / `Hidden`), opt-in privacy toggle for keyword augmentation, plugin settings launcher, and an Official Curated Catalog reserving custom Metro wireframe icons for partner apps.
    - **Upstream Fcitx5 Engine Plugin Compatibility**: Extended `DataManager` and `<queries>` to load both Metro Keyboard plugins and standard upstream `org.fcitx.fcitx5.android.plugin.MANIFEST` engine APKs (Rime, Anthy, Hangul, Chewing, Jyutping, ClearURLs, etc.).
  - Added native rich-media insertion (`InputConnectionCompat.commitContent`) in `FcitxInputMethodService`, an in-keyboard AMOLED sticker/media panel (`WpPluginStickerWindow`) with `record_usage` & `fallback_send` callbacks, dynamic Quick Toolbar injection, and Secondary Menu (`StatusAreaWindow`) integration.
  - Added the MKP v1 developer specification and minimal Java `ContentProvider` reference example in `docs/PLUGIN_PROTOCOL.md`.
- **Settings Menu Reorganization, Wording Cleanup & Unified Custom Phrases/Emoji**:
  - Renamed `输入、手势与手感` to **输入与手势** (switched icon to `ic_wp_keyboard_24`), merged **剪贴板历史** into `输入与手势`, and promoted **Fcitx5 设置** to its own top-level menu.
  - Merged Custom Phrases, Custom Kaomoji, and Custom Emoji into a unified 3-tab screen **添加自定义短语与表情** (`自定义短语 | 颜文字 | Emoji`, retaining multi-format Fcitx5 / Rime / iFlytek import & export).
  - Simplified setting titles and removed parenthetical clutter: **主题**, **字体**, **声音与触感**, **输入自适应** (uncalibrated summary: `可主动校准，当前未进行校准`), and **在线开源词库中心**.
- **About Page Updates**:
  - Added a direct **GitHub 项目主页** entry below the app header card.
  - Removed developer role descriptions, added clickable X link (`https://x.com/Wandering_Lea`) under 鲤愚, and listed `Google Gemini 4 Neon` directly under 谷同光.

## v0.3.0-rc.1 (Release Candidate)

### Highlights
- **Bottom-Row 4-Key Intersection Alignment & `&123` Tap/Long-Press Swap**:
  - Rebalanced bottom row to `[&123 15%] [☺ 10%] [, 9%] [Space 32% centered] [. 9%] [↵ 25%]` so the default pointing stick at `(25%, 75%)` sits directly at the 4-way cross of `Z / X / ☺ / ,`, while keeping Comma & Period equal width and the Spacebar centered.
  - Swapped `&123` key action: single tap now opens the 10-key numeric keypad directly, while long-press opens the special symbol picker.
- **Dual-Mode 10-Key Numeric Keypad (Authentic W10M + Optional Scrollable Symbol Strip)**:
  - Updated the default 10-key numeric keypad to the 4×4 Windows 10 Mobile `FingerKB` numeric layout (`1 2 3 ⌫ / 4 5 6 - / 7 8 9 ␣ / ABC 0 . ↵`, long-press `ABC` for symbols).
  - Added optional toggle **Scrollable Numpad Symbol Strip** (`启用滑动条式小键盘符号输入`) switching to a 5-column layout with a vertically scrollable left symbol roller (`+ - * / , . = : ; ( ) % @ # ? ! _ ~ ￥ $`) separated by hairline dividers.
- **6-Category Settings Hub & Icon Cleanup**:
  - Split `拼音词库与短语` into two focused categories: **拼音与词库** and **短语与表情** (moved Custom Kaomoji & Emoji into `短语与表情`).
  - Removed the duplicate About entry from **剪贴板与系统** and created a dedicated wireframe `i` icon (`ic_wp_info_24`) for About to visually separate it from Clipboard & System (`ic_wp_clipboard_24`).
- **English Native-Speaker Experience & Full Bilingual UI**:
  - Localized all custom Metro settings pages, visual tuning, sound/font pickers, emoji/kaomoji emotion tabs, update checker, and About screen to follow system language (Chinese / English).
  - Added English **Sentence-Start Auto-Capitalization** (default on), **Double-Space to Period** (`". "`, default on), **Auto-Space after English Word Selection** (default on in native `androidkeyboard`), and localized English touch calibration sentences.
- **Dictionary Ecosystem Upgrade (Rime `.dict.yaml`, User Habit Export & Online Open-Source Dict Hub)**:
  - Added direct import for **Rime / Rime-Ice (雾凇) / Wanxiang (万象) `.dict.yaml`** dictionaries with Unicode tone-mark normalization (`ā → a`, `ǜ → v`) and auxiliary code stripping compiled via `libime`.
  - Added C++ JNI export for personal user dictionary & frequency history (`user.dict` + `user.history`) to **Universal TSV**, **Rime `.dict.yaml`**, or **Fcitx5 `.txt`** for cross-IME migration.
  - Added user-triggered **Online Open-Source Dictionary Hub** (`在线开源词库中心`, zero background residency) indexing 17 categorized open-source GitHub dictionaries (Wikipedia, Wiktionary, Moegirl, CustomPinyinDictionary, Rime-Ice, Wanxiang domain packs for places/people/medicine/science/poetry/dialects, etc.) with search, download/compile progress, uninstall, lightweight **HEAD / Release metadata update checking**, **one-tap Update All**, and an optional **weekly Wi-Fi-only `JobScheduler` check** (off by default).

## v0.2.0-rc.1 (Release Candidate)

### Highlights
- **Zero-Residency Built-in Update Checker (About Page)**:
  - Added manual "Check for Updates" card in the Metro About page querying GitHub Releases (`WanderingLea/Metro-Keyboard`) with SemVer + pre-release comparison and direct download link.
  - Delegated 48-hour periodic automatic checks strictly to Android's OS `JobScheduler` (`NETWORK_TYPE_ANY`, `interval=48h`, `flex=6h`) — zero resident background service, zero WakeLock, and zero boot receiver.
  - Added dedicated `IMPORTANCE_LOW` silent system notification channel (`软件更新`, no sound/vibration/heads-up) with independent switches to turn off automatic checks or update notifications at any time.
- **Direct Offline Chinese Handwriting on Pinyin Keyboard**:
  - Built-in compact 1.1 MB offline stroke recognizer powered by open-source **MakeMeAHanzi** (9,574 simplified & traditional characters, stroke-order & ±1 stroke tolerance, frequency tiering).
  - Conflict-free multi-dimensional touch arbitration in Chinese mode: isolates the pointing stick, bottom row, and vertical swipe-up symbols while allowing natural multi-stroke writing directly over the letter zone with a tap-vs-stroke-guarded pure-black Metro candidate bar and pause auto-commit/1-tap replacement.
- **Cursor, Composing & Selection Ergonomics**:
  - Composing cursor now trails after unconfirmed preedit text by default (configurable).
  - Pointing stick supports relocating active unconfirmed preedit text across the input field, relocating an entire selected text block together with the selection range, and double-tapping to deselect when text is selected (or select all when nothing is selected) — all individually toggleable in Cursor & Pointing Stick settings.
- **Unified AMOLED Metro Settings & 5-Category Consolidation**:
  - Reorganized the Settings Hub into 5 clean merged categories unifying custom Metro controls and upstream fcitx5 settings.
  - Unified upstream list/preference/theme screens with pure-black AMOLED surfaces, square accent FABs, Metro fonts, sharp switches/checkboxes, and flat accent tabs.
- **Real-Keyboard Live Previews, Grouped Legends & Balanced Bottom Row**:
  - Replaced synthetic preview views in both Pointing Stick Visual Tuning and Guided Touch Calibration with the real `TextKeyboard` directly underneath.
  - Organized visual tuning sliders into 4 clean groups with compact 18dp pure-white wireframe legend icons.
  - Equalized bottom-row Comma (`,`) and Period (`.`) widths (`0.10f` each) while keeping the Spacebar dead-center (`0.36f`).
- **Custom Phrase Import / Export & Kaomoji Reclassification**:
  - Added multi-format custom phrase import/export supporting **Fcitx5 native**, **Rime / Weasel (小狼毫 `custom_phrase.txt`)**, and **iFlytek (讯飞)** formats with automatic UTF-8 / UTF-16 / GB18030 detection.
  - Reclassified existing standard kaomoji strictly according to the 10-emotion taxonomy while preserving original standard characters untouched.

## v0.1.0-beta.2 (Pre-release / Beta)

### Highlights
- **Windows 10 Mobile 1709 (10.0.15254) Authentic Visual & Ergonomic Refinement**:
  - Updated W10M dark theme palette (`#1F1F1F` unified ground, `#333333` letter tiles, `#4C4C4C` lighter function tiles with pure-white glyphs, `#999999` secondary labels) and tightened vertical key spacing to 2dp.
  - Refined 48dp candidate bar, centered Spacebar with `< 拼音 >` label & top `=` gripper, `&123` top-left `···` corner dots, and dynamic Chinese composing `"确认"` Return key label.
  - Added Spacebar horizontal swipe direct language switching (alongside long-press switch, configurable in settings).
  - Enhanced Pointing Stick ergonomics: 300ms rapid-typing anti-mistouch guard, 1.65x press expansion, progressive Stage-1 acceleration ramp (while retaining Stage-2 double-arrow fast tier & tiered haptics), and crisp 2.7dp arrow/tether stroke.
  - Upgraded touch calibration with faster live adaptation and bullseye center-hit stability weighting.
- **Usability & Typing Feel Improvements**:
  - Enlarged toolbar icons for clearer visibility and easier tapping.
  - Eliminated sticky key feel (snappier popup dismissal, forgiving horizontal exit slop on letter keys, cached key geometry lookup, throttled calibration persistence).
  - Converted Emoji & Kaomoji picker to smooth vertical scrolling with a floating bottom-right Backspace button.
  - Wired adjustable candidate font size directly into candidate bar sizing and layout.
- **Licensing & Community Policy**:
  - Upgraded distribution license to **GNU GPL-3.0-or-later** (per upstream LGPL-2.1 Sections 3 & 13, 100% OSI Open Source compliant) while preserving verbatim upstream `licenses/LICENSE-LGPL-2.1.txt`.
  - Added standalone non-binding community policy and repository governance notices ([AI_POLICY.md](AI_POLICY.md), [CONTRIBUTING.md](CONTRIBUTING.md), [CLAUDE.md](CLAUDE.md)).

## v0.1.0-beta.1 (Pre-release / Beta)

### Highlights
- **Rebranded as Metro Keyboard** (`org.metrokeyboard.android`) with a frameless 3D Fluent Design keyboard launcher icon and 38 pure-white sharp Segoe MDL2-style wireframe internal icons.
- **Authentic Windows 10 Mobile Virtual Pointing Stick (小红点)**:
  - Radial burst animation with stationary 4-way arrows and outer double-arrow Stage-2 fast movement.
  - Full visual tuning (anchor snapping, touch radius, arrow size/stroke/corner/outline, ring distance, Stage-2 overshoot threshold, animation duration) with built-in live test box.
  - Quick double-tap to select all text; boosted linear-motor haptics for Stage-1 and Stage-2 acceleration.
- **Authentic W10M Layout & Gestures**:
  - Bottom row `[&123] [☺] [,] [ < 拼音 > ] [。] [↵]`, long-press Spacebar direct language switch, swipe-up fast symbol/digit input, optional Enter highlight (default off), and Android 15/16 bottom blank chin removal.
  - Chinese Pinyin finger-landing auto-calibration, clipboard history, custom phrases, full Emoji catalog, and 10-emotion A-Island kaomoji with custom user collections.
- **100% Open-Source Compliance & Custom Importers**:
  - Replaced proprietary Segoe UI fonts with Microsoft's open-source **Selawik** (`SIL OFL 1.1`) and added a **Custom Font Toggle & `.ttf/.otf` Importer** with live preview.
  - Removed proprietary W10M audio samples from the repository; ships with 6 open-source recorded sound packs (`Minimal Tick` default) and supports one-tap **`.zip` multi-cue sound pack import** (including directional joystick & accent picker cues) as well as single audio file import.
  - Added AMOLED pure-black Metro **About** screen with developer credits (**鲤愚**, **谷同光（Google Gemini 4 Neon）**) and full third-party license attribution.
