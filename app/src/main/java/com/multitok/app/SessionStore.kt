package com.multitok.app

import android.content.Context

object SessionStore {
    private const val FILE = "multitok_session"
    private const val ACTIVE = "active"
    private const val PAUSED = "paused"
    private const val PACKAGE = "selected_package"
    private const val APP_NAME = "selected_name"
    private const val SPEED = "speed_ms"
    private const val COUNT = "transitions"
    private const val ELAPSED = "elapsed_ms"
    private const val STARTED_AT = "started_at"
    private const val NEXT_UP = "next_up"
    private const val TARGET_FOREGROUND = "target_foreground"
    private const val PREPARED = "overlay_prepared"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun active(c: Context) = prefs(c).getBoolean(ACTIVE, false)
    fun paused(c: Context) = prefs(c).getBoolean(PAUSED, false)
    fun selectedPackage(c: Context) = prefs(c).getString(PACKAGE, null)
    fun selectedName(c: Context) = prefs(c).getString(APP_NAME, null)
    fun speed(c: Context): Long {
        val stored = prefs(c).getLong(SPEED, 200L)
        // Migrate the four presets used by v1.0.0/v1.0.1 to the faster v1.0.2 presets.
        return when (stored) {
            5_000L -> 800L
            3_000L -> 400L
            1_500L -> 200L
            1_000L -> 100L
            else -> stored.coerceIn(80L, 60_000L)
        }
    }
    fun count(c: Context) = prefs(c).getLong(COUNT, 0L)
    fun elapsed(c: Context): Long {
        val p = prefs(c)
        val base = p.getLong(ELAPSED, 0L)
        return if (p.getBoolean(ACTIVE, false) && !p.getBoolean(PAUSED, false) && p.getBoolean(TARGET_FOREGROUND, false)) {
            base + (System.currentTimeMillis() - p.getLong(STARTED_AT, System.currentTimeMillis())).coerceAtLeast(0L)
        } else base
    }
    fun nextUp(c: Context) = prefs(c).getBoolean(NEXT_UP, true)
    fun targetForeground(c: Context) = prefs(c).getBoolean(TARGET_FOREGROUND, false)
    fun prepared(c: Context) = prefs(c).getBoolean(PREPARED, false)
    fun setPrepared(c: Context, value: Boolean) = prefs(c).edit().putBoolean(PREPARED, value).apply()
    fun setSelection(c: Context, pkg: String, name: String) = prefs(c).edit().putString(PACKAGE, pkg).putString(APP_NAME, name).apply()
    fun setSpeed(c: Context, millis: Long) = prefs(c).edit().putLong(SPEED, millis.coerceIn(80L, 60_000L)).apply()
    fun start(c: Context) {
        val foreground = targetForeground(c)
        prefs(c).edit().putBoolean(ACTIVE, true).putBoolean(PAUSED, false)
            .putBoolean(TARGET_FOREGROUND, foreground)
            .putLong(STARTED_AT, if (foreground) System.currentTimeMillis() else 0L)
            .putLong(ELAPSED, 0L).putLong(COUNT, 0L).putBoolean(NEXT_UP, true).apply()
    }
    fun pause(c: Context) {
        val p = prefs(c)
        if (p.getBoolean(ACTIVE, false) && !p.getBoolean(PAUSED, false)) {
            val elapsed = p.getLong(ELAPSED, 0L) + if (p.getBoolean(TARGET_FOREGROUND, false)) {
                (System.currentTimeMillis() - p.getLong(STARTED_AT, System.currentTimeMillis())).coerceAtLeast(0L)
            } else 0L
            p.edit().putLong(ELAPSED, elapsed).putBoolean(PAUSED, true).apply()
        }
    }
    fun resume(c: Context) {
        val p = prefs(c)
        p.edit().putBoolean(PAUSED, false)
            .putLong(STARTED_AT, if (p.getBoolean(TARGET_FOREGROUND, false)) System.currentTimeMillis() else 0L)
            .apply()
    }
    fun setTargetForeground(c: Context, foreground: Boolean) {
        val p = prefs(c)
        val wasForeground = p.getBoolean(TARGET_FOREGROUND, false)
        val running = p.getBoolean(ACTIVE, false) && !p.getBoolean(PAUSED, false)
        val edit = p.edit()
        if (wasForeground && !foreground && running) {
            val elapsed = p.getLong(ELAPSED, 0L) + (System.currentTimeMillis() - p.getLong(STARTED_AT, System.currentTimeMillis())).coerceAtLeast(0L)
            edit.putLong(ELAPSED, elapsed)
        }
        if (!wasForeground && foreground && running) edit.putLong(STARTED_AT, System.currentTimeMillis())
        edit.putBoolean(TARGET_FOREGROUND, foreground).apply()
    }
    fun stop(c: Context) = prefs(c).edit().putBoolean(ACTIVE, false).putBoolean(PAUSED, false)
        .putBoolean(TARGET_FOREGROUND, false).apply()
    fun recordTransition(c: Context) = prefs(c).edit().putLong(COUNT, count(c) + 1L).apply()
    fun flipDirection(c: Context): Boolean {
        val next = !nextUp(c)
        prefs(c).edit().putBoolean(NEXT_UP, next).apply()
        return next
    }
    fun resetStats(c: Context) = prefs(c).edit().putLong(COUNT, 0L).putLong(ELAPSED, 0L)
        .putLong(STARTED_AT, if (active(c) && !paused(c) && targetForeground(c)) System.currentTimeMillis() else 0L).apply()
}
