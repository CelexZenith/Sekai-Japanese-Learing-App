package com.nihongosky.studio.data

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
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
    private val speechAudioAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Single TextToSpeech instance (two competing TTS instances preempt/disconnect ja-JP on many Android devices!)
    private var tts: TextToSpeech? = null
    private var currentLang: Locale? = null
    private var pendingUtterance: Triple<String, Float, Locale>? = null // (text, rate, lang)
    private var pendingIsNarration: Boolean = false
    private var initializing = false
    private var player: MediaPlayer? = null
    private val narratorClipCache = HashMap<String, String?>()

    var ready by mutableStateOf(false)
        private set
    var hasJapaneseVoice by mutableStateOf(false)
        private set
    var isNarrating by mutableStateOf(false)
        private set
    var activeAudioId by mutableStateOf("")
        private set

    init {
        initTts()
    }

    private fun initTts() {
        if (initializing) return
        initializing = true
        ready = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = runCatching { TextToSpeech(appContext, this) }.getOrNull()
        if (tts == null) initializing = false
    }

    override fun onInit(status: Int) {
        initializing = false
        if (status != TextToSpeech.SUCCESS) {
            mainHandler.post {
                ready = false
                hasJapaneseVoice = false
            }
            return
        }
        val engine = tts ?: return
        runCatching { engine.setAudioAttributes(speechAudioAttrs) }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId?.startsWith("narr_") == true) {
                    mainHandler.post {
                        isNarrating = false
                        activeAudioId = ""
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId?.startsWith("narr_") == true) {
                    mainHandler.post {
                        isNarrating = false
                        activeAudioId = ""
                    }
                }
            }
        })
        val jaRes = runCatching { engine.setLanguage(Locale.JAPANESE) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        val hasJa = jaRes != TextToSpeech.LANG_MISSING_DATA && jaRes != TextToSpeech.LANG_NOT_SUPPORTED
        currentLang = Locale.JAPANESE
        mainHandler.post {
            ready = true
            hasJapaneseVoice = hasJa
        }
        pendingUtterance?.let { (txt, rate, lang) ->
            val wasNarr = pendingIsNarration
            pendingUtterance = null
            pendingIsNarration = false
            speakWithEngine(txt, rate, lang, isNarration = wasNarr, allowReinit = false)
        }
    }

    fun refresh() {
        if (tts == null || !ready) {
            initTts()
            return
        }
        val res = runCatching { tts?.isLanguageAvailable(Locale.JAPANESE) ?: TextToSpeech.LANG_NOT_SUPPORTED }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (res == TextToSpeech.ERROR) {
            initTts()
            return
        }
        val hasJa = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        mainHandler.post { hasJapaneseVoice = hasJa }
    }

    private fun ensureLang(engine: TextToSpeech, target: Locale) {
        if (currentLang?.language == target.language) return
        val res = runCatching { engine.setLanguage(target) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
            currentLang = target
        } else if (target == Locale.JAPANESE) {
            currentLang = target
        }
    }

    private fun speakWithEngine(
        text: String,
        rate: Float,
        lang: Locale,
        isNarration: Boolean,
        allowReinit: Boolean = true,
    ) {
        val engine = tts
        if (engine == null || !ready) {
            pendingUtterance = Triple(text, rate, lang)
            pendingIsNarration = isNarration
            initTts()
            return
        }
        runCatching { engine.setAudioAttributes(speechAudioAttrs) }
        ensureLang(engine, lang)
        runCatching { engine.setSpeechRate(rate.coerceIn(0.5f, 1.5f)) }
        val uid = "${if (isNarration) "narr" else "jp"}_${System.currentTimeMillis()}"
        val code = runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, uid)
        }.getOrDefault(TextToSpeech.ERROR)
        if (code != TextToSpeech.SUCCESS && allowReinit) {
            pendingUtterance = Triple(text, rate, lang)
            pendingIsNarration = isNarration
            initTts()
        } else if (code != TextToSpeech.SUCCESS && isNarration) {
            mainHandler.post { isNarrating = false; activeAudioId = "" }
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
            mp.setAudioAttributes(speechAudioAttrs)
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
        if (isNarrating) {
            runCatching { tts?.stop() }
        }
        pendingUtterance = null
        pendingIsNarration = false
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
        stopClip()
        mainHandler.post { isNarrating = false; activeAudioId = "" }
        speakWithEngine(clean, safeRate, Locale.JAPANESE, isNarration = false)
    }

    /**
     * Plays studio-generated narrator voiceover (`audio/narrator/<audioId>.{mp3,wav}`) if bundled/cached,
     * otherwise reuses the single TextToSpeech instance switched to `Locale.US` (never spawning a competing TTS engine).
     */
    fun narrate(audioId: String, fallbackEnglish: String, fallbackJapanese: String = "", rate: Float = 0.95f) {
        stopNarration()
        val key = audioId.ifBlank { fallbackEnglish.take(24) }
        val clip = resolveNarratorClip(audioId)
        if (clip != null) {
            val started = runCatching {
                val mp = MediaPlayer()
                mp.setAudioAttributes(speechAudioAttrs)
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
        val text = fallbackEnglish.trim()
        if (text.isEmpty()) {
            if (fallbackJapanese.isNotEmpty()) speak(fallbackJapanese, rate)
            return
        }
        mainHandler.post { isNarrating = true; activeAudioId = key }
        speakWithEngine(text, rate.coerceIn(0.7f, 1.3f), Locale.US, isNarration = true)
    }

    fun openTtsSettings(context: Context) {
        val intent = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun shutdown() {
        stopClip()
        pendingUtterance = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
