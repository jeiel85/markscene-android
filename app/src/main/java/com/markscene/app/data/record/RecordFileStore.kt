package com.markscene.app.data.record

import com.markscene.app.core.model.PhotoRecord
import java.io.File
import java.net.URI

/**
 * 기록에 딸린 파일을 다룬다. 사진은 `filesDir/records/`, 오디오 메모는 `filesDir/audio/` 에 둔다.
 *
 * 이 두 폴더는 사용자 데이터이므로 캐시 정리 대상이 아니며, 기록을 삭제할 때만 여기서 지운다.
 * Context 대신 디렉터리를 받아 JVM 단위 테스트로 확인할 수 있게 했다.
 */
class RecordFileStore(private val filesDir: File) {

    val recordsDir: File get() = File(filesDir, RECORDS_DIR)
    val audioDir: File get() = File(filesDir, AUDIO_DIR)

    /**
     * 삭제된 기록들의 사진·오디오 파일을 지운다.
     * @return 지운 파일 수
     */
    fun deleteFilesOf(records: Collection<PhotoRecord>): Int =
        records.sumOf { record ->
            listOf(record.imageUri, record.audioMemoUri).count { deleteOwnedFile(it) }
        }

    /**
     * [uriString] 이 이 앱이 만든 기록 파일이면 지운다.
     * `content://` 처럼 다른 앱의 파일이나, 기록 폴더 밖을 가리키는 경로는 건드리지 않는다.
     */
    fun deleteOwnedFile(uriString: String?): Boolean {
        val file = resolveOwnedFile(uriString) ?: return false
        return file.isFile && file.delete()
    }

    /** `file://` URI 가 기록 폴더 바로 아래 파일을 가리킬 때만 그 파일을 돌려준다. */
    internal fun resolveOwnedFile(uriString: String?): File? {
        if (uriString.isNullOrBlank()) return null
        return try {
            val uri = URI(uriString)
            if (!"file".equals(uri.scheme, ignoreCase = true)) return null
            val path = uri.path?.takeIf { it.isNotBlank() } ?: return null
            // ".." 로 폴더를 벗어나는 경로를 걸러내기 위해 정규화한 경로로 비교한다.
            val file = File(path).canonicalFile
            val parent = file.parentFile ?: return null
            if (parent == recordsDir.canonicalFile || parent == audioDir.canonicalFile) file else null
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        const val RECORDS_DIR = "records"
        const val AUDIO_DIR = "audio"
    }
}
