package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.domain.repository.PersonaRepository
import off.kys.backtalk.domain.use_case.CancelScheduledMessage
import off.kys.backtalk.domain.use_case.GetAllScheduledMessages
import off.kys.backtalk.domain.use_case.ScheduleMessageUseCase
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val getAllScheduledMessages: GetAllScheduledMessages = mockk(relaxed = true)
    private val scheduleMessage: ScheduleMessageUseCase = mockk(relaxed = true)
    private val cancelScheduledMessage: CancelScheduledMessage = mockk(relaxed = true)
    private val useCases: MessagesUseCases = mockk(relaxed = true) {
        every { getAllScheduledMessages } returns this@RemindersViewModelTest.getAllScheduledMessages
        every { scheduleMessage } returns this@RemindersViewModelTest.scheduleMessage
        every { cancelScheduledMessage } returns this@RemindersViewModelTest.cancelScheduledMessage
    }
    private val personaRepository: PersonaRepository = mockk(relaxed = true)
    private val preferences: BacktalkPreferences = mockk(relaxed = true)
    private lateinit var viewModel: RemindersViewModel

    private val ali = PersonaEntity(id = "p1", name = "Ali", handle = "ali", createdAt = 1)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private fun reminder(id: Long, scheduledTimestamp: Long) = ScheduledMessageEntity(
        id = MessageId(id),
        text = "Reminder $id",
        creationTimestamp = 1,
        scheduledTimestamp = scheduledTimestamp
    )

    private fun createViewModel(
        reminders: List<ScheduledMessageEntity> = emptyList(),
        personas: List<PersonaEntity> = emptyList(),
        savedActivePersonaId: String? = null
    ): RemindersViewModel {
        every { getAllScheduledMessages() } returns flowOf(reminders)
        every { personaRepository.getAllPersonas() } returns flowOf(personas)
        every { preferences.activePersonaId } returns savedActivePersonaId
        viewModel = RemindersViewModel(useCases, personaRepository, preferences)
        return viewModel
    }

    @Test
    fun `loads sorted reminders, personas and the shared active persona`() {
        createViewModel(
            reminders = listOf(reminder(2, 2_000), reminder(1, 1_000)),
            personas = listOf(ali),
            savedActivePersonaId = ali.id
        )

        val state = viewModel.state.value
        assertEquals(listOf(MessageId(1), MessageId(2)), state.reminders.map { it.id })
        assertEquals(listOf(ali), state.personas)
        assertEquals(ali.id, state.activePersonaId)
        assertFalse(state.isLoading)
    }

    @Test
    fun `missing saved active persona falls back to the default self`() {
        createViewModel(
            personas = listOf(ali),
            savedActivePersonaId = "deleted-persona"
        )

        assertNull(viewModel.state.value.activePersonaId)
    }

    @Test
    fun `selecting a persona updates the shared preference and state`() {
        createViewModel(personas = listOf(ali))

        viewModel.selectPersona(ali.id)
        verify { preferences.activePersonaId = ali.id }
        assertEquals(ali.id, viewModel.state.value.activePersonaId)

        viewModel.selectPersona(null)
        verify { preferences.activePersonaId = null }
        assertNull(viewModel.state.value.activePersonaId)
    }

    @Test
    fun `addReminder trims text and passes the selected persona to the use case`() {
        createViewModel()

        viewModel.addReminder("  Buy milk  ", 5_000L, ali.id)

        coVerify(exactly = 1) {
            scheduleMessage.invoke(
                text = "Buy milk",
                scheduledTime = 5_000L,
                repliedToId = null,
                personaId = ali.id,
                repeatFrequency = null
            )
        }
    }

    @Test
    fun `addReminder passes the selected repeat frequency`() {
        createViewModel()

        viewModel.addReminder("Daily note", 6_000L, null, ReminderRepeat.DAILY)

        coVerify(exactly = 1) {
            scheduleMessage.invoke(
                text = "Daily note",
                scheduledTime = 6_000L,
                repliedToId = null,
                personaId = null,
                repeatFrequency = ReminderRepeat.DAILY
            )
        }
    }

    @Test
    fun `addReminder ignores blank text`() {
        createViewModel()

        viewModel.addReminder("   ", 5_000L, ali.id)

        coVerify(exactly = 0) {
            scheduleMessage.invoke(any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `cancelReminder forwards the id to the cancel use case`() {
        createViewModel()

        viewModel.cancelReminder(MessageId(7))

        coVerify(exactly = 1) { cancelScheduledMessage.invoke(MessageId(7)) }
    }
}
