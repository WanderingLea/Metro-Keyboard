# Metro Keyboard `.mkaddon` Specification (v1 / v2 / v3)

`.mkaddon` is Metro Keyboard's native **functional extension package** format — a standard ZIP archive renamed to `.mkaddon` containing a declarative `addon.json` manifest and optional assets. Opening a `.mkaddon` file on Android launches Metro Keyboard's import confirmation screen directly with zero extra APKs, zero launcher icons, and zero background services.

> **Scope Boundary**: `.mkaddon` is strictly for **functional keyboard extensions** (`sticker_pack` and `action_panel`). Sound packs, fonts, dictionaries, custom phrases, and kaomoji keep their dedicated import entries inside Metro Keyboard's settings.

---

## v3 shared UI runtime

See the [bilingual component guide](mkaddon/README.md), [quick actions](mkaddon/quick.json)
and [editable gallery](mkaddon/gallery.json). v3 uses one UTF-8 addon.json in a ZIP.
Existing v1/v2 packages can keep their current format.

## v1 Archive Structure

```text
my-extension.mkaddon (ZIP)
├── addon.json          # Required manifest (UTF-8)
├── icon.png            # Optional monochrome icon (tinted white in toolbar/menu)
└── images/             # Required only for type = "sticker_pack"
    ├── group_a/
    │   └── ok.png
    └── group_b/
        └── wave.gif
```

---

## v1 `addon.json` Common Fields

| Field | Required | Type | Description |
| :--- | :---: | :--- | :--- |
| `format_version` | Yes | `int` | Must be `1` |
| `id` | Yes | `string` | Unique identifier (`a-z`, `0-9`, `.`, `_`, `-`). Re-importing the same `id` upgrades the add-on while preserving usage frequency. |
| `type` | Yes | `string` | `"sticker_pack"` or `"action_panel"` |
| `name` | Yes | `string` | Display name in keyboard & Plugin Manager |
| `version` | No | `string` | Version label (default `"1.0.0"`) |
| `author` | No | `string` | Author name |
| `description` | No | `string` | Short summary shown on the import confirmation screen |
| `default_placement` | No | `string` | `"toolbar"` (default), `"more_menu"`, or `"hidden"` |
| `icon` | No | `string` | Relative path to an optional custom PNG/WebP icon inside the archive |

---

## Type 1: `sticker_pack` (表情包 / 动图面板)

Supports PNG, WebP, GIF, and JPEG images. When opened in the keyboard, Metro Keyboard renders a pure-black AMOLED 4-column sticker grid, serves images via its internal `FileProvider` using `InputConnectionCompat.commitContent()` (falling back to Android's share sheet if an app rejects direct IME images), and maintains an automatic **Recent (`常用`)** tab.

### Minimal Example (Auto-Discovery)
If `categories` and `stickers` are omitted, Metro Keyboard automatically discovers subfolders as categories and image files as stickers:

```json
{
  "format_version": 1,
  "id": "my_daily_stickers",
  "type": "sticker_pack",
  "name": "日常表情包",
  "version": "1.0.0",
  "author": "WanderingLea",
  "default_placement": "toolbar"
}
```

### Explicit Manifest Example
```json
{
  "format_version": 1,
  "id": "my_daily_stickers",
  "type": "sticker_pack",
  "name": "日常表情包",
  "version": "1.1.0",
  "categories": [
    { "id": "reply", "name": "回复" },
    { "id": "gif", "name": "动图" }
  ],
  "stickers": [
    { "id": "ok", "file": "images/reply/ok.png", "category": "reply", "label": "收到", "tags": ["ok", "收到"] },
    { "id": "wave", "file": "images/gif/wave.gif", "category": "gif", "label": "挥手" }
  ]
}
```

---

## Type 2: `action_panel` (快捷工具 / 文本处理面板)

Renders a pure-black AMOLED 2-column action grid inside the keyboard (or executes directly on toolbar tap if `direct_execute: true` and `actions` has 1 item).

### Supported Action `kind` Values
1. **`template`**: Inserts text with dynamic placeholders:
   - `{{date}}` (`yyyy-MM-dd`), `{{time}}` (`HH:mm:ss`), `{{date:<SimpleDateFormat>}}`, `{{time:<SimpleDateFormat>}}`
   - `{{timestamp}}` (seconds), `{{timestamp_ms}}` (milliseconds), `{{uuid}}`, `{{random:<min>-<max>}}`
   - `{{selection}}` (selected text in input field), `{{clipboard}}` (current clipboard text)
2. **`transform`**: Transforms currently selected text (or clipboard if nothing is selected) and commits the result:
   - `mode`: `"upper"`, `"lower"`, `"title"`, `"trim"`, `"strip_spaces"`, `"reverse"`, `"full_to_half"`, `"half_to_full"`, `"wrap"` (uses `prefix` + `suffix`), `"regex_replace"` (uses `pattern` + `replacement`)
3. **`open_url`**: Opens a URI template (URL-encoding `{{selection}}` and `{{clipboard}}`).

### Example
```json
{
  "format_version": 1,
  "id": "markdown_tools",
  "type": "action_panel",
  "name": "文本快捷工具",
  "version": "1.0.0",
  "author": "Metro Keyboard",
  "description": "常用时间戳、Markdown 包裹与全半角转换",
  "default_placement": "toolbar",
  "actions": [
    { "id": "date", "label": "插入今日日期", "subtitle": "YYYY-MM-DD", "kind": "template", "template": "{{date:yyyy-MM-dd}}" },
    { "id": "bold", "label": "Markdown 加粗", "subtitle": "**选区**", "kind": "transform", "mode": "wrap", "prefix": "**", "suffix": "**" },
    { "id": "code", "label": "行内代码", "subtitle": "`选区`", "kind": "transform", "mode": "wrap", "prefix": "`", "suffix": "`" },
    { "id": "half", "label": "全角转半角", "subtitle": "ＡＢＣ → ABC", "kind": "transform", "mode": "full_to_half" }
  ]
}
```

## v2 · Programmable sticker libraries

A v2 .mkaddon is a ZIP containing only UTF-8 addon.json, at most 1 MiB. The host interprets the menu, data mappings, filters and gestures. No native code, scripts, executable paths or extra APKs are accepted. Use v1 for static image packs and action panels.

```json
{
  "format_version": 2,
  "type": "sticker_pack",
  "id": "studio.local_gallery",
  "version": "1.0.0",
  "name": "Local gallery",
  "default_placement": "toolbar",
  "library": {
    "menu": [
      {"op":"import","source":"photos","zh":"选择图片","en":"Select photos"},
      {"op":"import","source":"folder","zh":"导入文件夹","en":"Import folder",
       "mapping":{"groups":["tags.json","groups","title","files"],
                  "frames":["items.json","entries","filename","count"],
                  "usage":["history.json","counts"]}}
    ],
    "tabs": ["all","frequent","groups","animated","still","unsorted"],
    "tab_style": "picker",
    "all_order": "newest",
    "receive_images": true,
    "tap": "insert",
    "hold": "share",
    "fallback": "paste",
    "recent_limit": 48
  }
}
```

- Use a unique lowercase ID of at most 64 characters. Changing the ID creates a separate library. Keep it stable across updates.
- Menu entries run only when tapped. List each source once. Photos use the Android picker. Folder mappings specify a sibling JSON filename, array or map name, and optional field names for the file/group name and the value. Filenames in mappings are lowercase. No recursive traversal.
- The optional source `qq.favorites` requires a nonempty `group` string. Set `incremental` to true to offer incremental imports. It invokes the host's fixed read-only provider after user confirmation and Shizuku authorization on API 24+. No command or path parameters are accepted.
- Start tabs with all. Other tabs are optional. Tap can insert or share. Omit hold and fallback to disable long-press sharing and paste mode. The recent limit is 1–500. Shared images require user confirmation and a library selection if multiple receivers are installed.
- Optional `tab_style: "picker"` requires `groups`. It uses the keyboard picker strip, with drag ordering, group creation and group deletion. Deleting a group preserves its images. With `hold: "share"`, long press previews the image and tapping it opens the share chooser.
- Use `all_order: "newest"` with the picker to display new images first. Move to front changes the gallery order without changing usage counts. Frequent includes only positive imported or local counts, highest total first. Recent usage breaks ties within the configured history limit. Since rc.14, selecting a share target counts as one use. Opening the preview or dismissing the chooser does not count.
- Package files live under mkaddons/ID. Personal media and the index live under mkdata/ID. Reinstalling preserves data. Uninstalling leaves data until explicitly cleared. Only distribute .mkaddon.
- .mkdata contains data.json and images named by URL-safe unpadded SHA-256. .mkbackup also contains package.json as its first entry. Backups are private and unencrypted. Restore replaces data after verification. Limits are 8 GiB total image bytes, 100,000 images, 64 MiB per image and 64 MiB of metadata. Maintain space for the original library, archive and staging directory.
