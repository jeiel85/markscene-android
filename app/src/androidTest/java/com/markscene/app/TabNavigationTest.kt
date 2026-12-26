package com.markscene.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.markscene.app.data.settings.UserPreferences
import com.markscene.app.ui.util.SocialShareHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** 하단 '오늘' 탭이 어떤 화면에서든 홈으로 돌아가는지 확인한다. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TabNavigationTest {

    @get:Rule
    // 기본(Unconfined) 디스패처는 IO 작업 뒤의 코드를 IO 스레드에서 그대로 이어 실행한다.
    // 실제 앱처럼 메인 스레드에서 화면을 옮기도록 StandardTestDispatcher 를 쓴다.
    val compose = createEmptyComposeRule(StandardTestDispatcher())

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val homeTitle = context.getString(R.string.today_title)
    // 검색 화면의 '오늘' 필터 칩과 섞이지 않게 탭 역할로 고른다.
    private val todayTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and
        hasText(context.getString(R.string.nav_today))

    @Before
    fun skipOnboarding() {
        UserPreferences(context).setOnboardingCompleted(true)
    }

    @Test
    fun todayTab_returnsHome_afterOpeningSearchFromHomeHeader() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val headerSearch = hasContentDescription(context.getString(R.string.search)) and
                hasClickAction() and !isSelectable()
            compose.waitUntilAtLeastOneExists(headerSearch, TIMEOUT_MS)
            compose.onNode(headerSearch).performClick()
            compose.waitUntilDoesNotExist(hasText(homeTitle), TIMEOUT_MS)

            compose.onNode(todayTab).performClick()
            compose.waitUntilAtLeastOneExists(hasText(homeTitle), TIMEOUT_MS)
        }
    }

    @Test
    fun todayTab_returnsHome_afterSavingSharedPhoto() {
        ActivityScenario.launch<MainActivity>(sharePhotoIntent()).use {
            val createTitle = hasText(context.getString(R.string.create_title))
            compose.waitUntilAtLeastOneExists(createTitle, TIMEOUT_MS)
            // 사진 분석이 끝나야 저장 버튼이 켜진다.
            val saveButton = hasText(context.getString(R.string.save)) and hasClickAction() and isEnabled()
            compose.waitUntilAtLeastOneExists(saveButton, TIMEOUT_MS)
            compose.onNode(saveButton).performClick()
            compose.waitUntilAtLeastOneExists(todayTab, TIMEOUT_MS)

            compose.onNode(todayTab).performClick()
            compose.waitUntilAtLeastOneExists(hasText(homeTitle), TIMEOUT_MS)
            compose.waitUntilDoesNotExist(createTitle, TIMEOUT_MS)
        }
    }

    private fun sharePhotoIntent(): Intent {
        val dir = File(context.cacheDir, SocialShareHelper.SHARE_DIR).apply { mkdirs() }
        val photo = File(dir, "tab-navigation-test.png")
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photo)
        return Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
