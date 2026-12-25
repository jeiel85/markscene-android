package com.markscene.app.ui.security

/**
 * 자동 잠금(백그라운드로 가면 잠그기)을 언제 걸지 정한다.
 *
 * 화면이 가려질 때마다 잠그면, 앱이 직접 띄운 사진·파일 선택기에서 돌아올 때마다 인증을 다시
 * 요구하게 된다. 그래서 앱이 선택기를 띄운 동안에는 잠금을 미루되, 선택기를 띄워 둔 채 오래
 * 자리를 비운 경우([pickerGraceMs] 초과)에는 돌아올 때 잠근다.
 */
internal class AutoLockPolicy(private val pickerGraceMs: Long = DEFAULT_PICKER_GRACE_MS) {

    private var pickerActive = false
    private var stoppedWithPickerAtMs: Long? = null

    /** 앱이 사진·파일 선택기를 띄우기 직전에 부른다. */
    fun onPickerLaunched() {
        pickerActive = true
    }

    /**
     * 화면이 보이지 않게 됐을 때(Activity onStop).
     * @return 지금 잠가야 하면 true
     */
    fun onStop(autoLockEnabled: Boolean, isChangingConfigurations: Boolean, nowMs: Long): Boolean {
        // 화면 회전처럼 Activity 가 다시 만들어지는 경우는 백그라운드 전환이 아니다.
        if (!autoLockEnabled || isChangingConfigurations) return false
        if (pickerActive) {
            stoppedWithPickerAtMs = nowMs
            return false
        }
        return true
    }

    /**
     * 화면이 다시 보이게 됐을 때(Activity onStart).
     * @return 선택기를 띄워 둔 채 오래 비웠다가 돌아와 지금 잠가야 하면 true
     */
    fun onStart(autoLockEnabled: Boolean, nowMs: Long): Boolean {
        val stoppedAt = stoppedWithPickerAtMs ?: return false
        stoppedWithPickerAtMs = null
        return autoLockEnabled && nowMs - stoppedAt > pickerGraceMs
    }

    /** 앱 화면으로 완전히 돌아왔을 때(Activity onResume). 선택기 결과는 이 전에 전달된다. */
    fun onResume() {
        pickerActive = false
        stoppedWithPickerAtMs = null
    }

    companion object {
        const val DEFAULT_PICKER_GRACE_MS = 5 * 60 * 1000L
    }
}
