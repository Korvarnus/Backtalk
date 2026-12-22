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

    private fun dateOf(message: MessageEntity, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(message.timestamp).atZone(zone).toLocalDate()
}
