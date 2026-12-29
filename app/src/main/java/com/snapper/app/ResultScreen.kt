package com.snapper.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** A photo's score and the reasons for it. */
@Composable
internal fun ResultScreen(entry: PhotoEntry, onBack: () -> Unit, reward: @Composable () -> Unit = {}) {
    Scaffold(topBar = { BackTopBar("Your score", onBack) }) { padding ->
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            // Side by side in wide windows, so the score isn't pushed below the photo.
            val wide = maxWidth > maxHeight
            Row {
                if (wide) Photo(entry, Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, bottom = 16.dp))
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!wide) Photo(entry, Modifier.fillMaxWidth().height(280.dp))
                    Breakdown(entry, reward)
                }
            }
        }
    }
}

/** Shown whole: this is the picture the score is about. */
@Composable
private fun Photo(entry: PhotoEntry, modifier: Modifier) =
    AsyncImage(
        entry.uri, entry.task,
        modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer),
        contentScale = ContentScale.Fit
    )

@Composable
private fun ColumnScope.Breakdown(entry: PhotoEntry, reward: @Composable () -> Unit) {
    Column {
        Text("${entry.score}/100", style = MaterialTheme.typography.displayMedium)
        Text(entry.task, style = MaterialTheme.typography.titleMedium)
    }
    reward()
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

@Composable
private fun PartRow(part: ScorePart) {
    // Read out as one item: name, points, reason.
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(part.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text("${part.points} of ${part.max}", style = MaterialTheme.typography.titleSmall)
        }
        // The numbers above already say this; announcing a percentage as well would be noise.
        LinearProgressIndicator(
            progress = { part.points / part.max.toFloat() },
            Modifier.fillMaxWidth().clearAndSetSemantics {}
        )
        Text(part.reason, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
