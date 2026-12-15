package com.example.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File

data class DownloadStatus(
    val isActive: Boolean = false,
    val progressPercent: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val statusText: String = "",
    val failed: Boolean = false,
    val completed: Boolean = false,
)

class ModelDownloadManager(
    private val context: Context,
    private val engineManager: GemmaEngineManager,
) {
    private val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    fun startWifiDownload(): Long {
        val targetFile = engineManager.getModelFile()
        if (targetFile.exists() && targetFile.length() < GemmaEngineManager.EXPECTED_MODEL_MIN_BYTES) {
            targetFile.delete()
        }

        val request = DownloadManager.Request(Uri.parse(GemmaEngineManager.MODEL_DOWNLOAD_URL))
            .setTitle("Gemma 4 E2B (HealthFile)")
            .setDescription("Downloading on-device reader model (2.6 GB, Wi-Fi only)")
            .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)
            .setAllowedOverMetered(false)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context,
                "models",
                GemmaEngineManager.MODEL_FILE_NAME,
            )

        return dm.enqueue(request)
    }

    fun cancelDownload(downloadId: Long) {
        if (downloadId > 0L) {
            runCatching { dm.remove(downloadId) }
        }
        val partial = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            GemmaEngineManager.MODEL_FILE_NAME,
        )
        if (partial.exists()) runCatching { partial.delete() }
    }

    fun pollStatus(downloadId: Long): DownloadStatus {
        if (downloadId <= 0L) return DownloadStatus()
        val query = DownloadManager.Query().setFilterById(downloadId)
        dm.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) return DownloadStatus()
            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val bytesIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val reasonIdx = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)

            val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else 0
            val downloaded = if (bytesIdx >= 0) cursor.getLong(bytesIdx) else 0L
            val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else 0L
            val reason = if (reasonIdx >= 0) cursor.getInt(reasonIdx) else 0
            val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0

            return when (status) {
                DownloadManager.STATUS_RUNNING -> DownloadStatus(
                    isActive = true,
                    progressPercent = pct,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    statusText = "Downloading $pct%",
                )
                DownloadManager.STATUS_PENDING -> DownloadStatus(
                    isActive = true,
                    progressPercent = pct,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    statusText = "Queued for Wi-Fi…",
                )
                DownloadManager.STATUS_PAUSED -> DownloadStatus(
                    isActive = true,
                    progressPercent = pct,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    statusText = when (reason) {
                        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for Wi-Fi…"
                        DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi…"
                        else -> "Paused ($pct%)"
                    },
                )
                DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus(
                    isActive = false,
                    progressPercent = 100,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    statusText = "Download complete",
                    completed = true,
                )
                DownloadManager.STATUS_FAILED -> DownloadStatus(
                    isActive = false,
                    progressPercent = pct,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    statusText = "Download failed (code $reason)",
                    failed = true,
                )
                else -> DownloadStatus()
            }
        }
        return DownloadStatus()
    }

    fun observeDownload(downloadId: Long): Flow<DownloadStatus> = flow {
        if (downloadId <= 0L) return@flow
        while (true) {
            val status = pollStatus(downloadId)
            emit(status)
            if (!status.isActive) {
                engineManager.refreshFileState()
                break
            }
            delay(1000L)
        }
    }
}
