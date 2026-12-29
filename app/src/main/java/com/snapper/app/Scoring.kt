package com.snapper.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One line of the breakdown: what was judged, the points it earned and why. */
internal data class ScorePart(val name: String, val points: Int, val max: Int, val reason: String)

/** The parts add up to the score out of 100. [tip] says what would have earned the most more. */
internal data class Score(val parts: List<ScorePart>, val tip: String) {
    val total: Int get() = parts.sumOf { it.points }
}

private class Judged(val part: ScorePart, val advice: String)

private fun judged(name: String, max: Int, fraction: Double, reason: String, advice: String) =
    Judged(ScorePart(name, (fraction.coerceIn(0.0, 1.0) * max).roundToInt(), max, reason), advice)

private fun scoreOf(vararg parts: Judged): Score {
    val weakest = parts.maxBy { it.part.max - it.part.points }
    val perfect = weakest.part.points == weakest.part.max
    return Score(parts.map { it.part }, if (perfect) "Full marks. Nothing to fix." else weakest.advice)
}

/** Scores the unedited photo against the task, or null if the photo cannot be read. */
internal suspend fun judgePhoto(context: Context, uri: Uri, task: DailyTask): Score? =
    withContext(Dispatchers.Default) {
        val bitmap = loadBitmap(context, uri, 1024) ?: return@withContext null
        when (task) {
            is DailyTask.ColorHunt -> scoreColor(bitmap, task.argb, task.colorName)
            is DailyTask.ObjectHunt ->
                scoreObject(bitmap, ObjectClassifier.score(context, bitmap, task.label), task.thing)
        }
    }

/**
 * Color hunt: how much of the frame is the color (60), how true the shade is (30) and whether it is
 * in the middle (10). Distance is perceptual (CIELAB), so gray never passes for red, and lightness
 * counts for less because the same object varies with the light.
 */
internal fun scoreColor(bitmap: Bitmap, targetArgb: Int, name: String): Score {
    val target = DoubleArray(3).also { ColorUtils.colorToLAB(targetArgb, it) }
    val step = max(1, max(bitmap.width, bitmap.height) / 96)
    val pixel = DoubleArray(3)
    val sum = DoubleArray(3) // of the matching pixels' L, a, b
    var distances = 0.0
    var all = 0
    var matched = 0
    var middle = 0
    var middleMatched = 0
    for (y in 0 until bitmap.height step step) {
        for (x in 0 until bitmap.width step step) {
            ColorUtils.colorToLAB(bitmap.getPixel(x, y), pixel)
            val lightness = (pixel[0] - target[0]) * 0.7
            val a = pixel[1] - target[1]
            val b = pixel[2] - target[2]
            val distance = sqrt(lightness * lightness + a * a + b * b)
            val central = x in bitmap.width / 4 until bitmap.width * 3 / 4 &&
                y in bitmap.height / 4 until bitmap.height * 3 / 4
            all++
            if (central) middle++
            if (distance < 30) {
                matched++
                if (central) middleMatched++
                distances += distance
                for (i in 0..2) sum[i] += pixel[i]
            }
        }
    }
    val coverage = matched / max(all, 1).toDouble()
    val middleCoverage = middleMatched / max(middle, 1).toDouble()
    val away = if (matched == 0) 30.0 else distances / matched

    val shade = if (matched == 0) {
        "Nothing matched, so there is no shade to compare."
    } else {
        val lighter = sum[0] / matched - target[0]
        val vivid = hypot(sum[1] / matched, sum[2] / matched) - hypot(target[1], target[2])
        val difference = when {
            away <= 10 -> "The shade is spot on."
            // Lightness first: a color in shadow also loses vividness, but people call it darker.
            abs(lighter) > 8 -> "Yours is ${if (lighter > 0) "lighter" else "darker"} than $name."
            abs(vivid) > 10 -> "Yours is ${if (vivid > 0) "more vivid" else "duller"} than $name."
            else -> "Yours leans to a different hue than $name."
        }
        if (coverage < 0.25) "$difference It counts in full once a quarter of the photo matches." else difference
    }

    return scoreOf(
        judged(
            "Color coverage", 60, coverage / 0.8,
            if (matched == 0) "None of the photo is close to $name."
            else "${percent(coverage)} of the photo is $name. 80% or more earns full points.",
            "Move closer so $name fills more of the frame."
        ),
        judged(
            "Shade match", 30, (30 - away) / 20 * (coverage / 0.25).coerceAtMost(1.0), shade,
            "Look for a truer $name, in even daylight."
        ),
        judged(
            "In the middle", 10, middleCoverage / 0.8,
            "${percent(middleCoverage)} of the center of the photo is $name.",
            "Put the $name part in the middle of the frame."
        )
    )
}

/** Object hunt: whether the model finds the object (70), then focus (15) and lighting (15). */
internal fun scoreObject(bitmap: Bitmap, confidence: Int, thing: String): Score {
    val scale = 512f / max(bitmap.width, bitmap.height)
    val small = if (scale >= 1f) bitmap else Bitmap.createScaledBitmap(
        bitmap, max(1, (bitmap.width * scale).roundToInt()), max(1, (bitmap.height * scale).roundToInt()), true
    )
    val pixels = IntArray(small.width * small.height)
    small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
    val luma = FloatArray(pixels.size) {
        val p = pixels[it]
        0.299f * (p shr 16 and 0xFF) + 0.587f * (p shr 8 and 0xFF) + 0.114f * (p and 0xFF)
    }

    // Focus and light only count for a photo that shows the object.
    val counts = (confidence / 35.0).coerceAtMost(1.0)
    val caveat = if (counts < 1) " Counts in full once the recognizer is at least 35% sure." else ""

    val blur = blurriness(luma, small.width, small.height)
    val focus = when {
        blur <= 0.4 -> "Sharp."
        blur <= 0.55 -> "A little soft."
        else -> "Blurry."
    }

    val mean = luma.average()
    val crushed = luma.count { it < 10 } / luma.size.toDouble()
    val blown = luma.count { it > 250 } / luma.size.toDouble()
    val darkness = max((70 - mean) / 50, (crushed - 0.15) / 0.4)
    val glare = max((mean - 190) / 50, (blown - 0.1) / 0.3)
    val light = when {
        max(darkness, glare) <= 0.05 -> "Well lit."
        darkness > glare -> "Too dark in places to show detail."
        else -> "Washed out: the bright areas lost their detail."
    }

    return scoreOf(
        judged(
            "Found it", 70, confidence / 70.0,
            if (confidence == 0) "The recognizer couldn't find $thing here."
            else "The recognizer is $confidence% sure it sees $thing. 70% or more earns full points.",
            "Get closer and make $thing the only clear subject, on a plain background."
        ),
        judged(
            "Focus", 15, ((0.65 - blur) / 0.25).coerceIn(0.0, 1.0) * counts, focus + caveat,
            "Hold still, and step back if the camera can't focus that close."
        ),
        judged(
            "Lighting", 15, (1 - max(darkness, glare)).coerceIn(0.0, 1.0) * counts, light + caveat,
            "Face the light, or move somewhere evenly lit."
        )
    )
}

/**
 * From 0 (crisp) to 1 (smeared), after Crete et al.: blur the picture and see how much the steps
 * between neighboring pixels shrink. In a picture that was already blurry they barely change.
 */
internal fun blurriness(luma: FloatArray, width: Int, height: Int): Double {
    // Null when there are no steps in that direction to judge.
    fun along(length: Int, lines: Int, at: (line: Int, i: Int) -> Float): Double? {
        var steps = 0.0
        var lost = 0.0
        var count = 0
        for (line in 0 until lines) {
            for (i in 5 until length - 4) {
                val step = abs(at(line, i) - at(line, i - 1))
                // The same step after a 9-pixel box blur.
                val blurred = abs(at(line, i + 4) - at(line, i - 5)) / 9f
                steps += step
                lost += max(0f, step - blurred)
                count++
            }
        }
        return if (count == 0 || steps / count < 0.5) null else 1 - lost / steps
    }
    val across = along(width, height) { y, x -> luma[y * width + x] }
    val down = along(height, width) { x, y -> luma[y * width + x] }
    return listOfNotNull(across, down).maxOrNull() ?: 1.0
}

private fun percent(fraction: Double) = "${(fraction * 100).roundToInt()}%"
