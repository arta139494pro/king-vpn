package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.DnsPreset
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "king_vpn_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        val DNS_PRESET = stringPreferencesKey("dns_preset")
        val CUSTOM_DNS = stringPreferencesKey("custom_dns")
        val SHOW_NOTIFICATION = booleanPreferencesKey("show_notification")
        val ENABLE_IPV6 = booleanPreferencesKey("enable_ipv6")
        val SELECTED_SERVER_ID = longPreferencesKey("selected_server_id")
        val BYPASSED_PACKAGES = stringSetPreferencesKey("bypassed_packages")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE] ?: AppLanguage.PERSIAN.code),
            themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE] ?: ThemeMode.ROYAL_BLUE.id),
            autoConnect = prefs[Keys.AUTO_CONNECT] ?: false,
            startOnBoot = prefs[Keys.START_ON_BOOT] ?: false,
            dnsPreset = DnsPreset.fromId(prefs[Keys.DNS_PRESET] ?: DnsPreset.CLOUDFLARE.id),
            customDns = prefs[Keys.CUSTOM_DNS] ?: "",
            showNotification = prefs[Keys.SHOW_NOTIFICATION] ?: true,
            enableIpv6 = prefs[Keys.ENABLE_IPV6] ?: false,
            selectedServerId = prefs[Keys.SELECTED_SERVER_ID]?.takeIf { it > 0L },
            bypassedPackages = prefs[Keys.BYPASSED_PACKAGES]
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet()
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = themeMode.id }
    }

    suspend fun setAutoConnect(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_CONNECT] = enabled }
    }

    suspend fun setStartOnBoot(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.START_ON_BOOT] = enabled }
    }

    suspend fun setDnsPreset(preset: DnsPreset) {
        context.settingsDataStore.edit { it[Keys.DNS_PRESET] = preset.id }
    }

    suspend fun setCustomDns(dns: String) {
        context.settingsDataStore.edit { it[Keys.CUSTOM_DNS] = dns.trim() }
    }

    suspend fun setShowNotification(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_NOTIFICATION] = enabled }
    }

    suspend fun setEnableIpv6(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ENABLE_IPV6] = enabled }
    }

    suspend fun setSelectedServerId(serverId: Long?) {
        context.settingsDataStore.edit {
            if (serverId == null) it.remove(Keys.SELECTED_SERVER_ID)
            else it[Keys.SELECTED_SERVER_ID] = serverId
        }
    }

    suspend fun setBypassedPackages(packages: Set<String>) {
        val sanitized = packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        context.settingsDataStore.edit {
            if (sanitized.isEmpty()) it.remove(Keys.BYPASSED_PACKAGES)
            else it[Keys.BYPASSED_PACKAGES] = sanitized
        }
    }
}
