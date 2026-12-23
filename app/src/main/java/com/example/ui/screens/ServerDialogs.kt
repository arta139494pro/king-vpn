package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import com.example.model.ManualServerDraft
import com.example.model.ServerSummary
import com.example.model.VpnProtocol
import com.example.ui.theme.ErrorCrimson

@Composable
fun ImportConfigDialog(
    isPersian: Boolean,
    isImporting: Boolean,
    onDismiss: () -> Unit,
    onImport: (String, onValidationError: (String) -> Unit) -> Unit,
    onPickJsonFile: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var inlineError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (isPersian) "افزودن کانفیگ VLESS / JSON / اشتراک" else "Import VLESS / JSON / Subscription",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPersian) {
                        "یک یا چند لینک (VLESS، VMess، Trojan، SS)، محتوای کامل JSON یا لینک اشتراک HTTPS را وارد کنید:"
                    } else {
                        "Paste one or more share links (VLESS, VMess, Trojan, SS), a raw Xray JSON config, or an HTTPS subscription URL:"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; inlineError = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 220.dp)
                        .testTag("import_config_input"),
                    placeholder = {
                        Text("vless://...  •  { \"outbounds\": [...] }  •  https://...")
                    },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 10
                )
                TextButton(
                    onClick = onPickJsonFile,
                    enabled = !isImporting,
                    modifier = Modifier.testTag("pick_json_file_button")
                ) {
                    Text(
                        text = if (isPersian) "انتخاب فایل JSON از حافظه دستگاه" else "Pick .json Config File",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (!inlineError.isNullOrBlank()) {
                    Text(
                        text = inlineError.orEmpty(),
                        color = ErrorCrimson,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(input) { err -> inlineError = err } },
                enabled = input.isNotBlank() && !isImporting,
                modifier = Modifier.testTag("import_config_submit")
            ) {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(if (isPersian) "اعتبارسنجی و ذخیره" else "Validate & Import")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isImporting) {
                Text(if (isPersian) "انصراف" else "Cancel")
            }
        }
    )
}

@Composable
fun ManualConfigDialog(
    isPersian: Boolean,
    isImporting: Boolean,
    onDismiss: () -> Unit,
    onSave: (ManualServerDraft, onError: (String) -> Unit) -> Unit
) {
    val supported = listOf(VpnProtocol.VLESS, VpnProtocol.VMESS, VpnProtocol.TROJAN, VpnProtocol.SHADOWSOCKS)
    var draft by remember { mutableStateOf(ManualServerDraft()) }
    var formError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (isPersian) "افزودن دستی سرور" else "Add Server Manually",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    supported.forEach { proto ->
                        FilterChip(
                            selected = draft.protocol == proto,
                            onClick = { draft = draft.copy(protocol = proto); formError = null },
                            label = { Text(proto.displayName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { draft = draft.copy(name = it) },
                    label = { Text(if (isPersian) "نام دلخواه سرور" else "Custom Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.host,
                        onValueChange = { draft = draft.copy(host = it); formError = null },
                        label = { Text(if (isPersian) "نشانی / IP" else "Host / IP") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.8f)
                    )
                    OutlinedTextField(
                        value = draft.port,
                        onValueChange = { draft = draft.copy(port = it.filter(Char::isDigit)); formError = null },
                        label = { Text(if (isPersian) "پورت" else "Port") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = draft.secret,
                    onValueChange = { draft = draft.copy(secret = it); formError = null },
                    label = {
                        Text(
                            when (draft.protocol) {
                                VpnProtocol.VLESS, VpnProtocol.VMESS -> "UUID"
                                VpnProtocol.TROJAN -> if (isPersian) "رمز عبور" else "Password"
                                else -> if (isPersian) "کلید (Base64 برای SS2022)" else "Key / Password"
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (draft.protocol == VpnProtocol.SHADOWSOCKS) {
                    OutlinedTextField(
                        value = draft.ssMethod,
                        onValueChange = { draft = draft.copy(ssMethod = it) },
                        label = { Text(if (isPersian) "روش رمزنگاری" else "Cipher Method") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val securities = if (draft.protocol == VpnProtocol.VLESS) listOf("tls", "reality", "none")
                        else listOf("tls", "none")
                        securities.forEach { sec ->
                            FilterChip(
                                selected = draft.security == sec,
                                onClick = { draft = draft.copy(security = sec) },
                                label = { Text(sec.uppercase()) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("tcp", "ws", "grpc").forEach { tr ->
                            FilterChip(
                                selected = draft.transport == tr,
                                onClick = { draft = draft.copy(transport = tr) },
                                label = { Text(tr.uppercase()) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draft.sni,
                        onValueChange = { draft = draft.copy(sni = it) },
                        label = { Text("SNI / Host") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (draft.transport != "tcp") {
                        OutlinedTextField(
                            value = draft.path,
                            onValueChange = { draft = draft.copy(path = it) },
                            label = { Text(if (draft.transport == "grpc") "Service Name" else "Path") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (draft.protocol == VpnProtocol.VLESS && draft.security == "reality") {
                        OutlinedTextField(
                            value = draft.realityPublicKey,
                            onValueChange = { draft = draft.copy(realityPublicKey = it) },
                            label = { Text("REALITY Public Key (pbk)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = draft.realityShortId,
                            onValueChange = { draft = draft.copy(realityShortId = it) },
                            label = { Text("REALITY Short ID (sid)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (!formError.isNullOrBlank()) {
                    Text(
                        text = formError.orEmpty(),
                        color = ErrorCrimson,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft) { err -> formError = err } },
                enabled = !isImporting,
                modifier = Modifier.testTag("manual_config_save")
            ) {
                Text(if (isPersian) "ذخیره امن" else "Save Encrypted")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isImporting) {
                Text(if (isPersian) "انصراف" else "Cancel")
            }
        }
    )
}

@Composable
fun RenameServerDialog(
    server: ServerSummary,
    isPersian: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(server.id) { mutableStateOf(server.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = { Text(if (isPersian) "تغییر نام سرور" else "Rename Server") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (isPersian) "نام جدید" else "New name") }
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text(if (isPersian) "ثبت" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isPersian) "انصراف" else "Cancel")
            }
        }
    )
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    isDestructive: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (isDestructive) ButtonDefaults.buttonColors(containerColor = ErrorCrimson)
                else ButtonDefaults.buttonColors()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel)
            }
        }
    )
}

/**
 * Mandatory Liquid Glass custom naming dialog shown whenever the user imports a valid configuration.
 * Never saves an empty name silently.
 */
@Composable
fun NameConfigDialog(
    config: com.example.parser.ParsedServerConfig,
    currentIndex: Int,
    totalCount: Int,
    isPersian: Boolean,
    onSaveSingle: (String, onError: (String) -> Unit) -> Unit,
    onSaveAllWithPrefix: (String, onError: (String) -> Unit) -> Unit,
    onSkip: () -> Unit,
    onCancelAll: () -> Unit
) {
    var nameInput by remember(config.fingerprint) { mutableStateOf("") }
    var inlineError by remember(config.fingerprint) { mutableStateOf<String?>(null) }

    // Safe suggestion extracted from config remark (ignored if it looks like a raw link)
    val suggestedRemark = config.name.takeIf {
        it.isNotBlank() && !it.contains("://") && !it.startsWith("{")
    }

    AlertDialog(
        onDismissRequest = onCancelAll,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(26.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isPersian) "برای این کانفیگ یک نام انتخاب کنید"
                    else "Choose a Name for This Config",
                    style = MaterialTheme.typography.titleLarge
                )
                if (totalCount > 1) {
                    Text(
                        text = if (isPersian) "کانفیگ $currentIndex از $totalCount"
                        else "Config $currentIndex of $totalCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.ui.components.ProtocolBadge(
                        text = config.protocol.badgeTag,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    config.securityTag?.let { sec ->
                        com.example.ui.components.ProtocolBadge(
                            text = sec,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    config.transportTag?.let { tr ->
                        com.example.ui.components.ProtocolBadge(
                            text = tr,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        inlineError = null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = {
                        Text(
                            if (isPersian) "نام دلخواه (مثال: سرور آلمان من)"
                            else "Custom Name (e.g. My Germany Server)"
                        )
                    },
                    isError = !inlineError.isNullOrBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_config_name_input")
                )

                if (suggestedRemark != null) {
                    FilterChip(
                        selected = nameInput == suggestedRemark,
                        onClick = {
                            nameInput = suggestedRemark
                            inlineError = null
                        },
                        label = {
                            Text(
                                text = if (isPersian) "استفاده از پیشنهاد: $suggestedRemark"
                                else "Use remark: $suggestedRemark",
                                maxLines = 1
                            )
                        }
                    )
                }

                if (!inlineError.isNullOrBlank()) {
                    Text(
                        text = inlineError.orEmpty(),
                        color = ErrorCrimson,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (totalCount > 1) {
                    TextButton(
                        onClick = { onSaveAllWithPrefix(nameInput) { err -> inlineError = err } },
                        modifier = Modifier.testTag("save_batch_prefix_button")
                    ) {
                        Text(
                            if (isPersian) "ذخیره همه ($totalCount) با این نام + شماره"
                            else "Save all ($totalCount) with prefix"
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveSingle(nameInput) { err -> inlineError = err } },
                modifier = Modifier.testTag("save_custom_config_name_button")
            ) {
                Text(if (isPersian) "ذخیره" else "Save")
            }
        },
        dismissButton = {
            Row {
                if (totalCount > 1) {
                    TextButton(onClick = onSkip) {
                        Text(if (isPersian) "رد کردن" else "Skip")
                    }
                }
                TextButton(onClick = onCancelAll) {
                    Text(if (isPersian) "انصراف" else "Cancel")
                }
            }
        }
    )
}

/**
 * Displays safe, non-sensitive server metadata. Credentials, UUIDs, private keys, and raw URLs
 * are intentionally omitted.
 */
@Composable
fun ServerDetailsDialog(
    server: ServerSummary,
    isConnected: Boolean,
    isPersian: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = { Text(server.name, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow(if (isPersian) "پروتکل" else "Protocol", server.protocol.displayName)
                DetailRow(if (isPersian) "میزبان" else "Host", server.host)
                DetailRow(if (isPersian) "پورت" else "Port", server.port.toString())
                server.securityTag?.let {
                    DetailRow(if (isPersian) "امنیت" else "Security", it)
                }
                server.transportTag?.let {
                    DetailRow(if (isPersian) "انتقال" else "Transport", it)
                }
                server.countryFlag?.let {
                    DetailRow(if (isPersian) "کشور" else "Country", it)
                }
                DetailRow(
                    if (isPersian) "وضعیت" else "Status",
                    if (isConnected) (if (isPersian) "متصل" else "Connected")
                    else (if (isPersian) "قطع شده" else "Disconnected")
                )
                DetailRow(
                    if (isPersian) "پینگ" else "Latency",
                    server.latencyMs?.let { "$it ms" } ?: (if (isPersian) "تست نشده" else "Untested")
                )
                DetailRow(
                    if (isPersian) "آخرین اتصال" else "Last Connected",
                    com.example.util.SpeedFormatter.formatTimestamp(server.lastConnectedAt, isPersian)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isPersian) "اطلاعات محرمانه (UUID، کلیدها و رمز عبور) به‌صورت رمزنگاری‌شده نگهداری می‌شوند و نمایش داده نمی‌شوند."
                    else "Credentials (UUIDs, keys, passwords) remain encrypted and hidden.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(if (isPersian) "بستن" else "Close")
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
