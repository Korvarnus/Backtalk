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
                    val current = _state.value
                    val calendarMonth = JournalCalendar.month(
                        messages = allMessages,
                        month = current.visibleMonth,
                        zone = zone,
                        firstDayOfWeek = firstDayOfWeek
                    )
                    val entries = current.selectedDate?.let {
                        JournalCalendar.entriesForDay(allMessages, it, zone)
                    }.orEmpty()
                    val streaks = JournalHighlights.streaks(allMessages, current.today, zone)
                    val onThisDay = JournalHighlights.onThisDay(
                        messages = allMessages,
                        today = current.today,
                        zone = zone,
                        mediaFallback = mediaFallback
                    )
                    _state.update {
                        it.copy(
                            isLoading = false,
                            leadingEmptyCells = calendarMonth.leadingEmptyCells,
                            days = calendarMonth.days.toPersistentList(),
                            monthTotalMessages = calendarMonth.totalMessages,
                            monthActiveDays = calendarMonth.activeDays,
                            currentStreak = streaks.current,
                            bestStreak = streaks.best,
                            onThisDay = onThisDay,
                            selectedEntries = entries.toPersistentList()
                        )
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
        val entries = JournalCalendar.entriesForDay(messages, date, zone)
        _state.update {
            it.copy(
                selectedDate = date,
                selectedEntries = entries.toPersistentList()
            )
        }
    }

    private fun showMonth(month: YearMonth, selectedDate: LocalDate? = null) {
        val calendarMonth = JournalCalendar.month(
            messages = messages,
            month = month,
            zone = zone,
            firstDayOfWeek = firstDayOfWeek
        )
        val entries = selectedDate?.let {
            JournalCalendar.entriesForDay(messages, it, zone)
        }.orEmpty()
        _state.update {
            it.copy(
                visibleMonth = month,
                leadingEmptyCells = calendarMonth.leadingEmptyCells,
                days = calendarMonth.days.toPersistentList(),
                monthTotalMessages = calendarMonth.totalMessages,
                monthActiveDays = calendarMonth.activeDays,
                selectedDate = selectedDate,
                selectedEntries = entries.toPersistentList()
            )
        }
    }

    /**
     * Builds the full thread that contains [messageId], or null when the message is gone.
     */
    suspend fun getThreadForMessage(messageId: MessageId): Thread? {
        val rootId = JournalCalendar.threadRootId(messages, messageId)
        val root = messages.firstOrNull { it.id == rootId } ?: return null
        return buildThread(root, messages)
    }
}
