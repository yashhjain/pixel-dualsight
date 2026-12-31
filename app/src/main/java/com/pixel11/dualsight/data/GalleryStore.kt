package com.pixel11.dualsight.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class GallerySnapshot(
    val latestUri: Uri?,
    val count: Int,
    val thumbnail: Bitmap?
)

data class ExifMetadata(
    val make: String = Build.MANUFACTURER ?: "Android",
    val model: String = Build.MODEL ?: "Android",
    val focalLength35mm: Int = 24,
    val aperture: Float = 1.7f,
    val userComment: String? = null
)

class GalleryStore(private val contentResolver: ContentResolver) {

    fun saveJpeg(
        bitmap: Bitmap,
        fileName: String,
        quality: Int = 96,
        exif: ExifMetadata? = null
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, GALLERY_RELATIVE_PATH)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null

        try {
            val stream = contentResolver.openOutputStream(uri)
                ?: throw IOException("Failed to open OutputStream for $uri")
            stream.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                    throw IOException("Bitmap JPEG compression returned false")
                }
            }

            if (exif != null) {
                writeExifMetadata(uri, exif)
            }

            val publishValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            contentResolver.update(uri, publishValues, null, null)
            return uri
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving JPEG $fileName", e)
            runCatching { contentResolver.delete(uri, null, null) }
            return null
        }
    }

    private fun writeExifMetadata(uri: Uri, exif: ExifMetadata) {
        try {
            contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exifInterface = ExifInterface(pfd.fileDescriptor)
                val timestamp = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date())
                exifInterface.setAttribute(ExifInterface.TAG_MAKE, exif.make)
                exifInterface.setAttribute(ExifInterface.TAG_MODEL, exif.model)
                exifInterface.setAttribute(ExifInterface.TAG_DATETIME, timestamp)
                exifInterface.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, timestamp)
                exifInterface.setAttribute(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL.toString()
                )
                exifInterface.setAttribute(
                    ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                    exif.focalLength35mm.coerceIn(10, 600).toString()
                )
                exifInterface.setAttribute(
                    ExifInterface.TAG_F_NUMBER,
                    String.format(Locale.US, "%.2f", exif.aperture)
                )
                exifInterface.setAttribute(ExifInterface.TAG_SOFTWARE, "Dual Sight Pro")
                if (!exif.userComment.isNullOrBlank()) {
                    exifInterface.setAttribute(ExifInterface.TAG_USER_COMMENT, exif.userComment)
                }
                exifInterface.saveAttributes()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal: failed writing EXIF attributes", e)
        }
    }

    fun deleteMedia(uri: Uri): Boolean {
        return try {
            contentResolver.delete(uri, null, null) > 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed deleting media $uri", e)
            false
        }
    }

    fun queryGallerySnapshot(): GallerySnapshot {
        var latest: Uri? = null
        var count = 0
        try {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME
            )
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Images.Media.IS_PENDING} = 0",
                arrayOf("$GALLERY_RELATIVE_PATH%"),
                "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: ""
                    if (name.contains("_Rear_") || name.contains("_Front_")) continue
                    count += 1
                    if (latest == null) {
                        latest = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            cursor.getLong(idCol)
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed querying gallery snapshot", e)
        }

        val thumb = latest?.let { loadThumbnail(it) }
        return GallerySnapshot(latestUri = latest, count = count, thumbnail = thumb)
    }

    fun loadThumbnail(uri: Uri): Bitmap? {
        return try {
            contentResolver.loadThumbnail(uri, Size(720, 960), null)
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail load failed for $uri", e)
            null
        }
    }

    companion object {
        private const val TAG = "GalleryStore"
        const val GALLERY_RELATIVE_PATH = "Pictures/DualSightPro"

        /**
         * Creates a memory-safe downscaled preview bitmap so full-res composites
         * (20-40 MB ARGB_8888) are never retained in UI state.
         */
        fun createPreviewThumbnail(source: Bitmap, maxDimension: Int = 960): Bitmap {
            val w = source.width
            val h = source.height
            val longest = max(w, h)
            if (longest <= maxDimension || longest <= 0) {
                return source.copy(Bitmap.Config.ARGB_8888, false)
            }
            val scale = maxDimension.toFloat() / longest.toFloat()
            val targetW = max(1, (w * scale).roundToInt())
            val targetH = max(1, (h * scale).roundToInt())
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }
    }
}
