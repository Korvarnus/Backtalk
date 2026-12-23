package off.kys.backtalk.domain.use_case

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.common.manager.AlarmScheduler
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.domain.repository.MessagesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class DeliverScheduledMessageTest {

    private val repository: MessagesRepository = mockk(relaxed = true)
    private val alarmScheduler: AlarmScheduler = mockk(relaxed = true)
    private val utc = ZoneOffset.UTC
    private val now = epoch(LocalDateTime.of(2026, 6, 15, 9, 0, 5))

    private fun epoch(dateTime: LocalDateTime): Long =
        dateTime.atZone(utc).toInstant().toEpochMilli()

    private fun scheduledMessage(
        id: Long = 7,
        scheduledTimestamp: Long = epoch(LocalDateTime.of(2026, 6, 15, 9, 0)),
        repeatFrequency: ReminderRepeat? = null
    ) = ScheduledMessageEntity(
        id = MessageId(id),
        text = "Reminder text",
        creationTimestamp = 1_000,
        scheduledTimestamp = scheduledTimestamp,
        personaId = "p1",
        repeatFrequency = repeatFrequency
    )

    private fun createUseCase() = DeliverScheduledMessage(
        repository = repository,
        alarmScheduler = alarmScheduler,
        clock = { now },
        zone = utc
    )

    @Test
    fun `one-time reminder is moved to the journal and removed from scheduled`() = runBlocking {
        val reminder = scheduledMessage()
        coEvery { repository.getScheduledMessageById(reminder.id) } returns reminder

        val result = createUseCase()(reminder.id)

        assertNotNull(result)
        val delivered = result!!
        assertEquals(reminder.id, delivered.message.id)
        assertEquals("Reminder text", delivered.message.text)
        assertEquals(now, delivered.message.timestamp)
        assertTrue(delivered.message.isReminder)
        assertEquals(reminder.creationTimestamp, delivered.message.originalCreationTimestamp)
        assertEquals(reminder.scheduledTimestamp, delivered.message.scheduledTimestamp)
        assertEquals("p1", delivered.message.personaId)
        assertNull(delivered.repeatFrequency)

        coVerify(exactly = 1) { repository.insertMessage(delivered.message) }
        coVerify(exactly = 1) { repository.deleteScheduledMessageById(reminder.id) }
        coVerify(exactly = 0) { repository.insertScheduledMessage(any()) }
        verify(exactly = 0) { alarmScheduler.schedule(any()) }
    }

    @Test
    fun `repeating reminder keeps the row and schedules the next occurrence`() = runBlocking {
        val reminder = scheduledMessage(repeatFrequency = ReminderRepeat.DAILY)
        coEvery { repository.getScheduledMessageById(reminder.id) } returns reminder

        val result = createUseCase()(reminder.id)

        assertNotNull(result)
        val delivered = result!!
        assertTrue(delivered.message.id != reminder.id)
        assertEquals(reminder.scheduledTimestamp, delivered.message.scheduledTimestamp)
        assertEquals(ReminderRepeat.DAILY, delivered.repeatFrequency)

        val expectedNext = epoch(LocalDateTime.of(2026, 6, 16, 9, 0))
        val updated = reminder.copy(scheduledTimestamp = expectedNext)
        coVerify(exactly = 1) { repository.insertMessage(delivered.message) }
        coVerify(exactly = 1) { repository.insertScheduledMessage(updated) }
        verify(exactly = 1) { alarmScheduler.schedule(updated) }
        coVerify(exactly = 0) { repository.deleteScheduledMessageById(any()) }
    }

    @Test
    fun `overdue repeating reminder skips missed occurrences`() = runBlocking {
        val reminder = scheduledMessage(
            scheduledTimestamp = epoch(LocalDateTime.of(2026, 6, 10, 9, 0)),
            repeatFrequency = ReminderRepeat.DAILY
        )
        coEvery { repository.getScheduledMessageById(reminder.id) } returns reminder

        createUseCase()(reminder.id)

        val expectedNext = epoch(LocalDateTime.of(2026, 6, 16, 9, 0))
        coVerify(exactly = 1) {
            repository.insertScheduledMessage(reminder.copy(scheduledTimestamp = expectedNext))
        }
        verify(exactly = 1) {
            alarmScheduler.schedule(reminder.copy(scheduledTimestamp = expectedNext))
        }
    }

    @Test
    fun `missing scheduled reminder does nothing`() = runBlocking {
        coEvery { repository.getScheduledMessageById(MessageId(99)) } returns null

        val result = createUseCase()(MessageId(99))

        assertNull(result)
        coVerify(exactly = 0) { repository.insertMessage(any()) }
        coVerify(exactly = 0) { repository.deleteScheduledMessageById(any()) }
        coVerify(exactly = 0) { repository.insertScheduledMessage(any()) }
        verify(exactly = 0) { alarmScheduler.schedule(any()) }
    }
}
