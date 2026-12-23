package off.kys.backtalk.domain.model

import off.kys.backtalk.data.local.entity.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class JournalCalendarTest {

    private val zone = ZoneOffset.UTC
    private val june = YearMonth.of(2026, 6)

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

    @Test
    fun `month counts messages per day and applies heat levels`() {
        val messages = listOf(
            message(1, LocalDate.of(2026, 6, 1)),
            message(2, LocalDate.of(2026, 6, 3)),
            message(3, LocalDate.of(2026, 6, 3)),
            message(4, LocalDate.of(2026, 6, 5)),
            message(5, LocalDate.of(2026, 6, 5)),
            message(6, LocalDate.of(2026, 6, 5)),
            message(7, LocalDate.of(2026, 6, 5)),
            message(8, LocalDate.of(2026, 6, 7)),
            message(9, LocalDate.of(2026, 6, 7)),
            message(10, LocalDate.of(2026, 6, 7)),
            message(11, LocalDate.of(2026, 6, 7)),
            message(12, LocalDate.of(2026, 6, 7)),
            message(13, LocalDate.of(2026, 6, 7)),
            message(14, LocalDate.of(2026, 6, 7)),
            message(15, LocalDate.of(2026, 6, 7)),
            message(16, LocalDate.of(2026, 5, 31)),
            message(17, LocalDate.of(2026, 7, 1))
        )

        val month = JournalCalendar.month(messages, june, zone, DayOfWeek.MONDAY)

        assertEquals(30, month.days.size)
        assertEquals(0, month.leadingEmptyCells)
        assertEquals(15, month.totalMessages)
        assertEquals(4, month.activeDays)
        assertEquals(1, month.days.first { it.date == LocalDate.of(2026, 6, 1) }.level)
        assertEquals(2, month.days.first { it.date == LocalDate.of(2026, 6, 3) }.level)
        assertEquals(3, month.days.first { it.date == LocalDate.of(2026, 6, 5) }.level)
        assertEquals(4, month.days.first { it.date == LocalDate.of(2026, 6, 7) }.level)
        assertEquals(0, month.days.first { it.date == LocalDate.of(2026, 6, 2) }.level)
        assertTrue(month.days.none { it.date == LocalDate.of(2026, 5, 31) })
    }

    @Test
    fun `leading empty cells depend on the first day of week`() {
        val mondayMonth = JournalCalendar.month(
            emptyList(),
            YearMonth.of(2026, 7),
            zone,
            DayOfWeek.MONDAY
        )
        val sundayMonth = JournalCalendar.month(
            emptyList(),
            YearMonth.of(2026, 7),
            zone,
            DayOfWeek.SUNDAY
        )

        // July 1, 2026 is a Wednesday.
        assertEquals(2, mondayMonth.leadingEmptyCells)
        assertEquals(3, sundayMonth.leadingEmptyCells)
        assertEquals(31, mondayMonth.days.size)
        assertEquals(0, mondayMonth.totalMessages)
        assertEquals(0, mondayMonth.activeDays)
    }

    @Test
    fun `entries for a day are chronological and use edited text`() {
        val day = LocalDate.of(2026, 6, 15)
        val messages = listOf(
            message(3, day, hour = 18, text = "late"),
            message(1, day, hour = 8, text = "original", editedText = "  edited  "),
            message(2, day, hour = 12, text = "   "),
            message(4, LocalDate.of(2026, 6, 16), hour = 9, text = "next day")
        )

        val entries = JournalCalendar.entriesForDay(messages, day, zone)

        assertEquals(listOf(MessageId(1), MessageId(2), MessageId(3)), entries.map { it.messageId })
        assertEquals("edited", entries[0].text)
        assertEquals("", entries[1].text)
        assertEquals("late", entries[2].text)
    }

    @Test
    fun `day boundaries follow the given time zone`() {
        val message = MessageEntity(
            id = MessageId(1),
            text = "late night",
            timestamp = LocalDate.of(2026, 6, 14).atTime(23, 30).toInstant(ZoneOffset.UTC).toEpochMilli(),
            repliedToId = null
        )
        val plusThree = ZoneOffset.ofHours(3)

        val utcDay = JournalCalendar.entriesForDay(listOf(message), LocalDate.of(2026, 6, 14), zone)
        val shiftedDay = JournalCalendar.entriesForDay(
            listOf(message),
            LocalDate.of(2026, 6, 15),
            plusThree
        )

        assertEquals(1, utcDay.size)
        assertEquals(1, shiftedDay.size)
    }

    @Test
    fun `thread root follows the reply chain and stops on missing or cyclic parents`() {
        val messages = listOf(
            message(1, LocalDate.of(2026, 6, 1)),
            message(2, LocalDate.of(2026, 6, 2), parent = 1),
            message(3, LocalDate.of(2026, 6, 3), parent = 2),
            message(4, LocalDate.of(2026, 6, 4), parent = 99),
            message(5, LocalDate.of(2026, 6, 5), parent = 6),
            message(6, LocalDate.of(2026, 6, 5), parent = 5)
        )

        assertEquals(MessageId(1), JournalCalendar.threadRootId(messages, MessageId(3)))
        assertEquals(MessageId(4), JournalCalendar.threadRootId(messages, MessageId(4)))
        assertEquals(MessageId(5), JournalCalendar.threadRootId(messages, MessageId(5)))
        assertEquals(MessageId(42), JournalCalendar.threadRootId(messages, MessageId(42)))
    }

    @Test
    fun `heat levels use fixed count thresholds`() {
        assertEquals(0, JournalCalendar.heatLevel(0))
        assertEquals(1, JournalCalendar.heatLevel(1))
        assertEquals(2, JournalCalendar.heatLevel(2))
        assertEquals(2, JournalCalendar.heatLevel(3))
        assertEquals(3, JournalCalendar.heatLevel(4))
        assertEquals(3, JournalCalendar.heatLevel(7))
        assertEquals(4, JournalCalendar.heatLevel(8))
        assertEquals(4, JournalCalendar.heatLevel(50))
    }
}
