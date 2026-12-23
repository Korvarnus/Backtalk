package off.kys.backtalk.domain.use_case

import off.kys.backtalk.common.manager.AlarmScheduler
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.domain.repository.MessagesRepository
import java.time.ZoneId

/**
 * Result of delivering a scheduled message or reminder.
 *
 * @property message The message written to the journal.
 * @property scheduledMessageId The id of the scheduled row that produced this delivery.
 * @property repeatFrequency The repeat frequency of the reminder, or null for a one-time message.
 */
data class DeliveredScheduledMessage(
    val message: MessageEntity,
    val scheduledMessageId: MessageId,
    val repeatFrequency: ReminderRepeat?
)

/**
 * Delivers a due scheduled message to the journal and advances repeating reminders.
 */
class DeliverScheduledMessage(
    private val repository: MessagesRepository,
    private val alarmScheduler: AlarmScheduler,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zone: ZoneId = ZoneId.systemDefault()
) {
    suspend operator fun invoke(messageId: MessageId): DeliveredScheduledMessage? {
        val scheduled = repository.getScheduledMessageById(messageId) ?: return null
        val now = clock()
        val repeat = scheduled.repeatFrequency

        val message = MessageEntity(
            // A repeating reminder keeps its scheduled row, so every delivery needs a fresh id.
            id = if (repeat == null) scheduled.id else MessageId.generate(),
            text = scheduled.text,
            timestamp = now,
            repliedToId = scheduled.repliedToId,
            isReminder = true,
            originalCreationTimestamp = scheduled.creationTimestamp,
            scheduledTimestamp = scheduled.scheduledTimestamp,
            mediaPath = scheduled.mediaPath,
            mediaPaths = scheduled.mediaPaths,
            mediaType = scheduled.mediaType,
            personaId = scheduled.personaId
        )
        repository.insertMessage(message)

        if (repeat != null) {
            val nextTimestamp = repeat.nextTimestampAfter(
                previousTimestamp = scheduled.scheduledTimestamp,
                now = now,
                zone = zone
            )
            val updated = scheduled.copy(scheduledTimestamp = nextTimestamp)
            repository.insertScheduledMessage(updated)
            alarmScheduler.schedule(updated)
        } else {
            repository.deleteScheduledMessageById(scheduled.id)
        }

        return DeliveredScheduledMessage(
            message = message,
            scheduledMessageId = scheduled.id,
            repeatFrequency = repeat
        )
    }
}
