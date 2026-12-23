package off.kys.backtalk.domain.model

import off.kys.backtalk.data.local.entity.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZoneId

class JournalHighlightsTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 6, 15)

    private fun message(
        id: Long,
        date: LocalDate,
        text: String = "hello",
        editedText: String? = null
    ) = MessageEntity(
        id = MessageId(id),
        text = text,
        timestamp = date.atStartOfDay(zone).toInstant().toEpochMilli() + id,
        repliedToId = null,
        editedText = editedText
    )

    @Test
    fun `weekly summary compares last seven days with the previous seven days`() {
        val messages = listOf(
            message(1, today.minusDays(6), "first #günlük"),
            message(2, today.minusDays(2), "second #Günlük #yaz"),
            message(3, today, "third", editedText = "edited #yaz"),
            message(4, today.minusDays(7), "previous week"),
            message(5, today.minusDays(13), "previous week"),
            message(6, today.minusDays(14), "too old")
        )

        val summary = JournalHighlights.weeklySummary(messages, today, zone)

        assertEquals(3, summary.messageCount)
        assertEquals(2, summary.previousWeekCount)
        assertEquals(3, summary.activeDays)
        assertEquals("günlük", summary.topHashtag)
    }

    @Test
    fun `weekly summary is empty when nothing was written in the last seven days`() {
        val summary = JournalHighlights.weeklySummary(
            listOf(message(1, today.minusDays(8), "old #tag")),
            today,
            zone
        )

        assertEquals(0, summary.messageCount)
        assertEquals(1, summary.previousWeekCount)
        assertEquals(0, summary.activeDays)
        assertNull(summary.topHashtag)
    }

    @Test
    fun `on this day returns matching messages from one year ago with previews`() {
        val lastYear = today.minusYears(1)
        val messages = listOf(
            message(1, lastYear, "oldest"),
            message(2, lastYear, "second", editedText = "edited"),
            message(3, lastYear, "third"),
            message(4, lastYear, "fourth"),
            message(5, lastYear, "   "),
            message(6, today, "this year")
        )

        val summary = JournalHighlights.onThisDay(messages, today, zone, mediaFallback = "media")

        assertEquals(5, summary.messageCount)
        assertEquals(
            listOf("media", "fourth", "third"),
            summary.items.map { it.preview }
        )
        assertEquals(listOf(MessageId(5), MessageId(4), MessageId(3)), summary.items.map { it.messageId })
    }

    @Test
    fun `on this day is empty when there are no messages from one year ago`() {
        val summary = JournalHighlights.onThisDay(
            listOf(message(1, today.minusDays(1), "yesterday")),
            today,
            zone
        )

        assertEquals(0, summary.messageCount)
        assertEquals(emptyList<OnThisDayItem>(), summary.items)
    }

    @Test
    fun `streaks count the active run ending today and the best run in history`() {
        val messages = listOf(
            message(1, today, "today a"),
            message(2, today, "today b"),
            message(3, today.minusDays(1), "yesterday"),
            message(4, today.minusDays(2), "two days ago"),
            message(5, today.minusDays(10), "old run 1"),
            message(6, today.minusDays(9), "old run 2"),
            message(7, today.minusDays(8), "old run 3"),
            message(8, today.minusDays(7), "old run 4")
        )

        val streaks = JournalHighlights.streaks(messages, today, zone)

        assertEquals(3, streaks.current)
        assertEquals(4, streaks.best)
    }

    @Test
    fun `current streak still counts when the run ends yesterday`() {
        val messages = listOf(
            message(1, today.minusDays(1), "yesterday"),
            message(2, today.minusDays(2), "two days ago"),
            message(3, today.minusDays(3), "three days ago")
        )

        val streaks = JournalHighlights.streaks(messages, today, zone)

        assertEquals(3, streaks.current)
        assertEquals(3, streaks.best)
    }

    @Test
    fun `current streak is zero when the last entry is older than yesterday`() {
        val messages = listOf(
            message(1, today.minusDays(3), "three days ago"),
            message(2, today.minusDays(4), "four days ago")
        )

        val streaks = JournalHighlights.streaks(messages, today, zone)

        assertEquals(0, streaks.current)
        assertEquals(2, streaks.best)
    }

    @Test
    fun `streaks are empty for an empty journal`() {
        val streaks = JournalHighlights.streaks(emptyList(), today, zone)

        assertEquals(0, streaks.current)
        assertEquals(0, streaks.best)
    }

    @Test
    fun `streak dates follow the given time zone`() {
        val message = MessageEntity(
            id = MessageId(1),
            text = "late night",
            timestamp = LocalDate.of(2026, 6, 15)
                .atTime(23, 30)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli(),
            repliedToId = null
        )
        val plusThree = ZoneId.of("UTC+03:00")

        assertEquals(1, JournalHighlights.streaks(listOf(message), LocalDate.of(2026, 6, 16), plusThree).current)
        assertEquals(0, JournalHighlights.streaks(listOf(message), LocalDate.of(2026, 6, 15), plusThree).current)
    }
}
