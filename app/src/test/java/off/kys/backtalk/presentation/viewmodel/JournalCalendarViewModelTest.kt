package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.repository.MessagesRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class JournalCalendarViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val repository: MessagesRepository = mockk()
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 6, 15)
    private lateinit var viewModel: JournalCalendarViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private fun message(
        id: Long,
        date: LocalDate,
        hour: Int = 12,
        text: String = "message $id",
        editedText: String? = null,
        parent: Long? = null
    ) = MessageEntity(
        id = MessageId(id),
        text = text,
        timestamp = date.atTime(hour, 0).toInstant(zone).toEpochMilli(),
        repliedToId = parent?.let(::MessageId),
        editedText = editedText
    )

    private fun createViewModel(
        messages: List<MessageEntity>,
        mediaFallback: String = "Media",
        flow: Flow<List<MessageEntity>> = flowOf(messages),
        computeDispatcher: CoroutineDispatcher = testDispatcher
    ): JournalCalendarViewModel {
        every { repository.getAllMessages() } returns flow
        viewModel = JournalCalendarViewModel(
            repository = repository,
            zone = zone,
            today = today,
            firstDayOfWeek = DayOfWeek.MONDAY,
            computeDispatcher = computeDispatcher,
            mediaFallback = mediaFallback
        )
        testDispatcher.scheduler.advanceUntilIdle()
        return viewModel
    }

    @Test
    fun `initially loads the current month and selects today`() {
        createViewModel(
            listOf(
                message(1, today, hour = 9, text = "first"),
                message(2, today, hour = 20, text = "second"),
                message(3, LocalDate.of(2026, 6, 10), text = "earlier"),
                message(4, LocalDate.of(2026, 5, 31), text = "last month")
            )
        )

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(YearMonth.of(2026, 6), state.visibleMonth)
        assertEquals(30, state.days.size)
        assertEquals(2, state.days.first { it.date == today }.messageCount)
        assertEquals(3, state.monthTotalMessages)
        assertEquals(2, state.monthActiveDays)
        assertEquals(today, state.selectedDate)
        assertEquals(listOf("first", "second"), state.selectedEntries.map { it.text })
    }

    @Test
    fun `month navigation updates days and clears the selected day`() {
        createViewModel(
            listOf(
                message(1, LocalDate.of(2026, 5, 31), text = "may"),
                message(2, today, text = "june")
            )
        )

        viewModel.showPreviousMonth()
        var state = viewModel.state.value
        assertEquals(YearMonth.of(2026, 5), state.visibleMonth)
        assertEquals(31, state.days.size)
        assertEquals(1, state.monthTotalMessages)
        assertEquals(1, state.monthActiveDays)
        assertNull(state.selectedDate)
        assertTrue(state.selectedEntries.isEmpty())

        viewModel.showNextMonth()
        viewModel.showNextMonth()
        state = viewModel.state.value
        assertEquals(YearMonth.of(2026, 7), state.visibleMonth)
        assertEquals(0, state.monthTotalMessages)
        assertEquals(0, state.monthActiveDays)
    }

    @Test
    fun `selecting a day loads its entries`() {
        createViewModel(
            listOf(
                message(1, LocalDate.of(2026, 6, 10), text = "selected"),
                message(2, LocalDate.of(2026, 6, 10), text = "edited", editedText = "changed"),
                message(3, today, text = "today")
            )
        )

        viewModel.selectDate(LocalDate.of(2026, 6, 10))

        var state = viewModel.state.value
        assertEquals(LocalDate.of(2026, 6, 10), state.selectedDate)
        assertEquals(listOf("selected", "changed"), state.selectedEntries.map { it.text })

        viewModel.selectDate(LocalDate.of(2026, 6, 11))
        state = viewModel.state.value
        assertEquals(LocalDate.of(2026, 6, 11), state.selectedDate)
        assertTrue(state.selectedEntries.isEmpty())
    }

    @Test
    fun `go to today returns to the current month and selects today`() {
        createViewModel(
            listOf(
                message(1, today, text = "today entry"),
                message(2, LocalDate.of(2026, 6, 2), text = "other")
            )
        )
        viewModel.showPreviousMonth()

        viewModel.goToToday()

        val state = viewModel.state.value
        assertEquals(YearMonth.of(2026, 6), state.visibleMonth)
        assertEquals(today, state.selectedDate)
        assertEquals(listOf("today entry"), state.selectedEntries.map { it.text })
    }

    @Test
    fun `get thread for a reply returns the whole conversation`() {
        createViewModel(
            listOf(
                message(1, LocalDate.of(2026, 6, 1), text = "root"),
                message(2, LocalDate.of(2026, 6, 2), text = "reply", parent = 1),
                message(3, LocalDate.of(2026, 6, 3), text = "nested reply", parent = 2)
            )
        )

        val thread = viewModel.getThreadForMessage(MessageId(3))

        assertEquals(MessageId(1), thread?.root?.id)
        assertEquals(listOf(MessageId(2), MessageId(3)), thread?.replies?.map { it.id })
        assertNull(viewModel.getThreadForMessage(MessageId(99)))
    }

    @Test
    fun `loads streaks and on this day highlights`() {
        val lastYear = today.minusYears(1)
        createViewModel(
            listOf(
                message(1, today, text = "today"),
                message(2, today.minusDays(1), text = "yesterday"),
                message(3, today.minusDays(2), text = "two days ago"),
                message(4, today.minusDays(20), text = "old run 1"),
                message(5, today.minusDays(19), text = "old run 2"),
                message(6, today.minusDays(18), text = "old run 3"),
                message(7, today.minusDays(17), text = "old run 4"),
                message(10, lastYear, hour = 8, text = "old first"),
                message(11, lastYear, hour = 9, text = "old edited", editedText = "old edited updated"),
                message(12, lastYear, hour = 10, text = "   "),
                message(13, lastYear, hour = 11, text = "fourth")
            )
        )

        val state = viewModel.state.value
        assertEquals(3, state.currentStreak)
        assertEquals(4, state.bestStreak)
        assertEquals(4, state.onThisDay.messageCount)
        assertEquals(
            listOf("fourth", "Media", "old edited updated"),
            state.onThisDay.items.map { it.preview }
        )
    }

    @Test
    fun `month navigation keeps streak and on this day highlights`() {
        createViewModel(
            listOf(
                message(1, today, text = "today"),
                message(2, today.minusYears(1), text = "last year")
            )
        )

        viewModel.showPreviousMonth()

        val state = viewModel.state.value
        assertEquals(YearMonth.of(2026, 5), state.visibleMonth)
        assertEquals(1, state.currentStreak)
        assertEquals(1, state.bestStreak)
        assertEquals(1, state.onThisDay.messageCount)
        assertEquals(listOf("last year"), state.onThisDay.items.map { it.preview })
    }

    @Test
    fun `calendar refreshes when the journal changes`() {
        val messages = MutableStateFlow(
            listOf(message(1, today, text = "first"))
        )
        createViewModel(messages = emptyList(), flow = messages)
        assertEquals(1, viewModel.state.value.selectedEntries.size)

        messages.value = listOf(
            message(1, today, text = "first"),
            message(2, today, text = "second")
        )
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(2, state.selectedEntries.size)
        assertEquals(2, state.days.first { it.date == today }.messageCount)
    }

    @Test
    fun `stale refresh does not overwrite the month after navigation`() {
        val messages = MutableStateFlow(
            listOf(
                message(1, today, text = "june old"),
                message(2, LocalDate.of(2026, 5, 31), text = "may old")
            )
        )
        createViewModel(
            messages = messages.value,
            flow = messages,
            computeDispatcher = StandardTestDispatcher(testDispatcher.scheduler)
        )
        testDispatcher.scheduler.advanceUntilIdle()

        // Queue a refresh while June 15 is selected, then leave June before it finishes.
        messages.value = listOf(
            message(1, today, text = "june new"),
            message(2, LocalDate.of(2026, 5, 31), text = "may new")
        )
        viewModel.showPreviousMonth()
        assertEquals(YearMonth.of(2026, 5), viewModel.state.value.visibleMonth)

        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(YearMonth.of(2026, 5), state.visibleMonth)
        assertEquals(31, state.days.size)
        assertEquals(1, state.monthTotalMessages)
        assertEquals(1, state.monthActiveDays)
        assertNull(state.selectedDate)
        assertTrue(state.selectedEntries.isEmpty())
    }

    @Test
    fun `stale refresh does not overwrite entries after selecting another day`() {
        val messages = MutableStateFlow(
            listOf(
                message(1, today, text = "june 15 old"),
                message(2, LocalDate.of(2026, 6, 10), text = "june 10 old")
            )
        )
        createViewModel(
            messages = messages.value,
            flow = messages,
            computeDispatcher = StandardTestDispatcher(testDispatcher.scheduler)
        )
        testDispatcher.scheduler.advanceUntilIdle()

        // Queue a refresh while today is selected, then select June 10 before it finishes.
        messages.value = listOf(
            message(1, today, text = "june 15 new"),
            message(2, LocalDate.of(2026, 6, 10), text = "june 10 new")
        )
        viewModel.selectDate(LocalDate.of(2026, 6, 10))
        assertEquals(listOf("june 10 new"), viewModel.state.value.selectedEntries.map { it.text })

        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(YearMonth.of(2026, 6), state.visibleMonth)
        assertEquals(30, state.days.size)
        assertEquals(LocalDate.of(2026, 6, 10), state.selectedDate)
        assertEquals(listOf("june 10 new"), state.selectedEntries.map { it.text })
    }

    @Test
    fun `empty journal still builds a full month`() {
        createViewModel(emptyList())

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(30, state.days.size)
        assertEquals(0, state.monthTotalMessages)
        assertEquals(0, state.monthActiveDays)
        assertTrue(state.selectedEntries.isEmpty())
    }
}
