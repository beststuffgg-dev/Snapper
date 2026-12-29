package com.snapper.app

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Stored yyyy-MM-dd shown in the device's locale. */
private fun displayDate(key: String): String =
    runCatching { LocalDate.parse(key).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }
        .getOrDefault(key)

@Composable
internal fun HistoryScreen(
    entries: List<PhotoEntry>, onBack: () -> Unit, onToggleFavorite: (Uri) -> Unit, onOpen: (Uri) -> Unit
) {
    PhotoList("Your photos", "No photos yet. Finish today's challenge and it shows up here.", entries, onBack) { entry ->
        Card(onClick = { onOpen(entry.uri) }, shape = MaterialTheme.shapes.large) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    entry.uri, entry.task,
                    Modifier.size(88.dp).clip(MaterialTheme.shapes.small),
                    contentScale = ContentScale.Crop
                )
                Column(Modifier.padding(12.dp).weight(1f)) {
                    Text(entry.task, fontWeight = FontWeight.SemiBold)
                    Text(displayDate(entry.date), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Score ${entry.score}/100", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                FavoriteButton(entry, onToggleFavorite)
            }
        }
    }
}

@Composable
internal fun FavoritesScreen(
    entries: List<PhotoEntry>, onBack: () -> Unit, onToggleFavorite: (Uri) -> Unit, onOpen: (Uri) -> Unit
) {
    PhotoList("Favorites", "No favorites yet. Tap the heart next to a photo in Your photos.", entries, onBack) { entry ->
        Card(onClick = { onOpen(entry.uri) }, shape = MaterialTheme.shapes.large) {
            Column {
                AsyncImage(entry.uri, entry.task, Modifier.fillMaxWidth().aspectRatio(1.2f), contentScale = ContentScale.Crop)
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.task, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${displayDate(entry.date)} · ${entry.score}/100",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FavoriteButton(entry, onToggleFavorite)
                }
            }
        }
    }
}

@Composable
private fun PhotoList(
    title: String,
    emptyMessage: String,
    entries: List<PhotoEntry>,
    onBack: () -> Unit,
    row: @Composable (PhotoEntry) -> Unit
) {
    Scaffold(topBar = { BackTopBar(title, onBack) }) { padding ->
        if (entries.isEmpty()) {
            Box(Modifier.padding(padding).padding(24.dp).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(emptyMessage, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp), // inside the scroll area, so rows aren't clipped early
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(entries, key = { it.uri.toString() }) { row(it) }
            }
        }
    }
}

@Composable
private fun FavoriteButton(entry: PhotoEntry, onToggle: (Uri) -> Unit) {
    // A toggle button, so screen readers announce whether it is on.
    IconToggleButton(checked = entry.favorite, onCheckedChange = { onToggle(entry.uri) }) {
        Icon(if (entry.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite")
    }
}
