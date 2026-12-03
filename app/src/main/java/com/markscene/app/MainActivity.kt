package com.markscene.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.markscene.app.data.settings.UserPreferences
import com.markscene.app.ui.MarkSceneApp
import com.markscene.app.ui.theme.MarkSceneTheme
import com.markscene.app.ui.util.SharedContent
import com.markscene.app.ui.util.SharedContentParser
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {
    // Track if app went to background for auto-lock
    private var appBackgrounded = false

    // 공유받은 내용을 한 번만 처리하기 위한 표시. 화면 회전 등으로 Activity 가 다시 만들어져도
    // 같은 공유 인텐트로 기록 생성 화면을 다시 열지 않도록 저장 상태에 남긴다.
    private var sharedContentHandled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sharedContentHandled = savedInstanceState?.getBoolean(KEY_SHARED_CONTENT_HANDLED) ?: false
        val sharedContent = if (sharedContentHandled || isLaunchedFromHistory(intent)) null else readSharedContent(intent)
        when (sharedContent) {
            is SharedContent.Empty -> {
                // 사진도 텍스트도 없으면 기록을 만들 수 없으므로 알리고 공유한 앱으로 돌아간다.
                Toast.makeText(this, R.string.share_receive_empty, Toast.LENGTH_LONG).show()
                finish()
                return
            }
            is SharedContent.Unsupported -> {
                Toast.makeText(this, R.string.share_receive_unsupported, Toast.LENGTH_LONG).show()
                finish()
                return
            }
            is SharedContent.Record -> if (sharedContent.memoTruncated) {
                Toast.makeText(
                    this,
                    getString(R.string.share_receive_text_truncated, SharedContentParser.MAX_MEMO_LENGTH),
                    Toast.LENGTH_LONG
                ).show()
            }
            null -> Unit
        }
        val sharedRecord = sharedContent as? SharedContent.Record
        val userPrefs = UserPreferences(this)

        setContent {
            val useTrueBlack = remember { userPrefs.useTrueBlackDarkMode() }
            val useDynamicColors = remember { userPrefs.useDynamicColors() }

            MarkSceneTheme(
                darkTheme = isSystemInDarkTheme(),
                useTrueBlack = useTrueBlack,
                useDynamicColors = useDynamicColors
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MarkSceneApp(
                        sharedContent = sharedRecord,
                        onSharedContentHandled = { sharedContentHandled = true },
                        appBackgrounded = appBackgrounded
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SHARED_CONTENT_HANDLED, sharedContentHandled)
    }

    override fun onStop() {
        super.onStop()
        appBackgrounded = true
    }

    override fun onResume() {
        super.onResume()
        // Reset the flag - MarkSceneApp will handle the lock check
    }

    private fun isLaunchedFromHistory(intent: Intent): Boolean =
        (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0

    private fun readSharedContent(intent: Intent): SharedContent? {
        if (intent.action != Intent.ACTION_SEND) return null
        // 다른 형식의 Parcelable 이 들어와도 강제 캐스팅으로 죽지 않도록 안전하게 꺼낸다.
        @Suppress("DEPRECATION")
        val stream = intent.getParcelableExtra<Parcelable>(Intent.EXTRA_STREAM) as? Uri
        return SharedContentParser.parse(
            action = intent.action,
            mimeType = intent.type,
            streamUri = stream?.toString(),
            text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT),
            subject = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)
        )
    }

    private companion object {
        const val KEY_SHARED_CONTENT_HANDLED = "shared_content_handled"
    }
}
