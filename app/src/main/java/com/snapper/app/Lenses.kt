package com.snapper.app

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A camera the app can open: its zoom range, its own 35mm-equivalent [focal] length (0 if not
 * reported) and those of the [lenses] the phone says are inside it.
 */
internal data class LensCamera(
    val id: String,
    val focal: Float,
    val minZoom: Float,
    val maxZoom: Float,
    val lenses: List<Float> = emptyList()
)

/** A zoom button: set [zoom] on camera [cameraId]. [factor] is relative to the main lens. */
internal data class ZoomStop(val cameraId: String, val zoom: Float, val factor: Float)

/**
 * A button for every lens and for 2x of every lens. The first camera is the main one. Buttons that
 * would come within 10% of each other are merged, keeping the real lens over a 2x.
 */
internal fun zoomStops(cameras: List<LensCamera>): List<ZoomStop> {
    val main = cameras.firstOrNull() ?: return emptyList()
    val native = cameras.flatMap { camera ->
        // The minimum reaches the widest lens even on phones that don't list their lenses.
        val zooms = listOf(1f, camera.minZoom) +
            if (camera.focal > 0) camera.lenses.map { it / camera.focal } else emptyList()
        zooms.map { camera to it.coerceIn(camera.minZoom, camera.maxZoom) }
    }
    val doubled = native.map { (camera, zoom) -> camera to (zoom * 2).coerceAtMost(camera.maxZoom) }
    val stops = mutableListOf<ZoomStop>()
    for ((camera, zoom) in native + doubled) {
        val scale = if (camera.focal > 0 && main.focal > 0) camera.focal / main.focal else 1f
        val factor = zoom * scale
        if (stops.none { max(it.factor, factor) / min(it.factor, factor) < 1.1f }) {
            stops += ZoomStop(camera.id, zoom, factor)
        }
    }
    return stops.sortedBy { it.factor }
}

internal fun zoomLabel(factor: Float): String {
    val tenths = (factor * 10).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}×" else "${tenths / 10f}×"
}

/** The cameras on one side of the phone, main one first. */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
internal fun lensCameras(context: Context, provider: ProcessCameraProvider, facing: Int): List<LensCamera> {
    val manager = context.getSystemService(CameraManager::class.java)
    fun focal(of: CameraCharacteristics): Float? {
        val length = of.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return null
        val sensor = of.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
        return length * 43.27f / hypot(sensor.width, sensor.height)
    }
    // Depth and infrared sensors are not lenses anyone would shoot with.
    fun takesPictures(camera: CameraCharacteristics) =
        camera.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE) == true

    val side = CameraSelector.Builder().requireLensFacing(facing).build()
    return side.filter(provider.availableCameraInfos).mapNotNull { info ->
        runCatching {
            val id = Camera2CameraInfo.from(info).cameraId
            val characteristics = manager.getCameraCharacteristics(id)
            val zoom = info.zoomState.value
            val lenses = characteristics.physicalCameraIds.mapNotNull { physical ->
                runCatching { focal(manager.getCameraCharacteristics(physical).also { check(takesPictures(it)) }) }
                    .getOrNull()
            }
            LensCamera(
                id, focal(characteristics) ?: 0f, zoom?.minZoomRatio ?: 1f, zoom?.maxZoomRatio ?: 1f, lenses
            )
        }.getOrNull()
    }
}

/** Opens exactly the camera [id]. */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
internal fun cameraWithId(id: String): CameraSelector = CameraSelector.Builder()
    .addCameraFilter { cameras -> cameras.filter { Camera2CameraInfo.from(it).cameraId == id } }
    .build()
