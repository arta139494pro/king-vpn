package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.DnsPreset
import com.example.model.ThemeMode
import com.example.ui.components.GlassCard
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.glassTokensFor

@Composable
fun SettingsScreen(
    settings: AppSettings,
    totalLogCount: Int,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onAutoConnectChange: (Boolean) -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onDnsPresetChange: (DnsPreset) -> Unit,
    onSaveCustomDns: (String) -> Boolean,
    onShowNotificationChange: (Boolean) -> Unit,
    onEnableIpv6Change: (Boolean) -> Unit,
    onOpenAppBypass: () -> Unit,
    onOpenLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onClearAllConfigs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPersian = settings.language == AppLanguage.PERSIAN
    val tokens = LocalGlassTokens.current

    var showCustomDnsDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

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
            Text(
                text = if (isPersian) "تنظیمات" else "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Appearance & Language
            GlassCard(contentPadding = 16.dp) {
                SectionHeader(Icons.Rounded.Language, if (isPersian) "زبان برنامه" else "Language", tokens.accentGlow)
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { onLanguageChange(lang) },
                            label = { Text(lang.displayName) },
                            modifier = Modifier.testTag("lang_${lang.code}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(14.dp))

                SectionHeader(Icons.Rounded.Palette, if (isPersian) "پوسته ظاهری" else "Theme", tokens.accentGlow)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isPersian) "تغییر پوسته بدون قطع شدن اتصال VPN انجام می‌شود"
                    else "Switching themes never interrupts an active VPN tunnel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                val themeRows = remember { ThemeMode.entries.chunked(2) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    themeRows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { mode ->
                                ThemePreviewTile(
                                    mode = mode,
                                    selected = settings.themeMode == mode,
                                    isPersian = isPersian,
                                    onClick = { onThemeChange(mode) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Connection behavior
            GlassCard(contentPadding = 16.dp) {
                ToggleSettingRow(
                    icon = Icons.Rounded.PowerSettingsNew,
                    title = if (isPersian) "اتصال خودکار" else "Auto-Connect",
                    subtitle = if (isPersian) "اتصال خودکار به آخرین سرور هنگام باز کردن برنامه"
                    else "Connect to selected server on launch",
                    checked = settings.autoConnect,
                    onCheckedChange = onAutoConnectChange,
                    testTag = "switch_auto_connect"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = 0.08f))
                ToggleSettingRow(
                    icon = Icons.Rounded.RestartAlt,
                    title = if (isPersian) "شروع همراه با راه‌اندازی گوشی" else "Start on Boot",
                    subtitle = if (isPersian) "نیازمند تأیید قبلی مجوز VPN اندروید"
                    else "Requires prior Android VPN permission",
                    checked = settings.startOnBoot,
                    onCheckedChange = onStartOnBootChange,
                    testTag = "switch_start_boot"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = 0.08f))
                ToggleSettingRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = if (isPersian) "اعلان وضعیت VPN" else "VPN Notification",
                    subtitle = if (isPersian) "نمایش سرعت و دکمه قطع اتصال در نوار اعلان"
                    else "Show live speed & disconnect action",
                    checked = settings.showNotification,
                    onCheckedChange = onShowNotificationChange,
                    testTag = "switch_notification"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = 0.08f))
                ToggleSettingRow(
                    icon = Icons.Rounded.Wifi,
                    title = if (isPersian) "مسیریابی IPv6" else "IPv6 Tunnel Routing",
                    subtitle = if (isPersian) "فعال‌سازی مسیر ::/0 در صورت پشتیبانی شبکه"
                    else "Enable ::/0 tunnel routing when supported",
                    checked = settings.enableIpv6,
                    onCheckedChange = onEnableIpv6Change,
                    testTag = "switch_ipv6"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = 0.08f))
                val bypassCount = settings.bypassedPackages.size
                ClickableSettingRow(
                    icon = Icons.Rounded.CallSplit,
                    title = if (isPersian) "جداکننده برنامه‌ها" else "App Bypass",
                    subtitle = if (isPersian) {
                        if (bypassCount == 0) "همه برنامه‌ها از تونل VPN عبور می‌کنند • انتخاب برنامه‌ها برای اتصال مستقیم"
                        else "$bypassCount برنامه از تونل VPN مستثنی شده (اتصال مستقیم)"
                    } else {
                        if (bypassCount == 0) "All apps use VPN • Pick apps to connect directly"
                        else "$bypassCount app(s) bypassing VPN (direct connection)"
                    },
                    iconTint = tokens.accentGlow,
                    showChevron = true,
                    testTag = "setting_app_bypass",
                    horizontalPadding = 0.dp,
                    onClick = onOpenAppBypass
                )
            }

            // DNS settings
            GlassCard(contentPadding = 16.dp) {
                SectionHeader(Icons.Rounded.Dns, if (isPersian) "تنظیمات DNS" else "DNS Preferences", tokens.accentGlow)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isPersian) "DNS فعال: ${settings.resolveDnsServers().joinToString(" , ")}"
                    else "Active DNS: ${settings.resolveDnsServers().joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = tokens.accentGlow
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DnsPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.dnsPreset == preset,
                            onClick = {
                                if (preset == DnsPreset.CUSTOM) showCustomDnsDialog = true
                                else onDnsPresetChange(preset)
                            },
                            label = { Text(if (isPersian) preset.titleFa else preset.titleEn) }
                        )
                    }
                }
            }

            // Storage, Logs, Privacy & About
            GlassCard(contentPadding = 8.dp) {
                ClickableSettingRow(
                    icon = Icons.Rounded.Terminal,
                    title = if (isPersian) "مدیریت گزارش‌ها" else "Log Management",
                    subtitle = if (isPersian) "$totalLogCount رویداد ثبت‌شده • مشاهده گزارش لحظه‌ای"
                    else "$totalLogCount entries recorded • Open Live Logs",
                    iconTint = tokens.accentGlow,
                    onClick = onOpenLogs
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp), color = Color.White.copy(alpha = 0.08f))
                ClickableSettingRow(
                    icon = Icons.Rounded.DeleteForever,
                    title = if (isPersian) "پاک کردن گزارش‌ها" else "Clear Diagnostic Logs",
                    subtitle = if (isPersian) "حذف تمام پیام‌های ثبت‌شده در حافظه"
                    else "Remove buffered diagnostic logs",
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onClearLogs
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp), color = Color.White.copy(alpha = 0.08f))
                ClickableSettingRow(
                    icon = Icons.Rounded.DeleteForever,
                    title = if (isPersian) "پاک‌سازی حافظه پیکربندی‌ها" else "Clear Configuration Storage",
                    subtitle = if (isPersian) "حذف تمامی سرورهای رمزنگاری‌شده از دستگاه"
                    else "Remove all encrypted server configs locally",
                    iconTint = ErrorCrimson,
                    titleColor = ErrorCrimson,
                    onClick = { showClearDialog = true }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp), color = Color.White.copy(alpha = 0.08f))
                ClickableSettingRow(
                    icon = Icons.Rounded.Policy,
                    title = if (isPersian) "حریم خصوصی و امنیت" else "Privacy Policy",
                    subtitle = if (isPersian) "نحوه رمزنگاری و ذخیره‌سازی محلی داده‌ها"
                    else "How configs are encrypted & kept local",
                    iconTint = tokens.accentGlow,
                    onClick = { showPrivacyDialog = true }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp), color = Color.White.copy(alpha = 0.08f))
                ClickableSettingRow(
                    icon = Icons.Rounded.Info,
                    title = if (isPersian) "درباره KING VPN" else "About KING VPN",
                    subtitle = if (isPersian) "موتور xray-rust-mobile"
                    else "xray-rust-mobile engine",
                    iconTint = tokens.accentGlow,
                    onClick = { showAboutDialog = true }
                )
            }
        }
    }

    if (showCustomDnsDialog) {
        var dnsInput by remember { mutableStateOf(settings.customDns.ifBlank { "1.1.1.1, 8.8.8.8" }) }
        AlertDialog(
            onDismissRequest = { showCustomDnsDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(if (isPersian) "DNS سفارشی" else "Custom DNS") },
            text = {
                OutlinedTextField(
                    value = dnsInput,
                    onValueChange = { dnsInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(if (isPersian) "نشانی IP (با ویرگول جدا کنید)" else "IPv4/IPv6 (comma separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (onSaveCustomDns(dnsInput)) showCustomDnsDialog = false
                }) {
                    Text(if (isPersian) "ذخیره" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDnsDialog = false }) {
                    Text(if (isPersian) "انصراف" else "Cancel")
                }
            }
        )
    }

    if (showClearDialog) {
        ConfirmActionDialog(
            title = if (isPersian) "پاک‌سازی کامل پیکربندی‌ها" else "Clear All Configurations",
            message = if (isPersian) "تمام سرورهای رمزنگاری‌شده از حافظه دستگاه حذف می‌شوند. این عملیات غیرقابل بازگشت است."
            else "All locally encrypted configurations will be deleted permanently.",
            confirmLabel = if (isPersian) "پاک‌سازی" else "Clear All",
            cancelLabel = if (isPersian) "انصراف" else "Cancel",
            onDismiss = { showClearDialog = false },
            onConfirm = {
                onClearAllConfigs()
                showClearDialog = false
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(if (isPersian) "سیاست حریم خصوصی KING VPN" else "KING VPN Privacy Policy") },
            text = {
                Text(
                    text = if (isPersian) {
                        "• تمامی پیکربندی‌های واردشده با رمزنگاری AES-256-GCM در Android Keystore به‌صورت کاملاً محلی روی دستگاه ذخیره می‌شوند.\n\n" +
                            "• هیچ پیکربندی یا اطلاعات خصوصی به سرورهای شخص ثالث آپلود یا ارسال نمی‌شود (مگر زمانی که خودتان یک لینک اشتراک HTTPS را فراخوانی کنید).\n\n" +
                            "• اعتبارنامه‌ها و کلیدهای احراز هویت در لاگ‌ها ثبت نمی‌شوند.\n\n" +
                            "• هیچ نرم‌افزار VPN قادر به تضمین ناشناس ماندن کامل یا امنیت مطلق نیست؛ امنیت نهایی به اعتبار سرور مقصد و تنظیمات شبکه شما نیز وابسته است."
                    } else {
                        "• All imported configurations are encrypted locally using Android Keystore AES-256-GCM.\n\n" +
                            "• Private configs are never uploaded to any external service (except when you explicitly fetch an HTTPS subscription URL).\n\n" +
                            "• Authentication credentials and private keys are never logged.\n\n" +
                            "• No VPN client guarantees complete anonymity or perfect security; overall security depends on your chosen server and network conditions."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { showPrivacyDialog = false }) {
                    Text(if (isPersian) "متوجه شدم" else "Understood")
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("KING VPN") },
            text = {
                Text(
                    text = if (isPersian) {
                        "موتور شبکه: xray-rust-mobile (نسخه 0.12.0)\n" +
                            "مجوز هسته: Mozilla Public License 2.0 (MPL 2.0)\n\n" +
                            "پروتکل‌های قابل تحلیل توسط موتور: VLESS، VMess، Trojan، Shadowsocks (2022)، Hysteria 2، WireGuard، SOCKS5 و HTTP.\n\n" +
                            "تمامی اتصالات، خطاها، سرعت و آمار ترافیک مستقیماً از تونل واقعی VPNService اندروید خوانده می‌شوند.\n\n" +
                            "ساخته شده توسط آرتا یوسف پور"
                    } else {
                        "VPN Engine: xray-rust-mobile (0.12.0)\n" +
                            "License: Mozilla Public License 2.0 (MPL 2.0)\n\n" +
                            "Protocols supported by the engine importer: VLESS, VMess, Trojan, Shadowsocks (2022), Hysteria 2, WireGuard, SOCKS5, and HTTP.\n\n" +
                            "All connection states, errors, speeds, and traffic counters come directly from the native Android VPNService tunnel.\n\n" +
                            "ساخته شده توسط آرتا یوسف پور"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { showAboutDialog = false }) {
                    Text(if (isPersian) "بستن" else "Close")
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(icon: ImageVector, title: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ToggleSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LocalGlassTokens.current.accentGlow,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ClickableSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    showChevron: Boolean = false,
    testTag: String? = null,
    horizontalPadding: androidx.compose.ui.unit.Dp = 8.dp,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ThemePreviewTile(
    mode: ThemeMode,
    selected: Boolean,
    isPersian: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preview = glassTokensFor(mode)
    val borderColor = if (selected) preview.accentGlow else preview.borderTop.copy(alpha = 0.45f)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(preview.backgroundTop, preview.cardTop)
                )
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("theme_${mode.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(preview.secondaryGlow)
                )
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(preview.accentGlow)
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = if (isPersian) "انتخاب شده" else "Selected",
                    tint = preview.accentGlow,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isPersian) mode.titleFa else mode.titleEn,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = mode.descFa,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
