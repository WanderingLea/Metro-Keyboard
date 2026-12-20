# Changelog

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
