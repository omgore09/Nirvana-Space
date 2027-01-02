package com.omgore.nirvanaspace.core.common

import android.content.Context
import com.omgore.nirvanaspace.core.audio.AudioController
import com.omgore.nirvanaspace.core.audio.CallStateMonitor
import com.omgore.nirvanaspace.core.audio.EqualizerController
import com.omgore.nirvanaspace.core.audio.TtsAnnouncementEngine
import com.omgore.nirvanaspace.core.bluetooth.AirohaRaceProbe
import com.omgore.nirvanaspace.core.bluetooth.AirohaRaceVendorProvider
import com.omgore.nirvanaspace.core.bluetooth.BluetoothController
import com.omgore.nirvanaspace.core.bluetooth.FastPairBatteryProvider
import com.omgore.nirvanaspace.core.bluetooth.StandardBluetoothCapabilityProvider
import com.omgore.nirvanaspace.core.bluetooth.VendorProviderRegistry
import com.omgore.nirvanaspace.core.database.PreferencesDataSource
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.core.notifications.NotificationHelper
import com.omgore.nirvanaspace.core.voice.VoiceAssistantController
import com.omgore.nirvanaspace.data.repository.AudioRepositoryImpl
import com.omgore.nirvanaspace.data.repository.DeviceRepositoryImpl
import com.omgore.nirvanaspace.data.repository.SettingsRepositoryImpl
import com.omgore.nirvanaspace.domain.repository.AudioRepository
import com.omgore.nirvanaspace.domain.repository.DeviceRepository
import com.omgore.nirvanaspace.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)

    val preferencesDataSource = PreferencesDataSource(appContext)
    val settingsRepository: SettingsRepository = SettingsRepositoryImpl(preferencesDataSource)

    val currentSettings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(appScope, SharingStarted.Eagerly, UserSettings())

    val bluetoothController = BluetoothController(appContext)
    val fastPairBatteryProvider = FastPairBatteryProvider(appContext) {
        bluetoothController.currentAdapter()
    }
    val airohaRaceProbe = AirohaRaceProbe(appContext) {
        bluetoothController.currentAdapter()
    }
    val airohaRaceVendorProvider = AirohaRaceVendorProvider(airohaRaceProbe)
    val vendorProviderRegistry = VendorProviderRegistry(
        providers = listOf(
            fastPairBatteryProvider,
            airohaRaceVendorProvider,
            StandardBluetoothCapabilityProvider()
        )
    )
    val deviceRepository: DeviceRepository = DeviceRepositoryImpl(bluetoothController, vendorProviderRegistry)

    private val fastPairAttemptedAddresses = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var lastScreeningAnnouncementMs: Long = 0L

    fun markCallAnnouncedByScreening() {
        lastScreeningAnnouncementMs = System.currentTimeMillis()
    }

    fun wasRecentlyAnnouncedByScreening(windowMs: Long = 10_000L): Boolean {
        return (System.currentTimeMillis() - lastScreeningAnnouncementMs) in 0..windowMs
    }

    val audioController = AudioController(appContext)
    val equalizerController = EqualizerController()
    val audioRepository: AudioRepository = AudioRepositoryImpl(audioController)

    val ttsEngine = TtsAnnouncementEngine(appContext)
    val voiceAssistantController = VoiceAssistantController(appContext)

    val callStateMonitor = CallStateMonitor(
        context = appContext,
        ttsEngine = ttsEngine,
        settingsProvider = { currentSettings.value },
        scope = appScope,
        wasRecentlyAnnouncedByScreening = { wasRecentlyAnnouncedByScreening() }
    )

    fun syncCallStateMonitor() {
        callStateMonitor.syncWithSettings(currentSettings.value)
    }

    fun probeFastPairBatteryIfConnected(force: Boolean = false) {
        val device = bluetoothController.snapshot.value.connectedDevice ?: return
        val provider = vendorProviderRegistry.providerFor(device)
        if (provider !== fastPairBatteryProvider && provider !== airohaRaceVendorProvider) return
        if (!force && !fastPairAttemptedAddresses.add(device.address)) return
        appScope.launch(Dispatchers.IO) {
            val telemetry = provider.readDetailedBattery(device)
                ?: if (provider === fastPairBatteryProvider && device.supportsAirohaRace) {
                    airohaRaceVendorProvider.readDetailedBattery(device)
                } else {
                    null
                }
            if (telemetry != null) {
                bluetoothController.applyVendorBattery(device.address, telemetry)
            }
        }
    }

    init {
        NotificationHelper.ensureChannels(appContext)
        appScope.launch {
            bluetoothController.snapshot.collect { snap ->
                val connected = snap.connectedDevice
                if (connected == null) {
                    fastPairAttemptedAddresses.clear()
                } else {
                    probeFastPairBatteryIfConnected(force = false)
                }
            }
        }
        appScope.launch {
            currentSettings.collect { settings ->
                equalizerController.attachAndApply(settings.equalizer)
            }
        }
    }
}
