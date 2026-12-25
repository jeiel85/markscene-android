package com.markscene.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class StorageCleanerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val now = 1_800_000_000_000L

    private fun fileAgedDays(dir: File, name: String, days: Long): File {
        dir.mkdirs()
        return File(dir, name).apply {
            writeText("x")
            assertTrue(setLastModified(now - TimeUnit.DAYS.toMillis(days)))
        }
    }

    @Test
    fun `saved record photos are never deleted however old they are`() {
        // 앱 데이터 폴더와 같은 배치: <root>/files/records, <root>/cache
        val root = tempFolder.newFolder("app")
        val filesDir = File(root, "files")
        val cacheDir = File(root, "cache").apply { mkdirs() }
        val oldPhoto = fileAgedDays(File(filesDir, "records"), "record-1.webp", days = 400)
        val oldRestoredPhoto = fileAgedDays(File(filesDir, "records"), "record-2.jpg", days = 8)
        val oldAudio = fileAgedDays(File(filesDir, "audio"), "record-1.m4a", days = 400)
        val oldModel = fileAgedDays(File(filesDir, "models"), "model.litertlm", days = 400)

        StorageCleaner.cleanupCache(cacheDir, now)

        assertTrue("기록 사진은 남아야 한다", oldPhoto.exists())
        assertTrue("복원한 기록 사진은 남아야 한다", oldRestoredPhoto.exists())
        assertTrue("오디오 메모는 남아야 한다", oldAudio.exists())
        assertTrue("로컬 모델은 남아야 한다", oldModel.exists())
    }

    @Test
    fun `old temp files in cache are deleted and recent ones kept`() {
        val cacheDir = tempFolder.newFolder("cache")
        val oldCrop = fileAgedDays(cacheDir, "crop_old.webp", days = 8)
        val recentCrop = fileAgedDays(cacheDir, "crop_new.webp", days = 1)
        val oldCapture = fileAgedDays(File(cacheDir, "camera"), "capture_old.jpg", days = 4)
        val recentCapture = fileAgedDays(File(cacheDir, "camera"), "capture_new.jpg", days = 1)
        val oldShare = fileAgedDays(File(cacheDir, "share"), "share_old.jpg", days = 4)

        val cleaned = StorageCleaner.cleanupCache(cacheDir, now)

        assertEquals(3, cleaned)
        assertFalse(oldCrop.exists())
        assertFalse(oldCapture.exists())
        assertFalse(oldShare.exists())
        assertTrue(recentCrop.exists())
        assertTrue(recentCapture.exists())
    }

    @Test
    fun `missing cache directory is not an error`() {
        val missing = File(tempFolder.root, "does-not-exist")

        assertEquals(0, StorageCleaner.cleanupCache(missing, now))
    }
}
