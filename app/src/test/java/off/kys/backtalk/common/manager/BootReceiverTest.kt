package off.kys.backtalk.common.manager

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.domain.repository.MessagesRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BootReceiverTest {

    private lateinit var context: Context
    private lateinit var alarmManager: AlarmManager
    private val repository: MessagesRepository = mockk()

    private val now = 1_800_000_000_000L

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancelAll()
        startKoin {
            modules(module {
                single { repository }
            })
        }
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun `boot moves missed repeating reminder forward and schedules missed one time reminder immediately`() =
        runBlocking {
            val missedRepeating = ScheduledMessageEntity(
                id = MessageId(1),
                text = "Daily reminder",
                creationTimestamp = now - 3 * 24 * 60 * 60 * 1000L,
                scheduledTimestamp = now - 3 * 24 * 60 * 60 * 1000L,
                repeatFrequency = ReminderRepeat.DAILY
            )
            val missedOneTime = ScheduledMessageEntity(
                id = MessageId(2),
                text = "One time reminder",
                creationTimestamp = now - 60_000L,
                scheduledTimestamp = now - 60_000L
            )
            coEvery { repository.getAllScheduledMessagesSync() } returns
                listOf(missedRepeating, missedOneTime)
            coEvery { repository.insertScheduledMessage(any()) } returns Unit
            val expectedNext = ReminderRepeat.DAILY.nextTimestampAfter(
                previousTimestamp = missedRepeating.scheduledTimestamp,
                now = now
            )

            BootReceiver().reschedule(repository, AlarmScheduler(context), now)

            val updated = slot<ScheduledMessageEntity>()
            coVerify(exactly = 1) { repository.insertScheduledMessage(capture(updated)) }
            assertEquals(missedRepeating.id, updated.captured.id)
            assertEquals(expectedNext, updated.captured.scheduledTimestamp)
            assertTrue(updated.captured.scheduledTimestamp > now)

            val alarms = shadowOf(alarmManager).scheduledAlarms
            val repeatingAlarm = alarms.single { alarm ->
                val intent = shadowOf(alarm.operation).savedIntent
                intent.getLongExtra(
                    AlarmReceiver.EXTRA_MESSAGE_ID,
                    -1L
                ) == missedRepeating.id.value
            }
            assertEquals(expectedNext, repeatingAlarm.triggerAtTime)

            val oneTimeAlarm = alarms.single { alarm ->
                val intent = shadowOf(alarm.operation).savedIntent
                intent.getLongExtra(
                    AlarmReceiver.EXTRA_MESSAGE_ID,
                    -1L
                ) == missedOneTime.id.value
            }
            assertEquals(missedOneTime.scheduledTimestamp, oneTimeAlarm.triggerAtTime)
            assertTrue(oneTimeAlarm.triggerAtTime <= now)
        }
}
