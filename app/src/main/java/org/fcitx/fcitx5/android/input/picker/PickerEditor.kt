/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.picker

import android.content.ClipboardManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.InputFeedbacks
import org.fcitx.fcitx5.android.data.clipboard.ClipboardManager as History
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.AutoScaleTextView
import org.fcitx.fcitx5.android.input.keyboard.CustomGestureView
import org.fcitx.fcitx5.android.input.keyboard.KeyPressDrawable
import org.fcitx.fcitx5.android.input.wp.WpL10n
import splitties.dimensions.dp

/** An IME cannot ask itself for another keyboard. Keep the draft local to the picker. */
internal open class PickerSheet(private val host: ViewGroup, protected val theme: Theme) {
    protected val ctx = host.context
    private var loadJob: Job? = null
    private var panel: LinearLayout? = null
    protected fun tr(zh: String, en: String) = WpL10n.t(ctx, zh, en)
    protected fun message(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()

    private var leaving: View? = null

    // Tab changes and IME detach must clear both animations synchronously.
    fun close() {
        loadJob?.cancel()
        loadJob = null
        listOfNotNull(panel, leaving).forEach {
            it.animate().cancel()
            host.removeView(it)
        }
        panel = null
        leaving = null
    }

    protected fun dismiss() {
        val sheet = panel ?: return
        loadJob?.cancel()
        loadJob = null
        panel = null
        leaving = sheet
        sheet.animate().cancel()
        sheet.animate().translationY(host.height.toFloat())
            .setInterpolator(AccelerateInterpolator()).setDuration(150)
            .withEndAction {
                host.removeView(sheet)
                if (leaving === sheet) leaving = null
            }.start()
    }

    protected fun open(): LinearLayout {
        close()
        return object : LinearLayout(ctx) {
            override fun onInterceptTouchEvent(event: android.view.MotionEvent): Boolean =
                this === leaving || super.onInterceptTouchEvent(event)
        }.apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            setBackgroundColor(theme.keyboardColor)
            host.addView(this, -1, -1)
            panel = this
            translationY = host.height.toFloat()
            animate().translationY(0f).setInterpolator(DecelerateInterpolator(1.5f))
                .setDuration(210).start()
        }
    }

    private fun keyColors(normal: Int) = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
        intArrayOf(theme.accentKeyTextColor, normal)
    )

    private fun View.pressFeedback(accent: Boolean = false) {
        val idle = if (accent) theme.accentKeyBackgroundColor else theme.keyBackgroundColor
        val down = if (accent) ColorUtils.blendARGB(idle, theme.backgroundColor, 0.30f)
            else theme.accentKeyBackgroundColor
        background = KeyPressDrawable(ColorDrawable(idle), ColorDrawable(down))
        val colors = keyColors(if (accent) theme.accentKeyTextColor else theme.keyTextColor)
        when (this) {
            is TextView -> setTextColor(colors)
            is ImageButton -> imageTintList = colors
        }
    }

    private fun LinearLayout.iconKey(
        @DrawableRes icon: Int, description: String, accent: Boolean = false, action: () -> Unit
    ): ImageButton {
        val button = ImageButton(ctx).apply {
            setImageResource(icon)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(0, 0, 0, 0)
            backgroundTintList = null
            pressFeedback(accent)
            setOnClickListener { action() }
        }
        addView(button, LinearLayout.LayoutParams(ctx.dp(42), -1).apply { setMargins(2, 2, 2, 2) })
        return button
    }

    private fun LinearLayout.row(): LinearLayout = LinearLayout(ctx).also {
        addView(it, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    protected fun keyLabel(label: String, accent: Boolean = false) = TextView(ctx).apply {
        text = label
        gravity = Gravity.CENTER
        textSize = if (label.length > 2) 14f else 18f
        isSingleLine = true
        pressFeedback(accent)
    }

    private fun keyParams() = LinearLayout.LayoutParams(0, -1, 1f).apply {
        setMargins(2, 2, 2, 2)
    }

    private fun LinearLayout.key(label: String, accent: Boolean = false, action: () -> Unit): TextView {
        val button = keyLabel(label, accent)
        button.setOnClickListener { action() }
        addView(button, keyParams())
        return button
    }

    private fun LinearLayout.backspace(action: () -> Unit) {
        val button = object : CustomGestureView(ctx) {
            override fun onDetachedFromWindow() {
                cancelGestures()
                super.onDetachedFromWindow()
            }

            override fun onVisibilityChanged(changedView: View, visibility: Int) {
                super.onVisibilityChanged(changedView, visibility)
                if (visibility != View.VISIBLE) cancelGestures()
            }
        }.apply {
            contentDescription = tr("退格", "Backspace")
            soundEffect = InputFeedbacks.SoundEffect.Delete
            addView(keyLabel("⌫").apply {
                isDuplicateParentStateEnabled = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, -1, -1)
            setOnClickListener { action() }
            repeatEnabled = true
            onRepeatListener = { action() }
        }
        addView(button, keyParams())
    }

    private suspend fun clipboardTexts(): List<String> {
        val texts = linkedSetOf<String>()
        // Explicit request only. Some Android apps copy several items in one ClipData.
        val clip = runCatching { ctx.getSystemService(ClipboardManager::class.java)?.primaryClip }.getOrNull()
        if (clip != null && clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") != true) {
            for (i in 0 until clip.itemCount) clip.getItemAt(i).text?.let { texts.add(it.toString()) }
        }
        texts.addAll(History.pickerTexts())
        return texts.map { it.replace("\r", "").replace("\n", "").trim() }
            .filter { it.isNotEmpty() && it != PickerPagesAdapter.ADD_CUSTOM_TOKEN }.distinct()
    }

    protected fun draft(hintText: String, symbols: Boolean = false, multiple: Boolean = false, save: (String) -> Boolean) {
        val box = open()
        val row = box.row()
        val input = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            showSoftInputOnFocus = false
            isSingleLine = true
            hint = hintText
            textSize = 18f
            setTextColor(theme.keyTextColor)
            setHintTextColor(theme.altKeyTextColor)
            setPadding(ctx.dp(6), 0, ctx.dp(6), 0)
            setBackgroundColor(theme.altKeyBackgroundColor)
        }
        row.addView(input, LinearLayout.LayoutParams(0, -1, 1f))
        input.requestFocus()
        fun insert(value: String) {
            val start = minOf(input.selectionStart, input.selectionEnd).coerceAtLeast(0)
            val end = maxOf(input.selectionStart, input.selectionEnd).coerceAtLeast(start)
            input.text.replace(start, end, value)
            input.setSelection(start + value.length)
        }
        val manual = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        box.addView(manual, LinearLayout.LayoutParams(-1, 0, 4f))
        val entries = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val history = ScrollView(ctx).apply {
            visibility = View.GONE
            addView(entries)
        }
        box.addView(history, LinearLayout.LayoutParams(-1, 0, 4f))
        val saved = mutableSetOf<String>()
        val clipboard = tr("剪贴板", "Clipboard")
        lateinit var toggle: ImageButton
        fun showHistory(visible: Boolean) {
            manual.visibility = if (visible) View.GONE else View.VISIBLE
            history.visibility = if (visible) View.VISIBLE else View.GONE
            toggle.setImageResource(if (visible) R.drawable.ic_wp_keyboard_24 else R.drawable.ic_clipboard)
            toggle.contentDescription = if (visible) tr("返回键盘", "Back to keyboard") else clipboard
        }
        fun markSaved() {
            for (i in 0 until entries.childCount) {
                val line = entries.getChildAt(i) as TextView
                val value = line.tag as? String ?: continue
                val done = value in saved
                line.text = (if (done) "✓  " else "") + value.take(180)
                line.setTextColor(keyColors(if (done) theme.accentKeyBackgroundColor else theme.keyTextColor))
            }
        }
        var importing = false
        toggle = row.iconKey(R.drawable.ic_clipboard, clipboard) {
            if (history.visibility == View.VISIBLE) {
                showHistory(false)
                return@iconKey
            }
            importing = true
            showHistory(true)
            val scroll = history.scrollY
            loadJob?.cancel()
            loadJob = host.findViewTreeLifecycleOwner()?.lifecycleScope?.launch {
                val texts = clipboardTexts()
                if (panel !== box) return@launch
                entries.removeAllViews()
                fun line(): TextView = TextView(ctx).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    textSize = 16f
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
                    pressFeedback()
                    entries.addView(this, LinearLayout.LayoutParams(-1, ctx.dp(44)).apply { bottomMargin = 3 })
                }
                if (!AppPrefs.getInstance().clipboard.clipboardListening.getValue()) {
                    line().apply {
                        textSize = 13f
                        text = tr("剪贴板历史已关闭，仅显示当前内容", "History is off. Current clipboard only.")
                    }
                } else if (texts.isEmpty()) {
                    line().text = tr("暂无可添加的剪贴板内容", "No clipboard text available")
                }
                texts.forEach { value ->
                    line().apply {
                        tag = value
                        setOnClickListener {
                            input.setText(value)
                            input.setSelection(value.length)
                        }
                    }
                }
                markSaved()
                history.post { history.scrollTo(0, scroll) }
            }
        }
        row.iconKey(R.drawable.ic_baseline_check_24, tr("保存", "Save"), true) {
            val value = input.text.toString().trim()
            if (value.isEmpty() || value == PickerPagesAdapter.ADD_CUSTOM_TOKEN) {
                message(tr("请输入有效内容", "Enter a valid item"))
            } else {
                if (!save(value)) return@iconKey
                if (multiple && importing) {
                    saved.add(value)
                    input.text.clear()
                    input.hint = tr("已保存，继续选择", "Saved. Pick next")
                    markSaved()
                    showHistory(true)
                } else dismiss()
            }
        }
        row.key("×") { dismiss() }.apply {
            contentDescription = tr("关闭", "Close")
            layoutParams = LinearLayout.LayoutParams(ctx.dp(48), -1).apply { setMargins(2, 2, 2, 2) }
        }
        val keys = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        manual.addView(keys, LinearLayout.LayoutParams(-1, 0, 3f))
        val layouts = listOf(
            listOf("()^_・ωﾟД∀´", "><*-+~!?♡☆", "╯ノツ人°▽；﹏•●"),
            listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"),
            listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"),
            listOf("1234567890", "[]{}<>/\\|=", ":;.,'\"@#%&"),
            listOf("！～（ ）「」【】", "￣︶︿ヘД益口皿艸", "づっつงᕦᕤಠಥヮ")
        )
        fun layout(index: Int) {
            keys.removeAllViews()
            layouts[index].forEach { symbols ->
                val line = keys.row()
                symbols.forEach { symbol -> line.key(symbol.toString()) { insert(symbol.toString()) } }
            }
        }
        layout(if (symbols) 3 else 0)
        manual.row().apply {
            listOf("^_^", "abc", "ABC", "123", "☆").forEachIndexed { i, label ->
                key(label) { layout(i) }
            }
            key("␣") { insert(" ") }
            backspace {
                if (panel !== box || !input.isShown) return@backspace
                if (!input.hasSelection()) {
                    if (input.selectionStart <= 0) return@backspace
                    val end = input.selectionStart
                    input.setSelection(Character.offsetByCodePoints(input.text, end, -1), end)
                }
                insert("")
            }
        }
    }

    // Keep a full touch target while drawing a thinner control inside it.
    protected fun LinearLayout.menuButton(
        label: String, primary: Boolean = false, outlined: Boolean = false,
        @DrawableRes icon: Int = 0, star: Boolean = false, action: () -> Unit
    ) {
        val accent = theme.accentKeyBackgroundColor
        fun surface(fill: Int) = InsetDrawable(GradientDrawable().apply {
            setColor(fill)
            cornerRadius = 0f
            if (outlined) setStroke(ctx.dp(1), accent)
        }, ctx.dp(4), ctx.dp(6), ctx.dp(4), ctx.dp(6))

        val idle = if (primary) accent else theme.keyBackgroundColor
        val down = if (primary) ColorUtils.blendARGB(accent, theme.backgroundColor, 0.30f) else accent
        val button = if (icon != 0) {
            ImageButton(ctx).apply {
                setImageResource(icon)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                backgroundTintList = null
                imageTintList = if (primary) ColorStateList.valueOf(Color.WHITE) else keyColors(theme.keyTextColor)
                contentDescription = label
            }
        } else {
            AutoScaleTextView(ctx).apply {
                gravity = Gravity.CENTER
                textSize = if (star) 23f else 15f
                scaleMode = AutoScaleTextView.Mode.Proportional
                text = if (star) PickerData.CustomCategory.label else label
                if (star) contentDescription = label
                setTextColor(keyColors(if (primary) theme.accentKeyTextColor else theme.keyTextColor))
            }
        }
        button.background = KeyPressDrawable(surface(idle), surface(down))
        button.setPadding(ctx.dp(10), 0, ctx.dp(10), 0)
        button.setOnClickListener { action() }
        addView(button, LinearLayout.LayoutParams(0, -1, 1f))
    }

    protected fun LinearLayout.menuRow() = LinearLayout(ctx).also {
        it.isBaselineAligned = false
        it.weightSum = 3f
        addView(it, LinearLayout.LayoutParams(-1, ctx.dp(48)))
    }

    protected fun destinations(
        box: LinearLayout, destinations: List<PickerData.Category>,
        create: () -> Unit, select: (PickerData.Category) -> Unit
    ) {
        box.removeAllViews()
        box.menuRow().apply {
            addView(TextView(ctx).apply {
                text = tr("移动到分组", "Move to group")
                textSize = 17f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(theme.keyTextColor)
                setPadding(ctx.dp(8), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, -1, 2f))
            menuButton(tr("取消", "Cancel")) { dismiss() }
        }
        val groups = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        box.addView(ScrollView(ctx).apply { addView(groups) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val recent = PickerData.RecentlyUsedCategory
        val favorites = PickerData.CustomCategory
        var line = groups.menuRow()
        destinations.forEachIndexed { index, target ->
            if (index > 0 && index % 3 == 0) line = groups.menuRow()
            val label = when (target) {
                recent -> tr("最近使用", "Recent")
                favorites -> tr("收藏", "Favorites")
                else -> target.label
            }
            line.menuButton(label, outlined = true, icon = target.icon, star = target == favorites) {
                select(target)
            }
        }
        if (destinations.size % 3 == 0) line = groups.menuRow()
        line.menuButton(tr("新建分组", "New group"), primary = true, icon = R.drawable.ic_baseline_plus_24, action = create)
    }
}

internal class PickerEditor(
    private val host: PickerLayout, theme: Theme, private val pages: PickerPagesAdapter
) : PickerSheet(host, theme) {
    private val current get() = pages.getCategoryList()[host.pager.currentItem]

    fun add() = editDraft(createGroup = false)

    fun addGroup() = editDraft(createGroup = true)

    private fun editDraft(createGroup: Boolean, movingItem: String? = null) {
        val category = current
        val hint = when {
            createGroup -> tr("新分组名称", "New group name")
            pages.key == PickerWindow.Key.Symbol -> tr("输入符号", "Symbol")
            pages.key == PickerWindow.Key.Emoji -> tr("输入表情", "Emoji")
            else -> tr("输入颜文字", "Kaomoji")
        }
        draft(hint, !createGroup && pages.key == PickerWindow.Key.Symbol, !createGroup) { value ->
            if (!createGroup) return@draft updateItem(value, null, category)
            when {
                value.codePointCount(0, value.length) > 16 ->
                    message(tr("分组名最多 16 个字符", "Use up to 16 characters"))
                pages.getCategoryList().any { it.label == value } ->
                    message(tr("分组已存在", "Group already exists"))
                pages.createGroup(value, category, movingItem) -> {
                    val groups = pages.getCategoryList()
                    host.tabsUi.setTabs(groups)
                    host.pager.setCurrentItem(groups.lastIndex, false)
                    host.tabsUi.activateTab(groups.lastIndex)
                    return@draft true
                }
                else -> message(tr("未能新建分组", "Could not create group"))
            }
            false
        }
    }

    private fun showGroups(box: LinearLayout, item: String, category: PickerData.Category) {
        val recent = PickerData.RecentlyUsedCategory
        val favorites = PickerData.CustomCategory
        val targets = listOf(recent, favorites) + pages.getCategoryList().filterNot {
            it == recent || it == favorites
        }
        val destinations = targets.filterNot { it == category }
        destinations(box, destinations, { editDraft(createGroup = true, movingItem = item) }) { target ->
            if (updateItem(item, category, target)) dismiss()
        }
    }

    private fun updateItem(item: String, from: PickerData.Category?, to: PickerData.Category?): Boolean {
        if (pages.updateItem(item, from, to)) return true
        message(tr("未能保存更改", "Could not save changes"))
        return false
    }

    fun manage(item: String) {
        val category = current
        val box = open()
        box.setPadding(ctx.dp(6), 0, ctx.dp(6), ctx.dp(4))
        box.addView(AutoScaleTextView(ctx).apply {
            gravity = Gravity.CENTER
            textSize = 38f
            scaleMode = AutoScaleTextView.Mode.Proportional
            text = pages.display(category, item)
            setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
            setTextColor(theme.keyTextColor)
            setOnClickListener { dismiss() }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        pages.variants(item)?.let { variants ->
            val options = LinearLayout(ctx)
            variants.forEach { value ->
                options.addView(keyLabel(value).apply {
                    textSize = 21f
                    setOnClickListener {
                        pages.commit(value)
                        dismiss()
                    }
                }, LinearLayout.LayoutParams(ctx.dp(48), -1))
            }
            box.addView(HorizontalScrollView(ctx).apply {
                addView(options)
            }, LinearLayout.LayoutParams(-1, ctx.dp(48)))
        }
        box.menuRow().apply {
            menuButton(tr("移动到…", "Move to…"), primary = true) { showGroups(box, item, category) }
            menuButton(tr("删除", "Delete")) {
                if (updateItem(item, category, null)) dismiss()
            }
            menuButton(tr("取消", "Cancel")) { dismiss() }
        }
    }
}
