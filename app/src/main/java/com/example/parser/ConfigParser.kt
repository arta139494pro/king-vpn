package com.example.parser

import com.example.model.ConnectionErrorMapper
import com.example.model.ManualServerDraft
import com.example.model.VpnProtocol
import com.example.security.AndroidKeystoreCryptoManager
import org.json.JSONArray
import org.json.JSONObject
import org.xrayrust.mobile.XrayProfileFormat
import org.xrayrust.mobile.XrayProfileImporter
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

data class CompiledProfile(
    val name: String,
    val serverAddress: String,
    val configJson: String
)

interface ConfigEngineCompiler {
    fun compile(rawUrl: String, protocol: VpnProtocol, name: String, dnsServers: List<String>): CompiledProfile
}

/**
 * Bridges into xray-rust-mobile's native importer with the verified parameter order:
 * XrayProfileImporter.profile(text, format, name, dnsServers)
 */
class XrayRustEngineCompiler : ConfigEngineCompiler {
    override fun compile(
        rawUrl: String,
        protocol: VpnProtocol,
        name: String,
        dnsServers: List<String>
    ): CompiledProfile {
        val format = when (protocol) {
            VpnProtocol.VLESS -> XrayProfileFormat.Vless
            VpnProtocol.VMESS -> XrayProfileFormat.Vmess
            VpnProtocol.TROJAN -> XrayProfileFormat.Trojan
            VpnProtocol.SHADOWSOCKS -> XrayProfileFormat.Shadowsocks2022
            VpnProtocol.HYSTERIA2 -> XrayProfileFormat.Hysteria2
            VpnProtocol.WIREGUARD -> XrayProfileFormat.Wireguard
            VpnProtocol.SOCKS -> XrayProfileFormat.Socks
            VpnProtocol.HTTP -> XrayProfileFormat.Http
        }
        val imported = XrayProfileImporter.profile(
            rawUrl,
            format,
            name.ifBlank { null },
            dnsServers.filter { it.isNotBlank() }
        )
        return CompiledProfile(
            name = imported.name,
            serverAddress = imported.serverAddress,
            configJson = imported.configJson
        )
    }
}

data class ParsedServerConfig(
    val name: String,
    val protocol: VpnProtocol,
    val host: String,
    val port: Int,
    val securityTag: String?,
    val transportTag: String?,
    val countryFlag: String?,
    val fingerprint: String,
    val rawUri: String,
    val compiledConfigJson: String,
    val isRawJson: Boolean = false
)

sealed class ParseResult {
    data class Success(val config: ParsedServerConfig) : ParseResult()
    data class Failure(val reason: String) : ParseResult()
}

/**
 * Strictly validates, parses, fingerprints, and compiles VPN share links (VLESS/VMess/Trojan/SS/...)
 * AND raw Xray/V2Ray JSON configurations without inventing or randomizing any missing fields.
 */
class ConfigParser(
    private val compiler: ConfigEngineCompiler = XrayRustEngineCompiler()
) {

    fun parseSingle(
        rawInput: String,
        dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8")
    ): ParseResult {
        val cleaned = sanitizeRawInput(rawInput)
        if (cleaned.isEmpty()) {
            return ParseResult.Failure("پیکربندی خالی است.")
        }

        // Route raw JSON configs directly to strict JSON validation & compilation
        if (cleaned.startsWith("{")) {
            return parseRawJson(cleaned, dnsServers)
        }

        val schemeSep = cleaned.indexOf("://")
        if (schemeSep <= 0) {
            return ParseResult.Failure("فرمت پیکربندی نامعتبر است. یک لینک معتبر (مانند vless://) یا فایل JSON وارد کنید.")
        }

        val scheme = cleaned.substring(0, schemeSep).lowercase()
        val protocol = VpnProtocol.fromWire(scheme)
            ?: return ParseResult.Failure("پروتکل «$scheme» پشتیبانی نمی‌شود.")

        val normalizedInput = if (protocol == VpnProtocol.VLESS) {
            normalizeVlessUri(cleaned)
        } else {
            cleaned
        }

        val metadata = runCatching {
            when (protocol) {
                VpnProtocol.VLESS -> extractAndValidateVlessMetadata(normalizedInput)
                VpnProtocol.VMESS -> extractVmessMetadata(normalizedInput)
                VpnProtocol.SHADOWSOCKS -> extractShadowsocksMetadata(normalizedInput)
                else -> extractUriMetadata(normalizedInput, protocol)
            }
        }.getOrElse { ex ->
            return ParseResult.Failure(
                ex.message ?: "ساختار پیکربندی نامعتبر یا ناقص است."
            )
        }

        val safeDns = dnsServers.filter { isValidDnsIp(it) }.ifEmpty { listOf("1.1.1.1", "8.8.8.8") }
        val finalName = metadata.name
            .ifBlank { "${protocol.displayName} ${metadata.host}:${metadata.port}" }
            .take(80)

        // Encode non-ASCII remark before handing URL to xray-rust native importer so UTF-8 names never break URI parsing
        val engineUrl = if (protocol == VpnProtocol.VMESS) {
            normalizedInput
        } else {
            rebuildWithEncodedFragment(normalizedInput, finalName)
        }

        val compiled = runCatching {
            compiler.compile(engineUrl, protocol, finalName, safeDns)
        }.getOrElse { ex ->
            return ParseResult.Failure(
                ConnectionErrorMapper.toUserMessage(ex, isPersian = true)
            )
        }

        val resolvedName = metadata.name
            .ifBlank { compiled.name }
            .ifBlank { "${protocol.displayName} ${metadata.host}:${metadata.port}" }
            .take(80)

        val flag = CountryFlagHelper.extractFlagIfKnown(resolvedName)
        val fingerprint = AndroidKeystoreCryptoManager.sha256Hex(
            "${protocol.scheme}|${metadata.host.lowercase()}|${metadata.port}|${metadata.credentialKey}"
        )

        return ParseResult.Success(
            ParsedServerConfig(
                name = resolvedName,
                protocol = protocol,
                host = metadata.host,
                port = metadata.port,
                securityTag = metadata.securityTag,
                transportTag = metadata.transportTag,
                countryFlag = flag,
                fingerprint = fingerprint,
                rawUri = engineUrl,
                compiledConfigJson = compiled.configJson,
                isRawJson = false
            )
        )
    }

    /**
     * Strictly validates a raw Xray/V2Ray JSON configuration before saving.
     * Never fabricates missing host, port, UUID, password, or REALITY publicKey.
     */
    fun parseRawJson(
        rawJson: String,
        dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8"),
        fallbackName: String? = null
    ): ParseResult {
        val trimmed = rawJson.trim().removePrefix("\uFEFF")
        val root = runCatching { JSONObject(trimmed) }.getOrElse { ex ->
            return ParseResult.Failure("ساختار JSON نامعتبر است: ${ex.message ?: "خطای نحو"}")
        }

        val outbounds = root.optJSONArray("outbounds")
            ?: return ParseResult.Failure("فایل JSON فاقد بخش outbounds است.")
        if (outbounds.length() == 0) {
            return ParseResult.Failure("لیست outbounds در فایل JSON خالی است.")
        }

        // Locate the first real proxy outbound (skip freedom/blackhole/dns)
        var proxyOutbound: JSONObject? = null
        var proxyProtocol: VpnProtocol? = null
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            val protoName = ob.optString("protocol").trim().lowercase()
            val proto = VpnProtocol.fromWire(protoName) ?: continue
            proxyOutbound = ob
            proxyProtocol = proto
            break
        }

        if (proxyOutbound == null || proxyProtocol == null) {
            return ParseResult.Failure("هیچ خروجی (outbound) پراکسی پشتیبانی‌شده در JSON یافت نشد.")
        }

        val settings = proxyOutbound.optJSONObject("settings")
            ?: return ParseResult.Failure("بخش settings در خروجی ${proxyProtocol.displayName} خالی است.")

        val metadata = runCatching {
            extractAndValidateJsonOutbound(proxyOutbound, settings, proxyProtocol, root, fallbackName)
        }.getOrElse { ex ->
            return ParseResult.Failure(ex.message ?: "فیلدهای الزامی در JSON ناقص یا نامعتبر هستند.")
        }

        val safeDns = dnsServers.filter { isValidDnsIp(it) }.ifEmpty { listOf("1.1.1.1", "8.8.8.8") }

        // Ensure Android TUN inbound and user DNS servers exist (never inventing credentials!)
        val normalizedJsonObj = JSONObject(root.toString())
        ensureTunInbound(normalizedJsonObj)
        ensureDnsServers(normalizedJsonObj, safeDns)

        val finalJson = normalizedJsonObj.toString()
        val finalName = metadata.name
            .ifBlank { "${proxyProtocol.displayName} ${metadata.host}:${metadata.port}" }
            .take(80)
        val flag = CountryFlagHelper.extractFlagIfKnown(finalName)
        val fingerprint = AndroidKeystoreCryptoManager.sha256Hex(
            "json|${proxyProtocol.scheme}|${metadata.host.lowercase()}|${metadata.port}|${metadata.credentialKey}"
        )

        return ParseResult.Success(
            ParsedServerConfig(
                name = finalName,
                protocol = proxyProtocol,
                host = metadata.host,
                port = metadata.port,
                securityTag = metadata.securityTag,
                transportTag = metadata.transportTag,
                countryFlag = flag,
                fingerprint = fingerprint,
                rawUri = finalJson,
                compiledConfigJson = finalJson,
                isRawJson = true
            )
        )
    }

    /**
     * Splits pasted text or decoded subscription payload into individual share-link lines.
     */
    fun extractLinksFromPayload(rawPayload: String): List<String> {
        val cleaned = sanitizeRawInput(rawPayload)
        if (cleaned.isEmpty()) return emptyList()

        if (cleaned.startsWith("{")) {
            return listOf(cleaned)
        }

        val directLines = splitCandidateLines(cleaned)
        if (directLines.isNotEmpty()) return directLines

        // Try Base64 subscription decode if payload doesn't directly contain protocol links.
        val decoded = decodeFlexibleBase64(cleaned) ?: return emptyList()
        if (decoded.trim().startsWith("{")) return listOf(decoded.trim())
        return splitCandidateLines(decoded)
    }

    private fun splitCandidateLines(text: String): List<String> =
        text.lineSequence()
            .map { sanitizeRawInput(it) }
            .filter { line ->
                val idx = line.indexOf("://")
                idx > 0 && VpnProtocol.fromWire(line.substring(0, idx)) != null
            }
            .toList()

    fun buildUriFromManualDraft(draft: ManualServerDraft): Result<String> {
        val host = draft.host.trim()
        val portInt = draft.port.trim().toIntOrNull()
        val secret = draft.secret.trim()
        val name = draft.name.trim().ifBlank { "${draft.protocol.displayName} $host:$portInt" }

        if (!isValidHost(host)) {
            return Result.failure(IllegalArgumentException("نشانی سرور (Host / IP) نامعتبر یا خالی است."))
        }
        if (portInt == null || portInt !in 1..65535) {
            return Result.failure(IllegalArgumentException("پورت باید عددی بین ۱ تا ۶۵۵۳۵ باشد."))
        }
        if (secret.isEmpty()) {
            return Result.failure(IllegalArgumentException("کلید/شناسه (UUID یا رمز عبور) الزامی است."))
        }

        val encodedName = urlEncode(name)
        val formattedHost = if (host.contains(":") && !host.startsWith("[")) "[$host]" else host

        return when (draft.protocol) {
            VpnProtocol.VLESS -> {
                if (!isValidUuid(secret)) {
                    return Result.failure(IllegalArgumentException("شناسه UUID برای VLESS معتبر نیست (باید ۳۶ کاراکتر استاندارد باشد)."))
                }
                val sec = draft.security.trim().lowercase().ifBlank { "none" }
                if (sec !in setOf("none", "tls", "reality")) {
                    return Result.failure(IllegalArgumentException("نوع امنیت (security) نامعتبر است."))
                }
                val transport = draft.transport.trim().lowercase().ifBlank { "tcp" }
                if (transport !in SUPPORTED_TRANSPORTS) {
                    return Result.failure(IllegalArgumentException("نوع انتقال (transport) نامعتبر است."))
                }

                val params = linkedMapOf<String, String>()
                params["encryption"] = "none"
                params["type"] = transport
                params["security"] = sec
                if (draft.sni.isNotBlank()) params["sni"] = draft.sni.trim()
                if (draft.path.isNotBlank() && transport in setOf("ws", "xhttp", "grpc", "httpupgrade")) {
                    if (transport == "grpc") params["serviceName"] = draft.path.trim()
                    else params["path"] = draft.path.trim()
                }
                if (sec == "reality") {
                    val pbk = draft.realityPublicKey.trim()
                    if (pbk.isEmpty()) {
                        return Result.failure(IllegalArgumentException("برای REALITY، کلید عمومی (pbk) الزامی است."))
                    }
                    params["pbk"] = pbk
                    if (draft.realityShortId.isNotBlank()) params["sid"] = draft.realityShortId.trim()
                    if (draft.sni.isBlank()) {
                        return Result.failure(IllegalArgumentException("برای REALITY، مقدار SNI الزامی است."))
                    }
                    params["fp"] = "chrome"
                }
                val query = params.entries.joinToString("&") { "${it.key}=${urlEncode(it.value)}" }
                Result.success("vless://$secret@$formattedHost:$portInt?$query#$encodedName")
            }

            VpnProtocol.VMESS -> {
                if (!isValidUuid(secret)) {
                    return Result.failure(IllegalArgumentException("شناسه UUID برای VMess معتبر نیست."))
                }
                val json = JSONObject().apply {
                    put("v", "2")
                    put("ps", name)
                    put("add", host)
                    put("port", portInt.toString())
                    put("id", secret)
                    put("aid", "0")
                    put("scy", "auto")
                    put("net", draft.transport.ifBlank { "tcp" })
                    put("type", "none")
                    put("host", draft.sni.trim())
                    put("path", draft.path.trim())
                    put("tls", if (draft.security == "tls") "tls" else "")
                    put("sni", draft.sni.trim())
                }
                val encoded = encodeBase64(json.toString().toByteArray(Charsets.UTF_8))
                Result.success("vmess://$encoded")
            }

            VpnProtocol.TROJAN -> {
                val params = linkedMapOf<String, String>()
                params["type"] = draft.transport.ifBlank { "tcp" }
                params["security"] = draft.security.ifBlank { "tls" }
                if (draft.sni.isNotBlank()) params["sni"] = draft.sni.trim()
                if (draft.path.isNotBlank() && params["type"] in setOf("ws", "grpc")) {
                    if (params["type"] == "grpc") params["serviceName"] = draft.path.trim()
                    else params["path"] = draft.path.trim()
                }
                val query = params.entries.joinToString("&") { "${it.key}=${urlEncode(it.value)}" }
                Result.success("trojan://${urlEncode(secret)}@$formattedHost:$portInt?$query#$encodedName")
            }

            VpnProtocol.SHADOWSOCKS -> {
                val method = draft.ssMethod.trim()
                if (method.isEmpty()) {
                    return Result.failure(IllegalArgumentException("روش رمزنگاری (Cipher Method) برای Shadowsocks الزامی است."))
                }
                val userInfo = encodeBase64UrlNoPad("$method:$secret".toByteArray(Charsets.UTF_8))
                Result.success("ss://$userInfo@$formattedHost:$portInt#$encodedName")
            }

            else -> Result.failure(
                IllegalArgumentException("ورودی دستی برای پروتکل ${draft.protocol.displayName} پشتیبانی نمی‌شود؛ از لینک یا فایل JSON استفاده کنید.")
            )
        }
    }

    private data class RawMetadata(
        val name: String,
        val host: String,
        val port: Int,
        val securityTag: String?,
        val transportTag: String?,
        val credentialKey: String
    )

    /**
     * Strict VLESS validation that splits #fragment BEFORE URI parsing so Persian remarks,
     * emojis, spaces, or pipes in config names never crash validation.
     */
    private fun extractAndValidateVlessMetadata(raw: String): RawMetadata {
        val (withoutFragment, rawFragment) = splitFragment(raw)
        val uri = runCatching { URI(withoutFragment) }.getOrElse {
            throw IllegalArgumentException("فرمت لینک VLESS نامعتبر است. کاراکترها و ساختار نشانی را بررسی کنید.")
        }

        val uuid = uri.rawUserInfo?.let { urlDecode(it).trim() }.orEmpty()
        if (uuid.isEmpty()) {
            throw IllegalArgumentException("شناسه کاربری (UUID) در لینک VLESS خالی است.")
        }
        if (!isValidUuid(uuid)) {
            throw IllegalArgumentException("شناسه کاربری (UUID) در لینک VLESS معتبر نیست.")
        }

        val host = uri.host?.trim('[', ']').orEmpty()
        if (!isValidHost(host)) {
            throw IllegalArgumentException("نشانی میزبان (Host/IP) در لینک VLESS نامعتبر یا خالی است.")
        }

        val port = uri.port
        if (port !in 1..65535) {
            throw IllegalArgumentException("پورت سرور در لینک VLESS نامعتبر است (باید بین ۱ تا ۶۵۵۳۵ باشد).")
        }

        val queryMap = parseQuery(uri.rawQuery)
        val security = queryMap["security"]?.lowercase().orEmpty()
        if (security.isNotEmpty() && security !in setOf("none", "tls", "reality")) {
            throw IllegalArgumentException("نوع امنیت «$security» در لینک VLESS پشتیبانی نمی‌شود.")
        }
        if (security == "reality") {
            val pbk = queryMap["pbk"].orEmpty().trim()
            if (pbk.isEmpty()) {
                throw IllegalArgumentException("کانفیگ VLESS REALITY ناقص است: کلید عمومی (pbk) وارد نشده است.")
            }
            val sni = queryMap["sni"].orEmpty().trim()
            if (sni.isEmpty()) {
                throw IllegalArgumentException("کانفیگ VLESS REALITY ناقص است: مقدار SNI وارد نشده است.")
            }
        }

        val transport = (queryMap["type"] ?: queryMap["net"])?.lowercase().orEmpty()
        if (transport.isNotEmpty() && transport !in SUPPORTED_TRANSPORTS) {
            throw IllegalArgumentException("نوع انتقال «$transport» در لینک VLESS پشتیبانی نمی‌شود.")
        }

        val name = rawFragment?.let { urlDecode(it).trim() }.orEmpty()
        val securityTag = security.uppercase().takeIf { it.isNotEmpty() && it != "NONE" }
        val transportTag = transport.uppercase().takeIf { it.isNotEmpty() }
        val credKey = "$uuid|${queryMap["pbk"].orEmpty()}|${queryMap["sid"].orEmpty()}|${queryMap["sni"].orEmpty()}|${queryMap["path"].orEmpty()}|${queryMap["servicename"].orEmpty()}"

        return RawMetadata(
            name = name,
            host = host,
            port = port,
            securityTag = securityTag,
            transportTag = transportTag,
            credentialKey = credKey
        )
    }

    private fun extractAndValidateJsonOutbound(
        outbound: JSONObject,
        settings: JSONObject,
        protocol: VpnProtocol,
        root: JSONObject,
        fallbackName: String?
    ): RawMetadata {
        val remark = root.optString("remarks")
            .ifBlank { root.optString("name") }
            .ifBlank { outbound.optString("tag").takeUnless { it == "proxy" }.orEmpty() }
            .ifBlank { fallbackName.orEmpty() }
            .trim()

        val stream = outbound.optJSONObject("streamSettings")
        val network = stream?.optString("network")?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val security = stream?.optString("security")?.trim()?.lowercase().orEmpty()
        if (security == "reality") {
            val rs = stream?.optJSONObject("realitySettings")
                ?: throw IllegalArgumentException("کانفیگ JSON REALITY ناقص است: بخش realitySettings یافت نشد.")
            if (rs.optString("publicKey").trim().isEmpty()) {
                throw IllegalArgumentException("کانفیگ JSON REALITY ناقص است: publicKey خالی است.")
            }
            if (rs.optString("serverName").trim().isEmpty()) {
                throw IllegalArgumentException("کانفیگ JSON REALITY ناقص است: serverName (SNI) خالی است.")
            }
        }
        val securityTag = security.uppercase().takeIf { it.isNotEmpty() && it != "NONE" }

        return when (protocol) {
            VpnProtocol.VLESS, VpnProtocol.VMESS -> {
                val vnext = settings.optJSONArray("vnext")
                    ?: throw IllegalArgumentException("فایل JSON فاقد آرایه settings.vnext است.")
                val first = vnext.optJSONObject(0)
                    ?: throw IllegalArgumentException("آرایه settings.vnext در JSON خالی است.")
                val host = first.optString("address").trim()
                if (!isValidHost(host)) {
                    throw IllegalArgumentException("نشانی سرور (address) در JSON نامعتبر یا خالی است.")
                }
                val port = first.optInt("port", -1)
                if (port !in 1..65535) {
                    throw IllegalArgumentException("پورت سرور (port) در JSON نامعتبر است.")
                }
                val users = first.optJSONArray("users")
                    ?: throw IllegalArgumentException("فایل JSON فاقد آرایه users است.")
                val user = users.optJSONObject(0)
                    ?: throw IllegalArgumentException("آرایه users در JSON خالی است.")
                val uuid = user.optString("id").trim()
                if (!isValidUuid(uuid)) {
                    throw IllegalArgumentException("شناسه کاربری (id/UUID) در JSON نامعتبر یا خالی است.")
                }
                val rs = stream?.optJSONObject("realitySettings")
                val credKey = "$uuid|${rs?.optString("publicKey").orEmpty()}|${rs?.optString("shortId").orEmpty()}"
                RawMetadata(remark, host, port, securityTag, network, credKey)
            }

            VpnProtocol.TROJAN, VpnProtocol.SHADOWSOCKS, VpnProtocol.SOCKS, VpnProtocol.HTTP -> {
                val servers = settings.optJSONArray("servers")
                    ?: throw IllegalArgumentException("فایل JSON فاقد آرایه settings.servers است.")
                val first = servers.optJSONObject(0)
                    ?: throw IllegalArgumentException("آرایه settings.servers در JSON خالی است.")
                val host = first.optString("address").trim()
                if (!isValidHost(host)) {
                    throw IllegalArgumentException("نشانی سرور (address) در JSON نامعتبر یا خالی است.")
                }
                val port = first.optInt("port", -1)
                if (port !in 1..65535) {
                    throw IllegalArgumentException("پورت سرور (port) در JSON نامعتبر است.")
                }
                val password = first.optString("password").trim()
                if (protocol in setOf(VpnProtocol.TROJAN, VpnProtocol.SHADOWSOCKS) && password.isEmpty()) {
                    throw IllegalArgumentException("رمز عبور/کلید (password) در JSON خالی است.")
                }
                RawMetadata(remark, host, port, securityTag, network, password)
            }

            else -> {
                val host = settings.optString("address").ifBlank { outbound.optString("tag") }.trim()
                val port = settings.optInt("port", 443)
                if (!isValidHost(host) || port !in 1..65535) {
                    throw IllegalArgumentException("نشانی یا پورت در JSON نامعتبر است.")
                }
                RawMetadata(remark, host, port, securityTag, network, "${protocol.scheme}|$host:$port")
            }
        }
    }

    private fun extractUriMetadata(raw: String, protocol: VpnProtocol): RawMetadata {
        val (withoutFragment, rawFragment) = splitFragment(raw)
        val uri = runCatching { URI(withoutFragment) }.getOrElse {
            throw IllegalArgumentException("فرمت لینک ${protocol.displayName} نامعتبر است.")
        }
        val host = uri.host?.trim('[', ']').orEmpty()
        if (!isValidHost(host)) throw IllegalArgumentException("نشانی میزبان در لینک نامعتبر یا خالی است.")
        val port = uri.port
        if (port !in 1..65535) throw IllegalArgumentException("پورت نامعتبر است (باید بین ۱ تا ۶۵۵۳۵ باشد).")

        val queryMap = parseQuery(uri.rawQuery)
        val name = rawFragment?.let { urlDecode(it).trim() }.orEmpty()
        val securityTag = queryMap["security"]?.uppercase()?.takeIf { it != "NONE" && it.isNotBlank() }
            ?: if (protocol == VpnProtocol.TROJAN || protocol == VpnProtocol.HYSTERIA2) "TLS" else null
        val transportTag = (queryMap["type"] ?: queryMap["net"])?.uppercase()?.takeIf { it.isNotBlank() }
        val userPart = uri.rawUserInfo.orEmpty()
        if (protocol == VpnProtocol.TROJAN && userPart.isBlank()) {
            throw IllegalArgumentException("رمز عبور در لینک Trojan خالی است.")
        }
        val credKey = "$userPart|${queryMap["pbk"].orEmpty()}|${queryMap["sni"].orEmpty()}|${queryMap["path"].orEmpty()}"

        return RawMetadata(
            name = name,
            host = host,
            port = port,
            securityTag = securityTag,
            transportTag = transportTag,
            credentialKey = credKey
        )
    }

    private fun extractVmessMetadata(raw: String): RawMetadata {
        val body = raw.removePrefix("vmess://").removePrefix("VMESS://").substringBefore("#").trim()
        val decoded = decodeFlexibleBase64(body)
            ?: throw IllegalArgumentException("محتوای Base64 در لینک VMess نامعتبر است.")
        val json = JSONObject(decoded)
        val host = json.optString("add").trim()
        val port = json.opt("port")?.toString()?.toIntOrNull()
            ?: throw IllegalArgumentException("پورت در لینک VMess نامعتبر است.")
        val name = json.optString("ps").trim()
        val uuid = json.optString("id").trim()
        val tls = json.optString("tls").trim().lowercase()
        val net = json.optString("net").trim().uppercase().takeIf { it.isNotBlank() }
        val path = json.optString("path").trim()
        val sni = json.optString("sni").ifBlank { json.optString("host") }.trim()

        if (!isValidHost(host)) throw IllegalArgumentException("نشانی سرور در لینک VMess نامعتبر یا خالی است.")
        if (port !in 1..65535) throw IllegalArgumentException("پورت در لینک VMess نامعتبر است.")
        if (!isValidUuid(uuid)) throw IllegalArgumentException("شناسه UUID در لینک VMess نامعتبر یا خالی است.")

        return RawMetadata(
            name = name,
            host = host,
            port = port,
            securityTag = if (tls == "tls") "TLS" else null,
            transportTag = net,
            credentialKey = "$uuid|$sni|$path"
        )
    }

    private fun extractShadowsocksMetadata(raw: String): RawMetadata {
        val (mainWithQuery, rawFragment) = splitFragment(raw.substringAfter("://"))
        val name = rawFragment?.let { urlDecode(it).trim() }.orEmpty()
        val beforeQuery = mainWithQuery.substringBefore('?')

        val (userInfo, hostPort) = if ('@' in beforeQuery) {
            val at = beforeQuery.lastIndexOf('@')
            beforeQuery.substring(0, at) to beforeQuery.substring(at + 1)
        } else {
            val decodedLegacy = decodeFlexibleBase64(beforeQuery)
                ?: throw IllegalArgumentException("فرمت لینک Shadowsocks نامعتبر است.")
            val at = decodedLegacy.lastIndexOf('@')
            if (at <= 0) throw IllegalArgumentException("نشانی سرور در لینک Shadowsocks یافت نشد.")
            decodedLegacy.substring(0, at) to decodedLegacy.substring(at + 1)
        }

        val (host, port) = parseHostPort(hostPort)
        if (!isValidHost(host)) throw IllegalArgumentException("نشانی میزبان Shadowsocks نامعتبر است.")
        if (port !in 1..65535) throw IllegalArgumentException("پورت Shadowsocks نامعتبر است.")
        val decodedUser = decodeFlexibleBase64(userInfo) ?: userInfo
        if (decodedUser.isBlank()) throw IllegalArgumentException("اطلاعات رمزنگاری Shadowsocks خالی است.")
        return RawMetadata(
            name = name,
            host = host,
            port = port,
            securityTag = "AEAD",
            transportTag = "TCP/UDP",
            credentialKey = decodedUser
        )
    }

    /**
     * Ensures raw JSON contains an Android-compatible `tun-in` inbound expected by xray-rust-mobile.
     */
    private fun ensureTunInbound(root: JSONObject) {
        val existingInbounds = root.optJSONArray("inbounds")
        var hasTun = false
        if (existingInbounds != null) {
            for (i in 0 until existingInbounds.length()) {
                val item = existingInbounds.optJSONObject(i) ?: continue
                if (item.optString("protocol").equals("tun", ignoreCase = true)) {
                    hasTun = true
                    break
                }
            }
        }
        if (!hasTun) {
            val newInbounds = JSONArray()
            val tunInbound = JSONObject().apply {
                put("tag", "tun-in")
                put("protocol", "tun")
                put("settings", JSONObject().apply {
                    put("name", "tun0")
                    put("MTU", 1500)
                })
                put("sniffing", JSONObject().apply {
                    put("enabled", true)
                    put("routeOnly", true)
                    put("destOverride", JSONArray().apply {
                        put("http")
                        put("tls")
                        put("quic")
                    })
                })
            }
            newInbounds.put(tunInbound)
            root.put("inbounds", newInbounds)
        }
    }

    private fun ensureDnsServers(root: JSONObject, dnsServers: List<String>) {
        val dns = root.optJSONObject("dns") ?: JSONObject().also { root.put("dns", it) }
        val existing = dns.optJSONArray("servers")
        if (existing == null || existing.length() == 0) {
            val arr = JSONArray()
            dnsServers.forEach { arr.put(it) }
            dns.put("servers", arr)
        }
    }

    private fun normalizeVlessUri(raw: String): String {
        val (withoutFragment, rawFragment) = splitFragment(raw)
        val qIdx = withoutFragment.indexOf('?')
        val rebuilt = if (qIdx < 0) {
            // Standard VLESS links without query params default to encryption=none
            "$withoutFragment?encryption=none"
        } else {
            val base = withoutFragment.substring(0, qIdx)
            val query = withoutFragment.substring(qIdx + 1)
            val pairs = query.split('&').filter { it.isNotBlank() }
            val seenKeys = mutableSetOf<String>()
            val cleaned = mutableListOf<String>()
            for (pair in pairs) {
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                val key = pair.substring(0, eq).trim()
                val keyLower = key.lowercase()
                val value = pair.substring(eq + 1).trim()
                if (value.isEmpty()) continue
                // Skip duplicate keys so xray-rust importer does not fail with DuplicateQueryValue
                if (seenKeys.add(keyLower)) {
                    cleaned.add("$key=$value")
                }
            }
            if ("encryption" !in seenKeys) {
                cleaned.add(0, "encryption=none")
            }
            if (cleaned.isEmpty()) base else "$base?${cleaned.joinToString("&")}"
        }
        return if (rawFragment != null) "$rebuilt#$rawFragment" else rebuilt
    }

    private fun rebuildWithEncodedFragment(raw: String, fragment: String): String {
        val base = raw.substringBefore('#')
        return if (fragment.isNotBlank()) "$base#${urlEncode(fragment)}" else base
    }

    private fun splitFragment(raw: String): Pair<String, String?> {
        val hashIndex = raw.indexOf('#')
        return if (hashIndex >= 0) {
            raw.substring(0, hashIndex) to raw.substring(hashIndex + 1)
        } else {
            raw to null
        }
    }

    private fun parseHostPort(hostPort: String): Pair<String, Int> {
        val trimmed = hostPort.trim()
        return if (trimmed.startsWith("[")) {
            val endBracket = trimmed.indexOf(']')
            if (endBracket <= 1) throw IllegalArgumentException("نشانی IPv6 نامعتبر است.")
            val host = trimmed.substring(1, endBracket)
            val portStr = trimmed.substring(endBracket + 1).removePrefix(":")
            host to (portStr.toIntOrNull() ?: throw IllegalArgumentException("پورت نامعتبر است."))
        } else {
            val colon = trimmed.lastIndexOf(':')
            if (colon <= 0) throw IllegalArgumentException("پورت یافت نشد.")
            trimmed.substring(0, colon) to (trimmed.substring(colon + 1).toIntOrNull()
                ?: throw IllegalArgumentException("پورت نامعتبر است."))
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split('&')
            .mapNotNull { pair ->
                val eq = pair.indexOf('=')
                if (eq <= 0) null
                else urlDecode(pair.substring(0, eq)).lowercase() to urlDecode(pair.substring(eq + 1))
            }
            .toMap()
    }

    companion object {
        private val SUPPORTED_TRANSPORTS = setOf(
            "tcp", "raw", "ws", "grpc", "xhttp", "splithttp", "httpupgrade", "http", "h2", "kcp", "quic"
        )

        private val hostCharsRegex = Regex("""^[A-Za-z0-9.\-_:]+$""")

        fun sanitizeRawInput(input: String): String =
            input.removePrefix("\uFEFF")
                .trim()
                .trim('"', '\'')
                .trim()

        fun isValidHost(host: String): Boolean {
            val trimmed = host.trim().trim('[', ']')
            if (trimmed.isEmpty() || trimmed.length > 253) return false
            if (trimmed.contains(" ") || trimmed.contains("/") || trimmed.contains("?")) return false
            return hostCharsRegex.matches(trimmed) && trimmed != "example.com.invalid"
        }

        fun isValidUuid(value: String): Boolean {
            val trimmed = value.trim()
            if (trimmed.length != 36) return false
            return runCatching {
                UUID.fromString(trimmed)
                true
            }.getOrDefault(false)
        }

        fun isValidDnsIp(value: String): Boolean {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) return false
            val ipv4Regex = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
            if (ipv4Regex.matches(trimmed)) {
                return trimmed.split('.').all { it.toIntOrNull() in 0..255 }
            }
            return trimmed.contains(":") && runCatching {
                InetAddress.getByName(trimmed) is Inet6Address
            }.getOrDefault(false)
        }

        /**
         * Validates subscription URLs to enforce HTTPS and block SSRF targets (loopback/private/link-local).
         */
        fun validateSubscriptionUrl(rawUrl: String): Result<String> {
            val trimmed = rawUrl.trim()
            val uri = runCatching { URI(trimmed) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("نشانی اشتراک نامعتبر است."))
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https") {
                return Result.failure(IllegalArgumentException("برای امنیت بیشتر، تنها نشانی‌های HTTPS پشتیبانی می‌شوند."))
            }
            val host = uri.host?.lowercase()?.trim('[', ']')
                ?: return Result.failure(IllegalArgumentException("نام دامنه در نشانی اشتراک یافت نشد."))

            if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
                return Result.failure(IllegalArgumentException("دسترسی به نشانی‌های داخلی مجاز نیست."))
            }

            val looksLikeIp = host.all { it.isDigit() || it == '.' } || host.contains(':')
            if (looksLikeIp) {
                val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
                if (addr != null && (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress)) {
                    return Result.failure(IllegalArgumentException("نشانی اشتراک نباید به شبکه خصوصی یا محلی اشاره کند."))
                }
                if (addr is Inet4Address && addr.address[0].toInt() and 0xFF == 169 && addr.address[1].toInt() and 0xFF == 254) {
                    return Result.failure(IllegalArgumentException("نشانی اشتراک مجاز نیست."))
                }
            }
            return Result.success(trimmed)
        }

        @OptIn(ExperimentalEncodingApi::class)
        fun encodeBase64(bytes: ByteArray): String = Base64.Default.encode(bytes)

        @OptIn(ExperimentalEncodingApi::class)
        fun encodeBase64UrlNoPad(bytes: ByteArray): String =
            Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)

        @OptIn(ExperimentalEncodingApi::class)
        fun decodeFlexibleBase64(input: String): String? {
            val sanitized = input.replace("\\s".toRegex(), "")
                .replace('-', '+')
                .replace('_', '/')
            if (sanitized.isEmpty()) return null
            val padded = when (sanitized.length % 4) {
                2 -> "$sanitized=="
                3 -> "$sanitized="
                else -> sanitized
            }
            return runCatching {
                String(Base64.Default.decode(padded), Charsets.UTF_8)
            }.getOrNull()
        }

        private fun urlDecode(value: String): String =
            runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

        private fun urlEncode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
