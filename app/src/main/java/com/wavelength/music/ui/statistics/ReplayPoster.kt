package com.wavelength.music.ui.statistics

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.wavelength.music.data.model.ReplayType
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.sin

private val lime = 0xffa4ce78.toInt()
private val paper = 0xfff5f7f5.toInt()
private val muted = 0xffccd9d0.toInt()
private val dark = 0xff091310.toInt()

internal fun renderReplayPoster(type: ReplayType, songs: List<PosterCard>, artists: List<PosterCard>, duration: Long, plays: Int): Bitmap {
    val result = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val p = ReplayPainter(Canvas(result))
    p.background()
    p.logo(112f)
    p.text("YOUR MUSIC JOURNEY", 140f, 151f, 800f, 40f, 26f, muted, false)
    p.waveform(355f, 205f, 370f, 38f)
    if (type == ReplayType.BOTH) {
        p.heading("My Top 5 Songs", 228f)
        p.twoThree(songs, 302f, 365f, 320f)
        p.heading("My Top 5 Artists", 1035f)
        if (artists.isEmpty()) p.empty(1115f, 350f)
        else artists.take(5).forEachIndexed { i, item ->
            val w = 190f
            val total = artists.size * w + (artists.size - 1) * 13f
            p.card(item, i + 1, (1080f - total) / 2 + i * (w + 13f), 1110f, w, 410f, circularPortrait = true)
        }
        p.stats(duration, plays, 1600f)
    } else {
        p.heading(if (type == ReplayType.SONGS) "My Top 5 Songs" else "My Top 5 Artists", 250f)
        p.twoThree(if (type == ReplayType.SONGS) songs else artists, 350f, 570f, 472f, circularPortrait = type == ReplayType.ARTISTS)
        p.stats(duration, plays, 1510f)
    }
    return result
}

private class ReplayPainter(private val canvas: Canvas) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private fun color(c: Int) { paint.shader = null; paint.color = c; paint.style = Paint.Style.FILL; paint.clearShadowLayer() }
    private fun rounded(r: RectF, radius: Float, tint: Int) {
        color(tint); canvas.drawRoundRect(r, radius, radius, paint)
    }
    private fun gradient(r: RectF, radius: Float, colors: IntArray) {
        color(Color.WHITE)
        paint.shader = LinearGradient(r.left, r.top, r.right, r.bottom, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(r, radius, radius, paint)
        paint.shader = null
    }
    fun background() {
        paint.shader = LinearGradient(0f, 0f, 1080f, 1920f, intArrayOf(0xff06100d.toInt(), 0xff12221b.toInt(), 0xff050c0a.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1080f, 1920f, paint); paint.shader = null
        for (i in -30..80) {
            color(0x093ecb75); paint.strokeWidth = 1.5f
            val x = i * 32f
            canvas.drawLine(x, 0f, x - 1250f, 1920f, paint)
        }
        glow(60f, 90f, 400f); glow(1030f, 1880f, 500f)
        for (i in 0..25) {
            val d = i * 5.0f
            color(if (i == 0) 0x6696b96b.toInt() else 0x205b9d35)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = if (i == 0) 4f else 1.5f
            val top = Path().apply { moveTo(-30f, 290f + d); cubicTo(190f, 210f + d, 195f, -20f + d, 500f, -100f + d) }
            val bottom = Path().apply { moveTo(-30f, 1740f + d); cubicTo(310f, 2110f + d, 780f, 1620f + d, 1110f, 1800f + d) }
            canvas.drawPath(top, paint); canvas.drawPath(bottom, paint)
        }
        paint.style = Paint.Style.FILL
    }
    private fun glow(x: Float, y: Float, r: Float) {
        color(Color.WHITE)
        paint.shader = RadialGradient(x, y, r, intArrayOf(0x285a8b42, 0x10668a45, 0x00668a45), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, r, paint); paint.shader = null
    }
    fun text(value: String, x: Float, y: Float, w: Float, h: Float, size: Float, tint: Int = paper, bold: Boolean = true, align: Layout.Alignment = Layout.Alignment.ALIGN_CENTER) {
        if (value.isBlank() || w < 1 || h < 1) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        }
        var font = size
        var layout: StaticLayout
        do {
            tp.textSize = font
            layout = StaticLayout.Builder.obtain(value, 0, value.length, tp, w.toInt())
                .setAlignment(align).setIncludePad(false).setLineSpacing(0f, 1f).build()
            if (layout.height <= h || font <= 14f) break
            font -= 1f
        } while (true)
        if (layout.height > h) {
            layout = StaticLayout.Builder.obtain(value, 0, value.length, tp, w.toInt())
                .setAlignment(align).setIncludePad(false)
                .setMaxLines((h / tp.fontSpacing).toInt().coerceAtLeast(1))
                .setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        }
        canvas.save(); canvas.translate(x, y + (h - layout.height).coerceAtLeast(0f) / 2f); layout.draw(canvas); canvas.restore()
    }
    private fun mark(x: Float, y: Float, size: Float) {
        canvas.save()
        canvas.translate(x,y)
        canvas.scale(size/100f,size/100f)
        rounded(RectF(0f,0f,100f,100f),10f,0xff111111.toInt())
        for (i in 0..1) {
            color(if(i==0) 0xff43c66a.toInt() else 0xff16aa48.toInt())
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=6f
            paint.strokeCap=Paint.Cap.ROUND
            val arc=Path().apply {
                if(i==0) { moveTo(20f,56f); quadTo(50f,0f,80f,56f) }
                else { moveTo(27f,69f); quadTo(50f,31f,73f,69f) }
            }
            canvas.drawPath(arc,paint)
        }
        color(0xff16aa48.toInt())
        canvas.drawCircle(50f,72f,6f,paint)
        canvas.restore()
    }
    fun logo(baseline: Float) {
        val font = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textSize = 83f
        }
        val azWidth = font.measureText("Az")
        val musicWidth = font.measureText("Music")
        val totalWidth = 87f + 13f + azWidth + 12f + musicWidth
        val left = (1080f - totalWidth) / 2f
        mark(left, baseline - 75f, 87f)
        val textX = left + 100f
        val y = baseline - 75f + (85f - font.ascent() - font.descent()) / 2f
        font.color = paper
        canvas.drawText("Az", textX, y, font)
        font.color = lime
        canvas.drawText("Music", textX + azWidth + 12f, y, font)
    }
    fun waveform(x: Float, y: Float, w: Float, h: Float) {
        for (i in 0..36) {
            val f = (0.22 + 0.78 * kotlin.math.abs(sin(i * 0.77)) * sin(i * Math.PI / 36)).toFloat()
            val bar = h * f
            rounded(RectF(x+i*w/37, y-bar/2, x+i*w/37+4f, y+bar/2), 2f, if (i in 12..24) lime else 0x6671b532)
        }
    }
    fun heading(title: String, y: Float) {
        rounded(RectF(53f, y+6f, 61f, y+64f), 4f, lime)
        text(title, 80f, y, 920f, 75f, 60f, paper, true, Layout.Alignment.ALIGN_NORMAL)
    }
    fun empty(y: Float, height: Float) {
        rounded(RectF(55f,y,1025f,y+height),30f,0xff14221c.toInt())
        text("Not enough listening history yet",95f,y+25f,890f,height-50f,40f,muted)
    }
    fun twoThree(items: List<PosterCard>, top: Float, large: Float, small: Float, circularPortrait: Boolean = false) {
        if (items.isEmpty()) { empty(top,large+small+25f); return }
        val first = minOf(2,items.size)
        val largeW = 486f
        val firstX = (1080f-first*largeW-(first-1)*(-8f))/2
        for(i in 0 until first) card(items[i],i+1,firstX+i*(largeW-8f),top,largeW,large,circularPortrait)
        val rest = (items.size-first).coerceAtMost(3)
        val smallW=330f
        val restX=(1080f-rest*smallW-(rest-1)*4f)/2
        for(i in 0 until rest) card(items[i+first],i+first+1,restX+i*(smallW+4f),top+large+24f,smallW,small,circularPortrait)
    }
    fun card(item: PosterCard, rank: Int, x: Float, y: Float, w: Float, h: Float, circularPortrait: Boolean) {
        canvas.save()
        canvas.rotate(if(rank==1) -3f else if(rank==2) 3f else if(rank==3) -2f else if(rank==5) 2f else 0f,x+w/2,y+h/2)
        val bounds = RectF(x,y,x+w,y+h)
        gradient(RectF(x-10f,y+14f,x+w+10f,y+h+15f),30f,intArrayOf(0xff38523d.toInt(),0xff10291a.toInt(),0xff28572a.toInt()))
        gradient(RectF(x-5f,y+8f,x+w+5f,y+h+9f),30f,intArrayOf(0xff526c50.toInt(),0xff10291a.toInt()))
        color(0xaa000000.toInt()); paint.setShadowLayer(10f,0f,6f,0x385a8b42.toInt()); canvas.drawRoundRect(bounds,30f,30f,paint); paint.clearShadowLayer()
        gradient(bounds,30f,intArrayOf(lime,0xff54796a.toInt(),0xff254d36.toInt(),lime))
        val inner=RectF(x+4,y+4,x+w-4,y+h-4)
        gradient(inner,26f,intArrayOf(0xff172a23.toInt(),0xff0c1915.toInt(),0xff07130e.toInt()))
        val rail = if(w<200f) 30f else 48f
        val picture=RectF(x+12f,y+12f,x+w-rail-12f,y+h*(if(w<200f) .49f else .57f))
        val image=item.bitmap
        if (circularPortrait) {
            val radius = minOf(picture.width(), picture.height()) / 2f
            val cx = picture.centerX()
            val cy = picture.centerY()
            color(0xff1c3026.toInt())
            if (image != null) {
                val scale = 2f * radius / minOf(image.width, image.height)
                paint.shader = BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(Matrix().apply {
                        setScale(scale, scale)
                        postTranslate(cx - image.width * scale / 2f, cy - image.height * scale / 2f)
                    })
                }
            }
            canvas.drawCircle(cx, cy, radius, paint)
            paint.shader = null
        } else {
            rounded(picture,22f,0xff1c3026.toInt())
        }
        if(image!=null && !circularPortrait) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(picture,22f,22f,Path.Direction.CW) })
            // Fit instead of stretching or cropping; artwork is preserved in full.
            val scale=minOf(picture.width()/image.width,picture.height()/image.height)
            val iw=image.width*scale; val ih=image.height*scale
            color(Color.WHITE)
            canvas.drawBitmap(image,null,RectF(picture.centerX()-iw/2,picture.centerY()-ih/2,picture.centerX()+iw/2,picture.centerY()+ih/2),paint)
            canvas.restore()
        } else if (image == null) {
            val initials=item.card.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase(Locale.ROOT) }
            text(initials,picture.left,picture.top,picture.width(),picture.height(), minOf(100f,w*.28f),lime)
        }
        val rankW=if(w<200f) 70f else 105f
        gradient(RectF(x+6,y+6,x+rankW,y+59f),18f,intArrayOf(lime,0xff719a53.toInt()))
        text("#"+rank,x+8,y+7,rankW-12,50f,if(w<200f) 30f else 40f,dark)
        val bodyTop=picture.bottom+7f
        val footer=12f
        val playH=if(w<200f) 35f else 40f
        val secondaryH=if(item.card.secondary.isBlank()) 0f else if(h>450f) 40f else 30f
        val nameH=(y+h-footer-playH-secondaryH-bodyTop-10f).coerceAtLeast(35f)
        text(item.card.name,x+12,bodyTop,w-24,nameH,if(w<200f) 26f else if(h>450f) 42f else 34f)
        text(item.card.secondary,x+12,bodyTop+nameH,w-24,secondaryH,28f,muted,false)
        text(NumberFormat.getIntegerInstance(Locale.US).format(item.card.plays)+" plays",x+10,y+h-footer-playH,w-20,playH,if(w<200f) 24f else 32f,lime)
        canvas.save()
        canvas.translate(x+w-rail-4f,picture.bottom-8f)
        canvas.rotate(-90f)
        mark(0f,0f,rail-8f)
        text("AzMusic",rail,0f,(picture.height()-rail-18f).coerceAtLeast(1f),rail-8f,if(w<200f) 18f else 27f,lime,true,Layout.Alignment.ALIGN_NORMAL)
        canvas.restore()
        canvas.restore()
    }
    fun stats(duration: Long, plays: Int, y: Float) {
        val box=RectF(58f,y,1022f,y+175f)
        gradient(box,38f,intArrayOf(0xff687a71.toInt(),lime,0xff1e5233.toInt()))
        gradient(RectF(61f,y+3,1019f,y+172),35f,intArrayOf(0xff1c3028.toInt(),dark))
        val min=duration.coerceAtLeast(0)/60000
        val label=if(min>=60) (min/60).toString()+"h "+(min%60)+"m" else if(min==0L && duration>0) (duration/1000).toString()+"s" else min.toString()+"m"
        text(label,78f,y+18,450f,83f,61f,lime)
        text("Listening time",78f,y+102,450f,49f,32f,muted,false)
        color(0xff557568.toInt()); paint.strokeWidth=2f; canvas.drawLine(540f,y+32,540f,y+143,paint)
        text(NumberFormat.getIntegerInstance(Locale.US).format(plays),552f,y+18,450f,83f,61f,lime)
        text("Total plays",552f,y+102,450f,49f,32f,muted,false)
    }
}
