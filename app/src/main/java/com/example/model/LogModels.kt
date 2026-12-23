package com.example.model

/**
 * Diagnostic log categories supported by the Live Logs ("گزارش لحظه‌ای") screen.
 */
enum class LogCategory(
    val label: String,
    val titleFa: String,
    val isErrorOrWarning: Boolean = false
) {
    INFO("INFO", "اطلاعات"),
    WARNING("WARNING", "هشدار", isErrorOrWarning = true),
    ERROR("ERROR", "خطا", isErrorOrWarning = true),
    DEBUG("DEBUG", "دیباگ"),
    CONNECTION("CONNECTION", "اتصال"),
    DNS("DNS", "DNS"),
    NETWORK("NETWORK", "شبکه"),
    SYSTEM("SYSTEM", "سیستم");

    companion object {
        val allCategories: List<LogCategory> = entries.toList()
    }
}

enum class LogSeverityFilter(val titleFa: String, val titleEn: String) {
    ALL("همه", "All"),
    WARNINGS_AND_ERRORS("هشدار و خطا", "Warn & Err"),
    ERRORS_ONLY("فقط خطا", "Errors Only")
}

/**
 * Immutable redacted log entry displayed in the terminal-style Live Logs view.
 * Sensitive credentials, UUIDs, tokens, private keys, and share links are ALWAYS stripped
 * before an entry is created.
 */
data class LogEntry(
    val id: Long,
    val timestampMs: Long,
    val category: LogCategory,
    val component: String,
    val message: String,
    val persianHint: String? = null
)
