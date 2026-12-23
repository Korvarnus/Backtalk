package off.kys.backtalk.data.local

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.data.local.database.MessagesDatabase
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.data.local.migrations.MIGRATION_10_11
import off.kys.backtalk.data.local.migrations.MIGRATION_11_12
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Migration10To11Test {

    private lateinit var context: Context
    private lateinit var database: MessagesDatabase
    private val databaseName = "migration-10-11.db"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getDatabasePath(databaseName).let { file ->
            file.parentFile?.mkdirs()
            if (file.exists()) file.delete()
        }
        createVersion10Database(context.getDatabasePath(databaseName).absolutePath)
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        context.getDatabasePath(databaseName).delete()
    }

    private fun createVersion10Database(path: String) {
        val db = SQLiteDatabase.openOrCreateDatabase(path, null)
        db.use { sqlite ->
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `messages` (" +
                    "`id` INTEGER NOT NULL, `text` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, " +
                    "`editedText` TEXT, `editedAt` INTEGER, `voicePath` TEXT, `voiceDuration` INTEGER, " +
                    "`waveformData` TEXT, `isReminder` INTEGER NOT NULL, " +
                    "`originalCreationTimestamp` INTEGER, `scheduledTimestamp` INTEGER, " +
                    "`isPinned` INTEGER NOT NULL, `mediaPath` TEXT, `mediaPaths` TEXT, " +
                    "`mediaType` TEXT, `personaId` TEXT, `value` INTEGER, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `scheduled_messages` (" +
                    "`id` INTEGER NOT NULL, `text` TEXT NOT NULL, `creationTimestamp` INTEGER NOT NULL, " +
                    "`scheduledTimestamp` INTEGER NOT NULL, `mediaPath` TEXT, `mediaPaths` TEXT, " +
                    "`mediaType` TEXT, `personaId` TEXT, `value` INTEGER, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `personas` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `handle` TEXT NOT NULL, " +
                    "`bio` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)"
            )
            sqlite.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                    "VALUES(42, '9acdde1aaae433f2a1bc210d6639cd23')"
            )
            sqlite.execSQL(
                "INSERT INTO personas (id, name, handle, bio, createdAt) " +
                    "VALUES ('p-old', 'Old Persona', 'old', 'bio', 12345)"
            )
            sqlite.execSQL(
                "INSERT INTO messages (id, text, timestamp, isReminder, isPinned, personaId, value) " +
                    "VALUES (1, 'Old message', 5000, 0, 0, 'p-old', 1)"
            )
            sqlite.execSQL(
                "INSERT INTO scheduled_messages (id, text, creationTimestamp, scheduledTimestamp, personaId, value) " +
                    "VALUES (2, 'Old reminder', 6000, 7000, 'p-old', 2)"
            )
            sqlite.version = 10
        }
    }

    @Test
    fun `migration 10 to 12 keeps existing data and adds repeat frequency`() = runBlocking {
        database = Room.databaseBuilder(context, MessagesDatabase::class.java, databaseName)
            .addMigrations(MIGRATION_10_11, MIGRATION_11_12)
            .allowMainThreadQueries()
            .build()

        val persona = database.personasDao().getAllPersonasSync().single()
        assertEquals("p-old", persona.id)
        assertEquals("Old Persona", persona.name)
        assertEquals(12345L, persona.createdAt)
        assertEquals(12345L, persona.updatedAt)

        val message = database.messagesDao().getAllMessagesSync().single()
        assertEquals("Old message", message.text)
        assertEquals("p-old", message.personaId)

        val reminders = database.scheduledMessagesDao().getAllScheduledMessagesSync()
        assertEquals(1, reminders.size)
        assertEquals("Old reminder", reminders.single().text)
        assertNull(reminders.single().repeatFrequency)

        database.scheduledMessagesDao().insertScheduledMessage(
            reminders.single().copy(id = MessageId(3), repeatFrequency = ReminderRepeat.WEEKLY)
        )
        assertEquals(
            ReminderRepeat.WEEKLY,
            database.scheduledMessagesDao().getScheduledMessage(MessageId(3))?.repeatFrequency
        )

        database.personasDao().insertPersona(
            PersonaEntity(
                id = "p-new",
                name = "New Persona",
                handle = "new",
                createdAt = 20000L,
                updatedAt = 25000L
            )
        )
        val all = database.personasDao().getAllPersonas().first()
        assertTrue(all.any { it.id == "p-new" && it.updatedAt == 25000L })
    }
}
