/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Unified Windows Phone / Windows 10 Mobile Metro floating context menu (MenuFlyout).
 * Replaces stock Android/OEM rounded PopupMenu across keyboard windows and settings screens.
 */
package org.fcitx.fcitx5.android.input.wp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.widget.PopupWindowCompat
import org.fcitx.fcitx5.android.data.theme.Theme
import kotlin.math.roundToInt

class WpMetroPopupMenu(
    private val ctx: Context,
    private val theme: Theme? = null,
    private val inSettings: Boolean = false
) {
    private sealed class Entry {
        data class Item(
            val title: CharSequence,
            @DrawableRes val iconRes: Int? = null,
            val iconDrawable: Drawable? = null,
            val checked: Boolean = false,
            val destructive: Boolean = false,
            val onClick: () -> Unit
        ) : Entry()

        data object Separator : Entry()
    }

    private var headerText: CharSequence? = null
    private val entries = mutableListOf<Entry>()
    private var dismissListener: (() -> Unit)? = null
    private var popupWindow: PopupWindow? = null

    fun setHeader(title: CharSequence): WpMetroPopupMenu {
        headerText = title
        return this
    }

    fun setHeader(@StringRes titleRes: Int): WpMetroPopupMenu = setHeader(ctx.getString(titleRes))

    fun addItem(
        title: CharSequence,
        @DrawableRes iconRes: Int? = null,
        iconDrawable: Drawable? = null,
        checked: Boolean = false,
        destructive: Boolean = false,
        onClick: () -> Unit
    ): WpMetroPopupMenu {
        entries.add(Entry.Item(title, iconRes, iconDrawable, checked, destructive, onClick))
        return this
    }

    fun addItem(
        @StringRes titleRes: Int,
        @DrawableRes iconRes: Int? = null,
        checked: Boolean = false,
        destructive: Boolean = false,
        onClick: () -> Unit
    ): WpMetroPopupMenu = addItem(ctx.getString(titleRes), iconRes, null, checked, destructive, onClick)

    fun addSeparator(): WpMetroPopupMenu {
        if (entries.isNotEmpty() && entries.last() !is Entry.Separator) {
            entries.add(Entry.Separator)
        }
        return this
    }

    fun setOnDismissListener(listener: () -> Unit): WpMetroPopupMenu {
        dismissListener = listener
        return this
    }

    fun dismiss() {
        popupWindow?.dismiss()
        popupWindow = null
    }

    val isShowing: Boolean
        get() = popupWindow?.isShowing == true

    fun show(anchor: View, fitContent: Boolean = false, joinTab: Boolean = false) {
        dismiss()
        if (entries.isEmpty() && headerText.isNullOrEmpty()) return

        val d = ctx.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()

        val isDark = if (inSettings) true else (theme?.isDark ?: true)
        @ColorInt val accent = theme?.accentKeyBackgroundColor ?: WpMetroStyle.currentAccent()
        @ColorInt val surfaceBg = when {
            inSettings -> 0xFF0A0A0A.toInt()
            isDark -> 0xFF121212.toInt()
            else -> 0xFFF5F5F5.toInt()
        }
        @ColorInt val borderCol = if (isDark) 0xFF5A5A5A.toInt() else 0xFF9E9E9E.toInt()
        @ColorInt val dividerCol = if (isDark) 0xFF2E2E2E.toInt() else 0xFFD4D4D4.toInt()
        @ColorInt val textCol = if (isDark) Color.WHITE else 0xFF111111.toInt()
        @ColorInt val dangerCol = if (isDark) 0xFFFF6B6B.toInt() else 0xFFC50F1F.toInt()

        val rootContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(surfaceBg)
                setStroke(dp(1.5f), borderCol)
            }
            val pad = dp(1.5f)
            setPadding(pad, pad, pad, pad)
        }

        // The tab and popup live in different windows. Draw the shared opening
        // in screen coordinates so clipping against either edge keeps it aligned.
        val oldBackground = anchor.background
        val oldForeground = anchor.foreground
        if (joinTab) {
            val stroke = dp(1.5f).toFloat()
            val border = Paint().apply { color = borderCol }
            val tabPos = IntArray(2)
            val menuPos = IntArray(2)
            fun outline(tab: Boolean) = object : ColorDrawable(surfaceBg) {
                override fun draw(canvas: Canvas) {
                    super.draw(canvas)
                    val w = bounds.width().toFloat()
                    val h = bounds.height().toFloat()
                    canvas.drawRect(0f, 0f, stroke, h, border)
                    canvas.drawRect(w - stroke, 0f, w, h, border)
                    if (tab) {
                        canvas.drawRect(0f, 0f, w, stroke, border)
                    } else {
                        anchor.getLocationOnScreen(tabPos)
                        rootContainer.getLocationOnScreen(menuPos)
                        val left = (tabPos[0] - menuPos[0]).toFloat()
                        canvas.drawRect(0f, 0f, (left + stroke).coerceIn(0f, w), stroke, border)
                        canvas.drawRect((left + anchor.width - stroke).coerceIn(0f, w), 0f, w, stroke, border)
                        canvas.drawRect(0f, h - stroke, w, h, border)
                    }
                }
            }
            anchor.foreground = null
            anchor.background = outline(true)
            rootContainer.background = outline(false)
        }

        // Optional accent header
        headerText?.takeIf { it.isNotEmpty() }?.let { hdr ->
            val hdrView = TextView(ctx).apply {
                text = hdr
                textSize = 13.5f
                typeface = WpMetroFonts.semibold(ctx)
                setTextColor(accent)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(14f), dp(10f), dp(14f), dp(9f))
            }
            rootContainer.addView(
                hdrView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            rootContainer.addView(
                View(ctx).apply { setBackgroundColor(dividerCol) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f))
            )
        }

        // Trim trailing separator
        while (entries.lastOrNull() is Entry.Separator) {
            entries.removeAt(entries.lastIndex)
        }

        val listContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        val hasAnyIcon = entries.any { it is Entry.Item && (it.iconRes != null || it.iconDrawable != null) }

        var widestRow = 0
        for (entry in entries) {
            when (entry) {
                is Entry.Separator -> {
                    listContainer.addView(
                        View(ctx).apply { setBackgroundColor(dividerCol) },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)).apply {
                            topMargin = dp(3f)
                            bottomMargin = dp(3f)
                        }
                    )
                }

                is Entry.Item -> {
                    val row = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        minimumHeight = dp(44f)
                        isClickable = true
                        isFocusable = true
                        background = StateListDrawable().apply {
                            addState(
                                intArrayOf(android.R.attr.state_pressed),
                                ColorDrawable(ColorUtils.setAlphaComponent(accent, 75))
                            )
                            addState(
                                intArrayOf(),
                                if (entry.checked) ColorDrawable(ColorUtils.setAlphaComponent(accent, 30))
                                else ColorDrawable(Color.TRANSPARENT)
                            )
                        }
                    }

                    if (entry.checked) {
                        row.addView(
                            View(ctx).apply { setBackgroundColor(accent) },
                            LinearLayout.LayoutParams(dp(3f), ViewGroup.LayoutParams.MATCH_PARENT)
                        )
                    }

                    val contentRow = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(
                            if (entry.checked) dp(11f) else dp(14f),
                            dp(10f),
                            dp(16f),
                            dp(10f)
                        )
                    }

                    val itemColor = if (entry.destructive) dangerCol else textCol

                    if (hasAnyIcon) {
                        val iconView = ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            val dr = entry.iconDrawable?.mutate()
                                ?: entry.iconRes?.let { ContextCompat.getDrawable(ctx, it)?.mutate() }
                            if (dr != null) {
                                dr.setTint(itemColor)
                                setImageDrawable(dr)
                            } else {
                                visibility = View.INVISIBLE
                            }
                        }
                        contentRow.addView(
                            iconView,
                            LinearLayout.LayoutParams(dp(18f), dp(18f)).apply {
                                marginEnd = dp(12f)
                            }
                        )
                    }

                    val label = TextView(ctx).apply {
                        text = entry.title
                        textSize = 15f
                        typeface = if (entry.checked) WpMetroFonts.semibold(ctx) else WpMetroFonts.regular(ctx)
                        setTextColor(itemColor)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    contentRow.addView(
                        label,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    )

                    row.addView(
                        contentRow,
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    )

                    if (fitContent) {
                        // Measure natural text and icon widths before MATCH_PARENT expands rows.
                        row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
                        widestRow = maxOf(widestRow, row.measuredWidth)
                    }
                    WpMetroTilt.attach(row, maxTiltDeg = 2.0f, pressScale = 0.985f)
                    row.setOnClickListener {
                        dismiss()
                        entry.onClick()
                    }
                    listContainer.addView(
                        row,
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    )
                }
            }
        }

        val maxListHeight = if (inSettings) dp(360f) else dp(248f)
        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(
                listContainer,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        rootContainer.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        val outerWrapper = android.widget.FrameLayout(ctx).apply {
            val hPad = if (joinTab) 0 else dp(4f)
            setPadding(hPad, 0, hPad, 0)
            addView(
                rootContainer,
                android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val screenLimit = (ctx.resources.displayMetrics.widthPixels - dp(24f)).coerceAtLeast(1)
        val maxWidth = if (joinTab) screenLimit else screenLimit.coerceAtMost(dp(272f))
        val minWidth = when {
            joinTab -> maxOf(anchor.width, dp(94f))
            fitContent -> dp(88f)
            else -> dp(164f)
        }.coerceAtMost(maxWidth)
        val naturalWidth = widestRow + rootContainer.paddingLeft + rootContainer.paddingRight +
            outerWrapper.paddingLeft + outerWrapper.paddingRight
        val widthSpec = if (fitContent && headerText.isNullOrEmpty()) {
            View.MeasureSpec.makeMeasureSpec(naturalWidth.coerceIn(minWidth, maxWidth), View.MeasureSpec.EXACTLY)
        } else View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST)
        outerWrapper.measure(
            widthSpec,
            View.MeasureSpec.makeMeasureSpec(maxListHeight + dp(48f), View.MeasureSpec.AT_MOST)
        )
        val popupWidth = outerWrapper.measuredWidth.coerceIn(minWidth, maxWidth)
        val desiredHeight = outerWrapper.measuredHeight.coerceAtMost(maxListHeight + dp(48f))

        val pw = PopupWindow(outerWrapper, popupWidth, desiredHeight, inSettings).apply {
            isOutsideTouchable = true
            isTouchable = true
            isFocusable = inSettings
            isClippingEnabled = true
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            elevation = 0f
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setOnDismissListener {
                if (popupWindow === this) {
                    popupWindow = null
                }
                if (joinTab) {
                    anchor.background = oldBackground
                    anchor.foreground = oldForeground
                }
                dismissListener?.invoke()
            }
        }

        // Overlap tall anchors (like multi-line clipboard cards) so the flyout stays neatly visible
        val overlap = !joinTab && anchor.height > dp(56f)
        PopupWindowCompat.setOverlapAnchor(pw, overlap)

        // Join one vertical edge without shifting the tab strip.
        val alignRight = if (joinTab) {
            val position = IntArray(2)
            val visible = android.graphics.Rect()
            anchor.getLocationOnScreen(position)
            anchor.getWindowVisibleDisplayFrame(visible)
            position[0] + popupWidth > visible.right
        } else false
        val gravity = when {
            alignRight -> Gravity.RIGHT
            joinTab -> Gravity.LEFT
            else -> Gravity.START
        }
        val xOff = if (overlap) dp(8f) else 0
        val yOff = if (joinTab) 0 else if (overlap) dp(8f) else dp(2f)

        popupWindow = pw
        PopupWindowCompat.showAsDropDown(pw, anchor, xOff, yOff, gravity)
    }
}
