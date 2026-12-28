package com.markscene.app.data

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.markscene.app.domain.Labels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** 찾기에 쓸 것을 사진에서 읽는다. 모두 기기 안에서 한다. 읽지 못하면 비워 둔다. */
class PhotoReader {
    data class Result(val tags: List<String>, val words: String)

    suspend fun read(bitmap: Bitmap): Result = Result(tags(bitmap), words(bitmap))

    private suspend fun tags(bitmap: Bitmap): List<String> = quietly(emptyList()) {
        val options = ImageLabelerOptions.Builder().setConfidenceThreshold(0.72f).build()
        ImageLabeling.getClient(options).use { labeler ->
            labeler.process(InputImage.fromBitmap(bitmap, 0)).await()
                .sortedByDescending { it.confidence }
                .mapNotNull { Labels.korean(it.text) }
                .distinct()
                .take(4)
        }
    }

    /** 한국어 글자 인식은 Google Play 서비스가 내려받아 둔 뒤에야 된다. 그 전에는 빈 글이 나온다. */
    private suspend fun words(bitmap: Bitmap): String = quietly("") {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()).use { recognizer ->
            recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().text.trim()
        }
    }

    private inline fun <T> quietly(empty: T, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // 인식은 덤이다. 실패해도 사진은 이미 일기에 들어가 있다. 사진 내용은 로그에 남기지 않는다.
        android.util.Log.w("PhotoReader", "recognition unavailable: ${e.javaClass.simpleName}")
        empty
    }
}
