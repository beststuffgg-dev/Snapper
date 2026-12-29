package com.snapper.app

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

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
internal fun exportEdit(context: Context, uri: Uri, edit: EditState): Uri? =
    // Full size first, so zoomed crops stay sharp; smaller if the phone runs out of memory.
    listOf(4096, 2048).firstNotNullOfOrNull { size ->
        runCatching { loadBitmap(context, uri, size)?.let { saveBitmap(context, renderEdit(it, edit)) } }.getOrNull()
    }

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
