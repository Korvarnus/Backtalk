package off.kys.backtalk.common.manager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.domain.use_case.DeliverScheduledMessage
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Receiver that delivers scheduled messages and handles reminder notification actions.
 */
class AlarmReceiver : BroadcastReceiver(), KoinComponent {

    private val deliverScheduledMessage: DeliverScheduledMessage by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SNOOZE -> {
                handleSnooze(context, intent)
                return
            }
            ACTION_COMPLETE -> {
                handleComplete(context, intent)
                return
            }
            ACTION_SNOOZE_ALARM -> {
                handleSnoozeAlarm(context, intent)
                return
            }
        }

        val messageIdValue = intent.getLongExtra(EXTRA_MESSAGE_ID, -1L)
        if (messageIdValue == -1L) return
        val messageId = MessageId(messageIdValue)

        // onReceive returns immediately, so without goAsync() the process can be killed before the
        // message is written and the delivery is silently lost.
        val pendingResult = goAsync()
        scope.launch {
            try {
                val delivered = deliverScheduledMessage(messageId) ?: return@launch
                ReminderNotifier(context).show(
                    notificationId = notificationIdFor(messageId),
                    text = delivered.message.text,
                    repeatFrequency = delivered.repeatFrequency
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleSnooze(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, INVALID_NOTIFICATION_ID)
        val text = intent.getStringExtra(EXTRA_NOTIFICATION_TEXT)
        if (notificationId == INVALID_NOTIFICATION_ID || text == null) return

        val repeatFrequency = intent.getStringExtra(EXTRA_NOTIFICATION_REPEAT)
            ?.let { name -> runCatching { ReminderRepeat.valueOf(name) }.getOrNull() }

        ReminderNotifier(context).cancel(notificationId)
        AlarmScheduler(context).scheduleSnooze(
            at = System.currentTimeMillis() + SNOOZE_DURATION_MS,
            notificationId = notificationId,
            text = text,
            repeatFrequency = repeatFrequency
        )
    }

    private fun handleComplete(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, INVALID_NOTIFICATION_ID)
        if (notificationId == INVALID_NOTIFICATION_ID) return

        ReminderNotifier(context).cancel(notificationId)
        AlarmScheduler(context).cancelSnooze(notificationId)
    }

    private fun handleSnoozeAlarm(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, INVALID_NOTIFICATION_ID)
        val text = intent.getStringExtra(EXTRA_NOTIFICATION_TEXT)
        if (notificationId == INVALID_NOTIFICATION_ID || text == null) return

        val repeatFrequency = intent.getStringExtra(EXTRA_NOTIFICATION_REPEAT)
            ?.let { name -> runCatching { ReminderRepeat.valueOf(name) }.getOrNull() }

        ReminderNotifier(context).show(notificationId, text, repeatFrequency)
    }

    companion object {
        const val EXTRA_MESSAGE_ID = "EXTRA_MESSAGE_ID"
        const val EXTRA_NOTIFICATION_ID = "EXTRA_NOTIFICATION_ID"
        const val EXTRA_NOTIFICATION_TEXT = "EXTRA_NOTIFICATION_TEXT"
        const val EXTRA_NOTIFICATION_REPEAT = "EXTRA_NOTIFICATION_REPEAT"

        const val ACTION_SNOOZE = "off.kys.backtalk.action.SNOOZE_REMINDER"
        const val ACTION_COMPLETE = "off.kys.backtalk.action.COMPLETE_REMINDER"
        const val ACTION_SNOOZE_ALARM = "off.kys.backtalk.action.SNOOZE_REMINDER_ALARM"

        const val SNOOZE_DURATION_MS = 10 * 60 * 1000L

        private const val INVALID_NOTIFICATION_ID = Int.MIN_VALUE

        fun notificationIdFor(id: MessageId): Int =
            (id.value xor (id.value ushr 32)).toInt() and 0x7fffffff
    }
}
