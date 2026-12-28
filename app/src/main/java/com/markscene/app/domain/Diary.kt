package com.markscene.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 일기에 붙인 사진 한 장. */
data class Photo(
    val id: String,
    /** 앱 저장소 `records/` 안의 파일 이름. 사진 파일을 잃은 옛 기록이면 빈 문자열. */
    val file: String,
    val day: LocalDate,
    val takenAt: Long,
    val caption: String = "",
    val place: String = "",
    /** 사진에서 읽은 글자. 찾기에 쓴다. */
    val words: String = "",
    val aspect: Float = 1f,
    val colour: Int = PageColour.NEUTRAL,
    /** 옛 기록에 붙어 있던 오디오 파일 이름(`audio/`). */
    val voice: String? = null,
    val tags: List<String> = emptyList()
)

/** 하루 = 한 지면. */
data class DayPage(
    val day: LocalDate,
    val photos: List<Photo> = emptyList(),
    val note: String = "",
    val coverId: String? = null
) {
    val cover: Photo? get() = photos.firstOrNull { it.id == coverId } ?: photos.firstOrNull()
    val isBlank: Boolean get() = photos.isEmpty() && note.isBlank()
}

object Diary {
    /** 사진·글이 있는 날을 날짜순으로 모은다. [today] 는 비어 있어도 넣는다. */
    fun pages(
        photos: List<Photo>,
        notes: Map<LocalDate, String>,
        covers: Map<LocalDate, String>,
        today: LocalDate
    ): List<DayPage> {
        val byDay = photos.groupBy { it.day }
        return (byDay.keys + notes.filterValues { it.isNotBlank() }.keys + today)
            .sorted()
            .map { day ->
                DayPage(
                    day = day,
                    photos = byDay[day].orEmpty().sortedWith(compareBy({ it.takenAt }, { it.id })),
                    note = notes[day].orEmpty(),
                    coverId = covers[day]
                )
            }
    }

    /** 지난 해들의 같은 날. 가까운 해부터. */
    fun sameDayBefore(pages: List<DayPage>, day: LocalDate): List<DayPage> =
        pages.filter {
            it.day.year < day.year && it.day.monthValue == day.monthValue &&
                it.day.dayOfMonth == day.dayOfMonth && it.photos.isNotEmpty()
        }.sortedByDescending { it.day }
}

/** 사진을 어느 날 지면에 놓을지 정한다. */
object TakenAt {
    private val EXIF = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    /** 사진에 적힌 시각은 찍은 곳의 시각이므로 시간대를 바꾸지 않는다. */
    fun fromExif(value: String?): LocalDateTime? =
        value?.trim()?.let { runCatching { LocalDateTime.parse(it, EXIF) }.getOrNull() }

    /**
     * 사진 속 시각 → 갤러리가 아는 시각 → [now] 순으로 고른다.
     * 앞날이거나 1970년 이전이면 시계가 틀린 것으로 보고 다음 것을 쓴다.
     */
    fun choose(exif: LocalDateTime?, galleryMillis: Long?, now: LocalDateTime, zone: ZoneId): LocalDateTime {
        val gallery = galleryMillis?.takeIf { it > 0 }
            ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
        return listOfNotNull(exif, gallery).firstOrNull { it.year > 1970 && it <= now } ?: now
    }
}

/** 찾은 것 하나. [photo] 가 없으면 그날의 글에서 찾은 것이다. */
data class Hit(val photo: Photo?, val day: LocalDate, val snippet: String)

/** 띄어 쓴 낱말이 모두 들어 있는 사진과 글을 새 것부터 돌려준다. */
object Search {
    fun find(pages: List<DayPage>, query: String): List<Hit> {
        val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        return pages.asReversed().flatMap { page ->
            val note = page.note.takeIf { note -> terms.all { it in note.lowercase() } }
                ?.let { Hit(null, page.day, cut(it, terms)) }
            val photos = page.photos
                .filter { photo -> fields(photo).joinToString("\n").lowercase().let { all -> terms.all { it in all } } }
                .map { Hit(it, page.day, snippet(it, terms)) }
            listOfNotNull(note) + photos
        }
    }

    /** 많이 붙은 태그와 장소. */
    fun frequent(pages: List<DayPage>, limit: Int = 18): List<String> =
        pages.flatMap { page -> page.photos.flatMap { it.tags + it.place } }
            .filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareBy({ -it.value }, { it.key }))
            .take(limit)
            .map { it.key }

    private fun fields(p: Photo) = listOf(p.caption, p.place, p.tags.joinToString(" · "), p.words)

    /** 사진 밑에 보여 줄 한 줄. 글이나 사진 속 글자에서 찾았으면 그 자리를, 태그나 장소면 사진 글을 먼저 보인다. */
    private fun snippet(p: Photo, terms: List<String>): String {
        fun has(text: String) = terms.any { it in text.lowercase() }
        return cut(
            when {
                has(p.caption) -> p.caption
                has(p.words) -> p.words
                else -> p.caption.ifBlank { fields(p).firstOrNull(::has).orEmpty() }
            },
            terms
        )
    }

    private fun cut(source: String, terms: List<String>): String {
        val line = source.replace(Regex("\\s+"), " ").trim()
        val at = terms.map { line.lowercase().indexOf(it) }.filter { it >= 0 }.minOrNull() ?: 0
        val from = if (at <= 24) 0 else at - 12
        val to = minOf(line.length, from + 60)
        return (if (from > 0) "…" else "") + line.substring(from, to) + (if (to < line.length) "…" else "")
    }
}
