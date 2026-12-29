package com.snapper.app

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class EditTool(val title: String) { FILTERS("Filters"), ADJUST("Adjust"), CROP("Crop"), BLUR("Blur") }

/** What the preview and filter thumbnails are drawn from, made once per photo. */
internal class EditSource(val bitmap: Bitmap) {
    val soft = blurred(bitmap)
    val thumbnails: Map<Look, Bitmap> = run {
        val scale = 240f / max(bitmap.width, bitmap.height)
        val small = Bitmap.createScaledBitmap(
            bitmap, max(1, (bitmap.width * scale).roundToInt()), max(1, (bitmap.height * scale).roundToInt()), true
        )
        Look.entries.associateWith { renderEdit(small, EditState(look = it, crop = CropShape.SQUARE)) }
    }
}

/** The tool tabs and the controls of the selected one. */
@Composable
internal fun EditTools(
    tool: EditTool,
    onTool: (EditTool) -> Unit,
    edit: EditState,
    source: EditSource?,
    onChange: ((EditState) -> EditState) -> Unit,
    modifier: Modifier
) {
    Column(modifier) {
        // Scrolls rather than breaking words apart at large text sizes.
        PrimaryScrollableTabRow(tool.ordinal, Modifier.fillMaxWidth(), edgePadding = 0.dp) {
            EditTool.entries.forEach { Tab(it == tool, { onTool(it) }, text = { Text(it.title) }) }
        }
        if (source == null) return@Column
        val scroll = key(tool) { rememberScrollState() }
        Column(
            Modifier.weight(1f).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (tool) {
                EditTool.FILTERS -> Filters(edit, source.thumbnails, onChange)
                EditTool.ADJUST -> Adjustments(edit, source.bitmap, onChange)
                EditTool.CROP -> CropControls(edit, source.bitmap, onChange)
                EditTool.BLUR -> Blurring(edit, onChange)
            }
        }
    }
}

@Composable
private fun Filters(edit: EditState, thumbnails: Map<Look, Bitmap>, onChange: ((EditState) -> EditState) -> Unit) {
    LazyRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(Look.entries) { look ->
            val selected = edit.look == look
            Column(
                Modifier.selectable(selected, role = Role.RadioButton) { onChange { it.copy(look = look) } },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val shape = MaterialTheme.shapes.medium
                val ring = if (!selected) Modifier else
                    Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape)
                Image(thumbnails.getValue(look).asImageBitmap(), null, Modifier.size(72.dp).clip(shape).then(ring))
                // Bold as well as ringed, so the choice doesn't rest on color alone.
                Text(
                    look.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else null
                )
            }
        }
    }
}

@Composable
private fun Adjustments(edit: EditState, bitmap: Bitmap, onChange: ((EditState) -> EditState) -> Unit) {
    fun tone(change: Tone.() -> Tone) = onChange { it.copy(tone = it.tone.change()) }
    ToolButton("Auto enhance", Icons.Default.AutoFixHigh) {
        val auto = autoTone(bitmap)
        tone { auto }
    }
    Adjustment("Brightness", edit.tone.brightness) { value -> tone { copy(brightness = value) } }
    Adjustment("Contrast", edit.tone.contrast) { value -> tone { copy(contrast = value) } }
    Adjustment("Saturation", edit.tone.saturation) { value -> tone { copy(saturation = value) } }
    Adjustment("Warmth", edit.tone.warmth) { value -> tone { copy(warmth = value) } }
    Adjustment("Vignette", edit.vignette, 0f..1f, shown = "${(edit.vignette * 100).roundToInt()}") { value ->
        onChange { it.copy(vignette = value) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CropControls(edit: EditState, bitmap: Bitmap, onChange: ((EditState) -> EditState) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CropShape.entries.forEach { shape ->
            Choice(shape.title, edit.crop == shape) { onChange { it.copy(crop = shape, panX = 0f, panY = 0f) } }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(
            onClick = { onChange { it.turned() } },
            label = { Text("Rotate") },
            leadingIcon = { Icon(Icons.Default.Rotate90DegreesCw, null, Modifier.size(AssistChipDefaults.IconSize)) }
        )
        Choice("Mirror", edit.mirrored) { onChange { it.copy(mirrored = !it.mirrored) } }
    }
    Adjustment(
        "Straighten", edit.straighten, -MAX_STRAIGHTEN..MAX_STRAIGHTEN,
        shown = "${signed(edit.straighten.roundToInt())}°"
    ) { value -> onChange { it.copy(straighten = value) } }
    Adjustment("Zoom", edit.zoom, 1f..MAX_EDIT_ZOOM, shown = zoomLabel(edit.zoom)) { value ->
        onChange { it.copy(zoom = value) }
    }
    // Sliders as well as dragging the photo, for anyone who can't drag it.
    val frame = framing(bitmap.width, bitmap.height, edit)
    if (frame.slackX >= 1) Adjustment("Left / right", edit.panX) { value -> onChange { it.copy(panX = value) } }
    if (frame.slackY >= 1) Adjustment("Up / down", edit.panY) { value -> onChange { it.copy(panY = value) } }
    Hint("Pinch the photo to zoom and drag it to move.")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Blurring(edit: EditState, onChange: ((EditState) -> EditState) -> Unit) {
    Hint("Brush over faces, number plates or anything you'd rather not show.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToolButton("Undo", Icons.AutoMirrored.Filled.Undo, enabled = edit.blur.isNotEmpty()) {
            onChange { it.copy(blur = it.blur.dropLast(1)) }
        }
        TextButton(onClick = { onChange { it.copy(blur = emptyList()) } }, enabled = edit.blur.isNotEmpty()) {
            Text("Clear all")
        }
    }
}

@Composable
private fun Hint(text: String) = Text(
    text,
    Modifier.padding(vertical = 4.dp),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun ToolButton(text: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(onClick, enabled = enabled) {
        Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text)
    }

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) =
    FilterChip(
        selected, onClick, label = { Text(text) },
        // The tick means selection doesn't rest on color alone.
        leadingIcon = if (!selected) null else {
            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        }
    )

private fun signed(value: Int) = if (value > 0) "+$value" else "$value"

/** A labeled slider with its value. The label moves above the slider when the text is large. */
@Composable
private fun Adjustment(
    name: String,
    value: Float,
    range: ClosedFloatingPointRange<Float> = -1f..1f,
    shown: String = signed((value * 100).roundToInt()),
    onChange: (Float) -> Unit
) {
    // Sliders with a middle catch there, so "unchanged" is easy to get back to.
    val catch = if (range.start < 0) (range.endInclusive - range.start) * 0.025f else 0f
    val label: @Composable (Modifier) -> Unit = { Text(name, it, style = MaterialTheme.typography.labelLarge) }
    val reading: @Composable (Modifier) -> Unit = {
        // Read out by the slider itself.
        Text(
            shown, it.clearAndSetSemantics {}, textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
        )
    }
    val slider: @Composable (Modifier) -> Unit = {
        Slider(
            value,
            { new -> onChange(if (abs(new) < catch) 0f else new) },
            it.semantics {
                contentDescription = name
                stateDescription = shown
            },
            valueRange = range
        )
    }
    if (LocalDensity.current.fontScale > 1.3f) Column {
        Row {
            label(Modifier.weight(1f))
            reading(Modifier)
        }
        slider(Modifier.fillMaxWidth())
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        label(Modifier.width(96.dp))
        slider(Modifier.weight(1f))
        reading(Modifier.width(48.dp))
    }
}
