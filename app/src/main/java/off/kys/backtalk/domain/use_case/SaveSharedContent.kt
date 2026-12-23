package off.kys.backtalk.domain.use_case

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.SharedContent
import off.kys.backtalk.domain.repository.MessagesRepository
import off.kys.backtalk.util.HashUtils
import off.kys.backtalk.util.MediaUtils
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Saves text and images shared from other apps as journal messages.
 */
class SaveSharedContent(
    private val messagesRepository: MessagesRepository,
    private val preferences: BacktalkPreferences,
    private val context: Context
) {

    /**
     * Saves [content] and returns the number of inserted messages.
     */
    suspend operator fun invoke(content: SharedContent): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val text = content.text
                ?.takeIf { it.isNotBlank() }
                ?.let { if (preferences.trimMessagesEnabled) it.trim() else it }
            if (text == null && content.imageUris.isEmpty()) return@runCatching 0

            val now = System.currentTimeMillis()
            val personaId = preferences.activePersonaId
            val messages = mutableListOf<MessageEntity>()

            val images = content.imageUris.mapIndexedNotNull { index, uri ->
                saveImage(uri, index, now)
            }
            if (images.isEmpty() && text == null) {
                throw IOException("Could not read shared image")
            }

            if (images.isNotEmpty()) {
                val chunks = images.chunked(MAX_IMAGES_PER_MESSAGE)
                chunks.forEachIndexed { index, chunk ->
                    messages += MessageEntity(
                        id = MessageId.generate(),
                        text = if (index == chunks.lastIndex) text.orEmpty() else "",
                        timestamp = now + index,
                        repliedToId = null,
                        mediaPaths = chunk.map { it.path },
                        mediaType = chunk.first().mimeType,
                        personaId = personaId
                    )
                }
            }

            if (images.isEmpty() && text != null) {
                messages += MessageEntity(
                    id = MessageId.generate(),
                    text = text,
                    timestamp = now,
                    repliedToId = null,
                    personaId = personaId
                )
            }

            messages.forEach { messagesRepository.insertMessage(it) }
            messages.size
        }
    }

    private fun saveImage(uri: Uri, index: Int, timestamp: Long): SavedImage? {
        val mimeType = resolveMimeType(uri)
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "jpg"
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val smartPointing = preferences.smartImagePointingEnabled
        val fileName = if (smartPointing) {
            val hash = openStream(uri)?.use(HashUtils::calculateSha256) ?: return null
            "media_$hash.$extension"
        } else {
            val safeName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
                ?.takeIf { it.isNotBlank() }
                ?: "shared"
            val nameWithExtension = if (safeName.endsWith(".$extension", ignoreCase = true)) {
                safeName
            } else {
                "$safeName.$extension"
            }
            "media_${timestamp}_${index}_$nameWithExtension"
        }
        val destFile = File(mediaDir, fileName)

        if (!(smartPointing && destFile.exists())) {
            val input = openStream(uri) ?: return null
            input.use { source ->
                destFile.outputStream().use { target -> source.copyTo(target) }
            }
            if (preferences.removeImageMetadataEnabled &&
                mimeType.startsWith("image/") &&
                mimeType != "image/gif"
            ) {
                MediaUtils.stripImageMetadata(destFile)
            }
            if (mimeType.startsWith("image/") && mimeType != "image/gif") {
                MediaUtils.compressImage(destFile, preferences.imageCompressionLevel.quality)
            }
        }
        return SavedImage(destFile.absolutePath, mimeType)
    }

    private fun openStream(uri: Uri): InputStream? =
        runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()

    private fun resolveMimeType(uri: Uri): String {
        val resolved = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!resolved.isNullOrBlank()) return resolved
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "image/jpeg"
    }

    private data class SavedImage(val path: String, val mimeType: String)

    private companion object {
        const val MAX_IMAGES_PER_MESSAGE = 4
    }
}
