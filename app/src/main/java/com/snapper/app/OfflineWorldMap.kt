package com.snapper.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

internal const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/** The offline world-map download. Lives outside the screen so progress and Cancel survive navigation. */
internal object OfflineWorldMap {
    /** 0..1 while downloading, null when idle. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private var region: OfflineRegion? = null
    private var attempt = 0 // callbacks from a cancelled attempt are ignored

    fun download(context: Context) {
        val current = ++attempt
        progress = 0f
        message = null
        MapLibre.getInstance(context)
        val manager = OfflineManager.getInstance(context.applicationContext)
        manager.setOfflineMapboxTileCountLimit(2_000_000L)
        val bounds = LatLngBounds.Builder().include(LatLng(-85.0, -180.0)).include(LatLng(85.0, 180.0)).build()
        val definition = OfflineTilePyramidRegionDefinition(MAP_STYLE_URL, bounds, 0.0, 8.0, 1f)
        manager.createOfflineRegion(definition, "snapper-world".toByteArray(), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) {
                if (current != attempt) return discard(offlineRegion)
                region = offlineRegion
                offlineRegion.setObserver(observer(offlineRegion, current))
                offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
            }

            override fun onError(error: String) {
                if (current == attempt) stop("Couldn't start the download. Check your connection and try again.")
            }
        })
    }

    fun cancel() {
        attempt++
        region?.let(::discard)
        region = null
        progress = null
        message = "Download cancelled"
    }

    private fun observer(offlineRegion: OfflineRegion, current: Int) = object : OfflineRegion.OfflineRegionObserver {
        override fun onStatusChanged(status: OfflineRegionStatus) {
            if (current != attempt) return
            if (status.isComplete) {
                stop("World map downloaded")
            } else {
                val required = status.requiredResourceCount.coerceAtLeast(1L)
                progress = (status.completedResourceCount.toFloat() / required).coerceIn(0f, 1f)
                message = null
            }
        }

        override fun onError(error: OfflineRegionError) {
            if (current == attempt) message = "Connection trouble. The download resumes when you're back online."
        }

        override fun mapboxTileCountLimitExceeded(limit: Long) {
            if (current == attempt) stop("The map is too large for this device's tile limit.")
        }
    }

    private fun stop(result: String) {
        region?.setDownloadState(OfflineRegion.STATE_INACTIVE)
        region = null
        progress = null
        message = result
    }

    private fun discard(offlineRegion: OfflineRegion) {
        offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
        offlineRegion.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() = Unit
            override fun onError(error: String) = Unit
        })
    }
}
