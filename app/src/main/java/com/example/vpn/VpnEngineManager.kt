package com.example.vpn

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.logging.LiveLogStore
import com.example.model.SpeedSample
import com.example.model.TunnelHealthStatus
import com.example.model.VpnConnectionState
import com.example.model.VpnStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Single source of truth for real-time VPN tunnel state, in-tunnel reachability status,
 * and actual engine traffic counters. Never fabricates connection states, speeds, or timers.
 */
object VpnEngineManager {
    private const val MAX_SAMPLES = 40

    private val _connectionState = MutableStateFlow(VpnConnectionState.DISCONNECTED)
    val connectionState: StateFlow<VpnConnectionState> = _connectionState.asStateFlow()

    private val _healthStatus = MutableStateFlow(TunnelHealthStatus.IDLE)
    val healthStatus: StateFlow<TunnelHealthStatus> = _healthStatus.asStateFlow()

    private val _statusNote = MutableStateFlow<String?>(null)
    val statusNote: StateFlow<String?> = _statusNote.asStateFlow()

    private val _activeServerId = MutableStateFlow<Long?>(null)
    val activeServerId: StateFlow<Long?> = _activeServerId.asStateFlow()

    private val _activeServerName = MutableStateFlow<String?>(null)
    val activeServerName: StateFlow<String?> = _activeServerName.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _stats = MutableStateFlow(VpnStats())
    val stats: StateFlow<VpnStats> = _stats.asStateFlow()

    private var prevRxBytes: Long = 0L
    private var prevTxBytes: Long = 0L
    private var prevSampleTimeMs: Long = 0L

    fun requestConnect(context: Context, serverId: Long, serverName: String) {
        _errorMessage.value = null
        _statusNote.value = null
        _healthStatus.value = TunnelHealthStatus.IDLE
        _activeServerId.value = serverId
        _activeServerName.value = serverName
        _connectionState.value = VpnConnectionState.CONNECTING
        resetCounters()
        LiveLogStore.connection("VPN", "Connect requested for \"$serverName\"")

        val intent = Intent(context, KingVpnService::class.java).apply {
            action = KingVpnService.ACTION_CONNECT
            putExtra(KingVpnService.EXTRA_SERVER_ID, serverId)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun requestDisconnect(context: Context) {
        if (_connectionState.value == VpnConnectionState.DISCONNECTED) return
        _connectionState.value = VpnConnectionState.DISCONNECTING
        _healthStatus.value = TunnelHealthStatus.IDLE
        _statusNote.value = null
        LiveLogStore.connection("VPN", "Disconnect requested")
        val intent = Intent(context, KingVpnService::class.java).apply {
            action = KingVpnService.ACTION_DISCONNECT
        }
        context.startService(intent)
    }

    fun requestReapplyBypass(context: Context) {
        if (_connectionState.value != VpnConnectionState.CONNECTED) return
        LiveLogStore.info("BYPASS", "Requested live tunnel routing refresh for App Bypass rules")
        val intent = Intent(context, KingVpnService::class.java).apply {
            action = KingVpnService.ACTION_APPLY_BYPASS
        }
        runCatching {
            context.startService(intent)
        }.onFailure { ex ->
            LiveLogStore.warn("BYPASS", "Could not dispatch routing refresh: ${ex.javaClass.simpleName}")
        }
    }

    fun clearError() {
        _errorMessage.value = null
        if (_connectionState.value == VpnConnectionState.ERROR) {
            _connectionState.value = VpnConnectionState.DISCONNECTED
            _healthStatus.value = TunnelHealthStatus.IDLE
            _statusNote.value = null
        }
    }

    internal fun markConnecting(serverId: Long, serverName: String) {
        _activeServerId.value = serverId
        _activeServerName.value = serverName
        _errorMessage.value = null
        _statusNote.value = null
        _healthStatus.value = TunnelHealthStatus.IDLE
        _connectionState.value = VpnConnectionState.CONNECTING
    }

    internal fun markConnected(serverId: Long, serverName: String) {
        val now = System.currentTimeMillis()
        _activeServerId.value = serverId
        _activeServerName.value = serverName
        _errorMessage.value = null
        _connectionState.value = VpnConnectionState.CONNECTED
        _healthStatus.value = TunnelHealthStatus.CHECKING
        _statusNote.value = null
        prevRxBytes = 0L
        prevTxBytes = 0L
        prevSampleTimeMs = now
        _stats.value = VpnStats(connectedAtEpochMs = now)
        LiveLogStore.info("VPN", "Tunnel established — \"$serverName\"")
        LiveLogStore.network("STATS", "Traffic monitoring started")
    }

    internal fun updateHealthStatus(status: TunnelHealthStatus, note: String?) {
        if (_connectionState.value != VpnConnectionState.CONNECTED) return
        _healthStatus.value = status
        _statusNote.value = note
    }

    internal fun markDisconnecting() {
        _connectionState.value = VpnConnectionState.DISCONNECTING
        _healthStatus.value = TunnelHealthStatus.IDLE
        _statusNote.value = null
    }

    internal fun markDisconnected() {
        _connectionState.value = VpnConnectionState.DISCONNECTED
        _healthStatus.value = TunnelHealthStatus.IDLE
        _statusNote.value = null
        LiveLogStore.connection("VPN", "Tunnel disconnected and cleaned up")
        _stats.update { current ->
            current.copy(
                downloadSpeedBytesPerSec = 0L,
                uploadSpeedBytesPerSec = 0L,
                activeConnections = 0,
                connectedAtEpochMs = null,
                durationSeconds = 0L
            )
        }
        prevRxBytes = 0L
        prevTxBytes = 0L
        prevSampleTimeMs = 0L
    }

    internal fun markError(message: String) {
        _errorMessage.value = message
        _connectionState.value = VpnConnectionState.ERROR
        _healthStatus.value = TunnelHealthStatus.IDLE
        _statusNote.value = null
        LiveLogStore.error("VPN", message)
        _stats.update { current ->
            current.copy(
                downloadSpeedBytesPerSec = 0L,
                uploadSpeedBytesPerSec = 0L,
                activeConnections = 0,
                connectedAtEpochMs = null,
                durationSeconds = 0L
            )
        }
        prevRxBytes = 0L
        prevTxBytes = 0L
        prevSampleTimeMs = 0L
    }

    internal fun updateLiveSnapshot(
        rxBytes: Long,
        txBytes: Long,
        inboundPackets: Long,
        outboundPackets: Long,
        droppedPackets: Long,
        activeConnections: Int
    ) {
        if (_connectionState.value != VpnConnectionState.CONNECTED) return
        val now = System.currentTimeMillis()
        val elapsedMs = (now - prevSampleTimeMs).coerceAtLeast(250L)

        val deltaRx = (rxBytes - prevRxBytes).coerceAtLeast(0L)
        val deltaTx = (txBytes - prevTxBytes).coerceAtLeast(0L)
        val rxSpeed = if (prevSampleTimeMs > 0L) (deltaRx * 1000L) / elapsedMs else 0L
        val txSpeed = if (prevSampleTimeMs > 0L) (deltaTx * 1000L) / elapsedMs else 0L

        prevRxBytes = rxBytes
        prevTxBytes = txBytes
        prevSampleTimeMs = now

        _stats.update { current ->
            val connectedAt = current.connectedAtEpochMs ?: now
            val durationSec = ((now - connectedAt) / 1000L).coerceAtLeast(0L)
            val newSample = SpeedSample(now, rxSpeed, txSpeed)
            val updatedSamples = (current.samples + newSample).takeLast(MAX_SAMPLES)
            current.copy(
                downloadSpeedBytesPerSec = rxSpeed,
                uploadSpeedBytesPerSec = txSpeed,
                totalReceivedBytes = rxBytes,
                totalTransmittedBytes = txBytes,
                inboundPackets = inboundPackets,
                outboundPackets = outboundPackets,
                droppedPackets = droppedPackets,
                activeConnections = activeConnections,
                durationSeconds = durationSec,
                samples = updatedSamples
            )
        }
    }

    private fun resetCounters() {
        prevRxBytes = 0L
        prevTxBytes = 0L
        prevSampleTimeMs = 0L
        _stats.value = VpnStats()
    }
}
