package com.markscene.app.data

import android.content.Context
import android.net.Uri
import com.markscene.app.domain.Photo
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class BackupFile(val format: Int, val photos: List<BackupPhoto>, val days: List<BackupDay>)

@Serializable
private data class BackupPhoto(
    val id: String,
    val file: String,
    val day: String,
    val takenAt: Long,
    val caption: String = "",
    val place: String = "",
    val words: String = "",
    val aspect: Float = 1f,
    val colour: Int = 0,
    val voice: String? = null,
    val tags: List<String> = emptyList()
)

@Serializable
private data class BackupDay(val day: String, val note: String = "", val coverId: String? = null)

/**
 * 일기 전체를 ZIP 하나로 내보내고 되돌린다.
 *
 * `diary.json`(되돌릴 때 읽는 것), `diary.md`(사람이 읽는 것), `photos/`, `audio/` 로 이루어진다.
 * 2.x 가 만든 백업(`data.json`)도 되돌린다.
 */
class Backup(private val context: Context, private val repository: DiaryRepository) {
    private val store = repository.store
    private val json = Json { ignoreUnknownKeys = true }

    /** @return 담은 사진 수 */
    suspend fun export(target: Uri): Int = withContext(Dispatchers.IO) {
        val (photos, days) = repository.snapshot()
        // "wt": 이미 있던 더 긴 파일을 골랐을 때 뒷부분이 남지 않게 한다.
        val out = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("cannot open")
        ZipOutputStream(out.buffered()).use { zip ->
            zip.text("diary.json", json.encodeToString(toFile(photos, days)))
            zip.text("diary.md", markdown(photos, days))
            for (photo in photos) {
                store.photoFile(photo.file)?.let { zip.file("photos/${it.name}", it) }
                photo.voice?.let(store::voiceFile)?.let { zip.file("audio/${it.name}", it) }
            }
        }
        photos.size
    }

    /**
     * 백업을 지금 일기에 더한다. 같은 사진은 두 번 넣지 않고, 이미 쓴 글은 그대로 둔다.
     * @return 새로 들어온 사진 수
     */
    suspend fun restore(source: Uri): Int = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            unzip(source, dir)
            val new = File(dir, "diary.json")
            val old = File(dir, "data.json")
            when {
                new.isFile -> restoreNew(new.readText(), dir)
                old.isFile -> restoreOld(old.readText(), File(dir, "extras.json").takeIf { it.isFile }?.readText(), dir)
                else -> throw IOException("not a diary backup")
            }
        } catch (e: SerializationException) {
            throw IOException("broken backup", e)
        } catch (e: IllegalArgumentException) {
            // ZIP 항목 이름의 글자가 깨졌거나 날짜·숫자 칸에 다른 것이 들어 있을 때.
            throw IOException("broken backup", e)
        } finally {
            dir.deleteRecursively()
        }
    }

    private suspend fun restoreNew(text: String, dir: File): Int {
        val file = json.decodeFromString<BackupFile>(text)
        if (file.format > FORMAT) throw IOException("made by a newer version")
        val photos = file.photos.map { p ->
            Photo(
                id = p.id,
                file = keep(File(dir, "photos"), p.file, store.photos) ?: "",
                day = LocalDate.parse(p.day),
                takenAt = p.takenAt,
                caption = p.caption,
                place = p.place,
                words = p.words,
                aspect = p.aspect.takeIf { it.isFinite() && it > 0.05f } ?: 1f,
                colour = p.colour,
                voice = p.voice?.let { keep(File(dir, "audio"), it, store.voices) },
                tags = p.tags
            )
        }
        return repository.insertAll(photos, file.days.map { DayRow(LocalDate.parse(it.day).toEpochDay(), it.note, it.coverId) })
    }

    private suspend fun restoreOld(data: String, extras: String?, dir: File): Int {
        val voices = File(dir, "audio").listFiles().orEmpty().associateBy { it.nameWithoutExtension }
        // 이미 있는 사진은 파일 이름이 달라(.webp) 한 벌 더 생기지 않게 건너뛴다.
        val mine = repository.snapshot().first.filter { store.photoFile(it.file) != null }.map { it.id }.toSet()
        return repository.insertOld(OldBackup.parse(data, extras).filter { it.id !in mine }) { record ->
            keep(File(dir, "images"), "${record.id}.jpg", store.photos) to
                voices[record.id]?.let { keep(File(dir, "audio"), it.name, store.voices) }
        }
    }

    /** 풀어 둔 파일을 앱 저장소로 옮긴다. 같은 이름이 이미 있으면 지금 것을 쓴다. */
    private fun keep(from: File, name: String, to: File): String? {
        if (!PhotoStore.isPlainName(name)) return null
        val target = File(to, name)
        if (target.isFile) return name
        val source = File(from, name).takeIf { it.isFile } ?: return null
        to.mkdirs()
        source.copyTo(target)
        return name
    }

    private fun unzip(source: Uri, dir: File) {
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("cannot open")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val folder = entry.name.substringBefore('/', "")
                val name = entry.name.substringAfter('/')
                if (entry.isDirectory || folder !in FOLDERS || !PhotoStore.isPlainName(name)) continue
                val target = File(if (folder.isEmpty()) dir else File(dir, folder).apply { mkdirs() }, name)
                target.outputStream().use { zip.copyTo(it) }
            }
        }
    }

    private fun toFile(photos: List<Photo>, days: List<DayRow>) = BackupFile(
        format = FORMAT,
        photos = photos.map {
            BackupPhoto(
                it.id, it.file, it.day.toString(), it.takenAt, it.caption, it.place, it.words,
                it.aspect, it.colour, it.voice, it.tags
            )
        },
        days = days.map { BackupDay(LocalDate.ofEpochDay(it.day).toString(), it.note, it.coverId) }
    )

    private fun markdown(photos: List<Photo>, days: List<DayRow>): String = buildString {
        val notes = days.associate { LocalDate.ofEpochDay(it.day) to it.note }.filterValues { it.isNotBlank() }
        val byDay = photos.groupBy { it.day }
        for (day in (byDay.keys + notes.keys).sorted()) {
            append("## $day\n\n")
            notes[day]?.let { append(it.trim()).append("\n\n") }
            for (photo in byDay[day].orEmpty()) {
                if (photo.file.isNotEmpty()) append("![](photos/${photo.file})\n\n")
                if (photo.caption.isNotBlank()) append(photo.caption.trim()).append("\n\n")
                val small = listOf(photo.place) + photo.tags.map { "#" + it.replace(' ', '_') }
                small.filter { it.isNotBlank() }.joinToString(" ").ifEmpty { null }?.let { append(it).append("\n\n") }
            }
        }
    }

    private fun ZipOutputStream.text(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray())
        closeEntry()
    }

    private fun ZipOutputStream.file(name: String, file: File) {
        putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(this) }
        closeEntry()
    }

    private companion object {
        const val FORMAT = 3
        val FOLDERS = setOf("", "photos", "images", "audio")
    }
}
