package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.logging.LiveLogStore
import com.example.model.LogCategory
import com.example.model.LogEntry
import com.example.model.LogSeverityFilter
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusDot
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LogConnectionCyan
import com.example.ui.theme.LogDebugGray
import com.example.ui.theme.LogDnsPurple
import com.example.ui.theme.LogErrorRed
import com.example.ui.theme.LogInfoBlue
import com.example.ui.theme.LogNetworkGreen
import com.example.ui.theme.LogSystemSky
import com.example.ui.theme.LogWarningYellow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    entries: List<LogEntry>,
    totalCount: Int,
    isPaused: Boolean,
    pendingWhilePaused: Int,
    isPersian: Boolean,
    onTogglePause: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<LogCategory?>(null) }
    var severityFilter by remember { mutableStateOf(LogSeverityFilter.ALL) }
    var autoScroll by remember { mutableStateOf(true) }

    val listState = rememberLazyListState()

    val visibleEntries by remember(entries, searchQuery, selectedCategory, severityFilter) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            entries.filter { entry ->
                val matchesCategory = selectedCategory == null || entry.category == selectedCategory
                val matchesSeverity = when (severityFilter) {
                    LogSeverityFilter.ALL -> true
                    LogSeverityFilter.WARNINGS_AND_ERRORS -> entry.category.isErrorOrWarning
                    LogSeverityFilter.ERRORS_ONLY -> entry.category == LogCategory.ERROR
                }
                val matchesQuery = q.isEmpty() ||
                    entry.message.lowercase().contains(q) ||
                    entry.component.lowercase().contains(q) ||
                    entry.category.label.lowercase().contains(q) ||
                    (entry.persianHint?.lowercase()?.contains(q) == true)
                matchesCategory && matchesSeverity && matchesQuery
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = LiveLogStore.exportAsText(visibleEntries)
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            }
            true
        }.getOrDefault(false)
        val msg = if (ok) {
            if (isPersian) "گزارش با موفقیت به‌صورت فایل TXT ذخیره شد." else "Logs exported as TXT."
        } else {
            if (isPersian) "ذخیره فایل گزارش ناموفق بود." else "Failed to export logs."
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(visibleEntries.size, autoScroll, isPaused) {
        if (autoScroll && !isPaused && visibleEntries.isNotEmpty()) {
            listState.animateScrollToItem(visibleEntries.lastIndex)
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Header with total entries & live/paused badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isPersian) "گزارش لحظه‌ای" else "Live Logs",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        StatusDot(color = if (isPaused) LogWarningYellow else LogNetworkGreen)
                    }
                    Text(
                        text = if (isPersian) {
                            buildString {
                                append("${visibleEntries.size} از $totalCount رویداد")
                                if (isPaused && pendingWhilePaused > 0) append(" • $pendingWhilePaused جدید (متوقف)")
                                else if (isPaused) append(" • متوقف‌شده")
                                else append(" • به‌روزرسانی زنده")
                            }
                        } else {
                            "${visibleEntries.size} of $totalCount entries" +
                                if (isPaused) " • Paused" else " • Live"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isPaused) LogWarningYellow else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Compact action buttons (each preserves 48.dp touch target)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTogglePause,
                        modifier = Modifier.testTag("logs_pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) {
                                if (isPersian) "ادامه به‌روزرسانی" else "Resume"
                            } else {
                                if (isPersian) "توقف موقت" else "Pause"
                            },
                            tint = if (isPaused) LogWarningYellow else tokens.accentGlow,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = { autoScroll = !autoScroll },
                        modifier = Modifier.testTag("logs_autoscroll_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerticalAlignBottom,
                            contentDescription = if (isPersian) "اسکرول خودکار" else "Auto-scroll",
                            tint = if (autoScroll) tokens.accentGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val text = LiveLogStore.exportAsText(visibleEntries)
                            clipboard.setText(AnnotatedString(text))
                            Toast.makeText(
                                context,
                                if (isPersian) "تمام گزارش‌های نمایش‌داده‌شده کپی شدند." else "Visible logs copied.",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.testTag("logs_copy_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = if (isPersian) "کپی همه" else "Copy all",
                            tint = tokens.accentGlow,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                            exportLauncher.launch("king_vpn_logs_$stamp.txt")
                        },
                        modifier = Modifier.testTag("logs_export_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = if (isPersian) "خروجی TXT" else "Export TXT",
                            tint = tokens.accentGlow,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = onClearLogs,
                        modifier = Modifier.testTag("logs_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = if (isPersian) "پاک کردن گزارش‌ها" else "Clear logs",
                            tint = LogErrorRed,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Search box
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        if (isPersian) "جستجو در پیام، بخش یا سطح گزارش..."
                        else "Search logs..."
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                    focusedBorderColor = tokens.accentGlow,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("logs_search_input")
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Severity quick filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LogSeverityFilter.entries.forEach { sev ->
                    FilterChip(
                        selected = severityFilter == sev,
                        onClick = { severityFilter = sev },
                        label = { Text(if (isPersian) sev.titleFa else sev.titleEn) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = when (sev) {
                                LogSeverityFilter.ERRORS_ONLY -> LogErrorRed.copy(alpha = 0.25f)
                                LogSeverityFilter.WARNINGS_AND_ERRORS -> LogWarningYellow.copy(alpha = 0.25f)
                                else -> tokens.secondaryGlow.copy(alpha = 0.28f)
                            },
                            selectedLabelColor = when (sev) {
                                LogSeverityFilter.ERRORS_ONLY -> LogErrorRed
                                LogSeverityFilter.WARNINGS_AND_ERRORS -> LogWarningYellow
                                else -> tokens.accentGlow
                            }
                        )
                    )
                }
            }

            // Category filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text(if (isPersian) "همه دسته‌ها" else "All") }
                )
                LogCategory.entries.forEach { cat ->
                    val catColor = categoryColor(cat)
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = catColor.copy(alpha = 0.22f),
                            selectedLabelColor = catColor
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Terminal Glass Panel
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 96.dp),
                shape = RoundedCornerShape(22.dp),
                contentPadding = 0.dp
            ) {
                if (visibleEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = tokens.accentGlow.copy(alpha = 0.65f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (totalCount == 0) {
                                    if (isPersian) "هنوز رویدادی ثبت نشده است" else "No logs yet"
                                } else {
                                    if (isPersian) "گزارشی مطابق فیلتر انتخاب‌شده یافت نشد" else "No matching logs"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isPersian) "پیام‌های واقعی موتور VPN، DNS و شبکه در این بخش نمایش داده می‌شوند (اطلاعات حساس به‌صورت خودکار حذف می‌شوند)."
                                else "Real engine, DNS, and network events appear here with secrets redacted.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(visibleEntries, key = { it.id }) { entry ->
                            LogEntryTerminalRow(
                                entry = entry,
                                isPersian = isPersian,
                                onCopy = {
                                    val line = LiveLogStore.formatEntryLine(entry)
                                    clipboard.setText(AnnotatedString(line))
                                    Toast.makeText(
                                        context,
                                        if (isPersian) "پیام گزارش کپی شد." else "Log entry copied.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogEntryTerminalRow(
    entry: LogEntry,
    isPersian: Boolean,
    onCopy: () -> Unit
) {
    val accent = categoryColor(entry.category)
    val isError = entry.category == LogCategory.ERROR
    val isWarning = entry.category == LogCategory.WARNING

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    isError -> LogErrorRed.copy(alpha = 0.14f)
                    isWarning -> LogWarningYellow.copy(alpha = 0.08f)
                    else -> Color.White.copy(alpha = 0.04f)
                }
            )
            .border(
                width = 1.dp,
                color = when {
                    isError -> LogErrorRed.copy(alpha = 0.50f)
                    isWarning -> LogWarningYellow.copy(alpha = 0.30f)
                    else -> accent.copy(alpha = 0.18f)
                },
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onCopy)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // Keep technical log header strictly LTR monospace for readability
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "[${LiveLogStore.formatTimestamp(entry.timestampMs)}]",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.20f)
                    ) {
                        Text(
                            text = entry.category.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = entry.component,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        ),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = if (isPersian) "کپی پیام" else "Copy entry",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(14.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                ),
                color = if (isError) Color(0xFFFFC5CC) else Color(0xFFE8F0FF)
            )
        }

        if (!entry.persianHint.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "راهنما: ${entry.persianHint}",
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) LogErrorRed else LogWarningYellow
            )
        }
    }
}

private fun categoryColor(category: LogCategory): Color = when (category) {
    LogCategory.INFO -> LogInfoBlue
    LogCategory.WARNING -> LogWarningYellow
    LogCategory.ERROR -> LogErrorRed
    LogCategory.DEBUG -> LogDebugGray
    LogCategory.CONNECTION -> LogConnectionCyan
    LogCategory.DNS -> LogDnsPurple
    LogCategory.NETWORK -> LogNetworkGreen
    LogCategory.SYSTEM -> LogSystemSky
}
