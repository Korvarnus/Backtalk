package off.kys.backtalk.data.repository

import android.app.Application
import android.net.nsd.NsdServiceInfo
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.dao.MessagesDao
import off.kys.backtalk.data.local.dao.PersonasDao
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.domain.model.BackupData
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.use_case.SyncData
import off.kys.backtalk.sync.DeviceInfo
import off.kys.backtalk.sync.NsdHelper
import off.kys.backtalk.sync.SyncPacket
import off.kys.backtalk.sync.SyncSocketManager
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class SyncRepositoryImplTest {

    private val preferences: BacktalkPreferences = mockk(relaxed = true)
    private val nsdHelper: NsdHelper = mockk(relaxed = true)
    private val socketManager: SyncSocketManager = mockk(relaxed = true)
    private val messagesDao: MessagesDao = mockk(relaxed = true)
    private val personasDao: PersonasDao = mockk(relaxed = true)
    private val syncData: SyncData = mockk(relaxed = true)

    private val localMessage = MessageEntity(
        id = MessageId(1), text = "local", timestamp = 100L, repliedToId = null
    )
    private val localPersona = PersonaEntity(
        id = "p1", name = "Local", handle = "local", createdAt = 100L, updatedAt = 100L
    )
    private val remotePersona = PersonaEntity(
        id = "p2", name = "Remote", handle = "remote", createdAt = 200L, updatedAt = 200L
    )
    private val remoteData = BackupData(
        messages = listOf(MessageId(2).let {
            MessageEntity(id = it, text = "remote", timestamp = 200L, repliedToId = null)
        }),
        preferences = emptyMap(),
        personas = listOf(remotePersona)
    )

    private fun createRepository(pairedDevicesJson: String = "[]"): SyncRepositoryImpl {
        every { preferences.pairedDevicesJson } returns pairedDevicesJson
        every { preferences.deviceId } returns "self"
        every { messagesDao.getAllMessages() } returns flowOf(listOf(localMessage))
        every { personasDao.getAllPersonas() } returns flowOf(listOf(localPersona))
        runBlocking { coEvery { syncData.invoke(any()) } returns Unit }
        return SyncRepositoryImpl(
            preferences = preferences,
            nsdHelper = nsdHelper,
            socketManager = socketManager,
            messagesDao = messagesDao,
            personasDao = personasDao,
            syncData = syncData
        )
    }

    private fun stubSuccessfulExchange() {
        coEvery {
            socketManager.sendPacketWithRetry(
                "10.0.0.2",
                9000,
                match<SyncPacket.DataUpdate> { packet ->
                    packet.backupData.messages == listOf(localMessage) &&
                        packet.backupData.personas == listOf(localPersona)
                },
                any(),
                any()
            )
        } returns SyncPacket.Ack(success = true)
        coEvery {
            socketManager.sendPacketWithRetry(
                "10.0.0.2",
                9000,
                match<SyncPacket.SyncRequest> { it.requesterId == "self" },
                any(),
                any()
            )
        } returns SyncPacket.DataUpdate(remoteData)
    }

    @Test
    fun `syncWithDevice pushes local data then pulls and applies the remote snapshot`() = runBlocking {
        stubSuccessfulExchange()
        val repository = createRepository(
            """[{"id":"peer","name":"Peer","address":"10.0.0.2","port":9000,""" +
                """"lastSyncTimestamp":0,"lastSeenTimestamp":123,"isPaired":true,"isOnline":true}]"""
        )
        val device = DeviceInfo(
            id = "peer",
            name = "Peer",
            address = "10.0.0.2",
            port = 9000,
            isPaired = true,
            isOnline = true
        )

        val result = repository.syncWithDevice(device)

        assertTrue(result.isSuccess)
        coVerify {
            socketManager.sendPacketWithRetry(
                "10.0.0.2",
                9000,
                any<SyncPacket.DataUpdate>(),
                any(),
                any()
            )
        }
        coVerify {
            socketManager.sendPacketWithRetry(
                "10.0.0.2",
                9000,
                any<SyncPacket.SyncRequest>(),
                any(),
                any()
            )
        }
        coVerify(exactly = 1) { syncData.invoke(remoteData) }
        assertTrue(repository.pairedDevices.value.first { it.id == "peer" }.lastSyncTimestamp > 0)
    }

    @Test
    fun `paired device found during discovery starts a two-way sync automatically`() = runBlocking {
        val pairedJson = """[{"id":"Peer","name":"Peer","address":"10.0.0.2","port":9000,""" +
            """"lastSyncTimestamp":0,"lastSeenTimestamp":123,"isPaired":true,"isOnline":false}]"""
        val repository = createRepository(pairedJson)
        stubSuccessfulExchange()
        val discovered = slot<(NsdServiceInfo) -> Unit>()
        every { nsdHelper.discoverServices(capture(discovered), any()) } returns Unit

        val serviceInfo = mockk<NsdServiceInfo>(relaxed = true)
        every { serviceInfo.attributes } returns emptyMap()
        every { serviceInfo.serviceName } returns "Peer"
        every { serviceInfo.port } returns 9000
        every { serviceInfo.host } returns InetAddress.getByName("10.0.0.2")

        repository.startDiscovery()
        try {
            discovered.captured.invoke(serviceInfo)

            val deadline = System.currentTimeMillis() + 5_000
            var synced = false
            while (System.currentTimeMillis() < deadline) {
                try {
                    coVerify(exactly = 1) { syncData.invoke(remoteData) }
                    synced = true
                    break
                } catch (_: AssertionError) {
                    Thread.sleep(20)
                }
            }
            assertTrue("the paired device never synced automatically", synced)
            coVerify {
                socketManager.sendPacketWithRetry(
                    "10.0.0.2",
                    9000,
                    any<SyncPacket.DataUpdate>(),
                    any(),
                    any()
                )
            }
            coVerify {
                socketManager.sendPacketWithRetry(
                    "10.0.0.2",
                    9000,
                    any<SyncPacket.SyncRequest>(),
                    any(),
                    any()
                )
            }
        } finally {
            repository.stopDiscovery()
            verify { nsdHelper.stopDiscovery() }
        }
    }
}
