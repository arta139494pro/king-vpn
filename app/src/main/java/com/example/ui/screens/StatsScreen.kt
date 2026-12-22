package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ServerSummary
import com.example.model.SpeedSample
import com.example.model.VpnConnectionState
import com.example.model.VpnStats
import com.example.ui.components.GlassCard
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.StatusDot
import com.example.ui.theme.ConnectedEmerald
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassTokens
import com.example.util.SpeedFormatter

@Composable
fun StatsScreen(
    connectionState: VpnConnectionState,
    selectedServer: ServerSummary?,
    stats: VpnStats,
    isPersian: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isConnected = connectionState == VpnConnectionState.CONNECTED

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isPersian) "آمار واقعی ترافیک" else "Traffic Statistics",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isPersian) "داده‌های مستقیم از شمارنده هسته تونل"
                        else "Direct counters from native TUN engine",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusDot(color = if (isConnected) ConnectedEmerald else MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Current selected server summary
            GlassCard(contentPadding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = null,
                            tint = tokens.accentGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = if (isPersian) "سرور انتخاب‌شده" else "Selected Server",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = selectedServer?.name
                                    ?: if (isPersian) "انتخاب نشده" else "None selected",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                    selectedServer?.let { srv ->
                        ProtocolBadge(text = srv.protocol.badgeTag, tint = tokens.accentGlow)
                    }
                }
            }

            // Live throughput sparkline card
            GlassCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = tokens.accentGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPersian) "نمودار سرعت لحظه‌ای" else "Live Throughput",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendDot(color = ConnectedEmerald, text = if (isPersian) "دانلود" else "DL")
                        LegendDot(color = tokens.accentGlow, text = if (isPersian) "آپلود" else "UL")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (stats.samples.size < 2) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isConnected) {
                                if (isPersian) "در حال دریافت نمونه‌های واقعی از تونل..."
                                else "Collecting live samples from tunnel..."
                            } else {
                                if (isPersian) "در حالت قطع اتصال هیچ آمار جعلی نمایش داده نمی‌شود."
                                else "No fabricated data shown while disconnected."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    ThroughputSparkline(
                        samples = stats.samples,
                        downloadColor = ConnectedEmerald,
                        uploadColor = tokens.accentGlow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    )
                }
            }

            // Speed & total cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricGlassCard(
                    title = if (isPersian) "سرعت دانلود" else "Download Speed",
                    value = SpeedFormatter.formatSpeed(stats.downloadSpeedBytesPerSec),
                    icon = Icons.Rounded.ArrowDownward,
                    accent = ConnectedEmerald,
                    modifier = Modifier.weight(1f)
                )
                MetricGlassCard(
                    title = if (isPersian) "سرعت آپلود" else "Upload Speed",
                    value = SpeedFormatter.formatSpeed(stats.uploadSpeedBytesPerSec),
                    icon = Icons.Rounded.ArrowUpward,
                    accent = tokens.accentGlow,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricGlassCard(
                    title = if (isPersian) "مجموع دریافتی" else "Total Received",
                    value = SpeedFormatter.formatBytes(stats.totalReceivedBytes),
                    icon = Icons.Rounded.ArrowDownward,
                    accent = ConnectedEmerald.copy(alpha = 0.85f),
                    modifier = Modifier.weight(1f)
                )
                MetricGlassCard(
                    title = if (isPersian) "مجموع ارسالی" else "Total Sent",
                    value = SpeedFormatter.formatBytes(stats.totalTransmittedBytes),
                    icon = Icons.Rounded.ArrowUpward,
                    accent = tokens.accentGlow.copy(alpha = 0.85f),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricGlassCard(
                    title = if (isPersian) "مدت اتصال" else "Duration",
                    value = if (isConnected) SpeedFormatter.formatDuration(stats.durationSeconds) else "--:--:--",
                    icon = Icons.Rounded.Schedule,
                    accent = tokens.secondaryGlow,
                    modifier = Modifier.weight(1f)
                )
                MetricGlassCard(
                    title = if (isPersian) "اتصالات فعال" else "Active Flows",
                    value = stats.activeConnections.toString(),
                    icon = Icons.Rounded.Hub,
                    accent = tokens.accentGlow,
                    modifier = Modifier.weight(1f)
                )
            }

            // Packet diagnostics card (raw native counters)
            GlassCard(contentPadding = 16.dp) {
                Text(
                    text = if (isPersian) "شمارنده بسته‌های تونل (TUN)" else "TUN Packet Counters",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                StatRow(if (isPersian) "بسته‌های ورودی" else "Inbound Packets", stats.inboundPackets.toString())
                StatRow(if (isPersian) "بسته‌های خروجی" else "Outbound Packets", stats.outboundPackets.toString())
                StatRow(if (isPersian) "بسته‌های حذف‌شده" else "Dropped Packets", stats.droppedPackets.toString())
            }

            GlassCard(
                shape = RoundedCornerShape(18.dp),
                contentPadding = 12.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isPersian) {
                            "تمامی مقادیر فوق مستقیماً از snapshot لحظه‌ای هسته xray-rust استخراج می‌شوند."
                        } else {
                            "All metrics above are read directly from the native xray-rust runtime snapshot."
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricGlassCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(color = color, modifier = Modifier.size(8.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ThroughputSparkline(
    samples: List<SpeedSample>,
    downloadColor: Color,
    uploadColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val maxVal = samples.maxOf { maxOf(it.downloadBytesPerSec, it.uploadBytesPerSec) }
            .coerceAtLeast(1024L)
            .toFloat()

        // Horizontal subtle grid lines
        for (i in 0..3) {
            val y = size.height * (i / 3f)
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val stepX = if (samples.size > 1) size.width / (samples.size - 1).toFloat() else size.width

        fun buildSeriesPath(selector: (SpeedSample) -> Long): Pair<Path, Path> {
            val line = Path()
            val fill = Path()
            samples.forEachIndexed { idx, sample ->
                val x = idx * stepX
                val ratio = (selector(sample).toFloat() / maxVal).coerceIn(0f, 1f)
                val y = size.height - (ratio * (size.height - 12.dp.toPx())) - 6.dp.toPx()
                if (idx == 0) {
                    line.moveTo(x, y)
                    fill.moveTo(x, size.height)
                    fill.lineTo(x, y)
                } else {
                    line.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            fill.lineTo((samples.size - 1) * stepX, size.height)
            fill.close()
            return line to fill
        }

        val (dlLine, dlFill) = buildSeriesPath { it.downloadBytesPerSec }
        val (ulLine, ulFill) = buildSeriesPath { it.uploadBytesPerSec }

        drawPath(
            path = dlFill,
            brush = Brush.verticalGradient(listOf(downloadColor.copy(alpha = 0.25f), Color.Transparent))
        )
        drawPath(
            path = ulFill,
            brush = Brush.verticalGradient(listOf(uploadColor.copy(alpha = 0.20f), Color.Transparent))
        )
        drawPath(
            path = dlLine,
            color = downloadColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = ulLine,
            color = uploadColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
