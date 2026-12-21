package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.alerts.RadarAlertEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RadarMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val coordinator = RadarSyncCoordinator.getInstance(this)
        coordinator.alertEngine.ensureNotificationChannels()
        startForeground(NOTIFICATION_ID, buildStatusNotification("Ініціалізація фонового моніторингу…"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch {
                val coordinator = RadarSyncCoordinator.getInstance(this@RadarMonitorService)
                coordinator.repository.updateAlertSettings { it.copy(backgroundMonitoringEnabled = false) }
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val coordinator = RadarSyncCoordinator.getInstance(this)
        coordinator.alertEngine.ensureNotificationChannels()
        startForeground(NOTIFICATION_ID, buildStatusNotification("Моніторинг каналів та тривог активний 24/7"))

        if (pollingJob?.isActive != true) {
            pollingJob = serviceScope.launch {
                coordinator.repository.ensureInitialized()
                while (isActive) {
                    val settings = runCatching { coordinator.repository.settingsFlow.first() }.getOrNull()
                    if (settings != null && !settings.alerts.backgroundMonitoringEnabled) {
                        stopSelf()
                        break
                    }
                    val intervalSec = (settings?.refreshIntervalSeconds ?: 6).let {
                        if (it <= 0) 60 else it.coerceAtLeast(5)
                    }
                    val summary = runCatching { coordinator.performSync() }.getOrNull()
                    if (summary != null) {
                        val notifText = if (summary.onlineChannels > 0 || summary.liveAlertsCount > 0) {
                            "Онлайн: ${summary.onlineChannels}/${summary.totalChannels} кан. • Тривог: ${summary.liveAlertsCount}"
                        } else {
                            "Очікування з'єднання • авто-повтор"
                        }
                        updateNotification(notifText)
                    }
                    delay(intervalSec * 1000L)
                }
            }
        }
        return START_STICKY
    }

    private fun updateNotification(contentText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return
        runCatching {
            nm.notify(NOTIFICATION_ID, buildStatusNotification(contentText))
        }
    }

    private fun buildStatusNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            9101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, RadarMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            9102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, RadarAlertEngine.CHANNEL_MONITOR_STATUS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ABK_MONITOR • Фоновий радар")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Вимкнути", stopPendingIntent)
            .build()
    }

    override fun onDestroy() {
        pollingJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 9100
        const val ACTION_START = "com.example.action.START_RADAR_MONITOR"
        const val ACTION_STOP = "com.example.action.STOP_RADAR_MONITOR"

        fun syncServiceState(context: Context, shouldRun: Boolean) {
            runCatching {
                val appCtx = context.applicationContext
                val intent = Intent(appCtx, RadarMonitorService::class.java)
                if (shouldRun) {
                    intent.action = ACTION_START
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        ContextCompat.startForegroundService(appCtx, intent)
                    } else {
                        appCtx.startService(intent)
                    }
                } else {
                    appCtx.stopService(intent)
                }
            }
        }
    }
}
