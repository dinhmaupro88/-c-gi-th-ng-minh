package com.example

import android.content.Context
import android.content.SharedPreferences

class AppSettings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("doc_gio_settings", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_QUIET_HOURS_ENABLED = "quiet_hours_enabled"
        private const val KEY_QUIET_HOURS_START = "quiet_hours_start"
        private const val KEY_QUIET_HOURS_END = "quiet_hours_end"
        private const val KEY_WAKEUP_REMINDER_ENABLED = "wakeup_reminder_enabled"
        private const val KEY_BEDTIME_REMINDER_ENABLED = "bedtime_reminder_enabled"
        private const val KEY_CUSTOM_MP3_URI = "custom_mp3_uri"
        private const val KEY_CUSTOM_MP3_NAME = "custom_mp3_name"
        private const val KEY_VOLUME_TTS = "volume_tts"
        private const val KEY_VOLUME_CHIME = "volume_chime"
    }

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var isQuietHoursEnabled: Boolean
        get() = prefs.getBoolean(KEY_QUIET_HOURS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_QUIET_HOURS_ENABLED, value).apply()

    var quietHoursStart: Int
        get() = prefs.getInt(KEY_QUIET_HOURS_START, 22) // default 10 PM
        set(value) = prefs.edit().putInt(KEY_QUIET_HOURS_START, value).apply()

    var quietHoursEnd: Int
        get() = prefs.getInt(KEY_QUIET_HOURS_END, 7) // default 7 AM
        set(value) = prefs.edit().putInt(KEY_QUIET_HOURS_END, value).apply()

    var isWakeupReminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKEUP_REMINDER_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_WAKEUP_REMINDER_ENABLED, value).apply()

    var isBedtimeReminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_BEDTIME_REMINDER_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_BEDTIME_REMINDER_ENABLED, value).apply()

    var customMp3Uri: String
        get() = prefs.getString(KEY_CUSTOM_MP3_URI, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_MP3_URI, value).apply()

    var customMp3Name: String
        get() = prefs.getString(KEY_CUSTOM_MP3_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_MP3_NAME, value).apply()

    var volumeTts: Float
        get() = prefs.getFloat(KEY_VOLUME_TTS, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_VOLUME_TTS, value).apply()

    var volumeChime: Float
        get() = prefs.getFloat(KEY_VOLUME_CHIME, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_VOLUME_CHIME, value).apply()
}
