package com.example.telegram

import com.example.parser.ParsedServerConfig

data class TelegramChannelPost(
    val postId: String?,
    val publishedAt: String?,
    val messageText: String
)

data class TelegramExtractedConfig(
    val parsed: ParsedServerConfig,
    val isAlreadyImported: Boolean = false,
    val importedServerId: Long? = null
)

data class TelegramFetchResult(
    val postId: String?,
    val publishedAt: String?,
    val configs: List<ParsedServerConfig>,
    val duplicateInPostCount: Int,
    val invalidLinkCount: Int,
    val isUnchanged: Boolean = false
)

data class TelegramFetchState(
    val isDialogOpen: Boolean = false,
    val isLoading: Boolean = false,
    val channelUsername: String = TelegramChannelFetcher.CHANNEL_USERNAME,
    val postId: String? = null,
    val publishedAt: String? = null,
    val items: List<TelegramExtractedConfig> = emptyList(),
    val selectedFingerprint: String? = null,
    val duplicateCount: Int = 0,
    val invalidLinkCount: Int = 0,
    val errorMessage: String? = null,
    val statusNote: String? = null
)

class TelegramFetchException(
    val userMessageFa: String,
    val userMessageEn: String,
    cause: Throwable? = null
) : Exception(userMessageEn, cause)
