package off.kys.backtalk.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ReminderRepeatTest {

    private val utc = ZoneOffset.UTC

    private fun epoch(dateTime: LocalDateTime, zone: ZoneId = utc): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `daily advances by one calendar day`() {
        val previous = epoch(LocalDateTime.of(2026, 6, 15, 9, 0))

        val next = ReminderRepeat.DAILY.nextTimestamp(previous, utc)

        assertEquals(epoch(LocalDateTime.of(2026, 6, 16, 9, 0)), next)
    }

    @Test
    fun `weekly advances by one calendar week`() {
        val previous = epoch(LocalDateTime.of(2026, 6, 15, 9, 0))

        val next = ReminderRepeat.WEEKLY.nextTimestamp(previous, utc)

        assertEquals(epoch(LocalDateTime.of(2026, 6, 22, 9, 0)), next)
    }

    @Test
    fun `monthly advances by one calendar month and clamps the day`() {
        val previous = epoch(LocalDateTime.of(2026, 1, 31, 8, 30))

        val next = ReminderRepeat.MONTHLY.nextTimestamp(previous, utc)

        assertEquals(epoch(LocalDateTime.of(2026, 2, 28, 8, 30)), next)
    }

    @Test
    fun `missed occurrences are skipped until the next future time`() {
        val previous = epoch(LocalDateTime.of(2026, 6, 10, 9, 0))
        val now = epoch(LocalDateTime.of(2026, 6, 15, 10, 0))

        val next = ReminderRepeat.DAILY.nextTimestampAfter(previous, now, utc)

        assertEquals(epoch(LocalDateTime.of(2026, 6, 16, 9, 0)), next)
    }

    @Test
    fun `an occurrence exactly at now advances to the following period`() {
        val previous = epoch(LocalDateTime.of(2026, 6, 15, 9, 0))
        val now = epoch(LocalDateTime.of(2026, 6, 16, 9, 0))

        val next = ReminderRepeat.DAILY.nextTimestampAfter(previous, now, utc)

        assertEquals(epoch(LocalDateTime.of(2026, 6, 17, 9, 0)), next)
    }

    @Test
    fun `daily repeat keeps the local time across daylight saving change`() {
        val berlin = ZoneId.of("Europe/Berlin")
        val previous = epoch(LocalDateTime.of(2026, 3, 28, 9, 0), berlin)

        val next = ReminderRepeat.DAILY.nextTimestamp(previous, berlin)

        assertEquals(epoch(LocalDateTime.of(2026, 3, 29, 9, 0), berlin), next)
    }
}
