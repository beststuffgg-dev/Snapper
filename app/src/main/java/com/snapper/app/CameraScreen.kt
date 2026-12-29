package com.snapper.app

import android.Manifest
import android.net.Uri
import android.provider.MediaStore
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * In-app live camera. Shows a full-screen CameraX preview with a capture control, a zoom button for
 * each lens (pinch works too) and a front/back switch. Requests the CAMERA permission on entry, and
 * writes full-resolution photos to the shared gallery (Pictures/Snapper), handing the saved content
 * URI back to the editor.
 */
@Composable
internal fun CameraScreen(onBack: () -> Unit, onCaptured: (Uri) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val camera = rememberPermission(Manifest.permission.CAMERA)

    var front by remember { mutableStateOf(false) }
    var stops by remember { mutableStateOf(emptyList<ZoomStop>()) }
    var mainId by remember { mutableStateOf<String?>(null) }
    var otherId by remember { mutableStateOf<String?>(null) } // a camera other than the main one
    var zoom by remember { mutableFloatStateOf(1f) }
    var bound by remember { mutableStateOf<Camera?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }

    // Bound only while this screen is shown, so the camera (and its indicator) turns off on leaving.
    DisposableEffect(camera.granted, front, otherId) {
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        var provider: ProcessCameraProvider? = null
        var disposed = false
        if (camera.granted) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed) return@addListener
                runCatching {
                    error = null
                    val ready = future.get()
                    provider = ready
                    val facing = if (front) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                    val cameras = lensCameras(context, ready, facing)
                    stops = zoomStops(cameras)
                    mainId = cameras.firstOrNull()?.id
                    val selector = (otherId ?: mainId)?.let(::cameraWithId)
                        ?: CameraSelector.Builder().requireLensFacing(facing).build()
                    bound = ready.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                }.onFailure { error = "Camera unavailable. Close other camera apps or try another lens." }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            disposed = true
            bound = null
            provider?.unbind(preview, imageCapture)
        }
    }

    // CameraX forgets the zoom whenever the camera closes, so set it each time the camera opens.
    DisposableEffect(bound, zoom) {
        val control = bound?.cameraControl
        val state = bound?.cameraInfo?.cameraState
        val apply = Observer<CameraState> { if (it.type == CameraState.Type.OPEN) control?.setZoomRatio(zoom) }
        state?.observe(lifecycleOwner, apply)
        onDispose { state?.removeObserver(apply) }
    }

    Scaffold(topBar = { BackTopBar("Camera", onBack) }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize().background(Color.Black)) {
            if (camera.granted) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTransformGestures { _, _, pinch, _ ->
                        bound?.cameraInfo?.zoomState?.value?.let {
                            zoom = (zoom * pinch).coerceIn(it.minZoomRatio, it.maxZoomRatio)
                        }
                    }
                })
            } else {
                PermissionPrompt(
                    "Snapper needs camera access to take today's photo.", "Grant camera access",
                    camera, Modifier.fillMaxSize(), Color.White
                )
            }

            error?.let {
                Text(
                    it,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                        .background(Color.Black.copy(alpha = 0.7f), MaterialTheme.shapes.medium).padding(16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (camera.granted) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (stops.size > 1) {
                        val active = stops.firstOrNull { it.cameraId == (otherId ?: mainId) }
                        val current = zoom * (active?.let { it.factor / it.zoom } ?: 1f)
                        ZoomBar(stops, current) { stop ->
                            otherId = stop.cameraId.takeIf { it != mainId }
                            zoom = stop.zoom
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp)) {
                        FilledIconButton(
                            onClick = {
                                if (capturing) return@FilledIconButton
                                capturing = true
                                capturePhoto(
                                    context = context,
                                    imageCapture = imageCapture,
                                    onSaved = { uri -> capturing = false; onCaptured(uri) },
                                    onError = { msg -> capturing = false; error = msg }
                                )
                            },
                            enabled = !capturing,
                            shape = CircleShape,
                            modifier = Modifier.align(Alignment.Center).size(76.dp)
                        ) {
                            if (capturing) {
                                CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp)
                            } else {
                                Icon(Icons.Filled.PhotoCamera, "Take photo", Modifier.size(32.dp))
                            }
                        }
                        IconButton(
                            onClick = {
                                front = !front
                                otherId = null
                                zoom = 1f
                                stops = emptyList()
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(),
                            modifier = Modifier.align(Alignment.CenterEnd)
                        ) {
                            Icon(Icons.Filled.Cameraswitch, "Switch camera")
                        }
                    }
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

private fun capturePhoto(
    context: android.content.Context,
    imageCapture: ImageCapture,
    onSaved: (Uri) -> Unit,
    onError: (String) -> Unit
) {
    val outputOptions = ImageCapture.OutputFileOptions.Builder(
        context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, newPhotoValues()
    ).build()
    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                val uri = results.savedUri
                if (uri != null) onSaved(uri) else onError("Could not save photo")
            }

            override fun onError(exception: ImageCaptureException) {
                onError("Capture failed: ${exception.message}")
            }
        }
    )
}
