package com.example

import com.example.model.VpnProtocol
import com.example.parser.CompiledProfile
import com.example.parser.ConfigEngineCompiler
import com.example.parser.ConfigParser
import com.example.telegram.TelegramChannelFetcher
import com.example.telegram.TelegramConfigExtractor
import com.example.telegram.TelegramFetchException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TelegramConfigFetcherTest {

    private val stubCompiler = object : ConfigEngineCompiler {
        override fun compile(
            rawUrl: String,
            protocol: VpnProtocol,
            name: String,
            dnsServers: List<String>
        ): CompiledProfile {
            return CompiledProfile(
                name = name.ifBlank { "${protocol.displayName} Test" },
                serverAddress = "example.com",
                configJson = """{"dns":{"servers":${dnsServers.joinToString(",", "[", "]") { "\"$it\"" }}},"outbounds":[{"tag":"proxy"}]}"""
            )
        }
    }

    private val parser = ConfigParser(stubCompiler)

    private val validVless =
        "vless://123e4567-e89b-12d3-a456-426614174000@de.example.com:443?encryption=none&amp;security=reality&amp;sni=example.com&amp;pbk=abc123&amp;type=tcp#DE_Reality"
    private val validVmessJson =
        """{"v":"2","ps":"NL VMess","add":"nl.example.com","port":"8443","id":"123e4567-e89b-12d3-a456-426614174000","net":"ws","tls":"tls","sni":"nl.example.com","path":"/ws"}"""
    private val validVmess = "vmess://${ConfigParser.encodeBase64(validVmessJson.toByteArray(Charsets.UTF_8))}"
    private val validTrojan =
        "trojan://secretpass@tr.example.com:443?security=tls&amp;sni=tr.example.com#TR_Node"
    private val validSsCreds = ConfigParser.encodeBase64("aes-256-gcm:strongpass".toByteArray(Charsets.UTF_8))
    private val validSs = "ss://$validSsCreds@ss.example.com:8388#SS_Fast"

    @Test
    fun parseLatestChannelPostSelectsHighestNumericIdAndDecodesEntities() {
        val html = """
            <html><body>
            <div class="tgme_widget_message_wrap" data-post="ConfingV2RaayNG/101">
              <div class="tgme_widget_message_text"><div>Older post</div></div>
              <time datetime="2026-12-20T10:00:00+00:00">10:00</time>
            </div>
            <div class="tgme_widget_message_wrap" data-post="ConfingV2RaayNG/105">
              <div class="tgme_widget_message_text">
                <div>کانفیگ جدید &amp; سریع</div>
                <pre><code>$validVless</code></pre><br/>
                <p>Copy &lt;ready&gt; &#39;ok&#39;</p>
              </div>
              <time datetime="2026-12-21T12:30:00+00:00">12:30</time>
            </div>
            <div class="tgme_widget_message_wrap" data-post="ConfingV2RaayNG/102">
              <div class="tgme_widget_message_text">Out-of-order older post</div>
              <time datetime="2026-12-20T11:00:00+00:00">11:00</time>
            </div>
            </body></html>
        """.trimIndent()

        val post = TelegramConfigExtractor.parseLatestChannelPost(html)
        assertEquals("ConfingV2RaayNG/105", post.postId)
        assertEquals("2026-12-21T12:30:00+00:00", post.publishedAt)
        assertTrue(post.messageText.contains("کانفیگ جدید & سریع"))
        assertTrue(post.messageText.contains("Copy <ready> 'ok'"))
        assertTrue(post.messageText.contains("security=reality&sni=example.com"))
    }

    @Test
    fun extractsAllFourProtocolsSeparatedByNewlinesSpacesProseAndCodeBlocks() = runBlocking {
        val html = """
            <html><body>
            <div class="tgme_widget_message_wrap" data-post="ConfingV2RaayNG/210">
              <div class="tgme_widget_message_text">
                سرورهای امروز:<br/>
                <pre><code>$validVless</code></pre>
                در ادامه لینک بعدی را ببینید: $validVmess $validTrojan
                <div><code>$validSs</code></div>
                #v2ray #free
              </div>
              <time datetime="2026-12-22T08:00:00+00:00">08:00</time>
            </div>
            </body></html>
        """.trimIndent()

        val fetcher = TelegramChannelFetcher(parser) { html }
        val result = fetcher.fetchLatestConfigs(dnsServers = listOf("1.1.1.1"))

        assertEquals("ConfingV2RaayNG/210", result.postId)
        assertEquals(4, result.configs.size)
        assertEquals(0, result.duplicateInPostCount)
        assertEquals(0, result.invalidLinkCount)

        val protocols = result.configs.map { it.protocol }.toSet()
        assertEquals(
            setOf(VpnProtocol.VLESS, VpnProtocol.VMESS, VpnProtocol.TROJAN, VpnProtocol.SHADOWSOCKS),
            protocols
        )
        // Ensure display names are never raw URLs
        result.configs.forEach { cfg ->
            assertFalse("Display name must not be raw URL: ${cfg.name}", cfg.name.contains("://"))
        }
    }

    @Test
    fun keepsValidConfigsWhenInvalidLinksAndDuplicatesArePresent() = runBlocking {
        val duplicateVlessDifferentRemark =
            "vless://123e4567-e89b-12d3-a456-426614174000@de.example.com:443?encryption=none&amp;security=reality&amp;sni=example.com&amp;pbk=abc123&amp;type=tcp#RenamedCopy"
        val invalidRealityMissingPbk =
            "vless://123e4567-e89b-12d3-a456-426614174000@bad.example.com:443?security=reality&amp;sni=example.com#Broken"
        val html = """
            <html><body>
            <div class="tgme_widget_message_wrap" data-post="ConfingV2RaayNG/300">
              <div class="tgme_widget_message_text">
                $validVless<br/>
                $duplicateVlessDifferentRemark<br/>
                $invalidRealityMissingPbk<br/>
                $validTrojan
              </div>
            </div>
            </body></html>
        """.trimIndent()

        val fetcher = TelegramChannelFetcher(parser) { html }
        val result = fetcher.fetchLatestConfigs()

        assertEquals(2, result.configs.size)
        assertEquals(1, result.duplicateInPostCount)
        assertEquals(1, result.invalidLinkCount)
    }

    @Test
    fun trailingHashtagAfterWhitespaceIsNotAttachedToLinkWithoutFragment() {
        val text = "trojan://secretpass@tr.example.com:443?security=tls&sni=tr.example.com #ConfingV2RaayNG"
        val extracted = TelegramConfigExtractor.extractAllConfigLinks(text)
        assertEquals(1, extracted.size)
        assertFalse(extracted.first().contains("#ConfingV2RaayNG"))

        val withFragmentAndHashtag = "\u200Btrojan://secretpass@tr.example.com:443?security=tls&sni=tr.example.com#TR_Node #ConfingV2RaayNG"
        val extracted2 = TelegramConfigExtractor.extractAllConfigLinks(withFragmentAndHashtag)
        assertEquals(1, extracted2.size)
        assertTrue(extracted2.first().startsWith("trojan://"))
        assertTrue(extracted2.first().contains("#TR_Node"))
        assertFalse(extracted2.first().contains("#ConfingV2RaayNG"))
    }

    @Test
    fun refreshReturnsUnchangedWhenPostIdAndContentMatch() = runBlocking {
        val html = """<div data-post="ConfingV2RaayNG/500"><div class="tgme_widget_message_text">$validTrojan</div></div>"""
        val fetcher = TelegramChannelFetcher(parser) { html }

        val first = fetcher.fetchLatestConfigs(isRefresh = false)
        assertFalse(first.isUnchanged)
        assertEquals(1, first.configs.size)

        val second = fetcher.fetchLatestConfigs(isRefresh = true)
        assertTrue(second.isUnchanged)
        assertTrue(second.configs.isEmpty())
    }

    @Test
    fun handlesErrorStatesGracefully() = runBlocking {
        suspend fun expectFetchError(loader: suspend (String) -> String): TelegramFetchException {
            val fetcher = TelegramChannelFetcher(parser, loader)
            return try {
                fetcher.fetchLatestConfigs()
                fail("Expected TelegramFetchException")
                throw AssertionError("unreachable")
            } catch (ex: TelegramFetchException) {
                ex
            }
        }

        // Blank HTML
        assertTrue(expectFetchError { "   " }.userMessageEn.contains("empty", ignoreCase = true))

        // Channel unavailable / no posts
        val unavailableHtml = """<html><body><div class="tgme_page_title">No posts yet</div></body></html>"""
        assertTrue(expectFetchError { unavailableHtml }.userMessageEn.contains("unavailable", ignoreCase = true))

        // Empty post text
        val emptyPostHtml = """<div data-post="ConfingV2RaayNG/99"><div class="tgme_widget_message_text">   </div></div>"""
        assertTrue(expectFetchError { emptyPostHtml }.userMessageEn.contains("No valid VPN configurations", ignoreCase = true))

        // Post without any valid VPN links
        val noLinksHtml = """<div data-post="ConfingV2RaayNG/100"><div class="tgme_widget_message_text">سلام دوستان</div></div>"""
        assertTrue(expectFetchError { noLinksHtml }.userMessageEn.contains("No valid VPN configurations", ignoreCase = true))

        // Post with only invalid links
        val onlyInvalidHtml = """<div data-post="ConfingV2RaayNG/101"><div class="tgme_widget_message_text">vless://bad-uuid@host.com:99999#Bad</div></div>"""
        assertTrue(expectFetchError { onlyInvalidHtml }.userMessageEn.contains("none were valid", ignoreCase = true))

        // Timeout
        assertTrue(expectFetchError { throw SocketTimeoutException("read timeout") }.userMessageEn.contains("timed out", ignoreCase = true))

        // DNS failure
        assertTrue(expectFetchError { throw UnknownHostException("t.me") }.userMessageEn.contains("resolve", ignoreCase = true))

        // Generic IO failure
        assertTrue(expectFetchError { throw IOException("connection reset") }.userMessageEn.contains("connection reset", ignoreCase = true))
    }

    @Test
    fun searchesBackwardsSkippingAnnouncementsEmptyAndInvalidPostsAndPicksNewestValid() = runBlocking {
        val html = """
            <html><body>
            <div data-post="ConfingV2RaayNG/100">
              <div class="tgme_widget_message_text">$validSs</div>
            </div>
            <div data-post="ConfingV2RaayNG/102">
              <div class="tgme_widget_message_text">$validVless<br/>$validTrojan</div>
            </div>
            <div data-post="ConfingV2RaayNG/103">
              <div class="tgme_widget_message_text">ssr://invalid-legacy-link<br/>tuic://unsupported@host:443#TUIC</div>
            </div>
            <div data-post="ConfingV2RaayNG/104">
              <div class="tgme_widget_message_text">vless://not-a-uuid@bad.example.com:443?security=reality#Broken</div>
            </div>
            <div data-post="ConfingV2RaayNG/105">
              <div class="tgme_widget_message_text">   </div>
            </div>
            <div data-post="ConfingV2RaayNG/106">
              <div class="tgme_widget_message_text">اطلاعیه مهم: امشب سرورها بروزرسانی می‌شوند!</div>
            </div>
            </body></html>
        """.trimIndent()

        val fetcher = TelegramChannelFetcher(parser) { html }
        val result = fetcher.fetchLatestConfigs()

        // Must skip 106 (announcement), 105 (empty), 104 (invalid VLESS), 103 (unsupported SSR/TUIC)
        // and pick 102 — NOT older post 100
        assertEquals("ConfingV2RaayNG/102", result.postId)
        assertEquals(2, result.configs.size)
        assertEquals(setOf(VpnProtocol.VLESS, VpnProtocol.TROJAN), result.configs.map { it.protocol }.toSet())
    }

    @Test
    fun paginatesBackwardsWithBeforeParameterWhenLatestPageHasNoValidConfigs() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        val page1 = """
            <html><body>
            <div data-post="ConfingV2RaayNG/201"><div class="tgme_widget_message_text">سلام دوستان</div></div>
            <div data-post="ConfingV2RaayNG/202"><div class="tgme_widget_message_text">کانال ما را به دوستان خود معرفی کنید</div></div>
            </body></html>
        """.trimIndent()
        val page2 = """
            <html><body>
            <div data-post="ConfingV2RaayNG/199"><div class="tgme_widget_message_text">$validSs</div></div>
            <div data-post="ConfingV2RaayNG/200"><div class="tgme_widget_message_text">hy2://pw@hy.example.com:443?sni=hy.example.com#HY2_Node</div></div>
            </body></html>
        """.trimIndent()

        val fetcher = TelegramChannelFetcher(parser) { url ->
            requestedUrls.add(url)
            if (url.contains("before=201")) page2 else page1
        }

        val result = fetcher.fetchLatestConfigs()
        assertEquals(2, requestedUrls.size)
        assertEquals("https://t.me/s/ConfingV2RaayNG", requestedUrls[0])
        assertEquals("https://t.me/s/ConfingV2RaayNG?before=201", requestedUrls[1])
        assertEquals("ConfingV2RaayNG/200", result.postId)
        assertEquals(1, result.configs.size)
        assertEquals(VpnProtocol.HYSTERIA2, result.configs.first().protocol)
    }

    @Test
    fun detectsExtendedVpnPrefixesWithoutMergingAdjacentLinks() {
        val text = "ssr://legacy ssr_end tuic://u:p@t.example.com:443#T hy2://pw@h.example.com:443#H wireguard://priv@w.example.com:51820#WG socks5://u:p@s.example.com:1080#S"
        val links = TelegramConfigExtractor.extractAllConfigLinks(text)
        assertEquals(5, links.size)
        assertTrue(links[0].startsWith("ssr://"))
        assertTrue(links[1].startsWith("tuic://"))
        assertTrue(links[2].startsWith("hy2://"))
        assertTrue(links[3].startsWith("wireguard://"))
        assertTrue(links[4].startsWith("socks5://"))
    }
}
