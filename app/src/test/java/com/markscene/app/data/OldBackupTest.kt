package com.markscene.app.data

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.6.13 이 만든 백업의 JSON 모양 그대로 읽는지 확인한다. */
class OldBackupTest {
    private val data = """
        [{"id":"r1","imageUri":"file:///data/user/0/com.markscene.app/files/records/r1.webp","title":"책상","memo":"새로 놓았다",
          "createdAt":1766900000000,"updatedAt":1766900000000,"analysisStatus":"LocalComplete","ocrText":"계약서","space":"거실",
          "tags":[{"id":"t1","recordId":"r1","name":"desk","rawName":null,"source":"LocalImageLabel","confidence":0.9,"userConfirmed":false,"createdAt":1},
                  {"id":"t2","recordId":"r1","name":"내 태그","rawName":null,"source":"User","confidence":null,"userConfirmed":true,"createdAt":1}]}]
    """.trimIndent()
    private val extras = """
        {"formatVersion":2,
         "memoryContexts":[{"id":"c1","recordId":"r1","primaryMemoryType":"Idea","mood":"Unknown","energy":3,"contextType":"Home","isWorthRecalling":true,"recallReason":"다음 달에 확인","createdAt":1,"updatedAt":1}],
         "memoryTypes":{"r1":["Idea","Receipt"]},
         "analyses":[{"id":"a1","recordId":"r1","provider":"local_vlm","sceneSummary":"나무 책상이 보입니다","createdAt":1}],
         "chatMessages":[{"id":"m2","recordId":"r1","role":"assistant","content":"노트북입니다","createdAt":2},
                         {"id":"m1","recordId":"r1","role":"user","content":"이건 뭐지?","createdAt":1}]}
    """.trimIndent()

    @Test
    fun `nothing the user wrote is lost`() {
        val record = OldBackup.parse(data, extras).single()
        assertEquals(
            "책상\n새로 놓았다\n다음 달에 확인\n나무 책상이 보입니다\nQ. 이건 뭐지?\nA. 노트북입니다", record.caption()
        )
        assertEquals(listOf("책상", "내 태그", "아이디어", "영수증", "집", "다시 보기"), record.allTags())
        val photo = record.toPhoto("r1.webp", null, 1.5f, 0, ZoneId.of("Asia/Seoul"))
        assertEquals(LocalDate.of(2025, 12, 28), photo.day)
        assertEquals("거실", photo.place)
        assertEquals("계약서", photo.words)
    }

    @Test
    fun `older backups without extras still open`() {
        assertEquals("책상\n새로 놓았다", OldBackup.parse(data, null).single().caption())
        assertEquals("책상\n새로 놓았다", OldBackup.parse(data, "{broken").single().caption())
    }

    @Test
    fun `names from a zip cannot leave their folder`() {
        assertTrue(PhotoStore.isPlainName("a b.jpg"))
        for (bad in listOf("", ".", "..", "../a", "a/b", "a\\b", "c:a", "a\u0000")) assertFalse(bad, PhotoStore.isPlainName(bad))
    }
}
