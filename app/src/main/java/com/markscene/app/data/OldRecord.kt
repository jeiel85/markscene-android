package com.markscene.app.data

import android.database.sqlite.SQLiteDatabase
import com.markscene.app.domain.Labels
import com.markscene.app.domain.Photo
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** 2.x 의 기록 하나. 옛 DB 와 옛 백업 ZIP 이 모두 이 모양을 거쳐 새 일기로 들어온다. */
data class OldRecord(
    val id: String,
    val imageUri: String,
    val audioUri: String? = null,
    val title: String? = null,
    val memo: String? = null,
    val createdAt: Long,
    val words: String? = null,
    val space: String? = null,
    val tags: List<String> = emptyList(),
    /** 기억 유형·기분·상황의 영어 이름. */
    val kinds: List<String> = emptyList(),
    val recall: Boolean = false,
    val recallReason: String? = null,
    val summaries: List<String> = emptyList(),
    /** 사진에 대해 묻고 답한 것. (사용자가 물었는지, 내용) */
    val talks: List<Pair<Boolean, String>> = emptyList()
) {
    /** 새 일기에는 없는 칸(요약, 묻고 답하기, 다시 볼 이유)은 사진 글에 이어 붙여 남긴다. */
    fun caption(): String = buildList {
        add(title)
        add(memo)
        add(recallReason)
        addAll(summaries)
        talks.forEach { (mine, text) -> add(if (mine) "Q. $text" else "A. $text") }
    }.mapNotNull { it?.trim()?.ifEmpty { null } }.distinct().joinToString("\n")

    fun allTags(): List<String> {
        val named = tags.map { Labels.korean(it) ?: it.trim() }
        val kindNames = kinds.mapNotNull { KINDS[it] }
        val again = if (recall) listOf("다시 보기") else emptyList()
        return (named + kindNames + again).filter { it.isNotEmpty() }.distinct()
    }

    fun toPhoto(file: String, voice: String?, aspect: Float, colour: Int, zone: ZoneId) = Photo(
        id = id,
        file = file,
        day = Instant.ofEpochMilli(createdAt).atZone(zone).toLocalDate(),
        takenAt = createdAt,
        caption = caption(),
        place = space?.trim().orEmpty(),
        words = words?.trim().orEmpty(),
        aspect = aspect,
        colour = colour,
        voice = voice,
        tags = allTags()
    )

    companion object {
        private val KINDS = mapOf(
            "Idea" to "아이디어", "Work" to "업무", "Family" to "가족", "Childcare" to "육아",
            "Receipt" to "영수증", "Place" to "장소", "ItemLocation" to "물건 위치", "Document" to "문서",
            "Shopping" to "쇼핑", "Home" to "집", "SideProject" to "사이드 프로젝트", "Later" to "나중에 보기",
            "Emotion" to "감정 기록", "Good" to "좋음", "Tired" to "피곤", "Stressed" to "스트레스",
            "Calm" to "평온", "Excited" to "신남", "Outside" to "밖", "Travel" to "여행"
        )
    }
}

/** 옛 앱의 DB(1~10판)를 읽기 전용으로 읽는다. 판마다 없는 표와 칸은 건너뛴다. */
object OldDatabase {
    const val NAME = "markscene.db"

    fun read(file: File): List<OldRecord> {
        if (!file.isFile) return emptyList()
        // WAL 에 남은 내용까지 읽으려면 쓰기 가능으로 열어야 하는 기기가 있어, 사본을 열어 읽는다.
        return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            if ("photo_records" !in tables(db)) return emptyList()
            val tags = rows(db, "photo_tags").groupBy({ it["recordId"] }, { it["name"].orEmpty() })
            val kinds = rows(db, "record_memory_types").groupBy({ it["recordId"] }, { it["memoryType"].orEmpty() })
            val contexts = rows(db, "memory_contexts").associateBy { it["recordId"] }
            val summaries = rows(db, "advanced_analysis").groupBy({ it["recordId"] }, { it["sceneSummary"].orEmpty() })
            val talks = rows(db, "chat_messages").sortedBy { it["createdAt"]?.toLongOrNull() ?: 0L }
                .groupBy({ it["recordId"] }, { (it["role"] == "user") to it["content"].orEmpty() })
            rows(db, "photo_records").mapNotNull { row ->
                val id = row["id"] ?: return@mapNotNull null
                val context = contexts[id]
                OldRecord(
                    id = id,
                    imageUri = row["imageUri"].orEmpty(),
                    audioUri = row["audioMemoUri"],
                    title = row["title"],
                    memo = row["memo"],
                    createdAt = row["createdAt"]?.toLongOrNull() ?: return@mapNotNull null,
                    words = row["ocrText"],
                    space = row["space"],
                    tags = tags[id].orEmpty(),
                    kinds = kinds[id].orEmpty() + listOfNotNull(
                        context?.get("primaryMemoryType"), context?.get("mood"), context?.get("contextType")
                    ),
                    recall = context?.get("isWorthRecalling") == "1",
                    recallReason = context?.get("recallReason"),
                    summaries = summaries[id].orEmpty(),
                    talks = talks[id].orEmpty()
                )
            }
        }
    }

    /** 일기에서 지운 기록은 남겨 둔 옛 DB 에서도 지운다. */
    fun forget(file: File, id: String) {
        if (!file.isFile) return
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            // 지운 글이 파일의 빈 자리에 남지 않게 한다.
            db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
            db.beginTransaction()
            try {
                // 찾기 색인은 행을 지워도 낱말이 남는다. 다시 만들 수 있는 것이고 이제 쓰지도 않는다.
                db.execSQL("DROP TABLE IF EXISTS records_fts")
                for (table in tables(db)) {
                    val columns = db.rawQuery("SELECT * FROM `$table` LIMIT 0", null).use { it.columnNames.toSet() }
                    if (table == "photo_records") db.delete(table, "id = ?", arrayOf(id))
                    else if ("recordId" in columns) db.delete("`$table`", "recordId = ?", arrayOf(id))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun tables(db: SQLiteDatabase): Set<String> =
        db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }

    private fun rows(db: SQLiteDatabase, table: String): List<Map<String, String?>> {
        if (table !in tables(db)) return emptyList()
        return db.rawQuery("SELECT * FROM $table", null).use { c ->
            buildList {
                while (c.moveToNext()) add(c.columnNames.indices.associate { c.getColumnName(it) to c.getString(it) })
            }
        }
    }
}

/** 2.x 백업 ZIP 의 `data.json` 과 `extras.json`. */
object OldBackup {
    fun parse(data: String, extras: String?): List<OldRecord> {
        // extras.json 은 2.6.12 부터 생겼다. 없거나 깨졌어도 기록은 살린다.
        val more = extras?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
        val contexts = more.list("memoryContexts").associateBy { it.text("recordId") }
        val kinds = (more?.get("memoryTypes") as? JsonObject).orEmpty()
        val summaries = more.list("analyses").groupBy({ it.text("recordId") }, { it.text("sceneSummary").orEmpty() })
        val talks = more.list("chatMessages").sortedBy { it.number("createdAt") ?: 0L }
            .groupBy({ it.text("recordId") }, { (it.text("role") == "user") to it.text("content").orEmpty() })
        return (Json.parseToJsonElement(data) as JsonArray).filterIsInstance<JsonObject>().mapNotNull { record ->
            val id = record.text("id") ?: return@mapNotNull null
            val context = contexts[id]
            OldRecord(
                id = id,
                imageUri = record.text("imageUri").orEmpty(),
                audioUri = record.text("audioMemoUri"),
                title = record.text("title"),
                memo = record.text("memo"),
                createdAt = record.number("createdAt") ?: return@mapNotNull null,
                words = record.text("ocrText"),
                space = record.text("space"),
                tags = record.list("tags").mapNotNull { it.text("name") },
                kinds = (kinds[id] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull } +
                    listOfNotNull(
                        context?.text("primaryMemoryType"), context?.text("mood"), context?.text("contextType")
                    ),
                recall = (context?.get("isWorthRecalling") as? JsonPrimitive)?.booleanOrNull == true,
                recallReason = context?.text("recallReason"),
                summaries = summaries[id].orEmpty(),
                talks = talks[id].orEmpty()
            )
        }
    }

    private fun JsonObject?.list(key: String): List<JsonObject> =
        (this?.get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

    private fun JsonObject.text(key: String): String? = primitive(this[key])?.contentOrNull
    private fun JsonObject.number(key: String): Long? = primitive(this[key])?.longOrNull
    private fun primitive(e: JsonElement?): JsonPrimitive? = (e as? JsonPrimitive)?.takeIf { it !is JsonNull }
}
