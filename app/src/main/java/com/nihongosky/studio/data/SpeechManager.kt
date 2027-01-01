package com.nihongosky.studio.data

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.security.MessageDigest
import java.util.Locale

class SpeechManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsEn: TextToSpeech? = null
    private var ttsEnReady = false
    private var pendingEnSpeech: Pair<String, Float>? = null
    private var player: MediaPlayer? = null
    private val narratorClipCache = HashMap<String, String?>() // audioId -> asset/file path or null

    var ready: Boolean = false
        private set
    var hasJapaneseVoice: Boolean = false
        private set
    var isNarrating by mutableStateOf(false)
        private set
    var activeAudioId by mutableStateOf("")
        private set

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale.JAPANESE)
            ready = true
            hasJapaneseVoice = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun ensureEnglishTts() {
        if (ttsEn != null) return
        ttsEn = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsEn?.language = Locale.US
                ttsEn?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (utteranceId?.startsWith("narr_") == true) {
                                isNarrating = false
                                activeAudioId = ""
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            isNarrating = false
                            activeAudioId = ""
                        }
                    }
                })
                ttsEnReady = true
                pendingEnSpeech?.let { (txt, rate) ->
                    pendingEnSpeech = null
                    speakEnglishInternal(txt, rate)
                }
            }
        }
    }

    private fun speakEnglishInternal(text: String, rate: Float) {
        ttsEn?.setSpeechRate(rate.coerceIn(0.7f, 1.3f))
        ttsEn?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "narr_${System.currentTimeMillis()}")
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

    fun hasNarratorClip(audioId: String): Boolean {
        if (audioId.isBlank()) return false
        return resolveNarratorClip(audioId) != null
    }

    private fun resolveNarratorClip(audioId: String): String? {
        if (audioId.isBlank()) return null
        if (narratorClipCache.containsKey(audioId)) return narratorClipCache[audioId]
        val candidates = listOf(
            "file:${File(appContext.filesDir, "audio/narrator/$audioId.mp3").absolutePath}",
            "file:${File(appContext.filesDir, "audio/narrator/$audioId.wav").absolutePath}",
            "asset:audio/narrator/$audioId.mp3",
            "asset:audio/narrator/$audioId.wav",
        )
        val found = candidates.firstOrNull { cand ->
            if (cand.startsWith("file:")) {
                val f = File(cand.removePrefix("file:"))
                f.exists() && f.length() > 256L
            } else {
                val p = cand.removePrefix("asset:")
                runCatching { appContext.assets.openFd(p).use { true } }.getOrDefault(false)
            }
        }
        narratorClipCache[audioId] = found
        return found
    }

    private fun stopClip() {
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }

    fun stopNarration() {
        stopClip()
        runCatching { ttsEn?.stop() }
        pendingEnSpeech = null
        mainHandler.post {
            isNarrating = false
            activeAudioId = ""
        }
    }

    fun speak(text: String, rate: Float = 0.9f) {
        if (text.isBlank()) return
        val clean = cleanForSpeech(text)
        if (clean.isEmpty()) return
        val safeRate = rate.coerceIn(0.5f, 1.5f)
        // Prefer optional studio MP3 clip if downloaded/bundled locally, otherwise use device ja-JP TTS
        if (tryPlayLocalClip(clean, safeRate)) {
            mainHandler.post { isNarrating = false; activeAudioId = "" }
            return
        }
        if (!ready) return
        stopClip()
        runCatching { ttsEn?.stop() }
        mainHandler.post { isNarrating = false; activeAudioId = "" }
        tts?.setSpeechRate(safeRate)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jp_${System.currentTimeMillis()}")
    }

    /**
     * Plays studio-generated narrator voiceover (`audio/narrator/<audioId>.{mp3,wav}`) if bundled/cached,
     * otherwise seamlessly speaks the mnemonic story using a dedicated on-device English TTS voice.
     */
    fun narrate(audioId: String, fallbackEnglish: String, fallbackJapanese: String = "", rate: Float = 0.95f) {
        stopNarration()
        val key = audioId.ifBlank { fallbackEnglish.take(24) }
        val clip = resolveNarratorClip(audioId)
        if (clip != null) {
            val started = runCatching {
                val mp = MediaPlayer()
                if (clip.startsWith("file:")) {
                    mp.setDataSource(clip.removePrefix("file:"))
                } else {
                    val afd = appContext.assets.openFd(clip.removePrefix("asset:"))
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                }
                mp.prepare()
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(rate.coerceIn(0.7f, 1.4f)) }
                mp.setOnCompletionListener {
                    runCatching { it.release() }
                    if (player === it) player = null
                    mainHandler.post { isNarrating = false; activeAudioId = "" }
                }
                mp.start()
                player = mp
                mainHandler.post { isNarrating = true; activeAudioId = key }
                true
            }.getOrDefault(false)
            if (started) return
        }
        // On-device fallback narration (never silent even without bundled clips!)
        val text = fallbackEnglish.trim()
        if (text.isEmpty()) {
            if (fallbackJapanese.isNotEmpty()) speak(fallbackJapanese, rate)
            return
        }
        mainHandler.post { isNarrating = true; activeAudioId = key }
        ensureEnglishTts()
        if (ttsEnReady) {
            speakEnglishInternal(text, rate)
        } else {
            pendingEnSpeech = text to rate
        }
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
        ttsEn?.stop()
        ttsEn?.shutdown()
        ttsEn = null
    }
}
