package off.kys.backtalk.domain.use_case

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.SharedContent
import off.kys.backtalk.domain.repository.MessagesRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SaveSharedContentTest {

    private lateinit var context: Context
    private lateinit var preferences: BacktalkPreferences
    private lateinit var repository: MessagesRepository
    private lateinit var useCase: SaveSharedContent
    private val inserted = mutableListOf<MessageEntity>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        preferences = BacktalkPreferences(context)
        preferences.clearAll()
        inserted.clear()
        repository = mockk(relaxed = true)
        coEvery { repository.insertMessage(any()) } answers {
            inserted += firstArg<MessageEntity>()
        }
        useCase = SaveSharedContent(repository, preferences, context)
    }

    @After
    fun tearDown() {
        File(context.filesDir, "media").deleteRecursively()
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun sourceUri(name: String, bytes: ByteArray = "image-bytes".toByteArray()): Uri {
        val file = File(context.cacheDir, name)
        file.writeBytes(bytes)
        return Uri.fromFile(file)
    }

    @Test
    fun `text is saved with the active persona and keeps spacing by default`() = runBlocking {
        preferences.activePersonaId = "p1"

        val result = useCase(SharedContent(text = "  hello  ", imageUris = emptyList()))

        assertEquals(1, result.getOrThrow())
        val message = inserted.single()
        assertEquals("  hello  ", message.text)
        assertEquals("p1", message.personaId)
        assertTrue(message.mediaPaths.isNullOrEmpty())
    }

    @Test
    fun `shared text follows the trim preference`() = runBlocking {
        preferences.trimMessagesEnabled = true

        val result = useCase(SharedContent(text = "  hello  ", imageUris = emptyList()))

        assertEquals(1, result.getOrThrow())
        assertEquals("hello", inserted.single().text)
    }

    @Test
    fun `shared image is copied to app media storage`() = runBlocking {
        preferences.activePersonaId = "p2"
        val uri = sourceUri("photo.png", "png-data".toByteArray())

        val result = useCase(SharedContent(text = null, imageUris = listOf(uri)))

        assertEquals(1, result.getOrThrow())
        val message = inserted.single()
        val path = message.mediaPaths?.single() ?: error("missing media path")
        assertEquals("p2", message.personaId)
        assertEquals("image/png", message.mediaType)
        assertEquals("", message.text)
        assertTrue(path.startsWith(File(context.filesDir, "media").absolutePath))
        assertEquals("png-data", File(path).readText())
    }

    @Test
    fun `more than four images are split into messages with the caption on the last one`() = runBlocking {
        val uris = (1..5).map { index ->
            sourceUri("photo$index.png", "data-$index".toByteArray())
        }

        val result = useCase(SharedContent(text = "caption", imageUris = uris))

        assertEquals(2, result.getOrThrow())
        assertEquals(2, inserted.size)
        val first = inserted[0]
        val second = inserted[1]
        assertEquals(4, first.mediaPaths?.size)
        assertEquals("", first.text)
        assertEquals(1, second.mediaPaths?.size)
        assertEquals("caption", second.text)
        assertTrue(second.timestamp > first.timestamp)
        assertTrue(inserted.flatMap { it.mediaPaths.orEmpty() }.all { File(it).exists() })
    }

    @Test
    fun `smart image pointing reuses the same file for identical images`() = runBlocking {
        preferences.smartImagePointingEnabled = true
        val first = sourceUri("first.png", "same-bytes".toByteArray())
        val second = sourceUri("second.png", "same-bytes".toByteArray())

        val result = useCase(SharedContent(text = null, imageUris = listOf(first, second)))

        assertEquals(1, result.getOrThrow())
        val paths = inserted.single().mediaPaths.orEmpty()
        assertEquals(2, paths.size)
        assertEquals(paths.first(), paths.last())
        assertEquals(1, File(context.filesDir, "media").listFiles()?.size)
    }

    @Test
    fun `unreadable image without text fails and saves nothing`() = runBlocking {
        val missing = Uri.parse("file:///does/not/exist/photo.png")

        val result = useCase(SharedContent(text = null, imageUris = listOf(missing)))

        assertTrue(result.isFailure)
        assertTrue(inserted.isEmpty())
    }

    @Test
    fun `blank content saves nothing`() = runBlocking {
        val result = useCase(SharedContent(text = "   ", imageUris = emptyList()))

        assertEquals(0, result.getOrThrow())
        assertTrue(inserted.isEmpty())
        assertFalse(File(context.filesDir, "media").exists())
    }
}
