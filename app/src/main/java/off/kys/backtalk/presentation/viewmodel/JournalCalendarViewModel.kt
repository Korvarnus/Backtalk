package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.JournalCalendar
import off.kys.backtalk.domain.model.JournalCalendarMonth
import off.kys.backtalk.domain.model.JournalEntry
import off.kys.backtalk.domain.model.JournalHighlights
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.Thread
import off.kys.backtalk.domain.model.buildThread
import off.kys.backtalk.domain.repository.MessagesRepository
import off.kys.backtalk.presentation.state.calendar.JournalCalendarUiState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

class JournalCalendarViewModel(
    private val repository: MessagesRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val today: LocalDate = LocalDate.now(zone),
    private val firstDayOfWeek: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val mediaFallback: String = ""
) : ViewModel() {

    private val _state = MutableStateFlow(
        JournalCalendarUiState(
            today = today,
            visibleMonth = YearMonth.from(today),
            firstDayOfWeek = firstDayOfWeek,
            selectedDate = today
        )
    )
    val state = _state.asStateFlow()

    private var messages: List<MessageEntity> = emptyList()

    init {
        observeMessages()
    }

    private fun observeMessages() {
        viewModelScope.launch {
            repository.getAllMessages().collect { allMessages ->
                messages = allMessages
                withContext(computeDispatcher) {
                    val snapshot = _state.value
                    val month = calendarMonth(snapshot.visibleMonth)
                    val entries = entriesFor(snapshot.selectedDate)
                    val streaks = JournalHighlights.streaks(allMessages, snapshot.today, zone)
                    val onThisDay = JournalHighlights.onThisDay(
                        messages = allMessages,
                        today = snapshot.today,
                        zone = zone,
                        mediaFallback = mediaFallback
                    )
                    _state.update { latest ->
                        val updated = latest.copy(
                            isLoading = false,
                            currentStreak = streaks.current,
                            bestStreak = streaks.best,
                            onThisDay = onThisDay
                        )
                        if (latest.visibleMonth == snapshot.visibleMonth &&
                            latest.selectedDate == snapshot.selectedDate
                        ) {
                            updated.withMonth(month, snapshot.selectedDate, entries)
                        } else {
                            updated
                        }
                    }
                }
            }
        }
    }

    fun showPreviousMonth() {
        showMonth(_state.value.visibleMonth.minusMonths(1))
    }

    fun showNextMonth() {
        showMonth(_state.value.visibleMonth.plusMonths(1))
    }

    fun goToToday() {
        showMonth(YearMonth.from(today), selectedDate = today)
    }

    fun selectDate(date: LocalDate) {
        _state.update {
            it.copy(
                selectedDate = date,
                selectedEntries = entriesFor(date).toPersistentList()
            )
        }
    }

    private fun showMonth(month: YearMonth, selectedDate: LocalDate? = null) {
        val calendarMonth = calendarMonth(month)
        val entries = entriesFor(selectedDate)
        _state.update {
            it.withMonth(calendarMonth, selectedDate, entries).copy(visibleMonth = month)
        }
    }

    /**
     * Builds the full thread that contains [messageId], or null when the message is gone.
     */
    fun getThreadForMessage(messageId: MessageId): Thread? {
        val rootId = JournalCalendar.threadRootId(messages, messageId)
        val root = messages.firstOrNull { it.id == rootId } ?: return null
        return buildThread(root, messages)
    }

    private fun calendarMonth(month: YearMonth): JournalCalendarMonth =
        JournalCalendar.month(
            messages = messages,
            month = month,
            zone = zone,
            firstDayOfWeek = firstDayOfWeek
        )

    private fun entriesFor(date: LocalDate?): List<JournalEntry> =
        date?.let { JournalCalendar.entriesForDay(messages, it, zone) }.orEmpty()

    private fun JournalCalendarUiState.withMonth(
        calendarMonth: JournalCalendarMonth,
        selectedDate: LocalDate?,
        entries: List<JournalEntry>
    ): JournalCalendarUiState = copy(
        leadingEmptyCells = calendarMonth.leadingEmptyCells,
        days = calendarMonth.days.toPersistentList(),
        monthTotalMessages = calendarMonth.totalMessages,
        monthActiveDays = calendarMonth.activeDays,
        selectedDate = selectedDate,
        selectedEntries = entries.toPersistentList()
    )
}
