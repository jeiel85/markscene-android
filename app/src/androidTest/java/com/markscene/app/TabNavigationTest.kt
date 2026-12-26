package com.markscene.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.markscene.app.data.settings.UserPreferences
import com.markscene.app.ui.util.SocialShareHelper
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 하단 '오늘' 탭이 어떤 화면에서든 홈으로 돌아가는지 확인한다.
 * Compose 테스트 규칙은 앱의 코루틴 디스패처를 바꿔 Room 조회가 메인 스레드로 넘어오므로, 화면만 조작하는 UiAutomator 를 쓴다.
 */
@RunWith(AndroidJUnit4::class)
class TabNavigationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val homeTitle = By.text(context.getString(R.string.today_title))

    @Before
    fun skipOnboarding() {
        UserPreferences(context).setOnboardingCompleted(true)
    }

    @Test
    fun todayTab_returnsHome_afterOpeningSearchFromHomeHeader() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(homeTitle)
            // 홈 위쪽의 검색 아이콘(하단 탭이 아니라 화면에서 가장 위에 있는 것)
            val searchIcon = By.desc(context.getString(R.string.search))
            waitFor(searchIcon)
            device.findObjects(searchIcon).minBy { it.visibleBounds.top }.click()
            assertTrue("검색 화면으로 넘어가지 않음", device.wait(Until.gone(homeTitle), TIMEOUT_MS))

            todayTab().click()
            waitFor(homeTitle)
        }
    }

    @Test
    fun todayTab_returnsHome_afterSavingSharedPhoto() {
        ActivityScenario.launch<MainActivity>(sharePhotoIntent()).use {
            val createTitle = By.text(context.getString(R.string.create_title))
            waitFor(createTitle)
            // 사진 분석이 끝나야 저장 버튼이 켜진다.
            waitFor(By.clickable(true).enabled(true).hasDescendant(By.text(context.getString(R.string.save)))).click()
            assertTrue("저장되지 않음", device.wait(Until.gone(createTitle), TIMEOUT_MS))

            todayTab().click()
            waitFor(homeTitle)
        }
    }

    /** 검색 화면의 '오늘' 필터 칩과 섞이지 않게, 화면 맨 아래에 있는 것을 고른다. */
    private fun todayTab(): UiObject2 {
        val today = By.text(context.getString(R.string.nav_today))
        waitFor(today)
        return device.findObjects(today).maxBy { it.visibleBounds.bottom }
    }

    private fun waitFor(selector: BySelector): UiObject2 {
        val found = device.wait(Until.findObject(selector), TIMEOUT_MS)
        assertNotNull("화면에서 찾지 못함: $selector", found)
        return found
    }

    private fun sharePhotoIntent(): Intent {
        val dir = File(context.cacheDir, SocialShareHelper.SHARE_DIR).apply { mkdirs() }
        val photo = File(dir, "tab-navigation-test.png")
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(
                Intent.EXTRA_STREAM,
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photo)
            )
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
