package off.kys.backtalk.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
import off.kys.backtalk.common.pref.BacktalkPreferences
import java.io.File
import java.io.FileOutputStream

/**
 * Media file saved inside the app's media directory.
 */
data class ImportedMedia(
    val path: String,
    val mimeType: String
)

/**
 * Utility for media processing.
 */
object MediaUtils {
    /**
     * Copies [uri] into the app's media directory, then strips metadata and compresses images
     * according to [preferences]. Returns null when the source cannot be read.
     *
     * A file that is already inside the app media directory is returned as is. This avoids a
     * second copy and a second compression pass when the input bar forwards a pasted image to the
     * messages screen.
     */
    fun importMedia(
        context: Context,
        uri: Uri,
        preferences: BacktalkPreferences,
        index: Int = 0,
        timestamp: Long = System.currentTimeMillis(),
        fallbackMimeType: String = "image/jpeg"
    ): ImportedMedia? {
        val mimeType = resolveMimeType(context, uri, fallbackMimeType)
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        if (uri.scheme == "file") {
            val sourceFile = uri.path?.let(::File)
            if (sourceFile != null &&
                sourceFile.exists() &&
                sourceFile.parentFile?.canonicalFile == mediaDir.canonicalFile
            ) {
                return ImportedMedia(sourceFile.absolutePath, mimeType)
            }
        }

        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "jpg"
        val smartPointing = preferences.smartImagePointingEnabled
        val fileName = if (smartPointing) {
            val hash = runCatching {
                context.contentResolver.openInputStream(uri)
                    ?.use(HashUtils::calculateSha256)
            }.getOrNull() ?: return null
            "media_$hash.$extension"
        } else {
            val safeName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
                ?.takeIf { it.isNotBlank() }
                ?: "media"
            val nameWithExtension = if (safeName.endsWith(".$extension", ignoreCase = true)) {
                safeName
            } else {
                "$safeName.$extension"
            }
            "media_${timestamp}_${index}_$nameWithExtension"
        }
        val destFile = File(mediaDir, fileName)
        if (smartPointing && destFile.exists()) {
            return ImportedMedia(destFile.absolutePath, mimeType)
        }

        return runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { source ->
                destFile.outputStream().use { target -> source.copyTo(target) }
            }
            if (mimeType.startsWith("image/") && mimeType != "image/gif") {
                if (preferences.removeImageMetadataEnabled) {
                    stripImageMetadata(destFile)
                }
                compressImage(destFile, preferences.imageCompressionLevel.quality)
            }
            ImportedMedia(destFile.absolutePath, mimeType)
        }.getOrNull()
    }

    private fun resolveMimeType(context: Context, uri: Uri, fallbackMimeType: String): String {
        val resolved = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!resolved.isNullOrBlank()) return resolved
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
        val fromExtension = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        if (!fromExtension.isNullOrBlank()) return fromExtension
        return fallbackMimeType.takeIf { it.isNotBlank() && !it.endsWith("/*") } ?: "image/jpeg"
    }

    /**
     * Strips common sensitive EXIF metadata from an image file.
     */
    private fun stripImageMetadata(file: File) {
        runCatching {
            val exifInterface = ExifInterface(file.absolutePath)
            val tagsToRemove = arrayOf(
                ExifInterface.TAG_GPS_LATITUDE,
                ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_ALTITUDE,
                ExifInterface.TAG_GPS_TIMESTAMP,
                ExifInterface.TAG_GPS_DATESTAMP,
                ExifInterface.TAG_GPS_PROCESSING_METHOD,
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_DATETIME_DIGITIZED,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_SOFTWARE,
                ExifInterface.TAG_USER_COMMENT,
                ExifInterface.TAG_ARTIST,
                ExifInterface.TAG_COPYRIGHT,
                ExifInterface.TAG_CAMERA_OWNER_NAME,
                ExifInterface.TAG_BODY_SERIAL_NUMBER,
                ExifInterface.TAG_LENS_MAKE,
                ExifInterface.TAG_LENS_MODEL,
                ExifInterface.TAG_LENS_SERIAL_NUMBER
            )

            var changed = false
            tagsToRemove.forEach { tag ->
                if (exifInterface.getAttribute(tag) != null) {
                    exifInterface.setAttribute(tag, null)
                    changed = true
                }
            }

            if (changed) {
                exifInterface.saveAttributes()
            }
        }
    }

    /**
     * Compresses an image file to a specified quality.
     */
    private fun compressImage(file: File, quality: Int) {
        if (quality >= 100) return

        runCatching {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            bitmap.recycle()
        }
    }
}
