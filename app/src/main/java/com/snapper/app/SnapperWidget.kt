package com.snapper.app

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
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

/**
 * Home-screen Glance widget. Shows today's challenge, or — once the day's photo is finished —
 * the completed image and its score. Kept in its own file so the Glance layout/text APIs do not
 * clash with the Compose Foundation/Material imports in MainActivity.kt.
 */
class SnapperWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = widgetPrefs(context)
            val completed = prefs.getString("date", "") == todayKey()
            val today = taskForToday()
            val task = if (completed) prefs.getString("task", null) ?: today.title else today.title
            val uri = if (completed) prefs.getString("uri", null) else null
            // Decoded here because the launcher process cannot read our content URI.
            val photo = remember(uri) { uri?.let { loadBitmap(context, Uri.parse(it), 480) } }
            val ink = ColorProvider(day = LightColors.onSurface, night = DarkColors.onSurface)
            val plain = TextStyle(color = ink)
            val bold = TextStyle(color = ink, fontWeight = FontWeight.Bold)
            Column(
                modifier = GlanceModifier.fillMaxSize()
                    .background(ColorProvider(day = LightColors.surface, night = DarkColors.surface)).padding(16.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    "Snapper",
                    style = TextStyle(
                        fontWeight = FontWeight.Bold,
                        color = ColorProvider(day = LightColors.primary, night = DarkColors.primary)
                    )
                )
                Spacer(GlanceModifier.height(6.dp))
                if (photo != null) {
                    Image(
                        ImageProvider(photo),
                        contentDescription = "Today's finished photo",
                        modifier = GlanceModifier.fillMaxWidth().height(100.dp)
                    )
                    Spacer(GlanceModifier.height(6.dp))
                    Text("Done: $task", style = bold)
                    Text("Score ${prefs.getInt("score", 0)}/100", style = plain)
                } else {
                    Text("Today's challenge", style = bold)
                    Spacer(GlanceModifier.height(3.dp))
                    Text(task, style = plain)
                    Text(today.subtitle, style = plain)
                }
            }
        }
    }
}

class SnapperWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SnapperWidget()
}
