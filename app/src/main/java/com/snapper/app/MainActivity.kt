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
        scheduleReminders(this) // alarms don't survive a force stop or a restore to a new phone
        setContent { SnapperApp() }
    }
}

internal enum class Screen {
    HOME, PICKER, CAMERA, EDITOR, RESULT, HISTORY, FAVORITES, MAP, PROFILE;

    /** Where Back goes. */
    val parent: Screen get() = if (this == CAMERA || this == EDITOR) PICKER else HOME
}

@Composable
private fun SnapperApp() {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var selectedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var entries by remember { mutableStateOf(loadHistory(context)) }
    // Re-read the date on resume so the challenge rolls over if the app stayed open past midnight.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    val task = remember(today) { taskForToday(today.toEpochDay()) }
    val player = remember { PlayerState(context) }
    val progress = progressOf(player.profile.days, today)

    // The score page is reached from several places, so it remembers which one to go back to. It has
    // its own photo: changing selectedUri would reload the editor while it is still fading out.
    var scoreUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var scoreOpenedFrom by rememberSaveable { mutableStateOf(Screen.HOME) }
    // Set only for the score of a photo just taken, so it can show what that earned.
    var xpBefore by rememberSaveable { mutableStateOf<Int?>(null) }
    fun showScore(uri: Uri, earnedFrom: Int? = null) {
        xpBefore = earnedFrom
        scoreUri = uri
        scoreOpenedFrom = if (screen == Screen.EDITOR) Screen.HOME else screen
        screen = Screen.RESULT
    }
    val back = { screen = if (screen == Screen.RESULT) scoreOpenedFrom else screen.parent }
    val edit = { uri: Uri ->
        selectedUri = uri
        screen = Screen.EDITOR
    }
    val toggleFavorite = { uri: Uri ->
        entries = entries.map { if (it.uri == uri) it.copy(favorite = !it.favorite) else it }
        saveHistory(context, entries)
    }

    BackHandler(enabled = screen != Screen.HOME, onBack = back)

    SnapperMaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            AnimatedContent(screen, label = "screen") { current ->
                when (current) {
                    Screen.HOME -> HomeScreen(
                        task, entries, onOpen = ::showScore, onNavigate = { screen = it },
                        header = { ProgressCard(progress) { screen = Screen.PROFILE } },
                        notice = {
                            // Asked once there is a streak to protect, not on first launch.
                            if (!player.reminder.asked && entries.isNotEmpty()) {
                                ReminderPrompt(player.reminder, player::change)
                            }
                        }
                    )
                    Screen.PICKER -> PickerScreen(task, back, onPicked = edit, onOpenCamera = { screen = Screen.CAMERA })
                    Screen.CAMERA -> CameraScreen(back, onCaptured = edit)
                    Screen.EDITOR -> selectedUri?.let { source ->
                        EditorScreen(source, task, back) { finalUri, score ->
                            val location = photoLocation(context, source) ?: currentLocation(context)
                            val entry = PhotoEntry(
                                finalUri, task.title, score.total, todayKey(), location?.first, location?.second,
                                parts = score.parts, tip = score.tip
                            )
                            entries = listOf(entry) + entries
                            saveHistory(context, entries)
                            saveWidgetState(context, task, finalUri, score.total)
                            runCatching { SnapperWidget().updateAll(context) }
                            showScore(finalUri, player.record(LocalDate.now(), score.total))
                        }
                    }
                    Screen.RESULT -> entries.firstOrNull { it.uri == scoreUri }?.let { entry ->
                        ResultScreen(entry, back) { xpBefore?.let { RewardCard(it, progress) } }
                    }
                    Screen.HISTORY -> HistoryScreen(entries, back, toggleFavorite, ::showScore)
                    Screen.FAVORITES ->
                        FavoritesScreen(entries.filter { it.favorite }, back, toggleFavorite, ::showScore)
                    Screen.MAP -> MapScreen(entries, back)
                    Screen.PROFILE -> ProfileScreen(
                        player.profile, progress, player.reminder,
                        onRename = { player.change(player.profile.copy(name = it)) },
                        onReminder = player::change, onBack = back
                    )
                }
            }
        }
    }
}
