package com.nihongosky.studio.data

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class SpeechManager(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    var ready: Boolean = false
        private set
    var hasJapaneseVoice: Boolean = false
        private set

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale.JAPANESE)
            ready = true
            hasJapaneseVoice = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    fun speak(text: String, rate: Float = 0.9f) {
        if (!ready || text.isBlank()) return
        val clean = text.replace(Regex("[()（）·・]"), " ").trim()
        tts?.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jp_${System.currentTimeMillis()}")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
