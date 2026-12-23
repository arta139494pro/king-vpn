package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SpeedFormatter {

    fun formatSpeed(bytesPerSec: Long): String {
        val safe = bytesPerSec.coerceAtLeast(0L).toDouble()
        return when {
            safe < 1024.0 -> "${safe.toLong()} B/s"
            safe < 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f KB/s", safe / 1024.0)
            safe < 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f MB/s", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB/s", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        return when {
            safe < 1024.0 -> "${safe.toLong()} B"
            safe < 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatDuration(seconds: Long): String {
        if (seconds < 0L) return "--:--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatTimestamp(epochMs: Long?, isPersian: Boolean): String {
        if (epochMs == null || epochMs <= 0L) {
            return if (isPersian) "هرگز" else "Never"
        }
        val diffSec = ((System.currentTimeMillis() - epochMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> if (isPersian) "لحظاتی پیش" else "Just now"
            diffSec < 3600 -> {
                val mins = diffSec / 60
                if (isPersian) "$mins دقیقه پیش" else "${mins}m ago"
            }
            diffSec < 86400 -> {
                val hrs = diffSec / 3600
                if (isPersian) "$hrs ساعت پیش" else "${hrs}h ago"
            }
            else -> {
                val formatter = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
                formatter.format(Date(epochMs))
            }
        }
    }
}
