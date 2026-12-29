package com.snapper.app

import android.Manifest
import android.net.Uri
import android.provider.MediaStore
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * In-app live camera. Shows a full-screen CameraX preview with a Material 3 capture control and a
 * lens-switch button, requests the CAMERA permission on entry, and writes captured full-resolution
 * photos to the shared gallery (Pictures/Snapper), handing the saved content URI back to the editor.
 */
@Composable
internal fun CameraScreen(onBack: () -> Unit, onCaptured: (Uri) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val camera = rememberPermission(Manifest.permission.CAMERA)

    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var capturing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }

    // Bound only while this screen is shown, so the camera (and its indicator) turns off on leaving.
    DisposableEffect(camera.granted, lensFacing) {
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        var provider: ProcessCameraProvider? = null
        var disposed = false
        if (camera.granted) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed) return@addListener
                runCatching {
                    error = null
                    val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                    provider = future.get().also { it.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture) }
                }.onFailure { error = "Camera unavailable. Close other camera apps or switch lens." }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            disposed = true
            provider?.unbind(preview, imageCapture)
        }
    }

    Scaffold(topBar = { BackTopBar("Camera", onBack) }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize().background(Color.Black)) {
            if (camera.granted) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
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
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (camera.granted) {
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 36.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                        modifier = Modifier.size(76.dp)
                    ) {
                        if (capturing) {
                            CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp)
                        } else {
                            Icon(Icons.Filled.PhotoCamera, "Take photo", Modifier.size(32.dp))
                        }
                    }
                    Spacer(Modifier.width(24.dp))
                    IconButton(
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors()
                    ) {
                        Icon(Icons.Filled.Cameraswitch, "Switch camera")
                    }
                }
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
