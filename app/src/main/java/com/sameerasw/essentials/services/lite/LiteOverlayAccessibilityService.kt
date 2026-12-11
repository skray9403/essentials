package com.sameerasw.essentials.services.lite

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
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
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.sameerasw.essentials.R
import com.sameerasw.essentials.services.NotificationListener
import com.sameerasw.essentials.services.tiles.MobileDataNetworkController
import com.sameerasw.essentials.ui.lite.AudioPowerLabController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Ultra-light zero-event AccessibilityService hosting:
 * 1. Event-driven native-View Dynamic Island (detached from WindowManager when idle)
 * 2. Left / Center / Right status-bar tap zones (single / double / long press + shade swipe-down)
 *
 * Configured with accessibilityEventTypes="0" and canRetrieveWindowContent="false"
 * so it never inspects app UI trees or adds scroll overhead.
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
                if (!LiteOverlayPrefs.isIslandEnabled(this@LiteOverlayAccessibilityService)) return
                when (intent?.action) {
                    Intent.ACTION_POWER_CONNECTED -> {
                        if (!LiteOverlayPrefs.isIslandChargingEnabled(this@LiteOverlayAccessibilityService)) return
                        val bm = getSystemService(BatteryManager::class.java)
                        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                        val title = if (pct in 0..100) "Charging · $pct%" else "Charging"
                        showIslandPill(
                            title = title,
                            subtitle = "Power connected",
                            iconRes = R.drawable.rounded_bolt_24,
                            art = null,
                            isMedia = false,
                            autoHideMs = 3500L,
                        )
                    }

                    Intent.ACTION_POWER_DISCONNECTED -> {
                        if (!LiteOverlayPrefs.isIslandChargingEnabled(this@LiteOverlayAccessibilityService)) return
                        val bm = getSystemService(BatteryManager::class.java)
                        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                        val title = if (pct in 0..100) "Unplugged · $pct%" else "Unplugged"
                        showIslandPill(
                            title = title,
                            subtitle = null,
                            iconRes = R.drawable.rounded_bolt_24,
                            art = null,
                            isMedia = false,
                            autoHideMs = 2200L,
                        )
                    }

                    AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                        if (!LiteOverlayPrefs.isIslandRingerEnabled(this@LiteOverlayAccessibilityService)) return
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
                            autoHideMs = 2000L,
                        )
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
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(systemReceiver, filter)
        }

        syncConfiguration()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: accessibilityEventTypes="0"
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instanceRef = null
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(systemReceiver) }
        detachStatusBarZones()
        detachIslandImmediate()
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
        }
    }

    fun showPreviewPill() {
        mainHandler.post {
            showIslandPill(
                title = "Essentials Lite",
                subtitle = "Event-driven · 0% idle CPU",
                iconRes = R.drawable.rounded_bolt_24,
                art = null,
                isMedia = false,
                autoHideMs = 3500L,
            )
        }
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
                                // Forward pull-down gesture so notification shade stays smooth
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                }
            }
            StatusBarAction.SCREENSHOT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                }
            }
            StatusBarAction.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            StatusBarAction.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            StatusBarAction.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            StatusBarAction.FLASHLIGHT -> toggleFlashlight()
            StatusBarAction.MEDIA_PLAY_PAUSE -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            StatusBarAction.MEDIA_NEXT -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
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
                                autoHideMs = 2000L,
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
                                autoHideMs = 2000L,
                            )
                        }
                    }
                }
            }
            StatusBarAction.TOGGLE_DOZE -> {
                ioScope.launch {
                    AudioPowerLabController.forceDeepDoze(applicationContext)
                }
            }
        }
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
    // Event-Driven Native-View Dynamic Island (detached when idle)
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

        showIslandPill(
            title = title,
            subtitle = artist,
            iconRes = null,
            art = art,
            isMedia = true,
            autoHideMs = 5500L,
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

        val pillBg =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.BLACK)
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
                    setColorFilter(Color.WHITE)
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
                                mainHandler.removeCallbacks(hideIslandRunnable)
                                mainHandler.postDelayed(hideIslandRunnable, 4500L)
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
            if (controlsRow != null) {
                islandExpanded = !islandExpanded
                controlsRow.visibility = if (islandExpanded) View.VISIBLE else View.GONE
                mainHandler.removeCallbacks(hideIslandRunnable)
                mainHandler.postDelayed(hideIslandRunnable, if (islandExpanded) 6000L else 3000L)
            } else {
                hideIslandAnimated()
            }
        }

        val maxWidth = (resources.displayMetrics.widthPixels * 0.72f).toInt().coerceAtMost(dp(296))
        val lp =
            WindowManager.LayoutParams(
                maxWidth,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(6)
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
    }
}
