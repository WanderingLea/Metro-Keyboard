# Changelog

## v0.4.0-rc.17 (Release Candidate)

### Changes since v0.4.0-rc.16
- **Tuned Default Arrow Geometry & Stage-2 Threshold** (`AppPrefs`, `JoystickTuningActivity`):
  - Default ring distance remains `40 dp`; default stage-2 double-arrow extra threshold changed from `18 dp` to `+9 dp`.
  - Default arrow size changed from `12 dp` to `15 dp`, stroke width from `2.7 dp` to `1.0 dp`, and corner radius from `1.2 dp` to `0.0 dp` (sharp).
  - Updated both `AppPrefs` defaults and the Tuning page's Reset (`恢复默认`) button so they stay consistent. Applies to fresh installs and Reset; previously saved slider values are left untouched.
- **README Updates**:
  - Cleaned up the redundant standalone contributor entry in the Developers list (already covered by 橘皮糖).
  - Added a prominent top callout linking the companion sticker plugin repository [WanderingLea/emotelib-mkaddon](https://github.com/WanderingLea/emotelib-mkaddon).

## v0.4.0-rc.16 (Release Candidate)

### Changes since v0.4.0-rc.15
- **Fix C3 Converted Sticker Desaturation and Color Banding (`StaticStickerGif`)**:
  - Replaced the fixed 6×6×6 color cube + grey-ramp quantizer (which forced any pixel with channel spread < 17 into pure grey) with a median-cut adaptive palette (up to 255 colors fitted to the image's own histogram centroids) plus Floyd–Steinberg error-diffusion dithering. Pastel/skin tones and gradients now keep their chroma instead of collapsing to black-and-white.
  - Images with ≤255 distinct opaque colors continue to use exact lossless palette storage without dithering.
  - Verified lossless index round-trips across both Java ImageIO and Pillow decoders, including LZW dictionary full-table resets.
- **Keep Native Resolution for HD Stickers (`QqTrialProvider`)**:
  - Raised the pixel budget from 1,000,000 to 4,194,304 (max side 2048, matching the raised encoder limit) so 1024×1024 and 1080×1080 stickers are no longer halved to 512×512 / 540×540.
  - Oversized images are decoded with `inScaled = false` (using `inSampleSize` only when it never undershoots target size) and scaled with bilinear filtering (`Bitmap.createScaledBitmap`) instead of integer subsampling.
- **Remove C3 Send-Success Toast (`WpPluginStickerWindow`)**:
  - Removed the `C3 · 已提交请求，请核对 QQ` / `C3 · Request dispatched, check QQ` Toast after a successful C3 dispatch. The failure Toast is retained for diagnostics.

## v0.4.0-rc.15 (Release Candidate)

### Changes since v0.4.0-rc.14
- **C3 Penguin Toggle — Always Visible & Default On** (`WpPluginStickerWindow`):
  - The penguin icon (C3 mode) in the sticker gallery toolbar is now shown regardless of the foreground app / input editor, instead of only inside QQ, and starts **enabled by default**.
  - C3 no longer auto-cancels after sending a sticker. Only tapping the penguin button itself toggles C3 off or back on; switching input fields, detaching the window, or toggling paste mode no longer resets it.
  - Removed all Toast prompts triggered by turning C3 on or off.
- **QQ Sticker Direct Send & Dual Package Builds** (referencing [SuzuEmojy](https://github.com/IxinorTyan/SuzuEmojy_Android)):
  - Referenced SuzuEmojy's private command submission approach (`Bundle` with `EXP_PATH_URI` plus `performPrivateCommand("com.sogou.inputmethod.exp.commit", data)` inside `beginBatchEdit()`/`endBatchEdit()`), and implemented QQ sticker direct send in the **`com.tencent.qqpinyin.metro`** package-name version.
  - Added `QqTrialProvider` (`${applicationId}.sticker.provider`) and `StaticStickerGif`: static PNG/JPEG images are converted to single-frame GIFs, native GIFs are copied as-is, and QQ receives a 60-second read-only URI grant. Usage frequency is recorded only when QQ actually opens the file.
  - Added `appApplicationId` Gradle property (`applicationId` defaults to `org.metrokeyboard.android`). Releases publish two `arm64-v8a` APKs signed with the same release key: `org.metrokeyboard.android` and `com.tencent.qqpinyin.metro`.

## v0.4.0-rc.8 (Release Candidate)

### Changes since v0.4.0-rc.7
- **Numpad Scrollable Symbol Strip Seam Alignment (`NumberKeyboard`)**:
  - Replaced `ConstraintLayout` margins on the left scrollable symbol strip with a zero-margin `0.18 × 0.75` grid wrapper and inner margins matching the active theme's `keyHorizontalMargin` / `keyVerticalMargin` (portrait & landscape) and `keyRadius`, while hiding the 3 underlying placeholder keys.
  - All four seams of the symbol strip now align pixel-for-pixel with `ABC` below and `1 / 4 / 7` on the right, using `theme.altKeyBackgroundColor` directly for identical tile appearance across themes.

## v0.4.0-rc.7 (Release Candidate)

### Changes since v0.4.0-rc.6
- **Unified Metro Floating Context Menus (`WpMetroPopupMenu`)**:
  - Replaced all system rounded `PopupMenu` instances across keyboard windows and settings with a unified `0dp` sharp-cornered Metro flyout featuring crisp borders, hairline dividers, wireframe icons, destructive-action highlighting, edge-safe horizontal margin, and non-focus-stealing IME presentation (`INPUT_METHOD_NOT_NEEDED`).
  - Covers clipboard item long-press menu, clipboard delete-all confirmation menu, candidate long-press action menu, `...` status-area Fcitx5 submenus, and overridden quick-phrase action menu.
- **Unified In-Keyboard Dialogs, Clipboard Editor & Global Dialog/Menu Themes**:
  - Added `WpMetroDialog` and migrated the in-keyboard Input Method Picker (`InputMethodPickerDialog` with Metro accent bar & square radio indicators) and Add-More-Input-Methods prompt off raw platform Material dialogs.
  - Restyled `ClipboardEditActivity` (`编辑剪贴板`) with sharp AMOLED Metro framing, accent-focused input border, and rectangular Metro buttons; added matching `1dp` border to key long-press icon strips (`PopupMenuUi`).
  - Upgraded `Theme.WpMetroDialog`, `WpMetroPopupMenuStyle`, and `Theme.InputViewTheme` so all AppCompat/platform `AlertDialog`s and overflow menus across settings share `0dp` corners, `#2A2A2A` dividers, and sharp Metro button bars.

## v0.4.0-rc.6 (Release Candidate)

### Changes since v0.4.0-rc.5
- **Dedicated Chinese Full-Width Punctuation Tab (`符号 → 中`)**:
  - Added a dedicated Chinese full-width punctuation tab (`symbol_cn_punctuation.xml`) with 76 commonly used Chinese punctuation marks (`，。、；：？！……——·“”‘’《》〈〉「」『』（）【】` etc.), placed first in Chinese locale and second in English locale.
  - Enabled proportional auto-scaling (`autoScale = true`) on high-density symbol cells so two-character marks (`……`, `——`, `！？`) display without clipping.
- **Clean A-Island Kaomoji Bank & Representative Kaomoji Tabs**:
  - Replaced polluted full-width backtick (`｀`) kaomoji entries with clean half-width `` ` `` entries across all 10 emotion categories and merged deduplicated extras.
  - Replaced text category labels in the kaomoji tab bar with representative kaomoji (`( ﾟ∀ﾟ)`, `( ^ω^)`, `( ﾟдﾟ)`, `( `д´)`, `( TдT)`, `( ´_ゝ`)`, `|∀ﾟ)`, `(`ε´ )`, `⊂彡☆))д´)`, `┃電柱┃`), and fixed the active tab accent underline under scrollable `WRAP_CONTENT` tabs.
- **Numpad Scrollable Symbol Strip Color Harmony**:
  - Updated the left scrollable symbol roller background in `NumberKeyboard` to match the theme's function-key composite surface (`#4C4C4C` on W10M Dark, `#C6C6C6` on W10M Light) with subtle translucent hairline dividers.
- **Unified CN / EN Settings Tabs & Handwriting Default Off**:
  - Added a `中文（拼音） | 英文` 2-tab switcher directly inside **输入与手势** reading and writing Fcitx5 `pinyin` and `keyboard-us` configs directly (including 18-item Fuzzy Pinyin, Cloud Pinyin, Chttrans, Chinese punctuation mapping, and English typing options), removing the duplicate per-IM entry from **拼音与词库** while retaining `Fcitx5 输入法列表` under **Fcitx5 设置** for third-party engine plugins.
  - Changed direct keyboard handwriting (`wpKeyboardHandwriting`) to **off by default** (with a one-time migration reset on upgrade; can still be turned on anytime in settings).
- **W10M Wireframe Toolbar/Clipboard Icons, Metro Clipboard Big-Bang (`拆词`) & One-Handed Mode**:
  - Refined toolbar and clipboard iconography toward Windows 10 Mobile Segoe MDL2 wireframe styling (keyboard dismiss, microphone, pin, paste, split/tokenize, one-handed, expand, and dock left/right).
  - Updated the top-bar clipboard paste suggestion to a left-aligned full-width W10M strip with accent press feedback and Metro tilt; refreshed the clipboard history drawer with sharp `0dp` bordered Metro cards and pinned accent bars.
  - Added **Big-Bang word segmentation (`拆词`)** at the top of the clipboard item long-press menu (`按词 | 按字` ICU Chinese segmentation preserving URLs/emails, tap-to-select chips, commit / copy / edit).
  - Added **W10M One-Handed Mode** (`单手模式`, accessible from the `...` secondary menu and **外观与排版 → 尺寸与边距**): docks the keyboard left or right with a dimmed `OneHandedGutter` holding vertically centered full-width restore and left/right dock toggle buttons.

## v0.4.0-rc.5 (Release Candidate)

### Changes since v0.4.0-rc.4
- **Pinyin-less Rime `.dict.yaml` Support (`tencent.dict.yaml`)**:
  - Updated `RimeYamlDictionary` to detect YAML headers with `columns: [text, weight]` (and per-row pinyin-less entries) and automatically annotate pinyin from the built-in `sc.dict` + `extb.dict` primary single-character table (42,808 chars, lazily cached with zero APK overhead) before passing through the mandatory `DictWeightNormalizer` admission pipeline (`GENERAL [-0.8, 0.0]`).
  - Fixes installation failure on **雾凇拼音 · 腾讯语料大词库 (`tencent.dict.yaml`)**.
- **Dictionary Hub UI Polish (`WpOnlineDictActivity`)**:
  - Shortened top action buttons to single-line `检查更新` and `导入词库`, and updated the toggle to `自动检查更新` (`每周 仅WiFi`).
  - Removed the redundant `启用此词库` title above the enable/disable switch on installed dictionary cards.
  - Placed file size (`文件大小`), local update date (`本地更新`), and remote update date (`远端更新`) on separate lines to prevent mid-date wrapping on narrow screens.

## v0.4.0-rc.4 (Release Candidate)

### Consolidated Changes since v0.3.0-rc.1
- **`.mkaddon` Functional Extension System & Dual-Track Plugin Hub (`插件管理`)**:
  - Added native **`.mkaddon` v1** zero-APK functional extension packages (`docs/MKADDON_SPEC.md`) with Android `ACTION_VIEW` / `ACTION_SEND` file association, pure-black AMOLED import confirmation (`WpAddonImportActivity`), content management & `.mkaddon` export (`WpAddonDetailActivity`), and internal `FileProvider` rich-media delivery (`InputConnectionCompat.commitContent` + system share fallback).
  - Supports two functional extension types strictly separated from sound/font/dict/kaomoji settings:
    - **`sticker_pack`**: multi-category PNG/WebP/GIF/JPG in-keyboard sticker grid (`WpPluginStickerWindow`, pure-white wireframe sticker icon `ic_wp_sticker_24`), local usage frequency ("常用") tab, local SAF folder-to-pack creation, per-image add/remove, and `.mkaddon` export.
    - **`action_panel`**: declarative 2-column in-keyboard tool grid (`WpPluginActionWindow`, `ic_wp_tool_24`) for dynamic templates (`{{date}}`, `{{time}}`, `{{uuid}}`, `{{clipboard}}`, `{{selection}}`), text transforms (`wrap`, `regex_replace`, `full_to_half`, case conversion, etc.), and URI actions.
  - Added dedicated top-level **Plugins** menu (`ic_wp_plugin_24`) managing `.mkaddon` packages, external MKP v1 apps (`docs/PLUGIN_PROTOCOL.md`), and upstream `fcitx5-android` C++ engine plugins (Rime, Anthy, Hangul, Chewing, Jyutping, ClearURLs, etc.) with Quick Toolbar & Secondary Menu placement controls.
- **Unified Dictionary Hub & Mandatory Tiered Weight Admission Pipeline**:
  - Fixed `IllegalFormatFlagsException` crash in `WpOnlineDictActivity.formatProgress()` triggered during dictionary downloads with `Content-Length`.
  - Merged `在线开源词库中心` and `本地拼音词库管理` into a single **词库管理与在线开源词库** hub with **`已安装`** as the first tab (enable/disable toggles, local `.dict`/`.scel`/`.txt`/`.dict.yaml` import, delete, and built-in dict listing).
  - Moved the top update block, search box, and category tabs into the main `ScrollView` so they scroll smoothly out of the way while browsing; added explicit **Local Update** and **Remote Update** dates (including GitHub Commits API fallback for raw files).
  - Added mandatory **Dictionary Weight Admission & Tiered Migration Pipeline (`DictWeightNormalizer`)** on all dictionary imports (`.dict`, `.scel`, `.txt`, `.dict.yaml`) plus automatic one-time repair for previously installed dictionaries: log-maps raw positive frequencies into `libime`'s safe negative cost band (`GENERAL [-0.8, 0.0]` vs `SPECIALIZED [-1.2, -0.35]`), eliminating extreme mis-segmentation and adjacent-key false corrections caused by raw Rime positive weights.
- **Settings Reorganization, Metro UI Unification & Interaction Fixes**:
  - Consolidated legacy `虚拟键盘` settings: removed 18 duplicate entries and migrated all 17 unique base settings into pure-black AMOLED native Metro controls under **外观与排版** and **输入与手势**; fixed upstream `SwitchCompat` width (`50dp`) to match `WpMetroToggle`.
  - Enforced **thumb-only dragging** on all `WpMetroSlider` and `SeekBar` controls so vertical scrolling never accidentally jumps slider values when touching empty tracks.
  - Renamed `输入、手势与手感` to **输入与手势** (merged Clipboard History), promoted **Fcitx5 设置** to top level, unified **添加自定义短语与表情** into 3 tabs (`自定义短语 | 颜文字 | Emoji`), trimmed redundant toggle copy (`（可选）`, `默认开启/关闭`), and updated About page with repository link and 鲤愚 GitHub link (`https://github.com/WanderingLea`).
  - Fixed `KawaiiBarComponent` `idleUi` lazy-initialization recursion OOM crash.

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
