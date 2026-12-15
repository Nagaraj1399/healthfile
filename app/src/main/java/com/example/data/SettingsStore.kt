package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.healthSettingsDataStore by preferencesDataStore(name = "healthfile_settings")

data class HealthSettings(
    val liteMode: Boolean = false,
    val scanCameraFolder: Boolean = true,
    val scanWhatsAppFolder: Boolean = true,
    val scanDownloadsFolder: Boolean = false,
    val scanWhileCharging: Boolean = false,
    val speechLocale: String = "en-IN", // en-IN or ta-IN
    val ttsEnabled: Boolean = true,
    val modelDownloadId: Long = -1L,
    val lastFolderScanAt: Long = 0L,
    val lastFolderScanSummary: String = "",
    val onboardingCompleted: Boolean = false,
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val LITE_MODE = booleanPreferencesKey("lite_mode")
        val SCAN_CAMERA = booleanPreferencesKey("scan_camera")
        val SCAN_WHATSAPP = booleanPreferencesKey("scan_whatsapp")
        val SCAN_DOWNLOADS = booleanPreferencesKey("scan_downloads")
        val SCAN_WHILE_CHARGING = booleanPreferencesKey("scan_while_charging")
        val SPEECH_LOCALE = stringPreferencesKey("speech_locale")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val MODEL_DOWNLOAD_ID = longPreferencesKey("model_download_id")
        val LAST_FOLDER_SCAN_AT = longPreferencesKey("last_folder_scan_at")
        val LAST_FOLDER_SCAN_SUMMARY = stringPreferencesKey("last_folder_scan_summary")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val settingsFlow: Flow<HealthSettings> = context.healthSettingsDataStore.data.map { prefs ->
        HealthSettings(
            liteMode = prefs[Keys.LITE_MODE] ?: false,
            scanCameraFolder = prefs[Keys.SCAN_CAMERA] ?: true,
            scanWhatsAppFolder = prefs[Keys.SCAN_WHATSAPP] ?: true,
            scanDownloadsFolder = prefs[Keys.SCAN_DOWNLOADS] ?: false,
            scanWhileCharging = prefs[Keys.SCAN_WHILE_CHARGING] ?: false,
            speechLocale = prefs[Keys.SPEECH_LOCALE] ?: "en-IN",
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            modelDownloadId = prefs[Keys.MODEL_DOWNLOAD_ID] ?: -1L,
            lastFolderScanAt = prefs[Keys.LAST_FOLDER_SCAN_AT] ?: 0L,
            lastFolderScanSummary = prefs[Keys.LAST_FOLDER_SCAN_SUMMARY] ?: "",
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun getSettings(): HealthSettings = settingsFlow.first()

    suspend fun setLiteMode(enabled: Boolean) {
        context.healthSettingsDataStore.edit { it[Keys.LITE_MODE] = enabled }
    }

    suspend fun setScanCamera(enabled: Boolean) {
        context.healthSettingsDataStore.edit { it[Keys.SCAN_CAMERA] = enabled }
    }

    suspend fun setScanWhatsApp(enabled: Boolean) {
        context.healthSettingsDataStore.edit { it[Keys.SCAN_WHATSAPP] = enabled }
    }

    suspend fun setScanDownloads(enabled: Boolean) {
        context.healthSettingsDataStore.edit { it[Keys.SCAN_DOWNLOADS] = enabled }
    }

    suspend fun setScanWhileCharging(enabled: Boolean) {
        context.healthSettingsDataStore.edit { it[Keys.SCAN_WHILE_CHARGING] = enabled }
    }

    suspend fun setSpeechLocale(locale: String) {
        context.healthSettingsDataStore.edit { it[Keys.SPEECH_LOCALE] = locale }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.healthSettingsDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun setModelDownloadId(id: Long) {
        context.healthSettingsDataStore.edit { it[Keys.MODEL_DOWNLOAD_ID] = id }
    }

    suspend fun setLastFolderScan(timestamp: Long, summary: String) {
        context.healthSettingsDataStore.edit {
            it[Keys.LAST_FOLDER_SCAN_AT] = timestamp
            it[Keys.LAST_FOLDER_SCAN_SUMMARY] = summary
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.healthSettingsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }
}
