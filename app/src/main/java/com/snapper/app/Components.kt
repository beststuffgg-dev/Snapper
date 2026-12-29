package com.snapper.app

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable
internal fun BackTopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) =
    TopAppBar(
        title = { Text(title) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        actions = { actions() }
    )

/** The full-width "go take a photo" action. */
@Composable
internal fun CameraButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Button(onClick, modifier.fillMaxWidth()) {
        Icon(Icons.Default.CameraAlt, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text)
    }

@Composable
internal fun TargetSwatch(argb: Int, size: Dp, label: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // The neutral ring keeps a tinted card behind it from shifting how the target color looks.
        Box(
            Modifier.size(size).clip(CircleShape).background(Color(argb))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .border(4.dp, MaterialTheme.colorScheme.surface, CircleShape)
        )
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

internal class PermissionState(val granted: Boolean, val denied: Boolean, val request: () -> Unit)

/** Requests [permission] on first show and re-checks it on resume (e.g. after visiting Settings). */
@Composable
internal fun rememberPermission(permission: String): PermissionState {
    val context = LocalContext.current
    fun check() = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(check()) }
    var denied by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    LifecycleResumeEffect(permission) {
        granted = check()
        if (!granted && !asked) {
            asked = true
            launcher.launch(permission)
        }
        onPauseOrDispose {}
    }
    return PermissionState(granted, denied) { launcher.launch(permission) }
}

@Composable
internal fun PermissionPrompt(
    message: String,
    button: String,
    state: PermissionState,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val context = LocalContext.current
    Column(
        modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(message, color = color, textAlign = TextAlign.Center)
        Button(onClick = state.request) { Text(button) }
        // Android stops showing the dialog after repeated denials, so offer the settings page.
        if (state.denied) {
            TextButton(onClick = {
                val uri = Uri.fromParts("package", context.packageName, null)
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            }) { Text("Open app settings") }
        }
    }
}
