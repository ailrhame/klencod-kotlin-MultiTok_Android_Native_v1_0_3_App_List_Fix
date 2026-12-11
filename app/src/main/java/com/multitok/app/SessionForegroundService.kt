package com.multitok.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class SessionForegroundService : Service() {
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var overlayVisible = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val notificationTicker = object : Runnable {
        override fun run() {
            if (!SessionStore.prepared(this@SessionForegroundService)) return
            updateNotification(notificationStatus())
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            if (SessionStore.prepared(this)) {
                startForeground(NOTIFICATION_ID, notification(notificationStatus()))
                showOverlay()
                setOverlayVisible(SessionStore.targetForeground(this))
                startNotificationTicker()
            } else {
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
        if (intent == null) return START_STICKY
        when (intent.action) {
            ACTION_PREPARE -> {
                intent.getStringExtra(EXTRA_TARGET_PACKAGE)?.let { pkg ->
                    if (pkg == SessionStore.selectedPackage(this)) {
                        SessionStore.setPrepared(this, true)
                        startForeground(NOTIFICATION_ID, notification("بانتظار بدء التشغيل"))
                        showOverlay()
                        setOverlayVisible(SessionStore.targetForeground(this))
                        updateNotification("بانتظار التطبيق المحدد")
                        startNotificationTicker()
                    }
                }
            }
            ACTION_START -> {
                if (!SessionStore.active(this)) SessionStore.start(this)
                ensureForeground("الجلسة جاهزة")
                updateNotification(if (SessionStore.targetForeground(this)) "الجلسة تعمل" else "بانتظار التطبيق المحدد")
                refreshOverlayControls()
                startNotificationTicker()
            }
            ACTION_PAUSE -> {
                SessionStore.pause(this)
                updateNotification("الجلسة متوقفة مؤقتاً")
                refreshOverlayControls()
            }
            ACTION_RESUME -> {
                SessionStore.resume(this)
                updateNotification(if (SessionStore.targetForeground(this)) "الجلسة تعمل" else "بانتظار التطبيق المحدد")
                refreshOverlayControls()
                startNotificationTicker()
            }
            ACTION_TARGET_STATE -> {
                val foreground = intent.getBooleanExtra(EXTRA_TARGET_FOREGROUND, false)
                setOverlayVisible(foreground)
                startNotificationTicker()
                if (SessionStore.active(this)) {
                    updateNotification(
                        when {
                            SessionStore.paused(this) -> "الجلسة متوقفة مؤقتاً"
                            foreground -> "الجلسة تعمل داخل التطبيق المحدد"
                            else -> "معلقة خارج التطبيق المحدد"
                        }
                    )
                }
            }
            ACTION_STOP -> {
                SessionStore.stop(this)
                SessionStore.setPrepared(this, false)
                mainHandler.removeCallbacks(notificationTicker)
                removeOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_REFRESH -> updateNotification(notificationStatus())
        }
        return START_STICKY
    }

    private fun ensureForeground(status: String) {
        startForeground(NOTIFICATION_ID, notification(status))
    }

    private fun notificationStatus(): String = when {
        !SessionStore.active(this) -> "جاهز"
        SessionStore.paused(this) -> "الجلسة متوقفة مؤقتاً"
        !SessionStore.targetForeground(this) -> "معلقة خارج التطبيق المحدد"
        else -> "الجلسة تعمل داخل التطبيق المحدد"
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "جلسة MultiTok", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(status: String): Notification {
        val open = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java), PendingFlags)
        val stats = "الانتقالات: ${SessionStore.count(this)} • الوقت: ${formatDuration(SessionStore.elapsed(this))}"
        val detail = "$status • ${SessionStore.selectedName(this) ?: "التطبيق المحدد"}\n$stats"
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("MultiTok • ${SessionStore.selectedName(this) ?: "جلسة التطبيق"}")
            .setContentText(stats)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(open)
            .setOngoing(SessionStore.active(this) || overlayView != null || SessionStore.prepared(this))
            .setOnlyAlertOnce(true)
        if (SessionStore.active(this) && !SessionStore.paused(this)) {
            builder.addAction(android.R.drawable.ic_media_pause, "إيقاف مؤقت", actionPending(ACTION_PAUSE, 12))
        } else if (SessionStore.active(this)) {
            builder.addAction(android.R.drawable.ic_media_play, "استئناف", actionPending(ACTION_RESUME, 11))
        } else {
            builder.addAction(android.R.drawable.ic_media_play, "بدء", actionPending(ACTION_START, 14))
        }
        builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "إنهاء", actionPending(ACTION_STOP, 13))
        return builder.build()
    }

    private fun actionPending(action: String, request: Int): PendingIntent {
        val intent = Intent(this, SessionActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(this, request, intent, PendingFlags)
    }

    private fun updateNotification(status: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(status))
    }

    private fun startNotificationTicker() {
        mainHandler.removeCallbacks(notificationTicker)
        if (SessionStore.prepared(this)) mainHandler.post(notificationTicker)
    }

    private fun formatDuration(millis: Long): String {
        val totalSeconds = millis.coerceAtLeast(0L) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds)
        else String.format(java.util.Locale.ROOT, "%02d:%02d", minutes, seconds)
    }

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this) || overlayView != null) return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(7), dp(8), dp(7))
            setBackgroundColor(0xEE171522.toInt())
        }
        val logo = TextView(this).apply {
            text = "M"
            textSize = 18f
            setTextColor(0xFFB9A4FF.toInt())
            setPadding(dp(7), dp(4), dp(9), dp(4))
        }
        val action = Button(this).apply {
            text = if (SessionStore.active(this@SessionForegroundService)) {
                if (SessionStore.paused(this@SessionForegroundService)) "استئناف" else "إيقاف مؤقت"
            } else "بدء التشغيل"
            setOnClickListener {
                when {
                    !SessionStore.active(this@SessionForegroundService) -> command(this@SessionForegroundService, ACTION_START)
                    SessionStore.paused(this@SessionForegroundService) -> command(this@SessionForegroundService, ACTION_RESUME)
                    else -> command(this@SessionForegroundService, ACTION_PAUSE)
                }
            }
        }
        val stop = TextView(this).apply {
            text = "✕"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(10), dp(8), dp(8), dp(8))
            setOnClickListener { command(this@SessionForegroundService, ACTION_STOP) }
        }
        root.addView(logo)
        root.addView(action)
        root.addView(stop)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(140)
        }
        root.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x; startY = params.y
                        touchX = event.rawX; touchY = event.rawY
                        return false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = (startX - (event.rawX - touchX).toInt()).coerceAtLeast(0)
                        params.y = (startY + (event.rawY - touchY).toInt()).coerceAtLeast(0)
                        try { windowManager?.updateViewLayout(root, params) } catch (_: IllegalArgumentException) { }
                        return true
                    }
                }
                return false
            }
        })
        try {
            windowManager?.addView(root, params)
            overlayView = root
            overlayParams = params
            overlayVisible = true
        } catch (_: SecurityException) {
            overlayView = null
            overlayParams = null
        } catch (_: Exception) {
            overlayView = null
            overlayParams = null
        }
    }

    private fun setOverlayVisible(visible: Boolean) {
        val view = overlayView ?: return
        if (overlayVisible == visible) return
        view.visibility = if (visible) View.VISIBLE else View.GONE
        overlayVisible = visible
    }

    private fun refreshOverlayControls() {
        val view = overlayView as? LinearLayout ?: return
        val action = view.getChildAt(1) as? Button ?: return
        action.text = when {
            !SessionStore.active(this) -> "بدء التشغيل"
            SessionStore.paused(this) -> "استئناف"
            else -> "إيقاف مؤقت"
        }
        updateNotification(notificationStatus())
    }

    private fun removeOverlay() {
        val view = overlayView ?: return
        try { windowManager?.removeView(view) } catch (_: Exception) { }
        overlayView = null
        overlayParams = null
        overlayVisible = false
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        mainHandler.removeCallbacks(notificationTicker)
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_PREPARE = "com.multitok.app.PREPARE"
        const val ACTION_START = "com.multitok.app.START"
        const val ACTION_PAUSE = "com.multitok.app.PAUSE"
        const val ACTION_RESUME = "com.multitok.app.RESUME"
        const val ACTION_STOP = "com.multitok.app.STOP"
        const val ACTION_REFRESH = "com.multitok.app.REFRESH"
        const val ACTION_TARGET_STATE = "com.multitok.app.TARGET_STATE"
        const val EXTRA_TARGET_PACKAGE = "target_package"
        const val EXTRA_TARGET_FOREGROUND = "target_foreground"
        private const val CHANNEL_ID = "multitok_session"
        private const val NOTIFICATION_ID = 4102
        private val PendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0

        fun command(context: Context, action: String, targetPackage: String? = null, targetForeground: Boolean? = null) {
            val intent = Intent(context, SessionForegroundService::class.java).setAction(action)
            if (targetPackage != null) intent.putExtra(EXTRA_TARGET_PACKAGE, targetPackage)
            if (targetForeground != null) intent.putExtra(EXTRA_TARGET_FOREGROUND, targetForeground)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                (action == ACTION_PREPARE || action == ACTION_START)
            ) context.startForegroundService(intent) else context.startService(intent)
        }
    }
}
