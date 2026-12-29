package com.snapper.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

internal data class PhotoEntry(
    val uri: Uri,
    val task: String,
    val score: Int,
    val date: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val favorite: Boolean = false,
    /** Empty for photos scored before breakdowns existed. */
    val parts: List<ScorePart> = emptyList(),
    val tip: String = ""
)

internal fun prefs(context: Context) = context.getSharedPreferences("snapper", Context.MODE_PRIVATE)

/** History, newest first. */
internal fun loadHistory(context: Context): List<PhotoEntry> {
    val json = prefs(context).getString("history", null) ?: return loadLegacyHistory(context)
    return runCatching {
        val array = JSONArray(json)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            PhotoEntry(
                Uri.parse(item.getString("uri")),
                item.getString("task"),
                item.getInt("score"),
                item.getString("date"),
                if (item.has("lat")) item.getDouble("lat") else null,
                if (item.has("lon")) item.getDouble("lon") else null,
                item.optBoolean("favorite"),
                item.optJSONArray("parts")?.let(::readParts).orEmpty(),
                item.optString("tip")
            )
        }
    }.getOrDefault(emptyList())
}

internal fun saveHistory(context: Context, entries: List<PhotoEntry>) {
    val array = JSONArray()
    entries.take(100).forEach { entry ->
        array.put(
            JSONObject()
                .put("uri", entry.uri.toString())
                .put("task", entry.task)
                .put("score", entry.score)
                .put("date", entry.date)
                .putOpt("lat", entry.latitude)
                .putOpt("lon", entry.longitude)
                .put("favorite", entry.favorite)
                .put("parts", writeParts(entry.parts))
                .put("tip", entry.tip)
        )
    }
    prefs(context).edit().putString("history", array.toString()).remove("entries").apply()
}

private fun writeParts(parts: List<ScorePart>) = JSONArray().apply {
    parts.forEach { put(JSONArray().put(it.name).put(it.points).put(it.max).put(it.reason)) }
}

private fun readParts(array: JSONArray) = (0 until array.length()).map { index ->
    val part = array.getJSONArray(index)
    ScorePart(part.getString(0), part.getInt(1), part.getInt(2), part.getString(3))
}

/** Earlier builds stored an unordered string set; keep those photos on upgrade. */
private fun loadLegacyHistory(context: Context): List<PhotoEntry> =
    prefs(context).getStringSet("entries", emptySet()).orEmpty().mapNotNull {
        val x = it.split("|")
        if (x.size < 4) null else PhotoEntry(
            Uri.parse(x[0]), x[1], x[2].toIntOrNull() ?: 0, x[3],
            x.getOrNull(4)?.toDoubleOrNull(), x.getOrNull(5)?.toDoubleOrNull(), x.getOrNull(6).toBoolean()
        )
    }.sortedByDescending { it.date }

internal fun widgetPrefs(context: Context) = context.getSharedPreferences("snapper_widget", Context.MODE_PRIVATE)

internal fun saveWidgetState(context: Context, task: DailyTask, uri: Uri, score: Int) =
    widgetPrefs(context).edit()
        .putString("date", todayKey()).putString("task", task.title)
        .putString("uri", uri.toString()).putInt("score", score).apply()

internal fun photoLocation(context: Context, uri: Uri): Pair<Double, Double>? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        ExifInterface(input).latLong?.let { it[0] to it[1] }
    }
}.getOrNull()

/** Last known device location. Suspends, so the main thread stays free to deliver the result. */
@SuppressLint("MissingPermission")
internal suspend fun currentLocation(context: Context): Pair<Double, Double>? {
    val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    if (!granted) return null
    return withTimeoutOrNull(1500) {
        suspendCancellableCoroutine { continuation ->
            LocationServices.getFusedLocationProviderClient(context).lastLocation
                .addOnCompleteListener { task ->
                    val location = if (task.isSuccessful) task.result else null
                    continuation.resume(location?.let { it.latitude to it.longitude })
                }
        }
    }
}
