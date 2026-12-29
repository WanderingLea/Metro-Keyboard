# Metro Keyboard 开放插件协议（MKP v1）

本文档说明第三方 Android 应用如何以零后台驻留、零悬浮球的方式接入 **Metro Keyboard**（`org.metrokeyboard.android`）。

图库插件使用原生 [.mkaddon v2](MKADDON_SPEC.md) 格式，直接在键盘内安装。下文仅介绍涉及外部 APK 的两种方式。
1. **Fcitx5 引擎插件**：兼容原版 `fcitx5-android` 的语言/引擎插件 APK（如 Rime、Anthy、Hangul、Chewing、Jyutping、ClearURLs 等）。
2. **Metro 开放插件协议（MKP v1）**：面向高自由度功能扩展（表情包/图库面板直接发图、快捷工具动作、文本转换等）。

---

## 1. 声明插件（以表情包/图库 App 为例）

第三方应用无需重写为输入法插件，只需在自己的 `AndroidManifest.xml` 中暴露一个 `ContentProvider` 并附上 `@xml/metro_plugin` 声明即可。

### 1.1 `AndroidManifest.xml`
```xml
<provider
    android:name=".MetroStickerProvider"
    android:authorities="${applicationId}.metro_plugin"
    android:exported="true"
    android:grantUriPermissions="true">
    <intent-filter>
        <action android:name="org.metrokeyboard.plugin.PROVIDER" />
    </intent-filter>
    <meta-data
        android:name="org.metrokeyboard.plugin.manifest"
        android:resource="@xml/metro_plugin" />
</provider>
```

### 1.2 `res/xml/metro_plugin.xml`
```xml
<metro-plugin>
    <id>com.example.stickers</id>
    <apiVersion>1</apiVersion>
    <name>示例表情库</name>
    <description>快速浏览与直接发送本地表情包及动图</description>
    <!-- 可选值（逗号分隔）：sticker_panel, toolbar_action, text_transform, candidate_augment -->
    <capabilities>sticker_panel</capabilities>
    <providerAuthority>com.example.stickers.metro_plugin</providerAuthority>
    <!-- 可选：默认入口位置 toolbar（快捷栏）或 more_menu（二级菜单，默认） -->
    <defaultPlacement>more_menu</defaultPlacement>
    <!-- 可选：在 Metro 插件管理页点击「打开插件设置」时跳转的 Activity -->
    <settingsActivity>.MainActivity</settingsActivity>
    <!-- 可选：自定义单色线框矢量图标（经官方收录的插件将默认使用 Metro 专属纯白线框图标） -->
    <icon>@drawable/ic_metro_plugin_icon</icon>
</metro-plugin>
```

---

## 2. `sticker_panel`（表情包/图库面板）接口规范

当用户在键盘快捷栏或二级菜单点开插件时，Metro Keyboard 会在输入法内直接渲染纯黑 Metro 风格网格，并按需向 `content://<providerAuthority>` 发起查询：

### 2.1 查询分类列表
- **URI**：`content://<authority>/categories`
- **返回 Cursor 列**：
  - `id` (`String`)：分类标识（如 `recent`、`all`、文件夹名）
  - `name` (`String`)：显示名称（如 `最近`、`全部`）

### 2.2 查询表情列表
- **URI**：`content://<authority>/stickers?category=<id>&limit=160`
- **返回 Cursor 列**：
  - `id` (`String`)：表情唯一 ID（如文件名）
  - `uri` (`String`)：可读原图 `content://` URI（须允许通过 `ContentResolver.openInputStream` 读取，并支持 `FLAG_GRANT_READ_URI_PERMISSION` 交给目标聊天软件）
  - `thumb_uri` (`String`，可选)：缩略图 `content://` URI；省略时 Metro Keyboard 会自动对 `uri` 做下采样解码缓存
  - `mime_type` (`String`)：`image/png`、`image/gif`、`image/webp`、`image/jpeg` 等
  - `label` (`String`，可选)：无障碍/搜索标签

### 2.3 发图与回落机制（`ContentProvider.call`）
1. **直发**：用户点击表情后，Metro Keyboard 优先调用 Android 官方 `InputConnectionCompat.commitContent()` 将原图/动图直接写入当前聊天输入框（微信、QQ、Telegram、Discord 等）。
2. **使用次数同步**：直发成功后，Metro Keyboard 会异步调用：
   - `method = "record_usage"`，`arg = stickerId`
   - 插件可据此更新本地 `usage.json` / 最近使用排序。
3. **旧输入框回落**：若目标输入框不声明支持该图片 MIME 类型，Metro Keyboard 会调用：
   - `method = "fallback_send"`，`arg = stickerId`，`extras` 含 `uri`、`mime_type`
   - 插件若已自行接管分享发送，返回 `Bundle` 包含 `handled = true`。

---

## 3. `text_transform`（文本转换）接口规范（可选）
- `method = "transform_text"`，`arg = selectedText`，`extras` 含 `text`
- 返回 `Bundle` 包含 `result`（非空字符串将由 Metro Keyboard 上屏替换当前选区）。

---

## 4. 最小 Java 接入参考示例（`MetroStickerProvider.java`）

以下是一个精简的纯 Java `ContentProvider` 骨架，直接挂到现有表情库应用即可接入 Metro Keyboard：

```java
package com.example.stickers;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class MetroStickerProvider extends ContentProvider {

    private static final String[] CAT_COLS = {"id", "name"};
    private static final String[] STICKER_COLS = {"id", "uri", "thumb_uri", "mime_type", "label"};

    @Override
    public boolean onCreate() {
        return true;
    }

    @Nullable
    @Override
    public Cursor query(@NonNull Uri uri, String[] proj, String sel, String[] selArgs, String sort) {
        String path = uri.getPath();
        if ("/categories".equals(path)) {
            MatrixCursor c = new MatrixCursor(CAT_COLS);
            c.addRow(new Object[]{"recent", "最近"});
            c.addRow(new Object[]{"all", "全部"});
            // 按需追加自定义分组：c.addRow(new Object[]{folderId, folderName});
            return c;
        }
        if ("/stickers".equals(path)) {
            String category = uri.getQueryParameter("category"); // "recent" / "all" / 分组 ID
            MatrixCursor c = new MatrixCursor(STICKER_COLS);
            // 遍历本地图库，把每张图的 FileProvider / ShareProvider 可读 content:// URI 填入：
            // for (Sticker s : repo.list(category)) {
            //     c.addRow(new Object[]{s.name, s.shareUri.toString(), null, s.mimeType, s.name});
            // }
            return c;
        }
        return null;
    }

    @Nullable
    @Override
    public Bundle call(@NonNull String method, @Nullable String arg, @Nullable Bundle extras) {
        if ("record_usage".equals(method) && arg != null) {
            // 同步增加使用次数 / 更新最近使用列表
            // repo.recordUsage(arg);
            return Bundle.EMPTY;
        }
        if ("fallback_send".equals(method) && arg != null) {
            // 当目标输入框不支持 commitContent 直发时，可在此走原有的 Intent 分享流程
            // boolean ok = SendHelper.sendById(getContext(), arg);
            Bundle res = new Bundle();
            res.putBoolean("handled", false); // 若已接管发送，改为 true
            return res;
        }
        return null;
    }

    @Nullable @Override public String getType(@NonNull Uri uri) { return null; }
    @Nullable @Override public Uri insert(@NonNull Uri uri, ContentValues v) { return null; }
    @Override public int delete(@NonNull Uri uri, String s, String[] a) { return 0; }
    @Override public int update(@NonNull Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
```

> **URI 权限提示**：`stickers` 列返回的 `uri` 须为支持 `FLAG_GRANT_READ_URI_PERMISSION` 的 `content://` URI（如应用自身的 `FileProvider` 或已设置 `android:grantUriPermissions="true"` 的 `ContentProvider`），并尽量在导出给 Metro Keyboard 前授予读权限或在自定义 `ContentProvider.openFile()` 中允许读取。

---

## 5. 隐私与官方收录原则
- **零后台常驻**：Metro Keyboard 仅在用户点击插件入口时按需查询 `ContentProvider`，不会启动插件后台服务。
- **默认不传递输入内容**：`candidate_augment` 类插件默认关闭输入关键词传递，需用户在「插件管理」中对单个插件手动授权。
- **官方收录图标**：完成 MKP v1 兼容并经项目维护者收录的应用，会在 Metro Keyboard 内获得专属纯白线框风格图标并展示于「官方收录与生态兼容库」。
