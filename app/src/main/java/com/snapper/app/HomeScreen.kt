package com.snapper.app

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
internal fun HomeScreen(
    task: DailyTask,
    entries: List<PhotoEntry>,
    onOpen: (Uri) -> Unit = {},
    header: @Composable () -> Unit = {},
    /** Sits under the challenge, so an offer never pushes the challenge off screen. */
    notice: @Composable () -> Unit = {},
    onNavigate: (Screen) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Snapper", fontFamily = WordmarkFont, color = MaterialTheme.colorScheme.primary) }, actions = {
                IconButton(onClick = { onNavigate(Screen.FAVORITES) }) { Icon(Icons.Default.FavoriteBorder, "Favorites") }
                IconButton(onClick = { onNavigate(Screen.MAP) }) { Icon(Icons.Default.Map, "Map") }
                IconButton(onClick = { onNavigate(Screen.HISTORY) }) { Icon(Icons.Default.History, "Your photos") }
            })
        },
        // Pinned, so the day's main action stays reachable in landscape and at large text sizes.
        bottomBar = {
            CameraButton(
                "Take today's photo", { onNavigate(Screen.PICKER) },
                Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    ) { padding ->
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            // At least half of the space, so the challenge still leads on tall screens; more if the text needs it.
            val cardHeight = maxHeight * 0.5f
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                header()
                ChallengeCard(task, cardHeight)
                notice()
                Text("Recent", style = MaterialTheme.typography.titleMedium)
                if (entries.isEmpty()) {
                    Text("Your last two photos will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(entries.take(2)) { RecentPhoto(it) { onOpen(it.uri) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChallengeCard(task: DailyTask, minHeight: Dp) {
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = minHeight).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            Text("Today's challenge", style = MaterialTheme.typography.labelLarge)
            Text(task.title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(task.subtitle, style = MaterialTheme.typography.bodyLarge)
            if (task is DailyTask.ColorHunt) {
                TargetSwatch(task.argb, 64.dp, "Target color", Modifier.padding(top = 16.dp))
            }
        }
    }
}

@Composable
private fun RecentPhoto(entry: PhotoEntry, onClick: () -> Unit) {
    Box(Modifier.size(132.dp).clip(MaterialTheme.shapes.large).clickable(onClickLabel = "See score", onClick = onClick)) {
        AsyncImage(entry.uri, entry.task, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        // The scrim belongs to the text, so it grows with it; 60% keeps white readable on a white photo.
        Text(
            "${entry.score}/100",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.6f)).padding(8.dp)
        )
    }
}
