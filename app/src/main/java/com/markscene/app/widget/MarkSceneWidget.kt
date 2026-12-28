package com.markscene.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.markscene.app.MainActivity
import com.markscene.app.MarkSceneApplication
import com.markscene.app.R
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.Diary
import com.markscene.app.domain.Stamp
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** 홈 화면 위젯. 지난 해 오늘의 사진을, 없으면 가장 최근 사진을 보여 준다. */
class DiaryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as MarkSceneApplication
        val today = LocalDate.now()
        val chosen = app.repository.pages(flowOf(today)).map { choose(it, today) }
        // 일기를 잠가 두었으면 홈 화면에도 사진을 내놓지 않는다.
        val firstPage = if (app.settings.state.value.lock) null else chosen.first()
        val firstPhoto = load(app, firstPage)
        // 위젯은 한번 켜지면 한동안 살아 있고, 그동안은 갱신을 불러도 이 위가 다시 돌지 않는다.
        // 잠금과 사진을 안에서 지켜보지 않으면 잠근 뒤에도 사진이 홈 화면에 남는다.
        provideContent {
            val settings by app.settings.state.collectAsState()
            val latest by chosen.collectAsState(firstPage)
            val page = latest.takeUnless { settings.lock }
            val photo by produceState(firstPhoto, page?.cover?.file) { value = load(app, page) }
            Content(context, page, photo.takeIf { page != null })
        }
    }

    private suspend fun load(app: MarkSceneApplication, page: DayPage?): Bitmap? =
        page?.cover?.let { withContext(Dispatchers.IO) { app.repository.store.load(it.file, 720) } }

    private fun choose(pages: List<DayPage>, today: LocalDate): DayPage? =
        Diary.sameDayBefore(pages, today).firstOrNull() ?: pages.lastOrNull { it.photos.isNotEmpty() }

    @Composable
    private fun Content(context: Context, page: DayPage?, photo: Bitmap?) {
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            page?.let { putExtra(MainActivity.EXTRA_DAY, it.day.toEpochDay()) }
        }
        Box(
            GlanceModifier.fillMaxSize().background(Color(0xFF14171A)).cornerRadius(16.dp)
                .clickable(actionStartActivity(open)),
            contentAlignment = Alignment.BottomEnd
        ) {
            if (photo != null) {
                Image(
                    ImageProvider(photo), context.getString(R.string.widget_description),
                    GlanceModifier.fillMaxSize(), ContentScale.Crop
                )
            }
            Text(
                Stamp.dateText(page?.day ?: LocalDate.now()),
                GlanceModifier.padding(12.dp),
                style = TextStyle(ColorProvider(Color(0xFFFF6A2B)), 16.sp, FontWeight.Bold)
            )
        }
    }

    companion object {
        suspend fun refresh(context: Context) = DiaryWidget().updateAll(context)
    }
}

/** 이름을 바꾸면 이미 홈 화면에 놓은 위젯이 사라지므로 옛 이름을 그대로 쓴다. */
class MarkSceneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiaryWidget()
}
