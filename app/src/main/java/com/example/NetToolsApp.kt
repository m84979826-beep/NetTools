package com.example

import android.app.Application
import com.example.ads.AdiveryManager
import com.example.data.AppDatabase
import com.example.data.NetToolsRepository
import com.example.data.PreferencesRepository
import com.example.network.ConnectivityMonitor
import com.example.network.NetworkToolsEngine

class AppContainer(application: Application) {
    val database: AppDatabase by lazy { AppDatabase.getInstance(application) }
    val repository: NetToolsRepository by lazy {
        NetToolsRepository(
            historyDao = database.testHistoryDao(),
            dnsMetaDao = database.dnsProviderMetaDao()
        )
    }
    val preferences: PreferencesRepository by lazy { PreferencesRepository(application) }
    val connectivityMonitor: ConnectivityMonitor by lazy { ConnectivityMonitor(application) }
    val networkEngine: NetworkToolsEngine by lazy { NetworkToolsEngine(application) }
    val adiveryManager: AdiveryManager by lazy { AdiveryManager(application) }
}

class NetToolsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.adiveryManager.initialize(this)
    }
}
