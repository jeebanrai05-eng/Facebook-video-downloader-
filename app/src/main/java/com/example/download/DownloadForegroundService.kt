package com.example.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.FacebookDownloaderApp
import com.example.MainActivity
import com.example.R
import com.example.core.FormatUtils
import com.example.data.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initial = buildNotification(
            title = "Facebook Downloader Pro",
            text = "Preparing download queue...",
            progress = 0,
            indeterminate = true
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initial)
        }

        if (observerJob == null) {
            val repo = (application as FacebookDownloaderApp).repository
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            observerJob = serviceScope.launch {
                repo.activeQueue.collectLatest { items ->
                    val active = items.filter {
                        it.status == DownloadStatus.DOWNLOADING ||
                            it.status == DownloadStatus.QUEUED ||
                            it.status == DownloadStatus.VERIFYING
                    }
                    if (active.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@collectLatest
                    }

                    val downloading = active.filter { it.status == DownloadStatus.DOWNLOADING }
                    val aggregateSpeed = downloading.sumOf { it.speedBytesPerSec }
                    val first = downloading.firstOrNull() ?: active.first()
                    val pct = (first.progressFraction * 100f).toInt().coerceIn(0, 100)
                    val subtitle = when {
                        first.status == DownloadStatus.VERIFYING -> "Verifying integrity: ${first.title}"
                        downloading.isNotEmpty() -> {
                            "${downloading.size} active • ${FormatUtils.formatSpeedMbPerSec(aggregateSpeed)} • $pct%"
                        }
                        else -> "${active.size} queued"
                    }
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            title = first.title,
                            text = subtitle,
                            progress = pct,
                            indeterminate = first.totalBytes <= 0L || first.status == DownloadStatus.VERIFYING
                        )
                    )
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(
        title: String,
        text: String,
        progress: Int,
        indeterminate: Boolean
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setProgress(100, progress, indeterminate)
            .build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.download_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "fb_pro_downloads"
        private const val NOTIFICATION_ID = 4102
    }
}
