package com.markscene.app.ui.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedContentParserTest {
    private val send = SharedContentParser.ACTION_SEND

    @Test
    fun `non share intent is ignored`() {
        assertNull(SharedContentParser.parse("android.intent.action.MAIN", null, null, null, null))
        assertNull(SharedContentParser.parse(null, "image/jpeg", "content://a/1", null, null))
    }

    @Test
    fun `image share with content uri becomes record`() {
        val result = SharedContentParser.parse(send, "image/jpeg", "content://media/external/images/1", null, null)
        val record = assertIs<SharedContent.Record>(result)
        assertEquals("content://media/external/images/1", record.imageUri)
        assertNull(record.title)
        assertNull(record.memo)
    }

    @Test
    fun `image share keeps accompanying text as memo`() {
        val result = SharedContentParser.parse(send, "image/png", "content://a/2", "  함께 온 설명  ", null)
        val record = assertIs<SharedContent.Record>(result)
        assertEquals("content://a/2", record.imageUri)
        assertEquals("함께 온 설명", record.memo)
    }

    @Test
    fun `image share without stream or text is empty`() {
        assertEquals(SharedContent.Empty, SharedContentParser.parse(send, "image/*", null, null, null))
        assertEquals(SharedContent.Empty, SharedContentParser.parse(send, "image/jpeg", "", "   ", ""))
    }

    @Test
    fun `image share with non content scheme is unsupported`() {
        val fileResult = SharedContentParser.parse(send, "image/jpeg", "file:///data/data/com.markscene.app/files/x.jpg", null, null)
        assertIs<SharedContent.Unsupported>(fileResult)
        val httpResult = SharedContentParser.parse(send, "image/jpeg", "https://example.com/a.jpg", null, null)
        assertIs<SharedContent.Unsupported>(httpResult)
    }

    @Test
    fun `content scheme check is case insensitive`() {
        val result = SharedContentParser.parse(send, "IMAGE/JPEG", "CONTENT://a/3", null, null)
        assertEquals("CONTENT://a/3", assertIs<SharedContent.Record>(result).imageUri)
    }

    @Test
    fun `plain text share becomes memo with subject as title`() {
        val result = SharedContentParser.parse(send, "text/plain", null, "https://example.com/post", "읽을 글 제목")
        val record = assertIs<SharedContent.Record>(result)
        assertNull(record.imageUri)
        assertEquals("읽을 글 제목", record.title)
        assertEquals("https://example.com/post", record.memo)
    }

    @Test
    fun `subject equal to text is not duplicated as title`() {
        val result = SharedContentParser.parse(send, "text/plain", null, "같은 값", "같은 값")
        val record = assertIs<SharedContent.Record>(result)
        assertNull(record.title)
        assertEquals("같은 값", record.memo)
    }

    @Test
    fun `text share ignores stream extra`() {
        val result = SharedContentParser.parse(send, "text/plain", "content://a/4", "메모", null)
        assertNull(assertIs<SharedContent.Record>(result).imageUri)
    }

    @Test
    fun `blank text share is empty`() {
        assertEquals(SharedContent.Empty, SharedContentParser.parse(send, "text/plain", null, " \n\t ", null))
        assertEquals(SharedContent.Empty, SharedContentParser.parse(send, "text/plain", null, null, null))
    }

    @Test
    fun `subject only text share still creates record`() {
        val record = assertIs<SharedContent.Record>(SharedContentParser.parse(send, "text/plain", null, null, "제목만"))
        assertEquals("제목만", record.title)
        assertNull(record.memo)
    }

    @Test
    fun `unsupported or missing mime type is reported`() {
        assertEquals(SharedContent.Unsupported("video/mp4"), SharedContentParser.parse(send, "video/mp4", "content://a/5", null, null))
        assertEquals(SharedContent.Unsupported("text/html"), SharedContentParser.parse(send, "text/html", null, "<b>x</b>", null))
        assertEquals(SharedContent.Unsupported(null), SharedContentParser.parse(send, null, null, "x", null))
    }

    @Test
    fun `long text is truncated and flagged`() {
        val longText = "가".repeat(SharedContentParser.MAX_MEMO_LENGTH + 10)
        val record = assertIs<SharedContent.Record>(SharedContentParser.parse(send, "text/plain", null, longText, null))
        assertEquals(SharedContentParser.MAX_MEMO_LENGTH, record.memo?.length)
        assertTrue(record.memoTruncated)
    }

    @Test
    fun `text at limit is not flagged as truncated`() {
        val text = "a".repeat(SharedContentParser.MAX_MEMO_LENGTH)
        val record = assertIs<SharedContent.Record>(SharedContentParser.parse(send, "text/plain", null, text, null))
        assertEquals(false, record.memoTruncated)
    }

    @Test
    fun `long subject is capped`() {
        val subject = "b".repeat(SharedContentParser.MAX_TITLE_LENGTH + 50)
        val record = assertIs<SharedContent.Record>(SharedContentParser.parse(send, "text/plain", null, "본문", subject))
        assertEquals(SharedContentParser.MAX_TITLE_LENGTH, record.title?.length)
    }
}
