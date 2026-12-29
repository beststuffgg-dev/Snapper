package com.snapper.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                42
            )
        }
        setContent { SnapperApp() }
    }
}

internal enum class Screen {
    HOME, PICKER, CAMERA, EDITOR, HISTORY, FAVORITES, MAP, SETTINGS;

    /** Where Back goes. */
    val parent: Screen get() = if (this == CAMERA || this == EDITOR) PICKER else HOME
}

@Composable
private fun SnapperApp() {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var selectedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var entries by remember { mutableStateOf(loadHistory(context)) }
    var theme by remember { mutableStateOf(loadTheme(context)) }
    // Re-read the date on resume so the challenge rolls over if the app stayed open past midnight.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    val task = remember(today) { taskForToday(today.toEpochDay()) }

    val back = { screen = screen.parent }
    val edit = { uri: Uri ->
        selectedUri = uri
        screen = Screen.EDITOR
    }
    val toggleFavorite = { uri: Uri ->
        entries = entries.map { if (it.uri == uri) it.copy(favorite = !it.favorite) else it }
        saveHistory(context, entries)
    }

    BackHandler(enabled = screen != Screen.HOME, onBack = back)

    SnapperMaterialTheme(theme) {
        Surface(Modifier.fillMaxSize()) {
            AnimatedContent(screen, label = "screen") { current ->
                when (current) {
                    Screen.HOME -> HomeScreen(task, entries, onNavigate = { screen = it })
                    Screen.PICKER -> PickerScreen(task, back, onPicked = edit, onOpenCamera = { screen = Screen.CAMERA })
                    Screen.CAMERA -> CameraScreen(back, onCaptured = edit)
                    Screen.EDITOR -> selectedUri?.let { source ->
                        EditorScreen(source, task, back) { finalUri, score ->
                            val location = photoLocation(context, source) ?: currentLocation(context)
                            val entry = PhotoEntry(finalUri, task.title, score, todayKey(), location?.first, location?.second)
                            entries = listOf(entry) + entries
                            saveHistory(context, entries)
                            saveWidgetState(context, task, finalUri, score)
                            runCatching { SnapperWidget().updateAll(context) }
                            screen = Screen.HOME
                        }
                    }
                    Screen.HISTORY -> HistoryScreen(entries, back, toggleFavorite)
                    Screen.FAVORITES -> FavoritesScreen(entries.filter { it.favorite }, back, toggleFavorite)
                    Screen.MAP -> MapScreen(entries, back)
                    Screen.SETTINGS -> SettingsScreen(theme, onTheme = { theme = it; saveTheme(context, it) }, back)
                }
            }
        }
    }
}
