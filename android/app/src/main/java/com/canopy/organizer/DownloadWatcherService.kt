package com.canopy.organizer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.FileObserver
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class DownloadWatcherService : Service() {
    private lateinit var store: ConfigStore
    private var fileObserver: FileObserver? = null
    private var bridgeServer: LocalBridgeServer? = null
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private var scanTask: ScheduledFuture<*>? = null

    override fun onCreate() {
        super.onCreate()
        store = ConfigStore(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.watcher_running)))

        if (store.bridgeEnabled && bridgeServer == null) {
            bridgeServer = LocalBridgeServer(store.bridgePort, store) { fileName ->
                notifyMove("Canopy: $fileName")
            }.also { it.start() }
        }

        startWatching(store.downloadsDir)
        return START_STICKY
    }

    private fun startWatching(dir: File) {
        if (!dir.exists()) return
        fileObserver?.stopWatching()

        @Suppress("DEPRECATION")
        fileObserver = object : FileObserver(dir.absolutePath, CLOSE_WRITE or MOVED_TO) {
            override fun onEvent(event: Int, path: String?) {
                if (path.isNullOrBlank() || path.startsWith(".")) return
                scheduler.execute { scanDownloads() }
            }
        }.also { it.startWatching() }

        scanTask?.cancel(false)
        scanTask = scheduler.scheduleAtFixedRate({ scanDownloads() }, 3, 15, TimeUnit.SECONDS)
    }

    private fun scanDownloads() {
        try {
            val cfg = store.ensureConfig()
            val resultJson = NativeBridge.applyPlan(
                store.downloadsDir.absolutePath,
                cfg,
                store.journalFile.absolutePath
            )
            val obj = JSONObject(resultJson)
            val moved = obj.optInt("moved_count", 0)
            if (moved > 0) {
                notifyMove("$moved dosya düzenlendi")
            }
        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.watcher_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setOngoing(true)
            .build()

    private fun notifyMove(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .build()
        nm.notify(MOVE_NOTIFICATION_ID, n)
    }

    override fun onDestroy() {
        fileObserver?.stopWatching()
        bridgeServer?.stop()
        scanTask?.cancel(true)
        scheduler.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "canopy_watcher"
        private const val NOTIFICATION_ID = 1001
        private const val MOVE_NOTIFICATION_ID = 1002
    }
}
