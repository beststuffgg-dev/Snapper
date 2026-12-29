package com.snapper.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Scores the unedited photo against the task, or null if the photo cannot be read. */
internal suspend fun judgePhoto(context: Context, uri: Uri, task: DailyTask): Int? =
    withContext(Dispatchers.Default) {
        val bitmap = loadBitmap(context, uri, 1024) ?: return@withContext null
        when (task) {
            is DailyTask.ColorHunt -> scoreColor(bitmap, task.argb)
            is DailyTask.ObjectHunt -> ObjectClassifier.score(context, bitmap, task.label)
        }
    }

/**
 * How much of the frame is near the target color, by perceptual (CIELAB) distance, so gray never
 * passes for red. Lightness counts for less because the same object varies with the light.
 */
internal fun scoreColor(bitmap: Bitmap, targetArgb: Int): Int {
    val target = DoubleArray(3).also { ColorUtils.colorToLAB(targetArgb, it) }
    val step = max(1, max(bitmap.width, bitmap.height) / 96)
    val lab = DoubleArray(3)
    var sum = 0.0
    var count = 0
    for (y in 0 until bitmap.height step step) {
        for (x in 0 until bitmap.width step step) {
            ColorUtils.colorToLAB(bitmap.getPixel(x, y), lab)
            val lightness = (lab[0] - target[0]) * 0.7
            val a = lab[1] - target[1]
            val b = lab[2] - target[2]
            val distance = sqrt(lightness * lightness + a * a + b * b)
            // Full marks within 10, nothing beyond 50.
            sum += ((50.0 - distance) / 40.0).coerceIn(0.0, 1.0)
            count++
        }
    }
    return if (count == 0) 0 else (sum / count * 100).roundToInt()
}
