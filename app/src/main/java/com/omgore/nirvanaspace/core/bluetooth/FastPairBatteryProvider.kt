package com.omgore.nirvanaspace.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import com.omgore.nirvanaspace.core.database.GestureProfile
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import com.omgore.nirvanaspace.domain.model.CapabilityEntry
import com.omgore.nirvanaspace.domain.model.CapabilityStatus
import com.omgore.nirvanaspace.domain.model.DeviceCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * VendorCapabilityProvider targeting Google Fast Pair Message Stream (RFCOMM)
 * UUID df21fe2c-2515-4fdb-8886-f12c4d67927c — exposed by boAt Nirvana Space
 * and other Fast Pair TWS earbuds for live Left / Right / Case battery reporting.
 *
 * Strictly honest: returns null if no valid Fast Pair Battery Updated frame is received.
 * Does NOT fabricate battery levels or claim ANC/gesture support without a vendor protocol.
 */
class FastPairBatteryProvider(
    context: Context,
    private val bluetoothAdapterProvider: () -> BluetoothAdapter?
) : VendorCapabilityProvider {

    private val appContext = context.applicationContext

    override val providerName: String = "Fast Pair Message Stream (RFCOMM)"

    override fun supports(device: BluetoothAudioDevice): Boolean {
        return device.supportsFastPairStream ||
            device.displayName.contains("nirvana", ignoreCase = true)
    }

    override fun detectCapabilities(device: BluetoothAudioDevice): DeviceCapabilities {
        val standard = StandardBluetoothCapabilityProvider().detectCapabilities(device)
        val hasSplitData = device.battery.leftPercent != null ||
            device.battery.rightPercent != null ||
            device.battery.casePercent != null
        val splitStatus = when {
            hasSplitData -> CapabilityStatus.SUPPORTED
            device.supportsFastPairStream -> CapabilityStatus.PARTIAL
            else -> CapabilityStatus.UNSUPPORTED
        }
        val caseStatus = when {
            device.battery.casePercent != null -> CapabilityStatus.SUPPORTED
            device.supportsFastPairStream -> CapabilityStatus.PARTIAL
            else -> CapabilityStatus.UNSUPPORTED
        }

        val updatedDetails = standard.details.map { entry ->
            when (entry.id) {
                "battery_split" -> CapabilityEntry(
                    id = entry.id,
                    label = entry.label,
                    status = splitStatus,
                    reason = when {
                        hasSplitData -> "Live Left/Right/Case battery received via Google Fast Pair RFCOMM stream."
                        device.supportsFastPairStream -> "Device advertises Fast Pair Message Stream (df21fe2c). Waiting for Battery Updated frame."
                        else -> entry.reason
                    }
                )
                "anc" -> if (device.supportsAirohaRace) {
                    CapabilityEntry(
                        id = entry.id,
                        label = entry.label,
                        status = CapabilityStatus.UNSUPPORTED,
                        reason = "360° Spatial Audio (0x0322), Adaptive EQ (0x0100), and Speak-Through (0x0320) are live under Controls; ANC/Ambient TX opcodes were not emitted in the capture."
                    )
                } else {
                    entry
                }
                else -> entry
            }
        } + buildList {
            if (device.supportsFastPairStream) {
                add(
                    CapabilityEntry(
                        id = "fast_pair_stream",
                        label = "Fast Pair Message Stream",
                        status = CapabilityStatus.SUPPORTED,
                        reason = "UUID df21fe2c-2515-4fdb-8886-f12c4d67927c advertised over BR/EDR RFCOMM."
                    )
                )
            }
            if (device.supportsAirohaRace) {
                add(
                    CapabilityEntry(
                        id = "airoha_race",
                        label = "Airoha RACE Protocol",
                        status = CapabilityStatus.PARTIAL,
                        reason = "UUID 00000000-0000-0000-0099-aabbccddeeff detected (boAt/Airoha vendor control channel)."
                    )
                )
            }
        }

        return standard.copy(
            providerName = providerName,
            splitEarbudBattery = splitStatus,
            caseBattery = caseStatus,
            details = updatedDetails
        )
    }

    @SuppressLint("MissingPermission")
    override suspend fun readDetailedBattery(device: BluetoothAudioDevice): BatteryTelemetry? {
        if (!PermissionHelper.hasBluetoothConnect(appContext)) return null
        val adapter = bluetoothAdapterProvider() ?: return null
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return null

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(READ_TIMEOUT_MS) {
                var socket: BluetoothSocket? = null
                try {
                    val remote = adapter.getRemoteDevice(device.address)
                    runCatching { adapter.cancelDiscovery() }
                    Log.i(TAG, "Opening Fast Pair RFCOMM socket to ${device.displayName} (${device.address})")
                    socket = remote.createRfcommSocketToServiceRecord(FAST_PAIR_MESSAGE_STREAM_UUID)
                    socket.connect()
                    Log.i(TAG, "Fast Pair RFCOMM connected to ${device.displayName}; listening for battery frame…")

                    val input = socket.inputStream
                    val output = socket.outputStream
                    val chunk = ByteArray(128)
                    val accumulated = ByteArrayOutputStream()
                    val startTime = System.currentTimeMillis()

                    while (System.currentTimeMillis() - startTime < LISTEN_WINDOW_MS) {
                        val available = runCatching { input.available() }.getOrDefault(0)
                        if (available <= 0) {
                            Thread.sleep(150L)
                            continue
                        }
                        val read = input.read(chunk, 0, minOf(chunk.size, available))
                        if (read <= 0) break
                        Log.i(TAG, "RX ($read bytes): ${FastPairMessageStreamParser.toHex(chunk, read)}")
                        accumulated.write(chunk, 0, read)

                        val parsed = FastPairMessageStreamParser.parseBatteryFrame(accumulated.toByteArray())
                        if (parsed != null) {
                            Log.i(
                                TAG,
                                "Parsed Fast Pair battery: L=${parsed.left.percent}% (chg=${parsed.left.isCharging}), " +
                                    "R=${parsed.right.percent}% (chg=${parsed.right.isCharging}), " +
                                    "Case=${parsed.case.percent}% (chg=${parsed.case.isCharging})"
                            )
                            runCatching {
                                output.write(
                                    FastPairMessageStreamParser.buildAckPacket(
                                        FastPairMessageStreamParser.GROUP_DEVICE_INFO,
                                        FastPairMessageStreamParser.CODE_BATTERY_UPDATED
                                    )
                                )
                                output.flush()
                            }
                            return@withTimeoutOrNull parsed.toTelemetry()
                        }
                    }
                    Log.i(TAG, "Fast Pair RFCOMM listen window ended without battery frame (total=${accumulated.size()} bytes)")
                    null
                } catch (err: Throwable) {
                    Log.w(TAG, "Fast Pair RFCOMM failed for ${device.displayName}: ${err.javaClass.simpleName}: ${err.message}")
                    null
                } finally {
                    runCatching { socket?.close() }
                }
            }
        }
    }

    override suspend fun setAncMode(device: BluetoothAudioDevice, mode: AncMode): AncControlResult {
        val hint = if (device.supportsAirohaRace) {
            " This device exposes Airoha RACE (00000099-...). Passive mode events (0x0024 / 0x0004) are decoded; verified TX opcodes are needed for safe ANC switching."
        } else {
            ""
        }
        return AncControlResult.Unsupported(
            "${device.displayName} ANC switching is not implemented in FastPairBatteryProvider.$hint"
        )
    }

    override suspend fun applyGestureProfile(
        device: BluetoothAudioDevice,
        profile: GestureProfile
    ): Result<Unit> {
        return Result.failure(
            UnsupportedOperationException(
                "Hardware touch-gesture remapping requires a vendor protocol provider (e.g. Airoha RACE) for ${device.displayName}."
            )
        )
    }

    companion object {
        const val TAG = "NirvanaFastPair"
        val FAST_PAIR_MESSAGE_STREAM_UUID: UUID = UUID.fromString("df21fe2c-2515-4fdb-8886-f12c4d67927c")
        val AIROHA_RACE_UUID: UUID = UUID.fromString("00000000-0000-0000-0099-aabbccddeeff")
        private const val READ_TIMEOUT_MS = 7_500L
        private const val LISTEN_WINDOW_MS = 5_000L
    }
}
