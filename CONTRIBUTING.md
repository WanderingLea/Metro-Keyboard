# Contributing to Metro Keyboard / 参与贡献指南

Thank you for your interest in **Metro Keyboard**! Before opening an issue or Pull Request, please read the guidelines below.

## 1. License Compliance / 开源协议要求
- **Metro Keyboard** is distributed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** — see [LICENSE](LICENSE).
- Upstream files inherited from `fcitx5-android` retain their original `LGPL-2.1-or-later` copyright headers (verbatim copy preserved in [licenses/LICENSE-LGPL-2.1.txt](licenses/LICENSE-LGPL-2.1.txt)). Do **not** remove upstream copyright notices.
- All newly created original files for Metro Keyboard should carry `SPDX-License-Identifier: GPL-3.0-or-later`.
- **Zero Proprietary Assets**: Never commit proprietary Microsoft binaries, copyrighted system fonts (e.g., `segoeui*.ttf`), or copyrighted audio samples. Only clean-room code and verified open-source assets are permitted.

## 2. AI 辅助贡献 / AI-assisted contributions

请阅读 [AI 贡献与社区准则](AI_POLICY.md)。维护者参考 MITNC-1.1 的行为标准审查贡献，允许独立贡献者使用临时会话推理。请检查修改、确认提交权利并说明测试结果。工具品牌本身不影响准入。

Read the [AI contribution and community policy](AI_POLICY.md). Maintainers follow conduct-based principles drawn from MITNC-1.1. Independent contributors may use temporary session inference with any provider. Review changes, check your right to submit them and report your tests.

## 3. Coding & Design Expectations / 代码与视觉规范
- Follow the authentic Windows Phone / Windows 10 Mobile **Metro** design language: sharp `0dp` corners, AMOLED pure-black settings surfaces, monoline white vector icons, and snappy low-latency touch ergonomics.
- Keep commits focused, readable, and tested on a real Android device or emulator whenever UI/IME behavior changes.
