package com.markscene.app.widget

import android.content.Context
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import kotlinx.coroutines.CancellationException

/**
 * 홈 화면 위젯에 보여 줄 기록 개수를 앱에서 위젯으로 넘긴다.
 *
 * 위젯은 앱의 DB 를 직접 읽지 않는다. 앱이 기록 개수가 바뀔 때마다 [publish] 로 알려 주고,
 * 위젯은 그 값을 그린다. 새로 올린 위젯은 위젯별 상태가 비어 있으므로 [read] 값을 대신 쓴다.
 */
object WidgetRecordCount {
    private const val PREFS_NAME = "markscene_widget"
    private const val KEY_RECORD_COUNT = "record_count"

    /** 위젯별 상태에 넣는 기록 개수 키. */
    val STATE_KEY = intPreferencesKey(KEY_RECORD_COUNT)

    /** 앱이 마지막으로 알려 준 기록 개수. 아직 알려 준 적이 없으면 null. */
    fun read(context: Context): Int? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_RECORD_COUNT)) prefs.getInt(KEY_RECORD_COUNT, 0) else null
    }

    /** 기록 개수를 저장하고, 홈 화면에 올라가 있는 위젯을 모두 다시 그린다. */
    suspend fun publish(context: Context, count: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_RECORD_COUNT, count)
            .apply()
        try {
            val widget = MarkSceneWidget()
            GlanceAppWidgetManager(context).getGlanceIds(MarkSceneWidget::class.java).forEach { glanceId ->
                updateAppWidgetState(context, glanceId) { state -> state[STATE_KEY] = count }
                widget.update(context, glanceId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 위젯을 다시 그리지 못해도 앱 동작에는 영향이 없다. 다음에 개수가 바뀔 때 다시 시도한다.
        }
    }
}
