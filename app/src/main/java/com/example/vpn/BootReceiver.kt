package com.example.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.example.KingVpnApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Automatically starts the configured VPN tunnel on device boot ONLY if the user enabled
 * start-on-boot AND Android VPN permission was already granted.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? KingVpnApp ?: return@launch
                val settings = app.container.settingsDataStore.settingsFlow.first()
                if (!settings.startOnBoot) return@launch
                val serverId = settings.selectedServerId ?: return@launch
                if (VpnService.prepare(context) != null) return@launch

                val server = app.container.database.serverDao().getById(serverId) ?: return@launch
                VpnEngineManager.requestConnect(context, server.id, server.name)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
