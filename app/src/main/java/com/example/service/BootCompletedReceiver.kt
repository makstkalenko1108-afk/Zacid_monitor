package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val coordinator = RadarSyncCoordinator.getInstance(context.applicationContext)
                val settings = runCatching { coordinator.repository.settingsFlow.first() }.getOrNull()
                if (settings != null && settings.alerts.backgroundMonitoringEnabled) {
                    RadarMonitorService.syncServiceState(context.applicationContext, true)
                }
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
