package com.snapper.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Returns a function that asks for the notification permission if needed, then reports whether we may notify. */
@Composable
private fun rememberNotificationRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(it) }
    return {
        val needed = Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needed) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else onResult(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
}

/** Shown on Home until the player has said yes or no. */
@Composable
internal fun ReminderPrompt(settings: ReminderSettings, onChange: (ReminderSettings) -> Unit) {
    val context = LocalContext.current
    val turnOn = rememberNotificationRequest { allowed ->
        onChange(settings.turnedOn(allowed))
        // The card goes away either way, so say where to find the switch.
        if (!allowed) {
            val message = "Notifications are off. You can turn them on from your profile."
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Keep your streak going", style = MaterialTheme.typography.titleMedium)
            Text("Get one nudge a day, and a last call if your streak is about to end.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = turnOn) { Text("Remind me") }
                TextButton(onClick = { onChange(settings.turnedOn(false)) }) { Text("Not now") }
            }
        }
    }
}

/** The reminder switch and time, on the profile. */
@Composable
internal fun ReminderSection(settings: ReminderSettings, onChange: (ReminderSettings) -> Unit) {
    val context = LocalContext.current
    var allowed by rememberSaveable { mutableStateOf(true) }
    var refused by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // Checked again on return, in case it was changed in Android's settings.
    LifecycleResumeEffect(Unit) {
        allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose {}
    }
    val turnOn = rememberNotificationRequest {
        allowed = it
        refused = !it
        onChange(settings.turnedOn(it))
    }
    val timeFormat = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a")
    val on = settings.on && allowed

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch) {
                if (it) turnOn() else onChange(settings.turnedOn(false))
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Daily reminder", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(on, onCheckedChange = null)
        }
        if (on) {
            OutlinedButton(onClick = { picking = true }) { Text("Remind me at ${settings.time.format(timeFormat)}") }
            settings.timeOf(Nudge.LAST_CALL)?.let {
                Text("If your streak is at risk, there's also a last call at ${it.format(timeFormat)}.")
            }
        }
        // Android 13+ reports "not allowed" before anyone has been asked, so only say so once it matters.
        if (!allowed && (settings.on || refused)) {
            Text("Notifications are turned off for Snapper.", color = MaterialTheme.colorScheme.error)
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }) { Text("Open notification settings") }
        }
    }

    if (picking) {
        val state = rememberTimePickerState(settings.time.hour, settings.time.minute, DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Reminder time") },
            // Typed rather than a clock dial, which does not fit a phone held sideways.
            text = { TimeInput(state) },
            confirmButton = {
                TextButton(onClick = {
                    picking = false
                    onChange(settings.copy(time = LocalTime.of(state.hour, state.minute)))
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } }
        )
    }
}
