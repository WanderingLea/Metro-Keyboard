<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Metro Keyboard" width="128" />

# Metro Keyboard

**Windows Phone / Windows 10 Mobile 风格的 Android 中文拼音输入法（Release Candidate / 公测版）**

[![Release](https://img.shields.io/github/v/release/WanderingLea/Metro-Keyboard?include_prereleases&style=flat-square&logo=github&label=Release&color=0078D7)](https://github.com/WanderingLea/Metro-Keyboard/releases)
[![Downloads](https://img.shields.io/github/downloads/WanderingLea/Metro-Keyboard/total?style=flat-square&logo=android&logoColor=white&label=Downloads&color=107C10)](https://github.com/WanderingLea/Metro-Keyboard/releases)
[![License](https://img.shields.io/github/license/WanderingLea/Metro-Keyboard?style=flat-square&logo=gnu&logoColor=white&label=License&color=2D2D2D)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%208%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#安装与启用)

[![Co-developed with Google Gemini 4 Neon](https://img.shields.io/badge/Co--developed%20with-Google%20Gemini%204%20Neon-8E75B2?style=flat-square&logo=googlegemini&logoColor=white)](#开源许可社区政策与致谢)
[![Policy: No Claude / Anthropic](https://img.shields.io/badge/Policy-No%20Claude%20%2F%20Anthropic-C50F1F?style=flat-square&logo=anthropic&logoColor=white)](AI_POLICY.md)
[![In Solidarity with MITNC-1.0 (Non-binding)](https://img.shields.io/badge/Solidarity-MITNC--1.0%20(Non--binding)-D83B01?style=flat-square&logo=github&logoColor=white)](https://github.com/the-shop/mitnc)

</div>

---

> 基于开源输入法引擎 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android) 二次开发，复刻经典 Windows 10 Mobile 的虚拟光标小红点摇杆、AMOLED 纯黑 Metro 界面语言、直爽利落的实录敲击声效与全功能中文拼音输入体验。

- **当前版本**：`0.2.0-rc.1`（Release Candidate / 候选正式版）
- **代码仓库**：[WanderingLea/Metro-Keyboard](https://github.com/WanderingLea/Metro-Keyboard)
- **开源协议**：**GNU GPL-3.0-or-later**（[LICENSE](LICENSE)）· 附非法律约束社区政策（[AI_POLICY.md](AI_POLICY.md)）
- **应用包名**：`org.metrokeyboard.android`（调试版 `org.metrokeyboard.android.debug`，可与原版 Fcitx5 独立共存）
- **开发者与贡献者**：[鲤愚 (WanderingLea)](https://github.com/WanderingLea)、谷同光（Google Gemini 4 Neon）

---

## 核心特性

### 1. Windows 10 Mobile 虚拟光标小红点（Pointing Stick）
- **原地四向箭头 + 外侧双箭头二段加速**：按住小红点后四向箭头从圆心径向呼出并固定在原地；轻拖贴近单箭头进入慢速逐格移动，越过单箭头外侧阈值后外侧浮现第二层箭头，切入快速连移。
- **连线实时变色 + 可选描边**：拖拽连线与激活箭头纯平强调色显示，无多余发光；箭头尺寸、线宽、圆角、弹出距离、动画时长、二段触发阈值、触发半径与锚点位置（支持按键边角吸附）均可**可视化实时调节**。
- **快速双击全选**：快速双击小红点一键全选输入框内全部文本。
- **分级线性马达振动**：按住待命、慢速逐格、切入二段双箭头加速均配独立振动波形（默认开启），长按选符默认振动，普通打字振动可选开启。
- **多模式配色**：支持跟随系统动态取色、ThinkPad 经典红、跟随 WP 强调色及自定义调色盘。

### 2. 纯正 Metro / Windows 10 Mobile 交互与布局
- **经典 W10M 底栏布局**：`[&123] [☺] [,] [ < 拼音 > ] [。] [↵]`，逗号与句号完全等宽、空格绝对居中，**长按或左右滑动空格直接切换中英文语言**。
- **拼音键盘直接手写（离线 9,574 简繁汉字）**：内置基于开源 MakeMeAHanzi 的 1.1 MB 离线笔画识别引擎，中文模式下可在字母主键区直接手写，智能避让小红点摇杆、空格切语言与上滑输符号。
- **预输入光标与摇杆选区搬运**：支持预输入光标默认跟随末尾、输入中用摇杆整体搬运预输入内容、选中文本时用摇杆平移整段选区，以及双击小圆点「有选区取消选择 / 无选区全选」（均可在设置中独立开关）。
- **AMOLED 纯黑 Metro 统一设置与真键盘实景调校**：主设置收拢为 5 大类合流入口，原生子页统一纯黑直角 Metro 风格；摇杆调校与落点校准页直接嵌入真实键盘并配分组与迷你图例；自定义短语支持 Fcitx5 原生 / 小狼毫 Rime / 讯飞三格式导入导出。
- **上滑快速输入数字 / 符号**：字母键上滑直接输入键帽标注的数字与常用符号。
- **手指落点自动校准**：内置中文拼音引导校准流程，自动学习并补偿手指击键偏移。
- **Android 15/16 底部去垫高**：消除系统手势栏强行预留的空白下巴，让键盘紧贴屏幕底边；回车键高亮默认关闭可按需开启。
- **AMOLED 纯黑 Metro 设置与 38 枚纯白线框图标**：纯黑背景、锐利直角磁贴、Tilt 压感阻尼、全套致敬 Segoe MDL2 风格的纯白单线直角矢量图标与无外框 3D Fluent 键盘桌面图标。

### 3. 全量 Emoji、A岛颜文字与实用效率工具
- **中文拼音 / 双拼 / 自定义短语 / 剪贴板历史**：完整继承 Fcitx5 + libime + OpenCC 的离线中文输入、词库导入与剪贴板历史能力。
- **全量标准 Emoji + 10 情感分类 A岛颜文字**：内置 `Paint.hasGlyph()` 防豆腐块过滤，并支持自定义收藏「★ 我的」颜文字与 Emoji。
- **零后台驻留更新检查（关于页）**：支持在「关于」页手动检查更新，并通过 Android 系统原生 `JobScheduler` 每 48 小时按需静默检查 GitHub Releases（不增加常驻后台服务或保活）；发现新版本时以系统低优先级通知静默提醒，自动检查与通知均可随时关闭。网络权限仅用于单向版本查询，输入内容与本地词库完全离线。

### 4. 100% 开源合规的字体与音效体系（支持外部自定义导入）
- **开源字体 + 本地导入开关**：默认内置微软官方开源 **[Selawik](https://github.com/microsoft/Selawik)**（`SIL OFL 1.1`），并在「字体设置」中提供**自定义输入法字体开关**，支持随时导入本地 `.ttf` / `.otf` 字体文件并实时预览。
- **6 套开源实录机械轴音效 + `.zip` 音效包导入**：内置 6 套 44.1kHz 16-bit 真实录制音效（Minimal Tick、NK Cream、Kailh Box White、Cherry MX Brown/Red PBT、Tealios V2，零电子合成音），并支持一键导入外部 `.zip` 多音效包（含普通键、空格、功能键、长按选符与 6 枚四向/二段摇杆音效）或单个 `.wav / .ogg / .mp3` 音频。

---

## 安装与启用

1. 下载对应架构的 APK（绝大多数现代 Android 手机请选择 `arm64-v8a`）。
2. 安装后打开 **系统设置 → 系统 → 语言与输入法 → 屏幕键盘管理**，勾选启用 **Metro Keyboard**。
3. 在输入法切换列表中选择 **Metro Keyboard** 即可使用。

### 导入外部音效包（`.zip`）说明
进入 **Metro Keyboard → 声音与触感 → 导入外部音效包 (.zip) 或单文件**，选择一个包含 `.wav` / `.ogg` / `.mp3` 文件的 `.zip` 压缩包即可自动识别映射：
- 按键音：`KbdKeyTap` / `standard`（普通键）、`KbdSpacebar` / `space`（空格）、`KbdFunction` / `delete`（退格/功能键）、`return` / `enter`（回车）
- 摇杆与选符音：`KbdCaretJoystickLR/Up/Down`（慢速）、`KbdCaretFlickLR/Up/Down`（二段快速）、`KbdAccentPicker`（长按选符）

### 导入自定义字体（`.ttf` / `.otf`）说明
进入 **Metro Keyboard → 字体设置**，点击「导入本地字体文件 (.ttf / .otf)」并打开「启用自定义字体文件」开关，键盘按键、候选词与设置页将即时生效；关闭开关即可随时切回内置开源 Selawik 字体。

---

## 开源许可、社区政策与致谢

- **本项目开源协议**：Metro Keyboard 整体发行版遵循 **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**，详见 [LICENSE](LICENSE)（符合 OSI 通用开源定义）。
- **上游协议归属**：核心输入法框架基于 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android)（`LGPL-2.1-or-later`），依据 LGPL-2.1 第 3 条与第 13 条合法转换为 GPLv3 分发；上游原始协议副本保留于 [licenses/LICENSE-LGPL-2.1.txt](licenses/LICENSE-LGPL-2.1.txt)。
- **内置字体与音效**：内置微软开源字体 **Microsoft Selawik** 遵循 **SIL OFL 1.1**；内置机械轴音效源自 [dusklinux/wayclick_soundpacks](https://github.com/dusklinux/wayclick_soundpacks)（其中 `Tealios V2` 遵循 **GPL-3.0**）。
- **AI 贡献与社区政策（非法律约束）**：请参阅 [AI_POLICY.md](AI_POLICY.md)、[CONTRIBUTING.md](CONTRIBUTING.md) 与 [CLAUDE.md](CLAUDE.md)。本项目维护者拒绝接收由 Claude / Anthropic 工具生成的 PR 贡献，并明确反对 Anthropic / Claude 读取、修改或训练本仓库内容；该政策属于社区协作规范与维护者意愿声明，**不构成对 GNU GPLv3 许可证条款的修改或附加限制**。
- **关于 [MITNC-1.0](https://github.com/the-shop/mitnc) 倡议的声援说明（原则立场，非协议遵循）**：受上游 `fcitx5-android`（`LGPL-2.1-or-later`）及自由开源协议规范约束，Metro Keyboard 本身严格采用 **GNU GPL-3.0-or-later**，并未更换为 MITNC-1.0。但项目维护者明确声援 MITNC-1.0 倡导的对等开放与反对单边封锁公开研究的精神，并在不附加法律许可限制的前提下，通过 [AI_POLICY.md](AI_POLICY.md) 与 [CLAUDE.md](CLAUDE.md) 落实相应的社区贡献与协作政策。
- 完整上游项目、资产来源与许可证清单请参阅 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 或应用内 **设置 → 关于 Metro Keyboard**。

> **免责与商标声明**：本仓库不包含任何微软受版权保护的专有系统音效或专有字体文件。Windows、Windows Phone 与 Segoe 相关商标归 Microsoft Corporation 所有，本项目为非商业开源项目，与微软公司无隶属关系。
