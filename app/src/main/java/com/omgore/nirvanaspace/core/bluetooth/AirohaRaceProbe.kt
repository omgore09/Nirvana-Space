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
    const val CMD_APP_STATE_QUERY: Int = 0x2100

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
                    drain(1_500L)

                    // Step 3: Send APP_STATE_QUERY (0x2100 payload [0x0A]) — read-only
                    val getAppState = AirohaRaceCodec.buildReadCommand(
                        AirohaRaceCodec.CMD_APP_STATE_QUERY,
                        byteArrayOf(0x0A)
                    )
                    Log.i(TAG, "TX APP_STATE_QUERY: ${FastPairMessageStreamParser.toHex(getAppState)}")
                    output.write(getAppState)
                    output.flush()
                    drain(1_500L)

                    val raw = accumulated.toByteArray()
                    val rawHex = FastPairMessageStreamParser.toHex(raw)
                    val frames = AirohaRaceCodec.parseFrames(raw)
                    val strings = frames.flatMap { it.asciiStrings }.ifEmpty {
                        AirohaRaceCodec.extractPrintableStrings(raw)
                    }.distinct()
                    val frameDescs = frames.map { f ->
                        val label = when (f.commandId) {
                            AirohaRaceCodec.CMD_GET_BUILD_VERSION -> "BUILD_VERSION"
                            AirohaRaceCodec.CMD_APP_STATE_QUERY -> "APP_STATE"
                            else -> f.commandIdHex
                        }
                        "$label (type=${f.typeHex}, ${f.payload.size}B): ${f.payloadHex.take(48)}"
                    }

                    Log.i(TAG, "Probe finished: ${raw.size} bytes, ${frames.size} frame(s), strings=$strings")
                    frameDescs.forEach { Log.i(TAG, "FRAME: $it") }

                    val summary = when {
                        strings.isNotEmpty() -> "RACE responded! Detected: ${strings.joinToString(" · ")}"
                        frames.isNotEmpty() -> "RACE responded with ${frames.size} binary frame(s) (${raw.size} bytes)."
                        raw.isNotEmpty() -> "Received ${raw.size} non-RACE byte(s) over UUID 00000099."
                        else -> "RFCOMM connected, but no response received to read-only queries (may require auth or vendor handshake)."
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

    companion object {
        const val TAG = "NirvanaAiroha"
        val AIROHA_RACE_UUID: UUID = UUID.fromString("00000000-0000-0000-0099-aabbccddeeff")
        private const val PROBE_TIMEOUT_MS = 10_000L
    }
}
