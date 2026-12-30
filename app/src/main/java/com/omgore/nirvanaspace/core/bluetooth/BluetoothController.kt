package com.omgore.nirvanaspace.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import com.omgore.nirvanaspace.domain.usecase.BatteryHealthEvaluator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages real Android Bluetooth discovery, paired audio devices, A2DP/HFP/LE Audio profile states,
 * and standard battery telemetry (ACTION_BATTERY_LEVEL_CHANGED + one-shot BLE GATT 0x180F/0x2A19).
 *
 * Thread-safe and strictly avoids fabricating connection states or battery percentages.
 */
class BluetoothController(context: Context) {

    private val appContext = context.applicationContext
    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    fun currentAdapter(): BluetoothAdapter? = bluetoothAdapter

    fun applyVendorBattery(address: String, telemetry: BatteryTelemetry) {
        if (!telemetry.hasAnyLevel) return
        batteryByAddress[address] = telemetry
        refresh()
    }

    private val stateLock = Any()

    @Volatile
    private var monitoringActive = false

    @Volatile
    private var a2dpProxy: BluetoothA2dp? = null

    @Volatile
    private var headsetProxy: BluetoothHeadset? = null

    @Volatile
    private var leAudioProxy: BluetoothProfile? = null

    private var a2dpBinding = false
    private var headsetBinding = false
    private var leAudioBinding = false

    private var activeBatteryGatt: BluetoothGatt? = null
    private var activeBatteryGattAddress: String? = null
    private var receiversRegistered = false

    private val batteryByAddress = ConcurrentHashMap<String, BatteryTelemetry>()
    private val rssiByAddress = ConcurrentHashMap<String, Int>()
    private val discoveredByAddress = ConcurrentHashMap<String, BluetoothAudioDevice>()
    private val gattProbedAddresses = ConcurrentHashMap.newKeySet<String>()

    private val _snapshot = MutableStateFlow(BluetoothSnapshot())
    val snapshot: StateFlow<BluetoothSnapshot> = _snapshot.asStateFlow()

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            val adapter = bluetoothAdapter
            synchronized(stateLock) {
                if (!monitoringActive) {
                    runCatching { adapter?.closeProfileProxy(profile, proxy) }
                    when (profile) {
                        BluetoothProfile.A2DP -> a2dpBinding = false
                        BluetoothProfile.HEADSET -> headsetBinding = false
                        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && profile == BluetoothProfile.LE_AUDIO) {
                            leAudioBinding = false
                        }
                    }
                    return
                }
                when (profile) {
                    BluetoothProfile.A2DP -> {
                        a2dpProxy?.let { old -> if (old !== proxy) runCatching { adapter?.closeProfileProxy(profile, old) } }
                        a2dpProxy = proxy as? BluetoothA2dp
                        a2dpBinding = false
                    }
                    BluetoothProfile.HEADSET -> {
                        headsetProxy?.let { old -> if (old !== proxy) runCatching { adapter?.closeProfileProxy(profile, old) } }
                        headsetProxy = proxy as? BluetoothHeadset
                        headsetBinding = false
                    }
                    else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && profile == BluetoothProfile.LE_AUDIO) {
                        leAudioProxy?.let { old -> if (old !== proxy) runCatching { adapter?.closeProfileProxy(profile, old) } }
                        leAudioProxy = proxy
                        leAudioBinding = false
                    }
                }
            }
            refresh()
        }

        override fun onServiceDisconnected(profile: Int) {
            synchronized(stateLock) {
                when (profile) {
                    BluetoothProfile.A2DP -> {
                        a2dpProxy = null
                        a2dpBinding = false
                    }
                    BluetoothProfile.HEADSET -> {
                        headsetProxy = null
                        headsetBinding = false
                    }
                    else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && profile == BluetoothProfile.LE_AUDIO) {
                        leAudioProxy = null
                        leAudioBinding = false
                    }
                }
            }
            refresh()
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED,
                ACTION_A2DP_ACTIVE_DEVICE_CHANGED,
                ACTION_A2DP_CODEC_CONFIG_CHANGED,
                BluetoothDevice.ACTION_UUID,
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device = extractDevice(intent)
                    if (intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED && device != null) {
                        val address = safeAddress(device)
                        batteryByAddress.remove(address)
                        gattProbedAddresses.remove(address)
                        closeBatteryGattIfMatches(address)
                    }
                    if (intent.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED && device != null) {
                        val address = safeAddress(device)
                        val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                        if (bondState == BluetoothDevice.BOND_BONDED) {
                            discoveredByAddress.remove(address)
                        }
                    }
                    refresh()
                    if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED &&
                        device != null &&
                        PermissionHelper.hasBluetoothConnect(appContext) &&
                        runCatching { isAudioCapableDevice(device) }.getOrDefault(false)
                    ) {
                        probeGattBatteryIfSupported(device)
                    }
                }

                ACTION_BATTERY_LEVEL_CHANGED -> {
                    val device = extractDevice(intent)
                    val rawLevel = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
                    val sanitized = BatteryHealthEvaluator.sanitizePercent(rawLevel)
                    if (device != null && sanitized != null) {
                        batteryByAddress[safeAddress(device)] = BatteryTelemetry(
                            overallPercent = sanitized,
                            source = "Bluetooth HFP Battery Event"
                        )
                        refresh()
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _snapshot.update { it.copy(isScanning = true, statusMessage = "Scanning for Bluetooth audio devices…") }
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _snapshot.update { prev ->
                        val count = prev.discoveredDevices.size
                        prev.copy(
                            isScanning = false,
                            statusMessage = if (count == 0) {
                                "Scan finished. No new audio devices found."
                            } else {
                                "Found $count nearby audio device(s)."
                            }
                        )
                    }
                }

                BluetoothDevice.ACTION_FOUND -> {
                    val device = extractDevice(intent) ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    handleDiscoveredDevice(device, rssi)
                }
            }
        }
    }

    fun startMonitoring() {
        synchronized(stateLock) {
            if (monitoringActive) return
            monitoringActive = true
        }
        registerReceiversIfNeeded()
        bindProfileProxies()
        refresh()
    }

    fun stopMonitoring() {
        synchronized(stateLock) {
            if (!monitoringActive) return
            monitoringActive = false
        }
        stopDiscovery()
        closeBatteryGatt()
        unbindProfileProxies()
        unregisterReceiversIfNeeded()
    }

    @SuppressLint("MissingPermission")
    fun refresh() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _snapshot.value = BluetoothSnapshot(
                status = BluetoothAdapterStatus.UnsupportedHardware,
                statusMessage = "Bluetooth hardware is unavailable on this device.",
                lastUpdatedMillis = System.currentTimeMillis()
            )
            return
        }

        if (!PermissionHelper.hasBluetoothConnect(appContext)) {
            _snapshot.value = BluetoothSnapshot(
                status = BluetoothAdapterStatus.MissingPermission,
                statusMessage = "Grant Nearby Devices permission to view paired audio devices.",
                lastUpdatedMillis = System.currentTimeMillis()
            )
            return
        }

        val isEnabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!isEnabled) {
            gattProbedAddresses.clear()
            batteryByAddress.clear()
            closeBatteryGatt()
            _snapshot.value = BluetoothSnapshot(
                status = BluetoothAdapterStatus.Disabled,
                statusMessage = "Bluetooth is turned off.",
                lastUpdatedMillis = System.currentTimeMillis()
            )
            return
        }

        if (monitoringActive) {
            bindProfileProxies()
        }

        val paired = try {
            adapter.bondedDevices.orEmpty()
                .filter { isAudioCapableDevice(it) }
                .map { mapToModel(it) }
                .sortedWith(
                    compareByDescending<BluetoothAudioDevice> { it.isConnected }
                        .thenByDescending { it.connectionState == DeviceConnectionState.CONNECTING }
                        .thenBy { it.displayName.lowercase() }
                )
        } catch (_: SecurityException) {
            _snapshot.value = BluetoothSnapshot(
                status = BluetoothAdapterStatus.MissingPermission,
                statusMessage = "Bluetooth permission was denied.",
                lastUpdatedMillis = System.currentTimeMillis()
            )
            return
        }

        val connected = paired.firstOrNull { it.isConnected }
        if (connected != null &&
            connected.battery.overallPercent == null &&
            connected.address !in gattProbedAddresses
        ) {
            val rawDevice = runCatching { adapter.getRemoteDevice(connected.address) }.getOrNull()
            if (rawDevice != null) {
                probeGattBatteryIfSupported(rawDevice)
            }
        }

        val pairedAddresses = paired.map { it.address }.toSet()
        val discovered = discoveredByAddress.values
            .filter { it.address !in pairedAddresses }
            .sortedByDescending { it.rssiDbm ?: Int.MIN_VALUE }

        _snapshot.update { prev ->
            prev.copy(
                status = BluetoothAdapterStatus.Ready,
                pairedDevices = paired,
                discoveredDevices = discovered,
                connectedDevice = connected,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(): Boolean {
        val adapter = bluetoothAdapter ?: run {
            _snapshot.update { it.copy(statusMessage = "Bluetooth hardware is unavailable on this device.") }
            return false
        }
        if (!PermissionHelper.hasBluetoothScan(appContext)) {
            _snapshot.update {
                it.copy(statusMessage = "Bluetooth scan permission is required to discover nearby devices.")
            }
            return false
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !PermissionHelper.isLocationEnabled(appContext)) {
            _snapshot.update {
                it.copy(statusMessage = "Enable Location Services to discover Bluetooth devices on Android 10–11.")
            }
            return false
        }
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) {
            _snapshot.update {
                it.copy(status = BluetoothAdapterStatus.Disabled, statusMessage = "Turn on Bluetooth to scan.")
            }
            return false
        }
        return try {
            discoveredByAddress.clear()
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
            val started = adapter.startDiscovery()
            if (!started) {
                _snapshot.update { it.copy(statusMessage = "Unable to start Bluetooth scan right now.") }
            }
            started
        } catch (_: SecurityException) {
            _snapshot.update { it.copy(statusMessage = "Bluetooth scan permission denied.") }
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        val adapter = bluetoothAdapter ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !PermissionHelper.hasBluetoothScan(appContext)) return
        runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
        }
        _snapshot.update { it.copy(isScanning = false) }
    }

    @SuppressLint("MissingPermission")
    fun requestBond(address: String): Result<Boolean> {
        val adapter = bluetoothAdapter ?: return Result.failure(IllegalStateException("Bluetooth unavailable"))
        if (!PermissionHelper.hasBluetoothConnect(appContext)) {
            return Result.failure(SecurityException("Bluetooth permission not granted"))
        }
        return runCatching {
            stopDiscovery()
            val device = adapter.getRemoteDevice(address)
            if (device.bondState == BluetoothDevice.BOND_NONE) {
                val started = device.createBond()
                if (!started) {
                    throw IllegalStateException("System declined pairing request for this device.")
                }
                true
            } else {
                false
            }
        }
    }

    fun openSystemBluetoothSettings(): Boolean = PermissionHelper.openBluetoothSettings(appContext)

    @SuppressLint("MissingPermission")
    private fun handleDiscoveredDevice(device: BluetoothDevice, rssi: Int?) {
        if (!PermissionHelper.hasBluetoothConnect(appContext)) return
        try {
            val address = safeAddress(device)
            if (rssi != null) rssiByAddress[address] = rssi
            if (!isAudioCapableDevice(device)) return
            val model = mapToModel(device)
            if (model.bondState == DeviceBondState.BONDED) return
            discoveredByAddress[address] = model
            _snapshot.update { prev ->
                val pairedAddresses = prev.pairedDevices.map { it.address }.toSet()
                prev.copy(
                    discoveredDevices = discoveredByAddress.values
                        .filter { it.address !in pairedAddresses }
                        .sortedByDescending { it.rssiDbm ?: Int.MIN_VALUE }
                )
            }
        } catch (_: SecurityException) {
            // Permission revoked mid-scan
        }
    }

    @SuppressLint("MissingPermission")
    private fun mapToModel(device: BluetoothDevice): BluetoothAudioDevice {
        val address = safeAddress(device)
        val name = runCatching { device.name }.getOrNull().orEmpty()
        val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { device.alias }.getOrNull()
        } else {
            null
        }
        val btClass = runCatching { device.bluetoothClass }.getOrNull()
        val category = classifyDevice(btClass, name)
        val bondState = when (runCatching { device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE)) {
            BluetoothDevice.BOND_BONDED -> DeviceBondState.BONDED
            BluetoothDevice.BOND_BONDING -> DeviceBondState.BONDING
            else -> DeviceBondState.NONE
        }

        val uuids = runCatching { device.uuids?.map { it.uuid }.orEmpty() }.getOrDefault(emptyList())
        val supportsA2dp = uuids.any { it == UUID_A2DP_SINK || it == UUID_AUDIO_DISTRIBUTION } ||
            btClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
        val supportsHfp = uuids.any { it == UUID_HFP || it == UUID_HSP }
        val supportsLeAudio = uuids.any { it == UUID_LE_AUDIO }
        val supportsFastPair = uuids.any { it == FastPairBatteryProvider.FAST_PAIR_MESSAGE_STREAM_UUID }
        val supportsAiroha = uuids.any { it == FastPairBatteryProvider.AIROHA_RACE_UUID }

        val a2dpState = runCatching { a2dpProxy?.getConnectionState(device) }
            .getOrNull() ?: BluetoothProfile.STATE_DISCONNECTED
        val hfpState = runCatching { headsetProxy?.getConnectionState(device) }
            .getOrNull() ?: BluetoothProfile.STATE_DISCONNECTED
        val leAudioState = runCatching { leAudioProxy?.getConnectionState(device) }
            .getOrNull() ?: BluetoothProfile.STATE_DISCONNECTED

        val connectionState = when {
            a2dpState == BluetoothProfile.STATE_CONNECTED ||
                hfpState == BluetoothProfile.STATE_CONNECTED ||
                leAudioState == BluetoothProfile.STATE_CONNECTED -> DeviceConnectionState.CONNECTED
            a2dpState == BluetoothProfile.STATE_CONNECTING ||
                hfpState == BluetoothProfile.STATE_CONNECTING ||
                leAudioState == BluetoothProfile.STATE_CONNECTING -> DeviceConnectionState.CONNECTING
            a2dpState == BluetoothProfile.STATE_DISCONNECTING ||
                hfpState == BluetoothProfile.STATE_DISCONNECTING ||
                leAudioState == BluetoothProfile.STATE_DISCONNECTING -> DeviceConnectionState.DISCONNECTING
            else -> DeviceConnectionState.DISCONNECTED
        }

        val cachedBattery = batteryByAddress[address]
        val battery = when {
            cachedBattery != null && cachedBattery.overallPercent != null -> cachedBattery
            connectionState == DeviceConnectionState.CONNECTED -> {
                val systemLevel = readSystemBatteryLevel(device)
                if (systemLevel != null) {
                    BatteryTelemetry(
                        overallPercent = systemLevel,
                        source = "Android Bluetooth Battery API"
                    )
                } else {
                    BatteryTelemetry()
                }
            }
            else -> BatteryTelemetry()
        }

        val typeLabel = when {
            supportsLeAudio -> "Bluetooth LE Audio"
            supportsA2dp && supportsHfp -> "A2DP · Hands-Free"
            supportsA2dp -> "A2DP Media Audio"
            supportsHfp -> "Hands-Free Audio"
            else -> "Bluetooth Audio"
        }

        val activeCodec = if (connectionState == DeviceConnectionState.CONNECTED) {
            readActiveA2dpCodecLabel(device)
        } else {
            null
        }

        return BluetoothAudioDevice(
            address = address,
            name = name,
            alias = alias,
            category = category,
            bondState = bondState,
            connectionState = connectionState,
            supportsA2dp = supportsA2dp,
            supportsHfp = supportsHfp,
            supportsLeAudio = supportsLeAudio,
            supportsFastPairStream = supportsFastPair,
            supportsAirohaRace = supportsAiroha,
            activeCodecLabel = activeCodec,
            rssiDbm = rssiByAddress[address],
            battery = battery,
            deviceTypeLabel = typeLabel
        )
    }

    @SuppressLint("MissingPermission")
    private fun isAudioCapableDevice(device: BluetoothDevice): Boolean {
        val btClass = runCatching { device.bluetoothClass }.getOrNull()
        if (btClass != null) {
            if (btClass.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO) return true
            if (btClass.majorDeviceClass == BluetoothClass.Device.Major.WEARABLE) return true
        }
        val uuids = runCatching { device.uuids?.map { it.uuid }.orEmpty() }.getOrDefault(emptyList())
        if (uuids.any { it in AUDIO_UUIDS }) return true
        val lowerName = runCatching { device.name }.getOrNull()?.lowercase().orEmpty()
        return AUDIO_NAME_HINTS.any { lowerName.contains(it) }
    }

    private fun classifyDevice(btClass: BluetoothClass?, name: String): AudioDeviceCategory {
        val lower = name.lowercase()
        if (EARBUD_NAME_HINTS.any { lower.contains(it) }) {
            return AudioDeviceCategory.EARBUDS
        }
        return when (btClass?.deviceClass) {
            BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES,
            BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
            BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> AudioDeviceCategory.HEADPHONES
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
            BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> AudioDeviceCategory.SPEAKER
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> AudioDeviceCategory.CAR_AUDIO
            else -> if (btClass?.majorDeviceClass == BluetoothClass.Device.Major.WEARABLE) {
                AudioDeviceCategory.WEARABLE
            } else {
                AudioDeviceCategory.UNKNOWN
            }
        }
    }

    private fun readSystemBatteryLevel(device: BluetoothDevice): Int? {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val result = method.invoke(device) as? Int
            BatteryHealthEvaluator.sanitizePercent(result)
        } catch (_: Throwable) {
            null
        }
    }

    private fun readActiveA2dpCodecLabel(device: BluetoothDevice): String? {
        val proxy = a2dpProxy ?: return null
        return try {
            val getStatus = proxy.javaClass.getMethod("getCodecStatus", BluetoothDevice::class.java)
            val codecStatus = getStatus.invoke(proxy, device) ?: return null
            val getConfig = codecStatus.javaClass.getMethod("getCodecConfig")
            val codecConfig = getConfig.invoke(codecStatus) ?: return null
            val getType = codecConfig.javaClass.getMethod("getCodecType")
            val codecType = getType.invoke(codecConfig) as? Int ?: return null
            mapCodecTypeToLabel(codecType)
        } catch (_: Throwable) {
            null
        }
    }

    private fun mapCodecTypeToLabel(codecType: Int): String? = when (codecType) {
        0 -> "SBC"
        1 -> "AAC"
        2 -> "aptX"
        3 -> "aptX HD"
        4 -> "LDAC"
        5 -> "LC3"
        else -> null
    }

    @SuppressLint("MissingPermission")
    private fun probeGattBatteryIfSupported(device: BluetoothDevice) {
        if (!PermissionHelper.hasBluetoothConnect(appContext)) return
        val address = safeAddress(device)

        val uuids = runCatching { device.uuids?.map { it.uuid }.orEmpty() }.getOrDefault(emptyList())
        val hasBatteryUuid = uuids.any { it == UUID_BATTERY_SERVICE }
        val isPureLe = runCatching { device.type == BluetoothDevice.DEVICE_TYPE_LE }.getOrDefault(false)
        if (!hasBatteryUuid && !isPureLe) return

        synchronized(stateLock) {
            if (activeBatteryGatt != null) return
        }
        if (!gattProbedAddresses.add(address)) return

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS || newState != BluetoothProfile.STATE_CONNECTED) {
                    closeGattInstance(gatt)
                    return
                }
                val started = runCatching { gatt.discoverServices() }.getOrDefault(false)
                if (!started) {
                    closeGattInstance(gatt)
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    closeGattInstance(gatt)
                    return
                }
                val service = gatt.getService(UUID_BATTERY_SERVICE)
                val characteristic = service?.getCharacteristic(UUID_BATTERY_LEVEL_CHAR)
                if (characteristic == null) {
                    closeGattInstance(gatt)
                    return
                }
                val started = runCatching { gatt.readCharacteristic(characteristic) }.getOrDefault(false)
                if (!started) {
                    closeGattInstance(gatt)
                }
            }

            @Deprecated("Deprecated on API 33, retained for API 29-32 compatibility")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                    status == BluetoothGatt.GATT_SUCCESS &&
                    characteristic.uuid == UUID_BATTERY_LEVEL_CHAR
                ) {
                    val raw = characteristic.getIntValue(BluetoothGattCharacteristic.FORMAT_UINT8, 0)
                    saveGattBattery(address, raw)
                }
                closeGattInstance(gatt)
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS &&
                    characteristic.uuid == UUID_BATTERY_LEVEL_CHAR &&
                    value.isNotEmpty()
                ) {
                    saveGattBattery(address, value[0].toInt() and 0xFF)
                }
                closeGattInstance(gatt)
            }
        }

        val gatt = runCatching {
            device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
        }.getOrNull()

        if (gatt != null) {
            synchronized(stateLock) {
                if (activeBatteryGatt == null && monitoringActive) {
                    activeBatteryGatt = gatt
                    activeBatteryGattAddress = address
                } else {
                    runCatching { gatt.close() }
                }
            }
        }
    }

    private fun saveGattBattery(address: String, raw: Int?) {
        val valid = BatteryHealthEvaluator.sanitizePercent(raw) ?: return
        batteryByAddress[address] = BatteryTelemetry(
            overallPercent = valid,
            source = "BLE GATT Battery Service (0x180F)"
        )
        refresh()
    }

    @SuppressLint("MissingPermission")
    private fun closeGattInstance(gatt: BluetoothGatt) {
        runCatching { gatt.close() }
        synchronized(stateLock) {
            if (activeBatteryGatt === gatt) {
                activeBatteryGatt = null
                activeBatteryGattAddress = null
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeBatteryGattIfMatches(address: String) {
        val toClose = synchronized(stateLock) {
            if (activeBatteryGattAddress == address) {
                val g = activeBatteryGatt
                activeBatteryGatt = null
                activeBatteryGattAddress = null
                g
            } else {
                null
            }
        }
        toClose?.let { runCatching { it.close() } }
    }

    @SuppressLint("MissingPermission")
    private fun closeBatteryGatt() {
        val toClose = synchronized(stateLock) {
            val g = activeBatteryGatt
            activeBatteryGatt = null
            activeBatteryGattAddress = null
            g
        }
        toClose?.let { runCatching { it.close() } }
    }

    private fun bindProfileProxies() {
        val adapter = bluetoothAdapter ?: return
        if (!PermissionHelper.hasBluetoothConnect(appContext)) return
        val bindA2dp: Boolean
        val bindHfp: Boolean
        val bindLe: Boolean
        synchronized(stateLock) {
            if (!monitoringActive) return
            bindA2dp = a2dpProxy == null && !a2dpBinding
            if (bindA2dp) a2dpBinding = true
            bindHfp = headsetProxy == null && !headsetBinding
            if (bindHfp) headsetBinding = true
            bindLe = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && leAudioProxy == null && !leAudioBinding
            if (bindLe) leAudioBinding = true
        }
        if (bindA2dp) {
            val ok = runCatching { adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.A2DP) }.getOrDefault(false)
            if (!ok) synchronized(stateLock) { a2dpBinding = false }
        }
        if (bindHfp) {
            val ok = runCatching { adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.HEADSET) }.getOrDefault(false)
            if (!ok) synchronized(stateLock) { headsetBinding = false }
        }
        if (bindLe && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val ok = runCatching { adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.LE_AUDIO) }.getOrDefault(false)
            if (!ok) synchronized(stateLock) { leAudioBinding = false }
        }
    }

    private fun unbindProfileProxies() {
        val adapter = bluetoothAdapter
        val a2dp: BluetoothA2dp?
        val hfp: BluetoothHeadset?
        val le: BluetoothProfile?
        synchronized(stateLock) {
            a2dp = a2dpProxy
            hfp = headsetProxy
            le = leAudioProxy
            a2dpProxy = null
            headsetProxy = null
            leAudioProxy = null
            a2dpBinding = false
            headsetBinding = false
            leAudioBinding = false
        }
        if (adapter != null) {
            a2dp?.let { runCatching { adapter.closeProfileProxy(BluetoothProfile.A2DP, it) } }
            hfp?.let { runCatching { adapter.closeProfileProxy(BluetoothProfile.HEADSET, it) } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                le?.let { runCatching { adapter.closeProfileProxy(BluetoothProfile.LE_AUDIO, it) } }
            }
        }
    }

    private fun registerReceiversIfNeeded() {
        synchronized(stateLock) {
            if (receiversRegistered) return
            receiversRegistered = true
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED)
            addAction(ACTION_A2DP_ACTIVE_DEVICE_CHANGED)
            addAction(ACTION_A2DP_CODEC_CONFIG_CHANGED)
            addAction(BluetoothDevice.ACTION_UUID)
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
        }
        // System Bluetooth broadcasts originate from BLUETOOTH_UID (not SYSTEM_UID).
        // Android 13+ (API 33+) requires RECEIVER_EXPORTED to receive them.
        ContextCompat.registerReceiver(
            appContext,
            bluetoothReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun unregisterReceiversIfNeeded() {
        val shouldUnregister = synchronized(stateLock) {
            if (!receiversRegistered) return
            receiversRegistered = false
            true
        }
        if (shouldUnregister) {
            runCatching { appContext.unregisterReceiver(bluetoothReceiver) }
        }
    }

    private fun extractDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun safeAddress(device: BluetoothDevice): String =
        runCatching { device.address }.getOrDefault("00:00:00:00:00:00")

    companion object {
        const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
        private const val ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED =
            "android.bluetooth.action.LE_AUDIO_CONNECTION_STATE_CHANGED"
        private const val ACTION_A2DP_ACTIVE_DEVICE_CHANGED =
            "android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED"
        private const val ACTION_A2DP_CODEC_CONFIG_CHANGED =
            "android.bluetooth.a2dp.profile.action.CODEC_CONFIG_CHANGED"

        private val EARBUD_NAME_HINTS = listOf(
            "buds", "pods", "ear", "nirvana", "airdopes", "tws", "dot", "freebuds", "soundcore"
        )

        private val UUID_A2DP_SINK: UUID = UUID.fromString("0000110B-0000-1000-8000-00805F9B34FB")
        private val UUID_AUDIO_DISTRIBUTION: UUID = UUID.fromString("0000110D-0000-1000-8000-00805F9B34FB")
        private val UUID_HFP: UUID = UUID.fromString("0000111E-0000-1000-8000-00805F9B34FB")
        private val UUID_HSP: UUID = UUID.fromString("00001108-0000-1000-8000-00805F9B34FB")
        private val UUID_LE_AUDIO: UUID = UUID.fromString("0000184E-0000-1000-8000-00805F9B34FB")
        private val UUID_BATTERY_SERVICE: UUID = ParcelUuid.fromString("0000180F-0000-1000-8000-00805F9B34FB").uuid
        private val UUID_BATTERY_LEVEL_CHAR: UUID = ParcelUuid.fromString("00002A19-0000-1000-8000-00805F9B34FB").uuid

        private val AUDIO_UUIDS = setOf(UUID_A2DP_SINK, UUID_AUDIO_DISTRIBUTION, UUID_HFP, UUID_HSP, UUID_LE_AUDIO)
        private val AUDIO_NAME_HINTS = listOf(
            "buds", "headphone", "headset", "earbud", "airpods", "nirvana", "sony", "wh-", "wf-",
            "bose", "jbl", "soundcore", "sennheiser", "speaker", "audio", "pods"
        )
    }
}
