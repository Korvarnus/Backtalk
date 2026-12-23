package off.kys.backtalk.domain.model

import off.kys.backtalk.data.local.entity.MessageEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * A single day cell of the journal calendar.
 *
 * @property date The calendar date.
 * @property messageCount Number of messages written on [date].
 * @property level Heat level from 0 (no messages) to 4 (many messages).
 */
data class CalendarDay(
    val date: LocalDate,
    val messageCount: Int,
    val level: Int
)

/**
 * Calendar data for one month.
 *
 * @property month The displayed month.
 * @property leadingEmptyCells Number of empty cells before the first day of the month.
 * @property days All days of the month in order.
 * @property totalMessages Number of messages written in the month.
 * @property activeDays Number of days with at least one message.
 */
data class JournalCalendarMonth(
    val month: YearMonth,
    val leadingEmptyCells: Int,
    val days: List<CalendarDay>,
    val totalMessages: Int,
    val activeDays: Int
)

/**
 * A message shown in the selected day's entry list.
 */
data class JournalEntry(
    val messageId: MessageId,
    val timestamp: Long,
    val text: String
)

/**
 * Pure calculations behind the journal calendar.
 */
object JournalCalendar {

    fun month(
        messages: List<MessageEntity>,
        month: YearMonth,
        zone: ZoneId = ZoneId.systemDefault(),
        firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY
    ): JournalCalendarMonth {
        val counts = messages
            .asSequence()
            .map { dateOf(it, zone) }
            .filter { YearMonth.from(it) == month }
            .groupingBy { it }
            .eachCount()

        val days = (1..month.lengthOfMonth()).map { dayOfMonth ->
            val date = month.atDay(dayOfMonth)
            val count = counts[date] ?: 0
            CalendarDay(date = date, messageCount = count, level = heatLevel(count))
        }
        val firstDay = month.atDay(1)
        val leadingEmptyCells =
            (firstDay.dayOfWeek.value - firstDayOfWeek.value + DAYS_PER_WEEK) % DAYS_PER_WEEK

        return JournalCalendarMonth(
            month = month,
            leadingEmptyCells = leadingEmptyCells,
            days = days,
            totalMessages = days.sumOf { it.messageCount },
            activeDays = days.count { it.messageCount > 0 }
        )
    }

    /**
     * Returns the messages written on [date], oldest first.
     */
    fun entriesForDay(
        messages: List<MessageEntity>,
        date: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<JournalEntry> =
        messages
            .filter { dateOf(it, zone) == date }
            .sortedWith(compareBy<MessageEntity> { it.timestamp }.thenBy { it.id.value })
            .map { message ->
                JournalEntry(
                    messageId = message.id,
                    timestamp = message.timestamp,
                    text = (message.editedText ?: message.text).trim()
                )
            }

    /**
     * Finds the root message of the reply chain that contains [messageId].
     */
    fun threadRootId(messages: List<MessageEntity>, messageId: MessageId): MessageId {
        val byId = messages.associateBy { it.id }
        var current = byId[messageId] ?: return messageId
        val visited = mutableSetOf(current.id)
        while (true) {
            val parent = current.repliedToId?.let(byId::get) ?: return current.id
            if (!visited.add(parent.id)) return messageId
            current = parent
        }
    }

    fun heatLevel(count: Int): Int = when {
        count <= 0 -> 0
        count == 1 -> 1
        count <= 3 -> 2
        count <= 7 -> 3
        else -> 4
    }

    private fun dateOf(message: MessageEntity, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(message.timestamp).atZone(zone).toLocalDate()

    private const val DAYS_PER_WEEK = 7
}
