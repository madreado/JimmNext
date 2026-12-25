package dev.jimmnext.oscar.auth

import dev.jimmnext.oscar.crypto.OscarCrypto
import dev.jimmnext.oscar.protocol.ByteWriter
import dev.jimmnext.oscar.protocol.FlapChannel
import dev.jimmnext.oscar.protocol.FlapFrame
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.Tlv
import dev.jimmnext.oscar.protocol.firstUShort
import dev.jimmnext.oscar.protocol.firstUtf8
import dev.jimmnext.oscar.protocol.firstValue

/**
 * Классическая legacy-авторизация FLAP Channel 1 (XOR Roasted Password)
 * и разбор ответа BOS-редиректа из FLAP Channel 4 (CLOSE_CONNECTION).
 */
object FlapRoastedAuth {
    fun buildChannel1LoginPayload(
        screenName: String,
        password: String,
        identity: ClientIdentity = ClientIdentity(),
    ): ByteArray {
        val tlvs = listOf(
            Tlv.utf8(0x0001, screenName),
            Tlv(0x0002, OscarCrypto.roastPassword(password)),
            Tlv.utf8(0x0003, identity.name),
            Tlv.uShort(0x0016, identity.clientId),
            Tlv.uShort(0x0017, identity.majorVersion),
            Tlv.uShort(0x0018, identity.minorVersion),
            Tlv.uShort(0x0019, identity.lesserVersion),
            Tlv.uShort(0x001A, identity.buildNumber),
            Tlv.uInt(0x0014, identity.distributionNumber),
            Tlv.utf8(0x000F, identity.language),
            Tlv.utf8(0x000E, identity.country),
        )
        val encodedTlvs = Tlv.encodeAll(tlvs)
        return ByteWriter(4 + encodedTlvs.size)
            .writeBytes(FlapFrame.PROTOCOL_VERSION_1_PAYLOAD)
            .writeBytes(encodedTlvs)
            .toByteArray()
    }

    fun parseChannel4Response(frame: FlapFrame, defaultPort: Int = 5190): ParseResult<BucpLoginResult> {
        if (frame.channel != FlapChannel.CLOSE_CONNECTION) {
            return ParseResult.Error("Expected FLAP channel 0x04 for roasted auth response, got ${frame.channel}")
        }
        val tlvsRes = Tlv.parseAll(frame.payload)
        if (tlvsRes is ParseResult.Error) return tlvsRes
        val tlvs = (tlvsRes as ParseResult.Ok).value

        val errorCode = tlvs.firstUShort(0x0008)
        if (errorCode != null && errorCode != 0) {
            return ParseResult.Ok(BucpLoginResult.AuthError(errorCode, tlvs.firstUtf8(0x0004)))
        }
        val bosAddr = tlvs.firstUtf8(0x0005)
            ?: return ParseResult.Error("Roasted auth response missing BOS address TLV 0x0005")
        val cookie = tlvs.firstValue(0x0006)
            ?: return ParseResult.Error("Roasted auth response missing cookie TLV 0x0006")
        val screenName = tlvs.firstUtf8(0x0001).orEmpty()
        val (host, port) = BucpProtocol.parseHostPort(bosAddr, defaultPort)
        return ParseResult.Ok(BucpLoginResult.RedirectToBos(screenName, host, port, cookie))
    }
}
