package com.markscene.app.ui.util

/**
 * 다른 앱의 '공유하기'(ACTION_SEND)로 받은 데이터를 기록 생성 화면에 넘길 값으로 바꾼다.
 *
 * Android 타입에 묶이지 않도록 Intent 에서 꺼낸 원시 값만 받는다(단위 테스트 대상).
 * - 이미지(image 계열 MIME)는 content:// 스트림만 받는다. file:// 같은 다른 스킴은 앱 내부 파일을
 *   읽게 만드는 데 쓰일 수 있어 지원하지 않는 형식으로 처리한다.
 * - 텍스트(text/plain)는 메모로, 제목(EXTRA_SUBJECT)은 제목으로 넣는다. 기록에는 사진이
 *   필요하므로 텍스트만 받은 경우 생성 화면에서 사진을 고르게 한다.
 */
object SharedContentParser {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val MAX_MEMO_LENGTH = 5_000
    const val MAX_TITLE_LENGTH = 200

    /** 공유 인텐트가 아니면 null, 공유 인텐트면 처리 결과를 돌려준다. */
    fun parse(
        action: String?,
        mimeType: String?,
        streamUri: String?,
        text: CharSequence?,
        subject: CharSequence?
    ): SharedContent? {
        if (action != ACTION_SEND) return null

        val type = mimeType?.trim()?.lowercase()
        val isImage = type != null && type.startsWith("image/")
        val isPlainText = type == "text/plain"
        if (!isImage && !isPlainText) return SharedContent.Unsupported(mimeType)

        val imageUri = if (isImage && !streamUri.isNullOrBlank()) {
            if (!isContentUri(streamUri)) return SharedContent.Unsupported(mimeType)
            streamUri
        } else {
            null
        }

        val rawMemo = text?.toString()?.trim().orEmpty()
        val memoTruncated = rawMemo.length > MAX_MEMO_LENGTH
        val memo = rawMemo.take(MAX_MEMO_LENGTH).ifBlank { null }
        val title = subject?.toString()?.trim()?.take(MAX_TITLE_LENGTH)?.ifBlank { null }
            // 브라우저처럼 제목과 본문이 같은 값이면 메모에만 남긴다.
            ?.takeUnless { it == memo }

        if (imageUri == null && memo == null && title == null) return SharedContent.Empty

        return SharedContent.Record(
            imageUri = imageUri,
            title = title,
            memo = memo,
            memoTruncated = memoTruncated
        )
    }

    private fun isContentUri(uri: String): Boolean =
        uri.substringBefore(':', missingDelimiterValue = "").equals("content", ignoreCase = true)
}

sealed interface SharedContent {
    /** 기록 생성 화면으로 넘길 내용. imageUri 가 없으면 텍스트만 받은 경우다. */
    data class Record(
        val imageUri: String?,
        val title: String?,
        val memo: String?,
        val memoTruncated: Boolean
    ) : SharedContent

    /** 공유는 받았지만 사진도 텍스트도 비어 있다. */
    data object Empty : SharedContent

    /** 지원하지 않는 형식(타입 또는 URI 스킴)이다. */
    data class Unsupported(val mimeType: String?) : SharedContent
}
