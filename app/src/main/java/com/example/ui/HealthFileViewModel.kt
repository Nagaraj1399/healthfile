package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HealthFileApplication
import com.example.ai.ActiveReader
import com.example.ai.DownloadStatus
import com.example.ai.ModelRuntimeState
import com.example.ask.AskMessage
import com.example.ask.VoiceController
import com.example.ask.VoiceUiState
import com.example.data.DemoDataSeeder
import com.example.data.DocumentWithDetails
import com.example.data.HealthSettings
import com.example.data.MeasurementEntity
import com.example.data.PersonEntity
import com.example.data.StorageStats
import com.example.device.DeviceTelemetry
import com.example.ingest.FolderScanWorker
import com.example.ingest.IngestProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HealthFileViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as HealthFileApplication
    private val repository = app.repository
    private val settingsStore = app.settingsStore
    private val thermalMonitor = app.thermalMonitor
    private val engineManager = app.gemmaEngineManager
    private val downloadManager = app.modelDownloadManager
    private val ingestPipeline = app.ingestPipeline
    private val askOrchestrator = app.askOrchestrator

    val voiceController = VoiceController(application)

    val persons: StateFlow<List<PersonEntity>> = repository.persons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<HealthSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HealthSettings())

    val storageStats: StateFlow<StorageStats> = repository.storageStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StorageStats())

    val demoDocumentCount: StateFlow<Int> = repository.demoDocumentCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val allDocumentCount: StateFlow<Int> = repository.allDocuments
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val telemetry: StateFlow<DeviceTelemetry> = thermalMonitor.telemetry
    val modelState: StateFlow<ModelRuntimeState> = engineManager.state
    val ingestProgress: StateFlow<IngestProgress> = ingestPipeline.progress
    val voiceState: StateFlow<VoiceUiState> = voiceController.state

    private val _selectedPersonFilterId = MutableStateFlow<Long?>(null)
    val selectedPersonFilterId: StateFlow<Long?> = _selectedPersonFilterId.asStateFlow()

    val selectedPersonMeasurements: StateFlow<List<MeasurementEntity>> = _selectedPersonFilterId
        .flatMapLatest { personId ->
            if (personId == null) flowOf(emptyList()) else repository.observeMeasurementsForPerson(personId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredDocuments: StateFlow<List<DocumentWithDetails>> = combine(
        repository.allDocuments,
        _selectedPersonFilterId,
    ) { docs, filterId ->
        if (filterId == null) docs else docs.filter { it.document.personId == filterId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _downloadStatus = MutableStateFlow(DownloadStatus())
    val downloadStatus: StateFlow<DownloadStatus> = _downloadStatus.asStateFlow()

    private val _messages = MutableStateFlow<List<AskMessage>>(emptyList())
    val messages: StateFlow<List<AskMessage>> = _messages.asStateFlow()

    private val _isAnswering = MutableStateFlow(false)
    val isAnswering: StateFlow<Boolean> = _isAnswering.asStateFlow()

    private val _pendingToast = MutableStateFlow<String?>(null)
    val pendingToast: StateFlow<String?> = _pendingToast.asStateFlow()

    private var downloadObserverJob: Job? = null

    init {
        engineManager.refreshFileState()
        // Periodic lightweight telemetry refresh (RAM + thermal headroom)
        viewModelScope.launch {
            while (true) {
                thermalMonitor.refresh()
                delay(8000L)
            }
        }
        // Resume observing an active model download if one exists
        viewModelScope.launch {
            val savedId = settingsStore.getSettings().modelDownloadId
            if (savedId > 0L) {
                observeDownload(savedId)
            }
        }
    }

    val activeReaderLabel: String
        get() {
            val s = settings.value
            val t = telemetry.value
            val m = modelState.value
            return when {
                s.liteMode || !t.hasEnoughRamForGemma || !m.modelFileExists -> ActiveReader.LITE.badgeLabel
                m.isLoaded -> m.activeBackendLabel
                else -> "Gemma ready (idle)"
            }
        }

    fun selectPersonFilter(personId: Long?) {
        _selectedPersonFilterId.value = personId
    }

    fun observeDocument(documentId: Long): Flow<DocumentWithDetails?> =
        repository.observeDocumentById(documentId)

    fun ingestUris(uris: List<Uri>, sourceTag: String = "manual") {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            ingestPipeline.ingestUris(uris, sourceTag)
        }
    }

    fun dismissIngestBanner() {
        ingestPipeline.clearBanner()
    }

    // ---------- Ask & Voice ----------
    fun submitQuestion(question: String, speakReply: Boolean = false) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isAnswering.value) return
        _messages.update { it + AskMessage(isUser = true, text = trimmed) }
        _isAnswering.value = true

        viewModelScope.launch {
            try {
                val reply = askOrchestrator.answerQuestion(trimmed)
                _messages.update { it + reply }
                val currentSettings = settings.value
                if (speakReply || currentSettings.ttsEnabled) {
                    voiceController.speak(reply.text, currentSettings.speechLocale)
                }
            } finally {
                _isAnswering.value = false
            }
        }
    }

    fun startVoiceInput() {
        val locale = settings.value.speechLocale
        voiceController.startListening(locale) { transcript ->
            submitQuestion(transcript, speakReply = true)
        }
    }

    fun stopVoiceInput() = voiceController.stopListening()

    fun stopSpeaking() = voiceController.stopSpeaking()

    fun toggleSpeechLocale() {
        viewModelScope.launch {
            val next = if (settings.value.speechLocale == "en-IN") "ta-IN" else "en-IN"
            settingsStore.setSpeechLocale(next)
        }
    }

    fun toggleTtsEnabled() {
        viewModelScope.launch {
            val next = !settings.value.ttsEnabled
            if (!next) voiceController.stopSpeaking()
            settingsStore.setTtsEnabled(next)
        }
    }

    fun clearChat() {
        voiceController.stopSpeaking()
        _messages.value = emptyList()
    }

    // ---------- Document Detail ----------
    fun reassignDocumentPerson(documentId: Long, personId: Long?) {
        viewModelScope.launch {
            repository.reassignDocumentPerson(documentId, personId)
        }
    }

    fun deleteDocument(documentId: Long) {
        viewModelScope.launch {
            repository.deleteDocument(documentId)
        }
    }

    // ---------- Setup: Family ----------
    fun addFamilyMember(name: String, relation: String, aliases: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch {
            repository.addPerson(cleanName, relation, aliases)
            _pendingToast.value = "Added $cleanName"
        }
    }

    fun deleteFamilyMember(person: PersonEntity) {
        viewModelScope.launch {
            repository.deletePerson(person)
        }
    }

    // ---------- Setup: Model & Lite Mode ----------
    fun setLiteMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setLiteMode(enabled)
            if (enabled) {
                engineManager.unload()
            }
        }
    }

    fun startGemmaDownload() {
        viewModelScope.launch {
            runCatching {
                val id = downloadManager.startWifiDownload()
                settingsStore.setModelDownloadId(id)
                observeDownload(id)
                _pendingToast.value = "Queued Gemma 4 E2B download (Wi-Fi only)"
            }.onFailure { e ->
                _pendingToast.value = "Download error: ${e.message}"
            }
        }
    }

    fun cancelGemmaDownload() {
        viewModelScope.launch {
            val id = settings.value.modelDownloadId
            downloadObserverJob?.cancel()
            downloadManager.cancelDownload(id)
            settingsStore.setModelDownloadId(-1L)
            _downloadStatus.value = DownloadStatus()
        }
    }

    fun deleteGemmaModel() {
        viewModelScope.launch {
            engineManager.deleteModelFile()
            _pendingToast.value = "Removed Gemma 4 E2B file"
        }
    }

    fun unloadModelNow() {
        viewModelScope.launch {
            engineManager.unload()
            _pendingToast.value = "Unloaded model from RAM"
        }
    }

    private fun observeDownload(downloadId: Long) {
        downloadObserverJob?.cancel()
        downloadObserverJob = viewModelScope.launch {
            downloadManager.observeDownload(downloadId).collect { status ->
                _downloadStatus.value = status
                if (status.completed || status.failed) {
                    engineManager.refreshFileState()
                    if (status.completed) {
                        settingsStore.setModelDownloadId(-1L)
                    }
                }
            }
        }
    }

    // ---------- Setup: Folder Scan ----------
    fun setScanCamera(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setScanCamera(enabled) }
    }

    fun setScanWhatsApp(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setScanWhatsApp(enabled) }
    }

    fun setScanDownloads(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setScanDownloads(enabled) }
    }

    fun triggerFolderScanNow() {
        FolderScanWorker.enqueueScanNow(app)
        _pendingToast.value = "Folder scan started in background"
    }

    fun setScanWhileCharging(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setScanWhileCharging(enabled)
            FolderScanWorker.scheduleChargingScan(app, enabled)
        }
    }

    // ---------- Privacy / Storage ----------
    fun clearSkippedLogs() {
        viewModelScope.launch {
            repository.clearSkippedLogs()
            _pendingToast.value = "Cleared skipped file log"
        }
    }

    fun clearAllRecords() {
        viewModelScope.launch {
            repository.clearAllRecords()
            _selectedPersonFilterId.value = null
            _pendingToast.value = "All local records cleared"
        }
    }

    // ---------- Demo Mode & Onboarding ----------
    fun loadDemoFamilyRecords() {
        viewModelScope.launch {
            val count = DemoDataSeeder.loadDemoFamilyRecords(repository)
            _selectedPersonFilterId.value = null
            _pendingToast.value = "Loaded $count demo records (tagged DEMO DATA)"
        }
    }

    fun clearDemoData() {
        viewModelScope.launch {
            repository.clearDemoData()
            _selectedPersonFilterId.value = null
            _pendingToast.value = "Cleared demo data"
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsStore.setOnboardingCompleted(true)
        }
    }

    fun consumeToast() {
        _pendingToast.value = null
    }

    override fun onCleared() {
        super.onCleared()
        voiceController.release()
    }
}
