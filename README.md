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
[![In Solidarity with MITNC-1.1 (Non-binding)](https://img.shields.io/badge/Solidarity-MITNC--1.1%20(Non--binding)-D83B01?style=flat-square&logo=github&logoColor=white)](https://github.com/the-shop/mitnc/releases/tag/v1.1)

</div>

---

把 Windows Phone 的小摇杆带到 Android。拇指放在键盘上就能逐字修正、跨行移动，还能把整段选中文字拖到新位置。中文全拼、双拼和英文联想均可离线使用。

<table>
<tr><th>轻拨 · 逐字移动</th><th>推远 · 连续快移</th></tr>
<tr><td width="50%"><img src="docs/screenshots/precise.png" alt="左拨小摇杆，单箭头亮起" width="100%"></td><td width="50%"><img src="docs/screenshots/fast.png" alt="向右越过第二段阈值，出现双箭头" width="100%"></td></tr>
</table>

基于 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android) 开发。

> [!IMPORTANT]
> **配套表情包插件仓库：[WanderingLea/emotelib-mkaddon](https://github.com/WanderingLea/emotelib-mkaddon)（EmoteLib for Metro Keyboard）**
> 表情包插件 `.mkaddon` 的下载与更新说明均发布在该仓库：[前往下载插件最新版本](https://github.com/WanderingLea/emotelib-mkaddon/releases/latest)。需配合支持 MKAddon 3 的 Metro Keyboard（`0.4.0-rc.13` 及以上），下载插件包后在输入法 **「插件管理」** 中导入即可使用，无需安装独立 App 或开启悬浮窗。

- **当前版本**：`0.4.0-rc.17`（Release Candidate）
- **代码仓库**：[WanderingLea/Metro-Keyboard](https://github.com/WanderingLea/Metro-Keyboard)
- **开源协议**：**GNU GPL-3.0-or-later**（[LICENSE](LICENSE)），另附非法律约束的社区政策（[AI_POLICY.md](AI_POLICY.md)）
- **应用包名**：Release 提供 `org.metrokeyboard.android`（标准包名版）与 `com.tencent.qqpinyin.metro`（QQ 直发包名版）两种版本，使用同一发布密钥签名，可并排安装或各自覆盖升级（调试版分别为对应包名加 `.debug`）
- **开发者 / Contributors**：[鲤愚 (WanderingLea)](https://github.com/WanderingLea)、谷同光（Google Gemini 4 Neon）、橘皮糖（OpenAI GPT 6.3 Astra）、[MoonshotAI](https://github.com/MoonshotAI)

---

## 主要功能

### 1. 虚拟光标小红点（Pointing Stick）
- **两段式光标移动**：按住小红点呼出固定四向箭头；向任意方向轻拖进行单格移动，越过外侧阈值后出现双箭头进入快速移动。
- **编辑拼音与选区**：默认左右拨动可在未确认的拼音中定位，上滑 ⇧ 可补分词。开启「摇杆整体搬运预输入内容」可移动整段拼音。选中文字后也能用摇杆跨行搬移选区。
- **双击操作**：已选中文本时双击小红点取消选择，未选中时双击全选输入框内容。以上光标与选区功能均可在设置中单独开关。
- **可视化调校**：在真实键盘上直接调节锚点位置（支持按键边角吸附）、触发半径、圆点尺寸、箭头大小/线宽/描边/圆角、弹出距离、二段阈值和动画时长，并提供分组滑块与迷你图例。
- **振动与配色**：支持按住待命、一段移动、二段加速的分级振动反馈；圆点颜色支持跟随系统取色、ThinkPad 红、WP 强调色和自定义色值。

在真实键盘上拖动圆点，试试哪个按键交界处最顺手。打开边角吸附后，调好位置就能直接试打。

<table>
<tr><th>可视化调校</th><th>光标与选区</th><th>词库管理</th></tr>
<tr><td width="33%"><img src="docs/screenshots/calibration.png" alt="键盘上的触发范围与吸附位置" width="100%"></td><td width="33%"><img src="docs/screenshots/cursor.png" alt="摇杆移动文字和选区的设置" width="100%"></td><td width="33%"><img src="docs/screenshots/dictionaries.png" alt="按分类检索并安装在线词库" width="100%"></td></tr>
</table>

### 2. 键盘布局、数字小键盘、手写与英文输入辅助
- **W10M 深色布局、单手模式与四键交界对齐**：底栏为 `[&123 15%] [☺ 10%] [, 9%] [空格 32% 居中] [。 9%] [↵ 25%]`，逗号与句号等宽、空格键居中，小红点默认锚点 `(25%, 75%)` 精确落在 `Z / X / ☺ / ,` 四键交界处；支持左/右贴边单手收窄模式（带侧边恢复全宽与换边按钮）；中文组词时回车键切换为「确认」；去除 Android 15/16 底部多余留白。
- **双模式 10 键数字小键盘**：单击 `&123` 直接进入 10 键数字小键盘，上滑 `&123` 进入特殊符号面板。默认采用 Windows 10 Mobile 1709 原生 4×4 数字布局（`1 2 3 ⌫ / 4 5 6 - / 7 8 9 ␣ / ABC 0 . ↵`），亦可在设置中开启「启用滑动条式小键盘符号输入」，在左侧切换为可上下滚动的符号滚轮条。
- **快捷手势**：可选择长按或上滑空格键切换拼音与英文，长按模式下也可开启左右滑动切换；字母键上滑直接输入键帽标注的数字或常用符号。
- **英文输入辅助与双语界面**：内置英文句首自动大写（默认开启）、双击空格输入句号（默认开启）与英文候选上屏自动补空格（默认开启），并随系统语言提供完整的中文 / 英文界面与英文触控校准例句。
- **键盘直接手写（离线中文，默认关闭）**：内置由开源 MakeMeAHanzi 数据编译的离线笔画识别模型（约 1.13 MB，含 9,574 个简繁汉字），可在设置中按需开启；在中文模式下可直接在字母区域书写，通过触摸判断避免与小红点及上滑符号冲突；支持停顿自动上屏与 3 秒内点击换字。
- **手指落点校准**：提供引导校准并在日常输入中逐步微调触控偏移（不改变按键视觉位置）。

### 3. 词库生态、短语迁移与表情面板

<table>
<tr><th>颜文字面板</th><th>插件管理</th></tr>
<tr><td width="50%"><img src="docs/screenshots/kaomoji.png" alt="按表情分类的颜文字键盘" width="100%"></td><td width="50%"><img src="docs/screenshots/plugins.png" alt="导入扩展、从文件夹创建表情包和恢复完整备份" width="100%"></td></tr>
</table>

长按颜文字可移动或删除，长按分类标签可拖动排序。想用自己的图片做表情包，打开「插件管理 → 从文件夹建表情包」即可。

- **离线引擎与多格式词库导入**：基于 Fcitx5 + libime + OpenCC，支持全拼、双拼、剪贴板历史、简繁转换，以及本地导入 Fcitx5 `.dict`、搜狗 `.scel`、纯文本 `.txt` 与 **Rime / 雾凇 / 万象 `.dict.yaml`** 词库（自动清洗声调与辅助码并本地编译）。
- **在线开源词库中心（按需下载与更新）**：内置 17 个主流开源 GitHub 词库索引（维基百科、萌娘百科、雾凇拼音、万象地名/名人/医药/化学/诗词/方言等），支持分类筛选、关键词搜索、一键下载编译、基于 `ETag` / Release 标签的轻量检查更新、一键更新全部，以及默认关闭的可选「每周仅 Wi-Fi 自动检查词库更新」（走系统 `JobScheduler`，不自动下载、无后台常驻）。
- **个人高频词与输入习惯导出**：通过原生 libime 接口读取本地自学习词典与词频历史（`user.dict` + `user.history`），支持按词频排序导出为通用 TSV、Rime `.dict.yaml` 或 Fcitx5 `.txt`，方便迁移至其他输入法。
- **自定义短语导入导出**：支持 Fcitx5 原生、小狼毫（Rime / Weasel）和讯飞输入法三种格式的自动识别导入与按格式导出，兼容 UTF-8 / GB18030 编码。
- **中文全角标点、Emoji、颜文字与剪贴板拆词**：符号面板提供独立中文全角标点标签页；Emoji 与颜文字面板支持竖向滚动，内置标准 Emoji 分组（通过 `Paint.hasGlyph()` 过滤系统缺失字形）与 10 组代表颜文字标签的 A岛/X岛常用颜文字；剪贴板支持顶栏快捷粘贴、置顶、编辑以及长按条目进入键盘内「拆词」（按词/按字点选上屏或复制）。
- **C3 企鹅直发开关（常驻显示、默认开启）**：表情图库工具栏中的企鹅图标（C3 模式）在任意应用的输入环境下均常驻显示，且默认开启；开启后发送表情不再自动关闭，仅单点企鹅图标本身才会切换开/关，开启与关闭过程均不弹出 Toast 提示（详见下方「双包名版本与 QQ 表情直发」）。

### 4. 插件、设置、字体与音效

- **插件管理**支持直接导入 `.mkaddon`，无需安装独立 APK。也可管理 Fcitx5 引擎插件和外部 [MKP v1 应用](docs/PLUGIN_PROTOCOL.md)。
- **图库与插件分开保存**。v2 和 v3 图库可单独导出插件、备份个人数据（`.mkdata`）或完整备份（`.mkbackup`）。卸载插件会保留图库。
- **统一设置结构**：将自定义 Metro 选项与 Fcitx5 原生设置整理为外观与排版、输入与手势（含剪贴板历史与输入自适应）、光标与小红点摇杆、拼音与词库、短语与表情（含三标签统一的「添加自定义短语与表情」）、Fcitx5 设置、插件管理与关于页，采用纯黑 AMOLED 界面、直角按钮与 41 枚纯白线框图标。
- **字体与音效导入**：默认内置开源字体 [Microsoft Selawik](https://github.com/microsoft/Selawik)（`SIL OFL 1.1`）与 6 套开源实录机械轴/轻触音效（来自 [dusklinux/wayclick_soundpacks](https://github.com/dusklinux/wayclick_soundpacks)）；支持用户自行导入本地 `.ttf` / `.otf` 字体和外部 `.zip` 音效包或单个音频文件。
- **零后台驻留更新检查**：关于页支持手动检查 GitHub Releases；自动检查通过 Android 原生 `JobScheduler` 每 48 小时按需调度（不常驻后台服务、无前台保活、无自启广播），发现新版本时以系统低优先级通知渠道（无声无震动）静默提醒，自动检查与通知均可随时关闭。网络权限仅用于单向查询 GitHub Releases 与用户主动下载在线开源词库，打字输入与本地词库完全离线。

---

## 用 MKAddon 3 开发插件

从 **0.4.0-rc.13** 起，插件可以在 `addon.json` 中引用键盘自带的 Metro 组件。例如，快捷回复工具和图片库都能用颜文字面板的标签栏。标签名称、按钮顺序和操作由插件定义，键盘负责绘制界面和处理手势。

| 接口 | 用途 |
| --- | --- |
| `metro.actions@1` | 快捷工具母版，按页组织常用回复、日期时间和文本转换 |
| `metro.gallery@1` | 图库母版，设置网格列数、图片顺序和常用筛选规则 |
| `metro.tabs@1` | 两套母版共用的标签栏，可启用长按拖动排序 |
| `metro.groups@1` | 新建和删除图库分组、移动图片 |
| `metro.preview@1` | 长按预览图片或动图，指定点击行为及底部按钮 |

从[快捷工具示例](docs/mkaddon/quick.json)或[图库示例](docs/mkaddon/gallery.json)复制一份清单，修改插件 ID 和内容。在仓库根目录运行以下命令，把修改后的示例打包，然后在「插件管理」中导入。

```sh
python docs/mkaddon/pack.py docs/mkaddon/quick.json Quick.mkaddon
```

修改已有组件的配置只需更新插件包。新增原生能力需要升级键盘。v3 不加载第三方可执行脚本，v1 和 v2 仍可使用。详见[组件开发指南](docs/mkaddon/README.md)和[格式规范](docs/MKADDON_SPEC.md)。

## 安装与启用

1. 从 [Releases](https://github.com/WanderingLea/Metro-Keyboard/releases) 下载对应架构的 APK（常见现代 Android 手机选择 `arm64-v8a`）。
2. 安装后进入 **系统设置 → 系统 → 语言与输入法 → 屏幕键盘管理**，启用 **Metro Keyboard**。
3. 在输入法切换列表中选择 **Metro Keyboard** 即可开始使用。

### 双包名版本与 QQ 表情直发

参考了 [SuzuEmojy](https://github.com/IxinorTyan/SuzuEmojy_Android)，在包名为 **`com.tencent.qqpinyin.metro`** 的版本下实现了针对 QQ 的表情直发。

- **`com.tencent.qqpinyin.metro`（QQ 直发包名版）**：面向 QQ 表情直发场景构建的包名版本。在 QQ（`com.tencent.mobileqq`）会话中且企鹅图标处于开启状态时，点击图库中的表情会经 `QqTrialProvider` 处理为单帧 GIF（原生 GIF 原样复制），通过 authority 为 `com.tencent.qqpinyin.metro.sticker.provider` 的 FileProvider 授予 60 秒只读临时权限，并以 `EXP_PATH_URI` + `com.sogou.inputmethod.exp.commit` 批量编辑提交给当前输入连接，直接向 QQ 投递图片。
- **`org.metrokeyboard.android`（标准包名版）**：沿用原标准包名的版本，同样包含常驻 C3 企鹅开关与全部常规功能，适合不需要切换包名的日常使用。
- **C3 企鹅开关行为**：企鹅图标在任意应用/输入环境下都会显示在表情图库工具栏中，且默认开启；开启状态不会因发出一张表情而自动取消，只有单点企鹅图标本身才会关闭（再次单点重新开启）；开启、关闭及成功发送时均不弹出 Toast 提示。非 QQ 环境下点图仍走常规直插/粘贴/分享流程。静态图转单帧 GIF 采用自适应 255 色调色板与 Floyd–Steinberg 抖动保色编码，1024×1024 / 1080×1080 等高清表情保持原分辨率（最大边超过 2048px 时才平滑缩放）。

### 导入外部音效包（`.zip`）
进入 **外观与排版 → 声音与触感 → 导入外部音效包 (.zip) 或单文件**，选择包含 `.wav` / `.ogg` / `.mp3` 的压缩包后会自动按文件名映射：
- 按键音：`KbdKeyTap` / `standard`（普通键）、`KbdSpacebar` / `space`（空格）、`KbdFunction` / `delete`（退格/功能键）、`return` / `enter`（回车）
- 摇杆与选符音：`KbdCaretJoystickLR/Up/Down`（慢速）、`KbdCaretFlickLR/Up/Down`（二段快速）、`KbdAccentPicker`（长按选符）

### 导入本地字体（`.ttf` / `.otf`）
进入 **外观与排版 → 字体**，选择本地 `.ttf` / `.otf` 文件并开启「启用自定义字体文件」即可生效；关闭开关可随时切回内置 Selawik 字体。

---

## 开发计划（TODO）

以下为当前规划中的后续功能与优化方向（按模块归类，不含明确排期承诺）：

### 更新、备份与构建
- [ ] **应用内下载更新并呼出安装**：发现新版本后直接下载对应架构 APK、校验 SHA-256，并通过系统安装器拉起安装（无需跳转浏览器手动找包）。
- [ ] **一站式全量配置备份与迁移**：将 Fcitx5 底层数据与 Metro 自定义配置（小红点参数、触控校准偏移、自收藏颜文字、本地字体与音效映射、词库元数据）打包为单个可迁移备份文件。
- [ ] **GitHub Actions 构建检查（CI）**：为 Pull Request 提供自动编译验证。

### 主题、布局与自定义
- [ ] **其余上游二级设置页排查与 UI 统一**：进一步核验剪贴板管理、候选词窗口与字号、Fcitx5 设置等剩余上游页面，排查残留非 Metro 控件、与主菜单重复的选项，以及语音输入按键开启后对应语音输入法选择入口的归位。
- [ ] **高度自定义主题系统**：支持自定义键盘背景图（含模糊度与暗化遮罩）、按键颜色/透明度/描边/圆角、主副字符与强调色独立配置，补齐浅色亮白与系统动态取色预设，并支持主题配置导入导出分享。
- [ ] **悬浮与分体布局**：在已支持的左/右贴边单手模式基础上，补充横屏与平板设备下的悬浮或分体键盘排布。
- [ ] **工具栏与按键细节自定义**：支持自定义顶部快捷栏图标增删与排序、长按选符顺序及候选栏单行显示细节。

### 输入体验扩展（中长期）
- [ ] **Windows Phone 风格中文九宫格（T9 / 12 键拼音）**：参考 W10M `Chs12Key` 排布实现九宫格拼音及左侧滚动栏。
- [ ] **英文滑行输入（Swipe / Glide Typing）**：在英文模式下提供可选的滑行输入，与中文直接手写及上滑输符号互相隔离。
- [ ] **双拼键位提示**：开启微软双拼、小鹤、自然码等方案时，可选在键帽副标显示双拼韵母提示。
- [ ] **离线中文手写进阶**：支持更流畅的多字连续书写、笔迹粗细与颜色可调，以及生僻字读音反查提示。

### 词库、剪贴板与机型适配
- [ ] **自定义在线词库订阅源**：支持用户自行添加第三方 `.dict` 或 Rime `.dict.yaml` 链接并纳入统一更新检查。
- [ ] **剪贴板分组与隐私过滤**：支持条目置顶、分组管理、验证码快速提取及密码管理器内容排除。
- [ ] **多系统与机型细节适配**：持续完善各 Android ROM（星云 AIOS、澎湃 OS、ColorOS、OriginOS、OneUI 等）下的导航栏避让、高刷动画与线性马达震感分级。

---

## 开源协议、社区政策与致谢

- **开源协议**：本项目发行版遵循 **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**，详见 [LICENSE](LICENSE)。
- **上游协议**：核心输入法框架基于 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android)（`LGPL-2.1-or-later`），依据 LGPL-2.1 第 3 条与第 13 条转换为 GPLv3 分发；上游原始协议副本保留于 [licenses/LICENSE-LGPL-2.1.txt](licenses/LICENSE-LGPL-2.1.txt)。
- **内置资产**：Selawik 字体遵循 `SIL OFL 1.1`；手写笔画模型编译自 [skishore/makemeahanzi](https://github.com/skishore/makemeahanzi)（`Arphic Public License` / `LGPL`）；机械轴音效来自 [dusklinux/wayclick_soundpacks](https://github.com/dusklinux/wayclick_soundpacks)（其中 `Tealios V2` 为 `GPL-3.0`）。完整清单见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 或应用内 **关于 Metro Keyboard**。
- **AI 辅助贡献**：我们参考 [MITNC-1.1](https://github.com/the-shop/mitnc/releases/tag/v1.1) 的原则，按实际用途与行为审查贡献。独立贡献者可使用任意服务商的临时会话推理。详见[社区准则](AI_POLICY.md)、[贡献指南](CONTRIBUTING.md)与[助手协作指南](CLAUDE.md)。这些规范不改变 GPL 授权。

> **免责与商标声明**：本仓库不包含任何微软受版权保护的专有系统音效或专有字体文件。Windows、Windows Phone 与 Segoe 相关商标归 Microsoft Corporation 所有，本项目与微软公司无隶属关系。
