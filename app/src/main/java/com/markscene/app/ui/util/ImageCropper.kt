package com.markscene.app.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ImageCropper {

    /** 자르기 전에 메모리에 올리는 긴 변의 최대 크기. 저장할 때 어차피 1024px 로 줄인다. */
    private const val MAX_DECODE_SIDE = 2048

    /**
     * 사진 가운데를 정사각형으로 잘라 캐시에 WebP 로 저장한다. 실패하면 null.
     *
     * 큰 사진은 줄여서 읽고, 촬영 사진의 EXIF 회전을 반영해 화면에 보이던 방향 그대로 자른다.
     * 디코딩·인코딩은 IO 스레드에서 한다.
     */
    suspend fun cropCenterSquare(context: Context, inputUri: Uri): File? = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(inputUri)?.use { it.readBytes() }
                ?: return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= MAX_DECODE_SIDE) {
                sampleSize *= 2
            }
            val decoded = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: return@withContext null

            val orientation = ExifInterface(bytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val upright = ImageOptimizer.rotateBitmap(decoded, orientation)

            val side = minOf(upright.width, upright.height)
            val x = (upright.width - side) / 2
            val y = (upright.height - side) / 2
            val cropped = Bitmap.createBitmap(upright, x, y, side, side)
            if (cropped != upright) upright.recycle()

            val outFile = File(context.cacheDir, "crop_${UUID.randomUUID()}.webp")
            try {
                FileOutputStream(outFile).use { output ->
                    @Suppress("DEPRECATION")
                    val format = if (android.os.Build.VERSION.SDK_INT >= 30) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        Bitmap.CompressFormat.WEBP
                    }
                    cropped.compress(format, 90, output)
                }
            } finally {
                cropped.recycle()
            }
            outFile
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }
}
