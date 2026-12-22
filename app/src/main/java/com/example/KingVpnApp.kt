package com.example

import android.app.Application
import com.example.logging.LiveLogStore
import com.example.vpn.KingVpnService

class KingVpnApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        KingVpnService.createNotificationChannel(this)
        LiveLogStore.system("APP", "KING VPN v${BuildConfig.VERSION_NAME} initialized")
        LiveLogStore.info("ENGINE", "xray-rust-mobile 0.12.0 ready (MPL 2.0)")
    }
}
