package com.markscene.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageLayoutTest {
    private fun indices(blocks: List<Block>) = blocks.flatMap {
        when (it) {
            is Block.Hero -> listOf(it.index)
            is Block.Full -> listOf(it.index)
            is Block.Side -> listOf(it.index)
            is Block.Strip -> it.indices
        }
    }

    @Test
    fun `every photo appears once and in order after the cover`() {
        val random = Random(7)
        repeat(300) {
            val shapes = List(1 + random.nextInt(30)) { Shape(0.4f + random.nextFloat() * 2, random.nextBoolean()) }
            val cover = random.nextInt(shapes.size)
            val order = indices(PageLayout.plan(shapes, cover))
            assertEquals(cover, order.first())
            assertEquals(shapes.indices.filter { it != cover }, order.drop(1))
        }
    }

    @Test
    fun `portraits are paired instead of standing alone`() {
        val plan = PageLayout.plan(listOf(Shape(1.5f), Shape(0.67f), Shape(0.67f)))
        assertEquals(listOf(Block.Hero(0), Block.Strip(listOf(1, 2))), plan)
    }

    @Test
    fun `a lone portrait with a caption leaves room for its words`() {
        val plan = PageLayout.plan(listOf(Shape(1.5f), Shape(0.67f, hasCaption = true)))
        assertEquals(Block.Side(1, atEnd = false), plan[1])
    }

    @Test
    fun `a long day does not repeat one kind of row`() {
        val plan = PageLayout.plan(List(13) { Shape(1.5f) }).drop(1)
        assertTrue(plan.toString(), plan.any { it is Block.Full } && plan.any { it is Block.Strip })
    }

    @Test
    fun `no photos make no blocks`() = assertEquals(emptyList<Block>(), PageLayout.plan(emptyList()))
}

class PageColourTest {
    @Test
    fun `words stay readable on any photo colour`() {
        val random = Random(3)
        val seeds = List(500) { random.nextInt() or (255 shl 24) } + PageColour.NEUTRAL + 0xFF000000.toInt() + -1
        for (seed in seeds) for (dark in listOf(false, true)) {
            val sheet = PageColour.sheet(PageColour.pick(IntArray(64) { seed }), dark)
            val name = "%08x dark=%s".format(seed, dark)
            assertTrue(name, PageColour.contrast(sheet.ink, sheet.paper) >= 7.0)
            assertTrue(name, PageColour.contrast(sheet.quiet, sheet.paper) >= 4.5)
            assertTrue(name, PageColour.contrast(sheet.quiet, sheet.raised) >= 4.5)
        }
    }

    @Test
    fun `a grey photo falls back to the neutral colour`() =
        assertEquals(PageColour.NEUTRAL, PageColour.pick(IntArray(100) { 0xFF808080.toInt() }))

    @Test
    fun `the widest colour wins`() {
        val pixels = IntArray(100) { if (it < 70) 0xFF2F7FBF.toInt() else 0xFFBF3F2F.toInt() }
        val picked = PageColour.pick(pixels)
        assertTrue((picked and 255) > (picked shr 16 and 255))
    }
}

class StampTest {
    @Test
    fun `date is written like a film camera`() {
        assertEquals("'26  1  5", Stamp.dateText(LocalDate.of(2026, 1, 5)))
        assertEquals("'26 12 28", Stamp.dateText(LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun `strokes stay inside the stamp`() {
        val glyphs = Stamp.glyphs("'26 12 28")
        for (stroke in glyphs.strokes) for (i in stroke.indices step 2) {
            assertTrue(stroke[i] >= -0.001f && stroke[i] <= glyphs.width + 0.001f)
            assertTrue(stroke[i + 1] >= -0.001f && stroke[i + 1] <= 1.001f)
        }
    }
}

class TakenAtTest {
    private val now = LocalDateTime.of(2026, 12, 28, 9, 0)
    private val zone = ZoneId.of("Asia/Seoul")
    private val gallery = LocalDateTime.of(2025, 3, 1, 12, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `the time in the photo comes first`() {
        val exif = TakenAt.fromExif("2024:08:15 18:30:00")
        assertEquals(LocalDateTime.of(2024, 8, 15, 18, 30), TakenAt.choose(exif, gallery, now, zone))
    }

    @Test
    fun `then the gallery and then today`() {
        assertEquals(LocalDateTime.of(2025, 3, 1, 12, 0), TakenAt.choose(null, gallery, now, zone))
        assertEquals(now, TakenAt.choose(null, null, now, zone))
    }

    @Test
    fun `a wrong camera clock is ignored`() {
        assertEquals(now, TakenAt.choose(LocalDateTime.of(2031, 1, 1, 0, 0), null, now, zone))
        assertEquals(now, TakenAt.choose(LocalDateTime.of(1970, 1, 1, 0, 0), null, now, zone))
    }

    @Test
    fun `broken text is not a time`() {
        assertNull(TakenAt.fromExif("0000:00:00 00:00:00"))
        assertNull(TakenAt.fromExif(""))
        assertNull(TakenAt.fromExif(null))
    }
}

class DiaryTest {
    private val today = LocalDate.of(2026, 12, 28)
    private fun photo(id: String, day: LocalDate, at: Long = 0, caption: String = "", tags: List<String> = emptyList(), words: String = "") =
        Photo(id, "$id.jpg", day, at, caption, words = words, tags = tags)

    @Test
    fun `days are in order and today is always there`() {
        val old = LocalDate.of(2025, 5, 5)
        val written = LocalDate.of(2026, 1, 1)
        val pages = Diary.pages(
            listOf(photo("b", old, 2), photo("a", old, 1)), mapOf(written to "새해", old.plusDays(1) to " "), mapOf(old to "b"), today
        )
        assertEquals(listOf(old, written, today), pages.map { it.day })
        assertEquals(listOf("a", "b"), pages[0].photos.map { it.id })
        assertEquals("b", pages[0].cover?.id)
    }

    @Test
    fun `cover falls back when the chosen photo is gone`() =
        assertEquals("a", DayPage(today, listOf(photo("a", today)), coverId = "gone").cover?.id)

    @Test
    fun `same day of earlier years only`() {
        val days = listOf(today.minusYears(2), today.minusYears(1), today.minusDays(1), today)
        val pages = days.mapIndexed { i, d -> DayPage(d, listOf(photo("$i", d))) }
        assertEquals(listOf(today.minusYears(1), today.minusYears(2)), Diary.sameDayBefore(pages, today).map { it.day })
    }

    @Test
    fun `search needs every word and looks everywhere`() {
        val pages = listOf(
            DayPage(today.minusDays(1), listOf(photo("a", today, caption = "강릉 바다", tags = listOf("바다")))),
            DayPage(today, listOf(photo("b", today, words = "합계 12,000원 강릉커피")), note = "강릉에서 돌아왔다")
        )
        assertEquals(listOf(null, "b", "a"), Search.find(pages, "강릉").map { it.photo?.id })
        assertEquals(listOf("a"), Search.find(pages, " 강릉  바다 ").map { it.photo?.id })
        assertEquals(listOf("b"), Search.find(pages, "12,000").map { it.photo?.id })
        assertEquals(emptyList<Hit>(), Search.find(pages, "   "))
    }

    @Test
    fun `a short note is shown whole`() =
        assertEquals("하루 종일 누워 있었다. 겨울 감기.", Search.find(listOf(DayPage(today, note = "하루 종일 누워 있었다. 겨울 감기.")), "겨울").single().snippet)

    @Test
    fun `snippet shows the matching part`() {
        val note = "가".repeat(100) + "찾는말" + "나".repeat(100)
        val hit = Search.find(listOf(DayPage(today, note = note)), "찾는말").single()
        assertTrue(hit.snippet, "찾는말" in hit.snippet && hit.snippet.length <= 62)
    }

    @Test
    fun `labels are korean or nothing`() {
        assertEquals("고양이", Labels.korean("Cat"))
        assertEquals("휴대폰", Labels.korean("mobile phone"))
        assertNull(Labels.korean("Flesh"))
    }
}
