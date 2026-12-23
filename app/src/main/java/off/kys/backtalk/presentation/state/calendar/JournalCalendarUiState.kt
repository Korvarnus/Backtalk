package off.kys.backtalk.presentation.state.calendar

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import off.kys.backtalk.domain.model.CalendarDay
import off.kys.backtalk.domain.model.JournalEntry
import off.kys.backtalk.domain.model.OnThisDaySummary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@Immutable
data class JournalCalendarUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val visibleMonth: YearMonth = YearMonth.from(today),
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val leadingEmptyCells: Int = 0,
    val days: PersistentList<CalendarDay> = persistentListOf(),
    val monthTotalMessages: Int = 0,
    val monthActiveDays: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val onThisDay: OnThisDaySummary = OnThisDaySummary(),
    val selectedDate: LocalDate? = null,
    val selectedEntries: PersistentList<JournalEntry> = persistentListOf()
)
