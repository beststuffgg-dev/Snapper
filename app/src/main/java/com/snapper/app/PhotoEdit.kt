package com.snapper.app

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Color adjustments, each from -1 to 1 where 0 changes nothing. */
internal data class Tone(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f
) {
    fun matrix(): ColorMatrix {
        val gain = 1f + contrast * 0.5f
        val shift = (1f - gain) * 127.5f + brightness * 80f
        return ColorMatrix().apply {
            setSaturation(1f + saturation)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        gain, 0f, 0f, 0f, shift,
                        0f, gain, 0f, 0f, shift,
                        0f, 0f, gain, 0f, shift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            postConcat(ColorMatrix().apply { setScale(1f + warmth * 0.15f, 1f, 1f - warmth * 0.15f, 1f) })
        }
    }
}

/** One-tap filters. The adjustment sliders apply on top. */
internal enum class Look(val title: String, val tone: Tone) {
    ORIGINAL("Original", Tone()),
    VIVID("Vivid", Tone(contrast = 0.2f, saturation = 0.35f)),
    WARM("Warm", Tone(saturation = 0.1f, warmth = 0.6f)),
    COOL("Cool", Tone(warmth = -0.6f)),
    SOFT("Soft", Tone(brightness = 0.25f, contrast = -0.2f)),
    FADE("Fade", Tone(brightness = 0.3f, contrast = -0.4f, saturation = -0.25f)),
    MONO("Mono", Tone(saturation = -1f)),
    NOIR("Noir", Tone(brightness = -0.15f, contrast = 0.6f, saturation = -1f)),
    SEPIA("Sepia", Tone(brightness = 0.1f, saturation = -1f, warmth = 1.3f))
}

/** Frame shapes, as width divided by height; null keeps the photo's own. */
internal enum class CropShape(val title: String, val ratio: Float?) {
    ORIGINAL("Full", null),
    SQUARE("1:1", 1f),
    PORTRAIT("4:5", 4f / 5f),
    TALL("9:16", 9f / 16f),
    WIDE("16:9", 16f / 9f)
}

internal data class EditState(
    val look: Look = Look.ORIGINAL,
    val tone: Tone = Tone(),
    /** Darkened corners, 0 to 1. */
    val vignette: Float = 0f,
    val crop: CropShape = CropShape.ORIGINAL,
    val zoom: Float = 1f,
    /** Where the zoomed or cropped window sits, -1 (left, top) to 1 (right, bottom). */
    val panX: Float = 0f,
    val panY: Float = 0f,
    val quarterTurns: Int = 0,
    val mirrored: Boolean = false,
    /** Degrees of tilt correction. */
    val straighten: Float = 0f,
    /** Brush strokes to blur, as fractions (0..1) of the unedited photo. */
    val blur: List<List<Offset>> = emptyList()
)

/** Keeps the edit through rotation and other activity restarts. */
internal val EditStateSaver = listSaver<EditState, Any>(
    save = { edit ->
        with(edit) {
            val numbers = floatArrayOf(
                tone.brightness, tone.contrast, tone.saturation, tone.warmth,
                vignette, zoom, panX, panY, straighten
            )
            listOf(look, crop, quarterTurns, mirrored, numbers) + blur.map { stroke ->
                FloatArray(stroke.size * 2) { if (it % 2 == 0) stroke[it / 2].x else stroke[it / 2].y }
            }
        }
    },
    restore = { saved ->
        val n = saved[4] as FloatArray
        EditState(
            look = saved[0] as Look,
            tone = Tone(n[0], n[1], n[2], n[3]),
            vignette = n[4],
            crop = saved[1] as CropShape,
            zoom = n[5],
            panX = n[6],
            panY = n[7],
            quarterTurns = saved[2] as Int,
            mirrored = saved[3] as Boolean,
            straighten = n[8],
            blur = saved.drop(5).map { stroke ->
                val xy = stroke as FloatArray
                List(xy.size / 2) { Offset(xy[it * 2], xy[it * 2 + 1]) }
            }
        )
    }
)

/** Blur brush width as a fraction of the photo's shorter side. */
internal const val BLUR_BRUSH = 0.07f
internal const val MAX_EDIT_ZOOM = 4f
internal const val MAX_STRAIGHTEN = 15f

/**
 * Where the photo lands in the edited picture: its size, the transform from photo pixels, and how far
 * ([slackX], [slackY], in output pixels) the window can move from center each way.
 */
internal class Framing(val width: Int, val height: Int, val matrix: Matrix, val slackX: Float, val slackY: Float)

internal fun framing(sourceWidth: Int, sourceHeight: Int, edit: EditState): Framing {
    val sideways = edit.quarterTurns % 2 != 0
    val fullWidth = (if (sideways) sourceHeight else sourceWidth).toFloat()
    val fullHeight = (if (sideways) sourceWidth else sourceHeight).toFloat()
    val ratio = edit.crop.ratio ?: (fullWidth / fullHeight)
    val cropWidth = min(fullWidth, fullHeight * ratio)
    val cropHeight = cropWidth / ratio
    val width = (cropWidth / edit.zoom).roundToInt().coerceAtLeast(1)
    val height = (cropHeight / edit.zoom).roundToInt().coerceAtLeast(1)

    // Straightening tilts the photo, so enlarge it just enough that no empty corner shows.
    val tilt = Math.toRadians(abs(edit.straighten).toDouble())
    val cover = (cos(tilt) + max(ratio, 1 / ratio) * sin(tilt)).toFloat()
    // A level photo can be framed anywhere; a tilted one only within the covered crop box.
    val level = edit.straighten == 0f
    val slackX = max(0f, ((if (level) fullWidth else cropWidth) - width) / 2)
    val slackY = max(0f, ((if (level) fullHeight else cropHeight) - height) / 2)

    val matrix = Matrix().apply {
        postTranslate(-sourceWidth / 2f, -sourceHeight / 2f)
        postRotate(edit.quarterTurns * 90f)
        if (edit.mirrored) postScale(-1f, 1f)
        postScale(cover, cover)
        postRotate(edit.straighten)
        postTranslate(width / 2f - edit.panX * slackX, height / 2f - edit.panY * slackY)
    }
    return Framing(width, height, matrix, slackX, slackY)
}

/** A quarter turn clockwise, as seen on screen. */
internal fun EditState.turned(): EditState =
    // A mirrored photo turns the other way underneath.
    copy(quarterTurns = (quarterTurns + if (mirrored) 3 else 1) % 4, panX = 0f, panY = 0f)

/** Applies a pinch and a drag made on a preview [viewWidth] pixels wide. */
internal fun EditState.moved(
    sourceWidth: Int, sourceHeight: Int, dragX: Float, dragY: Float, pinch: Float, viewWidth: Int
): EditState {
    val zoomed = copy(zoom = (zoom * pinch).coerceIn(1f, MAX_EDIT_ZOOM))
    val frame = framing(sourceWidth, sourceHeight, zoomed)
    val scale = frame.width / viewWidth.toFloat()
    fun step(pan: Float, drag: Float, slack: Float) =
        if (slack > 0) (pan - drag * scale / slack).coerceIn(-1f, 1f) else pan
    return zoomed.copy(panX = step(panX, dragX, frame.slackX), panY = step(panY, dragY, frame.slackY))
}

/** The spot on the photo, as fractions of it, shown at ([x], [y]) of a preview [viewWidth] pixels wide. */
internal fun photoPoint(
    sourceWidth: Int, sourceHeight: Int, edit: EditState, x: Float, y: Float, viewWidth: Int
): Offset {
    val frame = framing(sourceWidth, sourceHeight, edit)
    val scale = frame.width / viewWidth.toFloat()
    val point = floatArrayOf(x * scale, y * scale)
    Matrix().also { frame.matrix.invert(it) }.mapPoints(point)
    return Offset(point[0] / sourceWidth, point[1] / sourceHeight)
}

/**
 * Draws the edit. The preview and the saved file both come from here, so they cannot differ.
 * [soft] is the blurred copy of [source], passed in when the caller keeps one around.
 */
internal fun renderEdit(source: Bitmap, edit: EditState, soft: Bitmap? = null): Bitmap {
    val frame = framing(source.width, source.height, edit)
    val output = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(edit.look.tone.matrix().apply { postConcat(edit.tone.matrix()) })
    }
    canvas.save()
    canvas.concat(frame.matrix)
    canvas.drawBitmap(source, 0f, 0f, paint)
    if (edit.blur.isNotEmpty()) {
        paint.shader = BitmapShader(soft ?: blurred(source), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = min(source.width, source.height) * BLUR_BRUSH
        edit.blur.forEach { stroke ->
            val path = Path()
            path.moveTo(stroke.first().x * source.width, stroke.first().y * source.height)
            stroke.forEach { path.lineTo(it.x * source.width, it.y * source.height) }
            canvas.drawPath(path, paint)
        }
    }
    canvas.restore()
    if (edit.vignette > 0f) {
        val x = frame.width / 2f
        val y = frame.height / 2f
        val corner = Color.argb((edit.vignette * 217).roundToInt(), 0, 0, 0)
        val shade = Paint().apply {
            shader = RadialGradient(
                x, y, hypot(x, y), intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, corner),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, frame.width.toFloat(), frame.height.toFloat(), shade)
    }
    return output
}

/** Cheap strong blur: repeatedly halve, then scale back up. */
internal fun blurred(source: Bitmap): Bitmap {
    var small = source
    repeat(5) {
        small = Bitmap.createScaledBitmap(small, max(1, small.width / 2), max(1, small.height / 2), true)
    }
    return Bitmap.createScaledBitmap(small, source.width, source.height, true)
}

/** "Auto": stretch the darkest and lightest parts toward a full range, with a touch more color. */
internal fun autoTone(source: Bitmap): Tone {
    val step = max(1, max(source.width, source.height) / 128)
    val lumas = buildList {
        for (y in 0 until source.height step step) for (x in 0 until source.width step step) {
            val pixel = source.getPixel(x, y)
            add(0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel))
        }
    }.sorted()
    val low = lumas[lumas.size / 100]
    val high = lumas[lumas.size - 1 - lumas.size / 100]
    // Deliberately mild: a sunset or a night shot should stay one.
    val gain = (235f / max(high - low, 1f)).coerceIn(1f, 1.15f)
    val brightness = (gain * (127.5f - (low + high) / 2) / 80f).coerceIn(-0.2f, 0.2f)
    return Tone(brightness = brightness, contrast = (gain - 1f) / 0.5f, saturation = 0.1f)
}
