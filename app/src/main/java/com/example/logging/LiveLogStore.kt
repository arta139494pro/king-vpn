package com.example.logging

import com.example.model.ConnectionErrorMapper
import com.example.model.LogCategory
import com.example.model.LogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Thread-safe, memory-bounded real-time diagnostic log store.
 *
 * Security guarantee: every message and component name is passed through [redact]
 * before entering memory, UI state, clipboard, or TXT export. Passwords, tokens,
 * UUIDs, private keys, REALITY pbk/sid values, and full configuration URLs are never stored.
 */
object LiveLogStore {
    const val MAX_ENTRIES = 500

    private val idCounter = AtomicLong(1L)
    private val lock = Any()
    private val buffer = ArrayDeque<LogEntry>(MAX_ENTRIES)

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private val _totalCount = MutableStateFlow(0)
    val totalCount: StateFlow<Int> = _totalCount.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _pendingWhilePaused = MutableStateFlow(0)
    val pendingWhilePaused: StateFlow<Int> = _pendingWhilePaused.asStateFlow()

    private val extraSecretPatterns = listOf(
        Regex("(Authorization|Bearer)\\s+\\S+", RegexOption.IGNORE_CASE),
        Regex("(shortId|short_id|public_key|private_key|secret_key|psk|preSharedKey|auth)\"?\\s*[:=]\\s*\"?[^\"&,\\s}]+\"?", RegexOption.IGNORE_CASE),
        Regex("[A-Za-z0-9+/]{40,}={0,2}")
    )

    fun redact(raw: String): String {
        var cleaned = ConnectionErrorMapper.sanitize(raw)
        for (pattern in extraSecretPatterns) {
            cleaned = pattern.replace(cleaned) { match ->
                val value = match.value
                // Preserve short normal identifiers; mask long key-like blobs or auth headers
                if (value.contains(":") || value.contains("=") || value.length >= 43) {
                    "[REDACTED]"
                } else {
                    value
                }
            }
        }
        return cleaned.trim()
    }

    fun log(
        category: LogCategory,
        component: String,
        message: String,
        persianHint: String? = null,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val safeComponent = redact(component).ifBlank { "APP" }.take(32)
        val safeMessage = redact(message).ifBlank { "Event recorded" }
        val resolvedHint = persianHint?.let { redact(it) }
            ?: if (category == LogCategory.ERROR || category == LogCategory.WARNING) {
                ConnectionErrorMapper.toUserMessage(safeMessage, isPersian = true)
                    .takeIf { !it.startsWith("خطا در موتور VPN: $safeMessage") }
            } else null

        val entry = LogEntry(
            id = idCounter.getAndIncrement(),
            timestampMs = timestampMs,
            category = category,
            component = safeComponent,
            message = safeMessage,
            persianHint = resolvedHint
        )

        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            _totalCount.value = buffer.size
            if (_isPaused.value) {
                _pendingWhilePaused.update { it + 1 }
            } else {
                _entries.value = buffer.toList()
            }
        }
    }

    fun info(component: String, message: String) = log(LogCategory.INFO, component, message)
    fun warn(component: String, message: String, hint: String? = null) = log(LogCategory.WARNING, component, message, hint)
    fun error(component: String, message: String, hint: String? = null) = log(LogCategory.ERROR, component, message, hint)
    fun debug(component: String, message: String) = log(LogCategory.DEBUG, component, message)
    fun connection(component: String, message: String) = log(LogCategory.CONNECTION, component, message)
    fun dns(component: String, message: String) = log(LogCategory.DNS, component, message)
    fun network(component: String, message: String) = log(LogCategory.NETWORK, component, message)
    fun system(component: String, message: String) = log(LogCategory.SYSTEM, component, message)

    fun setPaused(paused: Boolean) {
        synchronized(lock) {
            _isPaused.value = paused
            if (!paused) {
                _pendingWhilePaused.value = 0
                _entries.value = buffer.toList()
            }
        }
    }

    fun togglePause() {
        setPaused(!_isPaused.value)
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _totalCount.value = 0
            _pendingWhilePaused.value = 0
            _entries.value = emptyList()
        }
    }

    fun formatTimestamp(timestampMs: Long): String {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
        return formatter.format(Date(timestampMs))
    }

    fun formatEntryLine(entry: LogEntry): String {
        val ts = formatTimestamp(entry.timestampMs)
        return "[$ts] ${entry.category.label} [${entry.component}] — ${entry.message}"
    }

    fun exportAsText(entriesToExport: List<LogEntry>): String {
        val headerFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            appendLine("KING VPN — Diagnostic Log Export")
            appendLine("Generated: ${headerFormatter.format(Date())}")
            appendLine("Entries: ${entriesToExport.size} (sensitive fields redacted)")
            appendLine("------------------------------------------------------------")
            entriesToExport.forEach { entry ->
                appendLine(formatEntryLine(entry))
                if (!entry.persianHint.isNullOrBlank() && entry.category.isErrorOrWarning) {
                    appendLine("  ↳ راهنما: ${entry.persianHint}")
                }
            }
        }
    }
}
