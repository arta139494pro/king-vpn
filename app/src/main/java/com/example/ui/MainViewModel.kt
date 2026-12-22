package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KingVpnApp
import com.example.logging.LiveLogStore
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.DnsPreset
import com.example.model.ImportBatchResult
import com.example.model.LogEntry
import com.example.model.ManualServerDraft
import com.example.model.ServerSortOption
import com.example.model.ServerSummary
import com.example.model.ThemeMode
import com.example.model.VpnConnectionState
import com.example.model.VpnProtocol
import com.example.model.VpnStats
import com.example.parser.ConfigParser
import com.example.parser.ParsedServerConfig
import com.example.vpn.ServerLatencyTester
import com.example.vpn.VpnEngineManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as KingVpnApp).container
    private val repository = container.serverRepository
    private val settingsStore = container.settingsDataStore

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AppSettings()
        )

    val allServers: StateFlow<List<ServerSummary>> = repository.serversFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val connectionState: StateFlow<VpnConnectionState> = VpnEngineManager.connectionState
    val healthStatus: StateFlow<com.example.model.TunnelHealthStatus> = VpnEngineManager.healthStatus
    val statusNote: StateFlow<String?> = VpnEngineManager.statusNote
    val activeServerId: StateFlow<Long?> = VpnEngineManager.activeServerId
    val errorMessage: StateFlow<String?> = VpnEngineManager.errorMessage
    val stats: StateFlow<VpnStats> = VpnEngineManager.stats

    val logEntries: StateFlow<List<LogEntry>> = LiveLogStore.entries
    val totalLogCount: StateFlow<Int> = LiveLogStore.totalCount
    val isLogsPaused: StateFlow<Boolean> = LiveLogStore.isPaused
    val pendingLogsCount: StateFlow<Int> = LiveLogStore.pendingWhilePaused

    private val _pendingImportQueue = MutableStateFlow<List<ParsedServerConfig>>(emptyList())
    val pendingImportQueue: StateFlow<List<ParsedServerConfig>> = _pendingImportQueue.asStateFlow()

    private var pendingImportTotalCount: Int = 0
    private val _pendingImportIndex = MutableStateFlow(1)
    val pendingImportIndex: StateFlow<Int> = _pendingImportIndex.asStateFlow()

    private val _pendingImportTotal = MutableStateFlow(0)
    val pendingImportTotal: StateFlow<Int> = _pendingImportTotal.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _protocolFilter = MutableStateFlow<VpnProtocol?>(null)
    val protocolFilter: StateFlow<VpnProtocol?> = _protocolFilter.asStateFlow()

    private val _sortOption = MutableStateFlow(ServerSortOption.RECENT)
    val sortOption: StateFlow<ServerSortOption> = _sortOption.asStateFlow()

    private val _testingServerIds = MutableStateFlow<Set<Long>>(emptySet())
    val testingServerIds: StateFlow<Set<Long>> = _testingServerIds.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val selectedServer: StateFlow<ServerSummary?> = combine(allServers, settings) { servers, prefs ->
        servers.firstOrNull { it.id == prefs.selectedServerId } ?: servers.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val filteredServers: StateFlow<List<ServerSummary>> = combine(
        allServers,
        _searchQuery,
        _protocolFilter,
        _sortOption
    ) { servers, query, protocol, sort ->
        val q = query.trim().lowercase()
        val filtered = servers.filter { server ->
            val matchesProtocol = protocol == null || server.protocol == protocol
            val matchesQuery = q.isEmpty() ||
                server.name.lowercase().contains(q) ||
                server.host.lowercase().contains(q) ||
                server.protocol.displayName.lowercase().contains(q)
            matchesProtocol && matchesQuery
        }
        when (sort) {
            ServerSortOption.RECENT -> filtered.sortedByDescending { it.createdAt }
            ServerSortOption.NAME -> filtered.sortedBy { it.name.lowercase() }
            ServerSortOption.PROTOCOL -> filtered.sortedBy { it.protocol.displayName }
            ServerSortOption.LATENCY -> filtered.sortedBy { it.latencyMs ?: Long.MAX_VALUE }
            ServerSortOption.LAST_CONNECTED -> filtered.sortedByDescending { it.lastConnectedAt ?: 0L }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setProtocolFilter(protocol: VpnProtocol?) {
        _protocolFilter.value = protocol
    }

    fun setSortOption(option: ServerSortOption) {
        _sortOption.value = option
    }

    fun selectServer(server: ServerSummary) {
        viewModelScope.launch {
            settingsStore.setSelectedServerId(server.id)
        }
    }

    fun connectSelectedServer(context: Context) {
        val target = selectedServer.value
        val isFa = settings.value.language == AppLanguage.PERSIAN
        if (target == null) {
            _snackbarEvents.tryEmit(
                if (isFa) "ابتدا یک پیکربندی سرور از بخش «سرورها» اضافه کنید."
                else "Please add a server configuration in Servers first."
            )
            return
        }
        VpnEngineManager.requestConnect(context, target.id, target.name)
    }

    fun disconnect(context: Context) {
        VpnEngineManager.requestDisconnect(context)
    }

    fun clearError() {
        VpnEngineManager.clearError()
    }

    fun showMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    /**
     * Validates and parses incoming links/JSON/subscription URLs, then opens the custom naming
     * dialog for every valid non-duplicate config instead of silently assigning default names.
     */
    fun importConfigText(raw: String, onFinished: ((ImportBatchResult) -> Unit)? = null) {
        if (_isImporting.value) return
        val isFa = settings.value.language == AppLanguage.PERSIAN
        val dnsList = settings.value.resolveDnsServers()
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val prepared = repository.prepareImportFromText(raw, dnsList)
                handlePreparedImport(prepared, isFa, onFinished)
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun importJsonFile(rawJson: String, fileName: String?, onFinished: ((ImportBatchResult) -> Unit)? = null) {
        if (_isImporting.value) return
        val isFa = settings.value.language == AppLanguage.PERSIAN
        val dnsList = settings.value.resolveDnsServers()
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val prepared = repository.prepareJsonImport(rawJson, fileName?.removeSuffix(".json"), dnsList)
                handlePreparedImport(prepared, isFa, onFinished)
            } finally {
                _isImporting.value = false
            }
        }
    }

    private fun handlePreparedImport(
        prepared: com.example.data.ImportPrepareResult,
        isFa: Boolean,
        onFinished: ((ImportBatchResult) -> Unit)?
    ) {
        if (prepared.pendingConfigs.isNotEmpty()) {
            val currentQueue = _pendingImportQueue.value
            val merged = currentQueue + prepared.pendingConfigs
            pendingImportTotalCount = if (currentQueue.isEmpty()) prepared.pendingConfigs.size else pendingImportTotalCount + prepared.pendingConfigs.size
            if (currentQueue.isEmpty()) _pendingImportIndex.value = 1
            _pendingImportTotal.value = pendingImportTotalCount
            _pendingImportQueue.value = merged
        }

        val batchResult = ImportBatchResult(
            importedCount = prepared.pendingConfigs.size,
            duplicateCount = prepared.duplicateCount,
            failedCount = prepared.failedCount,
            firstError = prepared.firstError
        )
        if (prepared.pendingConfigs.isEmpty()) {
            _snackbarEvents.tryEmit(formatImportResult(batchResult, isFa))
        } else if (prepared.duplicateCount > 0 || prepared.failedCount > 0) {
            val note = if (isFa) {
                buildString {
                    append("${prepared.pendingConfigs.size} کانفیگ آماده نام‌گذاری")
                    if (prepared.duplicateCount > 0) append(" • ${prepared.duplicateCount} تکراری")
                    if (prepared.failedCount > 0) append(" • ${prepared.failedCount} نامعتبر")
                }
            } else {
                "${prepared.pendingConfigs.size} ready to name • ${prepared.duplicateCount} duplicate • ${prepared.failedCount} failed"
            }
            _snackbarEvents.tryEmit(note)
        }
        onFinished?.invoke(batchResult)
    }

    fun confirmPendingImportName(customName: String, onError: (String) -> Unit) {
        val current = _pendingImportQueue.value.firstOrNull() ?: return
        val cleaned = customName.trim()
        val isFa = settings.value.language == AppLanguage.PERSIAN
        if (cleaned.isEmpty()) {
            onError(if (isFa) "لطفاً یک نام برای این کانفیگ وارد کنید." else "Please enter a name for this configuration.")
            return
        }
        viewModelScope.launch {
            repository.saveParsedWithCustomName(current, cleaned)
                .onSuccess { newId ->
                    if (settings.value.selectedServerId == null) {
                        settingsStore.setSelectedServerId(newId)
                    }
                    advancePendingQueue()
                    _snackbarEvents.tryEmit(
                        if (isFa) "کانفیگ «$cleaned» با موفقیت ذخیره شد."
                        else "Saved \"$cleaned\"."
                    )
                }
                .onFailure { ex ->
                    onError(ex.message ?: if (isFa) "ذخیره کانفیگ ناموفق بود." else "Failed to save configuration.")
                }
        }
    }

    fun saveAllPendingWithPrefix(baseName: String, onError: (String) -> Unit) {
        val queue = _pendingImportQueue.value
        val cleaned = baseName.trim()
        val isFa = settings.value.language == AppLanguage.PERSIAN
        if (cleaned.isEmpty()) {
            onError(if (isFa) "لطفاً یک نام پایه برای این کانفیگ‌ها وارد کنید." else "Please enter a base name.")
            return
        }
        viewModelScope.launch {
            var savedCount = 0
            var firstId: Long? = null
            queue.forEachIndexed { idx, config ->
                val finalName = if (queue.size == 1) cleaned else "$cleaned ${String.format("%02d", idx + 1)}"
                repository.saveParsedWithCustomName(config, finalName).onSuccess { id ->
                    savedCount++
                    if (firstId == null) firstId = id
                }
            }
            if (settings.value.selectedServerId == null && firstId != null) {
                settingsStore.setSelectedServerId(firstId)
            }
            cancelPendingImports()
            _snackbarEvents.tryEmit(
                if (isFa) "$savedCount کانفیگ با نام «$cleaned» ذخیره شد."
                else "Saved $savedCount configurations."
            )
        }
    }

    fun skipPendingImport() {
        advancePendingQueue()
    }

    fun cancelPendingImports() {
        _pendingImportQueue.value = emptyList()
        _pendingImportIndex.value = 1
        _pendingImportTotal.value = 0
        pendingImportTotalCount = 0
    }

    private fun advancePendingQueue() {
        val remaining = _pendingImportQueue.value.drop(1)
        if (remaining.isEmpty()) {
            cancelPendingImports()
        } else {
            _pendingImportQueue.value = remaining
            _pendingImportIndex.value = _pendingImportIndex.value + 1
        }
    }

    fun toggleLogsPause() = LiveLogStore.togglePause()

    fun clearLogs() {
        LiveLogStore.clear()
        val isFa = settings.value.language == AppLanguage.PERSIAN
        _snackbarEvents.tryEmit(if (isFa) "گزارش‌ها پاک شدند." else "Logs cleared.")
    }

    fun importManualDraft(draft: ManualServerDraft, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val isFa = settings.value.language == AppLanguage.PERSIAN
        if (draft.name.trim().isEmpty()) {
            onError(if (isFa) "لطفاً یک نام دلخواه برای این کانفیگ وارد کنید." else "Please enter a custom name.")
            return
        }
        val dnsList = settings.value.resolveDnsServers()
        viewModelScope.launch {
            _isImporting.value = true
            try {
                repository.importManualDraft(draft, dnsList)
                    .onSuccess { newId ->
                        settingsStore.setSelectedServerId(newId)
                        _snackbarEvents.tryEmit(
                            if (isFa) "سرور «${draft.name.trim()}» با موفقیت اعتبارسنجی، رمزنگاری و ذخیره شد."
                            else "Server validated, encrypted, and saved."
                        )
                        onSuccess()
                    }
                    .onFailure { ex ->
                        onError(ex.message ?: if (isFa) "اطلاعات سرور نامعتبر است." else "Invalid server config.")
                    }
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun renameServer(id: Long, newName: String) {
        val isFa = settings.value.language == AppLanguage.PERSIAN
        viewModelScope.launch {
            repository.renameServer(id, newName)
            _snackbarEvents.tryEmit(if (isFa) "نام سرور به‌روزرسانی شد." else "Server renamed.")
        }
    }

    fun deleteServer(context: Context, server: ServerSummary) {
        val isFa = settings.value.language == AppLanguage.PERSIAN
        viewModelScope.launch {
            if (activeServerId.value == server.id &&
                (connectionState.value == VpnConnectionState.CONNECTED || connectionState.value == VpnConnectionState.CONNECTING)
            ) {
                VpnEngineManager.requestDisconnect(context)
            }
            repository.deleteServer(server.id)
            if (settings.value.selectedServerId == server.id) {
                settingsStore.setSelectedServerId(null)
            }
            _snackbarEvents.tryEmit(if (isFa) "سرور حذف شد." else "Server deleted.")
        }
    }

    fun testServerLatency(server: ServerSummary) {
        if (server.id in _testingServerIds.value) return
        val isFa = settings.value.language == AppLanguage.PERSIAN
        viewModelScope.launch {
            _testingServerIds.value = _testingServerIds.value + server.id
            try {
                val rtt = ServerLatencyTester.measureTcpLatencyMs(server.host, server.port)
                repository.recordLatency(server.id, rtt)
                if (rtt == null) {
                    _snackbarEvents.tryEmit(
                        if (isFa) "پاسخی از ${server.name} دریافت نشد."
                        else "No response from ${server.name}."
                    )
                }
            } finally {
                _testingServerIds.value = _testingServerIds.value - server.id
            }
        }
    }

    fun testAllLatencies() {
        val servers = allServers.value
        val isFa = settings.value.language == AppLanguage.PERSIAN
        if (servers.isEmpty()) {
            _snackbarEvents.tryEmit(if (isFa) "سروری برای تست وجود ندارد." else "No servers to test.")
            return
        }
        viewModelScope.launch {
            servers.forEach { server ->
                if (server.id !in _testingServerIds.value) {
                    launch {
                        _testingServerIds.value = _testingServerIds.value + server.id
                        try {
                            val rtt = ServerLatencyTester.measureTcpLatencyMs(server.host, server.port)
                            repository.recordLatency(server.id, rtt)
                        } finally {
                            _testingServerIds.value = _testingServerIds.value - server.id
                        }
                    }
                }
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsStore.setLanguage(language) }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            settingsStore.setThemeMode(themeMode)
            LiveLogStore.system("THEME", "Appearance switched to ${themeMode.titleEn} (tunnel unaffected)")
        }
    }

    fun setAutoConnect(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoConnect(enabled) }
    }

    fun setStartOnBoot(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setStartOnBoot(enabled) }
    }

    fun setDnsPreset(preset: DnsPreset) {
        viewModelScope.launch {
            settingsStore.setDnsPreset(preset)
            if (preset != DnsPreset.CUSTOM) {
                LiveLogStore.dns("DNS", "DNS preset changed to ${preset.titleEn} (${preset.primaryIp}, ${preset.secondaryIp})")
            }
        }
    }

    fun saveCustomDns(dns: String): Boolean {
        val isFa = settings.value.language == AppLanguage.PERSIAN
        val parts = dns.split(",", " ", ";").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty() || parts.any { !ConfigParser.isValidDnsIp(it) }) {
            _snackbarEvents.tryEmit(
                if (isFa) "نشانی DNS واردشده نامعتبر است (مثال: 1.1.1.1)."
                else "Invalid DNS IP address (e.g. 1.1.1.1)."
            )
            return false
        }
        viewModelScope.launch {
            settingsStore.setCustomDns(parts.joinToString(", "))
            settingsStore.setDnsPreset(DnsPreset.CUSTOM)
            _snackbarEvents.tryEmit(
                if (isFa) "DNS سفارشی ذخیره شد."
                else "Custom DNS saved."
            )
        }
        return true
    }

    fun setShowNotification(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setShowNotification(enabled) }
    }

    fun setEnableIpv6(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setEnableIpv6(enabled) }
    }

    fun clearAllConfigs(context: Context) {
        val isFa = settings.value.language == AppLanguage.PERSIAN
        viewModelScope.launch {
            VpnEngineManager.requestDisconnect(context)
            repository.clearAllServers()
            settingsStore.setSelectedServerId(null)
            _snackbarEvents.tryEmit(
                if (isFa) "تمامی پیکربندی‌های ذخیره‌شده پاک شدند."
                else "All stored configurations cleared."
            )
        }
    }

    private fun formatImportResult(result: ImportBatchResult, isFa: Boolean): String {
        return if (isFa) {
            buildString {
                if (result.importedCount > 0) append("${result.importedCount} سرور افزوده شد")
                if (result.duplicateCount > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("${result.duplicateCount} تکراری")
                }
                if (result.failedCount > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("${result.failedCount} نامعتبر")
                    if (!result.firstError.isNullOrBlank()) {
                        append(" (${result.firstError})")
                    }
                }
                if (isEmpty()) append("پیکربندی معتبری یافت نشد")
            }
        } else {
            buildString {
                if (result.importedCount > 0) append("${result.importedCount} imported")
                if (result.duplicateCount > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("${result.duplicateCount} duplicates")
                }
                if (result.failedCount > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("${result.failedCount} failed")
                    if (!result.firstError.isNullOrBlank()) append(" (${result.firstError})")
                }
                if (isEmpty()) append("No valid configurations found")
            }
        }
    }
}
