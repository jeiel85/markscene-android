package com.markscene.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.markscene.app.R
import com.markscene.app.data.PhotoStore
import com.markscene.app.domain.Block
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.PageColour
import com.markscene.app.domain.PageLayout
import com.markscene.app.domain.Photo
import com.markscene.app.domain.Shape
import com.markscene.app.domain.Stamp
import java.io.File
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 하루의 지면을 그림 한 장(JPEG)으로 만든다. 화면과 같은 배치 규칙을 쓴다. */
class PagePrinter(private val context: Context, private val store: PhotoStore) {

    private class Piece(val bottom: Float, val draw: (Canvas) -> Unit)

    suspend fun print(page: DayPage, dark: Boolean): File = withContext(Dispatchers.IO) {
        val pieces = arrange(page, PageColour.sheet(page.cover?.colour ?: PageColour.NEUTRAL, dark))
        val height = pieces.maxOf { it.bottom } + MARGIN
        // 사진이 아주 많은 날은 그림이 메모리를 넘지 않게 전체를 줄인다.
        val scale = minOf(1f, MAX_HEIGHT / height)
        val bitmap = Bitmap.createBitmap((WIDTH * scale).toInt(), (height * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        canvas.drawColor(PageColour.sheet(page.cover?.colour ?: PageColour.NEUTRAL, dark).paper)
        pieces.forEach { it.draw(canvas) }

        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        // 앞서 공유한 그림은 받은 앱이 이미 읽었을 만큼 지난 것만 치운다.
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > DAY }?.forEach { it.delete() }
        val file = File(dir, "MarkScene-${page.day}-${System.currentTimeMillis()}.jpg")
        try {
            file.outputStream().use {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) throw IOException("compress failed")
            }
        } finally {
            bitmap.recycle()
        }
        file
    }

    private fun arrange(page: DayPage, sheet: PageColour.Sheet): List<Piece> {
        val pieces = mutableListOf<Piece>()
        val photos = page.photos
        val cover = photos.indexOf(page.cover).coerceAtLeast(0)
        var y = 0f

        fun text(value: String, paint: TextPaint, x: Float, top: Float, width: Float, lines: Int = 200): Float {
            if (value.isBlank()) return top
            val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, width.toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.42f)
                .setMaxLines(lines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            val bottom = top + layout.height
            pieces += Piece(bottom) { canvas ->
                canvas.save()
                canvas.translate(x, top)
                layout.draw(canvas)
                canvas.restore()
            }
            return bottom
        }

        fun picture(photo: Photo, x: Float, top: Float, width: Float, aspect: Float = photo.aspect.coerceIn(0.4f, 3f)): Float {
            val frame = RectF(x, top, x + width, top + width / aspect)
            pieces += Piece(frame.bottom) { canvas -> drawPhoto(canvas, photo, frame, sheet.raised) }
            return frame.bottom
        }

        val caption = paint(sheet.ink, 34f, 500)
        for (block in PageLayout.plan(photos.map { Shape(it.aspect, it.caption.isNotBlank()) }, cover)) {
            when (block) {
                is Block.Hero -> {
                    val photo = photos[block.index]
                    y = picture(photo, 0f, 0f, WIDTH, photo.aspect.coerceIn(0.8f, 1.5f))
                    val bottom = y
                    pieces += Piece(y) { stamp(it, Stamp.dateText(page.day), WIDTH - 52f, bottom - 52f, 62f) }
                    if (photo.caption.isNotBlank()) y = text(photo.caption, caption, MARGIN, y + 30f, WIDTH - 2 * MARGIN)
                    y = heading(page, sheet, y + 44f) { value, paint, top -> text(value, paint, MARGIN, top, WIDTH - 2 * MARGIN) }
                }
                is Block.Full -> {
                    val photo = photos[block.index]
                    y = text(photo.caption, caption, MARGIN, picture(photo, 0f, y, WIDTH) + 24f, WIDTH - 2 * MARGIN) + 52f
                }
                is Block.Side -> {
                    val photo = photos[block.index]
                    val width = WIDTH * 0.6f
                    val bottom = picture(photo, if (block.atEnd) WIDTH - width else 0f, y, width)
                    val room = WIDTH - width - MARGIN - 36f
                    text(photo.caption, caption, if (block.atEnd) MARGIN else width + 36f, y, room, 8)
                    y = bottom + 64f
                }
                is Block.Strip -> {
                    val row = block.indices.map { photos[it] }
                    val gap = 10f
                    val total = row.map { it.aspect.coerceIn(0.4f, 3f) }.sum()
                    val space = WIDTH - gap * (row.size - 1)
                    var x = 0f
                    var bottom = y
                    for (photo in row) {
                        val width = space * photo.aspect.coerceIn(0.4f, 3f) / total
                        val under = picture(photo, x, y, width)
                        val left = if (x == 0f) MARGIN else x + 20f
                        bottom = maxOf(bottom, text(photo.caption, caption, left, under + 24f, x + width - left - 20f, 6))
                        x += width + gap
                    }
                    y = bottom + 52f
                }
            }
        }
        if (photos.isEmpty()) {
            y = heading(page, sheet, MARGIN) { value, paint, top -> text(value, paint, MARGIN, top, WIDTH - 2 * MARGIN) }
        }
        return pieces
    }

    private fun heading(page: DayPage, sheet: PageColour.Sheet, top: Float, text: (String, TextPaint, Float) -> Float): Float {
        val locale = Locale.forLanguageTag(context.getString(R.string.locale_tag))
        fun format(pattern: String) = DateTimeFormatter.ofPattern(pattern, locale).format(page.day)
        var y = text(format("EEEE"), paint(sheet.quiet, 36f, 600), top)
        y = text(format(context.getString(R.string.pattern_day)), paint(sheet.ink, 88f, 800), y - 6f)
        if (page.note.isNotBlank()) y = text(page.note.trim(), paint(sheet.ink, 42f, 400), y + 10f)
        return y + 64f
    }

    private fun paint(colour: Int, size: Float, weight: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        textSize = size
        letterSpacing = if (weight >= 800) -0.035f else -0.01f
        typeface = ResourcesCompat.getFont(context, R.font.pretendard) ?: Typeface.DEFAULT
        fontVariationSettings = "'wght' $weight"
    }

    private fun drawPhoto(canvas: Canvas, photo: Photo, frame: RectF, empty: Int) {
        val bitmap = store.load(photo.file, 1600)
        if (bitmap == null) {
            canvas.drawRect(frame, Paint().apply { color = empty })
            return
        }
        val want = frame.width() / frame.height()
        val have = bitmap.width.toFloat() / bitmap.height
        val source = if (have > want) {
            val width = (bitmap.height * want).toInt()
            Rect((bitmap.width - width) / 2, 0, (bitmap.width + width) / 2, bitmap.height)
        } else {
            val height = (bitmap.width / want).toInt()
            Rect(0, (bitmap.height - height) / 2, bitmap.width, (bitmap.height + height) / 2)
        }
        canvas.drawBitmap(bitmap, source, frame, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        bitmap.recycle()
    }

    /** 오른쪽 아래 모서리를 (right, bottom) 에 맞춰 찍는다. */
    private fun stamp(canvas: Canvas, value: String, right: Float, bottom: Float, height: Float) {
        val glyphs = Stamp.glyphs(value)
        val left = right - glyphs.width * height
        val top = bottom - height
        val path = Path()
        for (stroke in glyphs.strokes) {
            path.moveTo(left + stroke[0] * height, top + stroke[1] * height)
            for (i in 2 until stroke.size step 2) path.lineTo(left + stroke[i] * height, top + stroke[i + 1] * height)
            path.close()
        }
        val orange = StampOrange.toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = height * 0.16f
        paint.color = 0x38000000
        canvas.drawPath(path, paint)
        paint.strokeWidth = height * 0.22f
        paint.color = (orange and 0xFFFFFF) or (0x47 shl 24)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.color = orange
        canvas.drawPath(path, paint)
    }

    private companion object {
        const val WIDTH = 1080f
        const val MARGIN = 60f
        const val MAX_HEIGHT = 9000f
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
