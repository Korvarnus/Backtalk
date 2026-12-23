package off.kys.backtalk.domain.model

import off.kys.backtalk.R
import java.time.Instant
import java.time.ZoneId

/**
 * Defines how often a reminder repeats.
 *
 * @property titleResId The string resource ID used for displaying the frequency in the UI.
 */
enum class ReminderRepeat(val titleResId: Int) {
    DAILY(R.string.common_daily),
    WEEKLY(R.string.common_weekly),
    MONTHLY(R.string.common_monthly);

    /**
     * Returns the next occurrence after [previousTimestamp] in the given [zone].
     * Calendar arithmetic keeps the local time stable across daylight saving changes.
     */
    fun nextTimestamp(previousTimestamp: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val previous = Instant.ofEpochMilli(previousTimestamp).atZone(zone)
        val next = when (this) {
            DAILY -> previous.plusDays(1)
            WEEKLY -> previous.plusWeeks(1)
            MONTHLY -> previous.plusMonths(1)
        }
        return next.toInstant().toEpochMilli()
    }

    /**
     * Returns the first occurrence strictly after [now], skipping occurrences that were missed
     * while the device was off or the alarm was delayed.
     */
    fun nextTimestampAfter(
        previousTimestamp: Long,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): Long {
        var next = nextTimestamp(previousTimestamp, zone)
        while (next <= now) {
            next = nextTimestamp(next, zone)
        }
        return next
    }
}
