package off.kys.backtalk.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import off.kys.backtalk.common.ThreadSort
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.domain.model.JournalExportOptions
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.repository.PersonaRepository
import off.kys.backtalk.domain.use_case.ExportJournalMarkdown
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.presentation.state.threads.ThreadPersonaFilter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThreadsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var viewModel: ThreadsViewModel
    private val useCases: MessagesUseCases = mockk(relaxed = true)
    private val personaRepository: PersonaRepository = mockk(relaxed = true)
    private val preferences: BacktalkPreferences = mockk(relaxed = true)
    private val exportJournal: ExportJournalMarkdown = mockk(relaxed = true)

    private val hourMillis = 60 * 60 * 1000L

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        testDispatcher.scheduler.advanceUntilIdle()
        Dispatchers.resetMain()
    }

    private fun message(
        id: Long,
        timestamp: Long,
        text: String = "message $id",
        parent: Long? = null,
        personaId: String? = null
    ) = MessageEntity(
        id = MessageId(id),
        text = text,
        timestamp = timestamp,
        repliedToId = parent?.let { MessageId(it) },
        personaId = personaId
    )

    private fun createViewModel(
        messages: List<MessageEntity>,
        personas: List<PersonaEntity> = emptyList(),
        savedSort: ThreadSort = ThreadSort.NEWEST,
        savedFilter: String? = null,
        savedQuery: String? = ""
    ): ThreadsViewModel {
        every { preferences.threadsSort } returns savedSort
        every { preferences.threadsPersonaFilter } returns savedFilter
        every { preferences.threadsQuery } returns savedQuery
        every { preferences.activePersonaId } returns null
        every { useCases.getAllMessages() } returns flowOf(messages)
        every { personaRepository.getAllPersonas() } returns flowOf(personas)

        viewModel = ThreadsViewModel(
            useCases,
            personaRepository,
            preferences,
            exportJournal,
            testDispatcher
        )
        testDispatcher.scheduler.advanceUntilIdle()

        val expectedRoots = messages.count { message ->
            message.repliedToId == null || messages.none { it.id == message.repliedToId }
        }
        assertEquals(expectedRoots, viewModel.uiState.value.allThreads.size)
        return viewModel
    }

    @Test
    fun `newest sort orders threads by root timestamp descending`() {
        createViewModel(
            listOf(
                message(1, 1_000),
                message(2, 2_000)
            )
        )

        assertEquals(
            listOf(MessageId(2), MessageId(1)),
            viewModel.uiState.value.threads.map { it.root.id }
        )
    }

    @Test
    fun `popular sort favors recent activity over an old thread with more replies`() {
        val now = System.currentTimeMillis()
        val tenDaysAgo = now - 10 * 24 * hourMillis

        createViewModel(
            messages = listOf(
                message(1, tenDaysAgo, "old root"),
                message(11, tenDaysAgo, "old reply", parent = 1),
                message(2, now - hourMillis, "fresh root")
            ),
            savedSort = ThreadSort.POPULAR
        )

        assertEquals(
            listOf(MessageId(2), MessageId(1)),
            viewModel.uiState.value.threads.map { it.root.id }
        )
    }

    @Test
    fun `popular sort ranks more replies higher at the same activity time`() {
        val now = System.currentTimeMillis()
        val timestamp = now - hourMillis

        createViewModel(
            messages = listOf(
                message(1, timestamp, "quiet root"),
                message(2, timestamp, "popular root"),
                message(21, timestamp, "reply", parent = 2),
                message(22, timestamp, "reply", parent = 2),
                message(23, timestamp, "reply", parent = 2)
            ),
            savedSort = ThreadSort.POPULAR
        )

        assertEquals(
            listOf(MessageId(2), MessageId(1)),
            viewModel.uiState.value.threads.map { it.root.id }
        )
    }

    @Test
    fun `saved filters are restored when the view model is created`() {
        val ali = PersonaEntity(id = "p1", name = "Ali", handle = "ali", createdAt = 1)
        val ayse = PersonaEntity(id = "p2", name = "Ayse", handle = "ayse", createdAt = 2)

        createViewModel(
            messages = listOf(
                message(1, 1_000, "hello #gunluk", personaId = ali.id),
                message(2, 2_000, "other post", personaId = ayse.id)
            ),
            personas = listOf(ali, ayse),
            savedSort = ThreadSort.NEWEST,
            savedFilter = "persona:p1",
            savedQuery = "hello"
        )

        val state = viewModel.uiState.value
        assertEquals(ThreadSort.NEWEST, state.sort)
        assertEquals(ThreadPersonaFilter.Persona("p1"), state.personaFilter)
        assertEquals("hello", state.query)
        assertEquals(2, state.allThreads.size)
        assertEquals(listOf(MessageId(1)), state.threads.map { it.root.id })
    }

    @Test
    fun `changing filters updates the feed and saves preferences`() {
        val ali = PersonaEntity(id = "p1", name = "Ali", handle = "ali", createdAt = 1)
        createViewModel(
            messages = listOf(
                message(1, 1_000, "tag first", personaId = ali.id),
                message(2, 2_000, "tag second")
            ),
            personas = listOf(ali)
        )

        viewModel.setSort(ThreadSort.POPULAR)
        viewModel.setPersonaFilter(ThreadPersonaFilter.Self)
        viewModel.setQuery("tag")

        verify { preferences.threadsSort = ThreadSort.POPULAR }
        verify { preferences.threadsPersonaFilter = "self" }
        verify { preferences.threadsQuery = "tag" }

        val state = viewModel.uiState.value
        assertEquals(ThreadSort.POPULAR, state.sort)
        assertEquals(ThreadPersonaFilter.Self, state.personaFilter)
        assertEquals("tag", state.query)
        assertEquals(listOf(MessageId(2)), state.threads.map { it.root.id })
    }

    @Test
    fun `missing saved persona filter falls back to all and is cleared in preferences`() {
        val ali = PersonaEntity(id = "p1", name = "Ali", handle = "ali", createdAt = 1)
        createViewModel(
            messages = listOf(message(1, 1_000, personaId = ali.id)),
            personas = listOf(ali),
            savedFilter = "persona:missing"
        )

        assertEquals(ThreadPersonaFilter.All, viewModel.uiState.value.personaFilter)
        verify { preferences.threadsPersonaFilter = "all" }
        assertEquals(listOf(MessageId(1)), viewModel.uiState.value.threads.map { it.root.id })
    }

    @Test
    fun `query matches text and hashtags in roots and replies`() {
        createViewModel(
            messages = listOf(
                message(1, 1_000, "Günlük #yaz"),
                message(2, 2_000, "hello"),
                message(3, 3_000, "needle #özel", parent = 2)
            )
        )

        viewModel.setQuery("#ÖZEL")
        assertEquals(listOf(MessageId(2)), viewModel.uiState.value.threads.map { it.root.id })

        viewModel.setQuery("günlük")
        assertEquals(listOf(MessageId(1)), viewModel.uiState.value.threads.map { it.root.id })
    }

    @Test
    fun `hashtags are collected from roots and replies and chips toggle the query`() {
        createViewModel(
            messages = listOf(
                message(1, 1_000, "Günlük #yaz #Günlük"),
                message(2, 2_000, "hello"),
                message(3, 3_000, "reply #özel", parent = 2)
            )
        )

        assertEquals(listOf("Günlük", "yaz", "özel"), viewModel.uiState.value.hashtags)

        viewModel.selectHashtag("özel")
        assertEquals("#özel", viewModel.uiState.value.query)
        assertEquals(listOf(MessageId(2)), viewModel.uiState.value.threads.map { it.root.id })

        viewModel.selectHashtag("özel")
        assertEquals("", viewModel.uiState.value.query)
        assertEquals(2, viewModel.uiState.value.threads.size)
    }

    @Test
    fun `export thread forwards only the thread and media option`() = runBlocking {
        createViewModel(
            messages = listOf(
                message(1, 1_000, "root"),
                message(2, 2_000, "reply", parent = 1),
                message(3, 3_000, "other")
            )
        )
        val uri: Uri = mockk()
        coEvery { exportJournal(uri, any()) } returns Result.success(Unit)
        val thread = viewModel.uiState.value.allThreads.single { it.root.id == MessageId(1) }

        val result = viewModel.exportThread(uri, thread, includeMediaLinks = true)

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) {
            exportJournal(
                uri,
                JournalExportOptions(threadRootId = MessageId(1), includeMediaLinks = true)
            )
        }
    }

    @Test
    fun `hashtag selection respects the active persona filter`() {
        val ali = PersonaEntity(id = "p1", name = "Ali", handle = "ali", createdAt = 1)
        createViewModel(
            messages = listOf(
                message(1, 1_000, "tag #yaz", personaId = ali.id),
                message(2, 2_000, "tag #yaz")
            ),
            personas = listOf(ali)
        )

        viewModel.setPersonaFilter(ThreadPersonaFilter.Persona(ali.id))
        viewModel.selectHashtag("yaz")

        assertEquals("#yaz", viewModel.uiState.value.query)
        assertEquals(listOf(MessageId(1)), viewModel.uiState.value.threads.map { it.root.id })
    }
}
