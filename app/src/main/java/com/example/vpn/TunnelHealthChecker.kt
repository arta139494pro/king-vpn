package com.example.vpn

import com.example.model.TunnelHealthStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ProbeEndpointResult(
    val url: String,
    val httpCode: Int? = null,
    val latencyMs: Long? = null,
    val error: String? = null
)

data class TunnelHealthReport(
    val status: TunnelHealthStatus,
    val messageFa: String,
    val messageEn: String,
    val measuredLatencyMs: Long? = null,
    val httpCode: Int? = null
)

/**
 * Verifies real internet access INSIDE the active VPN tunnel using reliable connectivity endpoints.
 * HTTP 403 Forbidden from a test endpoint is NEVER treated alone as a VPN tunnel failure because
 * WAFs/CDNs commonly rate-limit or block shared/datacenter VPN exit IPs.
 */
class TunnelHealthChecker(
    private val probeRunner: (String) -> ProbeEndpointResult = DefaultHttpProbeRunner::execute
) {

    suspend fun verifyInTunnelConnectivity(
        engineRunning: Boolean,
        fatalTunErrors: Long
    ): TunnelHealthReport = withContext(Dispatchers.IO) {
        if (!engineRunning || fatalTunErrors > 0L) {
            return@withContext TunnelHealthReport(
                status = TunnelHealthStatus.UNREACHABLE_WARNING,
                messageFa = "موتور تونل متوقف شده یا خطای داخلی TUN رخ داده است (خطاهای TUN: $fatalTunErrors).",
                messageEn = "Tunnel engine stopped or reported fatal TUN errors ($fatalTunErrors)."
            )
        }

        val results = mutableListOf<ProbeEndpointResult>()
        for (url in DEFAULT_PROBE_ENDPOINTS) {
            val res = probeRunner(url)
            results.add(res)
            val code = res.httpCode
            if (code != null && code in 200..399) {
                return@withContext TunnelHealthReport(
                    status = TunnelHealthStatus.VERIFIED,
                    messageFa = "تونل فعال است و دسترسی واقعی به اینترنت تأیید شد (${res.latencyMs ?: 0} ms).",
                    messageEn = "Tunnel active and real internet connectivity verified (${res.latencyMs ?: 0} ms).",
                    measuredLatencyMs = res.latencyMs,
                    httpCode = code
                )
            }
        }

        // If any endpoint returned HTTP 403 (or another valid HTTP status response),
        // the TCP + TLS + HTTP round-trip through the tunnel succeeded!
        val http403Result = results.firstOrNull { it.httpCode == 403 }
        if (http403Result != null) {
            return@withContext TunnelHealthReport(
                status = TunnelHealthStatus.REACHABLE_HTTP_403,
                messageFa = "تونل VPN فعال است و ارتباط برقرار شد؛ سایت تست پاسخ HTTP 403 برگرداند (معمولاً به‌دلیل محدودیت IP سرور روی سرویس تست) و این به‌معنی خرابی تونل نیست.",
                messageEn = "VPN tunnel is active and reachable; the test site returned HTTP 403 (likely IP restriction on probe site), not a tunnel failure.",
                measuredLatencyMs = http403Result.latencyMs,
                httpCode = 403
            )
        }

        val anyHttpResult = results.firstOrNull { it.httpCode != null }
        if (anyHttpResult != null) {
            return@withContext TunnelHealthReport(
                status = TunnelHealthStatus.VERIFIED,
                messageFa = "تونل فعال است و پاسخ HTTP ${anyHttpResult.httpCode} از اینترنت دریافت شد.",
                messageEn = "Tunnel active and received HTTP ${anyHttpResult.httpCode} from internet.",
                measuredLatencyMs = anyHttpResult.latencyMs,
                httpCode = anyHttpResult.httpCode
            )
        }

        val lastError = results.lastOrNull()?.error.orEmpty()
        TunnelHealthReport(
            status = TunnelHealthStatus.UNREACHABLE_WARNING,
            messageFa = if (lastError.isNotBlank()) {
                "موتور VPN فعال است اما پاسخی از اینترنت داخل تونل دریافت نشد: $lastError"
            } else {
                "موتور VPN فعال است اما دسترسی به اینترنت داخل تونل تأیید نشد. سرور، SNI یا کلید REALITY را بررسی کنید."
            },
            messageEn = if (lastError.isNotBlank()) {
                "VPN engine is running, but no internet response was received inside tunnel: $lastError"
            } else {
                "VPN engine is running, but internet reachability inside tunnel could not be verified."
            }
        )
    }

    companion object {
        // Reliable neutral HTTPS endpoints (avoiding cp.cloudflare.com WAF 403 challenges)
        val DEFAULT_PROBE_ENDPOINTS = listOf(
            "https://www.gstatic.com/generate_204",
            "https://connectivitycheck.gstatic.com/generate_204",
            "https://www.msftconnecttest.com/connecttest.txt"
        )
    }
}

object DefaultHttpProbeRunner {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(true)
        .build()

    fun execute(url: String): ProbeEndpointResult {
        val startNs = System.nanoTime()
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) KingVPN/1.0")
                .header("Connection", "close")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val latency = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                ProbeEndpointResult(
                    url = url,
                    httpCode = response.code,
                    latencyMs = latency
                )
            }
        }.getOrElse { ex ->
            ProbeEndpointResult(
                url = url,
                error = ex.message ?: ex.javaClass.simpleName
            )
        }
    }
}
