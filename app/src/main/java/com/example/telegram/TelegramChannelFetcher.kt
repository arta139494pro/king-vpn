package com.example.telegram

import com.example.logging.LiveLogStore
import com.example.parser.ConfigParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Fetches the newest published message from the public Telegram channel `@ConfingV2RaayNG`
 * using Telegram's official public web preview endpoint (`https://t.me/s/ConfingV2RaayNG`).
 *
 * No Telegram API credentials or bot tokens are stored in the APK.
 * Reuses the project's existing OkHttp dependency and cancels cleanly with coroutine lifecycle.
 */
class TelegramChannelFetcher(
    private val parser: ConfigParser,
    private val htmlLoader: (suspend (String) -> String)? = null
) {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var lastPostId: String? = null

    @Volatile
    private var lastMessageHash: Int = 0

    suspend fun fetchLatestConfigs(
        channelUsername: String = CHANNEL_USERNAME,
        dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8"),
        isRefresh: Boolean = false
    ): TelegramFetchResult = withContext(Dispatchers.IO) {
        val cleanChannel = channelUsername.trim().removePrefix("@")
        if (cleanChannel.isEmpty() || !CHANNEL_NAME_REGEX.matches(cleanChannel)) {
            throw TelegramFetchException(
                userMessageFa = "نام کانال تلگرام نامعتبر است.",
                userMessageEn = "Invalid Telegram channel username."
            )
        }

        var nextUrl: String? = "https://t.me/s/$cleanChannel"
        var lastBeforeId: Long? = null
        var pagesScanned = 0
        var messagesScanned = 0
        var totalRejectedLinks = 0
        var foundPost: TelegramChannelPost? = null
        var foundResult: TelegramFetchResult? = null
        val seenPostIds = mutableSetOf<String>()

        LiveLogStore.network("TELEGRAM", "Searching backwards from latest posts in @$cleanChannel")

        while (nextUrl != null && pagesScanned < MAX_BACKWARD_PAGES && foundResult == null) {
            val currentUrl = nextUrl
            val html = try {
                if (htmlLoader != null) {
                    htmlLoader.invoke(currentUrl)
                } else {
                    executeCancellableGet(currentUrl, cleanChannel)
                }
            } catch (ex: TelegramFetchException) {
                if (pagesScanned == 0) {
                    LiveLogStore.error("TELEGRAM", ex.userMessageEn, hint = ex.userMessageFa)
                    throw ex
                }
                // Stop pagination cleanly if an older page fails
                LiveLogStore.warn("TELEGRAM", "Stopped backwards scan at page ${pagesScanned + 1}: ${ex.userMessageEn}")
                break
            } catch (ex: SocketTimeoutException) {
                if (pagesScanned > 0) break
                val err = TelegramFetchException(
                    userMessageFa = "زمان اتصال به تلگرام به پایان رسید (Timeout). وضعیت اینترنت یا دسترسی به t.me را بررسی کنید.",
                    userMessageEn = "Telegram request timed out.",
                    cause = ex
                )
                LiveLogStore.error("TELEGRAM", err.userMessageEn, hint = err.userMessageFa)
                throw err
            } catch (ex: UnknownHostException) {
                if (pagesScanned > 0) break
                val err = TelegramFetchException(
                    userMessageFa = "دسترسی به سرور تلگرام (t.me) امکان‌پذیر نیست. اتصال اینترنت یا DNS را بررسی کنید.",
                    userMessageEn = "Unable to resolve Telegram host (t.me).",
                    cause = ex
                )
                LiveLogStore.error("TELEGRAM", err.userMessageEn, hint = err.userMessageFa)
                throw err
            } catch (ex: IOException) {
                if (pagesScanned > 0) break
                val err = TelegramFetchException(
                    userMessageFa = "خطا در ارتباط با تلگرام: ${ex.message ?: "خطای شبکه"}",
                    userMessageEn = "Telegram network error: ${ex.message ?: ex.javaClass.simpleName}",
                    cause = ex
                )
                LiveLogStore.error("TELEGRAM", err.userMessageEn, hint = err.userMessageFa)
                throw err
            }

            val page = try {
                TelegramConfigExtractor.parseChannelPostsNewestFirst(html)
            } catch (ex: TelegramFetchException) {
                if (pagesScanned == 0) {
                    LiveLogStore.warn("TELEGRAM", ex.userMessageEn, hint = ex.userMessageFa)
                    throw ex
                }
                break
            }

            pagesScanned++
            val unseenPosts = page.postsNewestFirst.filter { post ->
                val key = post.postId ?: "${pagesScanned}:${post.publishedAt}:${post.messageText.hashCode()}"
                seenPostIds.add(key)
            }
            if (unseenPosts.isEmpty()) break

            messagesScanned += unseenPosts.size
            for (post in unseenPosts) {
                val candidates = TelegramConfigExtractor.extractAllConfigLinks(post.messageText)
                val parsed = TelegramConfigExtractor.tryParseConfigsFromPost(post, parser, dnsServers)
                if (parsed != null && parsed.configs.isNotEmpty()) {
                    foundPost = post
                    foundResult = parsed
                    break
                } else {
                    totalRejectedLinks += candidates.size
                }
            }

            if (foundResult == null) {
                val oldestId = page.oldestNumericId
                if (oldestId != null && (lastBeforeId == null || oldestId < lastBeforeId)) {
                    lastBeforeId = oldestId
                    nextUrl = "https://t.me/s/$cleanChannel?before=$oldestId"
                } else {
                    nextUrl = null
                }
            }
        }

        if (foundPost == null || foundResult == null) {
            val err = if (totalRejectedLinks > 0) {
                TelegramFetchException(
                    userMessageFa = "در $messagesScanned پیام اخیر کانال @$cleanChannel هیچ کانفیگ معتبر و پشتیبانی‌شده‌ای یافت نشد ($totalRejectedLinks لینک نامعتبر یا پشتیبانی‌نشده رد شد).",
                    userMessageEn = "Links were found in the last $messagesScanned posts of @$cleanChannel, but none were valid or supported ($totalRejectedLinks invalid/unsupported)."
                )
            } else {
                TelegramFetchException(
                    userMessageFa = "هیچ پیام دارای کانفیگ معتبری در $messagesScanned پیام اخیر کانال @$cleanChannel یافت نشد.",
                    userMessageEn = "No valid VPN configurations were found in the last $messagesScanned posts of @$cleanChannel."
                )
            }
            LiveLogStore.warn("TELEGRAM", err.userMessageEn, hint = err.userMessageFa)
            throw err
        }

        val messageHash = foundPost.messageText.hashCode()
        if (isRefresh && lastPostId != null && lastPostId == foundPost.postId && lastMessageHash == messageHash) {
            LiveLogStore.info("TELEGRAM", "Newest valid config post in @$cleanChannel is unchanged (${foundPost.postId})")
            return@withContext TelegramFetchResult(
                postId = foundPost.postId,
                publishedAt = foundPost.publishedAt,
                configs = emptyList(),
                duplicateInPostCount = 0,
                invalidLinkCount = 0,
                isUnchanged = true
            )
        }

        lastPostId = foundPost.postId
        lastMessageHash = messageHash

        val skippedCount = (messagesScanned - 1).coerceAtLeast(0)
        LiveLogStore.info(
            "TELEGRAM",
            "Extracted ${foundResult.configs.size} valid config(s) from post ${foundResult.postId ?: "latest"}" +
                (if (skippedCount > 0) " (skipped $skippedCount newer non-config message(s))" else "") +
                (if (foundResult.invalidLinkCount > 0) " (${foundResult.invalidLinkCount} invalid skipped)" else "")
        )
        foundResult
    }

    private suspend fun executeCancellableGet(url: String, channelUsername: String): String =
        suspendCancellableCoroutine { cont ->
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml")
                .build()

            val call = httpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }

            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isCancelled) return
                    cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            val err = when (res.code) {
                                401, 403 -> TelegramFetchException(
                                    userMessageFa = "دسترسی به تلگرام رد شد (HTTP ${res.code}). ممکن است شبکه شما یا تلگرام این درخواست را محدود کرده باشد.",
                                    userMessageEn = "Telegram access denied (HTTP ${res.code})."
                                )
                                404 -> TelegramFetchException(
                                    userMessageFa = "کانال تلگرام @$channelUsername یافت نشد (HTTP 404).",
                                    userMessageEn = "Telegram channel @$channelUsername not found (HTTP 404)."
                                )
                                429 -> TelegramFetchException(
                                    userMessageFa = "تعداد درخواست‌ها به تلگرام بیش از حد مجاز است (HTTP 429). کمی بعد دوباره تلاش کنید.",
                                    userMessageEn = "Telegram rate limit reached (HTTP 429). Please retry shortly."
                                )
                                in 500..599 -> TelegramFetchException(
                                    userMessageFa = "سرور تلگرام موقتاً با خطا مواجه شد (HTTP ${res.code}). چند لحظه دیگر دوباره تلاش کنید.",
                                    userMessageEn = "Telegram server error (HTTP ${res.code})."
                                )
                                else -> TelegramFetchException(
                                    userMessageFa = "پاسخ ناموفق از تلگرام (HTTP ${res.code}).",
                                    userMessageEn = "Unexpected Telegram HTTP status: ${res.code}."
                                )
                            }
                            if (!cont.isCancelled) cont.resumeWithException(err)
                            return
                        }

                        val bodyBytes = try {
                            res.body?.bytes()
                        } catch (ex: IOException) {
                            if (!cont.isCancelled) cont.resumeWithException(ex)
                            return
                        }

                        if (bodyBytes == null || bodyBytes.isEmpty()) {
                            if (!cont.isCancelled) {
                                cont.resumeWithException(
                                    TelegramFetchException(
                                        userMessageFa = "پاسخ دریافتی از کانال تلگرام خالی است.",
                                        userMessageEn = "Empty response body from Telegram."
                                    )
                                )
                            }
                            return
                        }

                        if (bodyBytes.size > MAX_HTML_BYTES) {
                            if (!cont.isCancelled) {
                                cont.resumeWithException(
                                    TelegramFetchException(
                                        userMessageFa = "حجم پاسخ کانال بیش از حد مجاز است.",
                                        userMessageEn = "Telegram response exceeded size limit."
                                    )
                                )
                            }
                            return
                        }

                        if (!cont.isCancelled) {
                            cont.resume(String(bodyBytes, Charsets.UTF_8))
                        }
                    }
                }
            })
        }

    companion object {
        const val CHANNEL_USERNAME = "ConfingV2RaayNG"
        private const val MAX_HTML_BYTES = 4 * 1024 * 1024
        private const val MAX_BACKWARD_PAGES = 10
        private val CHANNEL_NAME_REGEX = Regex("""^[A-Za-z0-9_]{4,32}$""")
    }
}
