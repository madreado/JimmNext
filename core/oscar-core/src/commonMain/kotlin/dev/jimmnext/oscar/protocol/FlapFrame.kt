package dev.jimmnext.oscar.protocol

object FlapChannel {
    const val NEW_CONNECTION: Byte = 0x01
    const val SNAC_DATA: Byte = 0x02
    const val FLAP_ERROR: Byte = 0x03
    const val CLOSE_CONNECTION: Byte = 0x04
    const val KEEP_ALIVE: Byte = 0x05
}

data class FlapHeader(
    val channel: Byte,
    val sequence: Int,
    val payloadLength: Int,
)

/**
 * Транспортный кадр FLAP (Frame Layer Protocol).
 * Инварианты (AGENTS.md §4.2, §5):
 * - payload.size <= MAX_PAYLOAD_SIZE (65535)
 * - sequence в диапазоне 0..0xFFFF
 * - переопределены equals/hashCode для корректного сравнения ByteArray.
 */
data class FlapFrame(
    val channel: Byte,
    val sequence: Int,
    val payload: ByteArray,
) {
    init {
        require(sequence in 0..0xFFFF) { "FLAP sequence out of uint16 range: $sequence" }
        require(payload.size <= MAX_PAYLOAD_SIZE) {
            "FLAP payload size ${payload.size} exceeds max $MAX_PAYLOAD_SIZE"
        }
    }

    fun encode(): ByteArray {
        val writer = ByteWriter(HEADER_SIZE + payload.size)
        writer.writeByte(START_MARKER)
        writer.writeByte(channel)
        writer.writeUShortBE(sequence)
        writer.writeUShortBE(payload.size)
        writer.writeBytes(payload)
        return writer.toByteArray()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FlapFrame) return false
        return channel == other.channel &&
            sequence == other.sequence &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = channel.hashCode()
        result = 31 * result + sequence
        result = 31 * result + payload.contentHashCode()
        return result
    }

    override fun toString(): String =
        "FlapFrame(channel=0x${(channel.toInt() and 0xFF).toString(16).padStart(2, '0')}, seq=$sequence, len=${payload.size})"

    companion object {
        const val START_MARKER: Int = 0x2A
        const val HEADER_SIZE: Int = 6
        const val MAX_PAYLOAD_SIZE: Int = 0xFFFF

        val PROTOCOL_VERSION_1_PAYLOAD: ByteArray = byteArrayOf(0x00, 0x00, 0x00, 0x01)

        fun decodeHeader(headerBytes: ByteArray): ParseResult<FlapHeader> {
            if (headerBytes.size < HEADER_SIZE) {
                return ParseResult.Error("FLAP header too short: ${headerBytes.size} bytes", 0)
            }
            val reader = ByteReader(headerBytes, 0, HEADER_SIZE)
            val marker = reader.readUByte()
            if (marker != START_MARKER) {
                return ParseResult.Error("Invalid FLAP start marker: 0x${marker.toString(16)}", 0)
            }
            val channel = reader.readByte()
            val sequence = reader.readUShortBE()
            val length = reader.readUShortBE()
            return ParseResult.Ok(FlapHeader(channel, sequence, length))
        }

        fun decode(rawFrame: ByteArray): ParseResult<FlapFrame> {
            val headerResult = decodeHeader(rawFrame)
            if (headerResult is ParseResult.Error) return headerResult
            val header = (headerResult as ParseResult.Ok).value
            val expectedTotal = HEADER_SIZE + header.payloadLength
            if (rawFrame.size < expectedTotal) {
                return ParseResult.Error(
                    "Truncated FLAP frame: need $expectedTotal bytes, got ${rawFrame.size}",
                    HEADER_SIZE,
                )
            }
            val payload = rawFrame.copyOfRange(HEADER_SIZE, expectedTotal)
            return ParseResult.Ok(FlapFrame(header.channel, header.sequence, payload))
        }
    }
}
