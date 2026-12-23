package com.example.model

enum class VpnProtocol(
    val displayName: String,
    val scheme: String,
    val badgeTag: String
) {
    VLESS("VLESS", "vless", "VLESS"),
    VMESS("VMess", "vmess", "VMess"),
    TROJAN("Trojan", "trojan", "Trojan"),
    SHADOWSOCKS("Shadowsocks", "ss", "SS"),
    HYSTERIA2("Hysteria 2", "hysteria2", "HY2"),
    WIREGUARD("WireGuard", "wireguard", "WG"),
    SOCKS("SOCKS5", "socks", "SOCKS"),
    HTTP("HTTP", "http", "HTTP");

    companion object {
        fun fromWire(value: String): VpnProtocol? = when (value.trim().lowercase()) {
            "vless" -> VLESS
            "vmess" -> VMESS
            "trojan" -> TROJAN
            "ss", "shadowsocks", "shadowsocks2022" -> SHADOWSOCKS
            "hysteria2", "hy2" -> HYSTERIA2
            "wireguard", "wg" -> WIREGUARD
            "socks", "socks5" -> SOCKS
            "http", "https" -> HTTP
            else -> null
        }
    }
}

enum class VpnConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR;

    fun label(isPersian: Boolean): String = if (isPersian) {
        when (this) {
            DISCONNECTED -> "قطع شده"
            CONNECTING -> "در حال اتصال"
            CONNECTED -> "متصل شد"
            DISCONNECTING -> "در حال قطع اتصال"
            ERROR -> "خطای اتصال"
        }
    } else {
        when (this) {
            DISCONNECTED -> "Disconnected"
            CONNECTING -> "Connecting..."
            CONNECTED -> "Connected"
            DISCONNECTING -> "Disconnecting..."
            ERROR -> "Connection Error"
        }
    }
}

/**
 * Reflects real in-tunnel network reachability observed after the native VPN engine starts.
 */
enum class TunnelHealthStatus {
    IDLE,
    CHECKING,
    VERIFIED,
    REACHABLE_HTTP_403,
    UNREACHABLE_WARNING
}

enum class AppLanguage(val code: String, val displayName: String) {
    PERSIAN("fa", "فارسی (RTL)"),
    ENGLISH("en", "English (LTR)");

    companion object {
        fun fromCode(code: String): AppLanguage =
            entries.firstOrNull { it.code == code } ?: PERSIAN
    }
}

enum class ThemeMode(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val descFa: String
) {
    ROYAL_BLUE("royal_blue", "آبی سلطنتی", "Royal Blue", "سرمه‌ای عمیق + آبی الکتریک"),
    PURPLE_NEON("purple_neon", "بنفش نئونی", "Purple Neon", "بنفش تیره + ویولت درخشان"),
    EMERALD_GREEN("emerald_green", "سبز زمردی", "Emerald Green", "سبز تیره + زمردی"),
    CRIMSON_RED("crimson_red", "قرمز یاقوتی", "Crimson Red", "زرشکی تیره + قرمز روشن"),
    GOLDEN_KING("golden_king", "طلایی شاهانه", "Golden King", "مشکی + طلایی سلطنتی"),
    ICE_CYAN("ice_cyan", "فیروزه‌ای یخی", "Ice Cyan", "سرمه‌ای عمیق + سیان یخی"),
    ROSE_PINK("rose_pink", "صورتی رز", "Rose Pink", "ذغالی تیره + صورتی نئون"),
    PURE_DARK("pure_dark", "تیره خالص", "Pure Dark", "مشکی و خاکستری مینیمال");

    companion object {
        fun fromId(id: String): ThemeMode = when (id) {
            "dark_glass" -> ROYAL_BLUE
            "abyssal_cyan" -> ICE_CYAN
            "midnight_oled" -> PURE_DARK
            else -> entries.firstOrNull { it.id == id } ?: ROYAL_BLUE
        }
    }
}

enum class DnsPreset(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val primaryIp: String,
    val secondaryIp: String
) {
    CLOUDFLARE("cloudflare", "کلودفلر (Cloudflare)", "Cloudflare", "1.1.1.1", "1.0.0.1"),
    GOOGLE("google", "گوگل (Google)", "Google Public DNS", "8.8.8.8", "8.8.4.4"),
    QUAD9("quad9", "کواد۹ (Quad9)", "Quad9 Secure DNS", "9.9.9.9", "149.112.112.112"),
    ADGUARD("adguard", "ادگارد (AdGuard)", "AdGuard DNS", "94.140.14.14", "94.140.15.15"),
    CUSTOM("custom", "سفارشی", "Custom DNS", "", "");

    companion object {
        fun fromId(id: String): DnsPreset =
            entries.firstOrNull { it.id == id } ?: CLOUDFLARE
    }
}

enum class ServerSortOption(val titleFa: String, val titleEn: String) {
    RECENT("جدیدترین", "Newest"),
    NAME("نام", "Name"),
    PROTOCOL("پروتکل", "Protocol"),
    LATENCY("پینگ", "Latency"),
    LAST_CONNECTED("آخرین اتصال", "Last Connected")
}

/**
 * Safe metadata model displayed in lists and dashboard without exposing secrets/credentials.
 */
data class ServerSummary(
    val id: Long,
    val name: String,
    val protocol: VpnProtocol,
    val host: String,
    val port: Int,
    val securityTag: String?,
    val transportTag: String?,
    val countryFlag: String?,
    val latencyMs: Long?,
    val lastTestedAt: Long?,
    val lastConnectedAt: Long?,
    val createdAt: Long,
    val sortOrder: Int
)

data class SpeedSample(
    val timestampMs: Long,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long
)

data class VpnStats(
    val downloadSpeedBytesPerSec: Long = 0L,
    val uploadSpeedBytesPerSec: Long = 0L,
    val totalReceivedBytes: Long = 0L,
    val totalTransmittedBytes: Long = 0L,
    val inboundPackets: Long = 0L,
    val outboundPackets: Long = 0L,
    val droppedPackets: Long = 0L,
    val activeConnections: Int = 0,
    val connectedAtEpochMs: Long? = null,
    val durationSeconds: Long = 0L,
    val samples: List<SpeedSample> = emptyList()
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.PERSIAN,
    val themeMode: ThemeMode = ThemeMode.ROYAL_BLUE,
    val autoConnect: Boolean = false,
    val startOnBoot: Boolean = false,
    val dnsPreset: DnsPreset = DnsPreset.CLOUDFLARE,
    val customDns: String = "",
    val showNotification: Boolean = true,
    val enableIpv6: Boolean = false,
    val selectedServerId: Long? = null,
    val bypassedPackages: Set<String> = emptySet()
) {
    fun resolveDnsServers(): List<String> = when (dnsPreset) {
        DnsPreset.CUSTOM -> customDns.split(",", " ", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("1.1.1.1", "8.8.8.8") }
        else -> listOf(dnsPreset.primaryIp, dnsPreset.secondaryIp)
    }

    fun primaryDnsServer(): String = resolveDnsServers().first()
}

data class ImportBatchResult(
    val importedCount: Int,
    val duplicateCount: Int,
    val failedCount: Int,
    val firstError: String? = null
)

data class ManualServerDraft(
    val name: String = "",
    val protocol: VpnProtocol = VpnProtocol.VLESS,
    val host: String = "",
    val port: String = "443",
    val secret: String = "",
    val security: String = "tls",
    val sni: String = "",
    val transport: String = "tcp",
    val path: String = "",
    val ssMethod: String = "2022-blake3-aes-128-gcm",
    val realityPublicKey: String = "",
    val realityShortId: String = ""
)
