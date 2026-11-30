package com.antigravity.nimilauncher.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.MainActivity
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.AppLocale
import com.antigravity.nimilauncher.data.FloatingButtonMode
import com.antigravity.nimilauncher.data.LauncherSettings
import com.antigravity.nimilauncher.data.LocationRepository
import com.antigravity.nimilauncher.data.SpeedUnit
import com.antigravity.nimilauncher.data.speedIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Foreground service that owns the launcher's floating layer: an optional draggable speed readout and
 * the "back to launcher" bubble. The bubble only exists while the launcher is stopped
 * ([launcherVisible] false); press and hold to drag it, tap to bring the launcher back to the front.
 */
class OverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var speedOverlay: View? = null
    private var speedView: TextView? = null
    private var unitView: TextView? = null
    private var speedJob: Job? = null
    private var bubble: View? = null
    private var observerJob: Job? = null
    private var latestSettings = LauncherSettings()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = intent?.getStringExtra(EXTRA_MODE)
            ?.let { name -> FloatingButtonMode.entries.firstOrNull { it.name == name } }
            ?: FloatingButtonMode.HOME
        // startForegroundService() obliges the service to call startForeground() even when it stops right away.
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), foregroundType())
        } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (_: IllegalStateException) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!canRun(this, mode)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (observerJob == null) observerJob = observeLayers()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        speedOverlay?.let { runCatching { windowManager?.removeView(it) } }
        bubble?.let { runCatching { windowManager?.removeView(it) } }
        speedOverlay = null
        bubble = null
        super.onDestroy()
    }

    /** Location type when it can be used, otherwise the special-use type (Android 14+ rejects location without the grant). */
    private fun foregroundType(): Int {
        val hasLocation = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return if (!hasLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
    }

    /** Keeps the speed readout and the bubble in step with the saved mode and the launcher's visibility. */
    private fun observeLayers(): Job = scope.launch {
        val app = application as App
        combine(
            app.settings.settings.onEach { latestSettings = it }.map { it.floatingButton }.distinctUntilChanged(),
            launcherVisible,
        ) { mode, visible -> mode to visible }
            .collect { (mode, visible) ->
                if (mode == FloatingButtonMode.OFF) {
                    stopSelf()
                    return@collect
                }
                setSpeedVisible(mode == FloatingButtonMode.SPEED_HOME && canRun(this@OverlayService, mode))
                setBubbleVisible(!visible)
            }
    }

    private fun setSpeedVisible(visible: Boolean) {
        if (visible && speedOverlay == null) {
            if (addSpeedOverlay()) observeSpeed()
        } else if (!visible && speedOverlay != null) {
            speedJob?.cancel()
            speedOverlay?.let { runCatching { windowManager?.removeView(it) } }
            speedOverlay = null
        }
    }

    private fun setBubbleVisible(visible: Boolean) {
        if (visible && bubble == null) {
            addBubble()
        } else if (!visible && bubble != null) {
            bubble?.let { runCatching { windowManager?.removeView(it) } }
            bubble = null
        }
    }

    private fun observeSpeed() {
        val app = application as App
        val unitLabelKmh = getString(R.string.unit_kmh)
        val unitLabelMph = getString(R.string.unit_mph)
        speedJob = scope.launch {
            LocationRepository(this@OverlayService).locationUpdates()
                .combine(app.settings.settings) { state, settings -> state to settings.speedUnit }
                .collect { (state, unit) ->
                    val speed = state.speedMps
                    speedView?.text = if (speed == null) PLACEHOLDER else speedIn(unit, speed).toString()
                    unitView?.text = if (unit == SpeedUnit.KMH) unitLabelKmh else unitLabelMph
                }
        }
    }

    private fun manager(): WindowManager =
        windowManager ?: getSystemService(WindowManager::class.java).also { windowManager = it }

    @SuppressLint("ClickableViewAccessibility")
    /** Adds the draggable speed readout; returns false (and stops the service) when the window cannot be added. */
    private fun addSpeedOverlay(): Boolean {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(10), dp(20), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#E00B0E13"))
                setStroke(dp(2), Color.parseColor("#FF2DD4FF"))
            }
        }
        val speed = TextView(this).apply {
            text = PLACEHOLDER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 36f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        val unit = TextView(this).apply {
            setTextColor(Color.parseColor("#FF8A97A8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
        }
        container.addView(speed)
        container.addView(unit)

        val params = overlayParams(WindowManager.LayoutParams.WRAP_CONTENT).apply {
            x = dp(24)
            y = dp(96)
        }
        container.setOnTouchListener(DragListener(manager(), params))
        if (!addOverlayWindow(container, params)) return false
        speedOverlay = container
        speedView = speed
        unitView = unit
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        val size = dp(BUBBLE_DP)
        val view = ImageView(this).apply {
            setImageResource(R.drawable.ic_bubble_home)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(16), dp(16), dp(16), dp(16))
            contentDescription = getString(R.string.bubble_description)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6101419"))
                setStroke(dp(2), Color.parseColor("#FF2B8CF5"))
            }
            elevation = dp(6).toFloat()
        }
        val metrics = resources.displayMetrics
        val params = overlayParams(size).apply {
            val savedX = latestSettings.floatingX
            val savedY = latestSettings.floatingY
            x = if (savedX >= 0) savedX else metrics.widthPixels - size - dp(16)
            y = if (savedY >= 0) savedY else dp(160)
            x = x.coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
            y = y.coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
        }
        view.setOnClickListener { openLauncher() }
        view.setOnTouchListener(
            BubbleTouch(
                manager = manager(),
                params = params,
                bounds = metrics.widthPixels - size to metrics.heightPixels - size,
                slop = ViewConfiguration.get(this).scaledTouchSlop,
                onDropped = { x, y ->
                    scope.launch { (application as App).settings.setFloatingPosition(x, y) }
                },
            ),
        )
        if (addOverlayWindow(view, params)) bubble = view
    }

    /** Adds [view] as an overlay window; on a window-token or permission failure the service stops itself. */
    private fun addOverlayWindow(view: View, params: WindowManager.LayoutParams): Boolean = try {
        manager().addView(view, params)
        true
    } catch (_: WindowManager.BadTokenException) {
        stopSelf()
        false
    } catch (_: SecurityException) {
        stopSelf()
        false
    }

    private fun overlayParams(size: Int) = WindowManager.LayoutParams(
        size,
        size,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    /** Brings the launcher task back in front; allowed because this service shows a visible overlay window. */
    private fun openLauncher() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(intent)
    }

    private fun buildNotification() = run {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics,
    ).toInt()

    /** Moves the speed overlay window while the user drags it. */
    private class DragListener(
        private val manager: WindowManager,
        private val params: WindowManager.LayoutParams,
    ) : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    manager.updateViewLayout(view, params)
                }
                MotionEvent.ACTION_UP -> view.performClick()
            }
            return true
        }
    }

    /**
     * Touch handling of the bubble: a quick press is a tap (click), a press held for [LONG_PRESS_MS]
     * without moving arms dragging, and the drop position is reported through [onDropped].
     */
    private class BubbleTouch(
        private val manager: WindowManager,
        private val params: WindowManager.LayoutParams,
        private val bounds: Pair<Int, Int>,
        private val slop: Int,
        private val onDropped: (Int, Int) -> Unit,
    ) : View.OnTouchListener {
        private val handler = Handler(Looper.getMainLooper())
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var dragging = false
        private var moved = false
        private var armed: Runnable? = null

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    moved = false
                    val arm = Runnable {
                        dragging = true
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        view.animate().scaleX(DRAG_SCALE).scaleY(DRAG_SCALE).setDuration(DRAG_ANIM_MS).start()
                    }
                    armed = arm
                    handler.postDelayed(arm, LONG_PRESS_MS)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (!dragging) {
                        if (dx * dx + dy * dy > slop * slop) {
                            moved = true
                            armed?.let(handler::removeCallbacks)
                        }
                    } else {
                        params.x = (startX + dx.toInt()).coerceIn(0, bounds.first.coerceAtLeast(0))
                        params.y = (startY + dy.toInt()).coerceIn(0, bounds.second.coerceAtLeast(0))
                        manager.updateViewLayout(view, params)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    armed?.let(handler::removeCallbacks)
                    view.animate().scaleX(1f).scaleY(1f).setDuration(DRAG_ANIM_MS).start()
                    if (dragging) {
                        onDropped(params.x, params.y)
                    } else if (!moved && event.actionMasked == MotionEvent.ACTION_UP) {
                        view.performClick()
                    }
                    dragging = false
                }
            }
            return true
        }
    }

    companion object {
        private const val CHANNEL_ID = "overlay_speed"
        private const val NOTIFICATION_ID = 42
        private const val PLACEHOLDER = "--"
        private const val EXTRA_MODE = "mode"
        private const val BUBBLE_DP = 60
        private const val LONG_PRESS_MS = 350L
        private const val DRAG_SCALE = 1.12f
        private const val DRAG_ANIM_MS = 120L

        /** True while the launcher activity is started; the bubble is shown only while this is false. */
        val launcherVisible = MutableStateFlow(true)

        /** True when the overlay grant is held (and precise location too when [mode] shows the speed). */
        fun canRun(context: Context, mode: FloatingButtonMode): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            if (mode != FloatingButtonMode.SPEED_HOME) return true
            return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

        /** Starts or stops the service so it matches [mode] and the granted permissions. */
        fun sync(context: Context, mode: FloatingButtonMode) {
            val intent = Intent(context, OverlayService::class.java)
            if (mode != FloatingButtonMode.OFF && canRun(context, mode)) {
                ContextCompat.startForegroundService(context, intent.putExtra(EXTRA_MODE, mode.name))
            } else {
                context.stopService(intent)
            }
        }
    }
}
