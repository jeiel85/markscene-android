package com.markscene.app.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.markscene.app.core.model.AnalysisStatus
import com.markscene.app.core.model.PhotoRecord
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/** 공유용 이미지가 FileProvider 로 내보낼 수 있는 위치에 만들어지고 실제 사진이 그려지는지 확인한다. */
@RunWith(AndroidJUnit4::class)
class SocialShareHelperTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var photoFile: File

    @Before
    fun setUp() {
        val recordsDir = File(context.filesDir, "records").apply { mkdirs() }
        photoFile = File(recordsDir, "share-helper-test.png")
        val photo = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        FileOutputStream(photoFile).use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }
        photo.recycle()
    }

    @After
    fun tearDown() {
        photoFile.delete()
        File(context.cacheDir, SocialShareHelper.SHARE_DIR).listFiles()
            ?.filter { it.name.startsWith("share_share-helper-test") }
            ?.forEach { it.delete() }
    }

    private fun record(imageUri: String) = PhotoRecord(
        id = "share-helper-test",
        imageUri = imageUri,
        audioMemoUri = null,
        title = "공유 테스트",
        memo = null,
        createdAt = 1_000L,
        updatedAt = 1_000L,
        analysisStatus = AnalysisStatus.LocalComplete,
        ocrText = null,
        space = null,
        tags = emptyList()
    )

    @Test
    fun createShareImage_drawsThePhotoAndReturnsAShareableUri() = runBlocking {
        val uri = SocialShareHelper.createShareImage(context, record(Uri.fromFile(photoFile).toString()))

        assertNotNull("공유용 이미지를 만들지 못했다", uri)
        assertEquals("content", uri!!.scheme)
        assertEquals("${context.packageName}.fileprovider", uri.authority)

        val shared = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
        assertEquals(SocialShareHelper.FRAME_WIDTH, shared.width)
        assertEquals(SocialShareHelper.FRAME_HEIGHT, shared.height)
        // 틀 한가운데는 사진(빨강)이어야 한다. 예전에는 흰 배경과 제목만 그려졌다.
        val center = shared.getPixel(shared.width / 2, shared.width / 2)
        assertTrue(
            "사진이 그려지지 않았다: #${Integer.toHexString(center)}",
            Color.red(center) > 200 && Color.green(center) < 60 && Color.blue(center) < 60
        )
        shared.recycle()
    }

    @Test
    fun createShareImage_returnsNullWhenThePhotoFileIsGone() = runBlocking {
        val missing = File(context.filesDir, "records/share-helper-missing.webp")

        assertNull(SocialShareHelper.createShareImage(context, record(Uri.fromFile(missing).toString())))
    }
}
