package com.snapper.app

import android.content.Context
import android.graphics.drawable.Icon
import android.net.Uri
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider

/**
 * Home-screen Glance widget. Shows today's challenge, or — once the day's photo is finished —
 * the completed image and its score. Kept in its own file so the Glance layout/text APIs do not
 * clash with the Compose Foundation/Material imports in MainActivity.kt.
 */
class SnapperWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = context.getSharedPreferences("snapper_widget", Context.MODE_PRIVATE)
            val completed = prefs.getBoolean("completed", false) && prefs.getString("date", "") == todayKey()
            val task = prefs.getString("task", taskForToday().title) ?: taskForToday().title
            val subtitle = prefs.getString("subtitle", taskForToday().subtitle) ?: taskForToday().subtitle
            val uri = prefs.getString("uri", null)?.let { Uri.parse(it) }
            Column(
                modifier = GlanceModifier.fillMaxSize()
                    .background(ColorProvider(android.graphics.Color.WHITE)).padding(16.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    "SNAPPER",
                    style = TextStyle(fontWeight = FontWeight.Bold, color = ColorProvider(android.graphics.Color.rgb(63, 81, 181)))
                )
                Spacer(GlanceModifier.height(6.dp))
                if (completed && uri != null) {
                    Image(
                        ImageProvider(Icon.createWithContentUri(uri)),
                        contentDescription = "Today's finished photo",
                        modifier = GlanceModifier.fillMaxWidth().height(100.dp)
                    )
                    Spacer(GlanceModifier.height(6.dp))
                    Text("✓ $task", style = TextStyle(fontWeight = FontWeight.Bold))
                    Text("Score ${prefs.getInt("score", 0)}/100")
                } else {
                    Text("Today's challenge", style = TextStyle(fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.height(3.dp))
                    Text(task)
                    Text(subtitle)
                }
            }
        }
    }
}

class SnapperWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SnapperWidget()
}
