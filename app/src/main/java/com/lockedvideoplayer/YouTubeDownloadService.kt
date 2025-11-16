package com.lockedvideoplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class YouTubeDownloadService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var isDownloading = false

    companion object {
        const val EXTRA_URL = "extra_url"
        const val EXTRA_FOLDER_URI = "extra_folder_uri"

        const val ACTION_DOWNLOAD_PROGRESS = "com.lockedvideoplayer.DOWNLOAD_PROGRESS"
        const val ACTION_DOWNLOAD_COMPLETE = "com.lockedvideoplayer.DOWNLOAD_COMPLETE"
        const val ACTION_DOWNLOAD_ERROR = "com.lockedvideoplayer.DOWNLOAD_ERROR"

        const val EXTRA_PROGRESS = "extra_progress"
        const val EXTRA_STATUS = "extra_status"
        const val EXTRA_ERROR = "extra_error"

        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "download_channel"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initYoutubeDL()
    }

    private fun initYoutubeDL() {
        try {
            YoutubeDL.getInstance().init(this)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isDownloading) {
            return START_NOT_STICKY
        }

        val url = intent?.getStringExtra(EXTRA_URL) ?: return START_NOT_STICKY
        val folderUriString = intent.getStringExtra(EXTRA_FOLDER_URI) ?: return START_NOT_STICKY

        startForeground(NOTIFICATION_ID, createNotification("Starting download..."))
        isDownloading = true

        serviceScope.launch {
            downloadVideo(url, folderUriString)
        }

        return START_NOT_STICKY
    }

    private suspend fun downloadVideo(url: String, folderUriString: String) {
        try {
            // Use app's cache directory for temporary download
            val tempDir = File(cacheDir, "youtube_downloads")
            if (!tempDir.exists()) {
                tempDir.mkdirs()
            }

            val request = YoutubeDLRequest(url).apply {
                addOption("-o", "${tempDir.absolutePath}/%(title)s.%(ext)s")
                addOption("-f", "best[ext=mp4]/best")
                addOption("--no-playlist")
            }

            var lastProgress = 0f

            YoutubeDL.getInstance().execute(request) { progress, etaInSeconds, line ->
                val progressInt = progress.toInt()
                if (progressInt != lastProgress.toInt()) {
                    lastProgress = progress
                    val status = if (etaInSeconds > 0) {
                        "Downloading... ${progressInt}% (ETA: ${etaInSeconds}s)"
                    } else {
                        "Downloading... ${progressInt}%"
                    }
                    sendProgressBroadcast(progressInt, status)
                    updateNotification(status)
                }
            }

            // Find the downloaded file
            val downloadedFiles = tempDir.listFiles()?.filter { it.isFile } ?: emptyList()
            if (downloadedFiles.isEmpty()) {
                throw Exception("No file downloaded")
            }

            val downloadedFile = downloadedFiles.maxByOrNull { it.lastModified() }
                ?: throw Exception("Could not find downloaded file")

            // Move file to the selected folder via SAF
            val folderUri = Uri.parse(folderUriString)
            val docFolder = DocumentFile.fromTreeUri(this@YouTubeDownloadService, folderUri)
                ?: throw Exception("Cannot access folder")

            val mimeType = "video/mp4"
            val newDoc = docFolder.createFile(mimeType, downloadedFile.nameWithoutExtension)
                ?: throw Exception("Cannot create file in folder")

            contentResolver.openOutputStream(newDoc.uri)?.use { outputStream ->
                downloadedFile.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            }

            // Clean up temp file
            downloadedFile.delete()

            withContext(Dispatchers.Main) {
                sendCompleteBroadcast()
            }

        } catch (e: Exception) {
            e.printStackTrace()
            withContext(Dispatchers.Main) {
                sendErrorBroadcast(e.message ?: "Download failed")
            }
        } finally {
            isDownloading = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun sendProgressBroadcast(progress: Int, status: String) {
        val intent = Intent(ACTION_DOWNLOAD_PROGRESS).apply {
            putExtra(EXTRA_PROGRESS, progress)
            putExtra(EXTRA_STATUS, status)
            setPackage(packageName)
        }
        sendBroadcast(intent)
    }

    private fun sendCompleteBroadcast() {
        val intent = Intent(ACTION_DOWNLOAD_COMPLETE).apply {
            setPackage(packageName)
        }
        sendBroadcast(intent)
    }

    private fun sendErrorBroadcast(error: String) {
        val intent = Intent(ACTION_DOWNLOAD_ERROR).apply {
            putExtra(EXTRA_ERROR, error)
            setPackage(packageName)
        }
        sendBroadcast(intent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Download Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows download progress"
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Downloading Video")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(text: String) {
        val notification = createNotification(text)
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }
}
