package com.snapper.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

/** Edits a photo; Done scores the original, exports the edit and hands both to [onDone]. */
@Composable
internal fun EditorScreen(uri: Uri, task: DailyTask, onBack: () -> Unit, onDone: suspend (Uri, Score) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var edit by remember { mutableStateOf(EditState()) }
    var drawingBlur by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var preview by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var unreadable by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(uri) {
        preview = withContext(Dispatchers.IO) { loadBitmap(context, uri, 1280) }
        unreadable = preview == null
    }

    // Leaving mid-save would orphan the exported file.
    BackHandler(enabled = saving) {}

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
    val ready = preview != null
    val busy = saving

    Scaffold(
        topBar = {
            BackTopBar("Edit", onBack = { if (!busy) onBack() }) {
                if (busy) {
                    CircularProgressIndicator(
                        Modifier.padding(end = 16.dp).size(24.dp).semantics { contentDescription = "Saving photo" }
                    )
                } else {
                    TextButton(onClick = ::finish, enabled = ready) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val photo: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                val bitmap = preview
                when {
                    bitmap != null -> EditPreview(bitmap, edit, drawingBlur && !saving) { from, to ->
                        edit = edit.copy(blurLines = edit.blurLines + (from to to))
                    }
                    unreadable -> Text("Couldn't open this photo. Go back and pick another.")
                    else -> CircularProgressIndicator()
                }
            }
        }
        val tools: @Composable (Modifier) -> Unit = { modifier ->
            EditTools(
                edit, drawingBlur,
                onEdit = { edit = it },
                onToggleBlur = { drawingBlur = !drawingBlur },
                modifier = modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)
            )
        }
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            // Wider than tall: tools go beside the photo. Otherwise below it, using at most half the height.
            if (maxWidth > maxHeight) Row {
                photo(Modifier.weight(1f).fillMaxHeight())
                tools(Modifier.weight(1f))
            } else Column {
                photo(Modifier.weight(1f).fillMaxWidth())
                tools(Modifier.fillMaxWidth().heightIn(max = this@BoxWithConstraints.maxHeight / 2))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditTools(
    edit: EditState,
    drawingBlur: Boolean,
    onEdit: (EditState) -> Unit,
    onToggleBlur: () -> Unit,
    modifier: Modifier
) {
    Column(modifier.padding(horizontal = 16.dp)) {
        Text("Adjust", style = MaterialTheme.typography.titleMedium)
        // Wraps rather than scrolls sideways, so no tool hides off the edge.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Look.entries.forEach { look -> Chip(look.title, edit.look == look) { onEdit(edit.copy(look = look)) } }
            Chip("Square crop", edit.cropSquare) { onEdit(edit.copy(cropSquare = !edit.cropSquare)) }
            Chip("Blur lines", drawingBlur, onToggleBlur)
            if (edit.blurLines.isNotEmpty()) {
                AssistChip(onClick = { onEdit(edit.copy(blurLines = emptyList())) }, label = { Text("Clear blur") })
            }
        }
        Text(
            if (drawingBlur) "Drag across the photo to blur areas. Marked areas are blurred when saved."
            else "Turn on Blur lines to blur parts of the photo.",
            Modifier.padding(vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) =
    FilterChip(
        selected, onClick, label = { Text(text) },
        // The tick means selection doesn't rest on color alone.
        leadingIcon = if (!selected) null else {
            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        }
    )

/** The photo exactly as framed for export. Blur lines are converted to whole-photo fractions. */
@Composable
private fun EditPreview(bitmap: Bitmap, edit: EditState, drawing: Boolean, onLine: (Offset, Offset) -> Unit) {
    val region = visibleRegion(bitmap.width, bitmap.height, edit.cropSquare)
    val aspect = if (edit.cropSquare) 1f else bitmap.width / bitmap.height.toFloat()
    Box(Modifier.aspectRatio(aspect).clip(MaterialTheme.shapes.large)) {
        Image(
            bitmap.asImageBitmap(),
            "Photo being edited",
            Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            colorFilter = ColorFilter.colorMatrix(ColorMatrix(edit.look.colorMatrix().array))
        )
        val drawInput = if (!drawing) Modifier else Modifier.pointerInput(region) {
            fun toPhoto(p: Offset) = Offset(
                region.left + p.x / size.width * region.width,
                region.top + p.y / size.height * region.height
            )
            detectDragGestures { change, _ ->
                onLine(toPhoto(change.previousPosition), toPhoto(change.position))
                change.consume()
            }
        }
        Canvas(Modifier.fillMaxSize().then(drawInput)) {
            fun toScreen(p: Offset) = Offset(
                (p.x - region.left) / region.width * size.width,
                (p.y - region.top) / region.height * size.height
            )
            val brush = min(bitmap.width, bitmap.height) * BLUR_BRUSH * size.width / (bitmap.width * region.width)
            // One path, so overlapping segments don't stack their transparency.
            val path = Path()
            edit.blurLines.forEach { (from, to) ->
                val start = toScreen(from)
                val end = toScreen(to)
                path.moveTo(start.x, start.y)
                path.lineTo(end.x, end.y)
            }
            drawPath(path, Color.White.copy(alpha = 0.45f), style = Stroke(brush, cap = StrokeCap.Round))
        }
    }
}
