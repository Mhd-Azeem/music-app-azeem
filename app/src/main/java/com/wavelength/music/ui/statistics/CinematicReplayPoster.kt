package com.wavelength.music.ui.statistics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.wavelength.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun renderStoryPoster(context: Context, story: ReplayStory, period: String): Bitmap {
    val cover = loadPosterImage(context, story.art.ifBlank { story.lines.firstOrNull { it.art.isNotBlank() }?.art.orEmpty() }, offline = true)
    return withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val lime = Color.rgb(183, 243, 76)
            paint.shader = LinearGradient(0f, 0f, 1080f, 1920f,
                intArrayOf(0xff253321.toInt(), 0xff101511.toInt(), 0xff090c0a.toInt()),
                null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, 1080f, 1920f, paint)
            paint.shader = null
            paint.color = 0x23B7F34C
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            repeat(9) { index -> canvas.drawCircle(1040f, 220f, 132f + 39f * index, paint) }
            paint.style = Paint.Style.FILL

            fun text(value: String, left: Int, top: Float, width: Int, size: Float, color: Int, bold: Boolean, maxLines: Int): Float {
                val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = size
                    this.color = color
                    typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                }
                val layout = StaticLayout.Builder.obtain(value, 0, value.length, textPaint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
                    .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
                canvas.save()
                canvas.translate(left.toFloat(), top)
                layout.draw(canvas)
                canvas.restore()
                return top + layout.height
            }
            ContextCompat.getDrawable(context, R.drawable.ic_launcher_monogram_az)?.apply {
                setBounds(80, 71, 148, 139)
                draw(canvas)
            }
            text("AZ MUSIC REPLAY 3.0", 168, 84f, 830, 38f, lime, true, 1)
            var y = text(story.title, 80, 210f, 920, 46f, Color.WHITE, true, 2) + 35f
            y = text(story.headline, 80, y, 920, 78f, lime, true, 3) + 32f
            y = text(story.detail, 80, y, 920, 36f, Color.WHITE, false, 4) + 30f
            if (cover != null) {
                val side = minOf(cover.width, cover.height)
                val x = (cover.width - side) / 2
                val top = (cover.height - side) / 2
                val displayed = if (story.lines.isEmpty()) 660f else 250f
                canvas.drawBitmap(cover, Rect(x, top, x + side, top + side),
                    RectF(80f, y, 80f + displayed, y + displayed), paint)
                y += displayed + 48f
            }
            var displayedRows = 0
            for (line in story.lines) {
                if (y > 1640f) break
                val next = text(line.label, 80, y, 570, 35f, Color.WHITE, true, 2)
                val metric = text(line.value, 670, y, 330, 28f, lime, false, 2)
                y = maxOf(next, metric) + 12f
                line.fraction?.let {
                    paint.color = 0x385b7450
                    canvas.drawRoundRect(80f, y, 1000f, y + 6f, 3f, 3f, paint)
                    paint.color = lime
                    canvas.drawRoundRect(80f, y, 80f + 920f * it.coerceIn(0f, 1f), y + 6f, 3f, 3f, paint)
                    y += 10f
                }
                y += 22f
                displayedRows++
            }
            if (displayedRows < story.lines.size) {
                text("+ ${story.lines.size - displayedRows} more in Replay", 80, minOf(y, 1720f), 920, 28f, lime, false, 1)
            }
            text(period, 80, 1800f, 920, 30f, lime, false, 2)
            bitmap
        } catch (failure: Throwable) {
            bitmap.recycle()
            throw failure
        }
    }
}
