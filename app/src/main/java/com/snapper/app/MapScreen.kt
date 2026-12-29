package com.snapper.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.HeatmapLayer
import org.maplibre.android.style.layers.PropertyFactory.heatmapIntensity
import org.maplibre.android.style.layers.PropertyFactory.heatmapOpacity
import org.maplibre.android.style.layers.PropertyFactory.heatmapRadius
import org.maplibre.android.style.sources.GeoJsonSource

@Composable
internal fun MapScreen(entries: List<PhotoEntry>, onBack: () -> Unit) {
    val context = LocalContext.current
    var confirmDownload by remember { mutableStateOf(false) }
    val geotagged = entries.filter { it.latitude != null && it.longitude != null }
    val progress = OfflineWorldMap.progress

    if (confirmDownload) {
        AlertDialog(
            onDismissRequest = { confirmDownload = false },
            title = { Text("Download world map?") },
            text = { Text("Saves zoom levels 0–8 for offline use. It can use up to about 2 GB, so use Wi-Fi.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDownload = false
                    OfflineWorldMap.download(context)
                }) { Text("Download") }
            },
            dismissButton = { TextButton(onClick = { confirmDownload = false }) { Text("Not now") } }
        )
    }

    Scaffold(topBar = {
        BackTopBar("Map", onBack) {
            if (progress == null) TextButton(onClick = { confirmDownload = true }) { Text("Download map") }
            else TextButton(onClick = OfflineWorldMap::cancel) { Text("Cancel download") }
        }
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            var attempt by remember { mutableIntStateOf(0) }
            // A new key builds a new MapView, which requests the style again.
            key(attempt) { HeatMap(geotagged, Modifier.fillMaxWidth().weight(1f), onRetry = { attempt++ }) }
            if (progress != null) LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Photo heat map", fontWeight = FontWeight.Bold)
                    Text(
                        "${geotagged.size} photo${if (geotagged.size == 1) "" else "s"} with a location",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    OfflineWorldMap.message ?: if (progress != null) "Downloading world map…" else "",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun HeatMap(points: List<PhotoEntry>, modifier: Modifier, onRetry: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val mapView = remember {
        MapLibre.getInstance(context) // must run before a MapView is constructed
        MapView(context).apply {
            onCreate(null)
            addOnDidFailLoadingMapListener { failed = true; loading = false }
            getMapAsync { map ->
                map.setStyle(Style.Builder().fromUri(MAP_STYLE_URL)) { style ->
                    addHeatmap(style, points)
                    loading = false
                }
            }
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        if (loading) CircularProgressIndicator()
        if (failed) Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Couldn't load the map. Check your connection.", textAlign = TextAlign.Center)
            Button(onClick = onRetry) { Text("Try again") }
        }
    }
}

private fun addHeatmap(style: Style, points: List<PhotoEntry>) {
    if (points.isEmpty()) return
    val features = JSONArray()
    points.forEach { point ->
        val coordinates = JSONArray().put(point.longitude).put(point.latitude)
        val geometry = JSONObject().put("type", "Point").put("coordinates", coordinates)
        features.put(JSONObject().put("type", "Feature").put("geometry", geometry))
    }
    val collection = JSONObject().put("type", "FeatureCollection").put("features", features)
    style.addSource(GeoJsonSource("snapper-heat", collection.toString()))
    style.addLayer(
        HeatmapLayer("snapper-heat-layer", "snapper-heat")
            .withProperties(heatmapRadius(28f), heatmapOpacity(0.8f), heatmapIntensity(1.2f))
    )
}
