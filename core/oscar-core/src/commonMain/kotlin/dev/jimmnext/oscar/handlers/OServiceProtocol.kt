package dev.jimmnext.oscar.handlers

import dev.jimmnext.oscar.auth.BucpProtocol
import dev.jimmnext.oscar.auth.OServiceSubtype
import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.protocol.ByteReader
import dev.jimmnext.oscar.protocol.ByteWriter
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.Tlv
import dev.jimmnext.oscar.protocol.firstUShort
import dev.jimmnext.oscar.protocol.firstUtf8
import dev.jimmnext.oscar.protocol.firstValue

data class FamilyVersion(
    val family: Int,
    val version: Int,
    val toolId: Int = 0x0110,
    val toolVersion: Int = 0x0629,
)

data class ServiceErrorEvent(
    val family: Int,
    val requestId: Long,
    val errorCode: Int,
    val subCode: Int?,
)

data class RateClassParams(
    val classId: Int,
    val windowSize: Long,
    val clearLevel: Long,
    val alertLevel: Long,
    val limitLevel: Long,
    val disconnectLevel: Long,
    val currentLevel: Long,
    val maxLevel: Long,
    val lastTimeMs: Long = 0L,
    val currentState: Int = 0,
)

data class SnacPair(val family: Int, val subtype: Int)

data class RateParamsInfo(
    val classes: List<RateClassParams>,
    val snacToClass: Map<SnacPair, Int>,
)

data class RateChangeEvent(
    val code: Int,
    val params: RateClassParams,
)

data class ServiceRedirect(
    val family: Int,
    val host: String,
    val port: Int,
    val cookie: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ServiceRedirect) return false
        return family == other.family && host == other.host && port == other.port && cookie.contentEquals(other.cookie)
    }

    override fun hashCode(): Int {
        var r = family
        r = 31 * r + host.hashCode()
        r = 31 * r + port
        r = 31 * r + cookie.contentHashCode()
        return r
    }

    override fun toString(): String =
        "ServiceRedirect(family=0x${family.toString(16)}, host=$host:$port, cookie=[REDACTED:${cookie.size}B])"
}

/**
 * Кодеки базового служебного семейства OService (SNAC 0x0001).
 */
object OServiceProtocol {
    const val SUBTYPE_SET_STATUS: Int = 0x001E

    /** Версии семейств, которые умеет клиент (фильтруются по списку сервера из 0x0001/0x0003). */
    val SUPPORTED_CLIENT_VERSIONS: Map<Int, Int> = mapOf(
        SnacFamily.OSERVICE to 4,
        SnacFamily.LOCATE to 1,
        SnacFamily.BUDDY to 1,
        SnacFamily.ICBM to 1,
        SnacFamily.PRIVACY to 1,
        SnacFamily.BART to 1,
        SnacFamily.SSI to 4,
        SnacFamily.ICQ_META to 1,
    )

    fun parseServiceError(packet: SnacPacket): ParseResult<ServiceErrorEvent> {
        if (packet.subtype != OServiceSubtype.ERROR) {
            return ParseResult.Error("Expected subtype 0x0001 (Error), got $packet")
        }
        if (packet.data.size < 2) {
            return ParseResult.Error("ServiceError packet too short: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        val code = reader.readUShortBE()
        val subCode = if (reader.remaining >= 4) {
            when (val tlvs = Tlv.parseAll(packet.data, offset = reader.position)) {
                is ParseResult.Ok -> tlvs.value.firstUShort(0x0008)
                is ParseResult.Error -> null
            }
        } else {
            null
        }
        return ParseResult.Ok(ServiceErrorEvent(packet.family, packet.requestId, code, subCode))
    }

    /**
     * SNAC 0x0001/0x0017: запрашиваем версии только для пересечения клиентских и серверных семейств.
     */
    fun buildClientVersions(serverFamilies: List<Int>, requestId: Long): SnacPacket {
        val negotiated = serverFamilies.distinct().mapNotNull { fam ->
            SUPPORTED_CLIENT_VERSIONS[fam]?.let { ver -> fam to ver }
        }
        val writer = ByteWriter(negotiated.size * 4)
        for ((family, version) in negotiated) {
            writer.writeUShortBE(family)
            writer.writeUShortBE(version)
        }
        return SnacPacket(
            family = SnacFamily.OSERVICE,
            subtype = OServiceSubtype.CLIENT_VERSIONS,
            requestId = requestId,
            data = writer.toByteArray(),
        )
    }

    fun parseHostVersions(packet: SnacPacket): ParseResult<Map<Int, Int>> {
        if (packet.family != SnacFamily.OSERVICE || packet.subtype != OServiceSubtype.HOST_VERSIONS) {
            return ParseResult.Error("Expected SNAC 0x0001/0x0018, got $packet")
        }
        if (packet.data.size % 4 != 0) {
            return ParseResult.Error("Invalid HostVersions length: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        val map = linkedMapOf<Int, Int>()
        while (reader.hasRemaining(4)) {
            val fam = reader.readUShortBE()
            val ver = reader.readUShortBE()
            map[fam] = ver
        }
        return ParseResult.Ok(map)
    }

    fun buildRateParamsQuery(requestId: Long): SnacPacket =
        SnacPacket(SnacFamily.OSERVICE, OServiceSubtype.RATE_PARAMS_QUERY, requestId = requestId)

    /**
     * Парсинг SNAC 0x0001/0x0007 (Rate Params Reply).
     * Поддерживает оба формата записи класса: 33 байта (legacy) и 35 байт (v3+ с lastTime + currentState).
     */
    fun parseRateParamsReply(packet: SnacPacket): ParseResult<RateParamsInfo> {
        if (packet.family != SnacFamily.OSERVICE || packet.subtype != OServiceSubtype.RATE_PARAMS_REPLY) {
            return ParseResult.Error("Expected SNAC 0x0001/0x0007, got $packet")
        }
        if (packet.data.size < 2) {
            return ParseResult.Error("RateParamsReply too short: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        val numClasses = reader.readUShortBE()
        if (numClasses > 64) {
            return ParseResult.Error("Unreasonable rate class count: $numClasses")
        }
        // Определяем, содержит ли сервер 35-байтные записи (v3+: +4B lastTime +1B currentState) или 30-байтные (v1-2)
        val bytesAfterCount = reader.remaining
        val hasExtendedFields = detectExtendedRateFormat(packet.data, numClasses)
        val recordSize = if (hasExtendedFields) 35 else 30
        if (bytesAfterCount < numClasses * recordSize) {
            return ParseResult.Error(
                "RateParamsReply truncated: need ${numClasses * recordSize}B for $numClasses classes, got $bytesAfterCount",
            )
        }

        val classes = ArrayList<RateClassParams>(numClasses)
        repeat(numClasses) {
            classes += readRateClassRecord(reader, hasExtendedFields)
        }

        val snacToClass = linkedMapOf<SnacPair, Int>()
        while (reader.hasRemaining(4)) {
            val classId = reader.readUShortBE()
            val pairCount = reader.readUShortBE()
            if (pairCount * 4 > reader.remaining) {
                return ParseResult.Error(
                    "Rate group classId=$classId declares $pairCount pairs, but only ${reader.remaining}B remain",
                    reader.position,
                )
            }
            repeat(pairCount) {
                val fam = reader.readUShortBE()
                val sub = reader.readUShortBE()
                snacToClass[SnacPair(fam, sub)] = classId
            }
        }
        return ParseResult.Ok(RateParamsInfo(classes, snacToClass))
    }

    fun parseRateParamChange(packet: SnacPacket): ParseResult<RateChangeEvent> {
        if (packet.family != SnacFamily.OSERVICE || packet.subtype != OServiceSubtype.RATE_PARAM_CHANGE) {
            return ParseResult.Error("Expected SNAC 0x0001/0x000A, got $packet")
        }
        if (packet.data.size < 32) {
            return ParseResult.Error("RateParamChange too short: ${packet.data.size}")
        }
        val reader = ByteReader(packet.data)
        val code = reader.readUShortBE()
        val extended = reader.remaining >= 35
        val params = readRateClassRecord(reader, extended)
        return ParseResult.Ok(RateChangeEvent(code, params))
    }

    fun buildRateAck(classIds: List<Int>, requestId: Long): SnacPacket {
        val writer = ByteWriter(classIds.size * 2)
        for (id in classIds) {
            writer.writeUShortBE(id)
        }
        return SnacPacket(
            family = SnacFamily.OSERVICE,
            subtype = OServiceSubtype.RATE_ADD_PARAM_CHANGES,
            requestId = requestId,
            data = writer.toByteArray(),
        )
    }

    fun buildClientOnline(families: List<FamilyVersion>, requestId: Long): SnacPacket {
        val writer = ByteWriter(families.size * 8)
        for (fv in families) {
            writer.writeUShortBE(fv.family)
            writer.writeUShortBE(fv.version)
            writer.writeUShortBE(fv.toolId)
            writer.writeUShortBE(fv.toolVersion)
        }
        return SnacPacket(
            family = SnacFamily.OSERVICE,
            subtype = OServiceSubtype.CLIENT_ONLINE,
            requestId = requestId,
            data = writer.toByteArray(),
        )
    }

    /**
     * SNAC 0x0001/0x001E: установка собственного базового статуса (Online / Away / Invisible и т.д.).
     */
    fun buildSetStatus(statusFlags: Long, requestId: Long): SnacPacket {
        val tlvs = listOf(Tlv.uInt(0x0006, statusFlags))
        return SnacPacket(
            family = SnacFamily.OSERVICE,
            subtype = SUBTYPE_SET_STATUS,
            requestId = requestId,
            data = Tlv.encodeAll(tlvs),
        )
    }

    /**
     * SNAC 0x0001/0x0004: запрос вторичного сервисного соединения (например, BART 0x0010).
     */
    fun buildServiceRequest(serviceFamily: Int, requestId: Long): SnacPacket {
        val writer = ByteWriter(2).writeUShortBE(serviceFamily)
        return SnacPacket(
            family = SnacFamily.OSERVICE,
            subtype = OServiceSubtype.SERVICE_REQUEST,
            requestId = requestId,
            data = writer.toByteArray(),
        )
    }

    fun parseServiceResponse(packet: SnacPacket, defaultPort: Int = 5190): ParseResult<ServiceRedirect> {
        if (packet.family != SnacFamily.OSERVICE || packet.subtype != OServiceSubtype.SERVICE_RESPONSE) {
            return ParseResult.Error("Expected SNAC 0x0001/0x0005, got $packet")
        }
        val tlvsResult = Tlv.parseAll(packet.data)
        if (tlvsResult is ParseResult.Error) return tlvsResult
        val tlvs = (tlvsResult as ParseResult.Ok).value
        val family = tlvs.firstUShort(0x000D)
            ?: return ParseResult.Error("ServiceResponse missing family TLV 0x000D")
        val addr = tlvs.firstUtf8(0x0005)
            ?: return ParseResult.Error("ServiceResponse missing host:port TLV 0x0005")
        val cookie = tlvs.firstValue(0x0006)
            ?: return ParseResult.Error("ServiceResponse missing cookie TLV 0x0006")
        val (host, port) = BucpProtocol.parseHostPort(addr, defaultPort)
        return ParseResult.Ok(ServiceRedirect(family, host, port, cookie))
    }

    private fun readRateClassRecord(reader: ByteReader, extended: Boolean): RateClassParams {
        val classId = reader.readUShortBE()
        val windowSize = reader.readUIntBE()
        val clearLevel = reader.readUIntBE()
        val alertLevel = reader.readUIntBE()
        val limitLevel = reader.readUIntBE()
        val disconnectLevel = reader.readUIntBE()
        val currentLevel = reader.readUIntBE()
        val maxLevel = reader.readUIntBE()
        val lastTime = if (extended) reader.readUIntBE() else 0L
        val currentState = if (extended) reader.readUByte() else 0
        return RateClassParams(
            classId = classId,
            windowSize = windowSize,
            clearLevel = clearLevel,
            alertLevel = alertLevel,
            limitLevel = limitLevel,
            disconnectLevel = disconnectLevel,
            currentLevel = currentLevel,
            maxLevel = maxLevel,
            lastTimeMs = lastTime,
            currentState = currentState,
        )
    }

    /**
     * Проверяет, сходится ли хвост Rate Groups при 35-байтном формате (OSCAR v3+, включая Open OSCAR Server).
     */
    private fun detectExtendedRateFormat(data: ByteArray, numClasses: Int): Boolean {
        if (matchesGroupTail(data, 2 + numClasses * 35)) return true
        if (matchesGroupTail(data, 2 + numClasses * 30)) return false
        return data.size >= 2 + numClasses * 35
    }

    private fun matchesGroupTail(data: ByteArray, startOffset: Int): Boolean {
        if (startOffset > data.size) return false
        val r = ByteReader(data, startOffset, data.size)
        while (r.remaining > 0) {
            if (r.remaining < 4) return false
            r.readUShortBE() // classId
            val count = r.readUShortBE()
            if (count * 4 > r.remaining) return false
            r.skip(count * 4)
        }
        return true
    }
}
