package com.example

import android.content.Context
import androidx.room.Room
import com.example.data.ServerRepository
import com.example.data.SettingsDataStore
import com.example.data.VpnDatabase
import com.example.parser.ConfigParser
import com.example.security.AndroidKeystoreCryptoManager
import com.example.telegram.TelegramChannelFetcher

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val cryptoManager: AndroidKeystoreCryptoManager by lazy {
        AndroidKeystoreCryptoManager()
    }

    val configParser: ConfigParser by lazy {
        ConfigParser()
    }

    val database: VpnDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            VpnDatabase::class.java,
            "king_vpn_encrypted.db"
        ).build()
    }

    val serverRepository: ServerRepository by lazy {
        ServerRepository(
            dao = database.serverDao(),
            crypto = cryptoManager,
            parser = configParser
        )
    }

    val settingsDataStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    val telegramFetcher: TelegramChannelFetcher by lazy {
        TelegramChannelFetcher(parser = configParser)
    }

}
