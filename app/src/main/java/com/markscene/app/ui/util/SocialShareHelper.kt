package com.markscene.app.ui.util

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.markscene.app.R
import com.markscene.app.core.model.PhotoRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 기록 사진을 폴라로이드 틀에 넣어 다른 앱으로 공유한다.
 *
 * 공유용 이미지는 `cacheDir/share/` 에 만들고 FileProvider(`res/xml/file_paths.xml` 의 `share`)로
 * 내보낸다. 오래된 파일은 [StorageCleaner] 가 정리한다.
 */
object SocialShareHelper {

    internal const val SHARE_DIR = "share"
    internal const val FRAME_WIDTH = 1080
    private const val FRAME_MARGIN = 40
    private const val PHOTO_SIZE = FRAME_WIDTH - FRAME_MARGIN * 2
    private const val CAPTION_HEIGHT = 200
    internal const val FRAME_HEIGHT = FRAME_MARGIN + PHOTO_SIZE + CAPTION_HEIGHT

    /**
     * 공유용 이미지를 만들어 공유 시트를 연다.
     *
     * @return 공유 시트를 열었으면 true. 사진을 읽지 못했거나 공유를 받을 앱이 없으면 false.
     */
    suspend fun shareWithTemplate(context: Context, record: PhotoRecord): Boolean {
        val uri = createShareImage(context, record) ?: return false
        return try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                // 공유 시트 미리보기와 받는 앱이 이 URI 를 읽을 수 있게 한다.
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, context.getString(R.string.detail_share))
            if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 기록 사진을 틀에 그려 `cacheDir/share/` 에 저장하고, 다른 앱에 넘길 수 있는 content URI 를 돌려준다.
     * 사진 파일이 없거나 읽을 수 없으면 null.
     */
    internal suspend fun createShareImage(context: Context, record: PhotoRecord): Uri? =
        withContext(Dispatchers.IO) {
            try {
                val photo = loadPhoto(context, record.imageUri) ?: return@withContext null
                val framed = try {
                    createPolaroidTemplate(photo, record.title)
                } finally {
                    photo.recycle()
                }
                val shareDir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
                val file = File(shareDir, "share_${record.id}.jpg")
                try {
                    FileOutputStream(file).use { out ->
                        framed.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                } finally {
                    framed.recycle()
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } catch (e: Exception) {
                null
            }
        }

    /** 틀에 들어갈 크기보다 지나치게 크지 않게 줄여서 읽는다. */
    private fun loadPhoto(context: Context, imageUri: String): Bitmap? {
        val uri = Uri.parse(imageUri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = context.contentResolver.openInputStream(uri) ?: return null
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= PHOTO_SIZE) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val photoStream = context.contentResolver.openInputStream(uri) ?: return null
        return photoStream.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun createPolaroidTemplate(photo: Bitmap, title: String?): Bitmap {
        val bitmap = Bitmap.createBitmap(FRAME_WIDTH, FRAME_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        // 사진을 정사각형 틀에 가운데 맞춰 채운다.
        val side = minOf(photo.width, photo.height)
        val left = (photo.width - side) / 2
        val top = (photo.height - side) / 2
        val source = Rect(left, top, left + side, top + side)
        val target = Rect(FRAME_MARGIN, FRAME_MARGIN, FRAME_MARGIN + PHOTO_SIZE, FRAME_MARGIN + PHOTO_SIZE)
        canvas.drawBitmap(photo, source, target, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))

        val captionTop = FRAME_MARGIN + PHOTO_SIZE
        if (!title.isNullOrBlank()) {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 48f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val caption = TextUtils.ellipsize(title, titlePaint, PHOTO_SIZE.toFloat(), TextUtils.TruncateAt.END)
            canvas.drawText(caption, 0, caption.length, FRAME_WIDTH / 2f, captionTop + 90f, titlePaint)
        }

        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            textSize = 32f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("MarkScene", FRAME_WIDTH / 2f, FRAME_HEIGHT - 40f, watermarkPaint)

        return bitmap
    }
}
