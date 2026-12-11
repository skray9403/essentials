package com.sameerasw.essentials.services.lite

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.sameerasw.essentials.R
import com.sameerasw.essentials.services.tiles.MobileDataNetworkController
import com.sameerasw.essentials.utils.ShellUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class Smart5gLiveStatus(
    val running: Boolean = false,
    val modeLabel: String = "Stopped",
    val is5gActive: Boolean = false,
    val rateKbps: Int = 0,
    val lastAction: String = "Idle",
)

/**
 * Demand-based 4G <-> 5G switcher with optional Auto-Metered 4G (Data Saver).
 * Zero polling when screen is off or Wi-Fi is active; samples TrafficStats only
 * while Screen ON + Cellular active.
 */
class Smart5gBoostService : Service() {
    companion object {
        private const val CHANNEL_ID = "smart_5g_boost_channel"
        private const val NOTIF_ID = 4109
        const val ACTION_START = "com.sameerasw.essentials.action.SMART_5G_START"
        const val ACTION_STOP = "com.sameerasw.essentials.action.SMART_5G_STOP"
        const val ACTION_RELOAD = "com.sameerasw.essentials.action.SMART_5G_RELOAD"

        private val _status = MutableStateFlow(Smart5gLiveStatus())
        val status: StateFlow<Smart5gLiveStatus> = _status.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, Smart5gBoostService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun reload(context: Context) {
            if (_status.value.running) {
                val intent = Intent(context, Smart5gBoostService::class.java).setAction(ACTION_RELOAD)
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, Smart5gBoostService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    @Volatile private var config: Smart5gConfig = Smart5gConfig()
    @Volatile private var screenOn: Boolean = true
    @Volatile private var onWifi: Boolean = false
    @Volatile private var onCellular: Boolean = false
    @Volatile private var is5gBoosted: Boolean = false

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallbackRegistered = false
    private var screenReceiverRegistered = false

    private val screenReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> {
                        screenOn = true
                        evaluateMonitoringState()
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        screenOn = false
                        stopPolling()
                        if (config.dropOnScreenOff && is5gBoosted) {
                            serviceScope.launch {
                                switchRadio(enable5g = false, reason = "Screen off -> 4G")
                            }
                        } else {
                            updateStatus(modeLabel = "Screen off (paused)", rateKbps = 0)
                        }
                    }
                }
            }
        }

    private val networkCallback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val wifiNow = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val cellNow = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && !wifiNow
                val wifiChanged = wifiNow != onWifi
                onWifi = wifiNow
                onCellular = cellNow

                if (wifiNow) {
                    stopPolling()
                    if (wifiChanged && config.dropOnWifi) {
                        serviceScope.launch {
                            if (is5gBoosted) {
                                switchRadio(enable5g = false, reason = "Wi-Fi -> 4G standby", applyMetered = false)
                            }
                            if (config.autoMeteredOn4g) {
                                setStrictMetered(false)
                            }
                            updateStatus(modeLabel = "Wi-Fi (paused)", rateKbps = 0)
                        }
                    } else {
                        updateStatus(modeLabel = "Wi-Fi (paused)", rateKbps = 0)
                    }
                } else {
                    evaluateMonitoringState()
                }
            }

            override fun onLost(network: Network) {
                refreshActiveNetworkFlags()
                evaluateMonitoringState()
            }
        }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        config = Smart5gPrefs.load(this)
        val pm = getSystemService(PowerManager::class.java)
        screenOn = pm?.isInteractive ?: true
        connectivityManager = getSystemService(ConnectivityManager::class.java)
        refreshActiveNetworkFlags()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiverRegistered = true

        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Smart5gPrefs.save(this, Smart5gPrefs.load(this).copy(enabled = false))
                stopPolling()
                _status.value = Smart5gLiveStatus(running = false, modeLabel = "Stopped", lastAction = "Stopped")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RELOAD -> {
                config = Smart5gPrefs.load(this)
                evaluateMonitoringState()
                return START_STICKY
            }
            else -> {
                config = Smart5gPrefs.load(this).copy(enabled = true)
                Smart5gPrefs.save(this, config)
                startForegroundCompat(buildNotification("Smart 5G ready", "Monitoring cellular demand"))
                serviceScope.launch {
                    val cur = MobileDataNetworkController.read(this@Smart5gBoostService)
                    is5gBoosted = cur.is5gEnabled
                    if (onCellular && !is5gBoosted && config.autoMeteredOn4g) {
                        setStrictMetered(true)
                    }
                    evaluateMonitoringState()
                }
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopPolling()
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        if (networkCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
        serviceScope.cancel()
        _status.value = Smart5gLiveStatus(running = false, modeLabel = "Stopped")
        super.onDestroy()
    }

    private fun refreshActiveNetworkFlags() {
        val cm = connectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        onCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true && !onWifi
    }

    private fun evaluateMonitoringState() {
        if (!screenOn) {
            stopPolling()
            updateStatus(modeLabel = "Screen off (paused)", rateKbps = 0)
            return
        }
        if (onWifi) {
            stopPolling()
            updateStatus(modeLabel = "Wi-Fi (paused)", rateKbps = 0)
            return
        }
        if (!onCellular) {
            stopPolling()
            updateStatus(modeLabel = "No cellular", rateKbps = 0)
            return
        }
        startPolling()
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = serviceScope.launch {
            var prevBytes = readMobileBytes()
            var prevTime = SystemClock.elapsedRealtime()
            var sustainedHighSec = 0f
            var sustainedLowSec = 0f

            while (isActive && screenOn && onCellular && !onWifi) {
                delay(2_000L)
                val now = SystemClock.elapsedRealtime()
                val curBytes = readMobileBytes()
                val dtSec = ((now - prevTime).coerceAtLeast(500L)) / 1000f
                val deltaBytes = (curBytes - prevBytes).coerceAtLeast(0L)
                prevBytes = curBytes
                prevTime = now

                val rateKbps = ((deltaBytes / 1024f) / dtSec).toInt()
                val cfg = config
                val inCall = cfg.skipDuringCall && isCallActive()

                if (inCall) {
                    sustainedHighSec = 0f
                    sustainedLowSec = 0f
                    updateStatus(
                        modeLabel = if (is5gBoosted) "5G (call hold)" else "4G (call hold)",
                        rateKbps = rateKbps,
                    )
                    continue
                }

                if (!is5gBoosted) {
                    if (rateKbps >= cfg.boostThresholdKbps) {
                        sustainedHighSec += dtSec
                        if (sustainedHighSec >= cfg.boostHoldSec) {
                            sustainedHighSec = 0f
                            sustainedLowSec = 0f
                            switchRadio(enable5g = true, reason = "Boosted to 5G (${formatRate(rateKbps)})")
                        }
                    } else {
                        sustainedHighSec = (sustainedHighSec - dtSec * 0.5f).coerceAtLeast(0f)
                    }
                } else {
                    if (rateKbps <= cfg.idleThresholdKbps) {
                        sustainedLowSec += dtSec
                        if (sustainedLowSec >= cfg.idleDropSec) {
                            sustainedLowSec = 0f
                            sustainedHighSec = 0f
                            switchRadio(enable5g = false, reason = "Idle -> 4G saver")
                        }
                    } else {
                        sustainedLowSec = 0f
                    }
                }

                updateStatus(
                    modeLabel = if (is5gBoosted) "5G Boost" else "4G Saver",
                    rateKbps = rateKbps,
                )
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    private fun readMobileBytes(): Long {
        val rx = TrafficStats.getMobileRxBytes().coerceAtLeast(0L)
        val tx = TrafficStats.getMobileTxBytes().coerceAtLeast(0L)
        return rx + tx
    }

    private fun isCallActive(): Boolean {
        val am = getSystemService(AudioManager::class.java) ?: return false
        return when (am.mode) {
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_RINGTONE,
            -> true
            else -> false
        }
    }

    private fun switchRadio(
        enable5g: Boolean,
        reason: String,
        applyMetered: Boolean = true,
    ) {
        if (!ShellUtils.hasPermission(this)) return
        MobileDataNetworkController.set5gEnabled(this, enable5g, notifyOnError = false)
        is5gBoosted = enable5g
        if (applyMetered && config.autoMeteredOn4g) {
            // Strict metered ON when on 4G, OFF when boosted to 5G
            setStrictMetered(!enable5g)
        }
        updateStatus(
            modeLabel = if (enable5g) "5G Boost" else "4G Saver",
            rateKbps = _status.value.rateKbps,
            lastAction = reason,
        )
    }

    private fun setStrictMetered(restrictBg: Boolean) {
        if (!ShellUtils.hasPermission(this)) return
        ShellUtils.runCommand(
            this,
            "cmd netpolicy set restrict-background ${if (restrictBg) "true" else "false"}",
            "Metered 4G",
        )
    }

    private fun updateStatus(
        modeLabel: String,
        rateKbps: Int,
        lastAction: String = _status.value.lastAction,
    ) {
        val next = Smart5gLiveStatus(
            running = true,
            modeLabel = modeLabel,
            is5gActive = is5gBoosted,
            rateKbps = rateKbps,
            lastAction = lastAction,
        )
        _status.value = next
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, buildNotification("$modeLabel · ${formatRate(rateKbps)}", lastAction))
    }

    private fun formatRate(kbps: Int): String =
        if (kbps >= 1024) String.format("%.1f MB/s", kbps / 1024f) else "$kbps KB/s"

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Smart 5G demand boost",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Switches between 4G and 5G based on live throughput"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(title: String, body: String): Notification {
        val stopIntent = Intent(this, Smart5gBoostService::class.java).setAction(ACTION_STOP)
        val stopPi = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.rounded_mobiledata_arrows_24)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stopPi)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }
}
