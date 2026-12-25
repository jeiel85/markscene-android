package com.markscene.app.ui.util

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.markscene.app.data.record.RecordFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 기록에 붙인 오디오 메모를 앱 저장소(`filesDir/audio/`)에 보관한다.
 *
 * 문서 선택기가 준 `content://` URI 는 앱을 다시 켜면 읽기 권한이 사라져 재생할 수 없다.
 * 그래서 저장할 때 파일을 앱 안으로 복사하고, 기록에는 그 복사본의 경로를 남긴다.
 */
object AudioMemoStore {

    /** [sourceUri] 의 오디오를 `filesDir/audio/<recordId>.<확장자>` 로 복사한다. 실패하면 null. */
    suspend fun importAudio(context: Context, sourceUri: Uri, recordId: String): File? =
        withContext(Dispatchers.IO) {
            val audioDir = File(context.filesDir, RecordFileStore.AUDIO_DIR).apply { mkdirs() }
            val extension = context.contentResolver.getType(sourceUri)
                ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                ?.takeIf { it.isNotBlank() }
                ?: DEFAULT_EXTENSION
            val target = File(audioDir, "$recordId.$extension")
            try {
                val input = context.contentResolver.openInputStream(sourceUri) ?: return@withContext null
                input.use { source -> target.outputStream().use { source.copyTo(it) } }
                target.takeIf { it.length() > 0 } ?: run {
                    target.delete()
                    null
                }
            } catch (e: Exception) {
                target.delete()
                null
            }
        }

    private const val DEFAULT_EXTENSION = "audio"
}
