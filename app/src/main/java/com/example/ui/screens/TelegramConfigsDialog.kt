package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.telegram.TelegramExtractedConfig
import com.example.telegram.TelegramFetchState
import com.example.ui.components.GlassCard
import com.example.ui.components.ProtocolBadge
import com.example.ui.theme.ConnectedEmerald
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassTokens

/**
 * Liquid Glass dialog displaying extracted VPN configurations alongside the
 * displayed `@ConfingV2RaayNG` channel identifier.
 * Keeps UI copy strictly source-neutral and reuses the existing VPN engine flow.
 */
@Composable
fun TelegramConfigsDialog(
    state: TelegramFetchState,
    isPersian: Boolean,
    onRefresh: () -> Unit,
    onSelect: (TelegramExtractedConfig) -> Unit,
    onImportSingle: (TelegramExtractedConfig) -> Unit,
    onImportAll: () -> Unit,
    onConnectSelected: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val selectedItem = state.items.firstOrNull { it.parsed.fingerprint == state.selectedFingerprint }
    val newImportableCount = state.items.count { !it.isAlreadyImported }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(26.dp),
            borderHighlight = tokens.accentGlow.copy(alpha = 0.55f),
            contentPadding = 16.dp
        ) {
            // Header: Channel title + Refresh + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.secondaryGlow.copy(alpha = 0.22f))
                            .border(1.dp, tokens.accentGlow.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = null,
                            tint = tokens.accentGlow,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "@${state.channelUsername}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            state.isLoading -> if (isPersian) "در حال دریافت آخرین کانفیگ‌ها..." else "Fetching latest configurations..."
                            state.postId != null -> if (isPersian) {
                                "بروزرسانی ${state.postId.substringAfterLast('/')}" +
                                    (state.publishedAt?.take(16)?.replace('T', ' ')?.let { " • $it" } ?: "")
                            } else {
                                "Update ${state.postId.substringAfterLast('/')}"
                            }
                            else -> if (isPersian) "دریافت خودکار کانفیگ" else "Automatic Config Fetcher"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !state.isLoading,
                        modifier = Modifier.testTag("telegram_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = if (isPersian) "بروزرسانی" else "Refresh Configurations",
                            tint = tokens.accentGlow
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("telegram_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (isPersian) "بستن" else "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = tokens.accentGlow,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (isPersian) "در حال بررسی و استخراج آخرین کانفیگ‌های معتبر..."
                            else "Checking and extracting latest valid configurations...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                !state.errorMessage.isNullOrBlank() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(ErrorCrimson.copy(alpha = 0.12f))
                            .border(1.dp, ErrorCrimson.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = ErrorCrimson,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("telegram_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPersian) "تلاش مجدد" else "Retry")
                        }
                    }
                }

                state.items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isPersian) "کانفیگی برای نمایش وجود ندارد." else "No configurations available.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    state.statusNote?.takeIf { it.isNotBlank() }?.let { note ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.secondaryGlow.copy(alpha = 0.14f))
                                .border(1.dp, tokens.accentGlow.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Summary counters
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isPersian) {
                                "${state.items.size} کانفیگ معتبر استخراج شد"
                            } else {
                                "${state.items.size} valid configs found"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = ConnectedEmerald
                        )
                        if (state.duplicateCount > 0 || state.invalidLinkCount > 0) {
                            Text(
                                text = if (isPersian) {
                                    buildString {
                                        if (state.duplicateCount > 0) append("${state.duplicateCount} تکراری")
                                        if (state.duplicateCount > 0 && state.invalidLinkCount > 0) append(" • ")
                                        if (state.invalidLinkCount > 0) append("${state.invalidLinkCount} نامعتبر")
                                    }
                                } else {
                                    buildString {
                                        if (state.duplicateCount > 0) append("${state.duplicateCount} dup")
                                        if (state.duplicateCount > 0 && state.invalidLinkCount > 0) append(" • ")
                                        if (state.invalidLinkCount > 0) append("${state.invalidLinkCount} invalid")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.items, key = { it.parsed.fingerprint }) { item ->
                            val isSelected = item.parsed.fingerprint == state.selectedFingerprint
                            TelegramConfigItemCard(
                                item = item,
                                isSelected = isSelected,
                                isPersian = isPersian,
                                onSelect = { onSelect(item) },
                                onImport = { onImportSingle(item) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Bottom action buttons: Connect Selected + Import All
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onImportAll,
                            enabled = newImportableCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("telegram_import_all_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isPersian) "افزودن همه ($newImportableCount)" else "Import All ($newImportableCount)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = onConnectSelected,
                            enabled = selectedItem != null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("telegram_connect_selected_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ConnectedEmerald,
                                contentColor = Color(0xFF041410)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isPersian) "اتصال" else "Connect",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (!state.isLoading && state.items.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(if (isPersian) "بستن" else "Close")
                }
            }
        }
    }
}

@Composable
private fun TelegramConfigItemCard(
    item: TelegramExtractedConfig,
    isSelected: Boolean,
    isPersian: Boolean,
    onSelect: () -> Unit,
    onImport: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val cfg = item.parsed
    val borderColor = when {
        isSelected -> tokens.accentGlow
        item.isAlreadyImported -> ConnectedEmerald.copy(alpha = 0.45f)
        else -> tokens.borderTop.copy(alpha = 0.4f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isSelected) tokens.secondaryGlow.copy(alpha = 0.18f)
                else Color.White.copy(alpha = 0.04f)
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("telegram_config_item_${cfg.fingerprint.take(8)}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = if (isPersian) "انتخاب‌شده" else "Selected",
                        tint = tokens.accentGlow,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = cfg.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProtocolBadge(text = cfg.protocol.badgeTag, tint = tokens.accentGlow)
                cfg.securityTag?.let { sec ->
                    ProtocolBadge(text = sec, tint = MaterialTheme.colorScheme.primary)
                }
                cfg.transportTag?.let { tr ->
                    ProtocolBadge(text = tr, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${cfg.host}:${cfg.port}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (item.isAlreadyImported) {
            ProtocolBadge(
                text = if (isPersian) "موجود" else "Added",
                tint = ConnectedEmerald
            )
        } else {
            OutlinedButton(
                onClick = onImport,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("telegram_import_item_button")
            ) {
                Text(
                    text = if (isPersian) "افزودن" else "Import",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}
