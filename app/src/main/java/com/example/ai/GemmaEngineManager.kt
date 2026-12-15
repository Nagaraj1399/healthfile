package com.example.ai

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

enum class ActiveReader(val badgeLabel: String) {
    GEMMA_GPU("Gemma 4 E2B GPU"),
    GEMMA_CPU("Gemma 4 E2B CPU"),
    LITE("Lite"),
}

data class ModelRuntimeState(
    val modelFileExists: Boolean = false,
    val modelSizeBytes: Long = 0L,
    val modelPath: String = "",
    val isLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val activeBackendLabel: String = "Lite",
    val lastInferenceMs: Long = 0L,
    val lastError: String? = null,
)

/**
 * Single application-scoped owner for LiteRT-LM Engine and Conversation.
 * Guarantees at most ONE model in memory, single-thread executor ownership,
 * safe GPU -> CPU fallback, and clean unload on onTrimMemory().
 */
class GemmaEngineManager(private val context: Context) {

    companion object {
        const val MODEL_FILE_NAME = "gemma-4-E2B-it.litertlm"
        const val MODEL_DOWNLOAD_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
        const val EXPECTED_MODEL_MIN_BYTES = 2_000_000_000L // ~2.6 GB sanity floor
        private const val TAG = "GemmaEngineManager"
    }

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "litertlm-engine-thread").apply { isDaemon = true }
    }
    private val engineDispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + engineDispatcher)
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var activeConversation: Conversation? = null
    private var loadedBackend: ActiveReader = ActiveReader.LITE

    private val _state = MutableStateFlow(readFileState())
    val state: StateFlow<ModelRuntimeState> = _state.asStateFlow()

    fun getModelsDir(): File {
        val dir = context.getExternalFilesDir("models") ?: File(context.filesDir, "models")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getModelFile(): File = File(getModelsDir(), MODEL_FILE_NAME)

    fun refreshFileState(): ModelRuntimeState {
        val file = getModelFile()
        val exists = file.exists() && file.length() > 100_000_000L
        val updated = _state.value.copy(
            modelFileExists = exists,
            modelSizeBytes = if (file.exists()) file.length() else 0L,
            modelPath = file.absolutePath,
            isLoaded = engine != null,
            activeBackendLabel = if (engine != null) loadedBackend.badgeLabel else ActiveReader.LITE.badgeLabel,
        )
        _state.value = updated
        return updated
    }

    private fun readFileState(): ModelRuntimeState {
        val file = getModelFile()
        return ModelRuntimeState(
            modelFileExists = file.exists() && file.length() > 100_000_000L,
            modelSizeBytes = if (file.exists()) file.length() else 0L,
            modelPath = file.absolutePath,
        )
    }

    /**
     * Ensures the model engine is loaded (trying GPU first, falling back to CPU).
     * Never throws; returns the active reader tier.
     */
    suspend fun ensureLoaded(
        allowGemma: Boolean,
        preferGpu: Boolean = true,
    ): ActiveReader = withContext(engineDispatcher) {
        mutex.withLock {
            val fileState = refreshFileState()
            if (!allowGemma || !fileState.modelFileExists) {
                return@withLock ActiveReader.LITE
            }
            if (engine != null) {
                return@withLock loadedBackend
            }

            _state.value = _state.value.copy(isLoading = true, lastError = null)
            val modelPath = fileState.modelPath
            val cachePath = context.cacheDir.absolutePath

            val attemptOrder = if (preferGpu) {
                listOf(ActiveReader.GEMMA_GPU, ActiveReader.GEMMA_CPU)
            } else {
                listOf(ActiveReader.GEMMA_CPU)
            }

            for (target in attemptOrder) {
                var candidateEngine: Engine? = null
                try {
                    val primaryBackend = if (target == ActiveReader.GEMMA_GPU) Backend.GPU() else Backend.CPU()
                    val config = EngineConfig(
                        modelPath = modelPath,
                        backend = primaryBackend,
                        visionBackend = if (target == ActiveReader.GEMMA_GPU) Backend.GPU() else Backend.CPU(),
                        cacheDir = cachePath,
                    )
                    candidateEngine = Engine(config)
                    candidateEngine.initialize()
                    engine = candidateEngine
                    loadedBackend = target
                    _state.value = _state.value.copy(
                        isLoaded = true,
                        isLoading = false,
                        activeBackendLabel = target.badgeLabel,
                        lastError = null,
                    )
                    return@withLock target
                } catch (e: Throwable) {
                    Log.w(TAG, "Failed to initialize ${target.badgeLabel}: ${e.message}")
                    // Per LiteRT-LM lifecycle mandate: never call close() on an engine whose initialize threw
                    candidateEngine = null
                    _state.value = _state.value.copy(lastError = e.message)
                }
            }

            _state.value = _state.value.copy(
                isLoaded = false,
                isLoading = false,
                activeBackendLabel = ActiveReader.LITE.badgeLabel,
            )
            ActiveReader.LITE
        }
    }

    /**
     * Runs multimodal extraction on an image file + strict JSON prompt.
     * Creates a fresh single-turn conversation and closes it cleanly afterwards.
     */
    suspend fun generateWithImage(
        imageFilePath: String,
        prompt: String,
        systemInstruction: String,
    ): Pair<String, Long>? = withContext(engineDispatcher) {
        mutex.withLock {
            val activeEngine = engine ?: return@withLock null
            var conv: Conversation? = null
            val start = System.currentTimeMillis()
            try {
                conv = activeEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(systemInstruction),
                        samplerConfig = SamplerConfig(
                            topK = 10,
                            topP = 0.85,
                            temperature = 0.1,
                        ),
                    )
                )
                activeConversation = conv
                val reply = conv.sendMessage(
                    Contents.of(
                        Content.ImageFile(imageFilePath),
                        Content.Text(prompt),
                    )
                )
                val elapsed = System.currentTimeMillis() - start
                _state.value = _state.value.copy(lastInferenceMs = elapsed)
                Pair(reply.toString(), elapsed)
            } catch (e: Throwable) {
                Log.w(TAG, "Vision inference failed: ${e.message}")
                _state.value = _state.value.copy(lastError = e.message)
                null
            } finally {
                runCatching { conv?.close() }
                activeConversation = null
            }
        }
    }

    /**
     * Runs text-only generation (for Ask tool routing and phrasing verified facts).
     */
    suspend fun generateText(
        prompt: String,
        systemInstruction: String,
        temperature: Double = 0.1,
    ): Pair<String, Long>? = withContext(engineDispatcher) {
        mutex.withLock {
            val activeEngine = engine ?: return@withLock null
            var conv: Conversation? = null
            val start = System.currentTimeMillis()
            try {
                conv = activeEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(systemInstruction),
                        samplerConfig = SamplerConfig(
                            topK = 16,
                            topP = 0.9,
                            temperature = temperature,
                        ),
                    )
                )
                activeConversation = conv
                val reply = conv.sendMessage(prompt)
                val elapsed = System.currentTimeMillis() - start
                _state.value = _state.value.copy(lastInferenceMs = elapsed)
                Pair(reply.toString(), elapsed)
            } catch (e: Throwable) {
                Log.w(TAG, "Text inference failed: ${e.message}")
                _state.value = _state.value.copy(lastError = e.message)
                null
            } finally {
                runCatching { conv?.close() }
                activeConversation = null
            }
        }
    }

    /**
     * Safe single-shot unload (called from onTrimMemory or user button).
     */
    suspend fun unload() = withContext(engineDispatcher) {
        mutex.withLock {
            unloadInternal()
        }
    }

    fun unloadAsync() {
        executor.execute {
            runCatching {
                activeConversation?.cancelProcess()
                activeConversation?.close()
                activeConversation = null
                engine?.close()
                engine = null
                loadedBackend = ActiveReader.LITE
                _state.value = _state.value.copy(
                    isLoaded = false,
                    isLoading = false,
                    activeBackendLabel = ActiveReader.LITE.badgeLabel,
                )
            }
        }
    }

    private fun unloadInternal() {
        runCatching { activeConversation?.cancelProcess() }
        runCatching { activeConversation?.close() }
        activeConversation = null
        runCatching { engine?.close() }
        engine = null
        loadedBackend = ActiveReader.LITE
        _state.value = _state.value.copy(
            isLoaded = false,
            isLoading = false,
            activeBackendLabel = ActiveReader.LITE.badgeLabel,
        )
    }

    fun deleteModelFile(): Boolean {
        unloadAsync()
        val file = getModelFile()
        val deleted = if (file.exists()) file.delete() else false
        refreshFileState()
        return deleted
    }
}
