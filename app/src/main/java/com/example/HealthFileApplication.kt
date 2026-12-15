package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.ai.GemmaEngineManager
import com.example.ai.ModelDownloadManager
import com.example.ask.AskOrchestrator
import com.example.data.HealthDatabase
import com.example.data.HealthRepository
import com.example.data.SettingsStore
import com.example.device.ThermalMonitor
import com.example.ingest.IngestPipeline

class HealthFileApplication : Application() {

    lateinit var database: HealthDatabase
        private set
    lateinit var repository: HealthRepository
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var thermalMonitor: ThermalMonitor
        private set
    lateinit var gemmaEngineManager: GemmaEngineManager
        private set
    lateinit var modelDownloadManager: ModelDownloadManager
        private set
    lateinit var ingestPipeline: IngestPipeline
        private set
    lateinit var askOrchestrator: AskOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        database = HealthDatabase.getInstance(this)
        repository = HealthRepository(database.healthDao())
        settingsStore = SettingsStore(this)
        thermalMonitor = ThermalMonitor(this).also { it.start() }
        gemmaEngineManager = GemmaEngineManager(this)
        modelDownloadManager = ModelDownloadManager(this, gemmaEngineManager)
        ingestPipeline = IngestPipeline(
            context = this,
            repository = repository,
            engineManager = gemmaEngineManager,
            thermalMonitor = thermalMonitor,
            settingsStore = settingsStore,
        )
        askOrchestrator = AskOrchestrator(
            repository = repository,
            engineManager = gemmaEngineManager,
            thermalMonitor = thermalMonitor,
            settingsStore = settingsStore,
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            // Unload single LiteRT-LM model immediately under memory pressure
            gemmaEngineManager.unloadAsync()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        gemmaEngineManager.unloadAsync()
    }
}
