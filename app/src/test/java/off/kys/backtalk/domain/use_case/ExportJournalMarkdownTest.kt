package off.kys.backtalk.domain.use_case

import android.content.Context
import android.net.Uri
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.JournalExportOptions
import off.kys.backtalk.domain.model.JournalPersonaFilter
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.repository.BackupRepository
import off.kys.backtalk.domain.repository.MessagesRepository
import off.kys.backtalk.domain.repository.PersonaRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset

class ExportJournalMarkdownTest {

    private val messagesRepository: MessagesRepository = mockk()
    private val personaRepository: PersonaRepository = mockk()
    private val backupRepository: BackupRepository = mockk()
    private val context: Context = mockk(relaxed = true)
    private val uri: Uri = mockk()
    private val useCase = ExportJournalMarkdown(
        messagesRepository,
        personaRepository,
        backupRepository,
        context
    )

    private fun timestamp(day: Int): Long = LocalDate.of(2026, 6, day)
        .atTime(12, 0)
        .toInstant(ZoneOffset.UTC)
        .toEpochMilli()

    @Test
    fun `export writes formatted markdown to the selected uri`() = runBlocking {
        val message = MessageEntity(
            id = MessageId(1),
            text = "Hello #tag",
            timestamp = 1_000L,
            repliedToId = null
        )
        every { messagesRepository.getAllMessages() } returns flowOf(listOf(message))
        every { personaRepository.getAllPersonas() } returns flowOf(emptyList())
        every { context.getString(any()) } returns "Label"
        val written = slot<String>()
        coEvery { backupRepository.writeBackup(uri, capture(written)) } returns Result.success(Unit)

        val result = useCase(uri)

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) { backupRepository.writeBackup(uri, any<String>()) }
        assertTrue(written.captured.contains("Hello #tag"))
        assertTrue(written.captured.contains("**Label:** #tag"))
    }

    @Test
    fun `export applies date persona and media options`() = runBlocking {
        val included = MessageEntity(
            id = MessageId(1),
            text = "Keep me",
            timestamp = timestamp(20),
            repliedToId = null,
            mediaPath = "/storage/photo.jpg"
        )
        val oldMessage = MessageEntity(
            id = MessageId(2),
            text = "Old entry",
            timestamp = timestamp(1),
            repliedToId = null
        )
        val personaMessage = MessageEntity(
            id = MessageId(3),
            text = "Persona entry",
            timestamp = timestamp(21),
            repliedToId = null,
            personaId = "p1"
        )
        every { messagesRepository.getAllMessages() } returns
            flowOf(listOf(included, oldMessage, personaMessage))
        every { personaRepository.getAllPersonas() } returns flowOf(emptyList())
        every { context.getString(any()) } returns "Label"
        val written = slot<String>()
        coEvery { backupRepository.writeBackup(uri, capture(written)) } returns Result.success(Unit)

        val result = useCase(
            uri,
            JournalExportOptions(
                fromDate = LocalDate.of(2026, 6, 10),
                toDate = LocalDate.of(2026, 6, 25),
                personaFilter = JournalPersonaFilter.Self,
                includeMediaLinks = true
            )
        )

        assertTrue(result.isSuccess)
        assertTrue(written.captured.contains("Keep me"))
        assertTrue(written.captured.contains("file:/storage/photo.jpg"))
        assertFalse(written.captured.contains("Old entry"))
        assertFalse(written.captured.contains("Persona entry"))
    }

    @Test
    fun `thread export uses the thread title and only includes that thread`() = runBlocking {
        val root = MessageEntity(
            id = MessageId(1),
            text = "Thread root",
            timestamp = timestamp(14),
            repliedToId = null
        )
        val reply = MessageEntity(
            id = MessageId(2),
            text = "Thread reply",
            timestamp = timestamp(15),
            repliedToId = MessageId(1)
        )
        val other = MessageEntity(
            id = MessageId(3),
            text = "Other thread",
            timestamp = timestamp(15),
            repliedToId = null
        )
        every { messagesRepository.getAllMessages() } returns flowOf(listOf(root, reply, other))
        every { personaRepository.getAllPersonas() } returns flowOf(emptyList())
        every { context.getString(any()) } answers {
            when (firstArg<Int>()) {
                R.string.journal_export_thread_title -> "Thread"
                R.string.journal_export_title -> "Journal"
                else -> "Label"
            }
        }
        val written = slot<String>()
        coEvery { backupRepository.writeBackup(uri, capture(written)) } returns Result.success(Unit)

        val result = useCase(uri, JournalExportOptions(threadRootId = MessageId(1)))

        assertTrue(result.isSuccess)
        assertTrue(written.captured.startsWith("# Thread"))
        assertTrue(written.captured.contains("Thread root"))
        assertTrue(written.captured.contains("Thread reply"))
        assertFalse(written.captured.contains("Other thread"))
    }

    @Test
    fun `thread export writes an empty note when the root message no longer exists`() = runBlocking {
        every { messagesRepository.getAllMessages() } returns flowOf(emptyList())
        every { personaRepository.getAllPersonas() } returns flowOf(emptyList())
        every { context.getString(any()) } returns "Label"
        val written = slot<String>()
        coEvery { backupRepository.writeBackup(uri, capture(written)) } returns Result.success(Unit)

        val result = useCase(uri, JournalExportOptions(threadRootId = MessageId(99)))

        assertTrue(result.isSuccess)
        assertTrue(written.captured.contains("_Label_"))
    }

    @Test
    fun `export fails when the file cannot be written`() = runBlocking {
        every { messagesRepository.getAllMessages() } returns flowOf(emptyList())
        every { personaRepository.getAllPersonas() } returns flowOf(emptyList())
        every { context.getString(any()) } returns "Label"
        coEvery { backupRepository.writeBackup(uri, any<String>()) } returns
            Result.failure(IOException("disk full"))

        val result = useCase(uri)

        assertTrue(result.isFailure)
    }
}
