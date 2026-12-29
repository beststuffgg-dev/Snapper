package com.snapper.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Edits a photo; Done scores the original, exports the edit and hands both to [onDone]. */
@Composable
internal fun EditorScreen(uri: Uri, task: DailyTask, onBack: () -> Unit, onDone: suspend (Uri, Score) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var edit by rememberSaveable(stateSaver = EditStateSaver) { mutableStateOf(EditState()) }
    var tool by rememberSaveable { mutableStateOf(EditTool.FILTERS) }
    var comparing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }
    var source by remember(uri) { mutableStateOf<EditSource?>(null) }
    var shown by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var unreadable by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(uri) {
        val loaded = withContext(Dispatchers.IO) { loadBitmap(context, uri, 1280)?.let(::EditSource) }
        if (loaded == null) {
            unreadable = true
            return@LaunchedEffect
        }
        source = loaded
        // Draws the newest edit only; ones made while drawing are skipped.
        snapshotFlow { if (comparing) edit.unfiltered() else edit }.conflate().collect {
            shown = withContext(Dispatchers.Default) { renderEdit(loaded.bitmap, it, loaded.soft) }
        }
    }

    // Leaving mid-save would orphan the exported file, and leaving with edits would lose them: the
    // back gesture is easy to set off by accident while brushing near the edge.
    val leave = {
        if (!saving) {
            if (edit.isUntouched) onBack() else confirmingDiscard = true
        }
    }
    BackHandler(enabled = saving || !edit.isUntouched, onBack = leave)
    if (confirmingDiscard) DiscardDialog(
        onKeep = { confirmingDiscard = false },
        onDiscard = { confirmingDiscard = false; onBack() }
    )

    fun finish() {
        saving = true
        scope.launch {
            // Judge the original source before edits are applied.
            val score = judgePhoto(context, uri, task)
            val finalUri = score?.let { withContext(Dispatchers.IO) { exportEdit(context, uri, edit) } }
            if (score != null && finalUri != null) {
                onDone(finalUri, score)
            } else {
                saving = false
                snackbar.showSnackbar("Couldn't save this photo. Check free space, then try again.")
            }
        }
    }

    // Read here, not inside the top bar slot, which did not recompose on its own when these changed.
    val ready = source != null
    val busy = saving
    val changed = !edit.isUntouched
    val original = comparing

    Scaffold(
        topBar = {
            BackTopBar("Edit", onBack = leave) {
                if (busy) {
                    CircularProgressIndicator(
                        Modifier.padding(end = 16.dp).size(24.dp).semantics { contentDescription = "Saving photo" }
                    )
                } else {
                    IconToggleButton(original, { comparing = it }, enabled = ready) {
                        Icon(Icons.Default.Compare, "Show without filters")
                    }
                    IconButton(onClick = { edit = EditState() }, enabled = changed) {
                        Icon(Icons.Default.RestartAlt, "Reset all edits")
                    }
                    Button(::finish, Modifier.padding(horizontal = 8.dp), enabled = ready) { Text("Done") }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val update: ((EditState) -> EditState) -> Unit = { change ->
            comparing = false
            if (!saving) edit = change(edit)
        }
        val photo: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                val loaded = source
                val drawn = shown
                when {
                    loaded != null && drawn != null ->
                        EditPreview(drawn, loaded.bitmap, edit, tool == EditTool.BLUR, update)
                    unreadable -> Text("Couldn't open this photo. Go back and pick another.")
                    else -> CircularProgressIndicator()
                }
                if (comparing) ComparingLabel(Modifier.align(Alignment.TopCenter))
            }
        }
        val tools: @Composable (Modifier) -> Unit = { modifier ->
            EditTools(tool, { tool = it }, edit, source, update, modifier)
        }
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            // A fixed share for the tools, so the photo doesn't jump when switching between them.
            val toolHeight = maxHeight * 0.42f
            // Wider than tall: tools go beside the photo, otherwise below it.
            if (maxWidth > maxHeight) Row {
                photo(Modifier.weight(1f).fillMaxHeight())
                tools(Modifier.weight(1f).fillMaxHeight())
            } else Column {
                photo(Modifier.weight(1f).fillMaxWidth())
                tools(Modifier.fillMaxWidth().height(toolHeight))
            }
        }
    }
}

private val EditState.isUntouched get() = this == EditState()

private fun EditState.unfiltered() = copy(look = Look.ORIGINAL, tone = Tone(), vignette = 0f, blur = emptyList())

@Composable
private fun DiscardDialog(onKeep: () -> Unit, onDiscard: () -> Unit) =
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("Discard your edits?") },
        text = { Text("The photo stays as you took it, but these changes will be lost.") },
        confirmButton = { TextButton(onClick = onDiscard) { Text("Discard") } },
        dismissButton = { TextButton(onClick = onKeep) { Text("Keep editing") } }
    )

/** Says the comparison is on; the toggle's tint alone is easy to miss. */
@Composable
private fun ComparingLabel(modifier: Modifier) =
    Text(
        "Without filters or blur",
        modifier.padding(8.dp)
            .background(MaterialTheme.colorScheme.inverseSurface, CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.inverseOnSurface,
        style = MaterialTheme.typography.labelLarge
    )

/** The edited photo. Brush to blur when [brushing]; otherwise pinch to zoom and drag to move. */
@Composable
private fun EditPreview(
    shown: Bitmap,
    source: Bitmap,
    edit: EditState,
    brushing: Boolean,
    onChange: ((EditState) -> EditState) -> Unit
) {
    val current by rememberUpdatedState(edit)
    val change by rememberUpdatedState(onChange)
    Image(
        shown.asImageBitmap(),
        "Photo being edited",
        Modifier
            .aspectRatio(shown.width / shown.height.toFloat())
            .clip(MaterialTheme.shapes.large)
            .pointerInput(source, brushing) {
                if (brushing) awaitEachGesture {
                    fun spot(x: Float, y: Float) = photoPoint(source.width, source.height, current, x, y, size.width)
                    val down = awaitFirstDown()
                    val first = spot(down.position.x, down.position.y)
                    change { it.copy(blur = it.blur + listOf(listOf(first))) }
                    drag(down.id) { pointer ->
                        val next = spot(pointer.position.x, pointer.position.y)
                        change { it.copy(blur = it.blur.dropLast(1) + listOf(it.blur.last() + next)) }
                        pointer.consume()
                    }
                } else detectTransformGestures { _, pan, pinch, _ ->
                    change { it.moved(source.width, source.height, pan.x, pan.y, pinch, size.width) }
                }
            }
    )
}
