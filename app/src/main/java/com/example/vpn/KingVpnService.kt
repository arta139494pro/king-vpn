package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.KingVpnApp
import com.example.MainActivity
import com.example.R
import com.example.logging.LiveLogStore
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.ConnectionErrorMapper
import com.example.model.TunnelHealthStatus
import com.example.util.SpeedFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.xrayrust.mobile.XrayNetworkRebindResult
import org.xrayrust.mobile.XrayTunBackend
import org.xrayrust.mobile.XrayTunRuntimeProfile
import org.xrayrust.mobile.XrayVpnService

/**
 * Native Android VPNService backed by xray-rust-mobile (MPL 2.0).
 *
 * Startup Probe Note:
 * `startupProbe` is intentionally set to `null` when calling `startXrayTunnel` because passing
 * a single third-party probe URL (such as `cp.cloudflare.com/generate_204`) causes the native core
 * to abort the entire VPN tunnel if that site returns HTTP 403 or blocks a datacenter IP.
 * Instead, once the real engine establishes the TUN interface, [TunnelHealthChecker] verifies
 * real in-tunnel reachability against multiple reliable endpoints and never treats HTTP 403 alone
 * as a tunnel failure.
 */
class KingVpnService : XrayVpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val healthChecker = TunnelHealthChecker()
    private var statsJob: Job? = null
    private var verifyJob: Job? = null
    private var currentSettings: AppSettings = AppSettings()
    private var activeServerId: Long = -1L
    private var activeServerName: String = ""
    @Volatile
    private var isReapplyingBypass: Boolean = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> handleDisconnect()
            ACTION_APPLY_BYPASS -> handleApplyBypass()
            ACTION_CONNECT -> {
                isReapplyingBypass = false
                val serverId = intent.getLongExtra(EXTRA_SERVER_ID, -1L)
                if (serverId <= 0L) {
                    VpnEngineManager.markError("سرور معتبری انتخاب نشده است.")
                    stopForegroundSafely()
                    stopSelf()
                } else {
                    startTunnelForServer(serverId)
                }
            }
            null -> {
                stopForegroundSafely()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTunnelForServer(serverId: Long) {
        val container = (application as KingVpnApp).container
        startForeground(
            NOTIFICATION_ID,
            buildNotification(
                title = getString(R.string.app_name),
                content = getString(R.string.vpn_notification_connecting),
                showDisconnectAction = true
            )
        )

        serviceScope.launch {
            val settings = runCatching { container.settingsDataStore.settingsFlow.first() }
                .getOrDefault(AppSettings())
            currentSettings = settings
            val isPersian = settings.language == AppLanguage.PERSIAN

            if (VpnService.prepare(this@KingVpnService) != null) {
                isReapplyingBypass = false
                VpnEngineManager.markError(
                    if (isPersian) "مجوز VPN اندروید صادر نشده است. لطفاً مجدداً دکمه اتصال را لمس کنید."
                    else "Android VPN permission is required."
                )
                stopForegroundSafely()
                stopSelf()
                return@launch
            }

            val payloadResult = container.serverRepository.getDecryptedTunnelPayload(
                serverId = serverId,
                dnsServers = settings.resolveDnsServers()
            )
            val payload = payloadResult.getOrElse { error ->
                isReapplyingBypass = false
                val message = ConnectionErrorMapper.toUserMessage(error, isPersian)
                VpnEngineManager.markError(message)
                stopForegroundSafely()
                stopSelf()
                return@launch
            }

            activeServerId = payload.serverId
            activeServerName = payload.name
            VpnEngineManager.markConnecting(payload.serverId, payload.name)
            LiveLogStore.dns("DNS", "DNS servers prepared: ${settings.resolveDnsServers().joinToString(", ")}")
            LiveLogStore.debug(
                "TUN",
                "Starting xray-rust tunnel (MTU=$DEFAULT_MTU, IPv6=${if (settings.enableIpv6) "on" else "off"})"
            )

            try {
                // Start real native Rust Xray tunnel WITHOUT aborting on a single probe URL's HTTP 403.
                startXrayTunnel(
                    payload.configJson,
                    XrayTunBackend.FileDescriptor,
                    XrayTunRuntimeProfile.Mobile,
                    null,
                    DEFAULT_MTU
                )
            } catch (ex: Throwable) {
                isReapplyingBypass = false
                Log.e(TAG, "Tunnel startup exception: ${ex.javaClass.simpleName}")
                LiveLogStore.error("ENGINE", "Startup exception: ${ex.javaClass.simpleName} — ${ex.message.orEmpty()}")
                val message = ConnectionErrorMapper.toUserMessage(ex, isPersian)
                VpnEngineManager.markError(message)
                stopForegroundSafely()
                stopSelf()
            }
        }
    }

    override fun buildTunnel(): Builder {
        val builder = super.buildTunnel()
            .setSession("KING VPN")
            .setMtu(DEFAULT_MTU)

        val dnsList = currentSettings.resolveDnsServers()
        dnsList.forEach { dns ->
            runCatching { builder.addDnsServer(dns) }
        }

        if (currentSettings.enableIpv6) {
            runCatching {
                builder.addAddress("fd00:1::1", 126)
                builder.addRoute("::", 0)
            }
        }

        val bypassPackages = currentSettings.bypassedPackages
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != packageName }
            .distinct()

        if (bypassPackages.isNotEmpty()) {
            var appliedCount = 0
            var skippedCount = 0
            bypassPackages.forEach { pkg ->
                runCatching {
                    builder.addDisallowedApplication(pkg)
                }.onSuccess {
                    appliedCount++
                }.onFailure { err ->
                    skippedCount++
                    Log.w(TAG, "Skipping bypass package $pkg: ${err.javaClass.simpleName}")
                }
            }
            LiveLogStore.info(
                "BYPASS",
                "Applied App Bypass routing: $appliedCount excluded" +
                    if (skippedCount > 0) " ($skippedCount skipped)" else ""
            )
        }

        return builder
    }

    override fun networkChangeRebindEnabled(): Boolean = true

    override fun onXrayNetworkRebind(result: XrayNetworkRebindResult) {
        Log.i(TAG, "Network rebind completed")
        LiveLogStore.network("NETWORK", "Network change detected — tunnel socket rebind completed")
        scheduleInTunnelVerification(delayMs = 1200L)
    }

    override fun onXrayNetworkChangeError(error: Exception) {
        Log.w(TAG, "Network change handling error: ${error.javaClass.simpleName}")
        LiveLogStore.warn("NETWORK", "Network rebind error: ${error.message ?: error.javaClass.simpleName}")
    }

    override fun onXrayTunnelStarted() {
        isReapplyingBypass = false
        val container = (application as KingVpnApp).container
        VpnEngineManager.markConnected(activeServerId, activeServerName)

        serviceScope.launch {
            if (activeServerId > 0L) {
                container.serverRepository.recordConnected(activeServerId)
            }
        }

        if (currentSettings.showNotification) {
            updateNotification(
                title = getString(R.string.app_name),
                content = getString(R.string.vpn_notification_connected, activeServerName),
                showDisconnectAction = true
            )
        }
        startStatsPolling()
        scheduleInTunnelVerification(delayMs = 700L)
    }

    override fun onXrayTunnelStartFailed(error: Throwable) {
        isReapplyingBypass = false
        cancelBackgroundJobs()
        val isPersian = currentSettings.language == AppLanguage.PERSIAN
        val message = ConnectionErrorMapper.toUserMessage(error, isPersian)
        Log.e(TAG, "Xray tunnel start failed: ${error.javaClass.simpleName}")
        LiveLogStore.error("ENGINE", "Start failed: ${error.message ?: error.javaClass.simpleName}", hint = message)
        VpnEngineManager.markError(message)
        stopForegroundSafely()
        stopSelf()
    }

    override fun onXrayTunnelStartCancelled() {
        if (isReapplyingBypass) {
            LiveLogStore.debug("BYPASS", "Ignoring startup cancellation during live bypass reapply")
            return
        }
        cancelBackgroundJobs()
        LiveLogStore.warn("ENGINE", "Tunnel startup was cancelled")
        VpnEngineManager.markDisconnected()
        stopForegroundSafely()
        stopSelf()
    }

    override fun onXrayTunnelFatalError(error: Throwable) {
        isReapplyingBypass = false
        cancelBackgroundJobs()
        val isPersian = currentSettings.language == AppLanguage.PERSIAN
        val message = ConnectionErrorMapper.toUserMessage(error, isPersian)
        Log.e(TAG, "Xray tunnel fatal error: ${error.javaClass.simpleName}")
        LiveLogStore.error("ENGINE", "Fatal error: ${error.message ?: error.javaClass.simpleName}", hint = message)
        VpnEngineManager.markError(message)
        stopForegroundSafely()
        stopSelf()
    }

    private fun scheduleInTunnelVerification(delayMs: Long) {
        verifyJob?.cancel()
        verifyJob = serviceScope.launch {
            delay(delayMs)
            val isPersian = currentSettings.language == AppLanguage.PERSIAN
            VpnEngineManager.updateHealthStatus(
                TunnelHealthStatus.CHECKING,
                if (isPersian) "در حال بررسی دسترسی واقعی شبکه داخل تونل..."
                else "Verifying real network reachability inside tunnel..."
            )
            val snapshot = runCatching { xrayVpnRuntimeSnapshot() }.getOrNull()
            val running = snapshot?.running ?: false
            val fatalErrors = snapshot?.fatalTunErrors ?: 0L

            val report = healthChecker.verifyInTunnelConnectivity(
                engineRunning = running,
                fatalTunErrors = fatalErrors
            )

            // If engine actually crashed/stopped, reflect real ERROR state immediately!
            if (!running || fatalErrors > 0L) {
                VpnEngineManager.markError(
                    if (isPersian) report.messageFa else report.messageEn
                )
                return@launch
            }

            // Record genuine measured latency if received
            if (report.measuredLatencyMs != null && activeServerId > 0L) {
                val container = (application as KingVpnApp).container
                container.serverRepository.recordLatency(activeServerId, report.measuredLatencyMs)
            }

            when (report.status) {
                TunnelHealthStatus.VERIFIED ->
                    LiveLogStore.network(
                        "PROBE",
                        "In-tunnel connectivity verified (HTTP ${report.httpCode ?: "-"}, ${report.measuredLatencyMs ?: 0} ms)"
                    )
                TunnelHealthStatus.REACHABLE_HTTP_403 ->
                    LiveLogStore.warn(
                        "PROBE",
                        "Probe returned HTTP 403 (${report.measuredLatencyMs ?: 0} ms) — tunnel reachable",
                        hint = report.messageFa
                    )
                TunnelHealthStatus.UNREACHABLE_WARNING ->
                    LiveLogStore.warn("PROBE", report.messageEn, hint = report.messageFa)
                else -> Unit
            }

            VpnEngineManager.updateHealthStatus(
                status = report.status,
                note = if (isPersian) report.messageFa else report.messageEn
            )
        }
    }

    private fun handleApplyBypass() {
        val targetServerId = activeServerId
        if (targetServerId <= 0L) {
            LiveLogStore.debug("BYPASS", "No active tunnel; bypass rules will apply on next connect")
            return
        }
        serviceScope.launch {
            val container = (application as KingVpnApp).container
            val updatedSettings = runCatching { container.settingsDataStore.settingsFlow.first() }
                .getOrDefault(currentSettings)
            if (updatedSettings.bypassedPackages == currentSettings.bypassedPackages) {
                return@launch
            }
            val isPersian = updatedSettings.language == AppLanguage.PERSIAN
            val count = updatedSettings.bypassedPackages.size
            LiveLogStore.info("BYPASS", "Rebuilding tunnel routing rules for $count bypassed app(s)")
            isReapplyingBypass = true
            currentSettings = updatedSettings
            cancelBackgroundJobs()
            VpnEngineManager.updateHealthStatus(
                TunnelHealthStatus.CHECKING,
                if (isPersian) "در حال اعمال قوانین جداکننده برنامه‌ها..."
                else "Applying App Bypass routing rules..."
            )
            runCatching { closeAllXrayVpnConnections() }
            runCatching { stopXrayTunnel() }
            delay(200L)
            if (!isReapplyingBypass) return@launch
            startTunnelForServer(targetServerId)
        }
    }

    private fun handleDisconnect() {
        isReapplyingBypass = false
        cancelBackgroundJobs()
        VpnEngineManager.markDisconnecting()
        if (currentSettings.showNotification) {
            updateNotification(
                title = getString(R.string.app_name),
                content = getString(R.string.vpn_notification_disconnecting),
                showDisconnectAction = false
            )
        }
        runCatching { closeAllXrayVpnConnections() }
        runCatching { stopXrayTunnel() }
        VpnEngineManager.markDisconnected()
        stopForegroundSafely()
        stopSelf()
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = serviceScope.launch {
            var consecutiveNotRunning = 0
            while (isActive) {
                delay(1000L)
                val snapshot = runCatching { xrayVpnRuntimeSnapshot() }.getOrNull() ?: continue

                if (snapshot.fatalTunErrors > 0L) {
                    val isPersian = currentSettings.language == AppLanguage.PERSIAN
                    val errText = if (isPersian) "خطای داخلی رابط TUN رخ داد (کد شمارنده: ${snapshot.fatalTunErrors}). تونل متوقف شد."
                    else "Fatal TUN error occurred (${snapshot.fatalTunErrors})."
                    LiveLogStore.error("TUN", "Fatal TUN error count=${snapshot.fatalTunErrors}", hint = errText)
                    VpnEngineManager.markError(errText)
                    handleDisconnect()
                    break
                }

                if (!snapshot.running) {
                    consecutiveNotRunning++
                    LiveLogStore.warn("ENGINE", "Runtime snapshot reported running=false ($consecutiveNotRunning/3)")
                    if (consecutiveNotRunning >= 3) {
                        val isPersian = currentSettings.language == AppLanguage.PERSIAN
                        val errText = if (isPersian) "موتور VPN به‌طور غیرمنتظره متوقف شد."
                        else "VPN engine stopped unexpectedly."
                        LiveLogStore.error("ENGINE", "Engine stopped unexpectedly", hint = errText)
                        VpnEngineManager.markError(errText)
                        stopForegroundSafely()
                        stopSelf()
                        break
                    }
                    continue
                } else {
                    consecutiveNotRunning = 0
                }

                val tunStats = snapshot.tunStats ?: continue
                VpnEngineManager.updateLiveSnapshot(
                    rxBytes = tunStats.downlinkBytes,
                    txBytes = tunStats.uplinkBytes,
                    inboundPackets = tunStats.inboundPackets,
                    outboundPackets = tunStats.outboundPackets,
                    droppedPackets = tunStats.droppedPackets,
                    activeConnections = snapshot.activeConnections
                )

                if (currentSettings.showNotification) {
                    val current = VpnEngineManager.stats.value
                    val text = "↓ ${SpeedFormatter.formatSpeed(current.downloadSpeedBytesPerSec)}  •  ↑ ${SpeedFormatter.formatSpeed(current.uploadSpeedBytesPerSec)}"
                    updateNotification(
                        title = "KING VPN — $activeServerName",
                        content = text,
                        showDisconnectAction = true
                    )
                }
            }
        }
    }

    private fun cancelBackgroundJobs() {
        statsJob?.cancel()
        statsJob = null
        verifyJob?.cancel()
        verifyJob = null
    }

    override fun onRevoke() {
        handleDisconnect()
        super.onRevoke()
    }

    override fun onDestroy() {
        cancelBackgroundJobs()
        runCatching { stopXrayTunnel() }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(
        title: String,
        content: String,
        showDisconnectAction: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

        if (showDisconnectAction) {
            val disconnectIntent = PendingIntent.getService(
                this,
                1,
                Intent(this, KingVpnService::class.java).apply { action = ACTION_DISCONNECT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                0,
                getString(R.string.vpn_notification_disconnect),
                disconnectIntent
            )
        }
        return builder.build()
    }

    private fun updateNotification(title: String, content: String, showDisconnectAction: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(title, content, showDisconnectAction))
    }

    private fun stopForegroundSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    companion object {
        private const val TAG = "KingVpnService"
        private const val DEFAULT_MTU = 1500
        const val NOTIFICATION_CHANNEL_ID = "king_vpn_tunnel_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_CONNECT = "com.example.vpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.example.vpn.ACTION_DISCONNECT"
        const val ACTION_APPLY_BYPASS = "com.example.vpn.ACTION_APPLY_BYPASS"
        const val EXTRA_SERVER_ID = "extra_server_id"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    context.getString(R.string.vpn_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.vpn_notification_channel_desc)
                    setShowBadge(false)
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }
    }
}
