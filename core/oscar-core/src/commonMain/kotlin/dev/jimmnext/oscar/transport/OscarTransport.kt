package dev.jimmnext.oscar.transport

import dev.jimmnext.oscar.protocol.FlapChannel
import dev.jimmnext.oscar.protocol.FlapFrame
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.Tlv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

enum class AuthMode {
    BUCP_MD5,
    FLAP_ROASTED,
}

enum class TlsRedirectPolicy {
    /** Наследовать флаг useTls из профиля подключения (по умолчанию для icq.jimm.online:5193). */
    INHERIT_FROM_PROFILE,
    /** Включать TLS только если порт BOS == 5193 или 443. */
    PORT_HEURISTIC,
    /** Принудительно требовать TLS и для Authorizer, и для BOS. */
    FORCE_TLS,
}

data class ServerProfile(
    val name: String = "jimm.online (TLS)",
    val host: String = "icq.jimm.online",
    val port: Int = 5193,
    val useTls: Boolean = true,
    val authMode: AuthMode = AuthMode.BUCP_MD5,
    val tlsRedirectPolicy: TlsRedirectPolicy = TlsRedirectPolicy.INHERIT_FROM_PROFILE,
    val keepAliveSec: Long = 50L,
    val connectTimeoutMs: Long = 10_000L,
    val readTimeoutMs: Long = 120_000L,
) {
    companion object {
        val JIMM_ONLINE_TLS = ServerProfile()

        val JIMM_ONLINE_PLAIN = ServerProfile(
            name = "jimm.online (Plain TCP)",
            host = "icq.jimm.online",
            port = 5190,
            useTls = false,
        )

        val LOCAL_DOCKER = ServerProfile(
            name = "Local Open OSCAR Server",
            host = "127.0.0.1",
            port = 5190,
            useTls = false,
        )
    }
}

data class TlsConfig(
    val enabled: Boolean,
    val serverName: String? = null,
)

/**
 * Платформенно-независимый сокетный транспорт (ADR-002).
 * Реализуется в core:platform через JVM Socket/SSLSocket и iOS Network.framework.
 */
interface OscarTransport {
    val isOpen: Boolean
    val remoteHost: String
    val remotePort: Int
    val isTls: Boolean

    suspend fun readFully(buffer: ByteArray, offset: Int = 0, length: Int = buffer.size - offset)
    suspend fun writeAll(bytes: ByteArray)
    suspend fun close()
}

interface OscarTransportFactory {
    suspend fun connect(
        host: String,
        port: Int,
        tls: TlsConfig,
        connectTimeoutMs: Long = 10_000L,
        readTimeoutMs: Long = 120_000L,
    ): OscarTransport
}

enum class PacketDirection { INBOUND, OUTBOUND }

data class RedactedPacketEvent(
    val direction: PacketDirection,
    val channel: Byte,
    val sequence: Int,
    val totalBytes: Int,
    val summary: String,
)

/**
 * Безопасный перехватчик трафика для «Лаборатории протокола» и логов (AGENTS.md §4.3).
 * Автоматически маскирует TLV паролей (0x0002, 0x0025) и auth cookies (0x0006).
 */
interface PacketTap {
    fun onFrame(direction: PacketDirection, frame: FlapFrame)
}

object NoOpPacketTap : PacketTap {
    override fun onFrame(direction: PacketDirection, frame: FlapFrame) = Unit
}

class RedactedPacketTap(
    private val maxEntries: Int = 200,
    private val listener: ((RedactedPacketEvent) -> Unit)? = null,
) : PacketTap {
    private val ring = ArrayDeque<RedactedPacketEvent>(maxEntries)

    val events: List<RedactedPacketEvent>
        get() = ring.toList()

    override fun onFrame(direction: PacketDirection, frame: FlapFrame) {
        val summary = summarizeRedacted(frame)
        val event = RedactedPacketEvent(
            direction = direction,
            channel = frame.channel,
            sequence = frame.sequence,
            totalBytes = FlapFrame.HEADER_SIZE + frame.payload.size,
            summary = summary,
        )
        if (ring.size >= maxEntries) ring.removeFirst()
        ring.addLast(event)
        listener?.invoke(event)
    }

    companion object {
        fun summarizeRedacted(frame: FlapFrame): String {
            return when (frame.channel) {
                FlapChannel.SNAC_DATA -> {
                    when (val parsed = SnacPacket.parse(frame.payload)) {
                        is ParseResult.Ok -> {
                            val snac = parsed.value
                            val f = snac.family.toString(16).uppercase().padStart(4, '0')
                            val s = snac.subtype.toString(16).uppercase().padStart(4, '0')
                            val fl = snac.flags.toString(16).uppercase().padStart(4, '0')
                            val isAuthSnac = snac.family == 0x0017 && (snac.subtype == 0x0002 || snac.subtype == 0x0003)
                            val bodyNote = if (isAuthSnac) {
                                "[AUTH_TLVS_REDACTED:${snac.data.size}B]"
                            } else {
                                "data=${snac.data.size}B"
                            }
                            "SNAC 0x$f/0x$s flags=0x$fl reqId=${snac.requestId} optTlvs=${snac.optionalTlvs.size} $bodyNote"
                        }
                        is ParseResult.Error -> "SNAC_PARSE_ERROR(${parsed.reason})"
                    }
                }
                FlapChannel.NEW_CONNECTION -> {
                    if (frame.payload.size > 4) {
                        // Канал 1 при FLAP Roasted / BOS Cookie содержит TLV 0x0002 или 0x0006
                        val parsedTlvs = Tlv.parseAll(frame.payload, offset = 4)
                        when (parsedTlvs) {
                            is ParseResult.Ok -> "FLAP_HELLO_WITH_TLVS(${parsedTlvs.value.joinToString { it.toString() }})"
                            is ParseResult.Error -> "FLAP_HELLO_AUTH([REDACTED:${frame.payload.size}B])"
                        }
                    } else {
                        "FLAP_HELLO(v1, ${frame.payload.size}B)"
                    }
                }
                FlapChannel.KEEP_ALIVE -> "KEEP_ALIVE"
                FlapChannel.CLOSE_CONNECTION -> "CLOSE_CONNECTION(${frame.payload.size}B)"
                FlapChannel.FLAP_ERROR -> "FLAP_ERROR(${frame.payload.size}B)"
                else -> "CHANNEL_0x${(frame.channel.toInt() and 0xFF).toString(16)}(${frame.payload.size}B)"
            }
        }
    }
}

/**
 * Чтение одного полного FLAP-кадра из OscarTransport.
 */
suspend fun OscarTransport.readFlapFrame(tap: PacketTap = NoOpPacketTap): ParseResult<FlapFrame> {
    val headerBytes = ByteArray(FlapFrame.HEADER_SIZE)
    readFully(headerBytes, 0, FlapFrame.HEADER_SIZE)
    val headerResult = FlapFrame.decodeHeader(headerBytes)
    if (headerResult is ParseResult.Error) return headerResult
    val header = (headerResult as ParseResult.Ok).value
    val payload = if (header.payloadLength > 0) {
        ByteArray(header.payloadLength).also { readFully(it, 0, header.payloadLength) }
    } else {
        ByteArray(0)
    }
    val frame = FlapFrame(header.channel, header.sequence, payload)
    tap.onFrame(PacketDirection.INBOUND, frame)
    return ParseResult.Ok(frame)
}

/**
 * Потокобезопасный последовательный писатель FLAP (AGENTS.md §4.2):
 * гарантирует отсутствие перемешивания байтов в сокете и монотонный uint16 sequence.
 */
class FlapWriter(
    private val transport: OscarTransport,
    scope: CoroutineScope,
    initialSequence: Int = 1,
    private val tap: PacketTap = NoOpPacketTap,
    private val onWriteError: (Throwable) -> Unit = {},
) {
    private data class OutboundItem(val channel: Byte, val payload: ByteArray)

    private val queue = Channel<OutboundItem>(capacity = Channel.UNLIMITED)
    private var nextSequence: Int = initialSequence and 0xFFFF

    val writerJob: Job = scope.launch {
        try {
            for (item in queue) {
                val seq = nextSequence
                nextSequence = (nextSequence + 1) and 0xFFFF
                val frame = FlapFrame(item.channel, seq, item.payload)
                tap.onFrame(PacketDirection.OUTBOUND, frame)
                transport.writeAll(frame.encode())
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            onWriteError(t)
        }
    }

    suspend fun send(channel: Byte, payload: ByteArray) {
        require(payload.size <= FlapFrame.MAX_PAYLOAD_SIZE) {
            "FLAP payload size ${payload.size} exceeds max ${FlapFrame.MAX_PAYLOAD_SIZE}"
        }
        queue.send(OutboundItem(channel, payload))
    }

    suspend fun sendSnac(packet: SnacPacket) {
        send(FlapChannel.SNAC_DATA, packet.encode())
    }

    suspend fun sendKeepAlive() {
        send(FlapChannel.KEEP_ALIVE, ByteArray(0))
    }

    fun close() {
        queue.close()
    }
}
