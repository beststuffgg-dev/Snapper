package com.snapper.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
internal fun HomeScreen(task: DailyTask, entries: List<PhotoEntry>, onNavigate: (Screen) -> Unit) {
    Scaffold(topBar = {
        TopAppBar(title = { Text("Snapper", fontWeight = FontWeight.SemiBold) }, actions = {
            IconButton(onClick = { onNavigate(Screen.FAVORITES) }) { Icon(Icons.Default.FavoriteBorder, "Favorites") }
            IconButton(onClick = { onNavigate(Screen.MAP) }) { Icon(Icons.Default.Map, "Map") }
            IconButton(onClick = { onNavigate(Screen.HISTORY) }) { Icon(Icons.Default.History, "Past photos") }
            IconButton(onClick = { onNavigate(Screen.SETTINGS) }) { Icon(Icons.Default.Settings, "Settings") }
        })
    }) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 18.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(Modifier.height(6.dp))
            Text("Today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            ChallengeCard(task, Modifier.fillMaxWidth().weight(1f)) { onNavigate(Screen.PICKER) }
            Text("Recent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (entries.isEmpty()) {
                Text(
                    "Your last two photos will appear here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp)
                ) { items(entries.take(2)) { RecentPhoto(it) } }
            }
        }
    }
}

@Composable
private fun ChallengeCard(task: DailyTask, modifier: Modifier, onStart: () -> Unit) {
    Card(
        onClick = onStart,
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(28.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Icon(Icons.Default.Today, null)
                Text("DAILY CHALLENGE", style = MaterialTheme.typography.labelMedium)
            }
            Column {
                Text(task.title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(task.subtitle, style = MaterialTheme.typography.bodyLarge)
                if (task is DailyTask.ColorHunt) {
                    TargetSwatch(task.argb, 48.dp, "Target color", Modifier.padding(top = 18.dp))
                }
            }
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Icon(Icons.Default.CameraAlt, null)
                Spacer(Modifier.width(8.dp))
                Text("Take today's photo")
            }
        }
    }
}

@Composable
private fun RecentPhoto(entry: PhotoEntry) {
    Box(Modifier.size(132.dp).clip(RoundedCornerShape(18.dp))) {
        AsyncImage(entry.uri, entry.task, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(45.dp).background(Color.Black.copy(alpha = 0.45f)))
        Text(
            "${entry.score}/100",
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            fontWeight = FontWeight.Bold
        )
    }
}
