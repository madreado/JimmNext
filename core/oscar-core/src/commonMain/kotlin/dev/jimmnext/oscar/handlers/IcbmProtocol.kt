package dev.jimmnext.oscar.handlers

import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.codec.Iso88591Codec
import dev.jimmnext.oscar.codec.OscarTextCodec
import dev.jimmnext.oscar.protocol.ByteReader
import dev.jimmnext.oscar.protocol.ByteWriter
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.Tlv
import dev.jimmnext.oscar.protocol.firstUInt
import dev.jimmnext.oscar.protocol.firstValue
import dev.jimmnext.oscar.protocol.toHexString

object IcbmSubtype {
    const val SET_PARAMS: Int = 0x0002
    const val PARAMS_QUERY: Int = 0x0004
    const val PARAMS_REPLY: Int = 0x0005
    const val SEND_MESSAGE: Int = 0x0006
    const val INCOMING_MESSAGE: Int = 0x0007
    const val SERVER_ACK: Int = 0x000C
    const val RETRIEVE_OFFLINE: Int = 0x0010
    const val CLIENT_EVENT_MTN: Int = 0x0014
}

enum class TypingState(val code: Int) {
    FINISHED(0x0000),
    TYPED(0x0001),
    BEGAN(0x0002);

    companion object {
        fun fromCode(code: Int): TypingState = entries.firstOrNull { it.code == code } ?: FINISHED
    }
}

data class IncomingIcbmMessage(
    val cookieHex: String,
    val channel: Int,
    val senderUin: String,
    val text: String,
    val isOffline: Boolean,
    val offlineTimestampSec: Long? = null,
    val rendezvousCapabilityHex: String? = null,
)

data class IcbmServerAck(
    val cookieHex: String,
    val channel: Int,
    val recipientUin: String,
)

data class TypingNotification(
    val senderUin: String,
    val channel: Int,
    val state: TypingState,
)

/**
 * Семейство ICBM (SNAC 0x0004): обмен сообщениями (канал 1 + задел канала 2/4),
 * подтверждения доставки SERVER_ACK (0x000C), оффлайн-очередь (0x0010) и индикатор набора MTN (0x0014).
 */
object IcbmProtocol {
    const val CHANNEL_PLAIN_TEXT: Int = 1
    const val CHANNEL_RENDEZVOUS: Int = 2
    const val CHANNEL_LEGACY_ICQ: Int = 4

    // Включаем: канал сообщений, MTN typing notifications, оффлайн-сообщения
    private const val DEFAULT_ICBM_FLAGS: Long = 0x0000_010BL

    fun buildParamsQuery(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.ICBM, IcbmSubtype.PARAMS_QUERY, requestId = requestId)

    fun buildSetParams(requestId: Long): SnacPacket {
        val writer = ByteWriter(16)
            .writeUShortBE(0) // channel = 0 (применяется глобально)
            .writeUIntBE(DEFAULT_ICBM_FLAGS)
            .writeUShortBE(8000) // max message size
            .writeUShortBE(999)  // max sender warn level
            .writeUShortBE(999)  // max receiver warn level
            .writeUIntBE(0L)     // min message interval ms
        return SnacPacket(SnacFamily.ICBM, IcbmSubtype.SET_PARAMS, requestId = requestId, data = writer.toByteArray())
    }

    fun buildRetrieveOfflineMessages(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.ICBM, IcbmSubtype.RETRIEVE_OFFLINE, requestId = requestId)

    /**
     * Сборка SNAC 0x0004/0x0006 (исходящее текстовое сообщение, канал 1).
     * Автоматически кодирует латиницу в ASCII, кириллицу/Unicode — в UTF-16BE.
     * Всегда запрашивает SERVER_ACK (TLV 0x0003) и оффлайн-хранение (TLV 0x0006).
     */
    fun buildSendTextMessage(
        recipientUin: String,
        text: String,
        cookie8Bytes: ByteArray,
        requestId: Long,
        storeIfOffline: Boolean = true,
    ): SnacPacket {
        require(cookie8Bytes.size == 8) { "ICBM cookie must be exactly 8 bytes, got ${cookie8Bytes.size}" }
        val uinBytes = Iso88591Codec.encode(recipientUin)
        val (charsetId, textBytes) = OscarTextCodec.encodeOutgoing(text)

        // Внутренний фрагмент 0x0501 (capabilities = 0x01) + фрагмент 0x0101 (charset + subset + текст)
        val tlv02Payload = ByteWriter(16 + textBytes.size)
            .writeByte(0x05).writeByte(0x01).writeUShortBE(1).writeByte(0x01)
            .writeByte(0x01).writeByte(0x01).writeUShortBE(4 + textBytes.size)
            .writeUShortBE(charsetId)
            .writeUShortBE(0x0000) // subset
            .writeBytes(textBytes)
            .toByteArray()

        val tlvs = buildList {
            add(Tlv(0x0002, tlv02Payload))
            add(Tlv.empty(0x0003)) // Запрос SERVER_ACK (0x0004/0x000C)
            if (storeIfOffline) {
                add(Tlv.empty(0x0006)) // Сохранить на сервере, если собеседник оффлайн
            }
        }
        val tlvBytes = Tlv.encodeAll(tlvs)

        val body = ByteWriter(11 + uinBytes.size + tlvBytes.size)
            .writeBytes(cookie8Bytes)
            .writeUShortBE(CHANNEL_PLAIN_TEXT)
            .writeByte(uinBytes.size)
            .writeBytes(uinBytes)
            .writeBytes(tlvBytes)
            .toByteArray()

        return SnacPacket(
            family = SnacFamily.ICBM,
            subtype = IcbmSubtype.SEND_MESSAGE,
            requestId = requestId,
            data = body,
        )
    }

    fun parseIncomingMessage(packet: SnacPacket): ParseResult<IncomingIcbmMessage> {
        if (packet.family != SnacFamily.ICBM || packet.subtype != IcbmSubtype.INCOMING_MESSAGE) {
            return ParseResult.Error("Expected SNAC 0x0004/0x0007, got $packet")
        }
        if (packet.data.size < 15) {
            return ParseResult.Error("Incoming ICBM too short: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        val cookie = reader.readBytes(8)
        val channel = reader.readUShortBE()
        val uinLen = reader.readUByte()
        if (!reader.hasRemaining(uinLen + 4)) {
            return ParseResult.Error("Truncated ICBM sender block", reader.position)
        }
        val senderUin = Iso88591Codec.decode(reader.readBytes(uinLen))
        reader.readUShortBE() // warningLevel
        val senderTlvCount = reader.readUShortBE()

        // Пропускаем fixed-count TLV информации об отправителе
        repeat(senderTlvCount.coerceAtMost(256)) {
            if (!reader.hasRemaining(4)) return ParseResult.Error("Truncated ICBM sender TLV", reader.position)
            reader.readUShortBE() // type
            val len = reader.readUShortBE()
            if (!reader.hasRemaining(len)) return ParseResult.Error("Truncated ICBM sender TLV value", reader.position)
            reader.skip(len)
        }

        // Остаток пакета — TLV самого сообщения
        val msgTlvsRes = Tlv.parseAll(packet.data, offset = reader.position)
        if (msgTlvsRes is ParseResult.Error) return msgTlvsRes
        val msgTlvs = (msgTlvsRes as ParseResult.Ok).value

        val isOffline = msgTlvs.any { it.type == 0x0006 }
        val offlineTs = msgTlvs.firstUInt(0x0016)

        return when (channel) {
            CHANNEL_PLAIN_TEXT -> {
                val msgBlob = msgTlvs.firstValue(0x0002)
                    ?: return ParseResult.Error("ICBM channel 1 missing TLV 0x0002")
                val text = decodeChannel1MessageBlob(msgBlob)
                    ?: return ParseResult.Error("ICBM channel 1 TLV 0x0002 missing text fragment 0x0101")
                ParseResult.Ok(
                    IncomingIcbmMessage(
                        cookieHex = cookie.toHexString(separator = ""),
                        channel = channel,
                        senderUin = senderUin,
                        text = text,
                        isOffline = isOffline,
                        offlineTimestampSec = offlineTs,
                    )
                )
            }
            CHANNEL_RENDEZVOUS -> {
                // Канал 2: в TLV 0x0005 лежит type(2B) + cookie(8B) + capabilityUUID(16B) + ...
                val rdv = msgTlvs.firstValue(0x0005)
                val capHex = if (rdv != null && rdv.size >= 26) {
                    rdv.copyOfRange(10, 26).toHexString(separator = "")
                } else {
                    null
                }
                ParseResult.Ok(
                    IncomingIcbmMessage(
                        cookieHex = cookie.toHexString(separator = ""),
                        channel = channel,
                        senderUin = senderUin,
                        text = "",
                        isOffline = isOffline,
                        offlineTimestampSec = offlineTs,
                        rendezvousCapabilityHex = capHex,
                    )
                )
            }
            CHANNEL_LEGACY_ICQ -> {
                // Канал 4: TLV 0x0005 = uin(4B LE) + msgType(1B) + flags(1B) + textLen(2B LE) + text
                val raw = msgTlvs.firstValue(0x0005)
                val text = if (raw != null && raw.size >= 8) {
                    val r = ByteReader(raw)
                    r.skip(6)
                    val len = r.readUShortLE().coerceAtMost(r.remaining)
                    val rawText = r.readBytes(len)
                    val trimmed = if (rawText.isNotEmpty() && rawText.last() == 0.toByte()) {
                        rawText.copyOf(rawText.size - 1)
                    } else {
                        rawText
                    }
                    OscarTextCodec.decodeIncoming(trimmed)
                } else {
                    ""
                }
                ParseResult.Ok(
                    IncomingIcbmMessage(
                        cookieHex = cookie.toHexString(separator = ""),
                        channel = channel,
                        senderUin = senderUin,
                        text = text,
                        isOffline = isOffline,
                        offlineTimestampSec = offlineTs,
                    )
                )
            }
            else -> ParseResult.Ok(
                IncomingIcbmMessage(
                    cookieHex = cookie.toHexString(separator = ""),
                    channel = channel,
                    senderUin = senderUin,
                    text = "",
                    isOffline = isOffline,
                    offlineTimestampSec = offlineTs,
                )
            )
        }
    }

    fun parseServerAck(packet: SnacPacket): ParseResult<IcbmServerAck> {
        if (packet.family != SnacFamily.ICBM || packet.subtype != IcbmSubtype.SERVER_ACK) {
            return ParseResult.Error("Expected SNAC 0x0004/0x000C, got $packet")
        }
        if (packet.data.size < 11) {
            return ParseResult.Error("ICBM ServerAck too short: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        val cookie = reader.readBytes(8)
        val channel = reader.readUShortBE()
        val uinLen = reader.readUByte()
        if (!reader.hasRemaining(uinLen)) {
            return ParseResult.Error("ICBM ServerAck truncated UIN", reader.position)
        }
        val uin = Iso88591Codec.decode(reader.readBytes(uinLen))
        return ParseResult.Ok(IcbmServerAck(cookie.toHexString(separator = ""), channel, uin))
    }

    fun buildTypingNotification(
        recipientUin: String,
        state: TypingState,
        requestId: Long,
        channel: Int = CHANNEL_PLAIN_TEXT,
    ): SnacPacket {
        val uinBytes = Iso88591Codec.encode(recipientUin)
        val writer = ByteWriter(13 + uinBytes.size)
            .writeBytes(ByteArray(8)) // zero cookie for MTN
            .writeUShortBE(channel)
            .writeByte(uinBytes.size)
            .writeBytes(uinBytes)
            .writeUShortBE(state.code)
        return SnacPacket(
            family = SnacFamily.ICBM,
            subtype = IcbmSubtype.CLIENT_EVENT_MTN,
            requestId = requestId,
            data = writer.toByteArray(),
        )
    }

    fun parseTypingNotification(packet: SnacPacket): ParseResult<TypingNotification> {
        if (packet.family != SnacFamily.ICBM || packet.subtype != IcbmSubtype.CLIENT_EVENT_MTN) {
            return ParseResult.Error("Expected SNAC 0x0004/0x0014, got $packet")
        }
        if (packet.data.size < 13) {
            return ParseResult.Error("MTN packet too short: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        reader.skip(8) // cookie
        val channel = reader.readUShortBE()
        val uinLen = reader.readUByte()
        if (!reader.hasRemaining(uinLen + 2)) {
            return ParseResult.Error("MTN packet truncated", reader.position)
        }
        val senderUin = Iso88591Codec.decode(reader.readBytes(uinLen))
        val eventCode = reader.readUShortBE()
        return ParseResult.Ok(TypingNotification(senderUin, channel, TypingState.fromCode(eventCode)))
    }

    private fun decodeChannel1MessageBlob(blob: ByteArray): String? {
        val reader = ByteReader(blob)
        val parts = mutableListOf<String>()
        while (reader.hasRemaining(4)) {
            val fragId = reader.readUByte()
            reader.readUByte() // fragVer (обычно 0x01)
            val fragLen = reader.readUShortBE()
            if (!reader.hasRemaining(fragLen)) break
            val fragData = reader.readBytes(fragLen)
            if (fragId == 0x01 && fragData.size >= 4) {
                val fr = ByteReader(fragData)
                val charsetId = fr.readUShortBE()
                fr.readUShortBE() // subset
                val textBytes = fr.readRemainingBytes()
                parts += OscarTextCodec.decodeIncoming(textBytes, charsetId)
            }
        }
        return if (parts.isEmpty()) null else parts.joinToString("")
    }
}
