package dev.jimmnext.platform

import dev.jimmnext.oscar.transport.OscarTransport
import dev.jimmnext.oscar.transport.OscarTransportFactory
import dev.jimmnext.oscar.transport.TlsConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual fun createPlatformOscarTransportFactory(): OscarTransportFactory = JvmOscarTransportFactory()

class JvmOscarTransportFactory : OscarTransportFactory {
    override suspend fun connect(
        host: String,
        port: Int,
        tls: TlsConfig,
        connectTimeoutMs: Long,
        readTimeoutMs: Long,
    ): OscarTransport = withContext(Dispatchers.IO) {
        val rawSocket = Socket()
        rawSocket.tcpNoDelay = true
        rawSocket.soTimeout = readTimeoutMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        rawSocket.connect(InetSocketAddress(host, port), connectTimeoutMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())

        val finalSocket: Socket = if (tls.enabled) {
            val sniHost = tls.serverName ?: host
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val sslSocket = sslFactory.createSocket(rawSocket, sniHost, port, true) as SSLSocket
            val params = sslSocket.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            params.serverNames = listOf(SNIHostName(sniHost))
            sslSocket.sslParameters = params
            sslSocket.startHandshake()
            sslSocket
        } else {
            rawSocket
        }

        JvmOscarTransport(finalSocket, host, port, tls.enabled)
    }
}

private class JvmOscarTransport(
    private val socket: Socket,
    override val remoteHost: String,
    override val remotePort: Int,
    override val isTls: Boolean,
) : OscarTransport {
    private val input = BufferedInputStream(socket.getInputStream())
    private val output = BufferedOutputStream(socket.getOutputStream())

    override val isOpen: Boolean
        get() = !socket.isClosed && socket.isConnected

    override suspend fun readFully(buffer: ByteArray, offset: Int, length: Int) {
        if (length == 0) return
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine<Unit> { cont ->
                cont.invokeOnCancellation {
                    runCatching { socket.close() }
                }
                try {
                    var readTotal = 0
                    while (readTotal < length) {
                        val n = input.read(buffer, offset + readTotal, length - readTotal)
                        if (n < 0) throw EOFException("Socket closed by peer after $readTotal/$length bytes")
                        readTotal += n
                    }
                    if (cont.isActive) cont.resume(Unit)
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resumeWithException(t)
                }
            }
        }
    }

    override suspend fun writeAll(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        withContext(Dispatchers.IO) {
            output.write(bytes)
            output.flush()
        }
    }

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            runCatching { socket.close() }
        }
    }
}
