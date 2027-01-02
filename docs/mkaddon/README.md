# MKAddon 3 · 组件指南 / Component guide

## 开始使用

复制 [快捷工具](quick.json) 或 [图片库](gallery.json)，修改 id、名称和内容。用 Python 3 在本目录打包，然后在支持 v3 的 Metro Keyboard 中打开插件管理，导入生成的文件。示例使用不同 ID。升级同一插件时保持原 ID 和类型，先备份个人数据。

```sh
python pack.py quick.json Quick.mkaddon
python pack.py gallery.json Gallery.mkaddon
```

ZIP 根目录只放一份 UTF-8 addon.json，最多 1 MiB。打包器只检查版本和大小，宿主在导入时校验组件、引用和参数。请勿打包用户图片、脚本或 APK。旧版宿主不支持 v3。

| 引用 | 用法 |
| --- | --- |
| `metro.actions@1` | 快捷面板。用 pages 列出每页的动作 ID 和显示顺序。 |
| `metro.gallery@1` | 图库。沿用 [v2 的导入菜单和数据分离机制](../MKADDON_SPEC.md)，不再填写 hold 与 tab_style。 |
| `metro.tabs@1` | 两个母版都需要。使用颜文字面板的标签栏。reorder 默认开启，长按拖动，顺序按插件保存。关闭时使用清单顺序。 |
| `metro.groups@1` | 图库可选。library.tabs 必须包含 groups。提供新建、删除自定义组和移动图片。删除组保留图片，移动会替换原有分组归属。 |
| `metro.preview@1` | 图库可选。长按预览，动图由系统解码。点击图片可绑定 share、insert 或 dismiss。外部点击关闭。 |

两套母版的 columns 可设 1–6。快捷面板默认两列，图库默认按宽度使用四列或六列。组件名带接口版本，未识别的组件和 runtime 属性会被拒绝。控件使用宿主主题。插件没有任意代码、网络或文件路径调用接口。

快捷工具可定义 1–512 个动作和 1–64 页。插件、页面和动作的 ID 使用小写字母、数字、点、下划线、短横线，以字母或数字开头，最多 64 位。页面标签最多 48 个 UTF-16 单元。动作可在不同页重复引用。同页不能重复。支持 template 和 transform，点击时由宿主执行。模板可用 {{date}}、{{time}}、{{selection}} 和 {{clipboard}}。转换使用选中文本，未选中时使用剪贴板。模式为 upper、lower、title、trim、strip_spaces、reverse、half_to_full、full_to_half、wrap。v3 不支持 direct_execute、open_url 或正则执行。

图库的 preview.buttons 可配 0–3 个不同按钮，顺序由插件决定。share 分享、insert 插入、delete 删除图片、group 打开分组、front 移到最前。group 需要 groups 组件，front 需要 library.all_order 为 newest。未配置 preview 时不启用长按预览。删除操作只能通过用户点击按钮触发。使用 frequent 规则前在 library.tabs 中声明 frequent。

| frequent 字段 | 规则 |
| --- | --- |
| minimum | 最低使用次数，1–1000000，默认 1。导入历史与本地次数相加。 |
| sort | count 优先次数，recent 优先最近顺序。相同再按另一项。最近顺序仅覆盖 recent_limit 条，默认 48 条。 |
| limit | 1–100000，默认不截断。 |

更新插件可调整上述行为、按钮、动作和分组，无需重新构建宿主。增加未提供的系统能力或新控件需要宿主升级。工具页的拖动顺序保存在设备偏好中，图库的顺序写入图库数据备份。导出插件只包含清单。

## Quick start

Copy [quick.json](quick.json) or [gallery.json](gallery.json), choose a unique ID, run the commands above and import the resulting file in Add-on Manager on a v3 host. Keep the same ID and type for updates. Back up personal data first. Only a single UTF-8 addon.json up to 1 MiB is accepted. The packer checks version and size. The host validates component references on import.

Both templates require metro.tabs@1. Set reorder to false to lock the manifest order. The optional columns field accepts 1–6. metro.actions@1 binds 1–64 pages to 1–512 named template or transform actions. Each page has an id, label and ordered list of action IDs. Use unique IDs starting with a lowercase letter or digit, followed by lowercase letters, digits, dots, underscores or hyphens, up to 64 characters total. A transform uses selected text or the clipboard. The runtime does not load executable scripts or support URL actions.

metro.gallery@1 uses the v2 library menu and data storage. Omit hold and tab_style. Add metro.groups@1 with the groups tab for editable categories. Deleting a category retains its images. Moving replaces existing memberships. Add metro.preview@1 for long press. Set tap to share, insert or dismiss. List up to three unique buttons from share, insert, delete, group and front. The group button requires editable groups. The front button requires all_order set to newest.

The optional frequent rule requires the frequent tab. Set minimum to 1–1000000 (default 1), sort to count or recent (default count), and optionally limit to 1–100000. Counts include imported and local history. The secondary key resolves ties. Only recent_limit entries have recency information. Package updates can change these rules without a host update. New native capabilities require host support.
