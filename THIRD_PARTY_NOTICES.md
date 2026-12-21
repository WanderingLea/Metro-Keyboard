# Third-Party Notices & Attributions

**Metro Keyboard** is distributed as a whole under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** ([LICENSE](LICENSE)), lawfully re-licensed from upstream `LGPL-2.1-or-later` components under LGPL-2.1 Sections 3 & 13 (verbatim upstream LGPL-2.1 license preserved at [licenses/LICENSE-LGPL-2.1.txt](licenses/LICENSE-LGPL-2.1.txt)). See also our non-binding community policy in [AI_POLICY.md](AI_POLICY.md).

Metro Keyboard stands on the shoulders of the following open-source projects, libraries, and community assets.

## 1. Core Input Method Engine & Framework
| Project | Repository | License | Usage in Metro Keyboard |
| --- | --- | --- | --- |
| **fcitx5-android** | https://github.com/fcitx5-android/fcitx5-android | LGPL-2.1-or-later | Android IME framework, JNI bridge, and base keyboard architecture |
| **Fcitx5** | https://github.com/fcitx/fcitx5 | LGPL-2.1-or-later | Core input method framework |
| **libime** | https://github.com/fcitx/libime | LGPL-2.1-or-later | Chinese Pinyin, Shuangpin, and table language model library |
| **fcitx5-chinese-addons** | https://github.com/fcitx/fcitx5-chinese-addons | LGPL-2.1-or-later | Pinyin, punctuation, quick phrases, chaizi, and Chinese addons |
| **fcitx5-lua** | https://github.com/fcitx/fcitx5-lua | LGPL-2.1-or-later | Lua addon loader & IME API support |
| **OpenCC** | https://github.com/BYVoid/OpenCC | Apache-2.0 | Simplified/Traditional Chinese conversion tables |

## 2. Fonts
| Asset | Repository | License | Usage |
| --- | --- | --- | --- |
| **Microsoft Selawik** (`selawik_light.ttf`, `selawik_regular.ttf`, `selawik_semibold.ttf`) | https://github.com/microsoft/Selawik | SIL Open Font License 1.1 | Default open-source Segoe UI metric-compatible typeface for Metro UI and virtual keyboard (`licenses/LICENSE-Selawik-OFL1.1.txt`) |

## 3. Open-Source Recorded Keyboard Audio Packs
All built-in sound presets (`app/src/main/assets/sounds/*`) are real recorded open-source audio samples converted to 44.1 kHz 16-bit mono PCM WAV:
| Asset | Repository | License | Packs Included |
| --- | --- | --- | --- |
| **wayclick_soundpacks** | https://github.com/dusklinux/wayclick_soundpacks | Community open-source; `tealios_v2` licensed under **GPL-3.0** | `minimal_tick`, `nk_cream`, `kailh_box_white`, `cherry_mx_brown_pbt`, `cherry_mx_red_pbt`, `tealios_v2` |

## 4. Handwriting, Dictionaries, Emoji & Kaomoji Data
- **MakeMeAHanzi (`mmah_strokes.bin`)**: https://github.com/skishore/makemeahanzi (`Arphic Public License` / `LGPL`, derived from Arphic UKai/UMing stroke medians) — compact offline stroke database covering 9,574 simplified and traditional Chinese characters for built-in direct handwriting recognition.
- **On-Demand Online Open-Source Dictionaries** (not bundled in APK; user-initiated downloads in **Online Open-Source Dictionary Hub**):
  - **fcitx5-pinyin-zhwiki** (`zhwiki` / `zhwiktionary`): https://github.com/felixonmars/fcitx5-pinyin-zhwiki (`CC-BY-SA-4.0`)
  - **fcitx5-pinyin-moegirl / mw2fcitx**: https://github.com/outloudvi/mw2fcitx (`CC-BY-NC-SA-3.0`)
  - **CustomPinyinDictionary**: https://github.com/wuhgit/CustomPinyinDictionary (`GPL-3.0`)
  - **rime-ice (雾凇拼音)**: https://github.com/iDvel/rime-ice (`GPL-3.0`)
  - **rime-wanxiang-data (万象拼音分类词库)**: https://github.com/amzxyz/rime_wanxiang (`CC-BY-4.0` / `GPL-3.0`)
- **Unicode Emoji / Google Noto Emoji**: https://github.com/googlefonts/noto-emoji (`Unicode License v3` / `Apache-2.0`) — standard grouped Emoji catalog filtered dynamically by device glyph support.
- **A-Island / X-Island Community Kaomoji Archive**: 10 emotion-categorized kaomoji collections curated from public community archives.

## 5. Android / Kotlin / Native Dependencies
A complete auto-generated SPDX inventory of all AndroidX, Kotlin, Room, Splitties, Timber, Material, Arrow, Flexbox, and native dependencies is embedded in the app via **AboutLibraries** and accessible at **Settings → 关于 Metro Keyboard → 查看全部第三方开源库许可证清单**.

## 6. Trademark Notice
Windows, Windows Phone, Windows 10 Mobile, and Segoe are trademarks of Microsoft Corporation. Metro Keyboard is an independent, non-commercial open-source tribute project and is not affiliated with or endorsed by Microsoft Corporation. No proprietary Microsoft audio or font binaries are distributed in this repository.
