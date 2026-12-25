package com.markscene.app.data.record

import com.markscene.app.core.model.MemoryType
import com.markscene.app.core.model.PhotoRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** 검색 화면의 날짜 빠른 필터. */
enum class DateFilter { TODAY, THIS_WEEK }

/** 검색 화면에서 고른 조건. 비어 있는 조건은 걸러내지 않는다. */
data class RecordFilter(
    val query: String = "",
    val space: String? = null,
    val memoryType: MemoryType? = null,
    val dateFilter: DateFilter? = null
)

/**
 * 기록 검색·필터. 화면과 분리해 단위 테스트로 확인한다.
 *
 * 검색어는 제목·메모·사진 속 글자(OCR)·태그와 함께 기억 유형의 한글 이름(예: "영수증")도 찾는다.
 */
object RecordSearch {

    /**
     * @param memoryTypesByRecord 기록 id → 그 기록의 기억 유형 이름([MemoryType.name]) 목록
     * @param nowMs 날짜 필터의 기준 시각
     */
    fun filter(
        records: List<PhotoRecord>,
        filter: RecordFilter,
        memoryTypesByRecord: Map<String, List<String>>,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<PhotoRecord> {
        val query = filter.query.trim()
        val createdFrom = filter.dateFilter?.let { startOf(it, nowMs, zone) }
        return records.filter { record ->
            val memoryTypes = memoryTypesByRecord[record.id].orEmpty()
            (query.isEmpty() || matchesQuery(record, query, memoryTypes)) &&
                (filter.space == null || record.space == filter.space) &&
                (filter.memoryType == null || memoryTypes.any { it.equals(filter.memoryType.name, ignoreCase = true) }) &&
                (createdFrom == null || record.createdAt >= createdFrom)
        }
    }

    fun matchesQuery(record: PhotoRecord, query: String, memoryTypes: List<String>): Boolean =
        record.title?.contains(query, ignoreCase = true) == true ||
            record.memo?.contains(query, ignoreCase = true) == true ||
            record.ocrText?.contains(query, ignoreCase = true) == true ||
            record.tags.any { it.name.contains(query, ignoreCase = true) } ||
            memoryTypes.any { type ->
                MemoryType.fromString(type)?.koreanName?.contains(query, ignoreCase = true) == true
            }

    /** 날짜 필터가 시작되는 시각. 오늘은 오늘 0시, 이번 주는 이번 주 월요일 0시(기기 시간대 기준). */
    fun startOf(dateFilter: DateFilter, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val startDate = when (dateFilter) {
            DateFilter.TODAY -> today
            DateFilter.THIS_WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }
        return startDate.atStartOfDay(zone).toInstant().toEpochMilli()
    }
}

/**
 * 다시 보기(Recall) 화면에 모을 기록을 고른다.
 *
 * 사용자가 "다시 볼 기록으로 저장"을 켰거나, 기억 유형을 "나중에 보기"로 고른 기록,
 * 그리고 메모에 할 일 낌새가 있는 낱말([MEMO_KEYWORDS])이 든 기록을 최신순으로 모은다.
 */
object RecallSelector {

    val MEMO_KEYWORDS = listOf("나중에", "확인", "만들기", "사야 함", "정리", "TODO")

    fun select(
        records: List<PhotoRecord>,
        recallFlaggedIds: Set<String>,
        memoryTypesByRecord: Map<String, List<String>>
    ): List<PhotoRecord> =
        records.filter { record ->
            record.id in recallFlaggedIds ||
                memoryTypesByRecord[record.id].orEmpty().any { it.equals(MemoryType.Later.name, ignoreCase = true) } ||
                memoHasKeyword(record.memo)
        }.sortedByDescending { it.createdAt }

    private fun memoHasKeyword(memo: String?): Boolean =
        memo != null && MEMO_KEYWORDS.any { memo.contains(it, ignoreCase = true) }
}
