package off.kys.backtalk.common.manager

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import off.kys.backtalk.R
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.presentation.activity.MainActivity

private const val CHANNEL_ID = "scheduled_messages_channel"

/**
 * Posts reminder notifications with snooze and complete actions.
 */
class ReminderNotifier(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /**
     * Shows a reminder notification. Reusing [notificationId] replaces the previous notification.
     */
    fun show(notificationId: Int, text: String, repeatFrequency: ReminderRepeat?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.chat_reminder_notification_channel),
                NotificationManager.IMPORTANCE_HIGH
            )
            notificationManager.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SNOOZE
            putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(AlarmReceiver.EXTRA_NOTIFICATION_TEXT, text)
            repeatFrequency?.let { putExtra(AlarmReceiver.EXTRA_NOTIFICATION_REPEAT, it.name) }
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_COMPLETE
            putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val completePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.round_send_24)
            .setContentTitle(context.getString(R.string.chat_reminder_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                R.drawable.round_access_alarm_24,
                context.getString(R.string.chat_reminder_action_snooze),
                snoozePendingIntent
            )
            .addAction(
                R.drawable.round_check_24,
                context.getString(R.string.chat_reminder_action_complete),
                completePendingIntent
            )

        if (repeatFrequency != null) {
            builder.setSubText(context.getString(repeatFrequency.titleResId))
        }

        notificationManager.notify(notificationId, builder.build())
    }

    /**
     * Removes the notification with [notificationId].
     */
    fun cancel(notificationId: Int) {
        notificationManager.cancel(notificationId)
    }
}
