package off.kys.backtalk.domain.use_case

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.SharedContent
import off.kys.backtalk.domain.repository.MessagesRepository
import off.kys.backtalk.util.MediaUtils
import java.io.IOException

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
                MediaUtils.importMedia(
                    context = context,
                    uri = uri,
                    preferences = preferences,
                    index = index,
                    timestamp = now
                )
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

    private companion object {
        const val MAX_IMAGES_PER_MESSAGE = 4
    }
}
