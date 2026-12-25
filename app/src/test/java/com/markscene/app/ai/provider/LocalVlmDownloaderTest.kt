package com.markscene.app.ai.provider

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LocalVlmDownloaderTest {

    // Unconfined 에서는 launch 가 첫 중단 지점까지 바로 실행되고, 재개도 그 자리에서 이어진다.
    private val downloader = LocalVlmDownloader(CoroutineScope(Dispatchers.Unconfined))

    @Test
    fun `download reports progress and then the result once`() {
        val finish = CompletableDeferred<Unit>()

        val started = downloader.start { onProgress ->
            onProgress(10L, 100L)
            finish.await()
            Result.success("Gemma")
        }

        assertTrue(started)
        assertEquals(
            LocalVlmDownloadState(isDownloading = true, downloadedBytes = 10L, totalBytes = 100L),
            downloader.state.value
        )

        finish.complete(Unit)
        assertEquals(LocalVlmDownloadState(result = Result.success("Gemma")), downloader.state.value)

        downloader.consumeResult()
        assertEquals(LocalVlmDownloadState(), downloader.state.value)
    }

    @Test
    fun `a second start while downloading is ignored`() {
        val finish = CompletableDeferred<Unit>()
        downloader.start {
            finish.await()
            Result.success("first")
        }

        val startedAgain = downloader.start { Result.success("second") }

        assertFalse(startedAgain)
        finish.complete(Unit)
        assertEquals(Result.success("first"), downloader.state.value.result)
    }

    @Test
    fun `a failed download ends with a failure result and allows a retry`() {
        val failure = IOException("network down")

        downloader.start { Result.failure(failure) }

        val state = downloader.state.value
        assertFalse(state.isDownloading)
        assertEquals(failure, state.result?.exceptionOrNull())

        assertTrue(downloader.start { Result.success("retry") })
        assertEquals(Result.success("retry"), downloader.state.value.result)
    }

    @Test
    fun `an exception thrown by the download becomes a failure result`() {
        downloader.start { throw IllegalStateException("boom") }

        val state = downloader.state.value
        assertFalse(state.isDownloading)
        assertEquals("boom", state.result?.exceptionOrNull()?.message)
    }
}
