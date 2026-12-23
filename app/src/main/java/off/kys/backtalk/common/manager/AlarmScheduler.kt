package off.kys.backtalk.common.manager

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat

private const val TAG = "AlarmScheduler"

/**
 * Manages scheduling and canceling alarms for scheduled messages and snoozed notifications.
 */
class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /**
     * Schedules an alarm for the given [scheduledMessage].
     */
    fun schedule(scheduledMessage: ScheduledMessageEntity) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(AlarmReceiver.EXTRA_MESSAGE_ID, scheduledMessage.id.value)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            scheduledMessage.id.value.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        setAlarm(scheduledMessage.scheduledTimestamp, pendingIntent)
    }

    /**
     * Schedules a notification-only alarm after the user snoozed a reminder notification.
     */
    fun scheduleSnooze(
        at: Long,
        notificationId: Int,
        text: String,
        repeatFrequency: ReminderRepeat?
    ) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SNOOZE_ALARM
            putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(AlarmReceiver.EXTRA_NOTIFICATION_TEXT, text)
            repeatFrequency?.let {
                putExtra(AlarmReceiver.EXTRA_NOTIFICATION_REPEAT, it.name)
            }
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAlarm(at, pendingIntent)
    }

    /**
     * Cancels a pending snoozed notification alarm for [notificationId].
     */
    fun cancelSnooze(notificationId: Int) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SNOOZE_ALARM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    /**
     * Cancels the alarm, notification and pending snooze for the given reminder [id].
     */
    fun cancel(id: MessageId) {
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id.value.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
        val notificationId = AlarmReceiver.notificationIdFor(id)
        ReminderNotifier(context).cancel(notificationId)
        cancelSnooze(notificationId)
    }

    /**
     * Checks if the app can schedule exact alarms.
     */
    fun canScheduleExactAlarms(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    private fun setAlarm(time: Long, pendingIntent: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    time,
                    pendingIntent
                )
            } else {
                Log.w(TAG, "Cannot schedule exact alarm: permission not granted")
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    time,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                time,
                pendingIntent
            )
        }
    }
}
