package off.kys.backtalk.domain.use_case

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.common.ThemeMode
import off.kys.backtalk.common.manager.AlarmScheduler
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.database.MessagesDatabase
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.repository.SyncRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WipeAppDataTest {

    private lateinit var context: Context
    private lateinit var database: MessagesDatabase
    private lateinit var preferences: BacktalkPreferences
    private val alarmScheduler: AlarmScheduler = mockk(relaxed = true)
    private val syncRepository: SyncRepository = mockk(relaxed = true)

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = BacktalkPreferences(context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `wipe really deletes messages, reminders, personas, preferences and files`() = runBlocking {
        val persona = PersonaEntity(
            id = "persona-1",
            name = "Ali",
            handle = "ali",
            createdAt = 100
        )
        val message = MessageEntity(
            id = MessageId(1),
            text = "Hello",
            timestamp = 1_000,
            repliedToId = null,
            personaId = persona.id
        )
        val reminder = ScheduledMessageEntity(
            id = MessageId(2),
            text = "Later",
            creationTimestamp = 1_000,
            scheduledTimestamp = 2_000,
            personaId = persona.id
        )
        database.personasDao().insertPersona(persona)
        database.messagesDao().insertMessage(message)
        database.scheduledMessagesDao().insertScheduledMessage(reminder)
        preferences.activePersonaId = persona.id
        preferences.themeMode = ThemeMode.DARK

        val mediaFile = File(context.filesDir, "media/photo.jpg").apply {
            parentFile?.mkdirs()
            writeText("image")
        }
        val pluginFile = File(context.filesDir, "plugins/example/manifest.lua").apply {
            parentFile?.mkdirs()
            writeText("return {}")
        }
        val cacheFile = File(context.cacheDir, "cached.bin").apply {
            parentFile?.mkdirs()
            writeText("cache")
        }
        assertTrue(mediaFile.exists())
        assertTrue(pluginFile.exists())
        assertTrue(cacheFile.exists())

        WipeAppData(
            context = context,
            messagesDao = database.messagesDao(),
            scheduledMessagesDao = database.scheduledMessagesDao(),
            personasDao = database.personasDao(),
            alarmScheduler = alarmScheduler,
            preferences = preferences,
            syncRepository = syncRepository
        ).invoke()

        assertTrue(database.messagesDao().getAllMessages().first().isEmpty())
        assertTrue(database.scheduledMessagesDao().getAllScheduledMessagesSync().isEmpty())
        assertTrue(database.personasDao().getAllPersonas().first().isEmpty())
        assertNull(preferences.activePersonaId)
        assertEquals(ThemeMode.AUTO, preferences.themeMode)
        verify { syncRepository.disconnectAll() }
        verify { alarmScheduler.cancel(reminder.id) }
        assertFalse(mediaFile.exists())
        assertFalse(pluginFile.exists())
        assertFalse(cacheFile.exists())
        assertEquals(0, context.filesDir.listFiles()?.size ?: 0)
    }
}
