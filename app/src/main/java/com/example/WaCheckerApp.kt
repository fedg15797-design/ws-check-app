package com.example

import android.app.Application
import androidx.work.*
import com.example.data.local.SecurePreferences
import com.example.data.remote.NetworkModule
import com.example.data.remote.TokenHolder
import com.example.data.remote.WaApiService
import com.example.data.remote.WebSocketManager
import com.example.data.repository.WaRepository
import com.example.worker.InboxSyncWorker
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    val prefs = SecurePreferences(application)
    val tokenHolder = TokenHolder()
    val okHttpClient = NetworkModule.createOkHttpClient(tokenHolder)
    val apiService: WaApiService = NetworkModule.createApiService(okHttpClient)
    val wsManager = WebSocketManager(okHttpClient, NetworkModule.moshi)
    val repository = WaRepository(
        api = apiService,
        prefs = prefs,
        tokenHolder = tokenHolder,
        wsManager = wsManager,
        moshi = NetworkModule.moshi
    )
}

class WaCheckerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        InboxSyncWorker.ensureChannel(this)
        scheduleInboxSync()
    }

    private fun scheduleInboxSync() {
        runCatching {
            if (!WorkManager.isInitialized()) {
                WorkManager.initialize(this, Configuration.Builder().build())
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<InboxSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                InboxSyncWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
