package com.markscene.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.markscene.app.domain.Photo
import com.markscene.app.ui.DiaryViewModel
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 달력에서 누른 날이 펼쳐지고, 달력이 보던 달에서 열리는지 확인한다. */
@RunWith(AndroidJUnit4::class)
class CalendarTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as MarkSceneApplication
    private val model get() = ViewModelProvider(compose.activity)[DiaryViewModel::class.java]
    private val added = mutableListOf<Photo>()
    private val first = LocalDate.of(2020, 3, 3)
    private val second = LocalDate.of(2020, 3, 4)

    private fun text(id: Int) = compose.activity.getString(id)

    private fun written(day: LocalDate, pattern: Int): String =
        day.format(DateTimeFormatter.ofPattern(text(pattern), Locale.forLanguageTag(text(R.string.locale_tag))))

    private fun put(day: LocalDate): Photo = runBlocking {
        val file = File(app.cacheDir, "calendar-$day.jpg")
        file.outputStream().use { Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "%d:%02d:%02d 12:00:00".format(day.year, day.monthValue, day.dayOfMonth))
            saveAttributes()
        }
        val photo = app.repository.add(listOf(Uri.fromFile(file))).photos.single()
        file.delete()
        added += photo
        photo
    }

    private fun waitForPage(day: LocalDate, there: Boolean) =
        compose.waitUntil(10_000) { model.pages.value.orEmpty().any { it.day == day } == there }

    private fun cell(day: LocalDate) = hasContentDescription(written(day, R.string.pattern_long), substring = true)

    private fun openMonths() {
        compose.onNodeWithText(text(R.string.tab_months)).performClick()
        compose.waitForIdle()
    }

    private fun assertOpen(day: LocalDate) {
        compose.waitForIdle()
        compose.onNode(hasText(written(day, R.string.pattern_day))).assertIsDisplayed()
    }

    @After
    fun clean() = runBlocking { added.forEach { app.repository.delete(it) } }

    @Test
    fun tapped_day_opens_after_a_day_was_added_behind_the_calendar() {
        put(first)
        val gone = put(second)
        waitForPage(second, true)
        model.open(second)
        assertOpen(second)
        runBlocking { app.repository.delete(gone) }
        waitForPage(second, false)

        openMonths()
        put(second)
        waitForPage(second, true)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(cell(first))
        compose.onNode(cell(first)).performClick()
        assertOpen(first)
    }

    @Test
    fun calendar_opens_at_the_month_being_read() {
        put(first)
        waitForPage(first, true)
        model.open(first)
        assertOpen(first)
        openMonths()
        compose.onNode(cell(first)).assertIsDisplayed()

        val today = LocalDate.now()
        model.open(today)
        assertOpen(today)
        openMonths()
        compose.onNode(cell(today)).assertIsDisplayed()
    }
}
