package dev.jimmnext.platform

import dev.jimmnext.oscar.transport.OscarTransport
import dev.jimmnext.oscar.transport.OscarTransportFactory
import dev.jimmnext.oscar.transport.TlsConfig

/**
 * Каркас iOS-транспорта (ADR-002).
 * Полная реализация на базе нативного Apple Network.framework (NWConnection + TLS)
 * выполняется на Этапе 6 (портирование на iOS), минуя неподдерживаемый на Native ktor-network-tls.
 */
actual fun createPlatformOscarTransportFactory(): OscarTransportFactory = IosOscarTransportFactory()

private class IosOscarTransportFactory : OscarTransportFactory {
    override suspend fun connect(
        host: String,
        port: Int,
        tls: TlsConfig,
        connectTimeoutMs: Long,
        readTimeoutMs: Long,
    ): OscarTransport {
        TODO("Implement via Apple Network.framework (NWConnection) in Stage 6 (ADR-002)")
    }
}
