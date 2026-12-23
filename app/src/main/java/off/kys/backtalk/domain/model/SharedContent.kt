package off.kys.backtalk.domain.model

import android.net.Uri

/**
 * Text and image attachments received from an external share intent.
 *
 * @property text Shared text, or a caption when images are shared with text.
 * @property imageUris Image URIs shared by the external app.
 */
data class SharedContent(
    val text: String?,
    val imageUris: List<Uri>
)
