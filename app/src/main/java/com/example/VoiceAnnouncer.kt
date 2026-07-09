package com.example

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class VoiceAnnouncer(
    private val context: Context,
    private val onComplete: () -> Unit
) {
    private var tts: TextToSpeech? = null
    private var isInitialized = false

    fun speak(text: String, volume: Float = 1.0f) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val ttsEngine = tts
                if (ttsEngine != null) {
                    val locale = Locale.forLanguageTag("vi-VN")
                    val result = ttsEngine.setLanguage(locale)
                    
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        Log.e("VoiceAnnouncer", "Vietnamese language is not supported or missing data, falling back to default locale")
                        ttsEngine.setLanguage(Locale.getDefault())
                    }

                    ttsEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            Log.d("VoiceAnnouncer", "TTS Started speaking: $text")
                        }
                        
                        override fun onDone(utteranceId: String?) {
                            Log.d("VoiceAnnouncer", "TTS Done speaking")
                            cleanup()
                            onComplete()
                        }
                        
                        override fun onError(utteranceId: String?) {
                            Log.e("VoiceAnnouncer", "TTS Error while speaking")
                            cleanup()
                            onComplete()
                        }
                    })

                    val params = android.os.Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
                    }

                    ttsEngine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "hourly_announcement")
                    isInitialized = true
                } else {
                    onComplete()
                }
            } else {
                Log.e("VoiceAnnouncer", "TTS Initialization failed")
                onComplete()
            }
        }
    }

    private fun cleanup() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.e("VoiceAnnouncer", "Error during TTS cleanup", e)
        }
        tts = null
    }
}
