package com.snapper.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** A photo's score and the reasons for it. */
@Composable
internal fun ResultScreen(entry: PhotoEntry, onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar("Your score", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AsyncImage(
                entry.uri, entry.task,
                Modifier.fillMaxWidth().height(240.dp).clip(MaterialTheme.shapes.large),
                contentScale = ContentScale.Crop
            )
            Column {
                Text("${entry.score}/100", style = MaterialTheme.typography.displayMedium)
                Text(entry.task, style = MaterialTheme.typography.titleMedium)
            }
            if (entry.parts.isEmpty()) {
                Text("This photo was scored before breakdowns were added.")
            } else {
                entry.parts.forEach { PartRow(it) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Next time", style = MaterialTheme.typography.titleSmall)
                        Text(entry.tip)
                    }
                }
                Text(
                    "Scored on the photo as taken, before your edits.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PartRow(part: ScorePart) {
    // Read out as one item: name, points, reason.
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(part.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text("${part.points} of ${part.max}", style = MaterialTheme.typography.titleSmall)
        }
        LinearProgressIndicator(progress = { part.points / part.max.toFloat() }, Modifier.fillMaxWidth())
        Text(part.reason, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
