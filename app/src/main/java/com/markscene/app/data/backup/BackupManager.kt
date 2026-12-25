package com.markscene.app.data.backup

import android.content.Context
import android.net.Uri
import com.markscene.app.core.model.AdvancedAnalysis
import com.markscene.app.core.model.ChatMessage
import com.markscene.app.core.model.MemoryContext
import com.markscene.app.core.model.MemorySource
import com.markscene.app.core.model.PhotoRecord
import com.markscene.app.data.record.RecordFileStore
import com.markscene.app.data.record.RoomRecordRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 기록 목록(`data.json`) 밖의 데이터. 예전 백업에는 이 항목이 없으며, 없어도 복구된다.
 */
@Serializable
data class BackupExtras(
    val formatVersion: Int = BackupManager.FORMAT_VERSION,
    /** 기억 맥락('다시 볼 기록' 표시 포함). */
    val memoryContexts: List<MemoryContext> = emptyList(),
    /** 기록 id → 기억 유형 이름. */
    val memoryTypes: Map<String, List<String>> = emptyMap(),
    val analyses: List<AdvancedAnalysis> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList()
)

/** 백업 결과. [missingImages] 는 사진 파일을 읽지 못해 사진 없이 백업된 기록 수. */
data class BackupSummary(val recordCount: Int, val missingImages: Int)

/** 복구 결과. [skippedWithoutImage] 는 백업 안에 사진이 없어 복구하지 못한 기록 수. */
data class RestoreSummary(val restoredCount: Int, val skippedWithoutImage: Int)

/**
 * 기록을 ZIP 하나로 내보내고 되돌린다.
 *
 * ZIP 구성: `data.json`(기록·태그), `extras.json`(기억 유형·다시 보기 표시·분석 요약·대화),
 * `images/<기록 id>.jpg`(사진), `audio/<기록 id>.<확장자>`(오디오 메모).
 *
 * @param runInTransaction 복구할 때 DB 쓰기를 한 트랜잭션으로 묶는 함수
 */
class BackupManager(
    private val context: Context,
    private val repository: RoomRecordRepository,
    filesDir: File = context.filesDir,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() }
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val fileStore = RecordFileStore(filesDir)

    suspend fun exportBackup(outputUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val records = repository.observeRecords().first()
            val extras = BackupExtras(
                memoryContexts = records.mapNotNull { repository.getMemoryContext(it.id) },
                memoryTypes = records.associate { it.id to repository.getMemoryTypes(it.id) }
                    .filterValues { it.isNotEmpty() },
                analyses = records.mapNotNull { repository.observeLatestAnalysis(it.id).first() },
                chatMessages = records.flatMap { repository.observeMessages(it.id).first() }
            )
            var missingImages = 0

            val outputStream = context.contentResolver.openOutputStream(outputUri)
                ?: throw IOException("백업 파일을 열 수 없습니다.")
            outputStream.use { stream ->
                ZipOutputStream(BufferedOutputStream(stream)).use { zipOut ->
                    zipOut.putNextEntry(ZipEntry(DATA_ENTRY))
                    zipOut.write(json.encodeToString(records).toByteArray())
                    zipOut.closeEntry()

                    zipOut.putNextEntry(ZipEntry(EXTRAS_ENTRY))
                    zipOut.write(json.encodeToString(extras).toByteArray())
                    zipOut.closeEntry()

                    records.forEach { record ->
                        val imageWritten = writeEntry(zipOut, "$IMAGES_PREFIX${record.id}.jpg", record.imageUri)
                        if (!imageWritten) missingImages++

                        // 오디오는 앱 안에 복사해 둔 파일만 담는다(예전 기록의 외부 URI 는 읽을 수 없다).
                        val audioFile = fileStore.resolveOwnedFile(record.audioMemoUri)
                        if (audioFile != null && audioFile.isFile) {
                            val extension = audioFile.extension.ifBlank { DEFAULT_AUDIO_EXTENSION }
                            writeEntry(zipOut, "$AUDIO_PREFIX${record.id}.$extension", Uri.fromFile(audioFile).toString())
                        }
                    }
                }
            }
            Result.success(BackupSummary(recordCount = records.size, missingImages = missingImages))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** [sourceUri] 를 읽을 수 있으면 ZIP 항목으로 쓴다. 읽을 수 없으면 항목을 만들지 않고 false. */
    private fun writeEntry(zipOut: ZipOutputStream, entryName: String, sourceUri: String): Boolean {
        val input = try {
            context.contentResolver.openInputStream(Uri.parse(sourceUri))
        } catch (e: Exception) {
            null
        } ?: return false
        input.use { source ->
            zipOut.putNextEntry(ZipEntry(entryName))
            source.copyTo(zipOut)
            zipOut.closeEntry()
        }
        return true
    }

    suspend fun importBackup(inputUri: Uri): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        try {
            val imagesDir = fileStore.recordsDir.apply { mkdirs() }
            val audioDir = fileStore.audioDir.apply { mkdirs() }
            var recordsJson: String? = null
            var extrasJson: String? = null
            val restoredAudio = mutableMapOf<String, File>()

            val inputStream = context.contentResolver.openInputStream(inputUri)
                ?: throw IOException("백업 파일을 열 수 없습니다.")
            inputStream.use { stream ->
                ZipInputStream(stream).use { zipIn ->
                    var entry = zipIn.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        when {
                            entry.isDirectory -> Unit
                            name == DATA_ENTRY -> recordsJson = zipIn.readBytes().toString(Charsets.UTF_8)
                            name == EXTRAS_ENTRY -> extrasJson = zipIn.readBytes().toString(Charsets.UTF_8)
                            name.startsWith(IMAGES_PREFIX) -> safeEntryFileName(name, IMAGES_PREFIX)?.let { fileName ->
                                File(imagesDir, fileName).outputStream().use { zipIn.copyTo(it) }
                            }
                            name.startsWith(AUDIO_PREFIX) -> safeEntryFileName(name, AUDIO_PREFIX)?.let { fileName ->
                                val target = File(audioDir, fileName)
                                target.outputStream().use { zipIn.copyTo(it) }
                                restoredAudio[fileName.substringBeforeLast('.')] = target
                            }
                        }
                        zipIn.closeEntry()
                        entry = zipIn.nextEntry
                    }
                }
            }

            val records = recordsJson?.let { json.decodeFromString<List<PhotoRecord>>(it) }
                ?: throw IOException("MarkScene 백업 파일이 아닙니다(data.json 없음).")
            // extras.json 이 없거나(예전 백업) 읽을 수 없어도 기록 자체는 복구한다.
            val extras = extrasJson
                ?.let { runCatching { json.decodeFromString<BackupExtras>(it) }.getOrNull() }
                ?: BackupExtras()

            // 사진이 없는 기록은 화면에 빈 카드로 남으므로 복구하지 않고, 몇 개인지 알려 준다.
            val restorable = records.filter { record ->
                safeEntryFileName("$IMAGES_PREFIX${record.id}.jpg", IMAGES_PREFIX) != null &&
                    File(imagesDir, "${record.id}.jpg").isFile
            }
            val restoredIds = restorable.map { it.id }.toSet()

            runInTransaction {
                restorable.forEach { record ->
                    val imageFile = File(imagesDir, "${record.id}.jpg")
                    repository.saveRecord(
                        record.copy(
                            imageUri = Uri.fromFile(imageFile).toString(),
                            audioMemoUri = restoredAudioUri(record, restoredAudio)
                        )
                    )
                }
                extras.memoryContexts.filter { it.recordId in restoredIds }
                    .forEach { repository.saveMemoryContext(it) }
                extras.memoryTypes.filterKeys { it in restoredIds }
                    .forEach { (recordId, types) ->
                        repository.saveMemoryTypes(recordId, types, MemorySource.User, true)
                    }
                extras.analyses.filter { it.recordId in restoredIds }
                    .forEach { repository.saveAdvancedAnalysis(it) }
                extras.chatMessages.filter { it.recordId in restoredIds }
                    .forEach { repository.saveChatMessage(it) }
            }

            Result.success(
                RestoreSummary(
                    restoredCount = restorable.size,
                    skippedWithoutImage = records.size - restorable.size
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 복구한 기록의 오디오 경로. 백업에 오디오가 있으면 그 파일을, 없으면 이 기기에 이미 있는
     * 파일만 그대로 둔다. 다른 기기의 파일 경로는 재생할 수 없으므로 비운다.
     */
    private fun restoredAudioUri(record: PhotoRecord, restoredAudio: Map<String, File>): String? {
        restoredAudio[record.id]?.let { return Uri.fromFile(it).toString() }
        val original = record.audioMemoUri ?: return null
        if (!original.startsWith("file:")) return original
        return original.takeIf { fileStore.resolveOwnedFile(it)?.isFile == true }
    }

    companion object {
        const val FORMAT_VERSION = 2
        const val DATA_ENTRY = "data.json"
        const val EXTRAS_ENTRY = "extras.json"
        const val IMAGES_PREFIX = "images/"
        const val AUDIO_PREFIX = "audio/"
        private const val DEFAULT_AUDIO_EXTENSION = "audio"

        /**
         * ZIP 항목 이름에서 [prefix] 뒤의 파일 이름을 꺼낸다.
         * 하위 폴더나 `..` 처럼 대상 폴더를 벗어날 수 있는 이름이면 null(그 항목은 건너뛴다).
         */
        fun safeEntryFileName(entryName: String, prefix: String): String? {
            if (!entryName.startsWith(prefix)) return null
            val fileName = entryName.removePrefix(prefix)
            if (fileName.isBlank() || fileName == "." || fileName == "..") return null
            if (fileName.any { it == '/' || it == '\\' || it == ':' || it.code < 0x20 }) return null
            return fileName
        }
    }
}
