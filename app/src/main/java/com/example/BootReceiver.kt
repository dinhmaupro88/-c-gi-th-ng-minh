package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d(TAG, "Device booted, received action: $action")

        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            val settings = AppSettings(context)
            if (settings.isEnabled) {
                Log.d(TAG, "Hourly announcer is enabled. Rescheduling alarm...")
                AlarmScheduler.scheduleNextAlarm(context)
            } else {
                Log.d(TAG, "Hourly announcer is disabled. Skipping scheduling.")
            }
        }
    }
}
