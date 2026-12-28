package com.markscene.app.data

import android.content.Context
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.room.withTransaction
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.Diary
import com.markscene.app.domain.PageColour
import com.markscene.app.domain.Photo
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 사진을 넣은 결과. */
data class Added(val photos: List<Photo>, val failed: Int)

class DiaryRepository(
    private val context: Context,
    private val db: DiaryDatabase,
    val store: PhotoStore,
    private val reader: PhotoReader,
    private val settings: Settings
) {
    private val dao = db.dao()
    private val dayWrites = Mutex()

    fun pages(today: Flow<LocalDate>): Flow<List<DayPage>> =
        combine(dao.photos(), dao.days(), today) { photos, days, now ->
            Diary.pages(
                photos = photos.map { it.toPhoto() },
                notes = days.associate { LocalDate.ofEpochDay(it.day) to it.note },
                covers = days.mapNotNull { d -> d.coverId?.let { LocalDate.ofEpochDay(d.day) to it } }.toMap(),
                today = now
            )
        }.flowOn(Dispatchers.Default)

    suspend fun add(uris: List<Uri>): Added = withContext(Dispatchers.IO) {
        var failed = 0
        val photos = uris.mapNotNull { uri ->
            try {
                val stored = store.add(uri, LocalDateTime.now())
                Photo(
                    id = stored.id,
                    file = stored.file,
                    day = stored.takenAt.toLocalDate(),
                    takenAt = stored.takenAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                    aspect = stored.aspect,
                    colour = stored.colour
                ).also { dao.insertPhoto(it.toRow()) }
            } catch (e: IOException) {
                failed++
                null
            } catch (e: SecurityException) {
                failed++
                null
            }
        }
        Added(photos, failed)
    }

    /** 넣은 사진에서 태그와 글자를 읽어 둔다. 오래 걸리므로 넣은 뒤에 따로 부른다. */
    suspend fun read(photos: List<Photo>) = withContext(Dispatchers.IO) {
        for (photo in photos) {
            val bitmap = store.load(photo.file, 1600) ?: continue
            val found = reader.read(bitmap)
            bitmap.recycle()
            db.withTransaction {
                // 읽는 사이에 지웠을 수 있다.
                if (dao.has(photo.id)) {
                    dao.insertTags(found.tags.map { TagRow(photo.id, it) })
                    if (found.words.isNotEmpty()) dao.setWords(photo.id, found.words)
                }
            }
        }
    }

    suspend fun setNote(day: LocalDate, note: String) = changeDay(day) { it.copy(note = note) }

    suspend fun appendNote(day: LocalDate, text: String) = changeDay(day) {
        it.copy(note = listOf(it.note, text).filter(String::isNotBlank).joinToString("\n\n"))
    }

    suspend fun setCover(day: LocalDate, photoId: String) = changeDay(day) { it.copy(coverId = photoId) }

    private suspend fun changeDay(day: LocalDate, change: (DayRow) -> DayRow) = dayWrites.withLock {
        dao.putDay(change(dao.day(day.toEpochDay()) ?: DayRow(day.toEpochDay())))
    }

    suspend fun setCaption(id: String, caption: String) = dao.setCaption(id, caption)
    suspend fun setPlace(id: String, place: String) = dao.setPlace(id, place)
    suspend fun addTag(id: String, tag: String) = dao.insertTags(listOf(TagRow(id, tag)))
    suspend fun removeTag(id: String, tag: String) = dao.removeTag(id, tag)
    suspend fun move(id: String, day: LocalDate) = dao.setDay(id, day.toEpochDay())

    suspend fun delete(photo: Photo) = withContext(Dispatchers.IO) {
        try {
            OldDatabase.forget(context.getDatabasePath(OldDatabase.NAME), photo.id)
        } catch (e: SQLiteException) {
            // 옛 파일이 상했어도 일기에서는 지워져야 한다.
            android.util.Log.w("DiaryRepository", "old database unavailable: ${e.javaClass.simpleName}")
        }
        dao.deletePhoto(photo.id)
        store.delete(photo.file, photo.voice)
    }

    /**
     * 2.x 의 기록을 새 일기로 옮긴다. 옛 DB 파일은 그대로 두고 사진 파일은 같은 것을 함께 쓴다.
     * 끝까지 옮겼을 때만 끝난 것으로 적으므로, 중간에 멈추면 다음에 다시 한다.
     *
     * @return 옮긴 기록 수
     */
    suspend fun moveOldRecords(): Int = withContext(Dispatchers.IO) {
        if (settings.oldRecordsMoved) return@withContext 0
        val records = readOldDatabase()
        val count = insertOld(records) { record ->
            val photo = fileName(record.imageUri) ?: copyIn(record)
            photo to record.audioUri?.let(::fileName)
        }
        settings.oldRecordsMoved = true
        // 새 앱에서 쓰지 않는 3.6GB 모델 파일과 그 내려받기용 토큰을 치운다.
        File(context.filesDir, "local_vlm").deleteRecursively()
        context.deleteSharedPreferences("secure_settings")
        count
    }

    /** 열기만 해도 파일이 바뀔 수 있어 사본(WAL 포함)을 읽는다. */
    private fun readOldDatabase(): List<OldRecord> {
        val original = context.getDatabasePath(OldDatabase.NAME)
        if (!original.isFile) return emptyList()
        val dir = File(context.cacheDir, "old").apply { mkdirs() }
        try {
            for (suffix in listOf("", "-wal")) {
                val from = File(original.path + suffix)
                if (from.isFile) from.copyTo(File(dir, original.name + suffix), overwrite = true)
            }
            return OldDatabase.read(File(dir, original.name))
        } finally {
            dir.deleteRecursively()
        }
    }

    /** 앱이 사진을 복사하지 않던 때의 기록은 갤러리를 가리킨다. 아직 읽을 수 있으면 지금 복사한다. */
    private fun copyIn(record: OldRecord): String? {
        if (!record.imageUri.startsWith("content:")) return null
        return try {
            store.add(Uri.parse(record.imageUri), LocalDateTime.now()).file
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }

    private fun fileName(uri: String): String? =
        uri.takeIf { it.startsWith("file:") }?.let { Uri.parse(it).lastPathSegment }

    /** [files] 는 기록의 (사진, 오디오) 파일 이름. 사진이 없어도 글이 남아 있으니 기록은 넣는다. */
    suspend fun insertOld(records: List<OldRecord>, files: (OldRecord) -> Pair<String?, String?>): Int {
        val photos = records.map { record ->
            val (photoName, voiceName) = files(record)
            val file = photoName?.let(store::photoFile)
            val size = file?.let(store::measure)
            record.toPhoto(
                file = if (size == null) "" else file?.name.orEmpty(),
                voice = voiceName?.takeIf { store.voiceFile(it) != null },
                aspect = size?.first ?: 1f,
                colour = size?.second ?: PageColour.NEUTRAL,
                zone = ZoneId.systemDefault()
            )
        }
        return insertAll(photos, emptyList())
    }

    /**
     * 이미 있는 사진과 이미 쓴 글은 덮어쓰지 않는다. 파일을 잃은 사진이면 파일만 되찾아 준다.
     * @return 새로 들어왔거나 되찾은 사진 수
     */
    suspend fun insertAll(photos: List<Photo>, days: List<DayRow>): Int = db.withTransaction {
        for (day in days) {
            val mine = dao.day(day.day)
            if (mine == null) {
                dao.putDay(day)
            } else {
                dao.putDay(mine.copy(note = mine.note.ifBlank { day.note }, coverId = mine.coverId ?: day.coverId))
            }
        }
        photos.count { photo ->
            val isNew = dao.insertPhoto(photo.toRow()) != -1L
            if (isNew) dao.insertTags(photo.tags.map { TagRow(photo.id, it) })
            val found = !isNew && photo.file.isNotEmpty() && dao.file(photo.id)?.let(store::photoFile) == null
            if (found) dao.setFile(photo.id, photo.file, photo.aspect, photo.colour)
            isNew || found
        }
    }

    suspend fun snapshot(): Pair<List<Photo>, List<DayRow>> =
        db.withTransaction { dao.allPhotos().map { it.toPhoto() } to dao.allDays() }
}
