package com.markscene.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.markscene.app.MainActivity
import com.markscene.app.R

/**
 * MarkScene Home Widget
 * Shows quick capture button and the record count
 */
class MarkSceneWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // 새로 올린 위젯은 위젯별 상태가 비어 있으므로 앱이 마지막으로 알려 준 개수를 대신 쓴다.
        val lastKnownCount = WidgetRecordCount.read(context)

        provideContent {
            val recordCount = currentState(WidgetRecordCount.STATE_KEY) ?: lastKnownCount
            GlanceTheme {
                WidgetContent(
                    // 앱을 한 번도 열지 않아 개수를 모르면 틀린 숫자 대신 아무것도 적지 않는다.
                    recordCountText = recordCount?.let { context.getString(R.string.widget_record_count, it) },
                    quickCaptureIntent = Intent(context, MainActivity::class.java)
                        .setAction(MainActivity.ACTION_QUICK_CAPTURE)
                )
            }
        }
    }

    @Composable
    private fun WidgetContent(
        recordCountText: String?,
        quickCaptureIntent: Intent
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(24.dp)
                .padding(16.dp)
        ) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                horizontalAlignment = Alignment.Horizontal.CenterHorizontally
            ) {
                // Header with count
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        provider = ImageProvider(R.mipmap.ic_launcher),
                        contentDescription = null,
                        modifier = GlanceModifier.size(32.dp)
                    )
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = "MarkScene",
                        style = TextStyle(
                            color = GlanceTheme.colors.primary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.height(8.dp))

                Text(
                    text = recordCountText.orEmpty(),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface
                    )
                )

                Spacer(modifier = GlanceModifier.height(12.dp))

                // Quick capture button
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(GlanceTheme.colors.primary)
                        .cornerRadius(12.dp)
                        .clickable(
                            // 앱 첫 화면이 아니라 촬영 화면을 바로 연다.
                            actionStartActivity(quickCaptureIntent)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+ 기록하기",
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

/**
 * Widget Receiver
 */
class MarkSceneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MarkSceneWidget()
}