package com.multitok.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

/**
 * Executes gestures only while the explicitly selected application owns the foreground window.
 * Leaving the target application suspends gesture dispatch and the session clock.
 */
class MultiTokAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var scheduled = false
    private var gestureInFlight = false
    private var lastForegroundState: Boolean? = null
    private var lastKnownForegroundPackage: String? = null

    private val tick = object : Runnable {
        override fun run() {
            if (!SessionStore.prepared(this@MultiTokAccessibilityService)) {
                scheduled = false
                return
            }
            refreshForegroundState()
            if (!SessionStore.active(this@MultiTokAccessibilityService)) {
                handler.postDelayed(this, 400L)
                return
            }
            val eligible = SessionStore.targetForeground(this@MultiTokAccessibilityService)
            if (!eligible || SessionStore.paused(this@MultiTokAccessibilityService)) {
                handler.postDelayed(this, 400L)
                return
            }
            if (!gestureInFlight) performAlternatingSwipe()
            val delay = SessionStore.speed(this@MultiTokAccessibilityService).coerceIn(80L, 60_000L)
            handler.postDelayed(this, delay)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        syncSchedule()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (!SessionStore.prepared(this)) return
        val selected = SessionStore.selectedPackage(this) ?: return
        lastKnownForegroundPackage = event.packageName?.toString()
        updateForegroundState(lastKnownForegroundPackage == selected)
        syncSchedule()
    }

    override fun onInterrupt() {
        handler.removeCallbacks(tick)
        scheduled = false
        gestureInFlight = false
        SessionStore.setTargetForeground(this, false)
        lastForegroundState = false
        lastKnownForegroundPackage = null
        if (SessionStore.prepared(this)) {
            SessionForegroundService.command(this, SessionForegroundService.ACTION_TARGET_STATE, targetForeground = false)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        SessionStore.setTargetForeground(this, false)
        super.onDestroy()
    }


    private fun refreshForegroundState() {
        if (!SessionStore.prepared(this)) return
        val selected = SessionStore.selectedPackage(this) ?: return
        // Never reuse a stale package name: a null active root is not proof that
        // the selected application is still foreground.
        val activeWindowPackage = rootInActiveWindow?.packageName?.toString()
        lastKnownForegroundPackage = activeWindowPackage
        updateForegroundState(activeWindowPackage == selected)
    }

    private fun updateForegroundState(isTargetForeground: Boolean) {
        if (lastForegroundState == isTargetForeground) return
        lastForegroundState = isTargetForeground
        SessionStore.setTargetForeground(this, isTargetForeground)
        SessionForegroundService.command(
            this,
            SessionForegroundService.ACTION_TARGET_STATE,
            targetForeground = isTargetForeground
        )
    }

    private fun syncSchedule() {
        val shouldRun = SessionStore.prepared(this)
        if (shouldRun && !scheduled) {
            scheduled = true
            handler.postDelayed(tick, 350L)
        } else if (!shouldRun && scheduled) {
            handler.removeCallbacks(tick)
            scheduled = false
        }
    }

    private fun performAlternatingSwipe() {
        // Re-check immediately before dispatch; never send gestures to the launcher or another app.
        val target = SessionStore.selectedPackage(this) ?: return
        if (!SessionStore.active(this) || SessionStore.paused(this) ||
            !SessionStore.targetForeground(this) || rootInActiveWindow?.packageName?.toString() != target
        ) return

        val metrics = resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val top = metrics.heightPixels * 0.72f
        val bottom = metrics.heightPixels * 0.30f
        val up = SessionStore.nextUp(this)
        val path = Path().apply {
            if (up) { moveTo(x, top); lineTo(x, bottom) }
            else { moveTo(x, bottom); lineTo(x, top) }
        }
        // Short strokes make the fast presets materially faster. Android and the
        // target app may still coalesce or reject very rapid gestures.
        val duration = (SessionStore.speed(this) / 2L).coerceIn(45L, 90L)
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
            .build()
        gestureInFlight = true
        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                gestureInFlight = false
                val stillTarget = rootInActiveWindow?.packageName?.toString() == target &&
                    SessionStore.targetForeground(this@MultiTokAccessibilityService)
                if (stillTarget && SessionStore.active(this@MultiTokAccessibilityService) &&
                    !SessionStore.paused(this@MultiTokAccessibilityService)
                ) {
                    SessionStore.recordTransition(this@MultiTokAccessibilityService)
                    SessionStore.flipDirection(this@MultiTokAccessibilityService)
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                gestureInFlight = false
            }
        }, null)
        if (!dispatched) gestureInFlight = false
    }
}
