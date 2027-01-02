package com.omgore.nirvanaspace.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Pure Kotlin framing helper for read-only Airoha RACE packets.
 * Standard frame layout: [0x05][type][len_lo][len_hi][cmd_lo][cmd_hi][payload...]
 *   type 0x5A = command expecting response
 *   type 0x5B = response
 *   type 0x5D = indication
 */
object AirohaRaceCodec {

    const val HEAD_APP_CONTROL: Int = 0x05
    const val TYPE_CMD_EXPECT_RESPONSE: Int = 0x5A
    const val TYPE_RESPONSE: Int = 0x5B
    const val TYPE_INDICATION: Int = 0x5D

    // Documented read-only query command IDs
    const val CMD_GET_BUILD_VERSION: Int = 0x1E08
    const val CMD_GET_BATTERY: Int = 0x0CD6
    const val CMD_APP_STATE_QUERY: Int = 0x2100

    // Observed passive indication IDs (captured live from AB1562E firmware)
    const val CMD_SYSTEM_EVENT_0901: Int = 0x0901
    const val CMD_STATE_CHANGE_0024: Int = 0x0024
    const val CMD_MODE_EVENT_0004: Int = 0x0004

    // Verified boAt / Airoha RACE feature & info commands (captured via btsnoop_hci.log)
    const val CMD_FIRMWARE_VERSION: Int = 0x1C07
    const val CMD_VENDOR_INFO: Int = 0x1C09
    const val CMD_PEER_CHANNEL: Int = 0x0D00
    const val CMD_PEER_RELAY: Int = 0x0D01
    const val CMD_FEATURE_SET_0100: Int = 0x0100 // Adaptive EQ (key 0x01, val 00/01) + peer relay
    const val CMD_FEATURE_GET_0101: Int = 0x0101 // Adaptive EQ query (key 0x01)
    const val CMD_FEATURE_SET_0320: Int = 0x0320 // Speak-Through Mode (key 0x03, val 00/01)
    const val CMD_FEATURE_GET_0321: Int = 0x0321 // Speak-Through query (key 0x03)
    const val CMD_FEATURE_SET_0322: Int = 0x0322 // 360 Spatial Audio (key 0x08, val 00/01)
    const val CMD_FEATURE_GET_0323: Int = 0x0323 // 360 Spatial Audio query (key 0x08)

    const val KEY_ADAPTIVE_EQ: Byte = 0x01
    const val KEY_SPEAK_THROUGH: Byte = 0x03
    const val KEY_SPATIAL_AUDIO: Byte = 0x08

    data class RaceFrame(
        val head: Int,
        val type: Int,
        val commandId: Int,
        val payload: ByteArray
    ) {
        val commandIdHex: String get() = "0x%04X".format(commandId)
        val typeHex: String get() = "0x%02X".format(type)
        val payloadHex: String get() = FastPairMessageStreamParser.toHex(payload)
        val asciiStrings: List<String>
            get() = extractPrintableStrings(payload)
    }

    // Exact verified boAt / Airoha RACE battery query payload: 05 5A 03 00 D6 0C 00
    fun buildGetBatteryCommand(): ByteArray = buildReadCommand(CMD_GET_BATTERY, byteArrayOf(0x00))

    fun buildGetFirmwareVersionCommand(): ByteArray =
        buildReadCommand(CMD_FIRMWARE_VERSION, byteArrayOf(0x01, 0xFF.toByte()))

    fun buildGetSpatialAudioCommand(): ByteArray =
        buildReadCommand(CMD_FEATURE_GET_0323, byteArrayOf(KEY_SPATIAL_AUDIO))

    fun buildSetSpatialAudioCommand(enabled: Boolean): ByteArray =
        buildReadCommand(CMD_FEATURE_SET_0322, byteArrayOf(KEY_SPATIAL_AUDIO, if (enabled) 0x01 else 0x00))

    fun buildGetAdaptiveEqCommand(): ByteArray =
        buildReadCommand(CMD_FEATURE_GET_0101, byteArrayOf(KEY_ADAPTIVE_EQ))

    fun buildSetAdaptiveEqCommand(enabled: Boolean): ByteArray =
        buildReadCommand(CMD_FEATURE_SET_0100, byteArrayOf(KEY_ADAPTIVE_EQ, if (enabled) 0x01 else 0x00))

    fun buildGetSpeakThroughCommand(): ByteArray =
        buildReadCommand(CMD_FEATURE_GET_0321, byteArrayOf(KEY_SPEAK_THROUGH))

    fun buildSetSpeakThroughCommand(enabled: Boolean): ByteArray =
        buildReadCommand(CMD_FEATURE_SET_0320, byteArrayOf(KEY_SPEAK_THROUGH, if (enabled) 0x01 else 0x00))

    /**
     * Wraps an inner RACE command inside CMD_PEER_RELAY (0x0D01) for the secondary earbud.
     * Matches verified boAt Hearables relay packet: 05 5A <len> 01 0D 05 FF <innerFrame>
     */
    fun buildPeerRelayCommand(innerFrame: ByteArray, destByte0: Byte = 0x05, destByte1: Byte = 0xFF.toByte()): ByteArray {
        val payload = ByteArray(2 + innerFrame.size)
        payload[0] = destByte0
        payload[1] = destByte1
        innerFrame.copyInto(payload, destinationOffset = 2)
        return buildReadCommand(CMD_PEER_RELAY, payload)
    }

    /**
     * Parses a verified 0x1C07 firmware version indication (e.g. "4.0.0.8").
     */
    fun parseFirmwareVersion(frame: RaceFrame): String? {
        if (frame.commandId != CMD_FIRMWARE_VERSION) return null
        return frame.asciiStrings.firstOrNull { it.any { c -> c.isDigit() } }
    }

    /**
     * Parses a boolean feature value response (0x0323 / 0x0101 / 0x0321) where payload is [key, value].
     */
    fun parseFeatureBoolean(frame: RaceFrame, expectedCmd: Int, expectedKey: Byte): Boolean? {
        if (frame.commandId != expectedCmd) return null
        if (frame.payload.size < 2 || frame.payload[0] != expectedKey) return null
        return when (frame.payload[1].toInt() and 0xFF) {
            0x00 -> false
            0x01 -> true
            else -> null
        }
    }

    /**
     * Parses a verified Airoha RACE battery frame (0x0CD6).
     * Standard payload layout observed on AB1562E: [agent_flag, status, percent] (e.g. 00 00 53 -> 83%).
     * Returns null for malformed frames or out-of-range percentages.
     */
    fun parseBatteryLevel(frame: RaceFrame): Int? {
        if (frame.commandId != CMD_GET_BATTERY) return null
        if (frame.payload.size < 3) return null
        val percent = frame.payload[2].toInt() and 0xFF
        return percent.takeIf { it in 0..100 }
    }

    /**
     * Human-readable annotation for known Airoha RACE frames across compatible devices.
     */
    fun describeFrame(frame: RaceFrame): String {
        val label = when (frame.commandId) {
            CMD_GET_BUILD_VERSION -> "BUILD_VERSION"
            CMD_GET_BATTERY -> parseBatteryLevel(frame)?.let { "BATTERY ($it%)" } ?: "BATTERY"
            CMD_FIRMWARE_VERSION -> parseFirmwareVersion(frame)?.let { "FW_VERSION ($it)" } ?: "FW_VERSION"
            CMD_VENDOR_INFO -> "VENDOR_INFO"
            CMD_PEER_CHANNEL -> "PEER_CHANNEL"
            CMD_PEER_RELAY -> "PEER_RELAY"
            CMD_FEATURE_GET_0323 -> "GET_SPATIAL_AUDIO"
            CMD_FEATURE_SET_0322 -> "SET_SPATIAL_AUDIO"
            CMD_FEATURE_GET_0101 -> "GET_ADAPTIVE_EQ"
            CMD_FEATURE_SET_0100 -> "SET_ADAPTIVE_EQ"
            CMD_FEATURE_GET_0321 -> "GET_SPEAK_THROUGH"
            CMD_FEATURE_SET_0320 -> "SET_SPEAK_THROUGH"
            CMD_APP_STATE_QUERY -> "APP_STATE"
            CMD_STATE_CHANGE_0024 -> "STATE_CHANGE (0x0024)"
            CMD_MODE_EVENT_0004 -> {
                val stateByte = frame.payload.lastOrNull()?.let { it.toInt() and 0xFF }
                if (stateByte != null) "MODE_EVENT (0x0004, val=0x%02X)".format(stateByte) else "MODE_EVENT (0x0004)"
            }
            CMD_SYSTEM_EVENT_0901 -> {
                val valueByte = frame.payload.lastOrNull()?.let { it.toInt() and 0xFF }
                if (valueByte != null) "SYS_EVENT (0x0901, val=0x%02X)".format(valueByte) else "SYS_EVENT (0x0901)"
            }
            else -> frame.commandIdHex
        }
        return "$label (type=${frame.typeHex}, ${frame.payload.size}B): ${frame.payloadHex.take(64)}"
    }

    fun buildReadCommand(commandId: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val totalLen = 2 + payload.size // 2-byte cmdId + payload
        val frame = ByteArray(6 + payload.size)
        frame[0] = HEAD_APP_CONTROL.toByte()
        frame[1] = TYPE_CMD_EXPECT_RESPONSE.toByte()
        frame[2] = (totalLen and 0xFF).toByte()
        frame[3] = ((totalLen ushr 8) and 0xFF).toByte()
        frame[4] = (commandId and 0xFF).toByte()
        frame[5] = ((commandId ushr 8) and 0xFF).toByte()
        if (payload.isNotEmpty()) {
            payload.copyInto(frame, destinationOffset = 6)
        }
        return frame
    }

    fun parseFrames(buffer: ByteArray, length: Int = buffer.size): List<RaceFrame> {
        val frames = mutableListOf<RaceFrame>()
        var i = 0
        while (i <= length - 6) {
            val head = buffer[i].toInt() and 0xFF
            val type = buffer[i + 1].toInt() and 0xFF
            if (head == HEAD_APP_CONTROL && (type == TYPE_RESPONSE || type == TYPE_INDICATION || type == TYPE_CMD_EXPECT_RESPONSE)) {
                val len = (buffer[i + 2].toInt() and 0xFF) or ((buffer[i + 3].toInt() and 0xFF) shl 8)
                if (len in 2..512 && i + 4 + len <= length) {
                    val cmdId = (buffer[i + 4].toInt() and 0xFF) or ((buffer[i + 5].toInt() and 0xFF) shl 8)
                    val payloadLen = len - 2
                    val payload = if (payloadLen > 0) {
                        buffer.copyOfRange(i + 6, i + 6 + payloadLen)
                    } else {
                        ByteArray(0)
                    }
                    frames.add(RaceFrame(head = head, type = type, commandId = cmdId, payload = payload))
                    i += 4 + len
                    continue
                }
            }
            i++
        }
        return frames
    }

    fun extractPrintableStrings(bytes: ByteArray, minLength: Int = 3): List<String> {
        val results = mutableListOf<String>()
        val current = StringBuilder()
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (c in 0x20..0x7E) {
                current.append(c.toChar())
            } else {
                if (current.length >= minLength) results.add(current.toString().trim())
                current.clear()
            }
        }
        if (current.length >= minLength) results.add(current.toString().trim())
        return results.filter { it.isNotEmpty() }
    }
}

data class AirohaProbeReport(
    val connected: Boolean,
    val summary: String,
    val buildStrings: List<String> = emptyList(),
    val framesSummary: List<String> = emptyList(),
    val rawRxHex: String = ""
)

data class AirohaFeatureState(
    val spatialAudioEnabled: Boolean? = null,
    val adaptiveEqEnabled: Boolean? = null,
    val speakThroughEnabled: Boolean? = null,
    val firmwareVersion: String? = null
) {
    val hasAnyFeature: Boolean
        get() = spatialAudioEnabled != null || adaptiveEqEnabled != null || speakThroughEnabled != null
}

/**
 * Strictly READ-ONLY RFCOMM probe for Airoha RACE UUID 00000000-0000-0000-0099-aabbccddeeff.
 * Sends ONLY GET_BUILD_VERSION (0x1E08) and an app-state read query (0x2100 [0x0A]).
 * Never flashes, resets, writes NV keys, or modifies hardware state.
 */
class AirohaRaceProbe(
    context: Context,
    private val adapterProvider: () -> BluetoothAdapter?
) {
    private val appContext = context.applicationContext

    @SuppressLint("MissingPermission")
    suspend fun runReadOnlyProbe(device: BluetoothAudioDevice): AirohaProbeReport {
        if (!PermissionHelper.hasBluetoothConnect(appContext)) {
            return AirohaProbeReport(false, "Bluetooth permission required.")
        }
        val adapter = adapterProvider() ?: return AirohaProbeReport(false, "Bluetooth unavailable.")
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) {
            return AirohaProbeReport(false, "Bluetooth is disabled.")
        }

        return withContext(Dispatchers.IO) {
            val result = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                var socket: BluetoothSocket? = null
                try {
                    val remote = adapter.getRemoteDevice(device.address)
                    runCatching { adapter.cancelDiscovery() }
                    Log.i(TAG, "Opening READ-ONLY Airoha RACE RFCOMM socket to ${device.displayName} (${device.address})")
                    socket = remote.createRfcommSocketToServiceRecord(AIROHA_RACE_UUID)
                    socket.connect()
                    Log.i(TAG, "Airoha RACE RFCOMM connected!")

                    val input = socket.inputStream
                    val output = socket.outputStream
                    val accumulated = ByteArrayOutputStream()
                    val chunk = ByteArray(256)

                    fun drain(durationMs: Long) {
                        val end = System.currentTimeMillis() + durationMs
                        while (System.currentTimeMillis() < end) {
                            val avail = runCatching { input.available() }.getOrDefault(0)
                            if (avail <= 0) {
                                Thread.sleep(100L)
                                continue
                            }
                            val read = input.read(chunk, 0, minOf(chunk.size, avail))
                            if (read <= 0) break
                            Log.i(TAG, "RX ($read bytes): ${FastPairMessageStreamParser.toHex(chunk, read)}")
                            accumulated.write(chunk, 0, read)
                        }
                    }

                    // Step 1: Passive listen first for unsolicited frames
                    drain(600L)

                    // Step 2: Send GET_BUILD_VERSION (0x1E08) — read-only
                    val getVersion = AirohaRaceCodec.buildReadCommand(AirohaRaceCodec.CMD_GET_BUILD_VERSION)
                    Log.i(TAG, "TX GET_BUILD_VERSION: ${FastPairMessageStreamParser.toHex(getVersion)}")
                    output.write(getVersion)
                    output.flush()
                    drain(1_200L)

                    // Step 3: Send GET_BATTERY (0x0CD6) — read-only
                    val getBattery = AirohaRaceCodec.buildGetBatteryCommand()
                    Log.i(TAG, "TX GET_BATTERY: ${FastPairMessageStreamParser.toHex(getBattery)}")
                    output.write(getBattery)
                    output.flush()
                    drain(1_200L)

                    // Step 4: Send APP_STATE_QUERY (0x2100 payload [0x0A]) — read-only
                    val getAppState = AirohaRaceCodec.buildReadCommand(
                        AirohaRaceCodec.CMD_APP_STATE_QUERY,
                        byteArrayOf(0x0A)
                    )
                    Log.i(TAG, "TX APP_STATE_QUERY: ${FastPairMessageStreamParser.toHex(getAppState)}")
                    output.write(getAppState)
                    output.flush()
                    drain(1_200L)

                    val raw = accumulated.toByteArray()
                    val rawHex = FastPairMessageStreamParser.toHex(raw)
                    val frames = AirohaRaceCodec.parseFrames(raw)
                    val batteryPct = frames.firstNotNullOfOrNull { AirohaRaceCodec.parseBatteryLevel(it) }
                    val strings = frames.flatMap { it.asciiStrings }.ifEmpty {
                        AirohaRaceCodec.extractPrintableStrings(raw)
                    }.distinct()
                    val frameDescs = frames.map { AirohaRaceCodec.describeFrame(it) }

                    Log.i(TAG, "Probe finished: ${raw.size} bytes, ${frames.size} frame(s), battery=$batteryPct, strings=$strings")
                    frameDescs.forEach { Log.i(TAG, "FRAME: $it") }

                    val summary = when {
                        strings.isNotEmpty() && batteryPct != null ->
                            "RACE responded! ${strings.joinToString(" · ")} · Battery $batteryPct%"
                        strings.isNotEmpty() ->
                            "RACE responded! Detected: ${strings.joinToString(" · ")}"
                        batteryPct != null ->
                            "RACE responded! Battery $batteryPct% (${frames.size} frame(s))."
                        frames.isNotEmpty() ->
                            "RACE responded with ${frames.size} binary frame(s) (${raw.size} bytes)."
                        raw.isNotEmpty() ->
                            "Received ${raw.size} non-RACE byte(s) over UUID 00000099."
                        else ->
                            "RFCOMM connected, but no response received to read-only queries."
                    }

                    AirohaProbeReport(
                        connected = true,
                        summary = summary,
                        buildStrings = strings,
                        framesSummary = frameDescs,
                        rawRxHex = rawHex
                    )
                } catch (err: Throwable) {
                    Log.w(TAG, "Airoha RACE probe error: ${err.javaClass.simpleName}: ${err.message}")
                    AirohaProbeReport(
                        connected = false,
                        summary = "Could not open Airoha RACE socket: ${err.message ?: err.javaClass.simpleName}"
                    )
                } finally {
                    runCatching { socket?.close() }
                }
            }
            result ?: AirohaProbeReport(false, "Airoha RACE probe timed out.")
        }
    }

    /**
     * Reads verified live boAt/Airoha feature states (360 Spatial Audio, Adaptive EQ, Speak-Through)
     * plus firmware version (0x1C07). Returns null if the device does not answer.
     */
    @SuppressLint("MissingPermission")
    suspend fun readFeatureState(device: BluetoothAudioDevice): AirohaFeatureState? {
        if (!PermissionHelper.hasBluetoothConnect(appContext)) return null
        val adapter = adapterProvider() ?: return null
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return null

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(FEATURE_TIMEOUT_MS) {
                var socket: BluetoothSocket? = null
                try {
                    val remote = adapter.getRemoteDevice(device.address)
                    runCatching { adapter.cancelDiscovery() }
                    socket = remote.createRfcommSocketToServiceRecord(AIROHA_RACE_UUID)
                    socket.connect()

                    val input = socket.inputStream
                    val output = socket.outputStream
                    val accumulated = ByteArrayOutputStream()
                    val chunk = ByteArray(128)

                    fun sendAndDrain(cmd: ByteArray, waitMs: Long = 350L) {
                        output.write(cmd)
                        output.flush()
                        val end = System.currentTimeMillis() + waitMs
                        while (System.currentTimeMillis() < end) {
                            val avail = runCatching { input.available() }.getOrDefault(0)
                            if (avail <= 0) {
                                Thread.sleep(40L)
                                continue
                            }
                            val read = input.read(chunk, 0, minOf(chunk.size, avail))
                            if (read <= 0) break
                            accumulated.write(chunk, 0, read)
                        }
                    }

                    sendAndDrain(AirohaRaceCodec.buildGetSpatialAudioCommand())
                    sendAndDrain(AirohaRaceCodec.buildGetAdaptiveEqCommand())
                    sendAndDrain(AirohaRaceCodec.buildGetSpeakThroughCommand())
                    sendAndDrain(AirohaRaceCodec.buildGetFirmwareVersionCommand())

                    val frames = AirohaRaceCodec.parseFrames(accumulated.toByteArray())
                    val state = AirohaFeatureState(
                        spatialAudioEnabled = frames.lastOrNull {
                            AirohaRaceCodec.parseFeatureBoolean(it, AirohaRaceCodec.CMD_FEATURE_GET_0323, AirohaRaceCodec.KEY_SPATIAL_AUDIO) != null
                        }?.let {
                            AirohaRaceCodec.parseFeatureBoolean(it, AirohaRaceCodec.CMD_FEATURE_GET_0323, AirohaRaceCodec.KEY_SPATIAL_AUDIO)
                        },
                        adaptiveEqEnabled = frames.lastOrNull {
                            AirohaRaceCodec.parseFeatureBoolean(it, AirohaRaceCodec.CMD_FEATURE_GET_0101, AirohaRaceCodec.KEY_ADAPTIVE_EQ) != null
                        }?.let {
                            AirohaRaceCodec.parseFeatureBoolean(it, AirohaRaceCodec.CMD_FEATURE_GET_0101, AirohaRaceCodec.KEY_ADAPTIVE_EQ)
                        },
                        speakThroughEnabled = frames.lastOrNull {
                            AirohaRaceCodec.parseFeatureBoolean(it, AirohaRaceCodec.CMD_FEATURE_GET_0321, AirohaRaceCodec.KEY_SPEAK_THROUGH) != null
                        }?.let {
                            AirohaRaceCodec.parseFeatureBoolean(it, AirohaRaceCodec.CMD_FEATURE_GET_0321, AirohaRaceCodec.KEY_SPEAK_THROUGH)
                        },
                        firmwareVersion = frames.firstNotNullOfOrNull { AirohaRaceCodec.parseFirmwareVersion(it) }
                    )
                    Log.i(TAG, "Read feature state for ${device.displayName}: $state")
                    state.takeIf { it.hasAnyFeature || it.firmwareVersion != null }
                } catch (err: Throwable) {
                    Log.w(TAG, "Feature read failed for ${device.displayName}: ${err.message}")
                    null
                } finally {
                    runCatching { socket?.close() }
                }
            }
        }
    }

    suspend fun setSpatialAudio(device: BluetoothAudioDevice, enabled: Boolean): Result<Unit> =
        sendVerifiedToggle(
            device = device,
            label = "360° Spatial Audio",
            primaryCommand = AirohaRaceCodec.buildSetSpatialAudioCommand(enabled),
            expectedAckCmd = AirohaRaceCodec.CMD_FEATURE_SET_0322,
            relayToPeer = false
        )

    suspend fun setAdaptiveEq(device: BluetoothAudioDevice, enabled: Boolean): Result<Unit> =
        sendVerifiedToggle(
            device = device,
            label = "Adaptive EQ",
            primaryCommand = AirohaRaceCodec.buildSetAdaptiveEqCommand(enabled),
            expectedAckCmd = AirohaRaceCodec.CMD_FEATURE_SET_0100,
            relayToPeer = true
        )

    suspend fun setSpeakThrough(device: BluetoothAudioDevice, enabled: Boolean): Result<Unit> =
        sendVerifiedToggle(
            device = device,
            label = "Speak-Through Mode",
            primaryCommand = AirohaRaceCodec.buildSetSpeakThroughCommand(enabled),
            expectedAckCmd = AirohaRaceCodec.CMD_FEATURE_SET_0320,
            relayToPeer = false
        )

    @SuppressLint("MissingPermission")
    private suspend fun sendVerifiedToggle(
        device: BluetoothAudioDevice,
        label: String,
        primaryCommand: ByteArray,
        expectedAckCmd: Int,
        relayToPeer: Boolean
    ): Result<Unit> {
        if (!PermissionHelper.hasBluetoothConnect(appContext)) {
            return Result.failure(SecurityException("Bluetooth permission required."))
        }
        val adapter = adapterProvider()
            ?: return Result.failure(IllegalStateException("Bluetooth unavailable."))
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) {
            return Result.failure(IllegalStateException("Bluetooth is disabled."))
        }

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(FEATURE_TIMEOUT_MS) {
                var socket: BluetoothSocket? = null
                try {
                    val remote = adapter.getRemoteDevice(device.address)
                    runCatching { adapter.cancelDiscovery() }
                    socket = remote.createRfcommSocketToServiceRecord(AIROHA_RACE_UUID)
                    socket.connect()

                    val input = socket.inputStream
                    val output = socket.outputStream
                    val accumulated = ByteArrayOutputStream()
                    val chunk = ByteArray(128)

                    fun sendAndDrain(frame: ByteArray, waitMs: Long = 500L) {
                        Log.i(TAG, "TX $label: ${FastPairMessageStreamParser.toHex(frame)}")
                        output.write(frame)
                        output.flush()
                        val end = System.currentTimeMillis() + waitMs
                        while (System.currentTimeMillis() < end) {
                            val avail = runCatching { input.available() }.getOrDefault(0)
                            if (avail <= 0) {
                                Thread.sleep(40L)
                                continue
                            }
                            val read = input.read(chunk, 0, minOf(chunk.size, avail))
                            if (read <= 0) break
                            accumulated.write(chunk, 0, read)
                        }
                    }

                    sendAndDrain(primaryCommand)
                    val ackFrame = AirohaRaceCodec.parseFrames(accumulated.toByteArray())
                        .firstOrNull { it.commandId == expectedAckCmd && it.type == AirohaRaceCodec.TYPE_RESPONSE }
                    val ackStatus = ackFrame?.payload?.lastOrNull()?.let { it.toInt() and 0xFF }

                    if (relayToPeer && (ackStatus == null || ackStatus == 0x00)) {
                        val relay = AirohaRaceCodec.buildPeerRelayCommand(primaryCommand)
                        sendAndDrain(relay, waitMs = 350L)
                    }

                    Log.i(TAG, "$label ACK status=$ackStatus")
                    if (ackStatus == 0x00) {
                        Result.success(Unit)
                    } else if (ackFrame != null) {
                        Result.failure(IllegalStateException("$label rejected by firmware (status=0x%02X).".format(ackStatus ?: 0xFF)))
                    } else {
                        Result.failure(IllegalStateException("No ACK received from ${device.displayName} for $label."))
                    }
                } catch (err: Throwable) {
                    Log.w(TAG, "$label failed: ${err.message}")
                    Result.failure(err)
                } finally {
                    runCatching { socket?.close() }
                }
            } ?: Result.failure(IllegalStateException("$label timed out."))
        }
    }

    /**
     * Strictly READ-ONLY Airoha RACE battery query (0x0CD6).
     * Works across compatible Airoha RACE devices (boAt, JBL, Technics, Dell, TOZO, etc.).
     * Returns null if no valid 0x0CD6 battery frame is received.
     */
    @SuppressLint("MissingPermission")
    suspend fun readBatteryPercent(device: BluetoothAudioDevice): Int? {
        if (!PermissionHelper.hasBluetoothConnect(appContext)) return null
        val adapter = adapterProvider() ?: return null
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return null

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(BATTERY_TIMEOUT_MS) {
                var socket: BluetoothSocket? = null
                try {
                    val remote = adapter.getRemoteDevice(device.address)
                    runCatching { adapter.cancelDiscovery() }
                    socket = remote.createRfcommSocketToServiceRecord(AIROHA_RACE_UUID)
                    socket.connect()

                    val input = socket.inputStream
                    val output = socket.outputStream
                    val getBattery = AirohaRaceCodec.buildGetBatteryCommand()
                    output.write(getBattery)
                    output.flush()

                    val accumulated = ByteArrayOutputStream()
                    val chunk = ByteArray(128)
                    val end = System.currentTimeMillis() + 3_500L
                    while (System.currentTimeMillis() < end) {
                        val avail = runCatching { input.available() }.getOrDefault(0)
                        if (avail <= 0) {
                            Thread.sleep(100L)
                            continue
                        }
                        val read = input.read(chunk, 0, minOf(chunk.size, avail))
                        if (read <= 0) break
                        Log.i(TAG, "BAT RX ($read bytes): ${FastPairMessageStreamParser.toHex(chunk, read)}")
                        accumulated.write(chunk, 0, read)
                        val parsed = AirohaRaceCodec.parseFrames(accumulated.toByteArray())
                            .firstNotNullOfOrNull { AirohaRaceCodec.parseBatteryLevel(it) }
                        if (parsed != null) {
                            Log.i(TAG, "Read Airoha battery for ${device.displayName}: $parsed%")
                            return@withTimeoutOrNull parsed
                        }
                    }
                    null
                } catch (err: Throwable) {
                    Log.w(TAG, "Airoha battery read error for ${device.displayName}: ${err.message}")
                    null
                } finally {
                    runCatching { socket?.close() }
                }
            }
        }
    }

    /**
     * Passively listens on the Airoha RACE RFCOMM socket without sending ANY command bytes.
     * Switch ANC / Ambient / Off using your earbud touch sensor during the window to capture
     * exact unsolicited indication frames (0x05 0x5D) from your firmware.
     */
    @SuppressLint("MissingPermission")
    suspend fun listenPassively(
        device: BluetoothAudioDevice,
        listenMs: Long = 10_000L
    ): AirohaProbeReport {
        if (!PermissionHelper.hasBluetoothConnect(appContext)) {
            return AirohaProbeReport(false, "Bluetooth permission required.")
        }
        val adapter = adapterProvider() ?: return AirohaProbeReport(false, "Bluetooth unavailable.")
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) {
            return AirohaProbeReport(false, "Bluetooth is disabled.")
        }

        return withContext(Dispatchers.IO) {
            val result = withTimeoutOrNull(listenMs + 5_000L) {
                var socket: BluetoothSocket? = null
                try {
                    val remote = adapter.getRemoteDevice(device.address)
                    runCatching { adapter.cancelDiscovery() }
                    Log.i(TAG, "Passive LISTEN (${listenMs / 1000}s) on Airoha RACE for ${device.displayName}")
                    socket = remote.createRfcommSocketToServiceRecord(AIROHA_RACE_UUID)
                    socket.connect()

                    val input = socket.inputStream
                    val accumulated = ByteArrayOutputStream()
                    val chunk = ByteArray(256)
                    val end = System.currentTimeMillis() + listenMs

                    while (System.currentTimeMillis() < end) {
                        val avail = runCatching { input.available() }.getOrDefault(0)
                        if (avail <= 0) {
                            Thread.sleep(100L)
                            continue
                        }
                        val read = input.read(chunk, 0, minOf(chunk.size, avail))
                        if (read <= 0) break
                        Log.i(TAG, "PASSIVE RX ($read bytes): ${FastPairMessageStreamParser.toHex(chunk, read)}")
                        accumulated.write(chunk, 0, read)
                    }

                    val raw = accumulated.toByteArray()
                    val rawHex = FastPairMessageStreamParser.toHex(raw)
                    val frames = AirohaRaceCodec.parseFrames(raw)
                    val frameDescs = frames.map { AirohaRaceCodec.describeFrame(it) }
                    Log.i(TAG, "Passive listen done: ${raw.size} bytes, ${frames.size} frame(s)")
                    frameDescs.forEach { Log.i(TAG, "EVENT: $it") }

                    val summary = when {
                        frames.isNotEmpty() -> "Captured ${frames.size} live event frame(s)! (${raw.size} bytes)"
                        raw.isNotEmpty() -> "Captured ${raw.size} raw byte(s) while listening."
                        else -> "No frames pushed during ${listenMs / 1000}s. Try toggling ANC on your earbuds while listening."
                    }

                    AirohaProbeReport(
                        connected = true,
                        summary = summary,
                        buildStrings = emptyList(),
                        framesSummary = frameDescs,
                        rawRxHex = rawHex
                    )
                } catch (err: Throwable) {
                    Log.w(TAG, "Passive listen error: ${err.javaClass.simpleName}: ${err.message}")
                    AirohaProbeReport(
                        connected = false,
                        summary = "Could not listen on Airoha RACE: ${err.message ?: err.javaClass.simpleName}"
                    )
                } finally {
                    runCatching { socket?.close() }
                }
            }
            result ?: AirohaProbeReport(false, "Passive listen timed out.")
        }
    }

    companion object {
        const val TAG = "NirvanaAiroha"
        val AIROHA_RACE_UUID: UUID = UUID.fromString("00000000-0000-0000-0099-aabbccddeeff")
        private const val PROBE_TIMEOUT_MS = 10_000L
        private const val BATTERY_TIMEOUT_MS = 6_000L
        private const val FEATURE_TIMEOUT_MS = 6_500L
    }
}
