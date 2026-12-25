package com.markscene.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.markscene.app.core.database.MarkSceneDatabase
import com.markscene.app.core.model.AdvancedAnalysis
import com.markscene.app.core.model.AnalysisStatus
import com.markscene.app.core.model.ChatMessage
import com.markscene.app.core.model.PhotoRecord
import com.markscene.app.core.model.PhotoTag
import com.markscene.app.core.model.TagSource
import com.markscene.app.data.record.RoomRecordRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 백업 ZIP 을 만들고 다른(빈) 저장소로 되돌렸을 때 무엇이 돌아오는지 확인한다. */
@RunWith(AndroidJUnit4::class)
class BackupManagerRoundTripTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var workDir: File
    private lateinit var sourceFiles: File
    private lateinit var targetFiles: File
    private lateinit var sourceDb: MarkSceneDatabase
    private lateinit var targetDb: MarkSceneDatabase
    private lateinit var sourceRepository: RoomRecordRepository
    private lateinit var targetRepository: RoomRecordRepository

    @Before
    fun setUp() {
        workDir = File(context.cacheDir, "backup-round-trip-test").apply {
            deleteRecursively()
            mkdirs()
        }
        sourceFiles = File(workDir, "source-files").apply { mkdirs() }
        targetFiles = File(workDir, "target-files").apply { mkdirs() }
        sourceDb = newDatabase()
        targetDb = newDatabase()
        sourceRepository = repositoryOf(sourceDb)
        targetRepository = repositoryOf(targetDb)
    }

    @After
    fun tearDown() {
        sourceDb.close()
        targetDb.close()
        workDir.deleteRecursively()
    }

    private fun newDatabase() =
        Room.inMemoryDatabaseBuilder(context, MarkSceneDatabase::class.java).allowMainThreadQueries().build()

    private fun repositoryOf(database: MarkSceneDatabase) = RoomRecordRepository(
        database.recordDao(),
        database.advancedAnalysisDao(),
        database.chatMessageDao(),
        database.memoryContextDao(),
        database.recordFtsDao()
    )

    private fun managerFor(repository: RoomRecordRepository, filesDir: File, database: MarkSceneDatabase) =
        BackupManager(
            context = context,
            repository = repository,
            filesDir = filesDir,
            runInTransaction = { block -> database.withTransaction { block() } }
        )

    private fun record(id: String, imageUri: String, audioMemoUri: String? = null) = PhotoRecord(
        id = id,
        imageUri = imageUri,
        audioMemoUri = audioMemoUri,
        title = "기록 $id",
        memo = "메모",
        createdAt = 1_000L,
        updatedAt = 1_000L,
        analysisStatus = AnalysisStatus.LocalComplete,
        ocrText = null,
        space = "책상",
        tags = listOf(PhotoTag("$id-tag", id, "keyboard", null, TagSource.User, null, true, 1_000L))
    )

    @Test
    fun exportThenImport_restoresRecordsFilesAndMemoryData() = runBlocking {
        val photoBytes = byteArrayOf(1, 2, 3, 4, 5)
        val audioBytes = byteArrayOf(9, 8, 7)
        val photo = File(File(sourceFiles, "records").apply { mkdirs() }, "r1.webp").apply { writeBytes(photoBytes) }
        val audio = File(File(sourceFiles, "audio").apply { mkdirs() }, "r1.m4a").apply { writeBytes(audioBytes) }
        val lostPhoto = File(sourceFiles, "records/r2.webp") // 만들지 않는다: 사진을 잃은 기록

        sourceRepository.saveRecordWithMemory(
            record("r1", Uri.fromFile(photo).toString(), Uri.fromFile(audio).toString()),
            listOf("Receipt", "Later"),
            isWorthRecalling = true
        )
        sourceRepository.saveRecordWithMemory(record("r2", Uri.fromFile(lostPhoto).toString()), emptyList(), false)
        sourceRepository.saveAdvancedAnalysis(AdvancedAnalysis("a1", "r1", "local_vlm", "책상 위 영수증", 2_000L))
        sourceRepository.saveChatMessage(ChatMessage("c1", "r1", "user", "얼마였지?", 3_000L))

        val zip = File(workDir, "backup.zip")
        val exported = managerFor(sourceRepository, sourceFiles, sourceDb).exportBackup(Uri.fromFile(zip)).getOrThrow()
        assertEquals(BackupSummary(recordCount = 2, missingImages = 1), exported)

        val restored = managerFor(targetRepository, targetFiles, targetDb).importBackup(Uri.fromFile(zip)).getOrThrow()
        assertEquals(RestoreSummary(restoredCount = 1, skippedWithoutImage = 1), restored)

        val record = targetRepository.observeRecords().first().single()
        assertEquals("r1", record.id)
        assertEquals(listOf("keyboard"), record.tags.map { it.name })
        val restoredPhoto = File(targetFiles, "records/r1.jpg")
        assertEquals(Uri.fromFile(restoredPhoto).toString(), record.imageUri)
        assertArrayEquals(photoBytes, restoredPhoto.readBytes())
        val restoredAudio = File(targetFiles, "audio/r1.m4a")
        assertEquals(Uri.fromFile(restoredAudio).toString(), record.audioMemoUri)
        assertArrayEquals(audioBytes, restoredAudio.readBytes())

        assertEquals(setOf("Receipt", "Later"), targetRepository.getMemoryTypes("r1").toSet())
        val memoryContext = targetRepository.getMemoryContext("r1")
        assertNotNull("'다시 볼 기록' 표시가 복구되어야 한다", memoryContext)
        assertTrue(memoryContext!!.isWorthRecalling)
        assertEquals("책상 위 영수증", targetRepository.observeLatestAnalysis("r1").first()?.sceneSummary)
        assertEquals(listOf("얼마였지?"), targetRepository.observeMessages("r1").first().map { it.content })
    }

    @Test
    fun import_acceptsOlderBackupsWithoutExtras() = runBlocking {
        val zip = File(workDir, "legacy.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("data.json"))
            out.write(
                """[{"id":"old1","imageUri":"file:///gone/old1.webp","title":"예전 기록","memo":null,
                    "createdAt":1,"updatedAt":1,"analysisStatus":"LocalComplete","tags":[]}]""".toByteArray()
            )
            out.closeEntry()
            out.putNextEntry(ZipEntry("images/old1.jpg"))
            out.write(byteArrayOf(7, 7, 7))
            out.closeEntry()
        }

        val restored = managerFor(targetRepository, targetFiles, targetDb).importBackup(Uri.fromFile(zip)).getOrThrow()

        assertEquals(RestoreSummary(restoredCount = 1, skippedWithoutImage = 0), restored)
        assertEquals("예전 기록", targetRepository.observeRecords().first().single().title)
    }

    @Test
    fun import_skipsEntriesThatWouldEscapeTheRecordFolder() = runBlocking {
        val zip = File(workDir, "evil.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("data.json"))
            out.write("[]".toByteArray())
            out.closeEntry()
            out.putNextEntry(ZipEntry("images/../escaped.jpg"))
            out.write(byteArrayOf(6, 6, 6))
            out.closeEntry()
        }

        val restored = managerFor(targetRepository, targetFiles, targetDb).importBackup(Uri.fromFile(zip)).getOrThrow()

        assertEquals(RestoreSummary(restoredCount = 0, skippedWithoutImage = 0), restored)
        assertFalse("기록 폴더 밖에 파일이 만들어지면 안 된다", File(targetFiles, "escaped.jpg").exists())
        assertTrue(File(targetFiles, "records").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun import_failsForAZipThatIsNotABackup() = runBlocking {
        val zip = File(workDir, "not-a-backup.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("readme.txt"))
            out.write("hello".toByteArray())
            out.closeEntry()
        }

        val result = managerFor(targetRepository, targetFiles, targetDb).importBackup(Uri.fromFile(zip))

        assertTrue("백업이 아닌 파일을 성공으로 알리면 안 된다", result.isFailure)
        assertTrue(targetRepository.observeRecords().first().isEmpty())
    }
}
