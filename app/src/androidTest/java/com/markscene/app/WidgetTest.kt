package com.markscene.app

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.markscene.app.domain.Stamp
import com.markscene.app.widget.DiaryWidget
import com.markscene.app.widget.MarkSceneWidgetReceiver
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 홈 화면에 놓은 위젯에 사진이 나오고, 일기를 잠그면 사라지는지 확인한다. */
@RunWith(AndroidJUnit4::class)
class WidgetTest {
    private val app = ApplicationProvider.getApplicationContext<MarkSceneApplication>()

    private fun all(view: View): List<View> =
        listOf(view) + if (view is ViewGroup) (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()

    private fun ActivityScenario<MainActivity>.waitUntil(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 40_000
        var met = false
        while (!met && System.currentTimeMillis() < end) {
            Thread.sleep(300)
            onActivity { met = check() }
        }
        assertTrue(what, met)
    }

    @Test
    fun widget_shows_a_photo_until_the_diary_is_locked() {
        val file = File(app.cacheDir, "widget.jpg")
        val bitmap = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 110, 170)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val photo = runBlocking { app.repository.add(listOf(Uri.fromFile(file))).photos.single() }
        file.delete()

        val host = AppWidgetHost(app, 77)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val manager = AppWidgetManager.getInstance(app)
                val id = host.allocateAppWidgetId()
                val provider = ComponentName(app, MarkSceneWidgetReceiver::class.java)
                assertTrue("위젯을 놓을 권한이 없음", manager.bindAppWidgetIdIfAllowed(id, provider))
                host.startListening()
                lateinit var widget: View
                scenario.onActivity { activity ->
                    widget = host.createView(activity, id, manager.getAppWidgetInfo(id))
                    activity.addContentView(widget, FrameLayout.LayoutParams(900, 560))
                }
                fun hasPhoto() = all(widget).any { it is ImageView && it.drawable != null && it.contentDescription == app.getString(R.string.widget_description) }
                fun hasDate() = all(widget).any { it is TextView && it.text.toString() == Stamp.dateText(photo.day) }

                scenario.waitUntil("위젯에 사진과 날짜가 나오지 않음") { hasPhoto() && hasDate() }
                app.settings.setLock(true)
                runBlocking { DiaryWidget.refresh(app) }
                scenario.waitUntil("잠갔는데 위젯에 사진이 남아 있음") { !hasPhoto() && hasDate() }
            }
        } finally {
            app.settings.setLock(false)
            host.stopListening()
            host.deleteHost()
            runBlocking { app.repository.delete(photo) }
        }
    }
}
