package com.markscene.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsState(val lock: Boolean, val hideScreen: Boolean, val lastBackupAt: Long?)

/** 설정. 옛 앱과 같은 파일을 쓰므로 화면 캡처 막기와 마지막 백업 시각은 그대로 이어진다. */
class Settings(private val context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("markscene_prefs", Context.MODE_PRIVATE)

    init {
        if (!prefs.contains(LOCK)) prefs.edit().putBoolean(LOCK, oldLock()).apply()
    }

    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private fun read() = SettingsState(
        lock = prefs.getBoolean(LOCK, false),
        hideScreen = prefs.getBoolean(HIDE, false),
        lastBackupAt = prefs.getLong(BACKUP, 0L).takeIf { it > 0 }
    )

    fun setLock(on: Boolean) = save { putBoolean(LOCK, on) }
    fun setHideScreen(on: Boolean) = save { putBoolean(HIDE, on) }
    fun setLastBackup(at: Long) = save { putLong(BACKUP, at) }

    var oldRecordsMoved: Boolean
        get() = prefs.getBoolean(MOVED, false)
        set(value) = save { putBoolean(MOVED, value) }

    private fun save(change: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(change).apply()
        _state.value = read()
    }

    /** 옛 앱은 잠금 여부를 암호화한 파일에 두었다. 잠가 둔 사람의 일기가 업데이트로 열려서는 안 된다. */
    private fun oldLock(): Boolean {
        val file = java.io.File(context.dataDir, "shared_prefs/$OLD_SECURITY.xml")
        if (!file.isFile) return false
        return runCatching {
            EncryptedSharedPreferences.create(
                OLD_SECURITY,
                MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            ).getBoolean("biometric_lock", false)
        }.getOrDefault(true) // 읽지 못하면 잠가 두었던 것으로 본다. 설정에서 끌 수 있다.
    }

    private companion object {
        const val LOCK = "diary_lock"
        const val HIDE = "screenshot_block"
        const val BACKUP = "last_backup_at"
        const val MOVED = "old_records_moved"
        const val OLD_SECURITY = "security_prefs"
    }
}
