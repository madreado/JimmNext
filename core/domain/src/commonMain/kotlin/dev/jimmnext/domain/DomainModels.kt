package dev.jimmnext.domain

import kotlin.jvm.JvmInline

@JvmInline
value class AccountId(val value: String)

enum class OutboxState {
    PENDING_LOCAL,
    SENDING,
    SERVER_ACK,
    DELIVERED,
    FAILED,
}

data class MessagePayload(
    val accountId: AccountId,
    val peerUin: String,
    val text: String,
    val icbmCookieHex: String,
)

/**
 * Точка расширения пайплайна обработки сообщений (AGENTS.md §4.3).
 * В MVP используется PassThroughMessageTransformPipeline; на Этапе 4 поверх неё
 * подключается клиентское E2E / OTR-шифрование без переписывания ICBM-ядра.
 */
interface MessageTransformPipeline {
    suspend fun transformOutgoing(payload: MessagePayload): MessagePayload
    suspend fun transformIncoming(payload: MessagePayload): MessagePayload
}

object PassThroughMessageTransformPipeline : MessageTransformPipeline {
    override suspend fun transformOutgoing(payload: MessagePayload): MessagePayload = payload
    override suspend fun transformIncoming(payload: MessagePayload): MessagePayload = payload
}
