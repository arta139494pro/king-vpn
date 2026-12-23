package com.example.telegram

import com.example.model.VpnProtocol
import com.example.parser.ConfigParser
import com.example.parser.ParseResult
import com.example.parser.ParsedServerConfig

/**
 * Extracts the newest published post from Telegram's public web preview HTML
 * (`https://t.me/s/<channel>`) and parses ALL valid VLESS, VMess, Trojan, and Shadowsocks
 * configurations contained inside that message.
 */
object TelegramConfigExtractor {

    private val SUPPORTED_SCHEMES = setOf(
        VpnProtocol.VLESS,
        VpnProtocol.VMESS,
        VpnProtocol.TROJAN,
        VpnProtocol.SHADOWSOCKS
    )

    private val DATA_POST_REGEX = Regex("""data-post="([^"]+)"""")
    private val TIME_DATETIME_REGEX = Regex("""<time[^>]*datetime="([^"]+)"[^>]*>""")
    private val MSG_TEXT_DIV_OPEN = Regex("""<div[^>]*class="[^"]*\btgme_widget_message_text\b[^"]*"[^>]*>""", RegexOption.IGNORE_CASE)
    private val DIV_TAG_REGEX = Regex("""</?div\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val BREAK_TAG_REGEX = Regex("""<(?:br\s*/?|/p|/pre|/blockquote|/div|/li)>""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val NUMERIC_ENTITY_REGEX = Regex("""&#(\d+);""")
    private val HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")
    private val SCHEME_START_REGEX = Regex("""(?:vless|vmess|trojan|ss)://""", RegexOption.IGNORE_CASE)

    /**
     * Parses Telegram public web preview HTML and returns the newest post found.
     * Selects the highest numeric message id when present, otherwise the last DOM message.
     */
    fun parseLatestChannelPost(html: String): TelegramChannelPost {
        if (html.isBlank()) {
            throw TelegramFetchException(
                userMessageFa = "پاسخ دریافتی از تلگرام خالی است.",
                userMessageEn = "Received empty response from Telegram."
            )
        }

        val lower = html.lowercase()
        if (lower.contains("tgme_page_title") && !lower.contains("tgme_widget_message")) {
            // Public channel exists or placeholder page without web-preview messages
            if (lower.contains("if you have <strong>telegram</strong>") || lower.contains("no posts yet")) {
                throw TelegramFetchException(
                    userMessageFa = "کانال تلگرام @${TelegramChannelFetcher.CHANNEL_USERNAME} در دسترس نیست یا پیش‌نمایش عمومی ندارد.",
                    userMessageEn = "Channel @${TelegramChannelFetcher.CHANNEL_USERNAME} is unavailable or has no public preview posts."
                )
            }
        }

        // Split HTML into message chunks starting at each data-post attribute
        val postMatches = DATA_POST_REGEX.findAll(html).toList()
        if (postMatches.isEmpty()) {
            throw TelegramFetchException(
                userMessageFa = "هیچ پستی در کانال @${TelegramChannelFetcher.CHANNEL_USERNAME} یافت نشد. ممکن است کانال خصوصی یا موقتاً غیرقابل دسترس باشد.",
                userMessageEn = "No posts found in @${TelegramChannelFetcher.CHANNEL_USERNAME}. The channel may be private or temporarily unavailable."
            )
        }

        data class RawPost(val id: String, val numericId: Long?, val chunk: String)

        val rawPosts = postMatches.mapIndexed { idx, match ->
            val start = match.range.first
            val end = if (idx + 1 < postMatches.size) postMatches[idx + 1].range.first else html.length
            val postId = match.groupValues[1]
            val numericId = postId.substringAfterLast('/').toLongOrNull()
            RawPost(id = postId, numericId = numericId, chunk = html.substring(start, end))
        }

        val newestPost = if (rawPosts.any { it.numericId != null }) {
            rawPosts.maxByOrNull { it.numericId ?: Long.MIN_VALUE }!!
        } else {
            rawPosts.last()
        }

        val publishedAt = TIME_DATETIME_REGEX.find(newestPost.chunk)?.groupValues?.getOrNull(1)
        val rawInnerHtml = extractMessageTextInnerHtml(newestPost.chunk)
        val plainText = rawInnerHtml?.let { htmlToPlainText(it) }.orEmpty().trim()

        return TelegramChannelPost(
            postId = newestPost.id,
            publishedAt = publishedAt,
            messageText = plainText
        )
    }

    /**
     * Extracts ALL candidate VPN configuration links from a Telegram message body,
     * handling links separated by newlines, spaces, code blocks, backticks, or ordinary text.
     * Never stops after the first link and never merges adjacent links together.
     */
    fun extractAllConfigLinks(messageText: String): List<String> {
        if (messageText.isBlank()) return emptyList()

        val matches = SCHEME_START_REGEX.findAll(messageText).toList()
        if (matches.isEmpty()) return emptyList()

        val results = mutableListOf<String>()
        for (i in matches.indices) {
            val start = matches[i].range.first
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else messageText.length
            val rawSlice = messageText.substring(start, end)
            val cleaned = cleanExtractedCandidate(rawSlice)
            if (cleaned.isNotEmpty()) {
                results.add(cleaned)
            }
        }
        return results
    }

    /**
     * Parses, validates, and deduplicates all supported configs from a Telegram message using
     * the existing [ConfigParser]. Never fabricates fields or drops valid configs due to one bad link.
     */
    fun parseConfigsFromPost(
        post: TelegramChannelPost,
        parser: ConfigParser,
        dnsServers: List<String>
    ): TelegramFetchResult {
        if (post.messageText.isBlank()) {
            throw TelegramFetchException(
                userMessageFa = "آخرین پست کانال @${TelegramChannelFetcher.CHANNEL_USERNAME} خالی است و متنی ندارد.",
                userMessageEn = "The newest post in @${TelegramChannelFetcher.CHANNEL_USERNAME} is empty."
            )
        }

        val candidates = extractAllConfigLinks(post.messageText)
        if (candidates.isEmpty()) {
            throw TelegramFetchException(
                userMessageFa = "هیچ کانفیگ معتبری (VLESS، VMess، Trojan یا Shadowsocks) در آخرین پست کانال یافت نشد.",
                userMessageEn = "No valid VLESS, VMess, Trojan, or Shadowsocks configurations were found in the newest post."
            )
        }

        val uniqueConfigs = mutableListOf<ParsedServerConfig>()
        val seenFingerprints = mutableSetOf<String>()
        var duplicatesInPost = 0
        var invalidCount = 0

        for (candidate in candidates) {
            when (val result = parser.parseSingle(candidate, dnsServers)) {
                is ParseResult.Success -> {
                    val cfg = result.config
                    if (cfg.protocol !in SUPPORTED_SCHEMES) {
                        invalidCount++
                        continue
                    }
                    if (!seenFingerprints.add(cfg.fingerprint)) {
                        duplicatesInPost++
                        continue
                    }
                    // Guarantee display name is never a raw configuration URL
                    val safeDisplayName = if (cfg.name.isBlank() || cfg.name.contains("://")) {
                        "${cfg.protocol.displayName} ${cfg.host}:${cfg.port}"
                    } else {
                        cfg.name
                    }
                    uniqueConfigs.add(cfg.copy(name = safeDisplayName))
                }
                is ParseResult.Failure -> {
                    invalidCount++
                }
            }
        }

        if (uniqueConfigs.isEmpty()) {
            throw TelegramFetchException(
                userMessageFa = "لینک‌هایی در پست یافت شد اما هیچ‌کدام معتبر نبودند ($invalidCount لینک نامعتبر).",
                userMessageEn = "Links were found in the post, but none were valid ($invalidCount invalid)."
            )
        }

        return TelegramFetchResult(
            postId = post.postId,
            publishedAt = post.publishedAt,
            configs = uniqueConfigs,
            duplicateInPostCount = duplicatesInPost,
            invalidLinkCount = invalidCount
        )
    }

    private fun extractMessageTextInnerHtml(postChunk: String): String? {
        val openMatch = MSG_TEXT_DIV_OPEN.find(postChunk) ?: return null
        val contentStart = openMatch.range.last + 1
        var depth = 1

        for (tag in DIV_TAG_REGEX.findAll(postChunk, startIndex = contentStart)) {
            if (tag.value.startsWith("</")) {
                depth--
                if (depth == 0) {
                    return postChunk.substring(contentStart, tag.range.first)
                }
            } else if (!tag.value.endsWith("/>")) {
                depth++
            }
        }
        return postChunk.substring(contentStart)
    }

    internal fun htmlToPlainText(rawHtml: String): String {
        val withNewlines = BREAK_TAG_REGEX.replace(rawHtml, "\n")
        val withoutTags = HTML_TAG_REGEX.replace(withNewlines, "")
        return decodeHtmlEntities(withoutTags)
    }

    internal fun decodeHtmlEntities(text: String): String {
        var result = text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        result = NUMERIC_ENTITY_REGEX.replace(result) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        result = HEX_ENTITY_REGEX.replace(result) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        return result
    }

    private fun cleanExtractedCandidate(slice: String): String {
        val firstLine = slice
            .replace('\r', '\n')
            .substringBefore('\n')
            .substringBefore('`')
            .substringBefore('<')
            .trim()

        if (firstLine.isEmpty()) return ""

        val scheme = firstLine.substringBefore("://").lowercase()
        val cleaned = if (scheme == "vmess") {
            // VMess Base64 payload never contains whitespace or surrounding prose
            firstLine.takeWhile { !it.isWhitespace() && it != '"' && it != '\'' && it != ')' && it != ']' }
        } else {
            // For VLESS / Trojan / Shadowsocks: keep `#fragment` if present, stop before quotes/brackets
            val hashIdx = firstLine.indexOf('#')
            if (hashIdx >= 0) {
                val beforeHash = firstLine.substring(0, hashIdx)
                val base = beforeHash.takeWhile { !it.isWhitespace() && it != '"' && it != '\'' && it != ')' && it != ']' }
                if (base.length < hashIdx) {
                    // Whitespace or delimiter appeared before '#'; treat '#' as trailing prose/hashtag
                    base.trimEnd('.', ',', ';')
                } else {
                    val remark = firstLine.substring(hashIdx + 1)
                        .substringBefore('"')
                        .substringBefore('\'')
                        .substringBefore("  ")
                        .trimEnd('.', ',', ';', ')', ']', ' ')
                    if (base.isEmpty()) "" else "$base#$remark"
                }
            } else {
                firstLine.takeWhile { !it.isWhitespace() && it != '"' && it != '\'' && it != ')' && it != ']' }
                    .trimEnd('.', ',', ';')
            }
        }
        return cleaned.trim()
    }
}
