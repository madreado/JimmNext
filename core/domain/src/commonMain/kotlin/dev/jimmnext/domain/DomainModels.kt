package dev.jimmnext.domain

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.jvm.JvmInline

/**
 * Протокольно-нейтральные идентификаторы и контракты (ADR-005).
 * Позволяют бесшовно подключать OSCAR, XMPP, Matrix (+ мосты), LAN/BLE Mesh и опциональный Telegram (TDLib)
 * без переписывания core:data и ui:shared-ui.
 */
@JvmInline
value class ProtocolId(val value: String) {
    companion object {
        val OSCAR = ProtocolId("oscar")
        val XMPP = ProtocolId("xmpp")
        val MATRIX = ProtocolId("matrix")
        val MESH = ProtocolId("mesh")
        val TELEGRAM = ProtocolId("telegram")
    }
}

@JvmInline
value class AccountId(val value: String)

@JvmInline
value class PersonId(val value: String)

@JvmInline
value class ClientMessageId(val value: String)

data class PeerId(
    val protocolId: ProtocolId,
    val rawAddress: String,
)

enum class OutboxState {
    PENDING_LOCAL,
    SCHEDULED,
    SENDING,
    SERVER_ACK,
    DELIVERED,
    FAILED,
}

enum class FailoverPolicy {
    /** Отправлять строго в выбранный канал (по умолчанию). */
    STRICT_CHANNEL,
    /** При сбое/таймауте предложить переключение в 1 тап. */
    ASK_ON_FAILURE,
    /** Автоматическая перемаршрутизация на следующий живой маршрут контакта. */
    AUTO_FAILOVER,
}

/**
 * Битовая маска тегов «Суверенной локальной памяти» (PRODUCT_VISION §3, Столп 3).
 */
object MessageTag {
    const val NONE: Int = 0
    const val AGREEMENT: Int = 1 shl 0 // Договорённость
    const val CREDENTIALS: Int = 1 shl 1 // Реквизиты / Адрес
    const val CONTACT: Int = 1 shl 2 // Контакт
    const val FILE: Int = 1 shl 3 // Важный файл
    const val BOOKMARK: Int = 1 shl 4 // Закладка
}

/**
 * Capability-Driven UI контракт (ADR-005 §2.2).
 * Эффективные возможности чата = transportCapabilities.mergeWith(jopOverlayCapabilities).
 */
data class ProtocolCapabilities(
    val supportsEdit: Boolean = false,
    val supportsDelete: Boolean = false,
    val supportsReplies: Boolean = false,
    val supportsReactions: Boolean = false,
    val supportsCloudHistory: Boolean = false,
    val supportsOfflineMedia: Boolean = false,
    val supportsXStatus: Boolean = false,
    val supportsClientFingerprint: Boolean = false,
    val supportsServerPrivacyLists: Boolean = false,
    val supportsNativeE2E: Boolean = false,
    val supportsPacketLab: Boolean = false,
    val maxPlaintextBytes: Int = 4096,
) {
    fun mergeWith(overlay: ProtocolCapabilities): ProtocolCapabilities = ProtocolCapabilities(
        supportsEdit = supportsEdit || overlay.supportsEdit,
        supportsDelete = supportsDelete || overlay.supportsDelete,
        supportsReplies = supportsReplies || overlay.supportsReplies,
        supportsReactions = supportsReactions || overlay.supportsReactions,
        supportsCloudHistory = supportsCloudHistory || overlay.supportsCloudHistory,
        supportsOfflineMedia = supportsOfflineMedia || overlay.supportsOfflineMedia,
        supportsXStatus = supportsXStatus || overlay.supportsXStatus,
        supportsClientFingerprint = supportsClientFingerprint || overlay.supportsClientFingerprint,
        supportsServerPrivacyLists = supportsServerPrivacyLists || overlay.supportsServerPrivacyLists,
        supportsNativeE2E = supportsNativeE2E || overlay.supportsNativeE2E,
        supportsPacketLab = supportsPacketLab || overlay.supportsPacketLab,
        maxPlaintextBytes = minOf(maxPlaintextBytes, overlay.maxPlaintextBytes),
    )

    companion object {
        val OSCAR_BASE = ProtocolCapabilities(
            supportsXStatus = true,
            supportsClientFingerprint = true,
            supportsServerPrivacyLists = true,
            supportsPacketLab = true,
            maxPlaintextBytes = 4000,
        )

        val JOP_V1_OVERLAY = ProtocolCapabilities(
            supportsEdit = true,
            supportsDelete = true,
            supportsReplies = true,
            supportsReactions = true,
            supportsOfflineMedia = true,
            supportsNativeE2E = true,
        )
    }
}

data class DomainMessageEnvelope(
    val accountId: AccountId,
    val peerId: PeerId,
    val clientMessageId: ClientMessageId,
    val body: String,
    val jopSupportedByPeer: Boolean = false,
    val replyToId: ClientMessageId? = null,
    val deliverAfterMs: Long? = null,
)

/**
 * Точка расширения пайплайна обработки сообщений (AGENTS.md §4.3, ADR-005 §2.4).
 * В v1.0 используется PassThroughMessageTransformPipeline; в v1.5 поверх неё подключается JOP/1 (E2E + BYOS + Edit/Reply).
 */
interface MessageTransformPipeline {
    suspend fun transformOutgoing(envelope: DomainMessageEnvelope): DomainMessageEnvelope
    suspend fun transformIncoming(envelope: DomainMessageEnvelope): DomainMessageEnvelope
}

object PassThroughMessageTransformPipeline : MessageTransformPipeline {
    override suspend fun transformOutgoing(envelope: DomainMessageEnvelope): DomainMessageEnvelope = envelope
    override suspend fun transformIncoming(envelope: DomainMessageEnvelope): DomainMessageEnvelope = envelope
}

enum class RouteHealth {
    ONLINE,
    DEGRADED,
    CONNECTING,
    OFFLINE,
}

sealed class AdapterConnectionState {
    data object Disconnected : AdapterConnectionState()
    data object Connecting : AdapterConnectionState()
    data class Online(val selfAddress: String, val capabilities: ProtocolCapabilities) : AdapterConnectionState()
    data class Error(val reason: String, val recoverable: Boolean = true) : AdapterConnectionState()
}

data class OutboundMessage(
    val accountId: AccountId,
    val peerId: PeerId,
    val clientMessageId: ClientMessageId,
    val text: String,
    val replyToId: ClientMessageId? = null,
    val storeIfOffline: Boolean = true,
)

data class RosterGroup(
    val id: String,
    val name: String,
)

data class RosterContact(
    val peerId: PeerId,
    val displayName: String,
    val groupId: String? = null,
    val awaitingAuth: Boolean = false,
)

sealed class TransportEvent {
    data class RosterSynced(
        val accountId: AccountId,
        val groups: List<RosterGroup>,
        val contacts: List<RosterContact>,
    ) : TransportEvent()

    data class MessageArrived(
        val accountId: AccountId,
        val sender: PeerId,
        val clientMessageId: ClientMessageId,
        val text: String,
        val isOffline: Boolean,
        val timestampSec: Long? = null,
    ) : TransportEvent()

    data class MessageAcked(
        val accountId: AccountId,
        val peer: PeerId,
        val clientMessageId: ClientMessageId,
        val deliveredToClient: Boolean,
    ) : TransportEvent()

    data class PresenceUpdated(
        val accountId: AccountId,
        val peer: PeerId,
        val statusCode: String,
        val xStatusTitle: String? = null,
        val clientLabel: String? = null,
        val capabilitiesSummary: String? = null,
    ) : TransportEvent()

    data class TypingUpdated(
        val accountId: AccountId,
        val peer: PeerId,
        val isTyping: Boolean,
    ) : TransportEvent()

    data class DiagnosticNotice(
        val accountId: AccountId,
        val message: String,
    ) : TransportEvent()
}

/**
 * Единый адаптер любого мессенджер-протокола (OSCAR, XMPP, Matrix, Mesh, Telegram).
 * UI и репозитории общаются исключительно с этим интерфейсом, не зная деталей конкретного транспорта.
 */
interface ProtocolAdapter {
    val protocolId: ProtocolId
    val accountId: AccountId
    val connectionState: StateFlow<AdapterConnectionState>
    val events: SharedFlow<TransportEvent>

    suspend fun connect()
    suspend fun disconnect()
    suspend fun send(message: OutboundMessage): Result<ClientMessageId>
    suspend fun sendTyping(peer: PeerId, isTyping: Boolean)
    suspend fun setStatus(statusCode: String) {}
}
