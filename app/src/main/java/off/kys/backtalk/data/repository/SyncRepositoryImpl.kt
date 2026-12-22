package off.kys.backtalk.data.repository

import android.os.Build
import android.os.ext.SdkExtensions
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.dao.MessagesDao
import off.kys.backtalk.data.local.dao.PersonasDao
import off.kys.backtalk.domain.model.BackupData
import off.kys.backtalk.domain.repository.SyncRepository
import off.kys.backtalk.domain.use_case.SyncData
import off.kys.backtalk.sync.DeviceInfo
import off.kys.backtalk.sync.NsdHelper
import off.kys.backtalk.sync.SyncErrorCode
import off.kys.backtalk.sync.SyncException
import off.kys.backtalk.sync.SyncPacket
import off.kys.backtalk.sync.SyncSocketManager
import java.util.concurrent.ConcurrentHashMap

class SyncRepositoryImpl(
    private val preferences: BacktalkPreferences,
    private val nsdHelper: NsdHelper,
    private val socketManager: SyncSocketManager,
    private val messagesDao: MessagesDao,
    private val personasDao: PersonasDao,
    private val syncData: SyncData
) : SyncRepository {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            Log.e(TAG, "Unhandled error in sync scope", error)
        }
    )
    private val json = Json { ignoreUnknownKeys = true }

    private val _discoveredDevices = MutableStateFlow<List<DeviceInfo>>(emptyList())
    override val discoveredDevices = _discoveredDevices.asStateFlow()

    private val _pairedDevices = MutableStateFlow(loadPairedDevices())
    override val pairedDevices = _pairedDevices.asStateFlow()

    @Volatile
    private var incomingRequestCallback: ((DeviceInfo) -> Unit)? = null

    @Volatile
    private var pendingPairingPin: String? = null

    @Volatile
    private var pendingPairingDevice: DeviceInfo? = null
    private var pairingResponseDeferred: CompletableDeferred<Boolean>? = null

    private val syncMutex = Mutex()
    private val autoSyncJobs = ConcurrentHashMap<String, Job>()
    private val lastAutoSyncStart = ConcurrentHashMap<String, Long>()
    private var autoSyncTicker: Job? = null

    private fun loadPairedDevices(): List<DeviceInfo> = try {
        json.decodeFromString<List<DeviceInfo>>(preferences.pairedDevicesJson ?: "[]")
    } catch (e: Exception) {
        Log.e(TAG, "Corrupted paired devices store; starting with an empty pairing list", e)
        emptyList()
    }

    /**
     * Applies [transform] to the paired device list atomically, then persists the result.
     * Device info arrives from NSD callbacks, socket threads and the UI thread at the same time,
     * so a plain read-modify-write would drop updates.
     */
    private fun updatePairedDevices(transform: (List<DeviceInfo>) -> List<DeviceInfo>) {
        _pairedDevices.update(transform)
        preferences.pairedDevicesJson = json.encodeToString(_pairedDevices.value)
    }

    override fun startDiscovery() {
        nsdHelper.discoverServices(
            onDeviceDiscovered = { serviceInfo ->
                val deviceId =
                    serviceInfo.attributes["deviceId"]?.let { String(it) }
                        ?: serviceInfo.serviceName

                val hostAddress =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && SdkExtensions.getExtensionVersion(
                            Build.VERSION_CODES.TIRAMISU
                        ) >= 7
                    ) {
                        serviceInfo.hostAddresses.firstOrNull()?.hostAddress
                    } else {
                        @Suppress("DEPRECATION")
                        serviceInfo.host.hostAddress
                    }


                val device = DeviceInfo(
                    id = deviceId,
                    name = serviceInfo.serviceName,
                    address = hostAddress,
                    port = serviceInfo.port,
                    lastSeenTimestamp = System.currentTimeMillis(),
                    isOnline = true
                )

                // Auto-update paired device info
                updateDeviceStatus(device, true)
                startAutoSync(_pairedDevices.value.firstOrNull { it.id == device.id })

                if (_discoveredDevices.value.none { it.id == device.id }) {
                    _discoveredDevices.value += device
                } else {
                    _discoveredDevices.value = _discoveredDevices.value.map {
                        if (it.id == device.id) device else it
                    }
                }
            },
            onDeviceLost = { serviceInfo ->
                val deviceName = serviceInfo.serviceName
                _discoveredDevices.value.find { it.name == deviceName }?.let { device ->
                    _discoveredDevices.value = _discoveredDevices.value.map {
                        if (it.id == device.id) it.copy(isOnline = false) else it
                    }
                    updateDeviceStatus(device, false)
                }
            }
        )

        // Periodic two-way sync while discovery keeps the server reachable.
        autoSyncTicker?.cancel()
        autoSyncTicker = scope.launch {
            while (isActive) {
                delay(AUTO_SYNC_INTERVAL_MS)
                _pairedDevices.value
                    .filter { it.isPaired && it.isOnline && it.address != null }
                    .forEach(::startAutoSync)
            }
        }
    }

    override fun stopDiscovery() {
        nsdHelper.stopDiscovery()
        autoSyncTicker?.cancel()
        autoSyncTicker = null
    }

    override fun startServer() {
        scope.launch {
            val port = socketManager.startServer { packet ->
                handleIncomingPacket(packet)
            }
            nsdHelper.registerService(port, Build.MODEL, preferences.deviceId)
        }
    }

    private suspend fun handleIncomingPacket(packet: SyncPacket): SyncPacket? = when (packet) {
        is SyncPacket.PairingRequest -> {
            val device = DeviceInfo(
                id = packet.deviceId,
                name = packet.deviceName,
                isOnline = true,
                lastSeenTimestamp = System.currentTimeMillis()
            )

            // Cancel any previous pending request
            pairingResponseDeferred?.cancel()

            pendingPairingDevice = device
            val deferred = CompletableDeferred<Boolean>()
            pairingResponseDeferred = deferred
            incomingRequestCallback?.invoke(device)

            // Wait for user to accept or refuse
            val accepted = withTimeoutOrNull(60000) {
                deferred.await()
            } ?: false

            SyncPacket.PairingResponse(accepted = accepted)
        }

        is SyncPacket.PinVerification -> {
            val pairingDevice = pendingPairingDevice
            if (packet.pin == pendingPairingPin && pairingDevice != null) {
                val pairedDevice = pairingDevice.copy(
                    isPaired = true,
                    isOnline = true,
                    lastSeenTimestamp = System.currentTimeMillis()
                )
                updatePairedDevices { current ->
                    current.filter { it.id != pairedDevice.id } + pairedDevice
                }
                pendingPairingPin = null
                pendingPairingDevice = null
                startAutoSync(_pairedDevices.value.firstOrNull { it.id == pairedDevice.id })
                SyncPacket.PinVerificationResponse(success = true)
            } else {
                SyncPacket.PinVerificationResponse(success = false)
            }
        }

        is SyncPacket.DataUpdate -> {
            syncData(packet.backupData)
            SyncPacket.Ack(success = true)
        }

        is SyncPacket.SyncRequest -> {
            // Someone is requesting our data (Pull sync)
            updateDeviceStatusById(packet.requesterId)
            val messages = messagesDao.getAllMessages().first()
            val personas = personasDao.getAllPersonas().first()
            val backupData = BackupData(
                messages = messages,
                preferences = emptyMap(),
                personas = personas
            )
            SyncPacket.DataUpdate(backupData)
        }

        is SyncPacket.Disconnect -> {
            updatePairedDevices { current -> current.filter { it.id != packet.deviceId } }
            SyncPacket.Ack(success = true)
        }

        else -> null
    }

    override fun stopServer() {
        socketManager.stopServer()
        nsdHelper.unregisterService()
    }

    override suspend fun requestPairing(device: DeviceInfo): Result<Boolean> {
        val address = device.address
            ?: return Result.failure(SyncException(SyncErrorCode.DEVICE_NOT_FOUND))
        val request = SyncPacket.PairingRequest(
            deviceName = Build.MODEL,
            deviceId = preferences.deviceId
        )
        val response = socketManager.sendPacketWithRetry(address, device.port, request)
        return when (response) {
            is SyncPacket.PairingResponse -> {
                if (response.accepted) {
                    updateDeviceStatus(device, true)
                    Result.success(true)
                } else {
                    Result.failure(SyncException(SyncErrorCode.PAIRING_REFUSED))
                }
            }
            is SyncPacket.Error -> {
                Result.failure(SyncException(response.errorCode, response.message))
            }
            else -> {
                Result.failure(SyncException(SyncErrorCode.CONNECTION_FAILED))
            }
        }
    }

    override suspend fun verifyPin(device: DeviceInfo, pin: String): Result<Boolean> {
        val address = device.address
            ?: return Result.failure(SyncException(SyncErrorCode.DEVICE_NOT_FOUND))
        val request = SyncPacket.PinVerification(pin)
        val response = socketManager.sendPacketWithRetry(address, device.port, request)
        return when (response) {
            is SyncPacket.PinVerificationResponse -> {
                if (response.success) {
                    val pairedDevice = device.copy(
                        isPaired = true,
                        isOnline = true,
                        lastSeenTimestamp = System.currentTimeMillis()
                    )
                    updatePairedDevices { current ->
                        current.filter { it.id != pairedDevice.id } + pairedDevice
                    }
                    startAutoSync(_pairedDevices.value.firstOrNull { it.id == pairedDevice.id })
                    Result.success(true)
                } else {
                    Result.failure(SyncException(SyncErrorCode.INVALID_PIN))
                }
            }
            is SyncPacket.Error -> {
                Result.failure(SyncException(response.errorCode, response.message))
            }
            else -> {
                Result.failure(SyncException(SyncErrorCode.CONNECTION_FAILED))
            }
        }
    }

    /**
     * Two-way sync: pushes local data, then pulls the merged remote snapshot.
     * Both sides resolve conflicts by newest modification time.
     */
    override suspend fun syncWithDevice(device: DeviceInfo): Result<Unit> = syncMutex.withLock {
        val address = device.address
            ?: return@withLock Result.failure(SyncException(SyncErrorCode.DEVICE_NOT_FOUND))
        try {
            val backupData = BackupData(
                messages = messagesDao.getAllMessages().first(),
                preferences = emptyMap(),
                personas = personasDao.getAllPersonas().first()
            )
            val pushResponse = socketManager.sendPacketWithRetry(
                address,
                device.port,
                SyncPacket.DataUpdate(backupData)
            )
            when (pushResponse) {
                is SyncPacket.Ack -> if (!pushResponse.success) {
                    updateDeviceStatus(device, false)
                    return@withLock Result.failure(SyncException(SyncErrorCode.SYNC_FAILED))
                }
                is SyncPacket.Error -> {
                    updateDeviceStatus(device, false)
                    return@withLock Result.failure(
                        SyncException(pushResponse.errorCode, pushResponse.message)
                    )
                }
                else -> {
                    updateDeviceStatus(device, false)
                    return@withLock Result.failure(SyncException(SyncErrorCode.CONNECTION_FAILED))
                }
            }
            pullFromDevice(device, address)
        } catch (e: Exception) {
            updateDeviceStatus(device, false)
            Result.failure(e)
        }
    }

    override suspend fun pullSync(device: DeviceInfo): Result<Unit> = syncMutex.withLock {
        val address = device.address
            ?: return@withLock Result.failure(SyncException(SyncErrorCode.DEVICE_NOT_FOUND))
        try {
            pullFromDevice(device, address)
        } catch (e: Exception) {
            updateDeviceStatus(device, false)
            Result.failure(e)
        }
    }

    private suspend fun pullFromDevice(device: DeviceInfo, address: String): Result<Unit> {
        val request = SyncPacket.SyncRequest(requesterId = preferences.deviceId)
        val response = socketManager.sendPacketWithRetry(address, device.port, request)
        return when (response) {
            is SyncPacket.DataUpdate -> {
                syncData(response.backupData)
                markSynced(device)
                Result.success(Unit)
            }
            is SyncPacket.Error -> {
                updateDeviceStatus(device, false)
                Result.failure(SyncException(response.errorCode, response.message))
            }
            else -> {
                updateDeviceStatus(device, false)
                Result.failure(SyncException(SyncErrorCode.CONNECTION_FAILED))
            }
        }
    }

    private fun startAutoSync(device: DeviceInfo?) {
        if (device == null || !device.isPaired || !device.isOnline || device.address == null) return
        val now = System.currentTimeMillis()
        val last = lastAutoSyncStart[device.id] ?: 0L
        if (now - last < AUTO_SYNC_COOLDOWN_MS) return
        if (autoSyncJobs[device.id]?.isActive == true) return
        lastAutoSyncStart[device.id] = now
        autoSyncJobs[device.id] = scope.launch {
            syncWithDevice(device)
        }
    }

    private fun markSynced(device: DeviceInfo) {
        val now = System.currentTimeMillis()
        updatePairedDevices { paired ->
            if (paired.none { it.id == device.id }) paired
            else paired.map {
                if (it.id == device.id) it.copy(
                    address = device.address ?: it.address,
                    port = if (device.port != 0) device.port else it.port,
                    isOnline = true,
                    lastSeenTimestamp = now,
                    lastSyncTimestamp = now
                ) else it
            }
        }
    }

    private fun updateDeviceStatus(device: DeviceInfo, isOnline: Boolean) {
        updatePairedDevices { paired ->
            if (paired.none { it.id == device.id }) paired
            else paired.map {
                if (it.id == device.id) it.copy(
                    address = device.address ?: it.address,
                    port = if (device.port != 0) device.port else it.port,
                    isOnline = isOnline,
                    lastSeenTimestamp = if (isOnline) System.currentTimeMillis() else it.lastSeenTimestamp
                ) else it
            }
        }
    }

    private fun updateDeviceStatusById(deviceId: String) {
        updatePairedDevices { paired ->
            if (paired.none { it.id == deviceId }) paired
            else paired.map {
                if (it.id == deviceId) it.copy(
                    isOnline = true,
                    lastSeenTimestamp = System.currentTimeMillis()
                ) else it
            }
        }
    }

    override fun cleanupInvalidDevices() {
        val now = System.currentTimeMillis()
        val oneWeek = 7 * 24 * 60 * 60 * 1000L
        updatePairedDevices { current ->
            val kept = current.filter { it.isOnline || (now - it.lastSeenTimestamp < oneWeek) }
            if (kept.size == current.size) current else kept
        }
    }

    override fun disconnectDevice(device: DeviceInfo) {
        scope.launch {
            if (device.address != null) {
                socketManager.sendPacket(
                    device.address,
                    device.port,
                    SyncPacket.Disconnect(preferences.deviceId)
                )
            }
        }
        updatePairedDevices { current -> current.filter { it.id != device.id } }
    }

    override fun disconnectAll() {
        val devices = _pairedDevices.value
        scope.launch {
            devices.forEach { device ->
                if (device.address != null) {
                    socketManager.sendPacket(
                        device.address,
                        device.port,
                        SyncPacket.Disconnect(preferences.deviceId)
                    )
                }
            }
        }
        updatePairedDevices { emptyList() }
    }

    override fun onIncomingPairingRequest(callback: (DeviceInfo) -> Unit) {
        incomingRequestCallback = callback
    }

    override fun removeIncomingPairingRequestCallback(callback: (DeviceInfo) -> Unit) {
        if (incomingRequestCallback === callback) {
            incomingRequestCallback = null
        }
    }

    override fun acceptPairingRequest(pin: String) {
        pendingPairingPin = pin
        pairingResponseDeferred?.complete(true)
    }

    override fun refusePairingRequest() {
        pairingResponseDeferred?.complete(false)
        pendingPairingDevice = null
        pendingPairingPin = null
    }

    override fun generatePin(): String = socketManager.generatePin()

    private companion object {
        const val TAG = "SyncRepository"
        const val AUTO_SYNC_COOLDOWN_MS = 10_000L
        const val AUTO_SYNC_INTERVAL_MS = 30_000L
    }
}
