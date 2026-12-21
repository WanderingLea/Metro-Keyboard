<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Metro Keyboard" width="128" />

# Metro Keyboard

**Windows Phone / Windows 10 Mobile 风格的 Android 中文拼音输入法**

**中文（默认）** | [English](README_EN.md)

[![Release](https://img.shields.io/github/v/release/WanderingLea/Metro-Keyboard?include_prereleases&style=flat-square&logo=github&label=Release&color=0078D7)](https://github.com/WanderingLea/Metro-Keyboard/releases)
[![Downloads](https://img.shields.io/github/downloads/WanderingLea/Metro-Keyboard/total?style=flat-square&logo=android&logoColor=white&label=Downloads&color=107C10)](https://github.com/WanderingLea/Metro-Keyboard/releases)
[![License](https://img.shields.io/github/license/WanderingLea/Metro-Keyboard?style=flat-square&logo=gnu&logoColor=white&label=License&color=2D2D2D)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%208%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#安装与启用)

[![Co-developed with Google Gemini 4 Neon](https://img.shields.io/badge/Co--developed%20with-Google%20Gemini%204%20Neon-8E75B2?style=flat-square&logo=googlegemini&logoColor=white)](#开源协议社区政策与致谢)
[![Policy: No Claude / Anthropic](https://img.shields.io/badge/Policy-No%20Claude%20%2F%20Anthropic-C50F1F?style=flat-square&logo=anthropic&logoColor=white)](AI_POLICY.md)
[![In Solidarity with MITNC-1.0 (Non-binding)](https://img.shields.io/badge/Solidarity-MITNC--1.0%20(Non--binding)-D83B01?style=flat-square&logo=github&logoColor=white)](https://github.com/the-shop/mitnc)

</div>

---

Metro Keyboard 基于 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android) 二次开发，在 Android 上实现 Windows 10 Mobile 风格的键盘界面、虚拟光标小红点、离线中文拼音/手写输入以及深色 Metro 设置页。

- **当前版本**：`0.2.0-rc.1`（Release Candidate）
- **代码仓库**：[WanderingLea/Metro-Keyboard](https://github.com/WanderingLea/Metro-Keyboard)
- **开源协议**：**GNU GPL-3.0-or-later**（[LICENSE](LICENSE)），另附非法律约束的社区政策（[AI_POLICY.md](AI_POLICY.md)）
- **应用包名**：`org.metrokeyboard.android`（调试版为 `org.metrokeyboard.android.debug`，可与原版 fcitx5-android 共存）
- **开发者**：[鲤愚 (WanderingLea)](https://github.com/WanderingLea)、谷同光（Google Gemini 4 Neon）

---

## 主要功能

### 1. 虚拟光标小红点（Pointing Stick）
- **两段式光标移动**：按住小红点呼出固定四向箭头；向任意方向轻拖进行单格移动，越过外侧阈值后出现双箭头进入快速移动。
- **预输入与选区拖动**：拼音预输入时光标默认保持在预输入内容末尾；拖动小红点可连同光标一起移动未确认的预输入内容或已选中的文本块（支持跨行移动）。
- **双击操作**：已选中文本时双击小红点取消选择，未选中时双击全选输入框内容。以上光标与选区功能均可在设置中单独开关。
- **可视化调校**：在真实键盘上直接调节锚点位置（支持按键边角吸附）、触发半径、圆点尺寸、箭头大小/线宽/描边/圆角、弹出距离、二段阈值和动画时长，并提供分组滑块与迷你图例。
- **振动与配色**：支持按住待命、一段移动、二段加速的分级振动反馈；圆点颜色支持跟随系统取色、ThinkPad 红、WP 强调色和自定义色值。

### 2. 键盘布局、手写与输入辅助
- **W10M 深色布局**：底栏为 `[&123] [☺] [,] [ < 拼音 > ] [。] [↵]`，逗号与句号等宽、空格键居中；中文组词时回车键切换为「确认」；去除 Android 15/16 底部多余留白。
- **快捷手势**：长按或左右滑动空格键切换语言；字母键上滑直接输入键帽标注的数字或常用符号。
- **键盘直接手写（离线中文）**：内置由开源 MakeMeAHanzi 数据编译的离线笔画识别模型（约 1.13 MB，含 9,574 个简繁汉字），在中文模式下可直接在字母区域书写，通过触摸判断避免与小红点及上滑符号冲突；支持停顿自动上屏与 3 秒内点击换字。
- **手指落点校准**：提供引导校准并在日常输入中逐步微调触控偏移（不改变按键视觉位置）。

### 3. 中文输入、短语与表情面板
- **离线输入引擎**：基于 Fcitx5 + libime + OpenCC，支持全拼、双拼、词库导入、剪贴板历史和简繁转换。
- **自定义短语导入导出**：支持 Fcitx5 原生、小狼毫（Rime / Weasel）和讯飞输入法三种格式的自动识别导入与按格式导出，兼容 UTF-8 / GB18030 编码。
- **Emoji 与颜文字**：竖向滚动面板，内置标准 Emoji 分组（通过 `Paint.hasGlyph()` 过滤系统缺失字形）与按 10 种情绪分类的 A岛/X岛常用颜文字，支持自定义收藏。

### 4. 设置界面、字体、音效与更新检查
- **统一设置结构**：将自定义 Metro 选项与 Fcitx5 原生设置整合为 5 大类入口，采用纯黑 AMOLED 界面、直角按钮与 38 枚纯白线框图标。
- **字体与音效导入**：默认内置开源字体 [Microsoft Selawik](https://github.com/microsoft/Selawik)（`SIL OFL 1.1`）与 6 套开源实录机械轴/轻触音效（来自 [dusklinux/wayclick_soundpacks](https://github.com/dusklinux/wayclick_soundpacks)）；支持用户自行导入本地 `.ttf` / `.otf` 字体和外部 `.zip` 音效包或单个音频文件。
- **零后台驻留更新检查**：关于页支持手动检查 GitHub Releases；自动检查通过 Android 原生 `JobScheduler` 每 48 小时按需调度（不常驻后台服务、无前台保活、无自启广播），发现新版本时以系统低优先级通知渠道（无声无震动）静默提醒，自动检查与通知均可随时关闭。网络权限仅用于单向查询 GitHub Releases，输入内容与本地词库完全离线。

---

## 安装与启用

1. 从 [Releases](https://github.com/WanderingLea/Metro-Keyboard/releases) 下载对应架构的 APK（常见现代 Android 手机选择 `arm64-v8a`）。
2. 安装后进入 **系统设置 → 系统 → 语言与输入法 → 屏幕键盘管理**，启用 **Metro Keyboard**。
3. 在输入法切换列表中选择 **Metro Keyboard** 即可开始使用。

### 导入外部音效包（`.zip`）
进入 **外观与排版 → 声音与触感 → 导入外部音效包 (.zip) 或单文件**，选择包含 `.wav` / `.ogg` / `.mp3` 的压缩包后会自动按文件名映射：
- 按键音：`KbdKeyTap` / `standard`（普通键）、`KbdSpacebar` / `space`（空格）、`KbdFunction` / `delete`（退格/功能键）、`return` / `enter`（回车）
- 摇杆与选符音：`KbdCaretJoystickLR/Up/Down`（慢速）、`KbdCaretFlickLR/Up/Down`（二段快速）、`KbdAccentPicker`（长按选符）

### 导入本地字体（`.ttf` / `.otf`）
进入 **外观与排版 → 字体与导入**，选择本地 `.ttf` / `.otf` 文件并开启「启用自定义字体文件」即可生效；关闭开关可随时切回内置 Selawik 字体。

---

## 开源协议、社区政策与致谢

- **开源协议**：本项目发行版遵循 **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**，详见 [LICENSE](LICENSE)。
- **上游协议**：核心输入法框架基于 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android)（`LGPL-2.1-or-later`），依据 LGPL-2.1 第 3 条与第 13 条转换为 GPLv3 分发；上游原始协议副本保留于 [licenses/LICENSE-LGPL-2.1.txt](licenses/LICENSE-LGPL-2.1.txt)。
- **内置资产**：Selawik 字体遵循 `SIL OFL 1.1`；手写笔画模型编译自 [skishore/makemeahanzi](https://github.com/skishore/makemeahanzi)（`Arphic Public License` / `LGPL`）；机械轴音效来自 [dusklinux/wayclick_soundpacks](https://github.com/dusklinux/wayclick_soundpacks)（其中 `Tealios V2` 为 `GPL-3.0`）。完整清单见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 或应用内 **关于 Metro Keyboard**。
- **社区政策（非法律约束）**：详见 [AI_POLICY.md](AI_POLICY.md)、[CONTRIBUTING.md](CONTRIBUTING.md) 与 [CLAUDE.md](CLAUDE.md)。维护者拒绝接收由 Claude / Anthropic 工具生成的贡献，反对 Anthropic / Claude 读取、修改或训练本仓库，并对 [MITNC-1.0](https://github.com/the-shop/mitnc) 倡议的原则立场表示声援。上述内容属于社区协作规范与作者立场声明，不构成对 GNU GPLv3 许可证条款的修改或附加限制。

> **免责与商标声明**：本仓库不包含任何微软受版权保护的专有系统音效或专有字体文件。Windows、Windows Phone 与 Segoe 相关商标归 Microsoft Corporation 所有，本项目与微软公司无隶属关系。
