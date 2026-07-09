package com.example

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import java.util.Calendar

class HourlyAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "HourlyAlarmReceiver"
        private const val CHANNEL_ID = "hourly_announcer_channel"
        private const val NOTIFICATION_ID = 1010

        fun isHourInQuietTime(hour: Int, start: Int, end: Int): Boolean {
            return if (start < end) {
                hour in start until end
            } else {
                hour >= start || hour < end
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Hourly Alarm Triggered!")

        // 1. Immediately schedule the NEXT hourly alarm so the chain is never broken
        AlarmScheduler.scheduleNextAlarm(context)

        // 2. Obtain BroadcastReceiver async result block (gives us up to 30 seconds to finish)
        val pendingResult = goAsync()

        // 3. Check configuration and construct announcement text
        val settings = AppSettings(context)
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)

        val isQuiet = settings.isQuietHoursEnabled && isHourInQuietTime(hour, settings.quietHoursStart, settings.quietHoursEnd)

        val textToSpeak = when {
            // Bedtime Reminder
            hour == settings.quietHoursStart && settings.isBedtimeReminderEnabled -> {
                "Bây giờ là $hour giờ đêm đã khuya rồi đi ngủ thôi anh Mậu ơi."
            }
            // Wakeup Reminder
            hour == settings.quietHoursEnd && settings.isWakeupReminderEnabled -> {
                "Bây giờ là $hour giờ. Đã đến giờ thức dậy rồi anh Mậu ơi."
            }
            // Quiet Hours (when not exactly wakeup/bedtime hour triggers)
            isQuiet -> {
                null // Muted
            }
            // Normal Hourly Announcement
            settings.isEnabled -> {
                "Bây giờ là $hour giờ."
            }
            else -> {
                null // App is disabled
            }
        }

        if (textToSpeak == null) {
            Log.d(TAG, "Muted or disabled at hour $hour. Quiet hours active: $isQuiet")
            pendingResult.finish()
            return
        }

        // 4. Show a temporary status notification so the user knows what's playing
        showPlayingNotification(context, textToSpeak)

        // 5. Trigger playback chain
        announceTime(
            context = context,
            text = textToSpeak,
            volumeTts = settings.volumeTts,
            customMp3Uri = settings.customMp3Uri,
            volumeChime = settings.volumeChime,
            onFinished = {
                // Cancel notification and release receiver lock
                cancelNotification(context)
                pendingResult.finish()
            }
        )
    }

    private fun announceTime(
        context: Context,
        text: String,
        volumeTts: Float,
        customMp3Uri: String,
        volumeChime: Float,
        onFinished: () -> Unit
    ) {
        fun speakNow() {
            val announcer = VoiceAnnouncer(context) {
                onFinished()
            }
            announcer.speak(text, volumeTts)
        }

        if (customMp3Uri.isNotEmpty()) {
            try {
                val uri = Uri.parse(customMp3Uri)
                val mediaPlayer = MediaPlayer().apply {
                    setDataSource(context, uri)
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setVolume(volumeChime, volumeChime)
                }
                mediaPlayer.setOnCompletionListener {
                    mediaPlayer.release()
                    speakNow()
                }
                mediaPlayer.setOnErrorListener { mp, what, extra ->
                    Log.e(TAG, "MediaPlayer error: $what, $extra")
                    mp.release()
                    speakNow() // Fallback to TTS
                    true
                }
                mediaPlayer.prepare()
                mediaPlayer.start()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to play custom MP3 chime, falling back to direct voice speech", e)
                speakNow()
            }
        } else {
            speakNow()
        }
    }

    private fun showPlayingNotification(context: Context, text: String) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Đọc Giờ Hàng Giờ",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Hiển thị thông báo khi đang phát âm thanh đọc giờ"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Đọc Giờ Tự Động")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        try {
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission missing for notification display", e)
        }
    }

    private fun cancelNotification(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID)
    }
}
