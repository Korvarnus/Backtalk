package off.kys.backtalk.domain.use_case

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.database.MessagesDatabase
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.data.repository.SyncRepositoryImpl
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.sync.DeviceInfo
import off.kys.backtalk.sync.NsdHelper
import off.kys.backtalk.sync.SyncSocketManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class TwoDeviceSyncTest {

    private lateinit var dbA: MessagesDatabase
    private lateinit var dbB: MessagesDatabase
    private lateinit var repoA: SyncRepositoryImpl
    private lateinit var repoB: SyncRepositoryImpl

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        dbA = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .allowMainThreadQueries().build()
        dbB = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        if (::repoA.isInitialized) repoA.stopServer()
        if (::repoB.isInitialized) repoB.stopServer()
        if (::dbA.isInitialized) dbA.close()
        if (::dbB.isInitialized) dbB.close()
    }

    private fun createRepository(
        database: MessagesDatabase,
        deviceId: String,
        port: CompletableDeferred<Int>
    ): SyncRepositoryImpl {
        val preferences: BacktalkPreferences = mockk(relaxed = true)
        every { preferences.deviceId } returns deviceId
        every { preferences.pairedDevicesJson } returns "[]"
        val nsdHelper: NsdHelper = mockk(relaxed = true)
        every { nsdHelper.registerService(any(), any(), any()) } answers {
            port.complete(firstArg())
        }
        return SyncRepositoryImpl(
            preferences = preferences,
            nsdHelper = nsdHelper,
            socketManager = SyncSocketManager(),
            messagesDao = database.messagesDao(),
            personasDao = database.personasDao(),
            syncData = SyncData(database.messagesDao(), database.personasDao())
        )
    }

    @Test
    fun `two devices converge after mutual two-way sync with persona and message conflicts`() = runBlocking {
        val portA = CompletableDeferred<Int>()
        val portB = CompletableDeferred<Int>()
        repoA = createRepository(dbA, "device-a", portA)
        repoB = createRepository(dbB, "device-b", portB)
        repoA.startServer()
        repoB.startServer()
        val aPort = withTimeout(5_000) { portA.await() }
        val bPort = withTimeout(5_000) { portB.await() }

        val sharedPersonaOlder = PersonaEntity(
            id = "p-shared", name = "Shared Old", handle = "shared",
            createdAt = 100L, updatedAt = 100L
        )
        val sharedPersonaNewer = sharedPersonaOlder.copy(
            name = "Shared New", updatedAt = 200L
        )
        val onlyOnA = PersonaEntity(
            id = "p-a", name = "Only A", handle = "onlya",
            createdAt = 300L, updatedAt = 300L
        )
        val onlyOnB = PersonaEntity(
            id = "p-b", name = "Only B", handle = "onlyb",
            createdAt = 150L, updatedAt = 150L
        )
        dbA.personasDao().insertPersonas(listOf(sharedPersonaOlder, onlyOnA))
        dbB.personasDao().insertPersonas(listOf(sharedPersonaNewer, onlyOnB))

        val sharedMessageOlder = MessageEntity(
            id = MessageId(1), text = "Old text", timestamp = 1_000L, repliedToId = null,
            editedText = "A edit", editedAt = 2_000L
        )
        val sharedMessageNewer = MessageEntity(
            id = MessageId(1), text = "Old text", timestamp = 1_000L, repliedToId = null,
            editedText = "B edit", editedAt = 3_000L
        )
        val onlyMessageOnA = MessageEntity(
            id = MessageId(2), text = "Only A message", timestamp = 2_000L,
            repliedToId = null, personaId = onlyOnA.id
        )
        val onlyMessageOnB = MessageEntity(
            id = MessageId(3), text = "Only B message", timestamp = 3_000L,
            repliedToId = null, personaId = onlyOnB.id
        )
        dbA.messagesDao().insertMessages(listOf(sharedMessageOlder, onlyMessageOnA))
        dbB.messagesDao().insertMessages(listOf(sharedMessageNewer, onlyMessageOnB))

        val deviceBForA = DeviceInfo(
            id = "device-b", name = "B", address = "127.0.0.1", port = bPort,
            isPaired = true, isOnline = true
        )
        val deviceAForB = DeviceInfo(
            id = "device-a", name = "A", address = "127.0.0.1", port = aPort,
            isPaired = true, isOnline = true
        )

        assertTrue(repoA.syncWithDevice(deviceBForA).isSuccess)
        assertTrue(repoB.syncWithDevice(deviceAForB).isSuccess)

        val expectedPersonas = listOf(sharedPersonaNewer, onlyOnA, onlyOnB).sortedBy { it.createdAt }
        val expectedMessages = listOf(
            sharedMessageNewer,
            onlyMessageOnA,
            onlyMessageOnB
        ).sortedBy { it.timestamp }

        val personasA = dbA.personasDao().getAllPersonas().first().sortedBy { it.createdAt }
        val personasB = dbB.personasDao().getAllPersonas().first().sortedBy { it.createdAt }
        assertEquals(expectedPersonas, personasA)
        assertEquals(expectedPersonas, personasB)

        val messagesA = dbA.messagesDao().getAllMessagesSync().sortedBy { it.timestamp }
        val messagesB = dbB.messagesDao().getAllMessagesSync().sortedBy { it.timestamp }
        assertEquals(expectedMessages, messagesA)
        assertEquals(expectedMessages, messagesB)
    }
}
