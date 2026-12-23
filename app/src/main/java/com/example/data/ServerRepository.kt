package com.example.data

import com.example.logging.LiveLogStore
import com.example.model.ImportBatchResult
import com.example.model.ManualServerDraft
import com.example.model.ServerSummary
import com.example.model.VpnProtocol
import com.example.parser.ConfigParser
import com.example.parser.CountryFlagHelper
import com.example.parser.ParseResult
import com.example.parser.ParsedServerConfig
import com.example.security.CipherProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ActiveTunnelPayload(
    val serverId: Long,
    val name: String,
    val configJson: String
)

data class ImportPrepareResult(
    val pendingConfigs: List<ParsedServerConfig>,
    val duplicateCount: Int,
    val failedCount: Int,
    val firstError: String? = null
)

class ServerRepository(
    private val dao: ServerDao,
    private val crypto: CipherProvider,
    private val parser: ConfigParser
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val serversFlow: Flow<List<ServerSummary>> = dao.observeAll().map { rows ->
        rows.map { it.toSummary() }
    }

    suspend fun importTextOrLinks(rawInput: String, dnsServers: List<String>): ImportBatchResult =
        withContext(Dispatchers.IO) {
            val trimmed = ConfigParser.sanitizeRawInput(rawInput)
            if (trimmed.isEmpty()) {
                return@withContext ImportBatchResult(0, 0, 1, "ورودی خالی است.")
            }

            // Raw Xray/V2Ray JSON config pasted directly
            if (trimmed.startsWith("{")) {
                return@withContext importJsonConfig(trimmed, null, dnsServers)
            }

            if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                return@withContext importSubscriptionUrl(trimmed, dnsServers)
            }

            val candidates = parser.extractLinksFromPayload(trimmed)
            if (candidates.isEmpty()) {
                return@withContext importSingleCandidate(trimmed, dnsServers)
            }

            var imported = 0
            var duplicates = 0
            var failed = 0
            var firstError: String? = null

            for (link in candidates) {
                val res = importSingleCandidate(link, dnsServers)
                imported += res.importedCount
                duplicates += res.duplicateCount
                failed += res.failedCount
                if (firstError == null && res.firstError != null) {
                    firstError = res.firstError
                }
            }

            ImportBatchResult(imported, duplicates, failed, firstError)
        }

    /**
     * Validates and parses pasted link(s), raw JSON, or HTTPS subscription URL WITHOUT saving yet,
     * so the UI always prompts the user for a custom configuration name before persisting.
     */
    suspend fun prepareImportFromText(rawInput: String, dnsServers: List<String>): ImportPrepareResult =
        withContext(Dispatchers.IO) {
            val trimmed = ConfigParser.sanitizeRawInput(rawInput)
            if (trimmed.isEmpty()) {
                return@withContext ImportPrepareResult(emptyList(), 0, 1, "ورودی خالی است.")
            }

            if (trimmed.startsWith("{")) {
                return@withContext prepareJsonImport(trimmed, null, dnsServers)
            }

            if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                return@withContext prepareSubscriptionImport(trimmed, dnsServers)
            }

            val candidates = parser.extractLinksFromPayload(trimmed)
            if (candidates.isEmpty()) {
                return@withContext prepareCandidates(listOf(trimmed), dnsServers)
            }
            prepareCandidates(candidates, dnsServers)
        }

    suspend fun prepareJsonImport(
        rawJson: String,
        fallbackName: String?,
        dnsServers: List<String>
    ): ImportPrepareResult = withContext(Dispatchers.IO) {
        when (val result = parser.parseRawJson(rawJson, dnsServers, fallbackName)) {
            is ParseResult.Failure -> {
                LiveLogStore.warn("IMPORT", "JSON validation failed: ${result.reason}")
                ImportPrepareResult(emptyList(), 0, 1, result.reason)
            }
            is ParseResult.Success -> {
                if (dao.countByFingerprint(result.config.fingerprint) > 0) {
                    LiveLogStore.info("IMPORT", "Duplicate JSON configuration skipped")
                    ImportPrepareResult(emptyList(), 1, 0, null)
                } else {
                    LiveLogStore.info("IMPORT", "JSON configuration validated (${result.config.protocol.displayName})")
                    ImportPrepareResult(listOf(result.config), 0, 0, null)
                }
            }
        }
    }

    private suspend fun prepareSubscriptionImport(
        rawUrl: String,
        dnsServers: List<String>
    ): ImportPrepareResult = withContext(Dispatchers.IO) {
        val validated = ConfigParser.validateSubscriptionUrl(rawUrl)
            .getOrElse { ex ->
                LiveLogStore.warn("SUB", "Blocked invalid subscription URL: ${ex.message.orEmpty()}")
                return@withContext ImportPrepareResult(emptyList(), 0, 1, ex.message)
            }

        val body = runCatching {
            val request = Request.Builder()
                .url(validated)
                .header("User-Agent", "KING-VPN/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("کد پاسخ سرور اشتراک: HTTP ${response.code}")
                }
                val bytes = response.body?.bytes() ?: error("پاسخ اشتراک خالی است.")
                if (bytes.size > 2 * 1024 * 1024) {
                    error("حجم پاسخ اشتراک بیش از حد مجاز (۲ مگابایت) است.")
                }
                String(bytes, Charsets.UTF_8)
            }
        }.getOrElse { ex ->
            LiveLogStore.error("SUB", "Subscription fetch failed: ${ex.message ?: "network error"}")
            return@withContext ImportPrepareResult(
                emptyList(), 0, 1,
                "دریافت اشتراک ناموفق بود: ${ex.message ?: "خطای شبکه"}"
            )
        }

        val links = parser.extractLinksFromPayload(body)
        if (links.isEmpty()) {
            LiveLogStore.warn("SUB", "No valid configs found in subscription response")
            return@withContext ImportPrepareResult(
                emptyList(), 0, 1,
                "هیچ پیکربندی معتبری در پاسخ اشتراک یافت نشد."
            )
        }
        LiveLogStore.info("SUB", "Subscription fetched: ${links.size} candidate(s)")
        prepareCandidates(links.take(200), dnsServers)
    }

    private suspend fun prepareCandidates(
        candidates: List<String>,
        dnsServers: List<String>
    ): ImportPrepareResult {
        val pending = mutableListOf<ParsedServerConfig>()
        val seenFingerprints = mutableSetOf<String>()
        var duplicates = 0
        var failed = 0
        var firstError: String? = null

        for (candidate in candidates) {
            when (val result = parser.parseSingle(candidate, dnsServers)) {
                is ParseResult.Failure -> {
                    failed++
                    if (firstError == null) firstError = result.reason
                    LiveLogStore.warn("IMPORT", "Config validation failed: ${result.reason}")
                }
                is ParseResult.Success -> {
                    val fp = result.config.fingerprint
                    if (fp in seenFingerprints || dao.countByFingerprint(fp) > 0) {
                        duplicates++
                    } else {
                        seenFingerprints.add(fp)
                        pending.add(result.config)
                    }
                }
            }
        }
        return ImportPrepareResult(pending, duplicates, failed, firstError)
    }

    suspend fun saveParsedWithCustomName(
        parsed: ParsedServerConfig,
        customName: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        val cleaned = customName.trim().take(80)
        if (cleaned.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("لطفاً یک نام برای این کانفیگ وارد کنید."))
        }
        if (dao.countByFingerprint(parsed.fingerprint) > 0) {
            return@withContext Result.failure(IllegalStateException("این کانفیگ قبلاً اضافه شده است."))
        }
        val flag = CountryFlagHelper.extractFlagIfKnown(cleaned) ?: parsed.countryFlag
        val renamed = parsed.copy(name = cleaned, countryFlag = flag)
        val id = insertEncrypted(renamed)
        LiveLogStore.info("CONFIG", "Saved config \"$cleaned\" (${parsed.protocol.displayName}, encrypted)")
        Result.success(id)
    }

    suspend fun findServerIdByFingerprint(fingerprint: String): Long? =
        withContext(Dispatchers.IO) {
            dao.findIdByFingerprint(fingerprint)
        }

    /**
     * Inserts a validated [ParsedServerConfig] into the encrypted Room store if not already present,
     * returning the existing or newly created server ID along with whether it was newly inserted.
     */
    suspend fun importParsedIfAbsent(parsed: ParsedServerConfig): Pair<Long, Boolean> =
        withContext(Dispatchers.IO) {
            val existingId = dao.findIdByFingerprint(parsed.fingerprint)
            if (existingId != null) {
                return@withContext existingId to false
            }
            val safeName = if (parsed.name.isBlank() || parsed.name.contains("://")) {
                "${parsed.protocol.displayName} ${parsed.host}:${parsed.port}"
            } else {
                parsed.name.trim().take(80)
            }
            val flag = CountryFlagHelper.extractFlagIfKnown(safeName) ?: parsed.countryFlag
            val newId = insertEncrypted(parsed.copy(name = safeName, countryFlag = flag))
            LiveLogStore.info("IMPORT", "Imported config \"$safeName\" (${parsed.protocol.displayName}, encrypted)")
            newId to true
        }

    suspend fun importJsonConfig(
        rawJson: String,
        fallbackName: String?,
        dnsServers: List<String>
    ): ImportBatchResult = withContext(Dispatchers.IO) {
        when (val result = parser.parseRawJson(rawJson, dnsServers, fallbackName)) {
            is ParseResult.Failure -> ImportBatchResult(0, 0, 1, result.reason)
            is ParseResult.Success -> {
                if (dao.countByFingerprint(result.config.fingerprint) > 0) {
                    ImportBatchResult(0, 1, 0, null)
                } else {
                    insertEncrypted(result.config)
                    ImportBatchResult(1, 0, 0, null)
                }
            }
        }
    }

    suspend fun importSubscriptionUrl(rawUrl: String, dnsServers: List<String>): ImportBatchResult =
        withContext(Dispatchers.IO) {
            val validated = ConfigParser.validateSubscriptionUrl(rawUrl)
                .getOrElse { ex ->
                    return@withContext ImportBatchResult(0, 0, 1, ex.message)
                }

            val body = runCatching {
                val request = Request.Builder()
                    .url(validated)
                    .header("User-Agent", "KING-VPN/1.0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("کد پاسخ سرور اشتراک: HTTP ${response.code}")
                    }
                    val bytes = response.body?.bytes() ?: error("پاسخ اشتراک خالی است.")
                    if (bytes.size > 2 * 1024 * 1024) {
                        error("حجم پاسخ اشتراک بیش از حد مجاز (۲ مگابایت) است.")
                    }
                    String(bytes, Charsets.UTF_8)
                }
            }.getOrElse { ex ->
                return@withContext ImportBatchResult(
                    0, 0, 1,
                    "دریافت اشتراک ناموفق بود: ${ex.message ?: "خطای شبکه"}"
                )
            }

            val links = parser.extractLinksFromPayload(body)
            if (links.isEmpty()) {
                return@withContext ImportBatchResult(
                    0, 0, 1,
                    "هیچ پیکربندی معتبری در پاسخ اشتراک یافت نشد."
                )
            }

            var imported = 0
            var duplicates = 0
            var failed = 0
            var firstError: String? = null
            for (link in links.take(200)) {
                val res = importSingleCandidate(link, dnsServers)
                imported += res.importedCount
                duplicates += res.duplicateCount
                failed += res.failedCount
                if (firstError == null && res.firstError != null) {
                    firstError = res.firstError
                }
            }
            ImportBatchResult(imported, duplicates, failed, firstError)
        }

    suspend fun importManualDraft(draft: ManualServerDraft, dnsServers: List<String>): Result<Long> =
        withContext(Dispatchers.IO) {
            val uri = parser.buildUriFromManualDraft(draft).getOrElse {
                return@withContext Result.failure(it)
            }
            val parsed = when (val result = parser.parseSingle(uri, dnsServers)) {
                is ParseResult.Success -> result.config
                is ParseResult.Failure -> return@withContext Result.failure(IllegalArgumentException(result.reason))
            }
            if (dao.countByFingerprint(parsed.fingerprint) > 0) {
                return@withContext Result.failure(IllegalStateException("این سرور قبلاً اضافه شده است."))
            }
            val id = insertEncrypted(parsed)
            Result.success(id)
        }

    suspend fun getDecryptedTunnelPayload(serverId: Long, dnsServers: List<String>): Result<ActiveTunnelPayload> =
        withContext(Dispatchers.IO) {
            val entity = dao.getById(serverId)
                ?: return@withContext Result.failure(IllegalArgumentException("سرور انتخاب‌شده یافت نشد."))

            val rawPayload = runCatching { crypto.decrypt(entity.encryptedUri) }
                .getOrElse {
                    return@withContext Result.failure(IllegalStateException("رمزگشایی پیکربندی سرور ناموفق بود."))
                }

            // Recompile with current user DNS servers so DNS preferences take effect immediately.
            val configJson = when (val recompiled = parser.parseSingle(rawPayload, dnsServers)) {
                is ParseResult.Success -> {
                    dao.updateCompiledConfig(entity.id, crypto.encrypt(recompiled.config.compiledConfigJson))
                    recompiled.config.compiledConfigJson
                }
                is ParseResult.Failure -> {
                    runCatching { crypto.decrypt(entity.encryptedConfigJson) }
                        .getOrElse { return@withContext Result.failure(IllegalStateException(recompiled.reason)) }
                }
            }

            Result.success(
                ActiveTunnelPayload(
                    serverId = entity.id,
                    name = entity.name,
                    configJson = configJson
                )
            )
        }

    suspend fun renameServer(id: Long, newName: String) = withContext(Dispatchers.IO) {
        val cleaned = newName.trim().take(80)
        if (cleaned.isNotEmpty()) {
            val flag = CountryFlagHelper.extractFlagIfKnown(cleaned)
            dao.rename(id, cleaned, flag)
            LiveLogStore.info("CONFIG", "Server renamed to \"$cleaned\"")
        }
    }

    suspend fun deleteServer(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
        LiveLogStore.info("CONFIG", "Server deleted (#$id)")
    }

    suspend fun clearAllServers() = withContext(Dispatchers.IO) {
        dao.clearAll()
        LiveLogStore.system("STORAGE", "All stored server configurations cleared")
    }

    suspend fun recordLatency(id: Long, latencyMs: Long?) = withContext(Dispatchers.IO) {
        dao.updateLatency(id, latencyMs, System.currentTimeMillis())
        if (latencyMs != null) {
            LiveLogStore.debug("PING", "Server #$id TCP latency measured: ${latencyMs} ms")
        }
    }

    suspend fun recordConnected(id: Long) = withContext(Dispatchers.IO) {
        dao.updateLastConnected(id, System.currentTimeMillis())
    }

    private suspend fun importSingleCandidate(candidate: String, dnsServers: List<String>): ImportBatchResult {
        return when (val result = parser.parseSingle(candidate, dnsServers)) {
            is ParseResult.Failure -> ImportBatchResult(0, 0, 1, result.reason)
            is ParseResult.Success -> {
                if (dao.countByFingerprint(result.config.fingerprint) > 0) {
                    ImportBatchResult(0, 1, 0, null)
                } else {
                    insertEncrypted(result.config)
                    ImportBatchResult(1, 0, 0, null)
                }
            }
        }
    }

    private suspend fun insertEncrypted(config: com.example.parser.ParsedServerConfig): Long {
        val entity = ServerEntity(
            name = config.name,
            protocol = config.protocol.name,
            host = config.host,
            port = config.port,
            securityTag = config.securityTag,
            transportTag = config.transportTag,
            countryFlag = config.countryFlag,
            fingerprint = config.fingerprint,
            encryptedUri = crypto.encrypt(config.rawUri),
            encryptedConfigJson = crypto.encrypt(config.compiledConfigJson),
            createdAt = System.currentTimeMillis()
        )
        return dao.insert(entity)
    }

    private fun ServerEntity.toSummary(): ServerSummary = ServerSummary(
        id = id,
        name = name,
        protocol = VpnProtocol.fromWire(protocol) ?: VpnProtocol.VLESS,
        host = host,
        port = port,
        securityTag = securityTag,
        transportTag = transportTag,
        countryFlag = countryFlag,
        latencyMs = latencyMs,
        lastTestedAt = lastTestedAt,
        lastConnectedAt = lastConnectedAt,
        createdAt = createdAt,
        sortOrder = sortOrder
    )
}
