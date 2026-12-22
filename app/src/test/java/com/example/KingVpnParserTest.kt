package com.example

import com.example.model.ConnectionErrorMapper
import com.example.model.ManualServerDraft
import com.example.model.TunnelHealthStatus
import com.example.model.VpnProtocol
import com.example.parser.CompiledProfile
import com.example.parser.ConfigEngineCompiler
import com.example.parser.ConfigParser
import com.example.parser.CountryFlagHelper
import com.example.parser.ParseResult
import com.example.util.SpeedFormatter
import com.example.vpn.ProbeEndpointResult
import com.example.vpn.TunnelHealthChecker
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class KingVpnParserTest {

    private var lastCompiledName: String? = null
    private var lastCompiledDns: List<String>? = null
    private var lastCompiledUrl: String? = null

    private val stubCompiler = object : ConfigEngineCompiler {
        override fun compile(
            rawUrl: String,
            protocol: VpnProtocol,
            name: String,
            dnsServers: List<String>
        ): CompiledProfile {
            lastCompiledUrl = rawUrl
            lastCompiledName = name
            lastCompiledDns = dnsServers
            return CompiledProfile(
                name = name.ifBlank { "${protocol.displayName} Test" },
                serverAddress = "example.com",
                configJson = """{"dns":{"servers":${dnsServers.joinToString(",", "[", "]") { "\"$it\"" }}},"outbounds":[{"tag":"proxy"}]}"""
            )
        }
    }

    private val parser = ConfigParser(stubCompiler)

    @Test
    fun parseValidVlessWithRealityAndPassesNameAndDnsInCorrectOrder() {
        val link = "vless://123e4567-e89b-12d3-a456-426614174000@de.example.com:443?encryption=none&security=reality&sni=example.com&pbk=abc123&type=tcp#[DE]%20Frankfurt%20Node"
        val res = parser.parseSingle(link, listOf("1.1.1.1", "8.8.8.8"))
        assertTrue(res is ParseResult.Success)
        val cfg = (res as ParseResult.Success).config
        assertEquals(VpnProtocol.VLESS, cfg.protocol)
        assertEquals("de.example.com", cfg.host)
        assertEquals(443, cfg.port)
        assertEquals("REALITY", cfg.securityTag)
        assertEquals("TCP", cfg.transportTag)
        assertEquals("🇩🇪", cfg.countryFlag)
        assertEquals("[DE] Frankfurt Node", lastCompiledName)
        assertEquals(listOf("1.1.1.1", "8.8.8.8"), lastCompiledDns)
    }

    @Test
    fun parseVlessWithPersianEmojiAndPipeRemark() {
        val link = "vless://123e4567-e89b-12d3-a456-426614174000@de.example.com:443?security=tls&type=ws&path=%2Fws#🇩🇪 سرور آلمان | سریع"
        val res = parser.parseSingle(link, listOf("1.1.1.1"))
        assertTrue(res is ParseResult.Success)
        val cfg = (res as ParseResult.Success).config
        assertEquals("🇩🇪 سرور آلمان | سریع", cfg.name)
        assertEquals("🇩🇪", cfg.countryFlag)
        assertEquals("TLS", cfg.securityTag)
        assertEquals("WS", cfg.transportTag)
        assertTrue(lastCompiledUrl!!.contains("encryption=none"))
    }

    @Test
    fun normalizeVlessAddsDefaultEncryptionAndDeduplicatesQueryParams() {
        val link = "vless://123e4567-e89b-12d3-a456-426614174000@example.com:443?type=tcp&security=tls&type=ws&sni=example.com&fp=#Node"
        val res = parser.parseSingle(link, listOf("1.1.1.1"))
        assertTrue(res is ParseResult.Success)
        val compiledUrl = lastCompiledUrl!!
        assertTrue(compiledUrl.contains("encryption=none"))
        // Only the first `type=tcp` must remain, empty `fp=` removed
        assertEquals(1, Regex("type=").findAll(compiledUrl).count())
        assertTrue(compiledUrl.contains("type=tcp"))
        assertFalse(compiledUrl.contains("fp="))
    }

    @Test
    fun rejectIncompleteVlessRealityAndInvalidUuidWithoutRandomValues() {
        val missingPbk = "vless://123e4567-e89b-12d3-a456-426614174000@example.com:443?security=reality&sni=example.com#NoPbk"
        val r1 = parser.parseSingle(missingPbk)
        assertTrue(r1 is ParseResult.Failure)
        assertTrue((r1 as ParseResult.Failure).reason.contains("pbk"))

        val missingSni = "vless://123e4567-e89b-12d3-a456-426614174000@example.com:443?security=reality&pbk=publicKey123#NoSni"
        val r2 = parser.parseSingle(missingSni)
        assertTrue(r2 is ParseResult.Failure)
        assertTrue((r2 as ParseResult.Failure).reason.contains("SNI"))

        val badUuid = "vless://not-a-valid-uuid@example.com:443?security=tls#BadUuid"
        val r3 = parser.parseSingle(badUuid)
        assertTrue(r3 is ParseResult.Failure)
        assertTrue((r3 as ParseResult.Failure).reason.contains("UUID"))
    }

    @Test
    fun parseValidRawXrayJsonAndInjectTunInboundAndDns() {
        val rawJson = """
            {
              "remarks": "🇩🇪 JSON Node",
              "outbounds": [
                {
                  "tag": "custom-out",
                  "protocol": "vless",
                  "settings": {
                    "vnext": [
                      {
                        "address": "de.example.com",
                        "port": 443,
                        "users": [
                          { "id": "123e4567-e89b-12d3-a456-426614174000", "encryption": "none" }
                        ]
                      }
                    ]
                  },
                  "streamSettings": {
                    "network": "tcp",
                    "security": "reality",
                    "realitySettings": {
                      "publicKey": "realPubKeyAbc",
                      "serverName": "example.com",
                      "shortId": "1a2b"
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val res = parser.parseSingle(rawJson, listOf("1.1.1.1", "8.8.4.4"))
        assertTrue(res is ParseResult.Success)
        val cfg = (res as ParseResult.Success).config
        assertTrue(cfg.isRawJson)
        assertEquals(VpnProtocol.VLESS, cfg.protocol)
        assertEquals("de.example.com", cfg.host)
        assertEquals(443, cfg.port)
        assertEquals("REALITY", cfg.securityTag)
        assertEquals("TCP", cfg.transportTag)
        assertEquals("🇩🇪", cfg.countryFlag)

        val compiled = JSONObject(cfg.compiledConfigJson)
        val tunInbound = compiled.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("tun", tunInbound.getString("protocol"))
        assertTrue(tunInbound.getJSONObject("sniffing").getBoolean("routeOnly"))
        assertEquals("1.1.1.1", compiled.getJSONObject("dns").getJSONArray("servers").getString(0))
    }

    @Test
    fun rejectIncompleteOrInvalidRawJson() {
        assertTrue(parser.parseRawJson("{bad json") is ParseResult.Failure)
        assertTrue(parser.parseRawJson("""{"inbounds":[]}""") is ParseResult.Failure)
        assertTrue(parser.parseRawJson("""{"outbounds":[]}""") is ParseResult.Failure)

        val invalidUuidJson = """
            {"outbounds":[{"protocol":"vless","settings":{"vnext":[{"address":"example.com","port":443,"users":[{"id":"short"}]}]}}]}
        """.trimIndent()
        assertTrue(parser.parseRawJson(invalidUuidJson) is ParseResult.Failure)

        val missingRealityKeyJson = """
            {"outbounds":[{"protocol":"vless","settings":{"vnext":[{"address":"example.com","port":443,"users":[{"id":"123e4567-e89b-12d3-a456-426614174000"}]}]},"streamSettings":{"security":"reality","realitySettings":{"serverName":"example.com"}}}]}
        """.trimIndent()
        val realityErr = parser.parseRawJson(missingRealityKeyJson)
        assertTrue(realityErr is ParseResult.Failure)
        assertTrue((realityErr as ParseResult.Failure).reason.contains("publicKey"))
    }

    @Test
    fun extractLinksFromPayloadDetectsRawJsonAndBase64Json() {
        val rawJson = """{"outbounds":[{"protocol":"vless"}]}"""
        assertEquals(listOf(rawJson), parser.extractLinksFromPayload(rawJson))

        val b64Json = Base64.getEncoder().encodeToString(rawJson.toByteArray(Charsets.UTF_8))
        assertEquals(listOf(rawJson), parser.extractLinksFromPayload(b64Json))
    }

    @Test
    fun tunnelHealthCheckerTreatsHttp403AsReachableNotFailure() = runBlocking {
        val checker403 = TunnelHealthChecker { url ->
            ProbeEndpointResult(url = url, httpCode = 403, latencyMs = 142L)
        }
        val report403 = checker403.verifyInTunnelConnectivity(engineRunning = true, fatalTunErrors = 0L)
        assertEquals(TunnelHealthStatus.REACHABLE_HTTP_403, report403.status)
        assertEquals(403, report403.httpCode)
        assertEquals(142L, report403.measuredLatencyMs)
        assertTrue(report403.messageFa.contains("403"))
        assertTrue(report403.messageFa.contains("خرابی تونل نیست"))

        val checker204 = TunnelHealthChecker { url ->
            ProbeEndpointResult(url = url, httpCode = 204, latencyMs = 88L)
        }
        val report204 = checker204.verifyInTunnelConnectivity(engineRunning = true, fatalTunErrors = 0L)
        assertEquals(TunnelHealthStatus.VERIFIED, report204.status)
        assertEquals(88L, report204.measuredLatencyMs)

        val checkerStopped = TunnelHealthChecker { url ->
            ProbeEndpointResult(url = url, httpCode = 204, latencyMs = 50L)
        }
        val reportStopped = checkerStopped.verifyInTunnelConnectivity(engineRunning = false, fatalTunErrors = 1L)
        assertEquals(TunnelHealthStatus.UNREACHABLE_WARNING, reportStopped.status)

        val checkerFail = TunnelHealthChecker { url ->
            ProbeEndpointResult(url = url, error = "SocketTimeoutException")
        }
        val reportFail = checkerFail.verifyInTunnelConnectivity(engineRunning = true, fatalTunErrors = 0L)
        assertEquals(TunnelHealthStatus.UNREACHABLE_WARNING, reportFail.status)
        assertTrue(reportFail.messageFa.contains("SocketTimeoutException"))
    }

    @Test
    fun errorMapperProducesClearPersianDiagnostics() {
        assertTrue(ConnectionErrorMapper.toUserMessage("HTTP 403 Forbidden", isPersian = true).contains("403"))
        assertTrue(ConnectionErrorMapper.toUserMessage("MissingUserId", isPersian = true).contains("UUID"))
        assertTrue(ConnectionErrorMapper.toUserMessage("UnsupportedQueryParameter: foo", isPersian = true).contains("پشتیبانی"))
        assertTrue(ConnectionErrorMapper.toUserMessage("REALITY handshake failed", isPersian = true).contains("pbk"))
        assertTrue(ConnectionErrorMapper.toUserMessage("connection timed out", isPersian = true).contains("Timeout"))
    }

    @Test
    fun parseValidVmessBase64() {
        val json = """{"v":"2","ps":"NL Edge","add":"nl.example.com","port":"8443","id":"123e4567-e89b-12d3-a456-426614174000","net":"ws","tls":"tls","sni":"nl.example.com","path":"/ws"}"""
        val b64 = ConfigParser.encodeBase64(json.toByteArray(Charsets.UTF_8))
        val res = parser.parseSingle("vmess://$b64", listOf("8.8.8.8"))
        assertTrue(res is ParseResult.Success)
        val cfg = (res as ParseResult.Success).config
        assertEquals(VpnProtocol.VMESS, cfg.protocol)
        assertEquals("NL Edge", cfg.name)
        assertEquals("nl.example.com", cfg.host)
        assertEquals(8443, cfg.port)
        assertEquals("TLS", cfg.securityTag)
        assertEquals("WS", cfg.transportTag)
    }

    @Test
    fun rejectMalformedAndUnsupportedConfigs() {
        assertTrue(parser.parseSingle("") is ParseResult.Failure)
        assertTrue(parser.parseSingle("not-a-uri") is ParseResult.Failure)
        assertTrue(parser.parseSingle("ftp://example.com:21") is ParseResult.Failure)
        assertTrue(parser.parseSingle("vless://uuid@example.com:99999#badport") is ParseResult.Failure)
        assertTrue(parser.parseSingle("vmess://not_valid_base64!!!") is ParseResult.Failure)
    }

    @Test
    fun duplicateFingerprintIgnoresRemarkDifferences() {
        val link1 = "trojan://secretpass@tr.example.com:443?sni=tr.example.com#NodeOne"
        val link2 = "trojan://secretpass@tr.example.com:443?sni=tr.example.com#RenamedNode"
        val link3 = "trojan://otherpass@tr.example.com:443?sni=tr.example.com#NodeOne"

        val c1 = (parser.parseSingle(link1) as ParseResult.Success).config
        val c2 = (parser.parseSingle(link2) as ParseResult.Success).config
        val c3 = (parser.parseSingle(link3) as ParseResult.Success).config

        assertEquals(c1.fingerprint, c2.fingerprint)
        assertNotEquals(c1.fingerprint, c3.fingerprint)
    }

    @Test
    fun neverInventsCountryFlagWithoutExplicitCodeOrEmoji() {
        assertNull(CountryFlagHelper.extractFlagIfKnown("My Fast Server 01"))
        assertNull(CountryFlagHelper.extractFlagIfKnown("Alpha Node"))
        assertEquals("🇺🇸", CountryFlagHelper.extractFlagIfKnown("🇺🇸 New York"))
        assertEquals("🇬🇧", CountryFlagHelper.extractFlagIfKnown("[UK] London"))
    }

    @Test
    fun extractLinksFromBase64SubscriptionPayload() {
        val multi = """
            vless://123e4567-e89b-12d3-a456-426614174000@a.example.com:443?security=tls#One
            trojan://pass@b.example.com:443?security=tls#Two
            ignored garbage line
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(multi.toByteArray(Charsets.UTF_8))
        val links = parser.extractLinksFromPayload(encoded)
        assertEquals(2, links.size)
    }

    @Test
    fun subscriptionUrlValidatorBlocksInsecureAndPrivateTargets() {
        assertTrue(ConfigParser.validateSubscriptionUrl("https://sub.example.com/list").isSuccess)
        assertTrue(ConfigParser.validateSubscriptionUrl("http://sub.example.com/list").isFailure)
        assertTrue(ConfigParser.validateSubscriptionUrl("https://127.0.0.1/list").isFailure)
        assertTrue(ConfigParser.validateSubscriptionUrl("https://localhost/list").isFailure)
        assertTrue(ConfigParser.validateSubscriptionUrl("https://192.168.1.1/sub").isFailure)
        assertTrue(ConfigParser.validateSubscriptionUrl("https://169.254.169.254/latest").isFailure)
    }

    @Test
    fun manualDraftValidationWorksForVless() {
        val badUuid = ManualServerDraft(
            name = "Bad",
            protocol = VpnProtocol.VLESS,
            host = "v.example.com",
            port = "443",
            secret = "not-a-uuid"
        )
        assertTrue(parser.buildUriFromManualDraft(badUuid).isFailure)

        val good = badUuid.copy(secret = "123e4567-e89b-12d3-a456-426614174000")
        assertTrue(parser.buildUriFromManualDraft(good).isSuccess)
    }

    @Test
    fun dnsIpValidation() {
        assertTrue(ConfigParser.isValidDnsIp("1.1.1.1"))
        assertTrue(ConfigParser.isValidDnsIp("8.8.4.4"))
        assertTrue(ConfigParser.isValidDnsIp("2606:4700:4700::1111"))
        assertTrue(!ConfigParser.isValidDnsIp("999.1.1.1"))
        assertTrue(!ConfigParser.isValidDnsIp("not-an-ip"))
    }

    @Test
    fun errorMapperSanitizesSecrets() {
        val leaked = "Failed parsing vless://123e4567-e89b-12d3-a456-426614174000@evil.com:443?pbk=supersecret"
        val sanitized = ConnectionErrorMapper.sanitize(leaked)
        assertTrue(!sanitized.contains("supersecret"))
        assertTrue(!sanitized.contains("123e4567-e89b-12d3-a456-426614174000"))

        val jsonLeaked = """{"id":"123e4567-e89b-12d3-a456-426614174000","publicKey":"topSecretPub","password":"pw123"}"""
        val jsonSanitized = ConnectionErrorMapper.sanitize(jsonLeaked)
        assertFalse(jsonSanitized.contains("topSecretPub"))
        assertFalse(jsonSanitized.contains("pw123"))
    }

    @Test
    fun speedAndDurationFormatting() {
        assertEquals("0 B/s", SpeedFormatter.formatSpeed(0))
        assertEquals("2.0 KB/s", SpeedFormatter.formatSpeed(2048))
        assertEquals("1.00 MB/s", SpeedFormatter.formatSpeed(1024L * 1024L))
        assertEquals("01:02:03", SpeedFormatter.formatDuration(3723))
    }

    @Test
    fun liveLogStoreRedactsSecretsAndRespectsBoundsAndPause() {
        com.example.logging.LiveLogStore.clear()
        com.example.logging.LiveLogStore.setPaused(false)

        com.example.logging.LiveLogStore.error(
            "ENGINE",
            "Auth failed for vless://123e4567-e89b-12d3-a456-426614174000@evil.com:443?pbk=secretKey123 password=myPass"
        )
        val logged = com.example.logging.LiveLogStore.entries.value.last()
        assertFalse(logged.message.contains("123e4567-e89b-12d3-a456-426614174000"))
        assertFalse(logged.message.contains("secretKey123"))
        assertFalse(logged.message.contains("myPass"))

        // Pause holds UI snapshot while buffering
        com.example.logging.LiveLogStore.setPaused(true)
        com.example.logging.LiveLogStore.info("VPN", "Buffered while paused")
        assertEquals(1, com.example.logging.LiveLogStore.entries.value.size)
        assertEquals(2, com.example.logging.LiveLogStore.totalCount.value)
        com.example.logging.LiveLogStore.setPaused(false)
        assertEquals(2, com.example.logging.LiveLogStore.entries.value.size)

        // Export text contains header and preserves redaction
        val exported = com.example.logging.LiveLogStore.exportAsText(com.example.logging.LiveLogStore.entries.value)
        assertTrue(exported.contains("KING VPN"))
        assertFalse(exported.contains("myPass"))

        // Bounded ring buffer never exceeds MAX_ENTRIES
        repeat(com.example.logging.LiveLogStore.MAX_ENTRIES + 25) { i ->
            com.example.logging.LiveLogStore.debug("TEST", "entry $i")
        }
        assertEquals(com.example.logging.LiveLogStore.MAX_ENTRIES, com.example.logging.LiveLogStore.entries.value.size)
        com.example.logging.LiveLogStore.clear()
    }

    @Test
    fun allEightThemesExistWithBackwardCompatibleDefault() {
        assertEquals(8, com.example.model.ThemeMode.entries.size)
        assertEquals(com.example.model.ThemeMode.ROYAL_BLUE, com.example.model.ThemeMode.fromId("unknown"))
        assertEquals(com.example.model.ThemeMode.ROYAL_BLUE, com.example.model.ThemeMode.fromId("dark_glass"))
        assertEquals(com.example.model.ThemeMode.ICE_CYAN, com.example.model.ThemeMode.fromId("abyssal_cyan"))
        assertEquals(com.example.model.ThemeMode.PURE_DARK, com.example.model.ThemeMode.fromId("midnight_oled"))
        assertEquals(com.example.model.ThemeMode.GOLDEN_KING, com.example.model.ThemeMode.fromId("golden_king"))
    }
}
