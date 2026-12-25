package dev.jimmnext.oscar.handlers

import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.codec.Iso88591Codec
import dev.jimmnext.oscar.protocol.ByteReader
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.Tlv
import dev.jimmnext.oscar.protocol.firstUInt
import dev.jimmnext.oscar.protocol.firstUShort
import dev.jimmnext.oscar.protocol.firstValue
import dev.jimmnext.oscar.protocol.toHexString

object BuddySubtype {
    const val RIGHTS_QUERY: Int = 0x0002
    const val RIGHTS_REPLY: Int = 0x0003
    const val BUDDY_ARRIVED: Int = 0x000B
    const val BUDDY_DEPARTED: Int = 0x000C
}

enum class PresenceStatus(val statusFlag: Long) {
    ONLINE(0x0000_0000L),
    AWAY(0x0000_0001L),
    DND(0x0000_0002L),
    NA(0x0000_0004L),
    OCCUPIED(0x0000_0010L),
    FREE_FOR_CHAT(0x0000_0020L),
    INVISIBLE(0x0000_0100L),
    OFFLINE(-1L);

    companion object {
        fun fromFlags(flags: Long): PresenceStatus = when {
            (flags and 0x0100L) != 0L -> INVISIBLE
            (flags and 0x0002L) != 0L -> DND
            (flags and 0x0010L) != 0L -> OCCUPIED
            (flags and 0x0004L) != 0L -> NA
            (flags and 0x0001L) != 0L -> AWAY
            (flags and 0x0020L) != 0L -> FREE_FOR_CHAT
            else -> ONLINE
        }
    }
}

data class BuddyPresence(
    val uin: String,
    val status: PresenceStatus,
    val rawStatusFlags: Long,
    val capabilitiesHex: List<String> = emptyList(),
    val idleMinutes: Int = 0,
    val bartIconHashHex: String? = null,
)

/**
 * Семейство Buddy (SNAC 0x0003): статусы контактов, Capabilities UUID и метаданные аватара BART.
 */
object BuddyProtocol {
    fun buildRightsQuery(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.BUDDY, BuddySubtype.RIGHTS_QUERY, requestId = requestId)

    fun parseBuddyArrived(packet: SnacPacket): ParseResult<BuddyPresence> {
        if (packet.family != SnacFamily.BUDDY || packet.subtype != BuddySubtype.BUDDY_ARRIVED) {
            return ParseResult.Error("Expected SNAC 0x0003/0x000B, got $packet")
        }
        return parseUserInfoBlock(packet.data, online = true)
    }

    fun parseBuddyDeparted(packet: SnacPacket): ParseResult<BuddyPresence> {
        if (packet.family != SnacFamily.BUDDY || packet.subtype != BuddySubtype.BUDDY_DEPARTED) {
            return ParseResult.Error("Expected SNAC 0x0003/0x000C, got $packet")
        }
        return parseUserInfoBlock(packet.data, online = false)
    }

    private fun parseUserInfoBlock(data: ByteArray, online: Boolean): ParseResult<BuddyPresence> {
        if (data.size < 1) {
            return ParseResult.Error("Buddy packet empty")
        }
        val reader = ByteReader(data)
        val uinLen = reader.readUByte()
        if (!reader.hasRemaining(uinLen)) {
            return ParseResult.Error("Truncated buddy UIN: need $uinLen, got ${reader.remaining}", reader.position)
        }
        val uin = Iso88591Codec.decode(reader.readBytes(uinLen))
        if (!online) {
            return ParseResult.Ok(BuddyPresence(uin = uin, status = PresenceStatus.OFFLINE, rawStatusFlags = 0L))
        }
        if (!reader.hasRemaining(4)) {
            return ParseResult.Ok(BuddyPresence(uin = uin, status = PresenceStatus.ONLINE, rawStatusFlags = 0L))
        }
        reader.readUShortBE() // warningLevel
        val tlvCount = reader.readUShortBE()
        val tlvs = mutableListOf<Tlv>()
        repeat(tlvCount.coerceAtMost(256)) {
            if (!reader.hasRemaining(4)) return@repeat
            val type = reader.readUShortBE()
            val len = reader.readUShortBE()
            if (!reader.hasRemaining(len)) return@repeat
            tlvs += Tlv(type, reader.readBytes(len))
        }

        val rawStatus = tlvs.firstUInt(0x0006) ?: 0L
        val status = PresenceStatus.fromFlags(rawStatus)
        val idle = tlvs.firstUShort(0x0004) ?: 0
        val caps = parseCapabilities(tlvs)
        val bartHash = parseBartIconHash(tlvs.firstValue(0x001D))

        return ParseResult.Ok(
            BuddyPresence(
                uin = uin,
                status = status,
                rawStatusFlags = rawStatus,
                capabilitiesHex = caps,
                idleMinutes = idle,
                bartIconHashHex = bartHash,
            )
        )
    }

    private fun parseCapabilities(tlvs: List<Tlv>): List<String> {
        val result = mutableListOf<String>()
        // Полные 16-байтовые UUID (TLV 0x000D)
        tlvs.firstValue(0x000D)?.let { bytes ->
            var off = 0
            while (off + 16 <= bytes.size) {
                result += bytes.copyOfRange(off, off + 16).toHexString(separator = "")
                off += 16
            }
        }
        // Короткие 2-байтовые AIM/ICQ capabilities (TLV 0x0019)
        tlvs.firstValue(0x0019)?.let { bytes ->
            var off = 0
            while (off + 2 <= bytes.size) {
                val shortHex = bytes.copyOfRange(off, off + 2).toHexString(separator = "")
                result += "0946${shortHex}4C7F11D18222444553540000"
                off += 2
            }
        }
        return result
    }

    private fun parseBartIconHash(bartTlv: ByteArray?): String? {
        if (bartTlv == null || bartTlv.size < 4) return null
        val r = ByteReader(bartTlv)
        while (r.hasRemaining(4)) {
            val bartType = r.readUShortBE()
            r.readUByte() // flags
            val len = r.readUByte()
            if (!r.hasRemaining(len)) break
            val payload = r.readBytes(len)
            // BART type 0x0001 = Buddy Icon MD5 hash (обычно 16 байт)
            if (bartType == 0x0001 && payload.isNotEmpty()) {
                return payload.toHexString(separator = "")
            }
        }
        return null
    }
}
