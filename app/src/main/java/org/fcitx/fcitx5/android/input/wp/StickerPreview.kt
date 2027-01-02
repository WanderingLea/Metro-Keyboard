// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.input.wp

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.keyboard.KeyPressDrawable
import org.fcitx.fcitx5.android.plugin.AddonRuntime
import splitties.dimensions.dp
import java.io.File
import kotlin.math.roundToInt

internal object StickerPreview {
    fun show(anchor: View, file: File, theme: Theme, scope: CoroutineScope,
             config: AddonRuntime.Preview, insert: () -> Unit, share: () -> Unit, group: () -> Unit, front: () -> Unit, delete: () -> Unit, closed: () -> Unit): PopupWindow {
        val ctx = anchor.context
        val screen = ctx.resources.displayMetrics
        val side = minOf(ctx.dp(258), screen.widthPixels - ctx.dp(36), screen.heightPixels - ctx.dp(110))
            .coerceAtLeast(ctx.dp(48))
        val overlay = FrameLayout(ctx).apply { setBackgroundColor(0x66000000) }
        // Consume outside touches so dismissing never sends the sticker underneath.
        val popup = PopupWindow(overlay, -1, -1, false).apply {
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        overlay.setOnClickListener { popup.dismiss() }
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            setBackgroundColor(theme.keyboardColor)
        }
        val xy = IntArray(2)
        anchor.getLocationOnScreen(xy)
        val height = side + ctx.dp(if (config.buttons.isEmpty()) 2 else 50)
        val top = (xy[1] - height - ctx.dp(10)).coerceIn(ctx.dp(8),
            (screen.heightPixels - height - ctx.dp(8)).coerceAtLeast(ctx.dp(8)))
        overlay.addView(panel, FrameLayout.LayoutParams(side, height, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            .apply { topMargin = top })
        panel.addView(View(ctx).apply { setBackgroundColor(theme.accentKeyBackgroundColor) }, -1, ctx.dp(2))
        val image = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = when (config.tap) {
                "share" -> WpL10n.t(ctx, "分享表情", "Share sticker")
                "insert" -> WpL10n.t(ctx, "插入图片", "Insert image")
                else -> WpL10n.t(ctx, "关闭", "Close")
            }
            setOnClickListener {
                popup.dismiss()
                when (config.tap) {
                    "share" -> share()
                    "insert" -> insert()
                }
            }
        }
        panel.addView(image, -1, side)
        val actions = LinearLayout(ctx)
        if (config.buttons.isNotEmpty()) panel.addView(actions, -1, ctx.dp(48))
        fun button(text: String, color: Int, fill: Int, action: () -> Unit) {
            actions.addView(TextView(ctx).apply {
                this.text = text
                gravity = Gravity.CENTER
                textSize = 14f
                setTextColor(color)
                background = KeyPressDrawable(ColorDrawable(fill),
                    ColorDrawable(ColorUtils.blendARGB(fill, theme.keyboardColor, 0.45f)))
                setOnClickListener { popup.dismiss(); action() }
            }, LinearLayout.LayoutParams(0, -1, 1f))
        }
        for (command in config.buttons) when (command) {
            "front" -> button(WpL10n.t(ctx, "移到最前", "Move to front"), theme.accentKeyTextColor, theme.accentKeyBackgroundColor, front)
            "group" -> button(WpL10n.t(ctx, "分组…", "Group…"), theme.keyTextColor, theme.keyBackgroundColor, group)
            "delete" -> button(WpL10n.t(ctx, "删除", "Delete"), 0xFFFF5252.toInt(), theme.keyBackgroundColor, delete)
            "share" -> button(WpL10n.t(ctx, "分享", "Share"), theme.keyTextColor, theme.keyBackgroundColor, share)
            "insert" -> button(WpL10n.t(ctx, "插入", "Insert"), theme.accentKeyTextColor, theme.accentKeyBackgroundColor, insert)
        }
        popup.showAtLocation(anchor, Gravity.TOP or Gravity.START, 0, 0)
        val job = scope.launch {
            val drawable = withContext(Dispatchers.IO) {
                runCatching { decode(file, side, image) }.getOrNull()
            }
            if (!popup.isShowing) return@launch
            val thumb = ((anchor as? FrameLayout)?.getChildAt(0) as? ImageView)?.drawable
            image.setImageDrawable(drawable ?: thumb?.constantState?.newDrawable())
            (drawable as? Animatable)?.start()
        }
        popup.setOnDismissListener {
            job.cancel()
            (image.drawable as? Animatable)?.stop()
            image.setImageDrawable(null)
            closed()
        }
        return popup
    }

    @Suppress("DEPRECATION")
    private fun decode(file: File, side: Int, image: ImageView): Drawable? {
        if (Build.VERSION.SDK_INT >= 28) {
            val result = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val scale = side.toFloat() / maxOf(info.size.width, info.size.height)
                if (scale < 1f) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1))
            }
            if (result is AnimatedImageDrawable) result.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            return result
        }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, opts)
        if (file.extension == "gif" && opts.outWidth.toLong() * opts.outHeight in 1L..4000000L) {
            Movie.decodeFile(file.path)?.let { return GifDrawable(it) }
        }
        opts.inJustDecodeBounds = false
        while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > side * 2) opts.inSampleSize *= 2
        return BitmapFactory.decodeFile(file.path, opts)?.let { BitmapDrawable(image.resources, it) }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    private class GifDrawable(val movie: Movie) : Drawable(), Animatable {
        private var startTime = 0L
        override fun getIntrinsicWidth() = movie.width()
        override fun getIntrinsicHeight() = movie.height()
        override fun start() { startTime = SystemClock.uptimeMillis(); invalidateSelf() }
        override fun stop() { startTime = 0L }
        override fun isRunning() = startTime != 0L
        override fun draw(canvas: Canvas) {
            if (!isRunning) return
            movie.setTime(((SystemClock.uptimeMillis() - startTime) % movie.duration().coerceAtLeast(1)).toInt())
            canvas.save()
            canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
            canvas.scale(bounds.width().toFloat() / intrinsicWidth, bounds.height().toFloat() / intrinsicHeight)
            movie.draw(canvas, 0f, 0f)
            canvas.restore()
            invalidateSelf()
        }
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: android.graphics.ColorFilter?) = Unit
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }
}
