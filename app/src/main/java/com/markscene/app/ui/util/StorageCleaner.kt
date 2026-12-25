package com.markscene.app.ui.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 디바이스 저장공간 관리를 위한 유틸리티.
 *
 * 오래된 임시 파일과 캐시를 자동 정리하여 저장공간 부족 상황을 방지합니다.
 * 앱 시작 시 비동기로 실행되며, UI 스레드를 차단하지 않습니다.
 *
 * 정리 대상은 `cacheDir` 아래뿐입니다. `filesDir`(기록 사진 `records/`, 오디오 메모 `audio/`,
 * 로컬 모델 `models/`)은 사용자 데이터이므로 여기서 절대 지우지 않습니다.
 * 기록에 딸린 파일은 기록을 삭제할 때만 지웁니다([com.markscene.app.data.record.RecordFileStore]).
 */
object StorageCleaner {

    /** 7일 이상 된 임시 파일은 정리 대상 */
    private val TEMP_MAX_AGE_MS = TimeUnit.DAYS.toMillis(7)

    /** 촬영 원본·공유용 이미지처럼 곧바로 쓰고 버리는 파일은 3일 뒤 정리 */
    private val SHORT_LIVED_MAX_AGE_MS = TimeUnit.DAYS.toMillis(3)

    /** 캐시 디렉토리가 이 크기를 초과하면 오래된 항목부터 정리 */
    private const val CACHE_MAX_SIZE_BYTES = 300L * 1024 * 1024 // 300 MB

    /** 바로 쓰고 버리는 파일이 쌓이는 `cacheDir` 하위 폴더 */
    private val SHORT_LIVED_CACHE_DIRS = listOf("camera", "camera_temp", "share")

    /**
     * 오래된 임시 파일과 초과 캐시를 정리합니다.
     * 앱 시작 시 호출하는 것이 권장됩니다.
     *
     * @return 정리된 파일 수
     */
    suspend fun cleanup(context: Context): Int = withContext(Dispatchers.IO) {
        try {
            cleanupCache(context.cacheDir)
        } catch (e: Exception) {
            // 저장공간 정리 실패는 치명적이지 않음 - 조용히 넘어감
            0
        }
    }

    /**
     * [cacheDir] 아래의 오래된 임시 파일만 정리합니다. 다른 폴더는 건드리지 않습니다.
     */
    internal fun cleanupCache(cacheDir: File, now: Long = System.currentTimeMillis()): Int {
        var cleanedCount = 0

        // 1. Coil 이미지 캐시 디렉토리 용량 확인 및 초과분 정리
        cleanedCount += cleanCacheIfOverLimit(File(cacheDir, "image_cache"), CACHE_MAX_SIZE_BYTES)

        // 2. cache 디렉토리 바로 아래 파일 정리 (7일 이상)
        cleanedCount += cleanOldFiles(cacheDir, TEMP_MAX_AGE_MS, now)

        // 3. 촬영 원본·공유용 이미지 정리 (3일 이상)
        SHORT_LIVED_CACHE_DIRS.forEach { name ->
            cleanedCount += cleanOldFiles(File(cacheDir, name), SHORT_LIVED_MAX_AGE_MS, now)
        }

        return cleanedCount
    }

    private fun cleanOldFiles(dir: File, maxAgeMs: Long, now: Long): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        val cutoffTime = now - maxAgeMs
        var count = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoffTime) {
                if (file.delete()) count++
            }
        }
        return count
    }

    private fun cleanCacheIfOverLimit(dir: File, maxSizeBytes: Long): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        val totalSize = dir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
        if (totalSize <= maxSizeBytes) return 0

        // 오래된 파일부터 삭제
        var count = 0
        dir.listFiles()?.sortedBy { it.lastModified() }?.forEach { file ->
            if (file.isFile && file.delete()) count++
        }
        return count
    }
}
