# Changelog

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
