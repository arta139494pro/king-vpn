package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ServerSummary
import com.example.model.TunnelHealthStatus
import com.example.model.VpnConnectionState
import com.example.model.VpnStats
import com.example.ui.components.GlassCard
import com.example.ui.components.PowerOrbButton
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.RoyalCrownLogo
import com.example.ui.components.StatusDot
import com.example.ui.theme.ConnectedEmerald
import com.example.ui.theme.ConnectingAmber
import com.example.ui.theme.DisconnectingSlate
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassTokens
import com.example.util.SpeedFormatter

@Composable
fun HomeScreen(
    connectionState: VpnConnectionState,
    healthStatus: TunnelHealthStatus,
    statusNote: String?,
    selectedServer: ServerSummary?,
    stats: VpnStats,
    errorMessage: String?,
    isPersian: Boolean,
    dnsLabel: String,
    onPowerClick: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val stateColor = when (connectionState) {
        VpnConnectionState.CONNECTED -> ConnectedEmerald
        VpnConnectionState.CONNECTING -> ConnectingAmber
        VpnConnectionState.DISCONNECTING -> DisconnectingSlate
        VpnConnectionState.ERROR -> ErrorCrimson
        VpnConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header bar: Royal crown logo + Settings shortcut
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoyalCrownLogo(isPersian = isPersian)
                GlassCard(
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = 0.dp,
                    modifier = Modifier.size(48.dp),
                    onClick = onOpenSettings
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = if (isPersian) "تنظیمات" else "Settings",
                            tint = tokens.accentGlow,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Compact real connection status pill
            GlassCard(
                shape = RoundedCornerShape(50),
                borderHighlight = stateColor.copy(alpha = 0.55f),
                contentPadding = 0.dp,
                modifier = Modifier.testTag("home_status_pill")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(color = stateColor)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = connectionState.label(isPersian),
                            style = MaterialTheme.typography.labelLarge,
                            color = stateColor
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (connectionState == VpnConnectionState.CONNECTED) {
                                SpeedFormatter.formatDuration(stats.durationSeconds)
                            } else {
                                "--:--:--"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Real engine error banner (never hides failed tunnels)
            AnimatedVisibility(
                visible = !errorMessage.isNullOrBlank(),
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut()
            ) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .testTag("error_banner"),
                    borderHighlight = ErrorCrimson.copy(alpha = 0.7f),
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = ErrorCrimson,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = if (isPersian) "بستن" else "Dismiss",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Real in-tunnel verification note (distinguishes verified internet, HTTP 403, or warning)
            AnimatedVisibility(
                visible = connectionState == VpnConnectionState.CONNECTED && !statusNote.isNullOrBlank(),
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut()
            ) {
                val noteColor = when (healthStatus) {
                    TunnelHealthStatus.VERIFIED -> ConnectedEmerald
                    TunnelHealthStatus.REACHABLE_HTTP_403 -> ConnectingAmber
                    TunnelHealthStatus.UNREACHABLE_WARNING -> ErrorCrimson
                    else -> tokens.accentGlow
                }
                val noteIcon = when (healthStatus) {
                    TunnelHealthStatus.VERIFIED -> Icons.Rounded.VerifiedUser
                    TunnelHealthStatus.UNREACHABLE_WARNING -> Icons.Rounded.ErrorOutline
                    else -> Icons.Rounded.Info
                }
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .testTag("health_status_banner"),
                    borderHighlight = noteColor.copy(alpha = 0.6f),
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = noteIcon,
                            contentDescription = null,
                            tint = noteColor,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = statusNote.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Iconic circular Liquid Glass connection button
            PowerOrbButton(
                state = connectionState,
                isPersian = isPersian,
                onClick = onPowerClick
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Current selected server card (quick access to server management)
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_server_card"),
                onClick = onOpenServers,
                contentPadding = 16.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedServer?.countryFlag != null) {
                        Text(
                            text = selectedServer.countryFlag,
                            style = MaterialTheme.typography.headlineMedium
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = null,
                            tint = tokens.accentGlow,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPersian) "سرور انتخاب‌شده" else "Selected Server",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = selectedServer?.name
                                ?: if (isPersian) "هنوز سروری اضافه نشده است" else "No server configured yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (selectedServer != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ProtocolBadge(text = selectedServer.protocol.badgeTag, tint = tokens.accentGlow)
                                selectedServer.latencyMs?.let { ping ->
                                    ProtocolBadge(
                                        text = "$ping ms",
                                        tint = when {
                                            ping < 160 -> ConnectedEmerald
                                            ping < 380 -> ConnectingAmber
                                            else -> ErrorCrimson
                                        }
                                    )
                                }
                                Text(
                                    text = "DNS $dnsLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            TextButton(
                                onClick = onOpenServers,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = if (isPersian) "افزودن یا وارد کردن پیکربندی" else "Import configuration",
                                    color = tokens.accentGlow,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = if (isPersian) "مدیریت سرورها" else "Manage Servers",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Real Download & Upload speed + total traffic cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SpeedStatCard(
                    label = if (isPersian) "دانلود" else "Download",
                    speed = SpeedFormatter.formatSpeed(stats.downloadSpeedBytesPerSec),
                    totalLabel = if (isPersian) "دریافتی" else "Received",
                    totalValue = SpeedFormatter.formatBytes(stats.totalReceivedBytes),
                    icon = Icons.Rounded.ArrowDownward,
                    accent = ConnectedEmerald,
                    modifier = Modifier.weight(1f)
                )
                SpeedStatCard(
                    label = if (isPersian) "آپلود" else "Upload",
                    speed = SpeedFormatter.formatSpeed(stats.uploadSpeedBytesPerSec),
                    totalLabel = if (isPersian) "ارسالی" else "Sent",
                    totalValue = SpeedFormatter.formatBytes(stats.totalTransmittedBytes),
                    icon = Icons.Rounded.ArrowUpward,
                    accent = tokens.accentGlow,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick access shortcut to Live Logs ("گزارش لحظه‌ای")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_logs_shortcut"),
                onClick = onOpenLogs,
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = tokens.accentGlow,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPersian) "گزارش لحظه‌ای موتور" else "Live Engine Logs",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isPersian) "مشاهده رویدادهای واقعی اتصال، DNS و شبکه"
                            else "View live redacted connection, DNS & network events",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = if (isPersian) "باز کردن گزارش‌ها" else "Open Logs",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedStatCard(
    label: String,
    speed: String,
    totalLabel: String,
    totalValue: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        contentPadding = 14.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = speed,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "$totalLabel: $totalValue",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
