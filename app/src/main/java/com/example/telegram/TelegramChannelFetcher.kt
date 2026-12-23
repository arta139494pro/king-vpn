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

    suspend fun fetchLatestConfigs(
        channelUsername: String = CHANNEL_USERNAME,
        dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8")
    ): TelegramFetchResult = withContext(Dispatchers.IO) {
        val cleanChannel = channelUsername.trim().removePrefix("@")
        if (cleanChannel.isEmpty() || !CHANNEL_NAME_REGEX.matches(cleanChannel)) {
            throw TelegramFetchException(
                userMessageFa = "نام کانال تلگرام نامعتبر است.",
                userMessageEn = "Invalid Telegram channel username."
            )
        }

        val url = "https://t.me/s/$cleanChannel"
        LiveLogStore.network("TELEGRAM", "Fetching latest post from @$cleanChannel")

        val html = try {
            if (htmlLoader != null) {
                htmlLoader.invoke(url)
            } else {
                executeCancellableGet(url)
            }
        } catch (ex: TelegramFetchException) {
            LiveLogStore.error("TELEGRAM", ex.userMessageEn, hint = ex.userMessageFa)
            throw ex
        } catch (ex: SocketTimeoutException) {
            val err = TelegramFetchException(
                userMessageFa = "زمان اتصال به تلگرام به پایان رسید (Timeout). وضعیت اینترنت یا دسترسی به t.me را بررسی کنید.",
                userMessageEn = "Telegram request timed out.",
                cause = ex
            )
            LiveLogStore.error("TELEGRAM", err.userMessageEn, hint = err.userMessageFa)
            throw err
        } catch (ex: UnknownHostException) {
            val err = TelegramFetchException(
                userMessageFa = "دسترسی به سرور تلگرام (t.me) امکان‌پذیر نیست. اتصال اینترنت یا DNS را بررسی کنید.",
                userMessageEn = "Unable to resolve Telegram host (t.me).",
                cause = ex
            )
            LiveLogStore.error("TELEGRAM", err.userMessageEn, hint = err.userMessageFa)
            throw err
        } catch (ex: IOException) {
            val err = TelegramFetchException(
                userMessageFa = "خطا در ارتباط با تلگرام: ${ex.message ?: "خطای شبکه"}",
                userMessageEn = "Telegram network error: ${ex.message ?: ex.javaClass.simpleName}",
                cause = ex
            )
            LiveLogStore.error("TELEGRAM", err.userMessageEn, hint = err.userMessageFa)
            throw err
        }

        val post = try {
            TelegramConfigExtractor.parseLatestChannelPost(html)
        } catch (ex: TelegramFetchException) {
            LiveLogStore.warn("TELEGRAM", ex.userMessageEn, hint = ex.userMessageFa)
            throw ex
        }

        val result = try {
            TelegramConfigExtractor.parseConfigsFromPost(post, parser, dnsServers)
        } catch (ex: TelegramFetchException) {
            LiveLogStore.warn("TELEGRAM", ex.userMessageEn, hint = ex.userMessageFa)
            throw ex
        }

        LiveLogStore.info(
            "TELEGRAM",
            "Extracted ${result.configs.size} valid config(s) from post ${result.postId ?: "latest"}" +
                if (result.invalidLinkCount > 0) " (${result.invalidLinkCount} invalid skipped)" else ""
        )
        result
    }

    private suspend fun executeCancellableGet(url: String): String =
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
                                    userMessageFa = "کانال تلگرام @${CHANNEL_USERNAME} یافت نشد (HTTP 404).",
                                    userMessageEn = "Telegram channel not found (HTTP 404)."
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
        private val CHANNEL_NAME_REGEX = Regex("""^[A-Za-z0-9_]{4,32}$""")
    }
}
