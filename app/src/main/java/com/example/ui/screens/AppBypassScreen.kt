package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bypass.AppBypassListHelper
import com.example.bypass.InstalledAppInfo
import com.example.bypass.InstalledAppsLoader
import com.example.ui.components.GlassCard
import com.example.ui.theme.ConnectedEmerald
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassTokens

@Composable
fun AppBypassScreen(
    savedBypassedPackages: Set<String>,
    isVpnConnected: Boolean,
    isPersian: Boolean,
    onBack: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val tokens = LocalGlassTokens.current

    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var includeSystemApps by rememberSaveable { mutableStateOf(true) }
    var draftSelected by remember(savedBypassedPackages) { mutableStateOf(savedBypassedPackages) }

    LaunchedEffect(Unit) {
        isLoading = true
        installedApps = InstalledAppsLoader.loadAllInstalledApps(context)
        isLoading = false
    }

    val visibleApps by remember(installedApps, searchQuery, draftSelected, includeSystemApps) {
        derivedStateOf {
            AppBypassListHelper.filterAndSort(
                apps = installedApps,
                query = searchQuery,
                selectedPackages = draftSelected,
                includeSystemApps = includeSystemApps
            )
        }
    }

    val systemCount by remember(installedApps) {
        derivedStateOf { installedApps.count { it.isSystemApp } }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .statusBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("app_bypass_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (isPersian) "بازگشت" else "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isPersian) "جداکننده برنامه‌ها" else "App Bypass",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isPersian) {
                            "${draftSelected.size} برنامه انتخاب شده • عبور مستقیم بدون VPN"
                        } else {
                            "${draftSelected.size} selected • Direct internet without VPN"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accentGlow,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Search + controls card
            GlassCard(
                modifier = Modifier.padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp),
                contentPadding = 12.dp
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = tokens.accentGlow
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("app_bypass_clear_search")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = if (isPersian) "پاک کردن جستجو" else "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    placeholder = {
                        Text(
                            text = if (isPersian) "جستجوی نام یا پکیج برنامه..." else "Search app name or package...",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accentGlow,
                        unfocusedBorderColor = tokens.borderTop.copy(alpha = 0.45f),
                        cursorColor = tokens.accentGlow,
                        focusedContainerColor = Color.White.copy(alpha = 0.04f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.02f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_bypass_search_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = includeSystemApps,
                        onClick = { includeSystemApps = !includeSystemApps },
                        label = {
                            Text(
                                text = if (isPersian) "سیستمی ($systemCount)" else "System ($systemCount)",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        leadingIcon = if (includeSystemApps) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tokens.secondaryGlow.copy(alpha = 0.25f),
                            selectedLabelColor = tokens.accentGlow,
                            selectedLeadingIconColor = tokens.accentGlow
                        ),
                        modifier = Modifier.testTag("app_bypass_system_chip")
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    TextButton(
                        onClick = {
                            draftSelected = AppBypassListHelper.selectAllVisible(draftSelected, visibleApps)
                        },
                        enabled = visibleApps.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("app_bypass_select_all")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SelectAll,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPersian) "انتخاب همه" else "Select All",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                    }

                    TextButton(
                        onClick = {
                            draftSelected = AppBypassListHelper.deselectAllVisible(draftSelected, visibleApps)
                        },
                        enabled = visibleApps.any { it.packageName in draftSelected },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("app_bypass_deselect_all")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Deselect,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPersian) "لغو همه" else "Deselect All",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Installed apps list
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = tokens.accentGlow)
                            Text(
                                text = if (isPersian) "در حال بارگذاری برنامه‌های نصب‌شده..." else "Loading installed applications...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    visibleApps.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = if (isPersian) "برنامه‌ای با این جستجو یافت نشد" else "No matching applications found",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isPersian) "عبارت جستجو یا فیلتر برنامه‌های سیستمی را بررسی کنید."
                                else "Try a different search term or enable system apps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = visibleApps,
                                key = { it.packageName }
                            ) { app ->
                                val isSelected = app.packageName in draftSelected
                                AppBypassRow(
                                    app = app,
                                    isSelected = isSelected,
                                    isPersian = isPersian,
                                    onToggle = {
                                        draftSelected = if (isSelected) {
                                            draftSelected - app.packageName
                                        } else {
                                            draftSelected + app.packageName
                                        }
                                    }
                                )
                            }
                            item {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }

            // Sticky bottom confirm bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = tokens.navBarSurface,
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            tokens.borderTop.copy(alpha = 0.65f),
                            Color.Transparent
                        )
                    )
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isVpnConnected) {
                        Text(
                            text = if (isPersian) {
                                "با لمس تأیید، مسیر تونل VPN بدون قطع شدن برنامه به‌روزرسانی می‌شود."
                            } else {
                                "Pressing Done updates active VPN routing rules while keeping VPN connected."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ConnectedEmerald.copy(alpha = 0.9f),
                            maxLines = 2
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isPersian) "${draftSelected.size} برنامه انتخاب شده" else "${draftSelected.size} selected",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isPersian) "از ${installedApps.size} برنامه نصب‌شده" else "of ${installedApps.size} installed apps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onConfirm(draftSelected) },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.secondaryGlow,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("app_bypass_confirm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isPersian) "تأیید" else "Done",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppBypassRow(
    app: InstalledAppInfo,
    isSelected: Boolean,
    isPersian: Boolean,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalGlassTokens.current
    var iconBitmap by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(app.packageName) {
        iconBitmap = InstalledAppsLoader.loadAppIcon(context, app.packageName)
    }

    val shape = RoundedCornerShape(18.dp)
    val borderColor = if (isSelected) {
        tokens.accentGlow.copy(alpha = 0.78f)
    } else {
        tokens.borderTop.copy(alpha = 0.28f)
    }
    val backgroundBrush = Brush.linearGradient(
        colors = if (isSelected) {
            listOf(
                tokens.secondaryGlow.copy(alpha = 0.22f),
                tokens.cardBottom.copy(alpha = 0.88f)
            )
        } else {
            listOf(
                tokens.cardTop.copy(alpha = 0.75f),
                tokens.cardBottom.copy(alpha = 0.65f)
            )
        }
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundBrush)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = tokens.accentGlow),
                onClick = onToggle
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("app_bypass_item_${app.packageName}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = iconBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = app.label,
                    tint = tokens.accentGlow.copy(alpha = 0.75f),
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (app.isSystemApp) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White.copy(alpha = 0.09f),
                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f))
                    ) {
                        Text(
                            text = if (isPersian) "سیستمی" else "System",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = tokens.secondaryGlow,
                checkmarkColor = Color.White,
                uncheckedColor = tokens.borderTop.copy(alpha = 0.7f)
            )
        )
    }
}
