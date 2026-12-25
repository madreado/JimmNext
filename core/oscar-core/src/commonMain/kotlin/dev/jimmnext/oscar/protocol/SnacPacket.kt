package dev.jimmnext.oscar.protocol

/**
 * Команда уровня SNAC (Simple Network Atomic Communication).
 *
 * КРИТИЧЕСКИЙ ИНВАРИАНТ (AGENTS.md §4.2):
 * - 0x8000 (FLAG_OPT_TLV_PRESENT): перед телом SNAC присутствует LTLV-блок (2-байтная длина + TLV).
 * - 0x0001 (FLAG_MORE_REPLIES_FOLLOW): ответ фрагментирован на несколько SNAC с тем же requestId.
 */
data class SnacPacket(
    val family: Int,
    val subtype: Int,
    val flags: Int = 0,
    val requestId: Long = 0L,
    val data: ByteArray = ByteArray(0),
    val optionalTlvs: List<Tlv> = emptyList(),
) {
    init {
        require(family in 0..0xFFFF) { "SNAC family out of uint16 range: $family" }
        require(subtype in 0..0xFFFF) { "SNAC subtype out of uint16 range: $subtype" }
        require(flags in 0..0xFFFF) { "SNAC flags out of uint16 range: $flags" }
        require(requestId in 0L..0xFFFF_FFFFL) { "SNAC requestId out of uint32 range: $requestId" }
    }

    val hasOptionalTlvs: Boolean get() = (flags and FLAG_OPT_TLV_PRESENT) != 0 || optionalTlvs.isNotEmpty()
    val hasMoreReplies: Boolean get() = (flags and FLAG_MORE_REPLIES_FOLLOW) != 0

    fun encode(): ByteArray {
        val optBytes = if (optionalTlvs.isNotEmpty()) Tlv.encodeAll(optionalTlvs) else ByteArray(0)
        val effectiveFlags = if (optionalTlvs.isNotEmpty()) flags or FLAG_OPT_TLV_PRESENT else flags
        val headerExtra = if (optionalTlvs.isNotEmpty()) 2 + optBytes.size else 0
        val writer = ByteWriter(HEADER_SIZE + headerExtra + data.size)
        writer.writeUShortBE(family)
        writer.writeUShortBE(subtype)
        writer.writeUShortBE(effectiveFlags)
        writer.writeUIntBE(requestId)
        if (optionalTlvs.isNotEmpty()) {
            writer.writeUShortBE(optBytes.size)
            writer.writeBytes(optBytes)
        }
        writer.writeBytes(data)
        return writer.toByteArray()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SnacPacket) return false
        return family == other.family &&
            subtype == other.subtype &&
            flags == other.flags &&
            requestId == other.requestId &&
            data.contentEquals(other.data) &&
            optionalTlvs == other.optionalTlvs
    }

    override fun hashCode(): Int {
        var result = family
        result = 31 * result + subtype
        result = 31 * result + flags
        result = 31 * result + requestId.hashCode()
        result = 31 * result + data.contentHashCode()
        result = 31 * result + optionalTlvs.hashCode()
        return result
    }

    override fun toString(): String {
        val f = family.toString(16).uppercase().padStart(4, '0')
        val s = subtype.toString(16).uppercase().padStart(4, '0')
        val fl = flags.toString(16).uppercase().padStart(4, '0')
        return "SnacPacket(0x$f/0x$s, flags=0x$fl, reqId=$requestId, optTlvs=${optionalTlvs.size}, dataLen=${data.size})"
    }

    companion object {
        const val HEADER_SIZE: Int = 10
        const val FLAG_OPT_TLV_PRESENT: Int = 0x8000
        const val FLAG_MORE_REPLIES_FOLLOW: Int = 0x0001

        fun parse(bytes: ByteArray): ParseResult<SnacPacket> {
            if (bytes.size < HEADER_SIZE) {
                return ParseResult.Error("SNAC packet too short: ${bytes.size} bytes (min $HEADER_SIZE)", 0)
            }
            val reader = ByteReader(bytes)
            val family = reader.readUShortBE()
            val subtype = reader.readUShortBE()
            val flags = reader.readUShortBE()
            val requestId = reader.readUIntBE()

            val optTlvs: List<Tlv> = if ((flags and FLAG_OPT_TLV_PRESENT) != 0) {
                if (reader.remaining < 2) {
                    return ParseResult.Error("SNAC has OPT_TLV_PRESENT (0x8000) but missing LTLV length", reader.position)
                }
                val ltlvLen = reader.readUShortBE()
                if (ltlvLen > reader.remaining) {
                    return ParseResult.Error(
                        "SNAC LTLV length $ltlvLen exceeds remaining ${reader.remaining} bytes",
                        reader.position,
                    )
                }
                val ltlvStart = reader.position
                val parsed = Tlv.parseAll(bytes, offset = ltlvStart, length = ltlvLen)
                if (parsed is ParseResult.Error) return parsed
                reader.skip(ltlvLen)
                (parsed as ParseResult.Ok).value
            } else {
                emptyList()
            }

            val body = reader.readRemainingBytes()
            return ParseResult.Ok(
                SnacPacket(
                    family = family,
                    subtype = subtype,
                    flags = flags,
                    requestId = requestId,
                    data = body,
                    optionalTlvs = optTlvs,
                )
            )
        }
    }
}
