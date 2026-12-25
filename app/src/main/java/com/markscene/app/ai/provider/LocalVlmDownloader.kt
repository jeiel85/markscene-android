package com.markscene.app.ai.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 로컬 AI 모델 다운로드 진행 상태. */
data class LocalVlmDownloadState(
    val isDownloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    /**
     * 방금 끝난 다운로드의 결과(성공하면 모델 이름).
     * 화면이 안내를 띄운 뒤 [LocalVlmDownloader.consumeResult] 로 비운다.
     */
    val result: Result<String>? = null
)

/**
 * 로컬 AI 모델 다운로드를 화면과 분리해 실행한다.
 *
 * 다운로드를 화면의 코루틴에서 돌리면 화면 회전 등으로 Activity 가 다시 만들어질 때 수 GB 짜리
 * 다운로드가 끊긴다. 그래서 앱 프로세스 수명의 [scope] 에서 돌리고, 화면은 [state] 만 구독한다.
 * 앱 프로세스가 종료되면 다운로드도 끝나며, 이어받기는 하지 않는다.
 */
class LocalVlmDownloader(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(LocalVlmDownloadState())
    val state: StateFlow<LocalVlmDownloadState> = _state.asStateFlow()

    /**
     * 다운로드를 시작한다. 이미 받는 중이면 아무것도 하지 않고 false 를 돌려준다.
     * @param download 진행률 콜백을 받아 실제로 내려받는 함수
     */
    @Synchronized
    fun start(download: suspend (onProgress: (bytesRead: Long, totalBytes: Long) -> Unit) -> Result<String>): Boolean {
        if (_state.value.isDownloading) return false
        _state.value = LocalVlmDownloadState(isDownloading = true)
        scope.launch {
            val result = try {
                download { bytesRead, totalBytes ->
                    _state.update { it.copy(downloadedBytes = bytesRead, totalBytes = totalBytes) }
                }
            } catch (e: CancellationException) {
                _state.value = LocalVlmDownloadState()
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            _state.value = LocalVlmDownloadState(result = result)
        }
        return true
    }

    /** 화면이 결과 안내를 띄웠음을 알린다. 같은 결과를 두 번 안내하지 않게 한다. */
    fun consumeResult() {
        _state.update { it.copy(result = null) }
    }

    companion object {
        /** 앱 프로세스가 살아 있는 동안 유지되는 다운로더. */
        val shared: LocalVlmDownloader by lazy {
            LocalVlmDownloader(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        }
    }
}
