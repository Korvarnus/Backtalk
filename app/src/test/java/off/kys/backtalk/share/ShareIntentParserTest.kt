package off.kys.backtalk.share

import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ShareIntentParserTest {

    private val imageUri = Uri.parse("content://com.example.provider/images/1")
    private val secondImageUri = Uri.parse("content://com.example.provider/images/2")

    @Test
    fun `parses shared plain text and keeps its spacing`() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "  hello world  ")
        }

        val content = ShareIntentParser.parse(intent)

        assertEquals("  hello world  ", content?.text)
        assertEquals(emptyList<Uri>(), content?.imageUris)
    }

    @Test
    fun `parses a single shared image with caption`() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            putExtra(Intent.EXTRA_TEXT, "caption")
        }

        val content = ShareIntentParser.parse(intent)

        assertEquals("caption", content?.text)
        assertEquals(listOf(imageUri), content?.imageUris)
    }

    @Test
    fun `parses multiple shared images`() {
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(imageUri, secondImageUri))
        }

        val content = ShareIntentParser.parse(intent)

        assertNull(content?.text)
        assertEquals(listOf(imageUri, secondImageUri), content?.imageUris)
    }

    @Test
    fun `reads image uris from clip data when stream extra is missing`() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            clipData = ClipData.newRawUri("shared image", imageUri)
        }

        assertEquals(listOf(imageUri), ShareIntentParser.parse(intent)?.imageUris)
    }

    @Test
    fun `returns null for non share intents and blank content`() {
        assertNull(ShareIntentParser.parse(null))
        assertNull(
            ShareIntentParser.parse(
                Intent(Intent.ACTION_VIEW).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "hello")
                }
            )
        )
        assertNull(
            ShareIntentParser.parse(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "   ")
                }
            )
        )
        assertNull(
            ShareIntentParser.parse(
                Intent(Intent.ACTION_SEND).apply { type = "image/png" }
            )
        )
    }
}
