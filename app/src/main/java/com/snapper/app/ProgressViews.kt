package com.snapper.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** The level, how far into it, and a bar that says the same. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LevelMeter(level: Level, modifier: Modifier = Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Wraps the XP onto its own line when large text leaves no room, instead of splitting "Level 2".
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Level ${level.number}", Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleSmall)
            Text("${level.xp} of ${level.cost} XP", style = MaterialTheme.typography.labelLarge)
        }
        LinearProgressIndicator(
            progress = { level.xp / level.cost.toFloat() },
            Modifier.fillMaxWidth().clearAndSetSemantics {}
        )
    }

/** Streak and level at the top of Home; opens the profile. */
@Composable
internal fun ProgressCard(progress: Progress, onClick: () -> Unit) =
    OutlinedCard(onClick, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Lit once today counts. The words say it too, so the color is not the only signal.
            Icon(
                Icons.Default.LocalFireDepartment, null,
                tint = if (progress.doneToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        progress.streak == 0 -> "Start a streak today"
                        progress.doneToday -> "${progress.streak}-day streak, done for today"
                        else -> "${progress.streak}-day streak, snap to keep it"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                LevelMeter(progress.level)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open profile")
        }
    }

/** What the photo just taken earned. */
@Composable
internal fun RewardCard(xpBefore: Int, progress: Progress) {
    val gained = progress.xp - xpBefore
    val level = progress.level
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                when {
                    level.number > levelFor(xpBefore).number -> "Level ${level.number} reached! +$gained XP"
                    gained > 0 -> "+$gained XP"
                    else -> "No new XP"
                },
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                if (gained > 0) "${progress.streak}-day streak"
                else "Only today's best photo counts. Beat it to earn more."
            )
            LevelMeter(level)
        }
    }
}
