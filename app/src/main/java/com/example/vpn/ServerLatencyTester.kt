package com.example.vpn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Performs genuine TCP handshake RTT measurements against a server's host:port.
 * Returns null when unreachable or timed out — never fabricates latency numbers.
 */
object ServerLatencyTester {
    private const val TIMEOUT_MS = 3500

    suspend fun measureTcpLatencyMs(host: String, port: Int): Long? = withContext(Dispatchers.IO) {
        if (host.isBlank() || port !in 1..65535) return@withContext null
        runCatching {
            val socket = Socket()
            socket.use {
                val startNs = System.nanoTime()
                it.connect(InetSocketAddress(host, port), TIMEOUT_MS)
                val endNs = System.nanoTime()
                ((endNs - startNs) / 1_000_000L).coerceAtLeast(1L)
            }
        }.getOrNull()
    }
}
