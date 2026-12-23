package off.kys.backtalk.presentation.screen.calendar.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.domain.model.CalendarDay
import off.kys.backtalk.domain.model.JournalEntry
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.presentation.screen.statistics.components.OnThisDayCard
import off.kys.backtalk.presentation.screen.statistics.components.StatCard
import off.kys.backtalk.presentation.state.calendar.JournalCalendarUiState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun JournalCalendarContent(
    state: JournalCalendarUiState,
    formatTime: (Long) -> String,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateClick: (LocalDate) -> Unit,
    onEntryClick: (JournalEntry) -> Unit,
    onOnThisDayClick: (MessageId) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "calendar_card") {
            CalendarCard(
                state = state,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onDateClick = onDateClick
            )
        }

        item(key = "streak_cards") {
            StreakCards(
                currentStreak = state.currentStreak,
                bestStreak = state.bestStreak
            )
        }

        item(key = "on_this_day") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.statistics_on_this_day),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OnThisDayCard(
                    summary = state.onThisDay,
                    onMessageClick = onOnThisDayClick
                )
            }
        }

        val selectedDate = state.selectedDate
        if (selectedDate == null) {
            item {
                Text(
                    text = stringResource(R.string.journal_calendar_select_day),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            item(key = "selected_day_header") {
                SelectedDayHeader(date = selectedDate, entryCount = state.selectedEntries.size)
            }
            if (state.selectedEntries.isEmpty()) {
                item(key = "selected_day_empty") {
                    Text(
                        text = stringResource(R.string.journal_calendar_day_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                items(state.selectedEntries, key = { it.messageId.value }) { entry ->
                    JournalEntryRow(
                        entry = entry,
                        formatTime = formatTime,
                        onClick = { onEntryClick(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StreakCards(
    currentStreak: Int,
    bestStreak: Int
) {
    val daysLabel = stringResource(R.string.journal_calendar_streak_days)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatCard(
            label = stringResource(R.string.statistics_current_streak),
            value = currentStreak.toString(),
            icon = painterResource(R.drawable.round_mode_heat_24),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            subValue = daysLabel,
            modifier = Modifier.weight(1f)
        )
        StatCard(
            label = stringResource(R.string.statistics_best_streak),
            value = bestStreak.toString(),
            icon = painterResource(R.drawable.round_star_24),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            subValue = daysLabel,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CalendarCard(
    state: JournalCalendarUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateClick: (LocalDate) -> Unit
) {
    val locale = Locale.getDefault()
    val monthLabel = remember(state.visibleMonth, locale) {
        state.visibleMonth
            .format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.4f)
        ),
        border = CardDefaults.outlinedCardBorder(enabled = true).copy(width = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(
                        painter = painterResource(R.drawable.round_arrow_back_24),
                        contentDescription = stringResource(R.string.journal_calendar_previous_month)
                    )
                }
                Text(
                    text = monthLabel,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onNextMonth) {
                    Icon(
                        painter = painterResource(R.drawable.round_arrow_back_24),
                        contentDescription = stringResource(R.string.journal_calendar_next_month),
                        modifier = Modifier.rotate(180f)
                    )
                }
            }

            Text(
                text = stringResource(
                    R.string.journal_calendar_month_summary,
                    state.monthTotalMessages,
                    state.monthActiveDays
                ),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            WeekdayHeader(firstDayOfWeek = state.firstDayOfWeek)
            CalendarGrid(state = state, onDateClick = onDateClick)
        }
    }
}

@Composable
private fun WeekdayHeader(firstDayOfWeek: DayOfWeek) {
    val locale = Locale.getDefault()
    val labels = remember(firstDayOfWeek, locale) {
        (0 until 7).map { offset ->
            firstDayOfWeek.plus(offset.toLong()).getDisplayName(TextStyle.NARROW, locale)
        }
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        labels.forEach { label ->
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CalendarGrid(
    state: JournalCalendarUiState,
    onDateClick: (LocalDate) -> Unit
) {
    val weeks = remember(state.leadingEmptyCells, state.days) {
        val cells = List(state.leadingEmptyCells) { null } + state.days
        val trailing = (7 - cells.size % 7) % 7
        (cells + List(trailing) { null }).chunked(7)
    }
    weeks.forEach { week ->
        Row(modifier = Modifier.fillMaxWidth()) {
            week.forEach { day ->
                if (day == null) {
                    Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                } else {
                    CalendarDayCell(
                        day = day,
                        selected = day.date == state.selectedDate,
                        isToday = day.date == state.today,
                        onClick = { onDateClick(day.date) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    day: CalendarDay,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = Locale.getDefault()
    val dateLabel = remember(day.date, locale) {
        day.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
    val description = stringResource(
        R.string.journal_calendar_day_cd,
        dateLabel,
        day.messageCount
    )
    val containerColor = heatColor(day.level)
    val contentColor = when {
        day.level == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
        day.level >= 4 -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(modifier = modifier.aspectRatio(1f).padding(2.dp)) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = description },
            shape = CircleShape,
            color = containerColor,
            border = when {
                selected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                isToday -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                else -> null
            }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = day.date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.Normal,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
private fun heatColor(level: Int): Color = when (level) {
    0 -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f)
    1 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    2 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
    3 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)
    else -> MaterialTheme.colorScheme.primary
}

@Composable
private fun SelectedDayHeader(date: LocalDate, entryCount: Int) {
    val locale = Locale.getDefault()
    val dateLabel = remember(date, locale) {
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary
        )
        if (entryCount > 0) {
            Text(
                text = stringResource(R.string.journal_calendar_entry_count, entryCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun JournalEntryRow(
    entry: JournalEntry,
    formatTime: (Long) -> String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatTime(entry.timestamp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp)
            )
            Text(
                text = entry.text.ifBlank { stringResource(R.string.statistics_on_this_day_media) },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
