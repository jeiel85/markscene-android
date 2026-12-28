package com.markscene.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.markscene.app.domain.PageColour
import com.markscene.app.domain.TakenAt
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/** 앱 저장소에 넣은 사진 한 장. */
data class StoredPhoto(val id: String, val file: String, val takenAt: LocalDateTime, val aspect: Float, val colour: Int)

/**
 * 일기 사진을 앱 저장소(`filesDir/records/`)에 두고 읽는다.
 *
 * 고른 사진은 복사본만 만든다. 다시 인코딩하면서 위치 같은 사진 속 정보는 빠지고, 원본은 건드리지 않는다.
 */
class PhotoStore(private val context: Context) {
    val photos = File(context.filesDir, "records")
    val voices = File(context.filesDir, "audio")
    private val work = File(context.cacheDir, "import")

    fun photoFile(name: String): File? = inside(photos, name)
    fun voiceFile(name: String): File? = inside(voices, name)

    /** 폴더 바로 아래의 이미 있는 파일만 돌려준다. */
    private fun inside(dir: File, name: String): File? =
        name.takeIf(::isPlainName)?.let { File(dir, it) }?.takeIf { it.isFile }

    /** @throws IOException 사진을 읽을 수 없을 때 */
    fun add(source: Uri, now: LocalDateTime): StoredPhoto {
        work.mkdirs()
        val copy = File.createTempFile("photo", null, work)
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("no stream")
            input.use { from -> copy.outputStream().use { from.copyTo(it) } }
            val exif = ExifInterface(copy)
            val written = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            val takenAt = TakenAt.choose(TakenAt.fromExif(written), galleryTime(source), now, ZoneId.systemDefault())
            val bitmap = decode(copy, MAX_SIDE, exif.rotationDegrees, exif.isFlipped)
                ?: throw IOException("not an image")

            val id = UUID.randomUUID().toString()
            val name = "$id.jpg"
            photos.mkdirs()
            val target = File(photos, name)
            try {
                target.outputStream().use {
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) throw IOException("compress failed")
                }
            } catch (e: IOException) {
                target.delete()
                throw e
            }
            return StoredPhoto(id, name, takenAt, bitmap.width.toFloat() / bitmap.height, colourOf(bitmap))
                .also { bitmap.recycle() }
        } finally {
            copy.delete()
        }
    }

    /** 이미 앱 안에 있는 사진의 비율과 색. 읽을 수 없으면 null. */
    fun measure(file: File): Pair<Float, Int>? {
        val turn = runCatching { ExifInterface(file).rotationDegrees }.getOrDefault(0)
        val small = decode(file, 256, turn, false) ?: return null
        return (small.width.toFloat() / small.height to colourOf(small)).also { small.recycle() }
    }

    /** 긴 변이 [maxSide] 를 넘지 않게 읽는다. */
    fun load(name: String, maxSide: Int): Bitmap? = photoFile(name)?.let { decode(it, maxSide, 0, false) }

    fun delete(photo: String, voice: String?) {
        photoFile(photo)?.delete()
        voice?.let { voiceFile(it)?.delete() }
    }

    private fun decode(file: File, maxSide: Int, degrees: Int, flipped: Boolean): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / (sample * 2) >= maxSide) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
        if (scale == 1f && degrees == 0 && !flipped) return raw
        val matrix = Matrix().apply {
            postScale(if (flipped) -scale else scale, scale)
            postRotate(degrees.toFloat())
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            .also { if (it !== raw) raw.recycle() }
    }

    private fun colourOf(bitmap: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
        val pixels = IntArray(32 * 32)
        small.getPixels(pixels, 0, 32, 0, 0, 32, 32)
        if (small !== bitmap) small.recycle()
        return PageColour.pick(pixels)
    }

    /** 사진 선택기가 알려 주는 촬영 시각. 알려 주지 않는 앱도 많다. */
    private fun galleryTime(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATE_TAKEN), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        }
    }.getOrNull()

    companion object {
        const val MAX_SIDE = 2400

        /** 백업 ZIP 처럼 밖에서 온 이름이 폴더를 벗어나지 못하게 한다. */
        fun isPlainName(name: String): Boolean =
            name.isNotBlank() && name != "." && name != ".." &&
                name.none { it == '/' || it == '\\' || it == ':' || it.code < 0x20 }
    }
}
