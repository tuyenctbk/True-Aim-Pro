package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.data.CrosshairRepository
import com.example.data.analytics.AppEventTracker
import com.example.data.analytics.AppEventType
import com.example.model.CrosshairConfig
import com.example.model.PredefinedCrosshairCatalog
import com.example.ui.components.CrosshairView
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

class CrosshairOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner, SensorEventListener {

    private lateinit var windowManager: WindowManager
    private lateinit var repository: CrosshairRepository
    private lateinit var eventTracker: AppEventTracker

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var lightSensor: Sensor? = null
    private var proximitySensor: Sensor? = null

    private var isProximityHidden = false
    private var isShakeHidden = false
    private var shakeRestoreJob: Job? = null
    private var autoMinimizeJob: Job? = null
    private var dynamicOpacityFactor = MutableStateFlow(1f)
    private var currentActiveConfig: CrosshairConfig? = null

    private var crosshairView: ComposeView? = null
    private var crosshairParams: WindowManager.LayoutParams? = null

    private var calibrateView: View? = null
    private var calibrateParams: WindowManager.LayoutParams? = null

    private var quickToggleView: View? = null
    private var quickToggleParams: WindowManager.LayoutParams? = null

    private val isCrosshairVisibleState = mutableStateOf(true)
    private val isQuickPillMinimizedState = mutableStateOf(false)
    private val isQuickPillDockedRightState = mutableStateOf(false)
    private var isCalibrateMode = false

    private var lastNotifiedReticleTitle: String? = null
    private var lastNotifiedVisibility: Boolean? = null
    private var lastNotifiedLocked: Boolean? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    companion object {
        const val CHANNEL_ID = "crosshair_pro_overlay_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "ACTION_START_OVERLAY"
        const val ACTION_STOP = "ACTION_STOP_OVERLAY"
        const val ACTION_TOGGLE_VISIBILITY = "ACTION_TOGGLE_VISIBILITY"
        const val ACTION_TOGGLE_CALIBRATE = "ACTION_TOGGLE_CALIBRATE"
        const val ACTION_TOGGLE_LOCK = "ACTION_TOGGLE_HUD_LOCK"

        private const val AUTO_MINIMIZE_DELAY_MS = 3_500L

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, CrosshairOverlayService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CrosshairOverlayService::class.java))
        }

        fun toggleCalibrate(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, CrosshairOverlayService::class.java).apply {
                action = ACTION_TOGGLE_CALIBRATE
            }
            if (isServiceRunning) {
                context.startService(intent)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun toggleHudLock(context: Context) {
            if (!isServiceRunning || !Settings.canDrawOverlays(context)) return
            val intent = Intent(context, CrosshairOverlayService::class.java).apply {
                action = ACTION_TOGGLE_LOCK
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        repository = CrosshairRepository.getInstance(applicationContext)
        eventTracker = AppEventTracker.getInstance(applicationContext)

        isQuickPillDockedRightState.value = repository.hudPreferences.value.quickPillDockedRight

        createNotificationChannel()
        startForegroundCompat(buildNotification(repository.activeConfig.value))

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        initSensors()

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        showCrosshairOverlay()
        showQuickToggleFloatingWidget()
        scheduleAutoMinimizeIfEligible()
        CrosshairTileService.requestTileRefresh(this)

        serviceScope.launch {
            repository.activeConfig.collectLatest { config ->
                currentActiveConfig = config
                updateCrosshairPosition(config)
                updateNotificationIfChanged(config)
                CrosshairTileService.requestTileRefresh(this@CrosshairOverlayService)
            }
        }

        serviceScope.launch {
            repository.usageStats.collectLatest { stats ->
                if (!stats.proximityAutoHideEnabled && isProximityHidden) {
                    isProximityHidden = false
                    updateEffectiveVisibility()
                }
                if (!stats.shakeAutoToggleEnabled && isShakeHidden) {
                    isShakeHidden = false
                    updateEffectiveVisibility()
                }
                if (!stats.autoLightOpacityEnabled) {
                    dynamicOpacityFactor.value = 1f
                }
            }
        }

        serviceScope.launch {
            repository.hudPreferences.collectLatest { hudPrefs ->
                isQuickPillDockedRightState.value = hudPrefs.quickPillDockedRight
                if (hudPrefs.isHudLocked) {
                    if (isCalibrateMode) {
                        isCalibrateMode = false
                        hideCalibrateWidget()
                    }
                    autoMinimizeJob?.cancel()
                    isQuickPillMinimizedState.value = true
                    snapQuickPillToDockEdge(hudPrefs.quickPillDockedRight)
                } else if (!hudPrefs.autoMinimizeEnabled) {
                    autoMinimizeJob?.cancel()
                    isQuickPillMinimizedState.value = false
                } else if (!isQuickPillMinimizedState.value) {
                    scheduleAutoMinimizeIfEligible()
                }
                updateNotificationIfChanged(repository.activeConfig.value)
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun initSensors() {
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sensorManager?.let { sm ->
            accelerometer = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            lightSensor = sm.getDefaultSensor(Sensor.TYPE_LIGHT)
            proximitySensor = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)

            accelerometer?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            lightSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            proximitySensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val stats = repository.usageStats.value

        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                if (stats.proximityAutoHideEnabled) {
                    val distance = event.values[0]
                    val maxRange = event.sensor.maximumRange
                    val isNear = distance < maxRange && distance < 5f
                    if (isNear != isProximityHidden) {
                        isProximityHidden = isNear
                        updateEffectiveVisibility()
                    }
                }
            }

            Sensor.TYPE_LIGHT -> {
                if (stats.autoLightOpacityEnabled) {
                    val lux = event.values[0]
                    val targetFactor = when {
                        lux < 15f -> 0.55f
                        lux < 100f -> 0.80f
                        else -> 1.0f
                    }
                    if (dynamicOpacityFactor.value != targetFactor) {
                        dynamicOpacityFactor.value = targetFactor
                    }
                }
            }

            Sensor.TYPE_ACCELEROMETER -> {
                if (stats.shakeAutoToggleEnabled) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val gX = x / SensorManager.GRAVITY_EARTH
                    val gY = y / SensorManager.GRAVITY_EARTH
                    val gZ = z / SensorManager.GRAVITY_EARTH
                    val gForce = sqrt((gX * gX + gY * gY + gZ * gZ).toDouble())

                    if (gForce > 2.8) {
                        triggerShakeHide()
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun triggerShakeHide() {
        isShakeHidden = true
        updateEffectiveVisibility()

        shakeRestoreJob?.cancel()
        shakeRestoreJob = serviceScope.launch {
            delay(2500L)
            isShakeHidden = false
            updateEffectiveVisibility()
        }
    }

    private fun updateEffectiveVisibility() {
        val effectiveVisible = isCrosshairVisibleState.value && !isProximityHidden && !isShakeHidden
        crosshairView?.visibility = if (effectiveVisible) View.VISIBLE else View.GONE
    }

    private fun scheduleAutoMinimizeIfEligible() {
        autoMinimizeJob?.cancel()
        val hudPrefs = repository.hudPreferences.value
        if (!hudPrefs.autoMinimizeEnabled || hudPrefs.isHudLocked || isCalibrateMode) {
            return
        }
        autoMinimizeJob = serviceScope.launch {
            delay(AUTO_MINIMIZE_DELAY_MS)
            val latest = repository.hudPreferences.value
            if (latest.autoMinimizeEnabled && !latest.isHudLocked && !isCalibrateMode) {
                isQuickPillMinimizedState.value = true
                snapQuickPillToDockEdge(latest.quickPillDockedRight)
            }
        }
    }

    private fun expandQuickPillAndResetTimer() {
        if (repository.hudPreferences.value.isHudLocked) return
        isQuickPillMinimizedState.value = false
        scheduleAutoMinimizeIfEligible()
    }

    private fun engageHudMatchLock() {
        autoMinimizeJob?.cancel()
        if (isCalibrateMode) {
            isCalibrateMode = false
            hideCalibrateWidget()
        }
        repository.setHudLocked(true)
        isQuickPillMinimizedState.value = true
        snapQuickPillToDockEdge(repository.hudPreferences.value.quickPillDockedRight)
        updateNotification(repository.activeConfig.value)
    }

    private fun unlockHudMatchMode() {
        repository.setHudLocked(false)
        isQuickPillMinimizedState.value = false
        scheduleAutoMinimizeIfEligible()
        updateNotification(repository.activeConfig.value)
    }

    private fun getDisplayBoundsPx(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(320) to bounds.height().coerceAtLeast(320)
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.coerceAtLeast(320) to dm.heightPixels.coerceAtLeast(320)
        }
    }

    private fun dpToPx(dp: Float): Int = (dp * resources.displayMetrics.density).roundToInt()

    @SuppressLint("RtlHardcoded")
    private fun snapQuickPillToDockEdge(dockRight: Boolean) {
        val view = quickToggleView ?: return
        val params = quickToggleParams ?: return
        val (_, screenH) = getDisplayBoundsPx()
        val viewH = view.height.takeIf { it > 0 } ?: dpToPx(48f)
        val clampedY = params.y.coerceIn(dpToPx(24f), (screenH - viewH - dpToPx(24f)).coerceAtLeast(dpToPx(24f)))

        params.gravity = Gravity.TOP or if (dockRight) Gravity.RIGHT else Gravity.LEFT
        params.x = 0
        params.y = clampedY
        isQuickPillDockedRightState.value = dockRight
        repository.saveQuickPillPosition(dockRight, clampedY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_STOP -> {
                repository.setOverlayActive(false)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_VISIBILITY -> {
                isCrosshairVisibleState.value = !isCrosshairVisibleState.value
                updateEffectiveVisibility()
                updateNotification(repository.activeConfig.value)
            }

            ACTION_TOGGLE_CALIBRATE -> {
                repository.setOverlayActive(true)
                CrosshairTileService.requestTileRefresh(this)
                if (repository.hudPreferences.value.isHudLocked) {
                    repository.setHudLocked(false)
                }
                toggleCalibrationPanel()
            }

            ACTION_TOGGLE_LOCK -> {
                if (repository.hudPreferences.value.isHudLocked) {
                    unlockHudMatchMode()
                } else {
                    engageHudMatchLock()
                }
            }

            else -> {
                repository.setOverlayActive(true)
                CrosshairTileService.requestTileRefresh(this)
            }
        }
        return START_STICKY
    }

    private fun toggleCalibrationPanel() {
        isCalibrateMode = !isCalibrateMode
        eventTracker.logEvent(
            AppEventType.OVERLAY_CALIBRATION_TOGGLED,
            "overlay",
            mapOf("enabled" to isCalibrateMode)
        )
        if (isCalibrateMode) {
            autoMinimizeJob?.cancel()
            isQuickPillMinimizedState.value = false
            showCalibrateWidget()
        } else {
            hideCalibrateWidget()
            scheduleAutoMinimizeIfEligible()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isServiceRunning = false
        sensorManager?.unregisterListener(this)
        shakeRestoreJob?.cancel()
        autoMinimizeJob?.cancel()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }

        crosshairView?.let { runCatching { windowManager.removeView(it) } }
        calibrateView?.let { runCatching { windowManager.removeView(it) } }
        quickToggleView?.let { runCatching { windowManager.removeView(it) } }
        crosshairView = null
        calibrateView = null
        quickToggleView = null

        repository.setOverlayActive(false)
        CrosshairTileService.requestTileRefresh(this)
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(config: CrosshairConfig): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleVisIntent = Intent(this, CrosshairOverlayService::class.java).apply {
            action = ACTION_TOGGLE_VISIBILITY
        }
        val toggleVisPending = PendingIntent.getService(
            this,
            1,
            toggleVisIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isLocked = repository.hudPreferences.value.isHudLocked
        val middleActionIntent = Intent(this, CrosshairOverlayService::class.java).apply {
            action = if (isLocked) ACTION_TOGGLE_LOCK else ACTION_TOGGLE_CALIBRATE
        }
        val middleActionPending = PendingIntent.getService(
            this,
            2,
            middleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val middleActionLabel = if (isLocked) {
            getString(R.string.notification_unlock_hud)
        } else {
            getString(R.string.notification_calibrate)
        }

        val stopIntent = Intent(this, CrosshairOverlayService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            3,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val visibilityActionText = if (isCrosshairVisibleState.value) {
            getString(R.string.notification_hide_hud)
        } else {
            getString(R.string.notification_show_hud)
        }

        val reticleTitle = PredefinedCrosshairCatalog.resolveDisplayName(this, config)
        lastNotifiedReticleTitle = reticleTitle
        lastNotifiedVisibility = isCrosshairVisibleState.value
        lastNotifiedLocked = isLocked

        val contentText = if (isLocked) {
            getString(R.string.notification_active_reticle_locked, reticleTitle)
        } else {
            getString(R.string.notification_active_reticle, reticleTitle)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_active_title, getString(R.string.app_name)))
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_stat_crosshair)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, visibilityActionText, toggleVisPending)
            .addAction(0, middleActionLabel, middleActionPending)
            .addAction(0, getString(R.string.notification_exit), stopPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotificationIfChanged(config: CrosshairConfig) {
        val reticleTitle = PredefinedCrosshairCatalog.resolveDisplayName(this, config)
        val visible = isCrosshairVisibleState.value
        val locked = repository.hudPreferences.value.isHudLocked
        if (reticleTitle == lastNotifiedReticleTitle &&
            visible == lastNotifiedVisibility &&
            locked == lastNotifiedLocked
        ) return
        updateNotification(config)
    }

    private fun updateNotification(config: CrosshairConfig) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(config))
    }

    private fun getOverlayType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun showCrosshairOverlay() {
        val config = repository.activeConfig.value
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            getOverlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            x = config.offsetX
            y = config.offsetY
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@CrosshairOverlayService)
            setViewTreeSavedStateRegistryOwner(this@CrosshairOverlayService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val activeConfig by repository.activeConfig.collectAsState()
                val opacityFactor by dynamicOpacityFactor.collectAsState()
                val isDark by repository.isDarkMode.collectAsState()
                val effectiveConfig = activeConfig.copy(
                    opacity = (activeConfig.opacity * opacityFactor).coerceIn(0.1f, 1.0f)
                )
                MyApplicationTheme(darkTheme = isDark) {
                    CrosshairView(config = effectiveConfig)
                }
            }
        }

        crosshairView = view
        crosshairParams = params

        runCatching {
            windowManager.addView(view, params)
        }
    }

    private fun updateCrosshairPosition(config: CrosshairConfig) {
        val params = crosshairParams ?: return
        val view = crosshairView ?: return
        if (params.x != config.offsetX || params.y != config.offsetY) {
            params.x = config.offsetX
            params.y = config.offsetY
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    @SuppressLint("RtlHardcoded")
    private fun showCalibrateWidget() {
        if (calibrateView != null) return

        val (screenW, screenH) = getDisplayBoundsPx()
        val initialX = (screenW - dpToPx(248f)).coerceAtLeast(dpToPx(16f))
        val initialY = (screenH - dpToPx(430f)).coerceAtLeast(dpToPx(64f))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            getOverlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = initialX
            y = initialY
        }

        // Top header bar (excluding the right-side close button) is draggable so sliders never conflict with dragging
        val dragHeaderHeightPx = dpToPx(58f)
        val closeButtonExcludePx = dpToPx(56f)

        val frameLayout = object : FrameLayout(this) {
            private var initialParamX = 0
            private var initialParamY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var canDrag = false
            private var isDragging = false

            override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
                ev ?: return false
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> {
                        val inHeaderDragZone = ev.y <= dragHeaderHeightPx && ev.x <= (width - closeButtonExcludePx)
                        canDrag = inHeaderDragZone
                        if (canDrag) {
                            initialParamX = params.x
                            initialParamY = params.y
                            initialTouchX = ev.rawX
                            initialTouchY = ev.rawY
                            isDragging = false
                        }
                    }

                    MotionEvent.ACTION_MOVE -> {
                        if (canDrag) {
                            val dx = abs(ev.rawX - initialTouchX)
                            val dy = abs(ev.rawY - initialTouchY)
                            if (dx > 10f || dy > 10f) {
                                isDragging = true
                                return true
                            }
                        }
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        canDrag = false
                        isDragging = false
                    }
                }
                return super.onInterceptTouchEvent(ev)
            }

            override fun onTouchEvent(event: MotionEvent?): Boolean {
                event ?: return false
                when (event.action) {
                    MotionEvent.ACTION_MOVE -> {
                        if (isDragging) {
                            val (sw, sh) = getDisplayBoundsPx()
                            val maxX = (sw - width).coerceAtLeast(0)
                            val maxY = (sh - height).coerceAtLeast(0)
                            params.x = (initialParamX + (event.rawX - initialTouchX).toInt()).coerceIn(0, maxX)
                            params.y = (initialParamY + (event.rawY - initialTouchY).toInt()).coerceIn(dpToPx(24f), maxY)
                            runCatching { windowManager.updateViewLayout(this, params) }
                            return true
                        }
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (isDragging) {
                            isDragging = false
                            canDrag = false
                            if (repository.hudPreferences.value.edgeSnapEnabled) {
                                val (sw, sh) = getDisplayBoundsPx()
                                val margin = dpToPx(12f)
                                val center = params.x + (width / 2)
                                val snapRight = center >= sw / 2
                                params.x = if (snapRight) {
                                    (sw - width - margin).coerceAtLeast(0)
                                } else {
                                    margin
                                }
                                val maxY = (sh - height - dpToPx(24f)).coerceAtLeast(dpToPx(24f))
                                params.y = params.y.coerceIn(dpToPx(24f), maxY)
                                runCatching { windowManager.updateViewLayout(this, params) }
                            }
                            return true
                        }
                    }
                }
                return super.onTouchEvent(event)
            }
        }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@CrosshairOverlayService)
            setViewTreeSavedStateRegistryOwner(this@CrosshairOverlayService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val config by repository.activeConfig.collectAsState()
                val savedPresets by repository.savedPresets.collectAsState()
                val gameLoadouts by repository.gameLoadouts.collectAsState()
                val activeLoadoutId by repository.activeLoadoutId.collectAsState()
                val activeWeaponClass by repository.activeWeaponClass.collectAsState()
                val activeLoadout = gameLoadouts.firstOrNull { it.id == activeLoadoutId } ?: gameLoadouts.firstOrNull()
                val isDark by repository.isDarkMode.collectAsState()
                MyApplicationTheme(darkTheme = isDark) {
                    CalibrateFloatingWidget(
                        config = config,
                        savedPresets = savedPresets,
                        activeLoadout = activeLoadout,
                        hasMultipleLoadouts = gameLoadouts.size > 1,
                        activeWeaponClass = activeWeaponClass,
                        onSelectWeapon = { weapon ->
                            repository.selectWeaponSlot(weapon)?.let { equipped ->
                                eventTracker.logEvent(
                                    AppEventType.PRESET_EQUIPPED,
                                    "overlay",
                                    mapOf(
                                        "loadout_game" to (activeLoadout?.gameName ?: ""),
                                        "weapon_class" to weapon.name,
                                        "style" to equipped.style.name,
                                        "source" to "hud_weapon_bar"
                                    )
                                )
                            }
                        },
                        onCycleGameLoadout = { step ->
                            repository.cycleGameLoadout(step)?.let { switched ->
                                eventTracker.logEvent(
                                    AppEventType.PRESET_EQUIPPED,
                                    "overlay",
                                    mapOf(
                                        "loadout_game" to switched.gameName,
                                        "weapon_class" to repository.activeWeaponClass.value.name,
                                        "source" to "hud_game_cycle"
                                    )
                                )
                            }
                        },
                        onSelectPreset = { preset ->
                            repository.updateActiveConfig(preset)
                            eventTracker.logEvent(
                                AppEventType.PRESET_EQUIPPED,
                                "overlay",
                                mapOf("preset_name" to preset.name, "style" to preset.style.name, "source" to "hud_panel")
                            )
                        },
                        onNudge = { dx, dy ->
                            val updated = config.copy(
                                offsetX = config.offsetX + dx,
                                offsetY = config.offsetY + dy
                            )
                            repository.updateActiveConfig(updated)
                        },
                        onReset = {
                            repository.updateActiveConfig(config.copy(offsetX = 0, offsetY = 0))
                        },
                        onScaleChange = { newSize ->
                            repository.updateActiveConfig(config.copy(sizeDp = newSize.coerceIn(14f, 90f)))
                        },
                        onOpacityChange = { newOpacity ->
                            repository.updateActiveConfig(config.copy(opacity = newOpacity.coerceIn(0.10f, 1.00f)))
                        },
                        onRotationChange = { newRotation ->
                            repository.updateActiveConfig(config.copy(rotationDeg = newRotation.coerceIn(0f, 360f)))
                        },
                        onLockHud = {
                            engageHudMatchLock()
                        },
                        onClose = {
                            isCalibrateMode = false
                            hideCalibrateWidget()
                            scheduleAutoMinimizeIfEligible()
                        }
                    )
                }
            }
        }
        frameLayout.addView(composeView)

        calibrateView = frameLayout
        calibrateParams = params

        runCatching {
            windowManager.addView(frameLayout, params)
        }
    }

    private fun hideCalibrateWidget() {
        calibrateView?.let { runCatching { windowManager.removeView(it) } }
        calibrateView = null
        calibrateParams = null
    }

    @SuppressLint("RtlHardcoded")
    private fun showQuickToggleFloatingWidget() {
        if (quickToggleView != null) return

        val hudPrefs = repository.hudPreferences.value
        val dockedRight = hudPrefs.quickPillDockedRight
        isQuickPillDockedRightState.value = dockedRight

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            getOverlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or if (dockedRight) Gravity.RIGHT else Gravity.LEFT
            x = if (hudPrefs.edgeSnapEnabled) 0 else dpToPx(12f)
            y = hudPrefs.quickPillY.coerceAtLeast(dpToPx(24f))
        }

        val frameLayout = object : FrameLayout(this) {
            private var startLeftX = 0
            private var startTopY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isDragging = false

            override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
                ev ?: return false
                // In Match Lock Mode, dragging is disabled so mid-gunfight swipes never move the edge tab
                if (repository.hudPreferences.value.isHudLocked) {
                    return false
                }
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> {
                        val (sw, _) = getDisplayBoundsPx()
                        val isRightGravity = (params.gravity and Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT
                        startLeftX = if (isRightGravity) (sw - width - params.x).coerceAtLeast(0) else params.x
                        startTopY = params.y
                        initialTouchX = ev.rawX
                        initialTouchY = ev.rawY
                        isDragging = false
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = abs(ev.rawX - initialTouchX)
                        val dy = abs(ev.rawY - initialTouchY)
                        if (dx > 12f || dy > 12f) {
                            isDragging = true
                            // Normalize to TOP|LEFT during active drag for direct 1:1 finger tracking
                            params.gravity = Gravity.TOP or Gravity.LEFT
                            params.x = startLeftX
                            params.y = startTopY
                            autoMinimizeJob?.cancel()
                            return true
                        }
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        isDragging = false
                    }
                }
                return super.onInterceptTouchEvent(ev)
            }

            override fun onTouchEvent(event: MotionEvent?): Boolean {
                event ?: return false
                when (event.action) {
                    MotionEvent.ACTION_MOVE -> {
                        if (isDragging) {
                            val (sw, sh) = getDisplayBoundsPx()
                            val maxX = (sw - width).coerceAtLeast(0)
                            val maxY = (sh - height - dpToPx(24f)).coerceAtLeast(dpToPx(24f))
                            params.x = (startLeftX + (event.rawX - initialTouchX).toInt()).coerceIn(0, maxX)
                            params.y = (startTopY + (event.rawY - initialTouchY).toInt()).coerceIn(dpToPx(24f), maxY)
                            runCatching { windowManager.updateViewLayout(this, params) }
                            return true
                        }
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (isDragging) {
                            isDragging = false
                            val (sw, sh) = getDisplayBoundsPx()
                            val center = params.x + (width / 2)
                            val snapRight = center >= sw / 2
                            val maxY = (sh - height - dpToPx(24f)).coerceAtLeast(dpToPx(24f))
                            val clampedY = params.y.coerceIn(dpToPx(24f), maxY)

                            if (repository.hudPreferences.value.edgeSnapEnabled) {
                                params.gravity = Gravity.TOP or if (snapRight) Gravity.RIGHT else Gravity.LEFT
                                params.x = 0
                                params.y = clampedY
                            } else {
                                params.y = clampedY
                            }
                            isQuickPillDockedRightState.value = snapRight
                            repository.saveQuickPillPosition(snapRight, clampedY)
                            runCatching { windowManager.updateViewLayout(this, params) }
                            scheduleAutoMinimizeIfEligible()
                            return true
                        }
                    }
                }
                return super.onTouchEvent(event)
            }
        }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@CrosshairOverlayService)
            setViewTreeSavedStateRegistryOwner(this@CrosshairOverlayService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val isVisible = isCrosshairVisibleState.value
                val isMinimized = isQuickPillMinimizedState.value
                val isDockedRight = isQuickPillDockedRightState.value
                val hudPrefsState by repository.hudPreferences.collectAsState()
                val savedPresets by repository.savedPresets.collectAsState()
                val gameLoadouts by repository.gameLoadouts.collectAsState()
                val activeLoadoutId by repository.activeLoadoutId.collectAsState()
                val activeWeaponClass by repository.activeWeaponClass.collectAsState()
                val activeLoadout = gameLoadouts.firstOrNull { it.id == activeLoadoutId } ?: gameLoadouts.firstOrNull()
                val activeWeaponColorHex = activeLoadout?.configFor(activeWeaponClass)?.primaryColorHex
                    ?: repository.activeConfig.value.primaryColorHex
                val isDark by repository.isDarkMode.collectAsState()
                MyApplicationTheme(darkTheme = isDark) {
                    PersistentFloatingQuickToggle(
                        isCrosshairVisible = isVisible,
                        hasCustomPresets = savedPresets.isNotEmpty(),
                        activeWeaponClass = activeWeaponClass,
                        activeWeaponColorHex = activeWeaponColorHex,
                        isMinimized = isMinimized,
                        isLocked = hudPrefsState.isHudLocked,
                        dockedRight = isDockedRight,
                        onExpand = {
                            expandQuickPillAndResetTimer()
                        },
                        onToggle = {
                            isCrosshairVisibleState.value = !isCrosshairVisibleState.value
                            updateEffectiveVisibility()
                            updateNotification(repository.activeConfig.value)
                            scheduleAutoMinimizeIfEligible()
                        },
                        onCycleWeapon = {
                            repository.cycleNextWeaponSlot()?.let { nextWeapon ->
                                eventTracker.logEvent(
                                    AppEventType.PRESET_EQUIPPED,
                                    "overlay",
                                    mapOf(
                                        "loadout_game" to (activeLoadout?.gameName ?: ""),
                                        "weapon_class" to nextWeapon.name,
                                        "source" to "hud_pill_weapon_cycle"
                                    )
                                )
                            }
                            scheduleAutoMinimizeIfEligible()
                        },
                        onCyclePreset = {
                            repository.switchToNextCustomPreset()?.let { switched ->
                                eventTracker.logEvent(
                                    AppEventType.PRESET_EQUIPPED,
                                    "overlay",
                                    mapOf("preset_name" to switched.name, "style" to switched.style.name, "source" to "hud_quick_cycle")
                                )
                            }
                            scheduleAutoMinimizeIfEligible()
                        },
                        onToggleControls = {
                            toggleCalibrationPanel()
                        },
                        onLockHud = {
                            engageHudMatchLock()
                        },
                        onUnlockHud = {
                            unlockHudMatchMode()
                        }
                    )
                }
            }
        }
        frameLayout.addView(composeView)

        quickToggleView = frameLayout
        quickToggleParams = params

        runCatching {
            windowManager.addView(frameLayout, params)
        }
    }
}
