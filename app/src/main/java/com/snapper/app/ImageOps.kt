package com.snapper.app

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.exifinterface.media.ExifInterface
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

internal enum class Look(val title: String, val saturation: Float, val contrast: Float, val brightness: Float) {
    ORIGINAL("Original", 1f, 1f, 0f),
    MONO("Mono", 0f, 1f, 0f),
    VIVID("Vivid", 1.35f, 1.1f, 0f),
    SOFT("Soft", 1f, 0.92f, 0.08f);

    /** One matrix drives both the on-screen preview and the exported file. */
    fun colorMatrix(): ColorMatrix {
        val shift = (1f - contrast) * 127.5f + brightness * 255f
        return ColorMatrix().apply {
            setSaturation(saturation)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, shift,
                        0f, contrast, 0f, 0f, shift,
                        0f, 0f, contrast, 0f, shift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }
}

/** Blur lines are stored as fractions (0..1) of the uncropped photo. */
internal data class EditState(
    val look: Look = Look.ORIGINAL,
    val cropSquare: Boolean = false,
    val blurLines: List<Pair<Offset, Offset>> = emptyList()
)

/** Blur brush width as a fraction of the photo's shorter side. */
internal const val BLUR_BRUSH = 0.07f

/** The part of the photo that survives the crop, as fractions of its width and height. */
internal fun visibleRegion(width: Int, height: Int, cropSquare: Boolean): Rect {
    if (!cropSquare) return Rect(0f, 0f, 1f, 1f)
    val side = min(width, height).toFloat()
    val x = (1f - side / width) / 2f
    val y = (1f - side / height) / 2f
    return Rect(x, y, 1f - x, 1f - y)
}

internal fun renderEdit(source: Bitmap, edit: EditState): Bitmap {
    val width = source.width
    val height = source.height
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(edit.look.colorMatrix())
    }
    canvas.drawBitmap(source, 0f, 0f, paint)
    if (edit.blurLines.isNotEmpty()) {
        paint.shader = BitmapShader(blurred(source), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = min(width, height) * BLUR_BRUSH
        edit.blurLines.forEach { (from, to) ->
            canvas.drawLine(from.x * width, from.y * height, to.x * width, to.y * height, paint)
        }
    }
    if (!edit.cropSquare) return output
    val side = min(width, height)
    return Bitmap.createBitmap(output, (width - side) / 2, (height - side) / 2, side, side)
}

/** Cheap strong blur: repeatedly halve, then scale back up. */
private fun blurred(source: Bitmap): Bitmap {
    var small = source
    repeat(5) {
        small = Bitmap.createScaledBitmap(small, max(1, small.width / 2), max(1, small.height / 2), true)
    }
    return Bitmap.createScaledBitmap(small, source.width, source.height, true)
}

/** Decodes the photo upright, downsampled so the long edge is at most [maxDim]. */
internal fun loadBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
    fun open() = context.contentResolver.openInputStream(uri)!!
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > maxDim) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = open().use { BitmapFactory.decodeStream(it, null, options) }!!
    // BitmapFactory ignores EXIF orientation, which camera photos rely on.
    val exif = open().use { ExifInterface(it) }
    val upright = Matrix().apply {
        if (exif.isFlipped) postScale(-1f, 1f)
        postRotate(exif.rotationDegrees.toFloat())
    }
    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, upright, true)
}.getOrNull()

/** Column values for a new JPEG under Pictures/Snapper. */
internal fun newPhotoValues() = ContentValues().apply {
    put(MediaStore.Images.Media.DISPLAY_NAME, "snapper_${System.currentTimeMillis()}.jpg")
    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Snapper")
}

private fun saveBitmap(context: Context, bitmap: Bitmap): Uri? {
    val resolver = context.contentResolver
    val values = newPhotoValues().apply { put(MediaStore.Images.Media.IS_PENDING, 1) }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    val written = runCatching {
        resolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    }.getOrDefault(false)
    if (!written) {
        resolver.delete(uri, null, null)
        return null
    }
    resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    return uri
}

/** Applies the edit and saves a new photo, or returns null if that fails. */
internal fun exportEdit(context: Context, uri: Uri, edit: EditState): Uri? = runCatching {
    loadBitmap(context, uri, 2048)?.let { saveBitmap(context, renderEdit(it, edit)) }
}.getOrNull()

/** Photos added to the shared gallery since local midnight, newest first. */
internal fun queryTodayPhotos(context: Context): List<Uri> {
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
    return runCatching {
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media.DATE_ADDED} >= ?",
            arrayOf(midnight.toString()),
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext() && size < 60) add(ContentUris.withAppendedId(collection, cursor.getLong(0)))
            }
        }
    }.getOrNull().orEmpty()
}
