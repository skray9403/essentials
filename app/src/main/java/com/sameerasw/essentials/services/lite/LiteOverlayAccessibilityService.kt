package com.sameerasw.essentials.services.lite

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.UiModeManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.sameerasw.essentials.R
import com.sameerasw.essentials.services.NotificationListener
import com.sameerasw.essentials.services.tiles.MobileDataNetworkController
import com.sameerasw.essentials.services.tiles.WirelessAdbController
import com.sameerasw.essentials.ui.lite.AudioPowerLabController
import com.sameerasw.essentials.utils.ShellUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Ultra-light zero-event AccessibilityService hosting:
 * 1. Event-driven native-View Dynamic Island (detached when idle)
 * 2. Native Canvas Camera Ring Progress Bar (detached when idle)
 * 3. Left / Center / Right status-bar tap zones (single / double / long + shade swipe)
 */
class LiteOverlayAccessibilityService : AccessibilityService() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var windowManager: WindowManager
    private var torchEnabled = false

    // Status bar tap overlay strip (3 zones)
    private val zoneViews = mutableListOf<View>()

    // Dynamic Island pill view (attached ONLY while visible)
    private var islandRoot: LinearLayout? = null
    private var islandExpanded = false
    private var islandMediaActive = false
    private val hideIslandRunnable = Runnable { hideIslandAnimated() }

    // Camera Ring Progress Bar (attached ONLY while charging / volume / preview)
    private var cameraRingView: CameraRingView? = null
    private var cameraRingAnimator: ValueAnimator? = null
    private var lastChargingPct: Int = -1
    private val hideRingRunnable = Runnable { detachCameraRing() }

    // Media session tracking (event-driven, zero polling)
    private var mediaSessionManager: MediaSessionManager? = null
    private var activeMediaController: MediaController? = null
    private var mediaSessionsRegistered = false
    private var lastMediaTitle: String? = null

    private val mediaCallback =
        object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                handleMediaUpdate(activeMediaController)
            }

            override fun onMetadataChanged(metadata: MediaMetadata?) {
                handleMediaUpdate(activeMediaController)
            }
        }

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            bindBestMediaController(controllers)
        }

    private val systemReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val svc = this@LiteOverlayAccessibilityService

                when (action) {
                    Intent.ACTION_BATTERY_CHANGED -> {
                        if (!LiteOverlayPrefs.isCameraRingEnabled(svc) || !LiteOverlayPrefs.isCameraRingOnCharge(svc)) {
                            return
                        }
                        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        val charging =
                            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                status == BatteryManager.BATTERY_STATUS_FULL
                        if (!charging) {
                            if (lastChargingPct != -1) {
                                lastChargingPct = -1
                                detachCameraRing()
                            }
                            return
                        }
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                        val pct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                        if (pct != lastChargingPct || cameraRingView == null) {
                            lastChargingPct = pct
                            showCameraRing(progress = pct / 100f, autoHideMs = 0L)
                        }
                    }

                    Intent.ACTION_POWER_CONNECTED -> {
                        val bm = getSystemService(BatteryManager::class.java)
                        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                        if (LiteOverlayPrefs.isCameraRingEnabled(svc) && LiteOverlayPrefs.isCameraRingOnCharge(svc) && pct in 0..100) {
                            lastChargingPct = pct
                            showCameraRing(progress = pct / 100f, autoHideMs = 0L)
                        }
                        if (LiteOverlayPrefs.isIslandEnabled(svc) && LiteOverlayPrefs.isIslandChargingEnabled(svc)) {
                            val title = if (pct in 0..100) "Charging · $pct%" else "Charging"
                            showIslandPill(
                                title = title,
                                subtitle = "Power connected",
                                iconRes = R.drawable.rounded_bolt_24,
                                art = null,
                                isMedia = false,
                                autoHideMs = configuredTransientHideMs(3500L),
                            )
                        }
                    }

                    Intent.ACTION_POWER_DISCONNECTED -> {
                        lastChargingPct = -1
                        detachCameraRing()
                        if (LiteOverlayPrefs.isIslandEnabled(svc) && LiteOverlayPrefs.isIslandChargingEnabled(svc)) {
                            val bm = getSystemService(BatteryManager::class.java)
                            val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                            val title = if (pct in 0..100) "Unplugged · $pct%" else "Unplugged"
                            showIslandPill(
                                title = title,
                                subtitle = null,
                                iconRes = R.drawable.rounded_bolt_24,
                                art = null,
                                isMedia = false,
                                autoHideMs = configuredTransientHideMs(2200L),
                            )
                        }
                    }

                    AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                        if (!LiteOverlayPrefs.isIslandEnabled(svc) || !LiteOverlayPrefs.isIslandRingerEnabled(svc)) return
                        val am = getSystemService(AudioManager::class.java) ?: return
                        val label =
                            when (am.ringerMode) {
                                AudioManager.RINGER_MODE_SILENT -> "Silent"
                                AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                                else -> "Ring"
                            }
                        showIslandPill(
                            title = label,
                            subtitle = "Sound mode",
                            iconRes = R.drawable.rounded_notifications_24,
                            art = null,
                            isMedia = false,
                            autoHideMs = configuredTransientHideMs(2000L),
                        )
                    }

                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        if (!LiteOverlayPrefs.isIslandEnabled(svc) || !LiteOverlayPrefs.isIslandBluetoothEnabled(svc)) return
                        val dev =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                        val name = runCatching { dev?.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth device"
                        showIslandPill(
                            title = name,
                            subtitle = "Connected",
                            iconRes = R.drawable.rounded_bolt_24,
                            art = null,
                            isMedia = false,
                            autoHideMs = configuredTransientHideMs(3000L),
                        )
                    }

                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        if (!LiteOverlayPrefs.isIslandEnabled(svc) || !LiteOverlayPrefs.isIslandBluetoothEnabled(svc)) return
                        val dev =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                        val name = runCatching { dev?.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth device"
                        showIslandPill(
                            title = name,
                            subtitle = "Disconnected",
                            iconRes = R.drawable.rounded_bolt_24,
                            art = null,
                            isMedia = false,
                            autoHideMs = configuredTransientHideMs(2200L),
                        )
                    }

                    AudioManager.ACTION_HEADSET_PLUG -> {
                        if (!LiteOverlayPrefs.isIslandEnabled(svc) || !LiteOverlayPrefs.isIslandHeadsetEnabled(svc)) return
                        val plugged = intent.getIntExtra("state", 0) == 1
                        val name = intent.getStringExtra("name")?.takeIf { it.isNotBlank() } ?: "Wired / USB audio"
                        showIslandPill(
                            title = name,
                            subtitle = if (plugged) "Audio connected" else "Audio unplugged",
                            iconRes = R.drawable.rounded_bolt_24,
                            art = null,
                            isMedia = false,
                            autoHideMs = configuredTransientHideMs(2500L),
                        )
                    }

                    "android.media.VOLUME_CHANGED_ACTION" -> {
                        if (!LiteOverlayPrefs.isCameraRingEnabled(svc) || !LiteOverlayPrefs.isCameraRingOnVolume(svc)) return
                        val am = getSystemService(AudioManager::class.java) ?: return
                        val stream = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_MUSIC)
                        if (stream != AudioManager.STREAM_MUSIC && stream != AudioManager.STREAM_RING) return
                        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
                        val cur = am.getStreamVolume(stream).coerceIn(0, max)
                        showCameraRing(progress = cur.toFloat() / max.toFloat(), autoHideMs = 1800L)
                    }
                }
            }
        }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        windowManager = getSystemService(WindowManager::class.java)

        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(AudioManager.ACTION_HEADSET_PLUG)
                addAction("android.media.VOLUME_CHANGED_ACTION")
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemReceiver, filter, RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(systemReceiver, filter)
        }

        syncConfiguration()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instanceRef = null
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(systemReceiver) }
        detachStatusBarZones()
        detachIslandImmediate()
        detachCameraRing()
        unregisterMediaTracker()
        ioScope.cancel()
        super.onDestroy()
    }

    fun syncConfiguration() {
        mainHandler.post {
            if (LiteOverlayPrefs.isStatusBarTapsEnabled(this)) {
                attachStatusBarZones()
            } else {
                detachStatusBarZones()
            }

            if (LiteOverlayPrefs.isIslandEnabled(this) && LiteOverlayPrefs.isIslandMediaEnabled(this)) {
                registerMediaTracker()
            } else {
                unregisterMediaTracker()
                if (!LiteOverlayPrefs.isIslandEnabled(this)) {
                    detachIslandImmediate()
                }
            }

            if (!LiteOverlayPrefs.isCameraRingEnabled(this)) {
                lastChargingPct = -1
                detachCameraRing()
            } else if (LiteOverlayPrefs.isCameraRingOnCharge(this)) {
                val bm = getSystemService(BatteryManager::class.java)
                if (bm?.isCharging == true) {
                    val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
                    lastChargingPct = pct
                    showCameraRing(progress = pct / 100f, autoHideMs = 0L)
                }
            }
        }
    }

    fun showPreviewPill() {
        mainHandler.post {
            showIslandPill(
                title = "Essentials Lite",
                subtitle = "${LiteOverlayPrefs.getIslandStyle(this).label} · ${LiteOverlayPrefs.getIslandWidthDp(this)}dp",
                iconRes = R.drawable.rounded_bolt_24,
                art = null,
                isMedia = false,
                autoHideMs = configuredTransientHideMs(3500L),
            )
        }
    }

    fun previewCameraRing() {
        mainHandler.post {
            cameraRingAnimator?.cancel()
            showCameraRing(progress = 0.05f, autoHideMs = 3200L)
            cameraRingAnimator =
                ValueAnimator.ofFloat(0.05f, 1f).apply {
                    duration = 1400L
                    interpolator = DecelerateInterpolator()
                    addUpdateListener { anim ->
                        cameraRingView?.updateProgress(anim.animatedValue as Float)
                    }
                    start()
                }
        }
    }

    private fun configuredTransientHideMs(fallback: Long): Long {
        val pref = LiteOverlayPrefs.getIslandAutoHideMs(this)
        return if (pref <= 0L) fallback else pref
    }

    // =========================================================================
    // Camera Ring Progress Bar (native Canvas.drawArc, detached when idle)
    // =========================================================================

    private fun showCameraRing(progress: Float, autoHideMs: Long) {
        mainHandler.removeCallbacks(hideRingRunnable)
        val diamPx = dp(LiteOverlayPrefs.getCameraRingDiameterDp(this))
        val strokePx = dp(LiteOverlayPrefs.getCameraRingStrokeDp(this)).toFloat()
        val yPx = dp(LiteOverlayPrefs.getCameraRingYOffsetDp(this))
        val xPx = dp(LiteOverlayPrefs.getCameraRingXOffsetDp(this))
        val ringColor = resolveCameraRingColor(progress)

        val existing = cameraRingView
        if (existing != null) {
            existing.updateConfig(strokePx, ringColor, progress)
            val lp = existing.layoutParams as? WindowManager.LayoutParams
            if (lp != null) {
                lp.width = diamPx
                lp.height = diamPx
                lp.x = xPx
                lp.y = yPx
                runCatching { windowManager.updateViewLayout(existing, lp) }
            }
        } else {
            val view = CameraRingView(this, strokePx, ringColor, progress)
            val lp =
                WindowManager.LayoutParams(
                    diamPx,
                    diamPx,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    x = xPx
                    y = yPx
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            runCatching {
                windowManager.addView(view, lp)
                cameraRingView = view
            }
        }

        if (autoHideMs > 0L) {
            mainHandler.postDelayed(hideRingRunnable, autoHideMs)
        }
    }

    private fun detachCameraRing() {
        mainHandler.removeCallbacks(hideRingRunnable)
        cameraRingAnimator?.cancel()
        cameraRingAnimator = null
        cameraRingView?.let { v -> runCatching { windowManager.removeViewImmediate(v) } }
        cameraRingView = null
    }

    private fun resolveCameraRingColor(progress: Float): Int =
        when (LiteOverlayPrefs.getCameraRingColorMode(this)) {
            CameraRingColorMode.PURE_WHITE -> Color.WHITE
            CameraRingColorMode.BATTERY_TIERED ->
                when {
                    progress <= 0.20f -> Color.parseColor("#FF5252")
                    progress <= 0.50f -> Color.parseColor("#FFB74D")
                    else -> Color.parseColor("#69F0AE")
                }
            CameraRingColorMode.MONET_ACCENT -> monetAccentColor()
        }

    private fun monetAccentColor(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { ContextCompat.getColor(this, android.R.color.system_accent1_200) }
                .getOrDefault(Color.parseColor("#A8C7FA"))
        } else {
            Color.parseColor("#A8C7FA")
        }

    private fun monetTonalSurfaceColor(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { ContextCompat.getColor(this, android.R.color.system_neutral1_900) }
                .getOrDefault(Color.parseColor("#1E1F22"))
        } else {
            Color.parseColor("#1E1F22")
        }

    // =========================================================================
    // Status Bar Left / Center / Right Tap Zones
    // =========================================================================

    @SuppressLint("ClickableViewAccessibility")
    private fun attachStatusBarZones() {
        if (zoneViews.isNotEmpty()) return
        val metrics = resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val statusBarHeight = getStatusBarHeightPx()
        val third = screenWidth / 3

        val specs =
            listOf(
                Triple(StatusBarZone.LEFT, 0, third),
                Triple(StatusBarZone.CENTER, third, screenWidth - (third * 2)),
                Triple(StatusBarZone.RIGHT, screenWidth - third, third),
            )

        for ((zone, xOffset, widthPx) in specs) {
            val touchView = View(this).apply {
                setBackgroundColor(Color.TRANSPARENT)
                isHapticFeedbackEnabled = true
            }

            val detector =
                GestureDetector(
                    this,
                    object : GestureDetector.SimpleOnGestureListener() {
                        override fun onDown(e: MotionEvent): Boolean = true

                        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                            dispatchStatusBarAction(zone, TapGesture.SINGLE, touchView)
                            return true
                        }

                        override fun onDoubleTap(e: MotionEvent): Boolean {
                            dispatchStatusBarAction(zone, TapGesture.DOUBLE, touchView)
                            return true
                        }

                        override fun onLongPress(e: MotionEvent) {
                            dispatchStatusBarAction(zone, TapGesture.LONG, touchView)
                        }

                        override fun onFling(
                            e1: MotionEvent?,
                            e2: MotionEvent,
                            velocityX: Float,
                            velocityY: Float,
                        ): Boolean {
                            val dy = e2.y - (e1?.y ?: e2.y)
                            if (dy > dp(12) && velocityY > 250f) {
                                if (zone == StatusBarZone.RIGHT) {
                                    performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                                } else {
                                    performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                                }
                                return true
                            }
                            return false
                        }
                    },
                )

            touchView.setOnTouchListener { _, event ->
                detector.onTouchEvent(event)
                true
            }

            val lp =
                WindowManager.LayoutParams(
                    widthPx,
                    statusBarHeight,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = xOffset
                    y = 0
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }

            runCatching {
                windowManager.addView(touchView, lp)
                zoneViews.add(touchView)
            }
        }
    }

    private fun detachStatusBarZones() {
        zoneViews.forEach { v -> runCatching { windowManager.removeViewImmediate(v) } }
        zoneViews.clear()
    }

    private fun dispatchStatusBarAction(zone: StatusBarZone, gesture: TapGesture, view: View) {
        val action = LiteOverlayPrefs.getAction(this, zone, gesture)
        if (action == StatusBarAction.NONE) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        when (action) {
            StatusBarAction.NONE -> Unit
            StatusBarAction.LOCK_SCREEN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }
            StatusBarAction.SCREENSHOT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            }
            StatusBarAction.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            StatusBarAction.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            StatusBarAction.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            StatusBarAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            StatusBarAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            StatusBarAction.POWER_DIALOG -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            StatusBarAction.FLASHLIGHT -> toggleFlashlight()
            StatusBarAction.MEDIA_PLAY_PAUSE -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            StatusBarAction.MEDIA_NEXT -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            StatusBarAction.MEDIA_PREV -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            StatusBarAction.VOLUME_UP -> adjustMediaVolume(AudioManager.ADJUST_RAISE)
            StatusBarAction.VOLUME_DOWN -> adjustMediaVolume(AudioManager.ADJUST_LOWER)
            StatusBarAction.CYCLE_SOUND_MODE -> cycleSoundMode()
            StatusBarAction.TOGGLE_MOBILE_DATA -> {
                ioScope.launch {
                    val updated = MobileDataNetworkController.toggleMobileData(applicationContext)
                    MobileDataNetworkController.requestTileRefresh(applicationContext)
                    if (LiteOverlayPrefs.isIslandEnabled(applicationContext)) {
                        mainHandler.post {
                            showIslandPill(
                                title = if (updated.dataEnabled) "Mobile data ON" else "Mobile data OFF",
                                subtitle = if (updated.is5gEnabled) "5G" else "4G",
                                iconRes = R.drawable.rounded_mobiledata_arrows_24,
                                art = null,
                                isMedia = false,
                                autoHideMs = configuredTransientHideMs(2000L),
                            )
                        }
                    }
                }
            }
            StatusBarAction.TOGGLE_4G_5G -> {
                ioScope.launch {
                    val updated = MobileDataNetworkController.toggle4g5g(applicationContext)
                    if (LiteOverlayPrefs.isIslandEnabled(applicationContext)) {
                        mainHandler.post {
                            showIslandPill(
                                title = if (updated.is5gEnabled) "Switched to 5G" else "Switched to 4G",
                                subtitle = "Preferred network",
                                iconRes = R.drawable.rounded_mobiledata_arrows_24,
                                art = null,
                                isMedia = false,
                                autoHideMs = configuredTransientHideMs(2000L),
                            )
                        }
                    }
                }
            }
            StatusBarAction.TOGGLE_WIRELESS_ADB -> {
                ioScope.launch {
                    val st = WirelessAdbController.toggle(applicationContext)
                    WirelessAdbController.requestTileRefresh(applicationContext)
                    if (LiteOverlayPrefs.isIslandEnabled(applicationContext)) {
                        mainHandler.post {
                            showIslandPill(
                                title = if (st.enabled) "Wireless ADB ON" else "Wireless ADB OFF",
                                subtitle = st.endpoint,
                                iconRes = R.drawable.rounded_bolt_24,
                                art = null,
                                isMedia = false,
                                autoHideMs = configuredTransientHideMs(2500L),
                            )
                        }
                    }
                }
            }
            StatusBarAction.TOGGLE_AUTO_ROTATE -> {
                val cur = runCatching { Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) }.getOrDefault(0)
                val next = if (cur == 1) 0 else 1
                runCatching { Settings.System.putInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, next) }
                    .onFailure {
                        ioScope.launch {
                            ShellUtils.runCommand(applicationContext, "settings put system accelerometer_rotation $next", "Status bar")
                        }
                    }
            }
            StatusBarAction.TOGGLE_DARK_THEME -> {
                ioScope.launch {
                    val uiMode = getSystemService(UiModeManager::class.java)
                    val currentlyDark = uiMode?.nightMode == UiModeManager.MODE_NIGHT_YES
                    ShellUtils.runCommand(
                        applicationContext,
                        if (currentlyDark) "cmd uimode night no" else "cmd uimode night yes",
                        "Status bar",
                    )
                }
            }
            StatusBarAction.TOGGLE_DOZE -> {
                ioScope.launch { AudioPowerLabController.forceDeepDoze(applicationContext) }
            }
            StatusBarAction.LAUNCH_APP -> {
                val pkg = LiteOverlayPrefs.getLaunchAppPackage(this, zone, gesture) ?: return
                val launch = packageManager.getLaunchIntentForPackage(pkg) ?: return
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { startActivity(launch) }
            }
        }
    }

    private fun adjustMediaVolume(direction: Int) {
        val am = getSystemService(AudioManager::class.java) ?: return
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun cycleSoundMode() {
        val am = getSystemService(AudioManager::class.java) ?: return
        val next =
            when (am.ringerMode) {
                AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                else -> AudioManager.RINGER_MODE_NORMAL
            }
        runCatching { am.ringerMode = next }
    }

    private fun toggleFlashlight() {
        val cm = getSystemService(CameraManager::class.java) ?: return
        runCatching {
            val backId =
                cm.cameraIdList.firstOrNull { id ->
                    val c = cm.getCameraCharacteristics(id)
                    c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                        c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } ?: return
            torchEnabled = !torchEnabled
            cm.setTorchMode(backId, torchEnabled)
        }
    }

    private fun sendMediaKey(keyCode: Int) {
        val am = getSystemService(AudioManager::class.java) ?: return
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    // =========================================================================
    // Event-Driven Native-View Dynamic Island (customizable looks & triggers)
    // =========================================================================

    private fun registerMediaTracker() {
        if (mediaSessionsRegistered) return
        val msm = getSystemService(MediaSessionManager::class.java) ?: return
        val component = ComponentName(this, NotificationListener::class.java)
        runCatching {
            msm.addOnActiveSessionsChangedListener(sessionsChangedListener, component, mainHandler)
            mediaSessionManager = msm
            mediaSessionsRegistered = true
            bindBestMediaController(msm.getActiveSessions(component))
        }
    }

    private fun unregisterMediaTracker() {
        if (!mediaSessionsRegistered) return
        runCatching {
            activeMediaController?.unregisterCallback(mediaCallback)
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        activeMediaController = null
        mediaSessionsRegistered = false
        lastMediaTitle = null
    }

    private fun bindBestMediaController(controllers: List<MediaController>?) {
        activeMediaController?.unregisterCallback(mediaCallback)
        val best =
            controllers?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: controllers?.firstOrNull()
        activeMediaController = best
        best?.registerCallback(mediaCallback, mainHandler)
        handleMediaUpdate(best)
    }

    private fun handleMediaUpdate(controller: MediaController?) {
        if (!LiteOverlayPrefs.isIslandEnabled(this) || !LiteOverlayPrefs.isIslandMediaEnabled(this)) return
        val playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING
        if (!playing) {
            if (islandMediaActive) hideIslandAnimated()
            return
        }
        val meta = controller?.metadata ?: return
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: return
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
        val art =
            meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)

        if (title == lastMediaTitle && islandRoot != null && islandMediaActive) return
        lastMediaTitle = title

        val mediaAutoHide = LiteOverlayPrefs.getIslandAutoHideMs(this)
        showIslandPill(
            title = title,
            subtitle = artist,
            iconRes = null,
            art = art,
            isMedia = true,
            autoHideMs = mediaAutoHide,
        )
    }

    private fun showIslandPill(
        title: String,
        subtitle: String?,
        iconRes: Int?,
        art: Bitmap?,
        isMedia: Boolean,
        autoHideMs: Long,
    ) {
        mainHandler.removeCallbacks(hideIslandRunnable)
        detachIslandImmediate()

        islandExpanded = false
        islandMediaActive = isMedia

        val style = LiteOverlayPrefs.getIslandStyle(this)
        val cornerPx = dp(LiteOverlayPrefs.getIslandCornerDp(this)).toFloat()
        val pillBg =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerPx
                when (style) {
                    IslandStyle.OLED_BLACK -> setColor(Color.BLACK)
                    IslandStyle.OLED_MONET_BORDER -> {
                        setColor(Color.BLACK)
                        setStroke(dp(1), monetAccentColor())
                    }
                    IslandStyle.MATERIAL_TONAL -> {
                        setColor(monetTonalSurfaceColor())
                        setStroke(dp(1), monetAccentColor())
                    }
                }
            }

        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = pillBg
                setPadding(dp(12), dp(8), dp(14), dp(8))
                elevation = dp(6).toFloat()
            }

        val topRow =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

        val iconView =
            ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(10) }
                scaleType = ImageView.ScaleType.CENTER_CROP
                if (art != null) {
                    setImageBitmap(art)
                } else if (iconRes != null) {
                    setImageResource(iconRes)
                    setColorFilter(if (style == IslandStyle.OLED_BLACK) Color.WHITE else monetAccentColor())
                } else {
                    setImageResource(R.drawable.rounded_bolt_24)
                    setColorFilter(Color.WHITE)
                }
            }
        topRow.addView(iconView)

        val textCol =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

        val titleView =
            TextView(this).apply {
                text = title
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        textCol.addView(titleView)

        if (!subtitle.isNullOrBlank()) {
            val subView =
                TextView(this).apply {
                    text = subtitle
                    setTextColor(Color.parseColor("#B3FFFFFF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
            textCol.addView(subView)
        }
        topRow.addView(textCol)
        root.addView(topRow)

        val controlsRow =
            if (isMedia) {
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    visibility = View.GONE
                    setPadding(0, dp(8), 0, dp(2))

                    fun controlBtn(label: String, keyCode: Int): TextView =
                        TextView(this@LiteOverlayAccessibilityService).apply {
                            text = label
                            setTextColor(Color.WHITE)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            setPadding(dp(14), dp(6), dp(14), dp(6))
                            setOnClickListener {
                                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                sendMediaKey(keyCode)
                                if (autoHideMs > 0L) {
                                    mainHandler.removeCallbacks(hideIslandRunnable)
                                    mainHandler.postDelayed(hideIslandRunnable, 4500L)
                                }
                            }
                        }

                    addView(controlBtn("Prev", KeyEvent.KEYCODE_MEDIA_PREVIOUS))
                    addView(controlBtn("Play / Pause", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
                    addView(controlBtn("Next", KeyEvent.KEYCODE_MEDIA_NEXT))
                }.also { root.addView(it) }
            } else {
                null
            }

        root.setOnClickListener {
            root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            when (LiteOverlayPrefs.getIslandTapBehavior(this)) {
                IslandTapBehavior.EXPAND_CONTROLS -> {
                    if (controlsRow != null) {
                        islandExpanded = !islandExpanded
                        controlsRow.visibility = if (islandExpanded) View.VISIBLE else View.GONE
                        if (autoHideMs > 0L) {
                            mainHandler.removeCallbacks(hideIslandRunnable)
                            mainHandler.postDelayed(hideIslandRunnable, if (islandExpanded) 6000L else 3000L)
                        }
                    } else {
                        hideIslandAnimated()
                    }
                }
                IslandTapBehavior.OPEN_APP -> {
                    val pkg = activeMediaController?.packageName
                    if (pkg != null) {
                        packageManager.getLaunchIntentForPackage(pkg)?.let { intent ->
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { startActivity(intent) }
                        }
                    }
                    hideIslandAnimated()
                }
                IslandTapBehavior.PLAY_PAUSE -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                IslandTapBehavior.DISMISS -> hideIslandAnimated()
            }
        }

        val requestedW = dp(LiteOverlayPrefs.getIslandWidthDp(this))
        val maxScreenW = (resources.displayMetrics.widthPixels * 0.90f).toInt()
        val lp =
            WindowManager.LayoutParams(
                requestedW.coerceAtMost(maxScreenW),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = dp(LiteOverlayPrefs.getIslandXOffsetDp(this@LiteOverlayAccessibilityService))
                y = dp(LiteOverlayPrefs.getIslandYOffsetDp(this@LiteOverlayAccessibilityService))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

        root.scaleX = 0.78f
        root.scaleY = 0.72f
        root.alpha = 0f

        runCatching {
            windowManager.addView(root, lp)
            islandRoot = root
            root.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(260L)
                .setInterpolator(OvershootInterpolator(1.1f))
                .start()
        }

        if (autoHideMs > 0L) {
            mainHandler.postDelayed(hideIslandRunnable, autoHideMs)
        }
    }

    private fun hideIslandAnimated() {
        val root = islandRoot ?: return
        root.animate()
            .scaleX(0.75f)
            .scaleY(0.7f)
            .alpha(0f)
            .setDuration(180L)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction { detachIslandImmediate() }
            .start()
    }

    private fun detachIslandImmediate() {
        mainHandler.removeCallbacks(hideIslandRunnable)
        islandRoot?.let { v ->
            v.animate().cancel()
            runCatching { windowManager.removeViewImmediate(v) }
        }
        islandRoot = null
        islandExpanded = false
        islandMediaActive = false
    }

    private fun getStatusBarHeightPx(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dp(32)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics,
        ).toInt()

    companion object {
        @Volatile
        private var instanceRef: WeakReference<LiteOverlayAccessibilityService>? = null

        fun isServiceRunning(context: Context): Boolean {
            if (instanceRef?.get() != null) return true
            val enabled =
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ).orEmpty()
            val expected = ComponentName(context, LiteOverlayAccessibilityService::class.java).flattenToString()
            val shortName = "${context.packageName}/.services.lite.LiteOverlayAccessibilityService"
            return enabled.contains(expected, ignoreCase = true) || enabled.contains(shortName, ignoreCase = true)
        }

        fun syncIfRunning() {
            instanceRef?.get()?.syncConfiguration()
        }

        fun previewIfRunning(): Boolean {
            val svc = instanceRef?.get() ?: return false
            svc.showPreviewPill()
            return true
        }

        fun previewRingIfRunning(): Boolean {
            val svc = instanceRef?.get() ?: return false
            svc.previewCameraRing()
            return true
        }
    }
}

private class CameraRingView(
    context: Context,
    private var strokePx: Float,
    private var arcColor: Int,
    private var progress: Float,
) : View(context) {
    private val rect = RectF()
    private val trackPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#33FFFFFF")
            strokeWidth = strokePx
        }
    private val arcPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = arcColor
            strokeWidth = strokePx
        }

    fun updateProgress(value: Float) {
        progress = value.coerceIn(0f, 1f)
        invalidate()
    }

    fun updateConfig(stroke: Float, color: Int, value: Float) {
        strokePx = stroke
        arcColor = color
        progress = value.coerceIn(0f, 1f)
        trackPaint.strokeWidth = strokePx
        arcPaint.strokeWidth = strokePx
        arcPaint.color = arcColor
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = strokePx / 2f + 1f
        rect.set(inset, inset, width - inset, height - inset)
        canvas.drawOval(rect, trackPaint)
        canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint)
    }
}
