# Contributing to Metro Keyboard / 参与贡献指南

Thank you for your interest in **Metro Keyboard**! Before opening an issue or Pull Request, please read the guidelines below.

## 1. License Compliance / 开源协议要求
- **Metro Keyboard** is distributed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** — see [LICENSE](LICENSE).
- Upstream files inherited from `fcitx5-android` retain their original `LGPL-2.1-or-later` copyright headers (verbatim copy preserved in [licenses/LICENSE-LGPL-2.1.txt](licenses/LICENSE-LGPL-2.1.txt)). Do **not** remove upstream copyright notices.
- All newly created original files for Metro Keyboard should carry `SPDX-License-Identifier: GPL-3.0-or-later`.
- **Zero Proprietary Assets**: Never commit proprietary Microsoft binaries, copyrighted system fonts (e.g., `segoeui*.ttf`), or copyrighted audio samples. Only clean-room code and verified open-source assets are permitted.

## 2. AI Contribution Policy (Strictly Enforced for PRs) / AI 贡献准入政策
Please read [AI_POLICY.md](AI_POLICY.md) before submitting code:
- **No Anthropic / Claude PRs**: Pull Requests containing code, refactors, or documentation generated or edited by **Claude**, **Claude Code**, or other Anthropic tools **will not be accepted** and will be closed without merge.
- Maintainers enforce this rule strictly as part of repository PR acceptance criteria. (As clarified in [AI_POLICY.md](AI_POLICY.md), this contribution policy does not alter or restrict the standard GNU GPLv3 license.)

## 3. Coding & Design Expectations / 代码与视觉规范
- Follow the authentic Windows Phone / Windows 10 Mobile **Metro** design language: sharp `0dp` corners, AMOLED pure-black settings surfaces, monoline white vector icons, and snappy low-latency touch ergonomics.
- Keep commits focused, readable, and tested on a real Android device or emulator whenever UI/IME behavior changes.
