package com.markscene.app.ui

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.ImageLoader
import com.github.takahirom.roborazzi.captureRoboImage
import com.markscene.app.data.SettingsState
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.Diary
import com.markscene.app.domain.PageColour
import com.markscene.app.domain.Photo
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 화면을 그림으로 찍어 `build/screens` 에 둔다. 사람이 보고 판단한다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    @Before
    fun loadPicturesAtOnce() {
        Coil.setImageLoader(
            ImageLoader.Builder(ApplicationProvider.getApplicationContext<Application>())
                .dispatcher(Dispatchers.Unconfined).crossfade(false).build()
        )
    }

    private fun shoot(name: String) = rule.onRoot().captureRoboImage("build/screens/$name.png")

    private fun show(page: DayPage, bar: Tab? = null, content: @Composable () -> Unit) = rule.setContent {
        val dark = androidx.compose.foundation.isSystemInDarkTheme()
        CompositionLocalProvider(
            LocalSheet provides Sheet.of(page.cover?.colour ?: PageColour.NEUTRAL, dark),
            LocalPhotoFile provides { Samples.file(it) }
        ) {
            SheetTheme {
                Box(Modifier.fillMaxSize()) {
                    content()
                    if (bar != null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
                        BottomBar(bar, false, {}, AddPhotos({}, {}))
                    }
                }
            }
        }
    }

    private fun day(page: DayPage) = show(page, Tab.Diary) {
        DayView(page, Diary.sameDayBefore(Samples.pages, page.day), Samples.actions, rememberLazyListState())
    }

    @Test fun day_top() { day(Samples.trip); shoot("day-1") }

    @Test fun day_below() {
        day(Samples.trip)
        rule.onRoot().performTouchInput { swipeUp(durationMillis = 400) }
        shoot("day-2")
        rule.onRoot().performTouchInput { swipeUp(durationMillis = 400) }
        shoot("day-3")
    }

    @Test @Config(qualifiers = "+night") fun day_dark() { day(Samples.trip); shoot("day-dark") }
    @Test fun day_green() { day(Samples.home); shoot("day-green") }
    @Test fun day_empty() { day(DayPage(Samples.today.plusDays(1))); shoot("day-empty") }
    @Test @Config(qualifiers = TABLET) fun day_tablet() { day(Samples.trip); shoot("day-tablet") }
    @Test @Config(fontScale = 1.6f) fun day_large_text() { day(Samples.trip); shoot("day-large-text") }

    @Test fun months() {
        show(Samples.trip, Tab.Months) {
            MonthsView(Samples.pages, Samples.today, rememberLazyListState(monthsOf(Samples.pages, Samples.today).lastIndex), {}, {})
        }
        shoot("months")
    }

    @Test fun search_words() {
        show(Samples.trip, Tab.Search) { SearchView(Samples.pages, "", {}, {}, {}) }
        shoot("search-1")
    }

    @Test fun search_results() {
        show(Samples.trip, Tab.Search) { SearchView(Samples.pages, "겨울", {}, {}, {}) }
        rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("겨울 바다", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        shoot("search-2")
    }

    @Test fun tapping_a_word_while_typing_fills_the_box() {
        var query by mutableStateOf("")
        show(Samples.trip) { SearchView(Samples.pages, query, { query = it }, {}, {}) }
        rule.onNodeWithTag("search").performClick()
        rule.onNodeWithText("고양이").performClick()
        rule.onNodeWithTag("search").assertTextContains("고양이")
    }

    @Test fun viewer() {
        show(Samples.trip) { PhotoViewer(Samples.trip, Samples.trip.photos[1], Samples.photoActions, {}) }
        shoot("viewer")
    }

    @Test fun settings() {
        show(Samples.trip) { SettingsPage(SettingsState(true, false, null), false, {}, {}, {}, {}, {}, {}) }
        shoot("settings")
    }

    @Test fun writing_a_note_saves_every_letter() {
        var saved = ""
        val actions = DayActions({}, {}, { _, text -> saved = text }, {}, {})
        show(Samples.home) { DayView(Samples.home.copy(note = ""), emptyList(), actions, rememberLazyListState()) }
        rule.onRoot().performTouchInput { swipeUp(durationMillis = 400) }
        rule.onNodeWithTag("note").performTextInput("분갈이를 했다")
        assertEquals("분갈이를 했다", saved)
    }

    @Test fun empty_day_asks_for_photos() {
        var asked = false
        val actions = DayActions({}, { asked = true }, { _, _ -> }, {}, {})
        show(DayPage(LocalDate.now())) { DayView(DayPage(LocalDate.now()), emptyList(), actions, rememberLazyListState()) }
        rule.onNodeWithText("오늘 사진 넣기").assertIsDisplayed()
        rule.onNodeWithTag("empty-day").performClick()
        assertEquals(true, asked)
    }
}

private const val PHONE = "ko-w411dp-h820dp-xxhdpi"
private const val TABLET = "ko-w1280dp-h800dp-land-xhdpi"

/** 화면 시험용 일기. 사진은 이 시험을 위해 만든 그림이다. */
object Samples {
    val today: LocalDate = LocalDate.of(2026, 12, 28)
    private val colours = mutableMapOf<String, Pair<Float, Int>>()

    fun file(photo: Photo) = File("src/test/photos/${photo.file}").takeIf { it.isFile }

    private fun photo(name: String, day: LocalDate, hour: Int, caption: String = "", place: String = "", vararg tags: String): Photo {
        val (aspect, colour) = colours.getOrPut(name) {
            val image = BitmapFactory.decodeFile("src/test/photos/$name.jpg")
            val pixels = IntArray(32 * 32) { image.getPixel((it % 32) * image.width / 32, (it / 32) * image.height / 32) }
            image.width.toFloat() / image.height to PageColour.pick(pixels)
        }
        return Photo(
            "$name-$day", "$name.jpg", day, day.atTime(LocalTime.of(hour, 0)).toInstant(ZoneOffset.UTC).toEpochMilli(),
            caption, place, aspect = aspect, colour = colour, tags = tags.toList()
        )
    }

    val trip = DayPage(
        today,
        listOf(
            photo("p01", today, 8, "겨울 바다는 사람이 없어서 좋다.", "강릉 안목해변", "바다", "겨울"),
            photo("p02", today, 12, "장칼국수. 국물까지 다 먹었다.", "강릉", "음식", "겨울"),
            photo("p03", today, 14, "", "", "자전거"),
            photo("p04", today, 16, "돌아오는 기차. 해가 다섯 시에 졌다.", "", "기차"),
            photo("p10", today, 17, "", "", "빵"),
            photo("p11", today, 19, "서울은 비.", "", "비", "거리"),
            photo("p07", today, 20, "", "", "도시")
        ),
        "첫차를 타고 강릉에 갔다. 안목해변에 내리니 바람이 세서 십 분도 못 서 있었다. 그래도 바다를 봤으니 됐다."
    )
    val home = DayPage(
        today.minusDays(3),
        listOf(
            photo("p08", today.minusDays(3), 10, "몬스테라 분갈이", "", "식물", "화분"),
            photo("p09", today.minusDays(3), 13, "도와주지는 않고 옆에서 잤다.", "", "고양이"),
            photo("p12", today.minusDays(3), 21, "", "", "책상")
        ),
        "화분이 작아 보여서 큰 것으로 옮겼다."
    )
    val pages: List<DayPage> = (
        listOf(
            DayPage(today.minusYears(1), listOf(photo("p06", today.minusYears(1), 9, "첫눈. 까치밥이 그대로 있다.", "", "눈", "나무", "겨울"))),
            DayPage(today.minusDays(26), listOf(photo("p05", today.minusDays(26), 9, "귤 한 상자", "", "과일", "겨울"))),
            DayPage(today.minusDays(22), listOf(photo("p10", today.minusDays(22), 9, "", "", "빵"))),
            DayPage(today.minusDays(19), listOf(photo("p03", today.minusDays(19), 9, "", "", "자전거"))),
            DayPage(today.minusDays(15), note = "하루 종일 누워 있었다. 겨울 감기."),
            DayPage(today.minusDays(13), listOf(photo("p11", today.minusDays(13), 9, "", "", "거리"))),
            DayPage(today.minusDays(12), listOf(photo("p12", today.minusDays(12), 9, "", "", "책상"))),
            DayPage(today.minusDays(8), listOf(photo("p06", today.minusDays(8), 9, "", "", "눈"))),
            DayPage(today.minusDays(6), listOf(photo("p07", today.minusDays(6), 9, "", "", "도시"))),
            DayPage(today.minusDays(4), listOf(photo("p09", today.minusDays(4), 9, "", "", "고양이")))
        ) + home + trip
        ).sortedBy { it.day }

    val actions = DayActions({}, {}, { _, _ -> }, {}, {})
    val photoActions = PhotoActions({}, { _, _ -> }, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, {}, {}, { null })
}
