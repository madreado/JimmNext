package dev.jimmnext.oscar.handlers

import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.codec.OscarTextCodec
import dev.jimmnext.oscar.protocol.ByteReader
import dev.jimmnext.oscar.protocol.ByteWriter
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.Tlv
import dev.jimmnext.oscar.protocol.firstValue

object SsiSubtype {
    const val RIGHTS_QUERY: Int = 0x0002
    const val RIGHTS_REPLY: Int = 0x0003
    const val ROSTER_REQUEST: Int = 0x0004
    const val ROSTER_CHECKOUT: Int = 0x0005
    const val ROSTER_REPLY: Int = 0x0006
    const val ROSTER_ACTIVATE: Int = 0x0007
    const val ITEM_ADD: Int = 0x0008
    const val ITEM_UPDATE: Int = 0x0009
    const val ITEM_DELETE: Int = 0x000A
    const val MODIFY_ACK: Int = 0x000E
    const val ROSTER_UP_TO_DATE: Int = 0x000F
    const val EDIT_BEGIN: Int = 0x0011
    const val EDIT_END: Int = 0x0012
}

object SsiItemType {
    const val BUDDY: Int = 0x0000
    const val GROUP: Int = 0x0001
    const val PERMIT_VISIBLE: Int = 0x0002
    const val DENY_INVISIBLE: Int = 0x0003
    const val PD_INFO: Int = 0x0004
    const val PRESENCE_INFO: Int = 0x0005
    const val IGNORE: Int = 0x000E
    const val LAST_UPDATE_DATE: Int = 0x000F
    const val ICON_INFO: Int = 0x0014
}

data class SsiItem(
    val name: String,
    val groupId: Int,
    val itemId: Int,
    val type: Int,
    val tlvs: List<Tlv> = emptyList(),
) {
    /** Дружественное имя контакта (TLV 0x0131), с каскадным декодером UTF-8 -> CP1251. */
    val alias: String?
        get() = tlvs.firstValue(0x0131)?.let { OscarTextCodec.decodeIncoming(it) }?.takeIf { it.isNotBlank() }

    /** Запрос авторизации ожидает подтверждения (TLV 0x0066). */
    val awaitingAuth: Boolean
        get() = tlvs.any { it.type == 0x0066 }
}

data class SsiGroup(
    val groupId: Int,
    val name: String,
    val childOrderIds: List<Int>,
)

data class SsiContact(
    val uin: String,
    val groupId: Int,
    val itemId: Int,
    val displayName: String,
    val awaitingAuth: Boolean,
)

data class SsiRoster(
    val version: Int,
    val lastModifiedTimestamp: Long,
    val items: List<SsiItem>,
    val groups: List<SsiGroup>,
    val contacts: List<SsiContact>,
    val visibleList: Set<String>,
    val invisibleList: Set<String>,
    val ignoreList: Set<String>,
)

data class SsiReplyChunk(
    val version: Int,
    val items: List<SsiItem>,
    val lastModifiedTimestamp: Long,
    val isFinalChunk: Boolean,
)

/**
 * Протокол серверного контакт-листа SSI (SNAC 0x0013).
 * Включает SsiRosterAssembler для корректной склейки фрагментированных ответов (флаг SNAC 0x0001).
 */
object SsiProtocol {
    fun buildRightsQuery(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.SSI, SsiSubtype.RIGHTS_QUERY, requestId = requestId)

    fun buildRosterRequest(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.SSI, SsiSubtype.ROSTER_REQUEST, requestId = requestId)

    /**
     * Дифференциальная проверка актуальности кэша SSI (для быстрого реконнекта на мобильных / iOS).
     */
    fun buildRosterCheckout(lastModifiedTimestamp: Long, itemCount: Int, requestId: Long): SnacPacket {
        val writer = ByteWriter(6)
            .writeUIntBE(lastModifiedTimestamp)
            .writeUShortBE(itemCount)
        return SnacPacket(SnacFamily.SSI, SsiSubtype.ROSTER_CHECKOUT, requestId = requestId, data = writer.toByteArray())
    }

    fun buildActivate(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.SSI, SsiSubtype.ROSTER_ACTIVATE, requestId = requestId)

    fun buildEditBegin(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.SSI, SsiSubtype.EDIT_BEGIN, requestId = requestId)

    fun buildEditEnd(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.SSI, SsiSubtype.EDIT_END, requestId = requestId)

    fun parseRosterReplyChunk(packet: SnacPacket): ParseResult<SsiReplyChunk> {
        if (packet.family != SnacFamily.SSI || packet.subtype != SsiSubtype.ROSTER_REPLY) {
            return ParseResult.Error("Expected SNAC 0x0013/0x0006, got $packet")
        }
        if (packet.data.size < 3) {
            return ParseResult.Error("SSI Roster Reply too short: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        val version = reader.readUByte()
        val itemCount = reader.readUShortBE()
        val items = ArrayList<SsiItem>(itemCount.coerceAtMost(2048))

        repeat(itemCount) { index ->
            if (!reader.hasRemaining(2)) {
                return ParseResult.Error("Truncated SSI item #$index nameLen", reader.position)
            }
            val nameLen = reader.readUShortBE()
            if (!reader.hasRemaining(nameLen + 8)) {
                return ParseResult.Error(
                    "Truncated SSI item #$index (nameLen=$nameLen, remaining=${reader.remaining})",
                    reader.position,
                )
            }
            val nameBytes = reader.readBytes(nameLen)
            val name = OscarTextCodec.decodeIncoming(nameBytes)
            val groupId = reader.readUShortBE()
            val itemId = reader.readUShortBE()
            val type = reader.readUShortBE()
            val tlvLen = reader.readUShortBE()
            if (!reader.hasRemaining(tlvLen)) {
                return ParseResult.Error(
                    "Truncated SSI item #$index TLVs (tlvLen=$tlvLen, remaining=${reader.remaining})",
                    reader.position,
                )
            }
            val tlvStart = reader.position
            val parsedTlvs = Tlv.parseAll(packet.data, offset = tlvStart, length = tlvLen)
            if (parsedTlvs is ParseResult.Error) return parsedTlvs
            reader.skip(tlvLen)
            items += SsiItem(
                name = name,
                groupId = groupId,
                itemId = itemId,
                type = type,
                tlvs = (parsedTlvs as ParseResult.Ok).value,
            )
        }

        val lastMod = if (reader.hasRemaining(4)) reader.readUIntBE() else 0L
        return ParseResult.Ok(
            SsiReplyChunk(
                version = version,
                items = items,
                lastModifiedTimestamp = lastMod,
                isFinalChunk = !packet.hasMoreReplies,
            )
        )
    }

    fun buildRosterModel(version: Int, lastModifiedTimestamp: Long, items: List<SsiItem>): SsiRoster {
        val groups = items
            .filter { it.type == SsiItemType.GROUP && it.groupId != 0 }
            .map { grp ->
                val orderBytes = grp.tlvs.firstValue(0x00C8)
                val orderIds = if (orderBytes != null && orderBytes.size >= 2) {
                    val r = ByteReader(orderBytes)
                    buildList(orderBytes.size / 2) {
                        while (r.hasRemaining(2)) add(r.readUShortBE())
                    }
                } else {
                    emptyList()
                }
                SsiGroup(groupId = grp.groupId, name = grp.name, childOrderIds = orderIds)
            }

        val contacts = items
            .filter { it.type == SsiItemType.BUDDY && it.name.isNotBlank() }
            .map { buddy ->
                SsiContact(
                    uin = buddy.name,
                    groupId = buddy.groupId,
                    itemId = buddy.itemId,
                    displayName = buddy.alias ?: buddy.name,
                    awaitingAuth = buddy.awaitingAuth,
                )
            }

        val visible = items.filter { it.type == SsiItemType.PERMIT_VISIBLE && it.name.isNotBlank() }.mapTo(linkedSetOf()) { it.name }
        val invisible = items.filter { it.type == SsiItemType.DENY_INVISIBLE && it.name.isNotBlank() }.mapTo(linkedSetOf()) { it.name }
        val ignore = items.filter { it.type == SsiItemType.IGNORE && it.name.isNotBlank() }.mapTo(linkedSetOf()) { it.name }

        return SsiRoster(
            version = version,
            lastModifiedTimestamp = lastModifiedTimestamp,
            items = items,
            groups = groups,
            contacts = contacts,
            visibleList = visible,
            invisibleList = invisible,
            ignoreList = ignore,
        )
    }
}

/**
 * Сборщик многопакетного ответа SSI (SNAC 0x0013/0x0006 с флагом 0x0001 MORE_REPLIES_FOLLOW).
 */
class SsiRosterAssembler {
    private val accumulated = mutableListOf<SsiItem>()
    private var version: Int = 0
    private var lastModified: Long = 0L

    fun feed(packet: SnacPacket): ParseResult<SsiRoster?> {
        val chunkRes = SsiProtocol.parseRosterReplyChunk(packet)
        if (chunkRes is ParseResult.Error) return chunkRes
        val chunk = (chunkRes as ParseResult.Ok).value

        version = chunk.version
        accumulated += chunk.items
        if (chunk.lastModifiedTimestamp != 0L) {
            lastModified = chunk.lastModifiedTimestamp
        }

        return if (chunk.isFinalChunk) {
            val roster = SsiProtocol.buildRosterModel(version, lastModified, accumulated.toList())
            reset()
            ParseResult.Ok(roster)
        } else {
            ParseResult.Ok(null)
        }
    }

    fun reset() {
        accumulated.clear()
        version = 0
        lastModified = 0L
    }
}
