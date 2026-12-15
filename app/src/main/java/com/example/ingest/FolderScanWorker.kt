package com.example.ingest

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.HealthFileApplication
import java.util.concurrent.TimeUnit

class FolderScanWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HealthFileApplication ?: return Result.failure()
        val settings = app.settingsStore.getSettings()
        val uris = querySelectedFolders(
            context = app,
            includeCamera = settings.scanCameraFolder,
            includeWhatsApp = settings.scanWhatsAppFolder,
            includeDownloads = settings.scanDownloadsFolder,
        )
        if (uris.isEmpty()) {
            app.settingsStore.setLastFolderScan(System.currentTimeMillis(), "No matching photos found")
            return Result.success()
        }

        val summary = app.ingestPipeline.ingestUris(uris.take(120), sourceTag = "folder_scan")
        app.settingsStore.setLastFolderScan(
            System.currentTimeMillis(),
            summary.completedBanner ?: "Scanned ${uris.size} items",
        )
        return Result.success()
    }

    private fun querySelectedFolders(
        context: Context,
        includeCamera: Boolean,
        includeWhatsApp: Boolean,
        includeDownloads: Boolean,
    ): List<Uri> {
        val uris = mutableListOf<Uri>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.RELATIVE_PATH
            } else {
                MediaStore.Images.Media.DATA
            },
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val pathCol = cursor.getColumnIndex(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.Images.Media.RELATIVE_PATH
                    } else {
                        MediaStore.Images.Media.DATA
                    }
                )
                while (cursor.moveToNext() && uris.size < 250) {
                    val path = if (pathCol >= 0) (cursor.getString(pathCol) ?: "").lowercase() else ""
                    val matches =
                        (includeCamera && (path.contains("dcim/camera") || path.contains("camera"))) ||
                            (includeWhatsApp && path.contains("whatsapp")) ||
                            (includeDownloads && path.contains("download"))
                    if (matches) {
                        val id = cursor.getLong(idCol)
                        uris.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id))
                    }
                }
            }
        }
        return uris
    }

    companion object {
        private const val WORK_SCAN_NOW = "healthfile_scan_now"
        private const val WORK_SCAN_CHARGING = "healthfile_scan_charging"

        fun enqueueScanNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<FolderScanWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_SCAN_NOW,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun scheduleChargingScan(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_SCAN_CHARGING)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiresCharging(true)
                .setRequiresDeviceIdle(true)
                .build()
            val periodic = PeriodicWorkRequestBuilder<FolderScanWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_SCAN_CHARGING,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodic,
            )
        }
    }
}
