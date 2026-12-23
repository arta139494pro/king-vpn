package com.example.model

/**
 * Sanitizes real engine/network errors into readable, detailed Persian/English messages
 * without leaking credentials, UUIDs, share links, or private keys.
 */
object ConnectionErrorMapper {
    private val secretPatterns = listOf(
        Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"),
        Regex("(vless|vmess|trojan|ss|hysteria2|hy2|wireguard|wg)://\\S+", RegexOption.IGNORE_CASE),
        Regex("(password|pbk|sid|key|uuid|secret|token)=[^&\\s]+", RegexOption.IGNORE_CASE),
        Regex("\"(id|password|publicKey|privateKey|secretKey)\"\\s*:\\s*\"[^\"]+\"", RegexOption.IGNORE_CASE)
    )

    fun sanitize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var cleaned = raw.trim()
        for (pattern in secretPatterns) {
            cleaned = pattern.replace(cleaned, "[***]")
        }
        return if (cleaned.length > 260) cleaned.take(260) + "…" else cleaned
    }

    fun toUserMessage(error: Throwable, isPersian: Boolean): String =
        toUserMessage(error.message ?: error.javaClass.simpleName, isPersian)

    fun toUserMessage(rawMessage: String?, isPersian: Boolean): String {
        val raw = sanitize(rawMessage)
        val lower = raw.lowercase()
        return when {
            lower.contains("403") || lower.contains("forbidden") ->
                if (isPersian) "سایت تست اتصال پاسخ HTTP 403 (محدودیت دسترسی) برگرداند؛ این خطا به‌تنهایی به معنی خرابی تونل VPN نیست. می‌توانید آدرس یا دسترسی سرور را بررسی کنید."
                else "Probe endpoint returned HTTP 403 Forbidden; this alone does not mean the VPN tunnel failed."

            lower.contains("http 401") || lower.contains("unauthorized") ->
                if (isPersian) "احراز هویت رد شد (HTTP 401). شناسه کاربری یا کلید سرور را بررسی کنید."
                else "Authentication rejected (HTTP 401). Verify your credentials."

            lower.contains("http 404") ->
                if (isPersian) "مسیر (Path) یا نشانی مورد نظر یافت نشد (HTTP 404). تنظیمات WebSocket/gRPC/XHTTP را بررسی کنید."
                else "Endpoint path not found (HTTP 404). Check transport path settings."

            lower.contains("http 502") || lower.contains("http 503") || lower.contains("http 504") ->
                if (isPersian) "سرور مقصد یا درگاه پراکسی با خطای سمت سرور مواجه شد ($raw)."
                else "Upstream proxy returned a server error ($raw)."

            lower.contains("missinguserid") || lower.contains("missing user") ->
                if (isPersian) "شناسه کاربر (UUID) در کانفیگ VLESS وارد نشده است."
                else "Missing user UUID in VLESS configuration."

            lower.contains("invaliduserid") || lower.contains("invalid user") || lower.contains("uuid") ->
                if (isPersian) "فرمت شناسه UUID نامعتبر است (باید استاندارد 36 کاراکتری باشد)."
                else "Invalid UUID format."

            lower.contains("missinghost") || lower.contains("missing host") ->
                if (isPersian) "نشانی میزبان (Host / IP) در کانفیگ یافت نشد."
                else "Missing server host/IP in configuration."

            lower.contains("missingport") || lower.contains("missing port") || lower.contains("invalid port") ->
                if (isPersian) "پورت سرور نامعتبر یا وارد نشده است (باید بین ۱ تا ۶۵۵۳۵ باشد)."
                else "Missing or invalid server port (1–65535)."

            lower.contains("missingqueryvalue") || lower.contains("publickey") || lower.contains("pbk") ->
                if (isPersian) "یک پارامتر ضروری (مانند pbk برای REALITY یا sni) در کانفیگ خالی است."
                else "A required parameter (e.g. REALITY pbk or SNI) is missing."

            lower.contains("unsupportedqueryparameter") || lower.contains("unsupportedqueryvalue") ->
                if (isPersian) "موتور xray-rust از یکی از پارامترهای این لینک پشتیبانی نمی‌کند: $raw"
                else "Unsupported query parameter/value in engine: $raw"

            lower.contains("duplicatequeryvalue") ->
                if (isPersian) "یک پارامتر تکراری در لینک پیکربندی وجود دارد: $raw"
                else "Duplicate query parameter in configuration link: $raw"

            lower.contains("timeout") || lower.contains("timed out") ->
                if (isPersian) "زمان پاسخ‌گویی سرور به پایان رسید (Timeout). اتصال اینترنت، فیلترینگ شبکه یا در دسترس بودن سرور را بررسی کنید."
                else "Connection timed out. Check your network or server reachability."

            lower.contains("refused") ->
                if (isPersian) "اتصال توسط سرور رد شد (Connection Refused). نشانی سرور، پورت و فعال بودن سرویس روی سرور را بررسی کنید."
                else "Connection refused by server. Verify host, port, and service status."

            lower.contains("unreachable") || lower.contains("no route") || lower.contains("enetunreach") ->
                if (isPersian) "مسیر شبکه به سرور در دسترس نیست. وضعیت اینترنت دستگاه را بررسی کنید."
                else "Network unreachable. Check device connectivity."

            lower.contains("reset") || lower.contains("eof") || lower.contains("broken pipe") ->
                if (isPersian) "ارتباط با سرور توسط سرور یا شبکه میانی قطع شد (Connection Reset/EOF)."
                else "Connection was reset by peer or intermediate network."

            lower.contains("dns") || lower.contains("unknown host") || lower.contains("resolve") || lower.contains("nxdomain") ->
                if (isPersian) "ترجمه نشانی دامنه سرور (DNS) ناموفق بود. تنظیمات DNS یا درستی دامنه سرور را بررسی کنید."
                else "DNS resolution failed. Check server domain and DNS settings."

            lower.contains("reality") ->
                if (isPersian) "خطا در برقراری ارتباط REALITY. مقدار کلید عمومی (pbk)، Short ID (sid)، SNI و زمان دقیق گوشی را بررسی کنید."
                else "REALITY handshake failed. Check pbk, sid, SNI, and device clock."

            lower.contains("tls") || lower.contains("handshake") || lower.contains("certificate") || lower.contains("ssl") ->
                if (isPersian) "خطا در دست‌تکانی امنیتی TLS/SSL. مقدار SNI، گواهی سرور و ساعت دستگاه را بررسی کنید."
                else "TLS/SSL handshake failed. Check SNI, certificate, and device clock."

            lower.contains("permission") || lower.contains("prepare") ->
                if (isPersian) "مجوز ایجاد VPN توسط سیستم اندروید صادر نشده است."
                else "Android VPN permission has not been granted."

            lower.contains("tun") || lower.contains("file descriptor") || lower.contains("establish") ->
                if (isPersian) "راه‌اندازی رابط تونل سیستم (TUN) ناموفق بود. ممکن است VPN دیگری روی دستگاه فعال باشد. ($raw)"
                else "Failed to establish TUN interface. ($raw)"

            lower.contains("outbound") || lower.contains("inbound") || lower.contains("json") ->
                if (isPersian) "ساختار JSON پیکربندی برای موتور xray-rust معتبر نیست: $raw"
                else "Invalid JSON configuration structure for xray-rust: $raw"

            lower.contains("invalid") || lower.contains("parse") || lower.contains("unsupported") || lower.contains("config") ->
                if (isPersian) "پیکربندی نامعتبر یا پشتیبانی‌نشده است: $raw"
                else "Invalid or unsupported configuration: $raw"

            lower.isBlank() ->
                if (isPersian) "خطای نامشخص در موتور VPN رخ داد."
                else "An unknown VPN engine error occurred."

            else ->
                if (isPersian) "خطا در موتور VPN: $raw"
                else "VPN engine error: $raw"
        }
    }
}
