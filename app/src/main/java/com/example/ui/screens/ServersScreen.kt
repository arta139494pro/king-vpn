package com.example.ui.screens

import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ManualServerDraft
import com.example.model.ServerSortOption
import com.example.model.ServerSummary
import com.example.model.VpnConnectionState
import com.example.model.VpnProtocol
import com.example.telegram.TelegramExtractedConfig
import com.example.telegram.TelegramFetchState
import com.example.ui.components.GlassCard
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.StatusDot
import com.example.ui.theme.ConnectedEmerald
import com.example.ui.theme.ConnectingAmber
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassTokens
import com.example.util.SpeedFormatter

@Composable
fun ServersScreen(
    servers: List<ServerSummary>,
    selectedServerId: Long?,
    activeServerId: Long?,
    connectionState: VpnConnectionState,
    searchQuery: String,
    protocolFilter: VpnProtocol?,
    sortOption: ServerSortOption,
    testingServerIds: Set<Long>,
    isImporting: Boolean,
    isPersian: Boolean,
    onSearchChange: (String) -> Unit,
    onProtocolFilterChange: (VpnProtocol?) -> Unit,
    onSortChange: (ServerSortOption) -> Unit,
    onSelectServer: (ServerSummary) -> Unit,
    onImportRaw: (String, onFinished: ((com.example.model.ImportBatchResult) -> Unit)?) -> Unit,
    onImportJsonFile: (String, String?) -> Unit,
    onImportManual: (ManualServerDraft, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onOpenQrScanner: () -> Unit,
    onTestServer: (ServerSummary) -> Unit,
    onTestAll: () -> Unit,
    onRenameServer: (Long, String) -> Unit,
    onDeleteServer: (ServerSummary) -> Unit,
    telegramState: TelegramFetchState,
    onGetLatestTelegramConfigs: () -> Unit,
    onRefreshTelegramConfigs: () -> Unit = onGetLatestTelegramConfigs,
    onSelectTelegramConfig: (TelegramExtractedConfig) -> Unit,
    onImportTelegramConfig: (TelegramExtractedConfig) -> Unit,
    onImportAllTelegramConfigs: () -> Unit,
    onConnectTelegramConfig: () -> Unit,
    onDismissTelegramDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var showImportDialog by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ServerSummary?>(null) }
    var detailsTarget by remember { mutableStateOf<ServerSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<ServerSummary?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    val jsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        var displayName: String? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) displayName = c.getString(0)
            }
        }
        val content = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > 2 * 1024 * 1024) return@use null
                String(bytes, Charsets.UTF_8)
            }
        }.getOrNull()
        if (!content.isNullOrBlank()) {
            showImportDialog = false
            onImportJsonFile(content, displayName)
        } else {
            val msg = if (isPersian) {
                "خواندن فایل JSON ناموفق بود یا حجم فایل بیش از ۲ مگابایت است."
            } else {
                "Failed to read JSON file or file exceeds 2 MB limit."
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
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

            // Title + Ping All & Sort controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isPersian) "مدیریت سرورها" else "Servers",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isPersian) "${servers.size} پیکربندی ذخیره‌شده و رمزنگاری‌شده"
                        else "${servers.size} encrypted configurations",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTestAll,
                        modifier = Modifier.testTag("test_all_servers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NetworkCheck,
                            contentDescription = if (isPersian) "تست پینگ همه" else "Test All Latency",
                            tint = tokens.accentGlow
                        )
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = if (isPersian) "مرتب‌سازی" else "Sort",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            ServerSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(if (isPersian) option.titleFa else option.titleEn) },
                                    trailingIcon = if (sortOption == option) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = tokens.accentGlow,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        onSortChange(option)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick import actions row (Clipboard, QR, Link/JSON, File, Manual)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.ContentPaste,
                    label = if (isPersian) "کلیپ‌بورد" else "Paste",
                    onClick = {
                        val text = clipboard.getText()?.text.orEmpty()
                        if (text.isNotBlank()) onImportRaw(text, null)
                        else showImportDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_clipboard_button")
                )
                QuickActionTile(
                    icon = Icons.Rounded.QrCodeScanner,
                    label = if (isPersian) "QR" else "QR",
                    onClick = onOpenQrScanner,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_qr_button")
                )
                QuickActionTile(
                    icon = Icons.Rounded.AddLink,
                    label = if (isPersian) "لینک" else "Link",
                    onClick = { showImportDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_link_button")
                )
                QuickActionTile(
                    icon = Icons.Rounded.FileOpen,
                    label = "JSON",
                    onClick = {
                        jsonFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_json_file_button")
                )
                QuickActionTile(
                    icon = Icons.Rounded.Edit,
                    label = if (isPersian) "دستی" else "Manual",
                    onClick = { showManualDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_manual_button")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Automatic config fetcher button (displays @ConfingV2RaayNG)
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("get_latest_configs_button"),
                shape = RoundedCornerShape(18.dp),
                borderHighlight = tokens.accentGlow.copy(alpha = if (telegramState.isLoading) 0.3f else 0.55f),
                contentPadding = 12.dp,
                onClick = {
                    if (!telegramState.isLoading) onGetLatestTelegramConfigs()
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (telegramState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = tokens.accentGlow
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = null,
                            tint = tokens.accentGlow,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "GET LATEST CONFIGS",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface.copy(
                            alpha = if (telegramState.isLoading) 0.65f else 1f
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "(با فیلتر)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.accentGlow.copy(
                            alpha = if (telegramState.isLoading) 0.65f else 1f
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    ProtocolBadge(
                        text = "@ConfingV2RaayNG",
                        tint = tokens.accentGlow
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "(If you are in a restricted region, turn on your VPN.)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Search box
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        if (isPersian) "جستجو بر اساس نام، میزبان یا پروتکل..."
                        else "Search name, host, or protocol..."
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
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                    focusedBorderColor = tokens.accentGlow,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Protocol filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = protocolFilter == null,
                    onClick = { onProtocolFilterChange(null) },
                    label = { Text(if (isPersian) "همه" else "All") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tokens.secondaryGlow.copy(alpha = 0.28f),
                        selectedLabelColor = tokens.accentGlow
                    )
                )
                listOf(VpnProtocol.VLESS, VpnProtocol.VMESS, VpnProtocol.TROJAN, VpnProtocol.SHADOWSOCKS).forEach { proto ->
                    FilterChip(
                        selected = protocolFilter == proto,
                        onClick = { onProtocolFilterChange(if (protocolFilter == proto) null else proto) },
                        label = { Text(proto.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tokens.secondaryGlow.copy(alpha = 0.28f),
                            selectedLabelColor = tokens.accentGlow
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (servers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(contentPadding = 24.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = tokens.accentGlow.copy(alpha = 0.7f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (isPersian) "هنوز سروری اضافه نشده است" else "No Servers Yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isPersian) {
                                    "برای شروع، پیکربندی واقعی خود را از کلیپ‌بورد، کد QR، لینک اشتراک HTTPS یا فرم دستی وارد کنید."
                                } else {
                                    "Import your real VPN configuration via clipboard, QR code, HTTPS subscription, or manual entry."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 116.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(servers, key = { it.id }) { server ->
                        val isSelected = server.id == selectedServerId
                        val isConnected = server.id == activeServerId &&
                            connectionState == VpnConnectionState.CONNECTED
                        val isTesting = server.id in testingServerIds

                        ServerCardItem(
                            server = server,
                            isSelected = isSelected,
                            isConnected = isConnected,
                            isTesting = isTesting,
                            isPersian = isPersian,
                            onClick = { onSelectServer(server) },
                            onTest = { onTestServer(server) },
                            onDetails = { detailsTarget = server },
                            onRename = { renameTarget = server },
                            onDelete = { deleteTarget = server }
                        )
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        ImportConfigDialog(
            isPersian = isPersian,
            isImporting = isImporting,
            onDismiss = { showImportDialog = false },
            onImport = { text, onValidationError ->
                onImportRaw(text) { result ->
                    if (result.importedCount > 0 || result.duplicateCount > 0) {
                        showImportDialog = false
                    } else {
                        onValidationError(
                            result.firstError
                                ?: if (isPersian) "پیکربندی نامعتبر است." else "Invalid configuration."
                        )
                    }
                }
            },
            onPickJsonFile = {
                jsonFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        )
    }

    if (showManualDialog) {
        ManualConfigDialog(
            isPersian = isPersian,
            isImporting = isImporting,
            onDismiss = { showManualDialog = false },
            onSave = { draft, onErr ->
                onImportManual(draft, { showManualDialog = false }, onErr)
            }
        )
    }

    renameTarget?.let { target ->
        RenameServerDialog(
            server = target,
            isPersian = isPersian,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                onRenameServer(target.id, newName)
                renameTarget = null
            }
        )
    }

    detailsTarget?.let { target ->
        ServerDetailsDialog(
            server = target,
            isConnected = target.id == activeServerId && connectionState == VpnConnectionState.CONNECTED,
            isPersian = isPersian,
            onDismiss = { detailsTarget = null }
        )
    }

    if (telegramState.isDialogOpen) {
        TelegramConfigsDialog(
            state = telegramState,
            isPersian = isPersian,
            onRefresh = onRefreshTelegramConfigs,
            onSelect = onSelectTelegramConfig,
            onImportSingle = onImportTelegramConfig,
            onImportAll = onImportAllTelegramConfigs,
            onConnectSelected = onConnectTelegramConfig,
            onDismiss = onDismissTelegramDialog
        )
    }

    deleteTarget?.let { target ->
        ConfirmActionDialog(
            title = if (isPersian) "حذف سرور" else "Delete Server",
            message = if (isPersian) "آیا از حذف «${target.name}» اطمینان دارید؟"
            else "Are you sure you want to delete '${target.name}'?",
            confirmLabel = if (isPersian) "حذف" else "Delete",
            cancelLabel = if (isPersian) "انصراف" else "Cancel",
            onDismiss = { deleteTarget = null },
            onConfirm = {
                onDeleteServer(target)
                deleteTarget = null
            }
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    GlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        contentPadding = 10.dp,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tokens.accentGlow,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ServerCardItem(
    server: ServerSummary,
    isSelected: Boolean,
    isConnected: Boolean,
    isTesting: Boolean,
    isPersian: Boolean,
    onClick: () -> Unit,
    onTest: () -> Unit,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    var menuExpanded by remember { mutableStateOf(false) }

    val highlightColor by animateColorAsState(
        targetValue = when {
            isConnected -> ConnectedEmerald.copy(alpha = 0.78f)
            isSelected -> tokens.accentGlow.copy(alpha = 0.72f)
            else -> tokens.borderTop
        },
        label = "card_highlight"
    )

    GlassCard(
        shape = RoundedCornerShape(22.dp),
        borderHighlight = highlightColor,
        contentPadding = 14.dp,
        onClick = onClick,
        modifier = Modifier.testTag("server_item_${server.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Country flag ONLY if explicitly present in config; otherwise clean protocol icon
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.secondaryGlow.copy(alpha = 0.14f))
                    .border(1.dp, highlightColor.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (server.countryFlag != null) {
                    Text(text = server.countryFlag, style = MaterialTheme.typography.titleLarge)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = tokens.accentGlow,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isConnected) {
                        StatusDot(color = ConnectedEmerald)
                    } else if (isSelected) {
                        StatusDot(color = tokens.accentGlow)
                    }
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProtocolBadge(text = server.protocol.badgeTag, tint = tokens.accentGlow)
                    server.securityTag?.let { sec ->
                        ProtocolBadge(text = sec, tint = Color(0xFF90CAF9))
                    }
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = tokens.accentGlow
                        )
                    } else if (server.latencyMs != null) {
                        val pingColor = when {
                            server.latencyMs < 160 -> ConnectedEmerald
                            server.latencyMs < 380 -> ConnectingAmber
                            else -> ErrorCrimson
                        }
                        Text(
                            text = "${server.latencyMs} ms",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = pingColor
                        )
                    } else {
                        Text(
                            text = if (isPersian) "تست نشده" else "Untested",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isConnected) {
                        if (isPersian) "متصل • هم‌اکنون فعال" else "Connected • Active now"
                    } else {
                        val lastConn = SpeedFormatter.formatTimestamp(server.lastConnectedAt, isPersian)
                        if (isPersian) "آخرین اتصال: $lastConn" else "Last connected: $lastConn"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isConnected) ConnectedEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onTest) {
                Icon(
                    imageVector = Icons.Rounded.NetworkCheck,
                    contentDescription = if (isPersian) "تست پینگ" else "Test latency",
                    tint = tokens.accentGlow,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = if (isPersian) "گزینه‌ها" else "Options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isPersian) "مشاهده جزئیات" else "View Details") },
                        leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDetails()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isPersian) "تغییر نام" else "Rename") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isPersian) "تست اتصال TCP" else "Test TCP Latency") },
                        leadingIcon = { Icon(Icons.Rounded.NetworkCheck, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onTest()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isPersian) "حذف سرور" else "Delete",
                                color = ErrorCrimson
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = ErrorCrimson
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}
