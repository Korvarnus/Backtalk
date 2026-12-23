package off.kys.backtalk.domain.use_case

import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.common.manager.AlarmScheduler
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.domain.repository.MessagesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleMessageUseCaseTest {

    private val repository: MessagesRepository = mockk(relaxed = true)
    private val alarmScheduler: AlarmScheduler = mockk(relaxed = true)
    private val useCase = ScheduleMessageUseCase(repository, alarmScheduler)

    @Test
    fun `scheduling with a repeat frequency stores it and sets the alarm`() = runBlocking {
        val slot = slot<ScheduledMessageEntity>()

        useCase(
            text = "Daily note",
            scheduledTime = 5_000L,
            personaId = "p1",
            repeatFrequency = ReminderRepeat.DAILY
        )

        coVerify(exactly = 1) { repository.insertScheduledMessage(capture(slot)) }
        verify(exactly = 1) { alarmScheduler.schedule(slot.captured) }
        assertEquals("Daily note", slot.captured.text)
        assertEquals(5_000L, slot.captured.scheduledTimestamp)
        assertEquals("p1", slot.captured.personaId)
        assertEquals(ReminderRepeat.DAILY, slot.captured.repeatFrequency)
    }

    @Test
    fun `scheduling without a repeat frequency stores a one-time reminder`() = runBlocking {
        val slot = slot<ScheduledMessageEntity>()

        useCase(text = "One time", scheduledTime = 6_000L)

        coVerify(exactly = 1) { repository.insertScheduledMessage(capture(slot)) }
        verify(exactly = 1) { alarmScheduler.schedule(slot.captured) }
        assertNull(slot.captured.repeatFrequency)
    }
}
