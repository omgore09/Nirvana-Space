package com.omgore.nirvanaspace.core.bluetooth

/**
 * Pure Kotlin parser for Google Fast Pair Message Stream (UUID df21fe2c-2515-4fdb-8886-f12c4d67927c)
 * battery frames (Message Group 0x03, Message Code 0x03: Battery Updated).
 *
 * Frame layout:
 *   [0]      messageGroup (0x03 = Device Information Event)
 *   [1]      messageCode  (0x03 = Battery Updated)
 *   [2..3]   additionalDataLength (uint16 big-endian, typically 0x00 0x03)
 *   [4..]    battery bytes for [Left, Right, Case]:
 *            bit 7 (0x80) = isCharging
 *            bits 6..0 (0x7F) = percentage 0..100, or 0x7F (127) if unknown
 */
object FastPairMessageStreamParser {

    const val GROUP_DEVICE_INFO: Int = 0x03
    const val CODE_BATTERY_UPDATED: Int = 0x03

    data class ParsedBatteryComponent(
        val percent: Int?,
        val isCharging: Boolean
    )

    data class ParsedFastPairBattery(
        val left: ParsedBatteryComponent,
        val right: ParsedBatteryComponent,
        val case: ParsedBatteryComponent
    ) {
        fun toTelemetry(): BatteryTelemetry? {
            val anyKnown = left.percent != null || right.percent != null || case.percent != null
            if (!anyKnown) return null
            val knownValues = listOfNotNull(left.percent, right.percent)
            val overall = if (knownValues.isNotEmpty()) knownValues.min() else null
            return BatteryTelemetry(
                overallPercent = overall,
                leftPercent = left.percent,
                rightPercent = right.percent,
                casePercent = case.percent,
                isLeftCharging = left.isCharging,
                isRightCharging = right.isCharging,
                isCaseCharging = case.isCharging,
                source = "Google Fast Pair RFCOMM"
            )
        }
    }

    fun decodeComponent(rawByte: Int): ParsedBatteryComponent {
        val unsigned = rawByte and 0xFF
        val isCharging = (unsigned and 0x80) != 0
        val value = unsigned and 0x7F
        val validPercent = if (value in 0..100) value else null
        return ParsedBatteryComponent(percent = validPercent, isCharging = isCharging)
    }

    /**
     * Scans a raw stream buffer for a complete Fast Pair Battery Updated frame.
     * Returns null if no valid frame is present yet.
     */
    fun parseBatteryFrame(buffer: ByteArray, length: Int = buffer.size): ParsedFastPairBattery? {
        if (length < 7) return null
        var i = 0
        while (i <= length - 7) {
            val group = buffer[i].toInt() and 0xFF
            val code = buffer[i + 1].toInt() and 0xFF
            val dataLen = ((buffer[i + 2].toInt() and 0xFF) shl 8) or (buffer[i + 3].toInt() and 0xFF)
            if (group == GROUP_DEVICE_INFO &&
                code == CODE_BATTERY_UPDATED &&
                dataLen >= 3 &&
                dataLen <= 12 &&
                i + 4 + dataLen <= length
            ) {
                val left = decodeComponent(buffer[i + 4].toInt())
                val right = decodeComponent(buffer[i + 5].toInt())
                val caseBatt = decodeComponent(buffer[i + 6].toInt())
                return ParsedFastPairBattery(left = left, right = right, case = caseBatt)
            }
            i++
        }
        return null
    }

    /**
     * Helper to build an acknowledgement packet (Group 0xFF, Code 0x01) per Fast Pair spec.
     */
    fun buildAckPacket(ackedGroup: Int, ackedCode: Int): ByteArray = byteArrayOf(
        0xFF.toByte(),
        0x01.toByte(),
        0x00.toByte(),
        0x02.toByte(),
        ackedGroup.toByte(),
        ackedCode.toByte()
    )

    fun toHex(bytes: ByteArray, length: Int = bytes.size): String =
        bytes.take(length.coerceAtMost(bytes.size))
            .joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
}
