package com.markscene.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.markscene.app.data.SettingsState
import com.markscene.app.ui.DateStamp
import com.markscene.app.ui.DiaryApp
import com.markscene.app.ui.DiaryTheme
import com.markscene.app.ui.DiaryViewModel
import com.markscene.app.ui.Host
import com.markscene.app.ui.Type
import com.markscene.app.ui.security.AutoLockPolicy
import com.markscene.app.ui.security.BiometricAuthenticator
import java.time.LocalDate
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity(), Host {
    private val model: DiaryViewModel by viewModels()
    private val autoLock = AutoLockPolicy()
    private val authenticator by lazy { BiometricAuthenticator(this) }
    private var intentHandled = false
    /** 잠긴 뒤 저절로 한 번 물었는지. 취소했으면 단추를 누를 때만 다시 묻는다. */
    private var asked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 시스템이 까는 흰 띠 대신 지면 색을 쓴다(DiaryApp).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        intentHandled = savedInstanceState?.getBoolean(HANDLED) ?: false
        lifecycleScope.launch { model.settings.state.collect(::protectScreen) }
        setContent {
            val settings by model.settings.state.collectAsStateWithLifecycle()
            val unlocked by model.unlocked.collectAsStateWithLifecycle()
            DiaryTheme {
                if (settings.lock && !unlocked) {
                    Locked(::askToUnlock)
                } else {
                    DiaryApp(model, this)
                    LaunchedEffect(Unit) { takeIntent(intent) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intentHandled = false
        if (!model.settings.state.value.lock || model.unlocked.value) takeIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(HANDLED, intentHandled)
    }

    /** 다른 앱이 공유한 사진·글, 위젯이 연 날짜를 한 번만 받는다. */
    private fun takeIntent(intent: Intent) {
        if (intentHandled || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intentHandled = true
        val day = intent.getLongExtra(EXTRA_DAY, Long.MIN_VALUE)
        if (day != Long.MIN_VALUE) {
            model.open(LocalDate.ofEpochDay(day))
            return
        }
        val uris = when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        // file:// 를 받으면 다른 앱이 이 앱의 안쪽 파일을 읽게 만들 수 있다.
        val photos = uris.filter { it.scheme == "content" }.take(MAX_SHARED)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty().take(MAX_TEXT)
        when {
            photos.isNotEmpty() -> model.add(photos)
            text.isNotEmpty() -> model.addSharedText(text)
            else -> model.tell(R.string.share_nothing)
        }
    }

    override fun onStart() {
        super.onStart()
        model.refreshToday()
        if (autoLock.onStart(model.settings.state.value.lock, SystemClock.elapsedRealtime())) model.relock()
    }

    override fun onResume() {
        super.onResume()
        autoLock.onResume()
        if (model.settings.state.value.lock && !model.unlocked.value && !asked) askToUnlock()
    }

    override fun onStop() {
        super.onStop()
        val locks = autoLock.onStop(
            model.settings.state.value.lock, isChangingConfigurations, SystemClock.elapsedRealtime()
        )
        if (locks) {
            if (model.unlocked.value) asked = false
            model.relock()
        }
    }

    private fun askToUnlock() {
        asked = true
        // 화면 잠금을 없앤 기기에서는 확인할 방법이 없다. 일기를 영영 못 여는 것보다 여는 쪽을 택한다.
        if (!authenticator.isBiometricAvailable()) model.unlock()
        else authenticator.authenticate(onSuccess = model::unlock, onError = {})
    }

    override fun checkLock(onReady: () -> Unit) {
        if (!authenticator.isBiometricAvailable()) model.tell(R.string.lock_unavailable)
        else authenticator.authenticate(onSuccess = { model.unlock(); onReady() }, onError = {})
    }

    override fun leavingForPicker() = autoLock.onPickerLaunched()

    override fun lightIcons(status: Boolean, navigation: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = !status
            isAppearanceLightNavigationBars = !navigation
        }
    }

    /** 잠가 둔 일기가 최근 앱 화면에 비치지 않게 한다. */
    private fun protectScreen(settings: SettingsState) {
        val canHideRecents = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        if (canHideRecents) setRecentsScreenshotEnabled(!settings.lock && !settings.hideScreen)
        if (settings.hideScreen || (settings.lock && !canHideRecents)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    companion object {
        const val EXTRA_DAY = "com.markscene.app.extra.DAY"
        private const val HANDLED = "intent_handled"
        private const val MAX_SHARED = 30
        private const val MAX_TEXT = 5_000
    }
}

@Composable
private fun Locked(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xFF14171A)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
            DateStamp(LocalDate.now(), 30.dp)
            TextButton(onUnlock) { Text(stringResource(R.string.unlock), style = Type.label, color = Color(0xFFE9ECEE)) }
        }
    }
}
