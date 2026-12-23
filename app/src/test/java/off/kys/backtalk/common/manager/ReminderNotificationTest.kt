package off.kys.backtalk.common.manager

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReminderNotificationTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager
    private lateinit var alarmManager: AlarmManager
    private lateinit var notifier: ReminderNotifier

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notifier = ReminderNotifier(context)
        notificationManager.cancelAll()
        alarmManager.cancelAll()
    }

    @Test
    fun `shows reminder notification with snooze and complete actions`() {
        notifier.show(1234, "Buy milk", ReminderRepeat.DAILY)

        val notification = shadowOf(notificationManager).getNotification(1234)
        assertNotNull(notification)
        notification!!
        assertEquals(
            "Buy milk",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        )
        assertEquals(
            "Daily",
            notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString()
        )
        assertEquals(2, notification.actions.size)
        assertEquals("Snooze 10 min", notification.actions[0].title.toString())
        assertEquals("Done", notification.actions[1].title.toString())

        val snoozeIntent = shadowOf(notification.actions[0].actionIntent).savedIntent
        assertEquals(AlarmReceiver.ACTION_SNOOZE, snoozeIntent.action)
        assertEquals(1234, snoozeIntent.getIntExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, -1))
        assertEquals(
            "Buy milk",
            snoozeIntent.getStringExtra(AlarmReceiver.EXTRA_NOTIFICATION_TEXT)
        )
        assertEquals(
            "DAILY",
            snoozeIntent.getStringExtra(AlarmReceiver.EXTRA_NOTIFICATION_REPEAT)
        )

        val completeIntent = shadowOf(notification.actions[1].actionIntent).savedIntent
        assertEquals(AlarmReceiver.ACTION_COMPLETE, completeIntent.action)
        assertEquals(1234, completeIntent.getIntExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, -1))
    }

    @Test
    fun `one time reminder has no repeat subtext`() {
        notifier.show(1235, "Once", null)

        val notification = shadowOf(notificationManager).getNotification(1235)
        assertNotNull(notification)
        assertNull(notification!!.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
    }

    @Test
    fun `snooze action hides notification and schedules it for ten minutes later`() {
        notifier.show(2222, "Buy milk", ReminderRepeat.WEEKLY)
        val before = System.currentTimeMillis()

        AlarmReceiver().onReceive(
            context,
            Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_SNOOZE
                putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, 2222)
                putExtra(AlarmReceiver.EXTRA_NOTIFICATION_TEXT, "Buy milk")
                putExtra(AlarmReceiver.EXTRA_NOTIFICATION_REPEAT, "WEEKLY")
            }
        )

        assertNull(shadowOf(notificationManager).getNotification(2222))
        val alarm = shadowOf(alarmManager).scheduledAlarms
            .single { shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_SNOOZE_ALARM }
        val snoozeIntent = shadowOf(alarm.operation).savedIntent
        assertEquals(2222, snoozeIntent.getIntExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, -1))
        assertEquals("Buy milk", snoozeIntent.getStringExtra(AlarmReceiver.EXTRA_NOTIFICATION_TEXT))
        assertEquals("WEEKLY", snoozeIntent.getStringExtra(AlarmReceiver.EXTRA_NOTIFICATION_REPEAT))
        assertTrue(alarm.triggerAtTime >= before + AlarmReceiver.SNOOZE_DURATION_MS)
        assertTrue(
            alarm.triggerAtTime <=
                System.currentTimeMillis() + AlarmReceiver.SNOOZE_DURATION_MS + 1_000
        )
    }

    @Test
    fun `snooze alarm posts the notification again`() {
        AlarmReceiver().onReceive(
            context,
            Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_SNOOZE_ALARM
                putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, 3333)
                putExtra(AlarmReceiver.EXTRA_NOTIFICATION_TEXT, "Again")
                putExtra(AlarmReceiver.EXTRA_NOTIFICATION_REPEAT, "MONTHLY")
            }
        )

        val notification = shadowOf(notificationManager).getNotification(3333)
        assertNotNull(notification)
        notification!!
        assertEquals(
            "Again",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        )
        assertEquals(
            "Monthly",
            notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString()
        )
        assertEquals(2, notification.actions.size)
    }

    @Test
    fun `complete action cancels notification and pending snooze alarm`() {
        notifier.show(4444, "Done", null)
        AlarmScheduler(context).scheduleSnooze(
            at = System.currentTimeMillis() + AlarmReceiver.SNOOZE_DURATION_MS,
            notificationId = 4444,
            text = "Done",
            repeatFrequency = null
        )

        AlarmReceiver().onReceive(
            context,
            Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_COMPLETE
                putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, 4444)
            }
        )

        assertNull(shadowOf(notificationManager).getNotification(4444))
        assertTrue(
            shadowOf(alarmManager).scheduledAlarms.none {
                shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_SNOOZE_ALARM
            }
        )
    }

    @Test
    fun `canceling a scheduled reminder removes its notification and snooze alarm`() {
        val id = MessageId(777)
        val notificationId = AlarmReceiver.notificationIdFor(id)
        val scheduler = AlarmScheduler(context)
        scheduler.schedule(
            ScheduledMessageEntity(
                id = id,
                text = "Cancel me",
                creationTimestamp = 1_000L,
                scheduledTimestamp = System.currentTimeMillis() + 60_000L
            )
        )
        scheduler.scheduleSnooze(
            at = System.currentTimeMillis() + AlarmReceiver.SNOOZE_DURATION_MS,
            notificationId = notificationId,
            text = "Cancel me",
            repeatFrequency = ReminderRepeat.DAILY
        )
        notifier.show(notificationId, "Cancel me", ReminderRepeat.DAILY)

        scheduler.cancel(id)

        assertNull(shadowOf(notificationManager).getNotification(notificationId))
        assertTrue(
            shadowOf(alarmManager).scheduledAlarms.none { alarm ->
                val intent = shadowOf(alarm.operation).savedIntent
                intent.action == AlarmReceiver.ACTION_SNOOZE_ALARM ||
                    intent.getLongExtra(AlarmReceiver.EXTRA_MESSAGE_ID, -1L) == id.value
            }
        )
    }

    @Test
    fun `notification id is stable and non-negative`() {
        val id = AlarmReceiver.notificationIdFor(MessageId(42))
        assertEquals(id, AlarmReceiver.notificationIdFor(MessageId(42)))
        assertTrue(id >= 0)
    }
}
