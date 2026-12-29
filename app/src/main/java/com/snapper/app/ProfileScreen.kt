package com.snapper.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter

private const val MAX_NAME = 24

@Composable
internal fun ProfileScreen(
    profile: Profile,
    progress: Progress,
    reminder: ReminderSettings,
    onRename: (String) -> Unit,
    onReminder: (ReminderSettings) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(topBar = { BackTopBar("Profile", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Player(profile, onRename)
            LevelMeter(progress.level)
            StatPair("${progress.streak}" to "Day streak", "${progress.bestStreak}" to "Best streak")
            StatPair("${progress.points}" to "Points", "${progress.daysPlayed}" to "Days played")
            Text(
                "Each day you earn your best photo's score as XP, plus 5 XP for every day of your streak, " +
                    "up to 50.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider()
            ReminderSection(reminder, onReminder)
            HorizontalDivider()
            Text(
                "Your profile is stored on this phone.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Player(profile: Profile, onRename: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                .clearAndSetSemantics {}, // the name field next to it says who this is
            contentAlignment = Alignment.Center
        ) {
            Text(
                profile.name.trim().take(1).uppercase().ifEmpty { "?" },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        OutlinedTextField(
            profile.name,
            { onRename(it.take(MAX_NAME)) },
            Modifier.weight(1f),
            label = { Text("Your name") },
            supportingText = { Text("Playing since ${profile.joined.format(DateTimeFormatter.ofPattern("MMMM yyyy"))}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() })
        )
    }
}

/** Two numbers side by side, in cards of one height even when only one label wraps. */
@Composable
private fun StatPair(vararg stats: Pair<String, String>) =
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        stats.forEach { (value, label) ->
            Card(Modifier.weight(1f).fillMaxHeight()) {
                // Read out as one item: the number and what it counts.
                Column(Modifier.semantics(mergeDescendants = true) {}.fillMaxWidth().padding(16.dp)) {
                    Text(value, style = MaterialTheme.typography.headlineMedium)
                    Text(label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
