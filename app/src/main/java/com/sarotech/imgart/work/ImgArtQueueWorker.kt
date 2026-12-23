package com.sarotech.imgart.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.exifinterface.media.ExifInterface
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.delay

class ImgArtQueueWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: "imgart_job"
        val mode = inputData.getString(KEY_MODE) ?: "JPG"
        val sourceUriStr = inputData.getString(KEY_SOURCE_URI) ?: return Result.failure()
        val preserveExif = inputData.getBoolean(KEY_PRESERVE_EXIF, true)
        val totalTiles = inputData.getInt(KEY_TOTAL_TILES, 4).coerceAtLeast(1)

        createChannelIfNeeded()

        for (tile in 1..totalTiles) {
            val progress = (tile * 100) / totalTiles
            setForeground(createForegroundInfo(jobId, mode, progress))
            delay(150L)
        }

        val sourceUri = Uri.parse(sourceUriStr)
        saveToMediaStore(sourceUri, jobId, mode, preserveExif)
        return Result.success()
    }

    private fun saveToMediaStore(
        sourceUri: Uri,
        jobId: String,
        ext: String,
        preserveExif: Boolean
    ) {
        val resolver = applicationContext.contentResolver
        val mime = when (ext.lowercase()) {
            "png" -> "image/png"
            "dng" -> "image/x-adobe-dng"
            else -> "image/jpeg"
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${jobId}.${ext.lowercase()}")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ImgArt")
            }
        }
        val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openInputStream(sourceUri)?.use { input ->
            resolver.openOutputStream(outUri)?.use { output ->
                input.copyTo(output)
            }
        }

        if (preserveExif && ext.equals("jpg", ignoreCase = true)) {
            copyBasicExif(sourceUri, outUri)
        }
    }

    private fun copyBasicExif(src: Uri, dst: Uri) {
        val resolver = applicationContext.contentResolver
        val tags = listOf(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME
        )
        val captured = mutableMapOf<String, String>()
        resolver.openInputStream(src)?.use { ins ->
            val inExif = ExifInterface(ins)
            for (tag in tags) {
                inExif.getAttribute(tag)?.let { captured[tag] = it }
            }
        }
        if (captured.isEmpty()) return
        resolver.openFileDescriptor(dst, "rw")?.use { pfd ->
            val outExif = ExifInterface(pfd.fileDescriptor)
            for ((k, v) in captured) {
                outExif.setAttribute(k, v)
            }
            outExif.saveAttributes()
        }
    }

    private fun createForegroundInfo(jobId: String, mode: String, progress: Int): ForegroundInfo {
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle("ImgArt • Exporting $mode")
            .setContentText("Processing $jobId ($progress%)")
            .setProgress(100, progress, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                jobId.hashCode(),
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(jobId.hashCode(), notif)
        }
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "ImgArt Queue", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "imgart_queue"
        const val KEY_JOB_ID = "job_id"
        const val KEY_MODE = "mode"
        const val KEY_SOURCE_URI = "source_uri"
        const val KEY_PRESERVE_EXIF = "preserve_exif"
        const val KEY_TOTAL_TILES = "total_tiles"
    }
}
