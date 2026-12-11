package com.sameerasw.essentials.services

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
import androidx.core.content.ContextCompat
import com.sameerasw.essentials.R
import com.sameerasw.essentials.ui.lite.AppOptimizerController
import com.sameerasw.essentials.ui.lite.CompileMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class OptimizerJobItem(
    val packageName: String,
    val label: String,
    val mode: CompileMode,
)

data class OptimizerRunState(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val currentLabel: String = "",
    val successCount: Int = 0,
    val lastFinishedMessage: String? = null,
    val completionToken: Long = 0L,
) {
    val progressFraction: Float
        get() = if (total <= 0) 0f else (completed.toFloat() / total.toFloat()).coerceIn(0.05f, 1f)
}

class AppOptimizerService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                activeJob?.cancel()
                finishAndStop("Optimization cancelled")
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val queue = pendingQueue.toList()
                if (queue.isEmpty()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureChannel()
                val initialNotification = buildNotification(
                    title = "Optimizing apps (0/${queue.size})",
                    text = "Starting ART compilation…",
                    progress = 0,
                    max = queue.size,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIFICATION_ID,
                        initialNotification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                    )
                } else {
                    startForeground(NOTIFICATION_ID, initialNotification)
                }
                startBatchLoop(queue)
            }
        }
        return START_NOT_STICKY
    }

    private fun startBatchLoop(queue: List<OptimizerJobItem>) {
        activeJob?.cancel()
        val nm = getSystemService(NotificationManager::class.java)
        _state.value = OptimizerRunState(
            isRunning = true,
            completed = 0,
            total = queue.size,
            currentLabel = "Starting ${queue.first().label}…",
            successCount = 0,
            lastFinishedMessage = null,
            completionToken = _state.value.completionToken,
        )

        activeJob = serviceScope.launch {
            var okCount = 0
            try {
                queue.forEachIndexed { idx, item ->
                    if (!isActive) return@forEachIndexed
                    val label = "Compiling ${item.label} (${item.mode.cliFlag}) · ${idx + 1}/${queue.size}"
                    _state.value = _state.value.copy(
                        isRunning = true,
                        completed = idx,
                        total = queue.size,
                        currentLabel = label,
                        successCount = okCount,
                    )
                    nm?.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            title = "Optimizing apps (${idx + 1}/${queue.size})",
                            text = "${item.label} · ${item.mode.cliFlag}",
                            progress = idx,
                            max = queue.size,
                        ),
                    )
                    val ok = AppOptimizerController.compilePackage(applicationContext, item.packageName, item.mode)
                    if (ok) okCount++
                }
                finishAndStop("Optimized $okCount/${queue.size} apps")
            } catch (_: CancellationException) {
                finishAndStop("Cancelled ($okCount/${queue.size} optimized)")
            } catch (t: Throwable) {
                finishAndStop("Stopped: ${t.message ?: "error"} ($okCount/${queue.size})")
            }
        }
    }

    private fun finishAndStop(summary: String) {
        pendingQueue = emptyList()
        _state.value = OptimizerRunState(
            isRunning = false,
            completed = 0,
            total = 0,
            currentLabel = "",
            successCount = _state.value.successCount,
            lastFinishedMessage = summary,
            completionToken = System.currentTimeMillis(),
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App optimizer",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows progress while compiling apps with ART"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        progress: Int,
        max: Int,
    ): Notification {
        val cancelIntent = Intent(this, AppOptimizerService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            0,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.rounded_bolt_24)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setProgress(max, progress, false)
            .addAction(0, "Cancel", cancelPendingIntent)
            .build()
    }

    override fun onDestroy() {
        activeJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "app_optimizer_channel"
        private const val NOTIFICATION_ID = 4118
        private const val ACTION_START = "com.sameerasw.essentials.action.START_OPTIMIZER"
        private const val ACTION_CANCEL = "com.sameerasw.essentials.action.CANCEL_OPTIMIZER"

        @Volatile
        private var pendingQueue: List<OptimizerJobItem> = emptyList()

        private val _state = MutableStateFlow(OptimizerRunState())
        val state: StateFlow<OptimizerRunState> = _state.asStateFlow()

        fun startBatch(context: Context, items: List<OptimizerJobItem>) {
            if (items.isEmpty() || _state.value.isRunning) return
            pendingQueue = items
            val intent = Intent(context, AppOptimizerService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            if (!_state.value.isRunning) return
            val intent = Intent(context, AppOptimizerService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }
}
