package com.markscene.app.data.record

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.markscene.app.core.database.MarkSceneDatabase
import com.markscene.app.core.model.AnalysisStatus
import com.markscene.app.core.model.PhotoRecord
import com.markscene.app.core.model.PhotoTag
import com.markscene.app.core.model.TagSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 기록 저장·다시 저장·삭제가 딸린 표(태그, 기억 맥락, 기억 유형, 검색 색인)와 어긋나지 않는지 확인한다.
 * 외래 키는 실제 SQLite 에서만 검사되므로 기기 테스트로 둔다.
 */
@RunWith(AndroidJUnit4::class)
class RoomRecordRepositoryIntegrationTest {

    private lateinit var database: MarkSceneDatabase
    private lateinit var repository: RoomRecordRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MarkSceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomRecordRepository(
            database.recordDao(),
            database.advancedAnalysisDao(),
            database.chatMessageDao(),
            database.memoryContextDao(),
            database.recordFtsDao()
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun record(id: String, title: String = "책상 정리", updatedAt: Long = 1_000L) = PhotoRecord(
        id = id,
        imageUri = "file:///data/user/0/com.markscene.app/files/records/$id.webp",
        audioMemoUri = null,
        title = title,
        memo = "서랍 두 번째 칸",
        createdAt = 1_000L,
        updatedAt = updatedAt,
        analysisStatus = AnalysisStatus.LocalComplete,
        ocrText = null,
        space = "책상",
        tags = listOf(
            PhotoTag(
                id = "$id-tag",
                recordId = id,
                name = "keyboard",
                rawName = null,
                source = TagSource.User,
                confidence = null,
                userConfirmed = true,
                createdAt = 1_000L
            )
        )
    )

    @Test
    fun saveRecordWithMemory_storesRecordBeforeItsMemoryRows() = runBlocking {
        // 기억 유형을 고른 채 저장하면 외래 키 위반으로 죽던 경로
        database.withTransaction {
            repository.saveRecordWithMemory(record("r1"), listOf("Idea", "Later"), isWorthRecalling = true)
        }

        assertEquals(listOf("r1"), repository.observeRecords().first().map { it.id })
        val memoryContext = repository.getMemoryContext("r1")
        assertNotNull(memoryContext)
        assertEquals("Idea", memoryContext!!.primaryMemoryType)
        assertTrue(memoryContext.isWorthRecalling)
        assertEquals(setOf("Idea", "Later"), repository.getMemoryTypes("r1").toSet())
    }

    @Test
    fun saveRecordWithMemory_withoutTypesOrRecallFlag_storesNoMemoryRows() = runBlocking {
        database.withTransaction {
            repository.saveRecordWithMemory(record("r1"), emptyList(), isWorthRecalling = false)
        }

        assertEquals(1, repository.observeRecords().first().size)
        assertNull(repository.getMemoryContext("r1"))
        assertTrue(repository.getMemoryTypes("r1").isEmpty())
    }

    @Test
    fun savingTheSameRecordAgain_keepsMemoryContextAndSingleSearchRow() = runBlocking {
        database.withTransaction {
            repository.saveRecordWithMemory(record("r1"), listOf("Receipt"), isWorthRecalling = true)
        }

        // 고급 분석 결과를 적용할 때처럼 같은 id 로 다시 저장한다.
        repository.saveRecord(record("r1", title = "책상 정리 (분석 완료)", updatedAt = 2_000L))

        val saved = repository.observeRecords().first().single()
        assertEquals("책상 정리 (분석 완료)", saved.title)
        assertEquals(listOf("keyboard"), saved.tags.map { it.name })
        val memoryContext = repository.getMemoryContext("r1")
        assertNotNull("다시 저장해도 '다시 볼 기록' 표시가 남아야 한다", memoryContext)
        assertTrue(memoryContext!!.isWorthRecalling)
        assertEquals(listOf("Receipt"), repository.getMemoryTypes("r1"))
        assertEquals(1, database.recordFtsDao().search("keyboard").size)
    }

    @Test
    fun deleteRecord_removesTagsMemoryAndSearchRow() = runBlocking {
        database.withTransaction {
            repository.saveRecordWithMemory(record("r1"), listOf("Idea"), isWorthRecalling = true)
            repository.saveRecordWithMemory(record("r2"), listOf("Work"), isWorthRecalling = false)
        }

        repository.deleteRecord("r1")

        assertEquals(listOf("r2"), repository.observeRecords().first().map { it.id })
        assertNull(repository.getMemoryContext("r1"))
        assertTrue(repository.getMemoryTypes("r1").isEmpty())
        assertEquals(listOf("r2"), database.recordFtsDao().search("keyboard").map { it.recordId })
        assertEquals(listOf("Work"), repository.getMemoryTypes("r2"))
    }

    @Test
    fun observeRecordCount_followsSavesAndDeletes() = runBlocking {
        // 홈 화면 위젯에 보여 주는 숫자
        assertEquals(0, repository.observeRecordCount().first())

        repository.saveRecord(record("r1"))
        repository.saveRecord(record("r2"))
        repository.saveRecord(record("r1", title = "같은 기록 다시 저장"))
        assertEquals(2, repository.observeRecordCount().first())

        repository.deleteRecord("r1")
        assertEquals(1, repository.observeRecordCount().first())
    }
}
