package dev.jimmnext.oscar.auth

import dev.jimmnext.oscar.crypto.OscarCrypto
import dev.jimmnext.oscar.protocol.ByteReader
import dev.jimmnext.oscar.protocol.ByteWriter
import dev.jimmnext.oscar.protocol.FlapFrame
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.Tlv
import dev.jimmnext.oscar.protocol.firstUShort
import dev.jimmnext.oscar.protocol.firstUtf8
import dev.jimmnext.oscar.protocol.firstValue

object SnacFamily {
    const val OSERVICE: Int = 0x0001
    const val LOCATE: Int = 0x0002
    const val BUDDY: Int = 0x0003
    const val ICBM: Int = 0x0004
    const val PRIVACY: Int = 0x0009
    const val BART: Int = 0x0010
    const val SSI: Int = 0x0013
    const val ICQ_META: Int = 0x0015
    const val BUCP: Int = 0x0017
}

object OServiceSubtype {
    const val ERROR: Int = 0x0001
    const val CLIENT_ONLINE: Int = 0x0002
    const val HOST_ONLINE: Int = 0x0003
    const val SERVICE_REQUEST: Int = 0x0004
    const val SERVICE_RESPONSE: Int = 0x0005
    const val RATE_PARAMS_QUERY: Int = 0x0006
    const val RATE_PARAMS_REPLY: Int = 0x0007
    const val RATE_ADD_PARAM_CHANGES: Int = 0x0008
    const val RATE_PARAM_CHANGE: Int = 0x000A
    const val CLIENT_VERSIONS: Int = 0x0017
    const val HOST_VERSIONS: Int = 0x0018
}

object BucpSubtype {
    const val LOGIN_REQUEST: Int = 0x0002
    const val LOGIN_RESPONSE: Int = 0x0003
    const val CHALLENGE_REQUEST: Int = 0x0006
    const val CHALLENGE_RESPONSE: Int = 0x0007
}

data class ClientIdentity(
    val name: String = "JimmNext OSCAR Client",
    val clientId: Int = 0x010A,
    val majorVersion: Int = 0,
    val minorVersion: Int = 1,
    val lesserVersion: Int = 0,
    val buildNumber: Int = 1,
    val distributionNumber: Long = 0x0000_0055L,
    val language: String = "ru",
    val country: String = "ru",
)

sealed class BucpLoginResult {
    data class RedirectToBos(
        val screenName: String,
        val bosHost: String,
        val bosPort: Int,
        val authCookie: ByteArray,
    ) : BucpLoginResult() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is RedirectToBos) return false
            return screenName == other.screenName &&
                bosHost == other.bosHost &&
                bosPort == other.bosPort &&
                authCookie.contentEquals(other.authCookie)
        }

        override fun hashCode(): Int {
            var r = screenName.hashCode()
            r = 31 * r + bosHost.hashCode()
            r = 31 * r + bosPort
            r = 31 * r + authCookie.contentHashCode()
            return r
        }

        override fun toString(): String =
            "RedirectToBos(screenName=$screenName, bos=$bosHost:$bosPort, cookie=[REDACTED:${authCookie.size}B])"
    }

    data class AuthError(
        val errorCode: Int,
        val errorUrl: String?,
    ) : BucpLoginResult()
}

/**
 * Сборка и парсинг пакетов авторизации BUCP MD5 (SNAC 0x0017) и BOS Cookie Signon.
 */
object BucpProtocol {
    fun buildChallengeRequest(screenName: String, requestId: Long): SnacPacket {
        val tlvs = listOf(
            Tlv.utf8(0x0001, screenName),
            Tlv.empty(0x004B),
            Tlv.empty(0x005A),
        )
        return SnacPacket(
            family = SnacFamily.BUCP,
            subtype = BucpSubtype.CHALLENGE_REQUEST,
            requestId = requestId,
            data = Tlv.encodeAll(tlvs),
        )
    }

    fun parseChallengeResponse(packet: SnacPacket): ParseResult<ByteArray> {
        if (packet.family != SnacFamily.BUCP || packet.subtype != BucpSubtype.CHALLENGE_RESPONSE) {
            return ParseResult.Error("Expected SNAC 0x0017/0x0007, got $packet")
        }
        if (packet.data.size < 2) {
            return ParseResult.Error("BUCP challenge response too short: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        val keyLen = reader.readUShortBE()
        if (keyLen > reader.remaining) {
            return ParseResult.Error("BUCP challenge keyLen=$keyLen exceeds remaining=${reader.remaining}")
        }
        return ParseResult.Ok(reader.readBytes(keyLen))
    }

    fun buildLoginRequest(
        screenName: String,
        password: String,
        authKey: ByteArray,
        requestId: Long,
        strongMd5: Boolean = true,
        identity: ClientIdentity = ClientIdentity(),
    ): SnacPacket {
        val digest = if (strongMd5) {
            OscarCrypto.bucpStrongMd5Digest(authKey, password)
        } else {
            OscarCrypto.bucpWeakMd5Digest(authKey, password)
        }
        val tlvs = buildList {
            add(Tlv.utf8(0x0001, screenName))
            add(Tlv(0x0025, digest))
            if (strongMd5) add(Tlv.empty(0x004C))
            add(Tlv.utf8(0x0003, identity.name))
            add(Tlv.uShort(0x0016, identity.clientId))
            add(Tlv.uShort(0x0017, identity.majorVersion))
            add(Tlv.uShort(0x0018, identity.minorVersion))
            add(Tlv.uShort(0x0019, identity.lesserVersion))
            add(Tlv.uShort(0x001A, identity.buildNumber))
            add(Tlv.uInt(0x0014, identity.distributionNumber))
            add(Tlv.utf8(0x000F, identity.language))
            add(Tlv.utf8(0x000E, identity.country))
        }
        return SnacPacket(
            family = SnacFamily.BUCP,
            subtype = BucpSubtype.LOGIN_REQUEST,
            requestId = requestId,
            data = Tlv.encodeAll(tlvs),
        )
    }

    fun parseLoginResponse(packet: SnacPacket, defaultPort: Int = 5190): ParseResult<BucpLoginResult> {
        if (packet.family != SnacFamily.BUCP || packet.subtype != BucpSubtype.LOGIN_RESPONSE) {
            return ParseResult.Error("Expected SNAC 0x0017/0x0003, got $packet")
        }
        val tlvsResult = Tlv.parseAll(packet.data)
        if (tlvsResult is ParseResult.Error) return tlvsResult
        val tlvs = (tlvsResult as ParseResult.Ok).value

        val errorCode = tlvs.firstUShort(0x0008)
        if (errorCode != null && errorCode != 0) {
            return ParseResult.Ok(BucpLoginResult.AuthError(errorCode, tlvs.firstUtf8(0x0004)))
        }

        val bosAddr = tlvs.firstUtf8(0x0005)
            ?: return ParseResult.Error("BUCP login response missing BOS address TLV 0x0005")
        val cookie = tlvs.firstValue(0x0006)
            ?: return ParseResult.Error("BUCP login response missing auth cookie TLV 0x0006")
        val screenName = tlvs.firstUtf8(0x0001).orEmpty()

        val (host, port) = parseHostPort(bosAddr, defaultPort)
        return ParseResult.Ok(BucpLoginResult.RedirectToBos(screenName, host, port, cookie))
    }

    /**
     * Сборка payload для FLAP Channel 1 на BOS-соединении (Version 1 + TLV 0x0006 Cookie).
     */
    fun buildBosCookieSignonPayload(authCookie: ByteArray): ByteArray {
        val cookieTlv = Tlv.encodeAll(listOf(Tlv(0x0006, authCookie)))
        return ByteWriter(4 + cookieTlv.size)
            .writeBytes(FlapFrame.PROTOCOL_VERSION_1_PAYLOAD)
            .writeBytes(cookieTlv)
            .toByteArray()
    }

    /**
     * Парсинг SNAC 0x0001/0x0003 (Host Online) — список поддерживаемых сервером семейств.
     */
    fun parseHostOnlineFamilies(packet: SnacPacket): ParseResult<List<Int>> {
        if (packet.family != SnacFamily.OSERVICE || packet.subtype != OServiceSubtype.HOST_ONLINE) {
            return ParseResult.Error("Expected SNAC 0x0001/0x0003, got $packet")
        }
        if (packet.data.size % 2 != 0) {
            return ParseResult.Error("Odd byte length ${packet.data.size} in Host Online families")
        }
        val reader = ByteReader(packet.data)
        val families = buildList(packet.data.size / 2) {
            while (reader.hasRemaining(2)) {
                add(reader.readUShortBE())
            }
        }
        return ParseResult.Ok(families)
    }

    fun parseHostPort(raw: String, defaultPort: Int): Pair<String, Int> {
        val trimmed = raw.trim()
        val idx = trimmed.lastIndexOf(':')
        if (idx <= 0 || idx == trimmed.lastIndex) return trimmed to defaultPort
        val host = trimmed.substring(0, idx)
        val port = trimmed.substring(idx + 1).toIntOrNull() ?: defaultPort
        return host to port
    }
}
