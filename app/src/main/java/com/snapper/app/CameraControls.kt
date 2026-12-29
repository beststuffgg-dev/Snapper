package com.snapper.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The shutter, lens switch and zoom buttons, laid over the preview. */
@Composable
internal fun CameraControls(
    stops: List<ZoomStop>,
    current: Float,
    capturing: Boolean,
    onShutter: () -> Unit,
    onSwitch: () -> Unit,
    onZoom: (ZoomStop) -> Unit,
    modifier: Modifier = Modifier
) {
    val zoom: @Composable () -> Unit = { if (stops.size > 1) ZoomBar(stops, current, onZoom) }
    val shutter: @Composable (Modifier) -> Unit = { placed ->
        FilledIconButton(
            onClick = { if (!capturing) onShutter() },
            enabled = !capturing,
            shape = CircleShape,
            modifier = placed.size(76.dp)
        ) {
            if (capturing) {
                CircularProgressIndicator(
                    Modifier.size(28.dp).semantics { contentDescription = "Taking photo" },
                    color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp
                )
            } else {
                Icon(Icons.Filled.PhotoCamera, "Take photo", Modifier.size(32.dp))
            }
        }
    }
    val switch: @Composable (Modifier) -> Unit = { placed ->
        IconButton(onSwitch, placed, colors = IconButtonDefaults.filledTonalIconButtonColors()) {
            Icon(Icons.Filled.Cameraswitch, "Switch camera")
        }
    }

    BoxWithConstraints(modifier) {
        if (maxWidth > maxHeight) {
            // Landscape: the shutter goes to the side so the height stays with the picture.
            Box(Modifier.align(Alignment.BottomCenter).padding(16.dp)) { zoom() }
            shutter(Modifier.align(Alignment.CenterEnd).padding(end = 24.dp))
            switch(Modifier.align(Alignment.BottomEnd).padding(end = 38.dp, bottom = 16.dp))
        } else {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                zoom()
                Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp)) {
                    shutter(Modifier.align(Alignment.Center))
                    switch(Modifier.align(Alignment.CenterEnd))
                }
            }
        }
    }
}

/** One button per zoom stop. The one in use shows the live zoom, including in-between pinch values. */
@Composable
internal fun ZoomBar(stops: List<ZoomStop>, current: Float, onSelect: (ZoomStop) -> Unit) {
    val inUse = stops.lastOrNull { it.factor <= current * 1.03f } ?: stops.first()
    Row(
        Modifier.padding(horizontal = 16.dp)
            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(4.dp)
    ) {
        stops.forEach { stop ->
            val selected = stop == inUse
            val label = zoomLabel(if (selected) current else stop.factor)
            Box(
                Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .selectable(selected, role = Role.RadioButton) { onSelect(stop) }
                    .semantics { contentDescription = "Zoom $label" },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else Color.White,
                    fontWeight = if (selected) FontWeight.Bold else null,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
