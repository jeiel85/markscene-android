package com.markscene.app.data.record

import com.markscene.app.core.model.AnalysisStatus
import com.markscene.app.core.model.PhotoRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecordFileStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var filesDir: File
    private lateinit var store: RecordFileStore

    @Before
    fun setUp() {
        filesDir = tempFolder.newFolder("files")
        store = RecordFileStore(filesDir)
    }

    private fun newFile(dir: String, name: String): File =
        File(File(filesDir, dir).apply { mkdirs() }, name).apply { writeText("x") }

    private fun record(id: String, imageUri: String, audioMemoUri: String? = null) = PhotoRecord(
        id = id,
        imageUri = imageUri,
        audioMemoUri = audioMemoUri,
        title = null,
        memo = null,
        createdAt = 0L,
        updatedAt = 0L,
        analysisStatus = AnalysisStatus.LocalComplete,
        ocrText = null,
        space = null,
        tags = emptyList()
    )

    @Test
    fun `deletes the photo and audio files of deleted records`() {
        val photo = newFile("records", "r1.webp")
        val audio = newFile("audio", "r1.m4a")
        val otherPhoto = newFile("records", "r2.webp")

        val deleted = store.deleteFilesOf(
            listOf(record("r1", photo.toURI().toString(), audio.toURI().toString()))
        )

        assertEquals(2, deleted)
        assertFalse(photo.exists())
        assertFalse(audio.exists())
        assertTrue("다른 기록의 사진은 남아야 한다", otherPhoto.exists())
    }

    @Test
    fun `accepts the triple slash form android writes`() {
        val photo = newFile("records", "r1.webp")
        // Android 의 Uri.fromFile 은 file:///path 형태로 저장한다.
        val androidStyle = "file://" + photo.toURI().rawPath

        assertTrue(store.deleteOwnedFile(androidStyle))
        assertFalse(photo.exists())
    }

    @Test
    fun `never deletes files outside the record folders`() {
        val model = newFile("models", "model.bin")
        val nested = newFile("records/nested", "deep.webp")
        val traversal = File(filesDir, "records").toURI().toString() + "../models/model.bin"

        assertFalse(store.deleteOwnedFile(model.toURI().toString()))
        assertFalse(store.deleteOwnedFile(traversal))
        assertFalse(store.deleteOwnedFile(nested.toURI().toString()))
        assertTrue(model.exists())
        assertTrue(nested.exists())
    }

    @Test
    fun `ignores uris that are not app files`() {
        assertFalse(store.deleteOwnedFile(null))
        assertFalse(store.deleteOwnedFile(""))
        assertFalse(store.deleteOwnedFile("content://com.android.providers.media.documents/document/audio%3A12"))
        assertFalse(store.deleteOwnedFile("not a uri at all"))
        assertNull(store.resolveOwnedFile("content://media/external/audio/media/12"))
    }

    @Test
    fun `missing file is reported as not deleted`() {
        val missing = File(File(filesDir, "records").apply { mkdirs() }, "gone.webp")

        assertFalse(store.deleteOwnedFile(missing.toURI().toString()))
    }
}
