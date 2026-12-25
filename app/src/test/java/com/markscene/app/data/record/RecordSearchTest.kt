package com.markscene.app.data.record

import com.markscene.app.core.model.AnalysisStatus
import com.markscene.app.core.model.MemoryType
import com.markscene.app.core.model.PhotoRecord
import com.markscene.app.core.model.PhotoTag
import com.markscene.app.core.model.TagSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class RecordSearchTest {

    private val zone: ZoneId = ZoneId.of("Asia/Seoul")

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    // 2026-12-23 은 수요일
    private val now = at(2026, 12, 23, hour = 15)

    private fun record(
        id: String,
        title: String? = null,
        memo: String? = null,
        ocrText: String? = null,
        space: String? = null,
        tags: List<String> = emptyList(),
        createdAt: Long = now
    ) = PhotoRecord(
        id = id,
        imageUri = "file:///records/$id.webp",
        audioMemoUri = null,
        title = title,
        memo = memo,
        createdAt = createdAt,
        updatedAt = createdAt,
        analysisStatus = AnalysisStatus.LocalComplete,
        ocrText = ocrText,
        space = space,
        tags = tags.map { PhotoTag("$id-$it", id, it, null, TagSource.User, null, true, createdAt) }
    )

    private fun ids(
        records: List<PhotoRecord>,
        filter: RecordFilter,
        types: Map<String, List<String>> = emptyMap()
    ) = RecordSearch.filter(records, filter, types, now, zone).map { it.id }

    @Test
    fun `empty filter keeps every record`() {
        val records = listOf(record("a"), record("b"))

        assertEquals(listOf("a", "b"), ids(records, RecordFilter()))
    }

    @Test
    fun `query matches title memo ocr text and tags ignoring case`() {
        val records = listOf(
            record("title", title = "Desk Setup"),
            record("memo", memo = "새 desk 를 샀다"),
            record("ocr", ocrText = "IKEA DESK 49,000"),
            record("tag", tags = listOf("desk")),
            record("none", title = "주방")
        )

        assertEquals(listOf("title", "memo", "ocr", "tag"), ids(records, RecordFilter(query = "desk")))
    }

    @Test
    fun `query finds records by the korean name of their memory type`() {
        val records = listOf(record("receipt", title = "마트"), record("idea", title = "스케치"))
        val types = mapOf("receipt" to listOf("Receipt"), "idea" to listOf("Idea"))

        assertEquals(listOf("receipt"), ids(records, RecordFilter(query = "영수증"), types))
        assertEquals(listOf("idea"), ids(records, RecordFilter(query = " 아이디어 "), types))
    }

    @Test
    fun `memory type filter keeps only records saved with that type`() {
        val records = listOf(record("a"), record("b"), record("c"))
        val types = mapOf("a" to listOf("Idea", "Work"), "b" to listOf("Work"))

        assertEquals(listOf("a"), ids(records, RecordFilter(memoryType = MemoryType.Idea), types))
        assertEquals(listOf("a", "b"), ids(records, RecordFilter(memoryType = MemoryType.Work), types))
        assertTrue(ids(records, RecordFilter(memoryType = MemoryType.Family), types).isEmpty())
    }

    @Test
    fun `today filter starts at local midnight`() {
        val records = listOf(
            record("this-morning", createdAt = at(2026, 12, 23, hour = 0, minute = 1)),
            record("last-night", createdAt = at(2026, 12, 22, hour = 23, minute = 59))
        )

        assertEquals(listOf("this-morning"), ids(records, RecordFilter(dateFilter = DateFilter.TODAY)))
    }

    @Test
    fun `this week filter starts on monday`() {
        val records = listOf(
            record("monday", createdAt = at(2026, 12, 21, hour = 0, minute = 1)),
            record("sunday", createdAt = at(2026, 12, 20, hour = 23, minute = 59))
        )

        assertEquals(listOf("monday"), ids(records, RecordFilter(dateFilter = DateFilter.THIS_WEEK)))
        assertEquals(at(2026, 12, 21, hour = 0), RecordSearch.startOf(DateFilter.THIS_WEEK, now, zone))
    }

    @Test
    fun `conditions are combined`() {
        val records = listOf(
            record("match", title = "영수증 정리", space = "책상"),
            record("other-space", title = "영수증 정리", space = "주방"),
            record("other-title", title = "책", space = "책상")
        )

        assertEquals(listOf("match"), ids(records, RecordFilter(query = "영수증", space = "책상")))
    }

    @Test
    fun `recall collects flagged later typed and keyword records newest first`() {
        val records = listOf(
            record("flagged", createdAt = 1_000L),
            record("later", createdAt = 3_000L),
            record("keyword", memo = "나중에 다시 확인", createdAt = 2_000L),
            record("plain", memo = "그냥 메모", createdAt = 4_000L)
        )

        val recall = RecallSelector.select(
            records,
            recallFlaggedIds = setOf("flagged"),
            memoryTypesByRecord = mapOf("later" to listOf("Later"), "plain" to listOf("Idea"))
        )

        assertEquals(listOf("later", "keyword", "flagged"), recall.map { it.id })
    }

    @Test
    fun `recall is empty when nothing was marked`() {
        val records = listOf(record("plain", memo = "그냥 메모"))

        assertTrue(RecallSelector.select(records, emptySet(), emptyMap()).isEmpty())
    }
}
