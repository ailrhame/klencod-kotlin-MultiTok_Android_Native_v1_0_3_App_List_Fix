package com.multitok.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SessionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        SessionForegroundService.command(context, action)
    }
}
