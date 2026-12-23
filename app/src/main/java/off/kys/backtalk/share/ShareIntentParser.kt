package off.kys.backtalk.share

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import off.kys.backtalk.domain.model.SharedContent

/**
 * Extracts text and image URIs from an Android share intent.
 */
object ShareIntentParser {

    /**
     * Returns the shared content, or null when the intent is not a share or carries nothing to save.
     */
    fun parse(intent: Intent?): SharedContent? {
        if (intent == null) return null
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) {
            return null
        }
        val type = intent.type.orEmpty()
        val isText = type.startsWith("text/")
        val isImage = type.startsWith("image/")
        if (!isText && !isImage) return null

        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
            ?.toString()
            ?.takeIf { it.isNotBlank() }
        val imageUris = if (isImage) extractImageUris(intent) else emptyList()
        if (text == null && imageUris.isEmpty()) return null

        return SharedContent(text = text, imageUris = imageUris)
    }

    private fun extractImageUris(intent: Intent): List<Uri> {
        val streamUris = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java
            ).orEmpty()
        } else {
            listOfNotNull(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            )
        }
        val clipUris = buildList {
            val clipData = intent.clipData
            if (clipData != null) {
                for (index in 0 until clipData.itemCount) {
                    clipData.getItemAt(index).uri?.let(::add)
                }
            }
        }
        return (streamUris + clipUris).distinct()
    }
}
