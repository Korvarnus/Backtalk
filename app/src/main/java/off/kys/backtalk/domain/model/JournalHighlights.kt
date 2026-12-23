package off.kys.backtalk.domain.model

import off.kys.backtalk.data.local.entity.MessageEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Summary of the last seven days compared with the seven days before them.
 */
data class WeeklySummary(
    val messageCount: Int = 0,
    val previousWeekCount: Int = 0,
    val activeDays: Int = 0,
    val topHashtag: String? = null
)

/**
 * A preview of a message written on the same calendar day one year ago.
 */
data class OnThisDayItem(
    val messageId: MessageId,
    val preview: String
)

/**
 * Messages written on the same calendar day one year ago.
 */
data class OnThisDaySummary(
    val messageCount: Int = 0,
    val items: List<OnThisDayItem> = emptyList()
)

/**
 * Consecutive journaling days.
 *
 * @property current Active streak that ends today or yesterday.
 * @property best Longest streak in the whole journal.
 */
data class JournalStreaks(
    val current: Int = 0,
    val best: Int = 0
)

/**
 * Pure calculations behind the weekly summary and "on this day" cards.
 */
object JournalHighlights {

    private const val PREVIEW_LIMIT = 3
    private val HASHTAG_REGEX = Regex("#([\\p{L}\\p{M}\\p{N}_]+)")

    fun weeklySummary(
        messages: List<MessageEntity>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): WeeklySummary {
        val weekStart = today.minusDays(6)
        val previousStart = today.minusDays(13)
        val previousEnd = today.minusDays(7)

        val thisWeek = messages.filter { message ->
            val date = dateOf(message, zone)
            !date.isBefore(weekStart) && !date.isAfter(today)
        }
        val previousWeek = messages.filter { message ->
            val date = dateOf(message, zone)
            !date.isBefore(previousStart) && !date.isAfter(previousEnd)
        }

        val hashtags = thisWeek.flatMap { message ->
            HASHTAG_REGEX.findAll(message.editedText ?: message.text)
                .map { match -> match.groupValues[1] }
                .toList()
        }
        val displayByKey = hashtags.distinctBy { it.lowercase() }.associateBy { it.lowercase() }
        val topKey = hashtags
            .groupingBy { it.lowercase() }
            .eachCount()
            .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key })
            ?.key

        return WeeklySummary(
            messageCount = thisWeek.size,
            previousWeekCount = previousWeek.size,
            activeDays = thisWeek.map { dateOf(it, zone) }.distinct().size,
            topHashtag = topKey?.let { displayByKey[it] ?: it }
        )
    }

    fun onThisDay(
        messages: List<MessageEntity>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
        mediaFallback: String = ""
    ): OnThisDaySummary {
        val target = today.minusYears(1)
        val matches = messages
            .filter { dateOf(it, zone) == target }
            .sortedByDescending { it.timestamp }
        return OnThisDaySummary(
            messageCount = matches.size,
            items = matches.take(PREVIEW_LIMIT).map { message ->
                val text = (message.editedText ?: message.text).trim()
                OnThisDayItem(
                    messageId = message.id,
                    preview = text.ifEmpty { mediaFallback }
                )
            }
        )
    }

    /**
     * Calculates the current and best journaling streaks using calendar days in [zone].
     */
    fun streaks(
        messages: List<MessageEntity>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): JournalStreaks {
        val days = messages.map { dateOf(it, zone) }.distinct().sorted()
        if (days.isEmpty()) return JournalStreaks()

        var best = 0
        var run = 1
        for (index in 1 until days.size) {
            if (days[index] == days[index - 1].plusDays(1)) {
                run++
            } else {
                best = maxOf(best, run)
                run = 1
            }
        }
        best = maxOf(best, run)

        val activeDays = days.toSet()
        val anchor = when {
            today in activeDays -> today
            today.minusDays(1) in activeDays -> today.minusDays(1)
            else -> return JournalStreaks(current = 0, best = best)
        }

        var current = 0
        var cursor = anchor
        while (cursor in activeDays) {
            current++
            cursor = cursor.minusDays(1)
        }
        return JournalStreaks(current = current, best = best)
    }

    private fun dateOf(message: MessageEntity, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(message.timestamp).atZone(zone).toLocalDate()
}
