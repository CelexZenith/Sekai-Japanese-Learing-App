package com.nihongosky.studio.data

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import java.io.File
import java.security.MessageDigest
import java.util.Locale

class SpeechManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var player: MediaPlayer? = null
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

    private fun cleanForSpeech(text: String): String = text
        .replace(Regex("[「」『』()（）·・〜～…]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun clipHash(text: String): String {
        val compact = text.replace(Regex("[「」『』()（）\\s　。、？！?!・…〜～]"), "")
        val digest = MessageDigest.getInstance("SHA-256").digest(compact.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(16)
        for (i in 0 until 8) sb.append(String.format("%02x", digest[i]))
        return sb.toString()
    }

    private fun tryPlayLocalClip(rawText: String, rate: Float): Boolean {
        val h = clipHash(rawText)
        val localFile = File(appContext.filesDir, "audio/jp/$h.mp3")
        return runCatching {
            stopClip()
            val mp = MediaPlayer()
            when {
                localFile.exists() && localFile.length() > 0L -> mp.setDataSource(localFile.absolutePath)
                else -> {
                    val afd = appContext.assets.openFd("audio/jp/$h.mp3")
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                }
            }
            mp.prepare()
            runCatching { mp.playbackParams = mp.playbackParams.setSpeed(rate.coerceIn(0.5f, 1.5f)) }
            mp.setOnCompletionListener { runCatching { it.release() }; if (player === it) player = null }
            mp.start()
            player = mp
            true
        }.getOrDefault(false)
    }

    private fun stopClip() {
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }

    fun speak(text: String, rate: Float = 0.9f) {
        if (text.isBlank()) return
        val clean = cleanForSpeech(text)
        if (clean.isEmpty()) return
        val safeRate = rate.coerceIn(0.5f, 1.5f)
        // Prefer optional studio MP3 clip if downloaded/bundled locally, otherwise use device ja-JP TTS
        if (tryPlayLocalClip(clean, safeRate)) return
        if (!ready) return
        stopClip()
        tts?.setSpeechRate(safeRate)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jp_${System.currentTimeMillis()}")
    }

    fun openTtsSettings(context: Context) {
        val intent = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun shutdown() {
        stopClip()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
