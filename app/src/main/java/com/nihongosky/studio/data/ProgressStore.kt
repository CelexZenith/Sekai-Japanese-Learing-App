package com.nihongosky.studio.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("nihongo_sky_studio_v3", Context.MODE_PRIVATE)
    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val recallStepsMs = longArrayOf(
        0L,
        6L * 3600_000L,
        86_400_000L,
        3L * 86_400_000L,
        7L * 86_400_000L,
        14L * 86_400_000L,
        30L * 86_400_000L,
    )

    // Settings
    var themeId by mutableStateOf(prefs.getString("theme_id", "sumi") ?: "sumi")
        private set
    var speechRate by mutableFloatStateOf(prefs.getFloat("speech_rate", 0.9f))
        private set
    var furiMode by mutableStateOf(prefs.getString("furi_mode", "smart") ?: "smart") // off | on | smart
        private set
    var showRomaji by mutableStateOf(prefs.getBoolean("show_romaji", true))
        private set
    var coverEnglish by mutableStateOf(prefs.getBoolean("cover_english", false))
        private set
    var textScale by mutableFloatStateOf(prefs.getFloat("text_scale", 1.0f))
        private set
    var trackingMode by mutableStateOf(prefs.getString("tracking_mode", "normal") ?: "normal") // tight | normal | airy
        private set
    var noteImeEnabled by mutableStateOf(prefs.getBoolean("note_ime", true))
        private set
    var autoFlagWeak by mutableStateOf(prefs.getBoolean("auto_weak", true))
        private set
    var showStrokeNumbers by mutableStateOf(prefs.getBoolean("stroke_nums", true))
        private set
    var writeSpeed by mutableFloatStateOf(prefs.getFloat("write_speed", 1.0f))
        private set
    var soundOnTap by mutableStateOf(prefs.getBoolean("sound_on_tap", true))
        private set
    var lastChapterIdx by mutableIntStateOf(prefs.getInt("last_chapter_idx", -1))
        private set
    var lastSectionIdx by mutableIntStateOf(prefs.getInt("last_section_idx", 0))
        private set
    var preferLocalMode by mutableStateOf(prefs.getBoolean("prefer_local_mode", false))
        private set

    // Core KPIs
    var xp by mutableIntStateOf(prefs.getInt("xp", 0))
        private set
    var streak by mutableIntStateOf(prefs.getInt("streak", 0))
        private set
    var bestStreak by mutableIntStateOf(prefs.getInt("best_streak", 0))
        private set
    var lastDay by mutableStateOf(prefs.getString("last_day", "") ?: "")
        private set
    var lessonsDone by mutableIntStateOf(prefs.getInt("lessons_done", 0))
        private set
    var quizOk by mutableIntStateOf(prefs.getInt("quiz_ok", 0))
        private set
    var quizTotal by mutableIntStateOf(prefs.getInt("quiz_total", 0))
        private set
    var typeOk by mutableIntStateOf(prefs.getInt("type_ok", 0))
        private set
    var typeTotal by mutableIntStateOf(prefs.getInt("type_total", 0))
        private set
    var recCount by mutableIntStateOf(prefs.getInt("rec_count", 0))
        private set
    var prodCount by mutableIntStateOf(prefs.getInt("prod_count", 0))
        private set
    var bestMatchSec by mutableIntStateOf(prefs.getInt("best_match_sec", 0))
        private set
    var matchBoards by mutableIntStateOf(prefs.getInt("match_boards", 0))
        private set
    var version by mutableIntStateOf(0)
        private set

    // Cloud sync callbacks (wired by MainActivity)
    var onCloudDirty: ((Collection<String>) -> Unit)? = null
    var onCloudTrack: ((String, Map<String, Any?>) -> Unit)? = null
    private var applyingRemote = false

    private fun markDirty(vararg keys: String) {
        if (applyingRemote || keys.isEmpty()) return
        onCloudDirty?.invoke(keys.toList())
    }

    private fun emitTrack(feature: String, meta: Map<String, Any?> = emptyMap()) {
        if (applyingRemote) return
        onCloudTrack?.invoke(feature, meta)
    }

    // Rich collections
    val charMap = mutableStateMapOf<String, CharMastery>()
    val writeBoxMap = mutableStateMapOf<String, WriteRecallState>()
    val cardMap = mutableStateMapOf<String, Sm2State>()
    val dailyTotal = mutableStateMapOf<String, Int>()
    val dailyRoad = mutableStateMapOf<String, Int>()
    val dailyWrite = mutableStateMapOf<String, Int>()
    val dailyCards = mutableStateMapOf<String, Int>()
    val dailyDrills = mutableStateMapOf<String, Int>()
    val knownWords = mutableStateMapOf<String, Boolean>()
    val checkedVocab = mutableStateMapOf<String, Boolean>()
    val mineDeck = mutableStateMapOf<String, FlashcardItem>()
    val weakWords = mutableStateMapOf<String, Int>()
    val mixups = mutableStateMapOf<String, Int>() // "a|b" -> count
    val snoozedPairs = mutableStateMapOf<String, Long>() // "a|b" -> epochDay until snooze expires
    val charStatsOk = mutableStateMapOf<String, Float>() // lifetime first-attempt ok (faded > 40)
    val charStatsTot = mutableStateMapOf<String, Float>() // lifetime first-attempt tot (faded > 40)
    val particleOk = mutableStateMapOf<String, Int>()
    val particleTotal = mutableStateMapOf<String, Int>()
    val typeModeOk = mutableStateMapOf<String, Int>()
    val typeModeTotal = mutableStateMapOf<String, Int>()
    val weakSeen = mutableStateMapOf<String, Boolean>()
    val missedClozeJps = mutableStateMapOf<String, Boolean>()
    val doneItems = mutableStateMapOf<String, Boolean>() // exercise & paper IDs
    val bookmarkedItems = mutableStateMapOf<String, Boolean>()
    val notesMap = mutableStateMapOf<String, String>()
    val wrongQuizIds = mutableStateMapOf<String, Boolean>()

    init {
        loadAll()
        refreshStreak()
        applyDecay()
    }

    fun todayKey(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return dayFmt.format(cal.time)
    }

    private fun bump() { version++ }

    fun setTheme(id: String) { themeId = id; prefs.edit().putString("theme_id", id).apply() }
    fun cycleRate(): Float {
        val nxt = when { speechRate < 0.75f -> 0.9f; speechRate < 1.0f -> 1.1f; else -> 0.6f }
        speechRate = nxt; prefs.edit().putFloat("speech_rate", nxt).apply(); markDirty("czb.jtools.v1"); return nxt
    }
    fun cycleFuriMode(): String {
        val nxt = when (furiMode) { "off" -> "on"; "on" -> "smart"; else -> "off" }
        furiMode = nxt; prefs.edit().putString("furi_mode", nxt).apply(); markDirty("czb.jtools.v1"); return nxt
    }
    fun toggleRomaji() { showRomaji = !showRomaji; prefs.edit().putBoolean("show_romaji", showRomaji).apply(); markDirty("czb.jtools.v1") }
    fun toggleCoverEnglish() { coverEnglish = !coverEnglish; prefs.edit().putBoolean("cover_english", coverEnglish).apply(); markDirty("czb.jtools.v1") }
    fun setScale(v: Float) { textScale = v.coerceIn(0.8f, 1.6f); prefs.edit().putFloat("text_scale", textScale).apply(); markDirty("czb.jtools.v1") }
    fun cycleTracking(): String {
        val nxt = when (trackingMode) { "tight" -> "normal"; "normal" -> "airy"; else -> "tight" }
        trackingMode = nxt; prefs.edit().putString("tracking_mode", nxt).apply(); markDirty("czb.jtools.v1"); return nxt
    }
    fun toggleNoteIme() { noteImeEnabled = !noteImeEnabled; prefs.edit().putBoolean("note_ime", noteImeEnabled).apply(); markDirty("czb.jtools.v1") }
    fun toggleAutoWeak() { autoFlagWeak = !autoFlagWeak; prefs.edit().putBoolean("auto_weak", autoFlagWeak).apply(); markDirty("czb.jweak.v1") }
    fun toggleStrokeNums() { showStrokeNumbers = !showStrokeNumbers; prefs.edit().putBoolean("stroke_nums", showStrokeNumbers).apply(); markDirty("czb.jwrite.v1") }
    fun cycleWriteSpeed(): Float {
        val nxt = when { writeSpeed < 0.75f -> 1.0f; writeSpeed < 1.5f -> 2.0f; else -> 0.5f }
        writeSpeed = nxt; prefs.edit().putFloat("write_speed", nxt).apply(); markDirty("czb.jwrite.v1"); return nxt
    }
    fun toggleSoundOnTap() {
        soundOnTap = !soundOnTap
        prefs.edit().putBoolean("sound_on_tap", soundOnTap).apply()
    }
    fun saveLastRead(chIdx: Int, secIdx: Int) {
        lastChapterIdx = chIdx
        lastSectionIdx = secIdx
        prefs.edit().putInt("last_chapter_idx", chIdx).putInt("last_section_idx", secIdx).apply()
    }
    fun savePreferLocalMode(enabled: Boolean) {
        preferLocalMode = enabled
        prefs.edit().putBoolean("prefer_local_mode", enabled).apply()
    }

    private fun refreshStreak() {
        val today = todayKey()
        val yest = todayKey(-1)
        if (lastDay.isNotEmpty() && lastDay != today && lastDay != yest) {
            streak = 0; prefs.edit().putInt("streak", 0).apply()
        }
    }

    /** Adaptive Roadmap decay: neglected chars slip a bar after 2× interval (never below 1). */
    fun applyDecay(): Int {
        val now = System.currentTimeMillis()
        var slipped = 0
        charMap.keys.toList().forEach { ch ->
            val rec = charMap[ch] ?: return@forEach
            var lv = rec.level
            if (lv < 2 || rec.dueMs <= 0L) return@forEach
            var due = rec.dueMs
            var guard = 0
            while (lv >= 2 && guard++ < 6) {
                val ivlMs = intervalDaysAt(ch, lv) * 86_400_000L
                val lastPractised = due - ivlMs
                if (now - lastPractised >= 2L * ivlMs) {
                    lv--
                    val newIvlMs = intervalDaysAt(ch, lv) * 86_400_000L
                    due = lastPractised + 2L * ivlMs + newIvlMs
                    slipped++
                } else break
            }
            if (lv != rec.level) {
                charMap[ch] = rec.copy(level = lv.coerceAtLeast(1), dueMs = due)
            }
        }
        if (slipped > 0) persistChars()
        return slipped
    }

    private fun intervalDaysAt(ch: String, lv: Int): Int {
        if (lv <= 0) return 0
        val base = intArrayOf(0, 1, 3, 7, 14, 30)[lv.coerceIn(0, 5)]
        val ease = (charMap[ch]?.ease ?: 1.0f).coerceIn(0.4f, 2.5f)
        return maxOf(1, kotlin.math.round(base * ease).toInt())
    }

    fun charEase(ch: String): Float = (charMap[ch]?.ease ?: 1.0f).coerceIn(0.4f, 2.5f)

    fun charAccuracy(ch: String): Float? {
        val tot = charStatsTot[ch] ?: 0f
        if (tot < 3f) return null
        val ok = charStatsOk[ch] ?: 0f
        return (ok / tot).coerceIn(0f, 1f)
    }

    /** 1× for solid letters, up to 2.5× for shaky ones (matching jroad.js weakBoost). */
    fun weakBoost(ch: String): Float {
        val acc = charAccuracy(ch) ?: return 1f
        return 1f + 1.5f * (1f - acc)
    }

    fun daysUntilDue(ch: String): Int {
        val rec = charMap[ch] ?: return Int.MAX_VALUE
        if (rec.level <= 0 || rec.dueMs <= 0L) return Int.MAX_VALUE
        val diff = rec.dueMs - System.currentTimeMillis()
        return kotlin.math.ceil(diff / 86_400_000.0).toInt()
    }

    private fun updateEase(ch: String, acc: Float): Float {
        var e = charEase(ch)
        e = when {
            acc >= 0.9f -> minOf(2.5f, e * 1.15f + 0.05f)
            acc >= 0.7f -> e
            acc >= 0.5f -> e * 0.9f
            else -> e * 0.75f
        }
        return (kotlin.math.round(e.coerceIn(0.4f, 2.5f) * 1000f) / 1000f)
    }

    private fun addCharStats(ch: String, ok: Int, tot: Int) {
        var newOk = (charStatsOk[ch] ?: 0f) + ok
        var newTot = (charStatsTot[ch] ?: 0f) + tot
        if (newTot > 40f) {
            newOk *= 0.5f
            newTot *= 0.5f
        }
        charStatsOk[ch] = newOk
        charStatsTot[ch] = newTot
    }

    /** Records a confusion slip without mutating character bars (jroad.js recordConfusion). */
    fun recordConfusion(right: String, picked: String) {
        if (right.isEmpty() || picked.isEmpty() || right == picked) return
        val cur = charMap[right] ?: CharMastery()
        val shrunkEase = (kotlin.math.round((cur.ease * 0.93f).coerceIn(0.4f, 2.5f) * 1000f) / 1000f)
        charMap[right] = cur.copy(ease = shrunkEase)
        val pk = listOf(right, picked).sorted().joinToString("|")
        mixups[pk] = (mixups[pk] ?: 0) + 1
        // Cap stored pairs at 40 (drop weakest)
        if (mixups.size > 40) {
            val drop = mixups.entries.minByOrNull { it.value }?.key
            if (drop != null) mixups.remove(drop)
        }
        persistChars()
        persistIntMap("mixups", mixups)
    }

    /**
     * Commits a completed Roadmap lesson (deferred until lesson end — quitting awards nothing!).
     * Matches jroad.js renderSummary rules 1:1.
     */
    fun commitRoadLesson(
        tab: String,
        focus: List<String>,
        perCharStats: Map<String, Pair<Int, Int>>, // ch -> (ok, tot) on first attempt
        review: Boolean,
        drill: Boolean,
        pairKey: String?,
        mixErrs: Int,
        isLookalikeSeed: Boolean,
        xpEarned: Int,
        origCount: Int,
        okCount: Int,
        repo: StudyRepository,
    ): RoadSummary {
        val now = System.currentTimeMillis()
        val todayEpoch = now / 86_400_000L
        val results = focus.map { ch ->
            val (ok, tot) = perCharStats[ch] ?: (0 to 0)
            val acc = if (tot > 0) ok.toFloat() / tot.toFloat() else 0f
            val cur = charMap[ch] ?: CharMastery()
            val before = cur.level.coerceIn(0, 5)
            val good = ok >= 1 && acc >= 0.5f
            val nextEase = if (tot > 0) updateEase(ch, acc) else cur.ease
            if (tot > 0) addCharStats(ch, ok, tot)

            var after = before
            var credited = false
            var refreshed = false
            var slipped = false
            var touchDue = false

            when {
                review -> {
                    if (good) {
                        refreshed = true
                        touchDue = true
                    } else if (before >= 2) {
                        after = before - 1
                        slipped = true
                        touchDue = true
                    }
                }
                drill -> {
                    if (good) touchDue = true
                }
                else -> {
                    if (before < 5 && good) {
                        after = before + 1
                        credited = true
                        touchDue = true
                    } else if (good && before > 0) {
                        touchDue = true
                    }
                }
            }

            val nextDue = if (touchDue && after > 0) {
                val baseDays = intArrayOf(0, 1, 3, 7, 14, 30)[after.coerceIn(0, 5)]
                val ivlDays = maxOf(1, kotlin.math.round(baseDays * nextEase).toInt())
                now + ivlDays * 86_400_000L
            } else cur.dueMs

            charMap[ch] = CharMastery(
                level = after,
                dueMs = nextDue,
                ease = nextEase,
                seen = cur.seen + tot,
                misses = cur.misses + (tot - ok).coerceAtLeast(0),
            )
            if (slipped && autoFlagWeak) flagWeak(ch)
            val nextDays = if (after > 0 && nextDue > 0L) maxOf(0, daysUntilDue(ch)) else null
            RoadCharResult(ch, before, after, credited, refreshed, slipped, nextDays, acc)
        }

        // Settle drilled mix-up / preventive look-alike pair
        var mixOutcome: MixupOutcome? = null
        if (drill && !pairKey.isNullOrEmpty()) {
            val curN = mixups[pairKey] ?: 0
            if (curN > 0) {
                var newN = curN
                if (mixErrs == 0) newN = 0 else if (mixErrs <= 2) newN = curN - 1
                if (newN < 2) {
                    mixups.remove(pairKey)
                    mixOutcome = MixupOutcome(cleared = true, clean = mixErrs == 0)
                } else {
                    mixups[pairKey] = newN
                    mixOutcome = MixupOutcome(cleared = false, clean = false, left = newN, improved = newN < curN)
                }
                persistIntMap("mixups", mixups)
            } else if (isLookalikeSeed) {
                if (mixErrs >= 2) {
                    mixups[pairKey] = mixErrs
                    persistIntMap("mixups", mixups)
                    mixOutcome = MixupOutcome(cleared = false, clean = false, left = mixErrs, improved = false)
                } else {
                    snoozedPairs[pairKey] = todayEpoch + if (mixErrs == 0) 21L else 5L
                    persistLongMap("snoozed_pairs", snoozedPairs)
                    mixOutcome = MixupOutcome(cleared = true, clean = mixErrs == 0)
                }
            }
        }

        persistChars()
        persistCharStats()
        lessonsDone++
        persistMeta()
        recordModeActivity("road", xpEarned, 1, isProduction = true)
        emitTrack("jtool_road", mapOf("lessons" to lessonsDone, "tab" to tab, "drill" to drill, "review" to review))

        val accPct = if (origCount > 0) kotlin.math.round(100f * okCount / origCount).toInt() else 100
        val suggested = if (!drill && !review) {
            val fSet = focus.toSet()
            mixupsForTab(tab, repo, minSlips = 2).firstOrNull { it.a in fSet || it.b in fSet }
                ?: seedLookalikePairs(tab, repo).firstOrNull { it.a in fSet || it.b in fSet }
        } else null
        return RoadSummary(tab, results, xpEarned, accPct, review, drill, mixOutcome, suggested)
    }

    fun mixupsForTab(tab: String, repo: StudyRepository, minSlips: Int = 2): List<MixupPairEntry> {
        val pool = if (tab == "kanji") repo.orderedKanji.map { it.ch }.toSet() else repo.flatKana(tab, includeDakuten = true).toSet()
        return mixups.entries
            .filter { it.value >= minSlips }
            .mapNotNull { (k, n) ->
                val parts = k.split("|")
                if (parts.size == 2 && parts[0] in pool && parts[1] in pool) {
                    MixupPairEntry(k, parts[0], parts[1], slips = n, seed = false)
                } else null
            }
            .sortedByDescending { it.slips }
    }

    fun seedLookalikePairs(tab: String, repo: StudyRepository): List<MixupPairEntry> {
        if (tab != "kanji") return emptyList()
        val pool = repo.orderedKanji.map { it.ch }.toSet()
        val todayEpoch = System.currentTimeMillis() / 86_400_000L
        val seen = HashSet<String>()
        val out = mutableListOf<MixupPairEntry>()
        for (grp in repo.kanjiLookalikes) {
            val cs = grp.map { it.toString() }.filter { it in pool }
            for (i in cs.indices) {
                for (j in i + 1 until cs.size) {
                    val a = cs[i]; val b = cs[j]
                    val k = listOf(a, b).sorted().joinToString("|")
                    if (!seen.add(k)) continue
                    if (charLevel(a) < 1 || charLevel(b) < 1) continue
                    if ((mixups[k] ?: 0) >= 2) continue
                    if ((snoozedPairs[k] ?: 0L) > todayEpoch) continue
                    out.add(MixupPairEntry(k, a, b, slips = 0, seed = true))
                }
            }
        }
        return out
    }

    fun recordModeActivity(mode: String, xpGain: Int = 0, items: Int = 1, isProduction: Boolean = false) {
        val today = todayKey()
        if (lastDay != today) {
            val yest = todayKey(-1)
            streak = if (lastDay == yest) streak + 1 else 1
            if (streak > bestStreak) bestStreak = streak
            lastDay = today
        }
        xp += xpGain
        if (isProduction) prodCount += items else recCount += items
        dailyTotal[today] = (dailyTotal[today] ?: 0) + items
        when (mode) {
            "road" -> dailyRoad[today] = (dailyRoad[today] ?: 0) + 1
            "write" -> dailyWrite[today] = (dailyWrite[today] ?: 0) + items
            "cards" -> dailyCards[today] = (dailyCards[today] ?: 0) + items
            else -> dailyDrills[today] = (dailyDrills[today] ?: 0) + items
        }
        persistMeta(); persistDays(); bump()
    }

    fun todayCount(): Int = dailyTotal[todayKey()] ?: 0

    fun recordCharResult(ch: String, correct: Boolean, confusedWith: String? = null) {
        val cur = charMap[ch] ?: CharMastery()
        val nextLv = if (correct) (cur.level + 1).coerceAtMost(5) else (cur.level - 1).coerceAtLeast(0)
        val nextEase = (cur.ease + if (correct) 0.1f else -0.2f).coerceIn(0.4f, 2.5f)
        val baseDays = intArrayOf(0, 1, 3, 7, 14, 30)[nextLv]
        val due = System.currentTimeMillis() + (baseDays * nextEase * 86_400_000L).toLong()
        charMap[ch] = CharMastery(nextLv, due, nextEase, cur.seen + 1, cur.misses + if (correct) 0 else 1)
        if (!correct) {
            if (!confusedWith.isNullOrEmpty() && confusedWith != ch) {
                val pairKey = listOf(ch, confusedWith).sorted().joinToString("|")
                mixups[pairKey] = (mixups[pairKey] ?: 0) + 1
                persistIntMap("mixups", mixups)
            }
            if (autoFlagWeak) flagWeak(ch)
        }
        persistChars()
        recordModeActivity("drills", if (correct) 6 else 2, 1, isProduction = false)
    }

    fun finishRoadLesson() {
        lessonsDone++
        persistMeta()
        recordModeActivity("road", 25, 1, isProduction = true)
        emitTrack("jtool_road", mapOf("lessons" to lessonsDone))
    }

    fun recordWriteSession(ch: String, mistakes: Int, fromMemory: Boolean = true): String {
        val cur = writeBoxMap[ch] ?: WriteRecallState()
        val now = System.currentTimeMillis()
        var nextBox = cur.box
        var nextCleans = cur.cleans
        var nextDue = cur.dueMs
        val msg: String
        if (fromMemory) {
            var counted = false
            if (mistakes <= 1) {
                if (now >= cur.dueMs) {
                    nextBox = (cur.box + 1).coerceAtMost(recallStepsMs.lastIndex)
                    nextDue = now + recallStepsMs[nextBox]
                    nextCleans = maxOf(cur.cleans + 1, nextBox)
                    counted = true
                }
            } else if (mistakes >= 3) {
                nextBox = (cur.box - 2).coerceAtLeast(0)
                nextDue = now
                if (autoFlagWeak) flagWeak(ch)
            } else {
                nextDue = if (cur.dueMs > 0L) minOf(cur.dueMs, now + 6L * 3600_000L) else now + 6L * 3600_000L
            }
            val waitMs = (nextDue - now).coerceAtLeast(0L)
            val waitTxt = when {
                waitMs < 3600_000L -> "soon"
                waitMs < 86_400_000L -> "in ${kotlin.math.ceil(waitMs / 3600_000.0).toInt()} h"
                else -> "in ${kotlin.math.round(waitMs / 86_400_000.0).toInt()} d"
            }
            msg = when {
                mistakes >= 3 -> "Dropped back to recall ${minOf(nextBox, 3)}/3 — coming back soon."
                mistakes == 2 -> "Not counted this time (2 mistakes)."
                nextBox >= 3 -> if (counted) "Mastered ✓ (3 clean recalls over time)!" else "Already mastered ✓"
                counted -> "Clean recall $nextBox/3 · next counts $waitTxt."
                else -> "Clean! Recall $nextBox/3 already counted — next counts $waitTxt."
            }
        } else {
            if (mistakes >= 3 && autoFlagWeak) flagWeak(ch)
            msg = if (mistakes == 0) "Perfect trace! Try Hint or Blank mode next."
            else "Traced ($mistakes miss${if (mistakes == 1) "" else "es"}) · try Blank mode for recall credit."
        }
        writeBoxMap[ch] = WriteRecallState(nextBox, nextDue, nextCleans, mistakes)
        persistWriteBoxes()
        recordModeActivity("write", if (mistakes <= 1) 12 else 5, 1, isProduction = fromMemory)
        emitTrack("jtool_write", mapOf("char" to ch, "mistakes" to mistakes, "fromMemory" to fromMemory))
        return msg
    }

    fun writeMasteredCount(): Int = writeBoxMap.values.count { it.box >= 3 || it.cleans >= 3 }

    fun charLevel(ch: String): Int = charMap[ch]?.level ?: 0
    fun isCharDue(ch: String): Boolean {
        val c = charMap[ch] ?: return false
        return c.level > 0 && c.dueMs > 0L && System.currentTimeMillis() >= c.dueMs
    }

    fun confusedPartnersFor(ch: String): List<String> = mixups.entries
        .filter { it.value >= 1 && (it.key.startsWith("$ch|") || it.key.endsWith("|$ch")) }
        .sortedByDescending { it.value }
        .map { val parts = it.key.split("|"); if (parts[0] == ch) parts[1] else parts[0] }

    fun hotMixupPairs(): List<Pair<String, String>> = mixups.entries
        .filter { it.value >= 2 }
        .sortedByDescending { it.value }
        .map { val p = it.key.split("|"); p[0] to p[1] }

    fun rateFlashcard(card: FlashcardItem, rating: Int): Int {
        val cur = cardMap[card.id] ?: Sm2State()
        val now = System.currentTimeMillis()
        var ease = cur.ease; var reps = cur.reps; var ivl = cur.intervalDays; var lapses = cur.lapses
        when (rating) {
            1 -> { reps = 0; ivl = 0; lapses++; ease = (ease - 0.2f).coerceAtLeast(1.3f) }
            2 -> { reps++; ivl = if (ivl <= 1) 1 else (ivl * 1.2f).toInt().coerceAtLeast(1); ease = (ease - 0.15f).coerceAtLeast(1.3f) }
            3 -> { reps++; ivl = when (reps) { 1 -> 1; 2 -> 4; else -> (ivl * ease).toInt().coerceAtLeast(4) } }
            else -> { reps++; ivl = if (reps == 1) 4 else (ivl * ease * 1.3f).toInt().coerceAtLeast(7); ease = (ease + 0.15f).coerceAtMost(3.2f) }
        }
        val due = if (rating == 1) now + 10 * 60_000L else now + ivl * 86_400_000L
        cardMap[card.id] = Sm2State(reps, ivl, ease, due, lapses)
        // Reader sync + jcards.js weak clearing!
        if (ivl >= 7 && rating >= 3) knownWords[card.front] = true else if (rating == 1) knownWords.remove(card.front)
        if (rating >= 3) {
            weakWords.remove(card.front)
            persistIntMap("weak", weakWords)
        } else if (rating == 1 && autoFlagWeak) {
            flagWeak(card.front)
        }
        persistCards(); persistBoolMap("known", knownWords)
        recordModeActivity("cards", if (rating >= 3) 10 else 4, 1, isProduction = false)
        emitTrack("jtool_cards", mapOf("rating" to rating))
        return ivl
    }

    fun previewInterval(cardId: String, rating: Int): String {
        val cur = cardMap[cardId] ?: Sm2State()
        return when (rating) {
            1 -> "<10m"
            2 -> if (cur.intervalDays <= 1) "+1d" else "+${(cur.intervalDays * 1.2f).toInt()}d"
            3 -> when (cur.reps) { 0 -> "+1d"; 1 -> "+4d"; else -> "+${(cur.intervalDays * cur.ease).toInt().coerceAtLeast(4)}d" }
            else -> if (cur.reps == 0) "+4d" else "+${(cur.intervalDays * cur.ease * 1.3f).toInt().coerceAtLeast(7)}d"
        }
    }

    fun dueQueue(deck: List<FlashcardItem>, limit: Int = 15): List<FlashcardItem> {
        val now = System.currentTimeMillis()
        val due = deck.filter { val s = cardMap[it.id]; s != null && s.dueMs <= now }
            .sortedWith(compareByDescending<FlashcardItem> { weakWords.containsKey(it.front) }.thenBy { cardMap[it.id]?.dueMs ?: 0L })
        val fresh = deck.filter { cardMap[it.id] == null }
            .sortedByDescending { if (weakWords.containsKey(it.front)) 1 else 0 }
        return (due + fresh).take(limit)
    }

    fun nextDueText(deck: List<FlashcardItem>): String {
        val soon = deck.mapNotNull { cardMap[it.id]?.dueMs }.minOrNull() ?: return ""
        val diff = soon - System.currentTimeMillis()
        if (diff <= 0L) return ""
        return when {
            diff < 3600_000L -> "in ${maxOf(1, kotlin.math.round(diff / 60_000.0).toInt())} min"
            diff < 86_400_000L -> "in ${kotlin.math.round(diff / 3600_000.0).toInt()} h"
            else -> "in ${kotlin.math.round(diff / 86_400_000.0).toInt()} d"
        }
    }

    fun flagWeak(word: String) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        weakWords[clean] = (weakWords[clean] ?: 0) + 1
        persistIntMap("weak", weakWords)
        bump()
    }

    fun clearWeak(word: String) {
        weakWords.remove(word)
        persistIntMap("weak", weakWords)
        bump()
    }

    fun recordParticle(p: String, correct: Boolean, fullJp: String = "") {
        particleTotal[p] = (particleTotal[p] ?: 0) + 1
        if (correct) {
            particleOk[p] = (particleOk[p] ?: 0) + 1
            missedClozeJps.remove(fullJp)
        } else {
            if (fullJp.isNotEmpty()) missedClozeJps[fullJp] = true
            if (autoFlagWeak) flagWeak(p)
        }
        persistParticles(); persistBoolMap("missed_cloze", missedClozeJps)
        recordModeActivity("drills", if (correct) 10 else 2, 1, isProduction = false)
        emitTrack("jtool_cloze", mapOf("particle" to p, "ok" to correct))
    }

    fun recordTyping(correct: Boolean, targetWord: String, mode: String = "reading") {
        typeTotal++
        typeModeTotal[mode] = (typeModeTotal[mode] ?: 0) + 1
        if (correct) {
            typeOk++
            typeModeOk[mode] = (typeModeOk[mode] ?: 0) + 1
        } else if (autoFlagWeak) {
            flagWeak(targetWord)
        }
        persistMeta()
        persistModeStats()
        recordModeActivity("drills", if (correct) 12 else 2, 1, isProduction = true)
        emitTrack("jtool_type", mapOf("ok" to correct, "mode" to mode))
    }

    fun typeModeAccuracy(mode: String): Int {
        val tot = typeModeTotal[mode] ?: return -1
        return if (tot == 0) -1 else ((typeModeOk[mode] ?: 0) * 100) / tot
    }

    /** Exact jweak.js sync: extracts content words from missed MCQs and missed particle sentences. */
    fun syncWeakFromMistakes(repo: StudyRepository): Int {
        if (!autoFlagWeak) return 0
        var added = 0
        val mcqMap = repo.mcqs.associateBy { it.id }
        wrongQuizIds.keys.toList().forEach { qid ->
            val key = "q:$qid"
            if (weakSeen[key] == true) return@forEach
            val q = mcqMap[qid] ?: return@forEach
            weakSeen[key] = true
            repo.contentWordsForWeak(q.stem + " " + q.options.joinToString(" "), knownWords.keys, 4).forEach { w ->
                flagWeak(w.surface)
                added++
            }
        }
        missedClozeJps.keys.toList().forEach { sent ->
            val key = "s:$sent"
            if (weakSeen[key] == true) return@forEach
            weakSeen[key] = true
            repo.contentWordsForWeak(sent, knownWords.keys, 4).forEach { w ->
                flagWeak(w.surface)
                added++
            }
        }
        if (added > 0 || weakSeen.isNotEmpty()) persistBoolMap("weak_seen", weakSeen)
        return added
    }

    fun recordQuizAnswer(id: String, correct: Boolean) {
        quizTotal++
        if (correct) {
            quizOk++
            wrongQuizIds.remove(id)
        } else {
            wrongQuizIds[id] = true
        }
        persistMeta(); persistBoolMap("wrong_quiz", wrongQuizIds)
        recordModeActivity("drills", if (correct) 10 else 2, 1, isProduction = false)
        markDirty("codex_progress_v1")
    }

    fun recordFamilyQuizResult(familyId: String, correct: Int, total: Int) {
        if (total <= 0) return
        val xpGain = (correct * 12) + if (correct == total) 15 else 0
        recordModeActivity("road", xpGain, 1, isProduction = false)
        emitTrack("jtool_family_quiz", mapOf("family" to familyId, "ok" to correct, "total" to total))
    }

    fun recordMatchTime(seconds: Int) {
        matchBoards++
        val ed = prefs.edit().putInt("match_boards", matchBoards)
        if (bestMatchSec == 0 || seconds < bestMatchSec) {
            bestMatchSec = seconds
            ed.putInt("best_match_sec", bestMatchSec)
        }
        ed.apply()
        markDirty("czb.jplay.v1")
        recordModeActivity("drills", 20, 1, isProduction = false)
        emitTrack("jtool_play", mapOf("kind" to "match", "sec" to seconds))
    }

    fun particleAccuracy(p: String): Int {
        val tot = particleTotal[p] ?: return -1
        return if (tot == 0) -1 else ((particleOk[p] ?: 0) * 100) / tot
    }

    fun toggleKnown(key: String): Boolean {
        val next = !(knownWords[key] ?: false)
        if (next) knownWords[key] = true else knownWords.remove(key)
        persistBoolMap("known", knownWords); bump(); return next
    }
    fun isKnown(key: String): Boolean = knownWords[key] == true

    fun toggleVocabCheck(word: String) {
        val next = !(checkedVocab[word] ?: false)
        if (next) { checkedVocab[word] = true; knownWords[word] = true } else { checkedVocab.remove(word); knownWords.remove(word) }
        persistBoolMap("checked_vocab", checkedVocab); persistBoolMap("known", knownWords); bump()
    }

    fun addToMine(surface: String, reading: String, gloss: String): Boolean {
        val id = "m:$surface"
        if (mineDeck.containsKey(id)) return false
        mineDeck[id] = FlashcardItem(id = id, front = surface, reading = reading, gloss = gloss, tag = "mine")
        persistMine(); bump(); return true
    }

    fun hasInCards(surface: String, repo: StudyRepository): Boolean {
        if (mineDeck.containsKey("m:$surface")) return true
        return repo.wordCards.any { it.front == surface } ||
            repo.kanjiCards.any { it.front == surface } ||
            repo.verbCards.any { it.front == surface }
    }

    fun toggleDone(id: String) {
        if (doneItems[id] == true) doneItems.remove(id) else { doneItems[id] = true; recordModeActivity("drills", 15, 1, isProduction = true) }
        persistBoolMap("done_items", doneItems); bump()
    }
    fun toggleBookmark(id: String) {
        if (bookmarkedItems[id] == true) bookmarkedItems.remove(id) else bookmarkedItems[id] = true
        persistBoolMap("bookmarked", bookmarkedItems); bump()
    }
    fun saveNote(id: String, text: String) {
        notesMap[id] = text
        val o = JSONObject(); notesMap.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("notes", o.toString()).apply()
    }

    /** 7-day Discipline / Practice Log with real JRoad thresholds: 1 road, 5 write, 10 cards, 8 drills. */
    fun last7Receipts(): List<DayReceipt> {
        val cal = Calendar.getInstance()
        val dowFmt = SimpleDateFormat("E", Locale.US)
        return (6 downTo 0).map { back ->
            cal.time = Date(); cal.add(Calendar.DAY_OF_YEAR, -back)
            val key = dayFmt.format(cal.time)
            val lbl = dowFmt.format(cal.time).take(1)
            val r = dailyRoad[key] ?: 0
            val w = dailyWrite[key] ?: 0
            val c = dailyCards[key] ?: 0
            val d = dailyDrills[key] ?: 0
            val hit = (if (r >= 1) 1 else 0) + (if (w >= 5) 1 else 0) + (if (c >= 10) 1 else 0) + (if (d >= 8) 1 else 0)
            DayReceipt(key, lbl, r, w, c, d, dailyTotal[key] ?: 0, hit)
        }
    }

    fun hankoLast30(): Int {
        var count = 0
        for (back in 0 until 30) {
            val k = todayKey(-back)
            val hit = (if ((dailyRoad[k] ?: 0) >= 1) 1 else 0) + (if ((dailyWrite[k] ?: 0) >= 5) 1 else 0) +
                (if ((dailyCards[k] ?: 0) >= 10) 1 else 0) + (if ((dailyDrills[k] ?: 0) >= 8) 1 else 0)
            if (hit >= 2) count++
        }
        return count
    }

    fun exportBackupJson(): String = JSONObject().apply {
        put("format", "nihongo-sky-studio-v4")
        put("exportedAt", dayFmt.format(Date()))
        put("xp", xp); put("streak", streak); put("bestStreak", bestStreak); put("lastDay", lastDay)
        put("theme", themeId); put("lessonsDone", lessonsDone)
        put("quizOk", quizOk); put("quizTotal", quizTotal)
        put("typeOk", typeOk); put("typeTotal", typeTotal)
        put("recCount", recCount); put("prodCount", prodCount)
        put("bestMatchSec", bestMatchSec); put("matchBoards", matchBoards)
        put("lastChapterIdx", lastChapterIdx); put("lastSectionIdx", lastSectionIdx)
        put("knownWords", JSONArray(knownWords.keys.toList()))
        put("checkedVocab", JSONArray(checkedVocab.keys.toList()))
        put("missedClozeJps", JSONArray(missedClozeJps.keys.toList()))
        put("doneItems", JSONArray(doneItems.keys.toList()))
        put("bookmarkedItems", JSONArray(bookmarkedItems.keys.toList()))
        put("wrongQuizIds", JSONArray(wrongQuizIds.keys.toList()))
        put("weakSeen", JSONArray(weakSeen.keys.toList()))
        put("weakWords", JSONObject().apply { weakWords.forEach { (k, v) -> put(k, v) } })
        put("mixups", JSONObject().apply { mixups.forEach { (k, v) -> put(k, v) } })
        put("snoozedPairs", JSONObject().apply { snoozedPairs.forEach { (k, v) -> put(k, v) } })
        put("notes", JSONObject().apply { notesMap.forEach { (k, v) -> put(k, v) } })
        put("dailyTotal", JSONObject().apply { dailyTotal.forEach { (k, v) -> put(k, v) } })
        put("dailyRoad", JSONObject().apply { dailyRoad.forEach { (k, v) -> put(k, v) } })
        put("dailyWrite", JSONObject().apply { dailyWrite.forEach { (k, v) -> put(k, v) } })
        put("dailyCards", JSONObject().apply { dailyCards.forEach { (k, v) -> put(k, v) } })
        put("dailyDrills", JSONObject().apply { dailyDrills.forEach { (k, v) -> put(k, v) } })
        put("chars", JSONObject().apply {
            charMap.forEach { (k, v) ->
                put(k, JSONObject().put("lv", v.level).put("due", v.dueMs).put("ease", v.ease.toDouble()).put("seen", v.seen).put("miss", v.misses))
            }
        })
        put("charStats", JSONObject().apply {
            charStatsTot.keys.forEach { k ->
                put(k, JSONObject().put("ok", (charStatsOk[k] ?: 0f).toDouble()).put("tot", (charStatsTot[k] ?: 0f).toDouble()))
            }
        })
        put("writeBoxes", JSONObject().apply {
            writeBoxMap.forEach { (k, v) ->
                put(k, JSONObject().put("b", v.box).put("d", v.dueMs).put("c", v.cleans).put("m", v.lastMistakes))
            }
        })
        put("cards", JSONObject().apply {
            cardMap.forEach { (k, v) ->
                put(k, JSONObject().put("r", v.reps).put("i", v.intervalDays).put("e", v.ease.toDouble()).put("d", v.dueMs).put("l", v.lapses))
            }
        })
        put("mine", JSONArray().apply {
            mineDeck.values.forEach { put(JSONObject().put("id", it.id).put("f", it.front).put("r", it.reading).put("g", it.gloss)) }
        })
        put("particles", JSONObject().apply {
            particleTotal.keys.forEach { p -> put(p, JSONObject().put("ok", particleOk[p] ?: 0).put("tot", particleTotal[p] ?: 0)) }
        })
        put("typeBy", JSONObject().apply {
            typeModeTotal.keys.forEach { m -> put(m, JSONObject().put("ok", typeModeOk[m] ?: 0).put("tot", typeModeTotal[m] ?: 0)) }
        })
    }.toString(2)

    fun importBackupJson(raw: String): Boolean = runCatching {
        val o = JSONObject(raw)
        if (!o.has("format") && !o.has("xp") && !o.has("chars") && !o.has("cards")) return false
        if (o.has("xp")) xp = o.optInt("xp", xp)
        if (o.has("streak")) streak = o.optInt("streak", streak)
        if (o.has("bestStreak")) bestStreak = o.optInt("bestStreak", bestStreak)
        if (o.has("lastDay")) lastDay = o.optString("lastDay", lastDay)
        if (o.has("lessonsDone")) lessonsDone = o.optInt("lessonsDone", lessonsDone)
        if (o.has("quizOk")) quizOk = o.optInt("quizOk", quizOk)
        if (o.has("quizTotal")) quizTotal = o.optInt("quizTotal", quizTotal)
        if (o.has("typeOk")) typeOk = o.optInt("typeOk", typeOk)
        if (o.has("typeTotal")) typeTotal = o.optInt("typeTotal", typeTotal)
        if (o.has("recCount")) recCount = o.optInt("recCount", recCount)
        if (o.has("prodCount")) prodCount = o.optInt("prodCount", prodCount)
        if (o.has("bestMatchSec")) {
            bestMatchSec = o.optInt("bestMatchSec", bestMatchSec)
            prefs.edit().putInt("best_match_sec", bestMatchSec).apply()
        }
        if (o.has("matchBoards")) {
            matchBoards = o.optInt("matchBoards", matchBoards)
            prefs.edit().putInt("match_boards", matchBoards).apply()
        }
        if (o.has("lastChapterIdx") && o.has("lastSectionIdx")) {
            saveLastRead(o.optInt("lastChapterIdx", -1), o.optInt("lastSectionIdx", 0))
        }
        if (o.has("theme")) setTheme(o.optString("theme", themeId))

        fun importBoolArr(name: String, target: MutableMap<String, Boolean>, prefKey: String) {
            o.optJSONArray(name)?.let { a ->
                for (i in 0 until a.length()) target[a.getString(i)] = true
                persistBoolMap(prefKey, target)
            }
        }
        fun importIntObj(name: String, target: MutableMap<String, Int>, prefKey: String) {
            o.optJSONObject(name)?.let { j ->
                j.keys().forEach { k -> target[k] = j.optInt(k, target[k] ?: 0) }
                persistIntMap(prefKey, target)
            }
        }

        importBoolArr("knownWords", knownWords, "known")
        importBoolArr("checkedVocab", checkedVocab, "checked_vocab")
        importBoolArr("missedClozeJps", missedClozeJps, "missed_cloze")
        importBoolArr("doneItems", doneItems, "done_items")
        importBoolArr("bookmarkedItems", bookmarkedItems, "bookmarked")
        importBoolArr("wrongQuizIds", wrongQuizIds, "wrong_quiz")
        importBoolArr("weakSeen", weakSeen, "weak_seen")

        importIntObj("weakWords", weakWords, "weak")
        importIntObj("mixups", mixups, "mixups")
        importIntObj("dailyTotal", dailyTotal, "daily_total")
        importIntObj("dailyRoad", dailyRoad, "daily_road")
        importIntObj("dailyWrite", dailyWrite, "daily_write")
        importIntObj("dailyCards", dailyCards, "daily_cards")
        importIntObj("dailyDrills", dailyDrills, "daily_drills")

        o.optJSONObject("snoozedPairs")?.let { j ->
            j.keys().forEach { k -> snoozedPairs[k] = j.optLong(k) }
            persistLongMap("snoozed_pairs", snoozedPairs)
        }
        o.optJSONObject("notes")?.let { j ->
            j.keys().forEach { k -> notesMap[k] = j.optString(k) }
            val nObj = JSONObject(); notesMap.forEach { (k, v) -> nObj.put(k, v) }
            prefs.edit().putString("notes", nObj.toString()).apply()
        }
        o.optJSONObject("chars")?.let { j ->
            j.keys().forEach { k ->
                val v = j.optJSONObject(k) ?: return@forEach
                charMap[k] = CharMastery(v.optInt("lv"), v.optLong("due"), v.optDouble("ease", 1.0).toFloat(), v.optInt("seen"), v.optInt("miss"))
            }
            persistChars()
        }
        o.optJSONObject("charStats")?.let { j ->
            j.keys().forEach { k ->
                val v = j.optJSONObject(k) ?: return@forEach
                charStatsOk[k] = v.optDouble("ok", 0.0).toFloat()
                charStatsTot[k] = v.optDouble("tot", 0.0).toFloat()
            }
            persistCharStats()
        }
        o.optJSONObject("writeBoxes")?.let { j ->
            j.keys().forEach { k ->
                val v = j.optJSONObject(k) ?: return@forEach
                writeBoxMap[k] = WriteRecallState(v.optInt("b"), v.optLong("d"), v.optInt("c"), v.optInt("m"))
            }
            persistWriteBoxes()
        }
        o.optJSONObject("cards")?.let { j ->
            j.keys().forEach { k ->
                val v = j.optJSONObject(k) ?: return@forEach
                cardMap[k] = Sm2State(v.optInt("r"), v.optInt("i"), v.optDouble("e", 2.5).toFloat(), v.optLong("d"), v.optInt("l"))
            }
            persistCards()
        }
        o.optJSONArray("mine")?.let { a ->
            for (i in 0 until a.length()) {
                val it = a.optJSONObject(i) ?: continue
                val id = it.optString("id")
                if (id.isNotEmpty()) mineDeck[id] = FlashcardItem(id, it.optString("f"), it.optString("r"), it.optString("g"), "mine")
            }
            persistMine()
        }
        o.optJSONObject("particles")?.let { j ->
            j.keys().forEach { pt ->
                val v = j.optJSONObject(pt) ?: return@forEach
                particleOk[pt] = v.optInt("ok"); particleTotal[pt] = v.optInt("tot")
            }
            persistParticles()
        }
        o.optJSONObject("typeBy")?.let { j ->
            j.keys().forEach { m ->
                val v = j.optJSONObject(m) ?: return@forEach
                typeModeOk[m] = v.optInt("ok"); typeModeTotal[m] = v.optInt("tot")
            }
            persistModeStats()
        }
        persistMeta(); persistDays(); bump(); true
    }.getOrDefault(false)

    fun resetAll() {
        prefs.edit().clear().apply()
        xp = 0; streak = 0; bestStreak = 0; lastDay = ""; lessonsDone = 0
        quizOk = 0; quizTotal = 0; typeOk = 0; typeTotal = 0; recCount = 0; prodCount = 0; bestMatchSec = 0; matchBoards = 0
        charMap.clear(); writeBoxMap.clear(); cardMap.clear()
        dailyTotal.clear(); dailyRoad.clear(); dailyWrite.clear(); dailyCards.clear(); dailyDrills.clear()
        knownWords.clear(); checkedVocab.clear(); mineDeck.clear(); weakWords.clear()
        mixups.clear(); snoozedPairs.clear(); charStatsOk.clear(); charStatsTot.clear()
        particleOk.clear(); particleTotal.clear(); typeModeOk.clear(); typeModeTotal.clear(); weakSeen.clear(); missedClozeJps.clear()
        doneItems.clear(); bookmarkedItems.clear(); notesMap.clear(); wrongQuizIds.clear()
        bump()
    }

    private fun persistMeta() {
        prefs.edit()
            .putInt("xp", xp).putInt("streak", streak).putInt("best_streak", bestStreak)
            .putString("last_day", lastDay).putInt("lessons_done", lessonsDone)
            .putInt("quiz_ok", quizOk).putInt("quiz_total", quizTotal)
            .putInt("type_ok", typeOk).putInt("type_total", typeTotal)
            .putInt("rec_count", recCount).putInt("prod_count", prodCount)
            .apply()
        markDirty("czb.jroad.v1", "czb.jtype.v1", "codex_progress_v1")
    }
    private fun persistDays() {
        persistIntMap("daily_total", dailyTotal)
        persistIntMap("daily_road", dailyRoad)
        persistIntMap("daily_write", dailyWrite)
        persistIntMap("daily_cards", dailyCards)
        persistIntMap("daily_drills", dailyDrills)
        markDirty("czb.jweak.v1", "czb.jcards.v1", "czb.jroad.v1", "codex_progress_v1")
    }
    private fun persistIntMap(key: String, map: Map<String, Int>) {
        val o = JSONObject(); map.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString(key, o.toString()).apply()
        when (key) {
            "weak" -> markDirty("czb.jcards.v1", "czb.jweak.v1")
            "mixups" -> markDirty("czb.jroad.v1")
        }
    }
    private fun persistLongMap(key: String, map: Map<String, Long>) {
        val o = JSONObject(); map.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString(key, o.toString()).apply()
        if (key == "snoozed_pairs") markDirty("czb.jroad.v1")
    }
    private fun persistCharStats() {
        val o = JSONObject()
        charStatsTot.keys.forEach { k ->
            o.put(k, JSONObject().put("ok", (charStatsOk[k] ?: 0f).toDouble()).put("tot", (charStatsTot[k] ?: 0f).toDouble()))
        }
        prefs.edit().putString("char_stats", o.toString()).apply()
        markDirty("czb.jroad.v1")
    }
    private fun persistBoolMap(key: String, map: Map<String, Boolean>) {
        val arr = JSONArray(); map.keys.forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).apply()
        when (key) {
            "known" -> markDirty("czb.jtools.known.v1")
            "missed_cloze" -> markDirty("czb.jcloze.v1")
            "done_items", "wrong_quiz" -> markDirty("codex_progress_v1")
        }
    }
    private fun persistChars() {
        val o = JSONObject()
        charMap.forEach { (k, v) ->
            o.put(k, JSONObject().put("lv", v.level).put("due", v.dueMs).put("ease", v.ease.toDouble()).put("seen", v.seen).put("miss", v.misses))
        }
        prefs.edit().putString("chars", o.toString()).apply()
        markDirty("czb.jroad.v1")
    }
    private fun persistWriteBoxes() {
        val o = JSONObject()
        writeBoxMap.forEach { (k, v) ->
            o.put(k, JSONObject().put("b", v.box).put("d", v.dueMs).put("c", v.cleans).put("m", v.lastMistakes))
        }
        prefs.edit().putString("write_boxes", o.toString()).apply()
        markDirty("czb.jwrite.v1")
    }
    private fun persistCards() {
        val o = JSONObject()
        cardMap.forEach { (k, v) ->
            o.put(k, JSONObject().put("r", v.reps).put("i", v.intervalDays).put("e", v.ease.toDouble()).put("d", v.dueMs).put("l", v.lapses))
        }
        prefs.edit().putString("cards", o.toString()).apply()
        markDirty("czb.jcards.v1")
    }
    private fun persistMine() {
        val arr = JSONArray()
        mineDeck.values.forEach { arr.put(JSONObject().put("id", it.id).put("f", it.front).put("r", it.reading).put("g", it.gloss)) }
        prefs.edit().putString("mine", arr.toString()).apply()
        markDirty("czb.jcards.v1")
    }
    private fun persistParticles() {
        val o = JSONObject()
        particleTotal.keys.forEach { p -> o.put(p, JSONObject().put("ok", particleOk[p] ?: 0).put("tot", particleTotal[p] ?: 0)) }
        prefs.edit().putString("particles", o.toString()).apply()
        markDirty("czb.jcloze.v1")
    }
    private fun persistModeStats() {
        val o = JSONObject()
        typeModeTotal.keys.forEach { m -> o.put(m, JSONObject().put("ok", typeModeOk[m] ?: 0).put("tot", typeModeTotal[m] ?: 0)) }
        prefs.edit().putString("type_by", o.toString()).apply()
        markDirty("czb.jtype.v1")
    }

    // ------------------------------------------------------------------ CZs4DCache Cloud Merge (1:1 Schema)

    fun hasMeaningfulDataForKey(key: String): Boolean = when (key) {
        "czb.jroad.v1" -> charMap.isNotEmpty() || mixups.isNotEmpty() || lessonsDone > 0 || xp > 0
        "czb.jwrite.v1" -> writeBoxMap.isNotEmpty()
        "czb.jcards.v1" -> cardMap.isNotEmpty() || mineDeck.isNotEmpty() || dailyCards.isNotEmpty() || weakWords.isNotEmpty()
        "czb.jcloze.v1" -> particleTotal.isNotEmpty() || missedClozeJps.isNotEmpty()
        "czb.jplay.v1" -> bestMatchSec > 0
        "czb.jtype.v1" -> typeTotal > 0
        "czb.jweak.v1" -> dailyRoad.isNotEmpty() || dailyWrite.isNotEmpty() || dailyDrills.isNotEmpty()
        "czb.jtools.v1" -> true
        "czb.jtools.known.v1" -> knownWords.isNotEmpty()
        "codex_progress_v1" -> doneItems.isNotEmpty() || wrongQuizIds.isNotEmpty() || dailyDrills.isNotEmpty()
        else -> false
    }

    private fun cloneJson(o: JSONObject): JSONObject = runCatching { JSONObject(o.toString()) }.getOrDefault(JSONObject())

    /**
     * Merges a CZs4DCache Supabase row into local state (preserving any web-only fields & other books!),
     * then returns the merged JSON ready to upsert back to `public.user_data`.
     */
    fun mergeAndBuildCloudPayload(
        key: String,
        baseJson: JSONObject,
        remoteJson: JSONObject?,
        remoteNewer: Boolean,
        isFirstSync: Boolean,
    ): JSONObject {
        val out = cloneJson(baseJson)
        val prevApplying = applyingRemote
        applyingRemote = true
        try {
            when (key) {
                "czb.jroad.v1" -> {
                    val pObj = out.optJSONObject("p") ?: JSONObject()
                    val tObj = out.optJSONObject("t") ?: JSONObject()
                    val eObj = out.optJSONObject("e") ?: JSONObject()
                    val cObj = out.optJSONObject("c") ?: JSONObject()
                    val daysObj = out.optJSONObject("days") ?: JSONObject()
                    val allChars = (pObj.keys().asSequence().toSet() + charMap.keys)
                    allChars.forEach { ch ->
                        val remLv = pObj.optInt(ch, 0)
                        val remDay = tObj.optLong(ch, 0L)
                        val remEase = eObj.optDouble(ch, 1.0).toFloat()
                        val loc = charMap[ch]
                        val bestLv = maxOf(remLv, loc?.level ?: 0).coerceIn(0, 5)
                        val locDay = if (loc != null && loc.dueMs > 0L) loc.dueMs / 86_400_000L else 0L
                        val bestDay = maxOf(remDay, locDay)
                        val bestEase = if (loc != null && (!remoteNewer || remEase == 1.0f)) loc.ease else remEase
                        if (bestLv > 0 || loc != null) {
                            charMap[ch] = CharMastery(bestLv, if (bestDay > 0L) bestDay * 86_400_000L else 0L, bestEase, loc?.seen ?: if (bestLv > 0) 1 else 0, loc?.misses ?: 0)
                            pObj.put(ch, bestLv)
                            if (bestDay > 0L) tObj.put(ch, bestDay)
                            eObj.put(ch, bestEase.toDouble())
                        }
                    }
                    val allPairs = (cObj.keys().asSequence().toSet() + mixups.keys)
                    val todayEpoch = System.currentTimeMillis() / 86_400_000L
                    allPairs.forEach { pair ->
                        val rc = cObj.optJSONObject(pair)
                        val rn = rc?.optInt("n", 0) ?: 0
                        val rd = rc?.optLong("d", todayEpoch) ?: todayEpoch
                        val bestN = maxOf(rn, mixups[pair] ?: 0)
                        if (bestN > 0) {
                            mixups[pair] = bestN
                            cObj.put(pair, JSONObject().put("n", bestN).put("d", rd))
                        }
                    }
                    dailyRoad.forEach { (d, cnt) ->
                        val existing = daysObj.optJSONObject(d) ?: JSONObject().put("chars", JSONArray()).put("mastered", JSONArray())
                        val maxL = maxOf(existing.optInt("lessons", 0), cnt)
                        existing.put("lessons", maxL)
                        daysObj.put(d, existing)
                    }
                    daysObj.keys().forEach { d ->
                        val lCnt = daysObj.optJSONObject(d)?.optInt("lessons", 0) ?: 0
                        if (lCnt > (dailyRoad[d] ?: 0)) dailyRoad[d] = lCnt
                    }
                    val sObj = out.optJSONObject("s") ?: JSONObject()
                    val allStatChars = (sObj.keys().asSequence().toSet() + charStatsTot.keys)
                    allStatChars.forEach { ch ->
                        val rs = sObj.optJSONObject(ch)
                        val rOk = rs?.optDouble("ok", 0.0)?.toFloat() ?: 0f
                        val rTot = rs?.optDouble("tot", 0.0)?.toFloat() ?: 0f
                        val lOk = charStatsOk[ch] ?: 0f
                        val lTot = charStatsTot[ch] ?: 0f
                        if (rTot > lTot) {
                            charStatsOk[ch] = rOk; charStatsTot[ch] = rTot
                        } else if (lTot > 0f) {
                            sObj.put(ch, JSONObject().put("ok", lOk.toDouble()).put("tot", lTot.toDouble()))
                        }
                    }
                    val sdObj = out.optJSONObject("sd") ?: JSONObject()
                    val allSd = (sdObj.keys().asSequence().toSet() + snoozedPairs.keys)
                    allSd.forEach { k ->
                        val rUntil = sdObj.optJSONObject(k)?.optLong("until", 0L) ?: 0L
                        val lUntil = snoozedPairs[k] ?: 0L
                        val best = maxOf(rUntil, lUntil)
                        if (best > 0L) {
                            snoozedPairs[k] = best
                            sdObj.put(k, JSONObject().put("until", best))
                        }
                    }
                    xp = maxOf(xp, out.optInt("xp", 0))
                    lessonsDone = maxOf(lessonsDone, out.optInt("lessons", 0))
                    out.put("p", pObj).put("t", tObj).put("e", eObj).put("c", cObj).put("days", daysObj)
                        .put("s", sObj).put("sd", sdObj)
                        .put("xp", xp).put("lessons", lessonsDone)
                    persistChars(); persistCharStats(); persistLongMap("snoozed_pairs", snoozedPairs)
                    persistIntMap("mixups", mixups); persistIntMap("daily_road", dailyRoad); persistMeta()
                }
                "czb.jwrite.v1" -> {
                    val kObj = out.optJSONObject("k") ?: JSONObject()
                    val allWrite = (kObj.keys().asSequence().toSet() + writeBoxMap.keys)
                    var totalN = out.optInt("n", 0)
                    var totalOk = out.optInt("ok", 0)
                    allWrite.forEach { ch ->
                        val rk = kObj.optJSONObject(ch)
                        val lk = writeBoxMap[ch]
                        val box = maxOf(rk?.optInt("box", 0) ?: 0, lk?.box ?: 0)
                        val due = maxOf(rk?.optLong("due", 0L) ?: 0L, lk?.dueMs ?: 0L)
                        val cleans = maxOf(rk?.optInt("box", 0) ?: 0, lk?.cleans ?: 0)
                        val lv = maxOf(rk?.optInt("lv", 0) ?: 0, box.coerceAtMost(3))
                        val n = maxOf(rk?.optInt("n", 0) ?: 0, if (lk != null) maxOf(1, lk.cleans) else 0)
                        val best = minOf(rk?.optInt("best", 99) ?: 99, lk?.lastMistakes ?: 99)
                        writeBoxMap[ch] = WriteRecallState(box, due, cleans, if (best == 99) 0 else best)
                        kObj.put(ch, JSONObject().put("n", n).put("lv", lv).put("box", box).put("due", due).put("best", best))
                    }
                    totalN = maxOf(totalN, writeBoxMap.values.sumOf { maxOf(it.cleans, 1) })
                    totalOk = maxOf(totalOk, writeBoxMap.values.sumOf { it.cleans })
                    if (remoteNewer && remoteJson != null) {
                        if (remoteJson.has("numbers")) {
                            showStrokeNumbers = remoteJson.optBoolean("numbers", showStrokeNumbers)
                            prefs.edit().putBoolean("stroke_nums", showStrokeNumbers).apply()
                        }
                        if (remoteJson.has("speed")) {
                            writeSpeed = remoteJson.optDouble("speed", writeSpeed.toDouble()).toFloat()
                            prefs.edit().putFloat("write_speed", writeSpeed).apply()
                        }
                    }
                    out.put("k", kObj).put("n", totalN).put("ok", totalOk)
                        .put("numbers", showStrokeNumbers).put("speed", writeSpeed.toDouble())
                    if (!out.has("level")) out.put("level", 1)
                    persistWriteBoxes()
                }
                "czb.jcards.v1" -> {
                    val cardsObj = out.optJSONObject("cards") ?: JSONObject()
                    val allIds = (cardsObj.keys().asSequence().toSet() + cardMap.keys)
                    allIds.forEach { cid ->
                        val rc = cardsObj.optJSONObject(cid)
                        val lc = cardMap[cid]
                        val merged = if (rc != null && (lc == null || rc.optLong("due", 0L) > lc.dueMs || rc.optInt("reps", 0) > lc.reps)) {
                            Sm2State(rc.optInt("reps"), rc.optInt("iv"), rc.optDouble("ease", 2.5).toFloat(), rc.optLong("due"), rc.optInt("lapses"))
                        } else lc!!
                        cardMap[cid] = merged
                        cardsObj.put(cid, JSONObject()
                            .put("iv", merged.intervalDays).put("due", merged.dueMs)
                            .put("ease", merged.ease.toDouble()).put("reps", merged.reps).put("lapses", merged.lapses))
                    }
                    val customArr = out.optJSONArray("custom") ?: JSONArray()
                    val seenSurf = mutableSetOf<String>()
                    for (i in 0 until customArr.length()) {
                        val o = customArr.optJSONObject(i) ?: continue
                        val s = o.optString("s")
                        if (s.isNotEmpty()) {
                            seenSurf.add(s)
                            val id = "m:$s"
                            if (!mineDeck.containsKey(id)) {
                                mineDeck[id] = FlashcardItem(id, s, o.optString("r", s), o.optString("g"), o.optString("t", "mine"))
                            }
                        }
                    }
                    mineDeck.values.forEach { card ->
                        if (seenSurf.add(card.front)) {
                            customArr.put(JSONObject().put("s", card.front).put("r", card.reading).put("g", card.gloss).put("t", card.tag))
                        }
                    }
                    val logObj = out.optJSONObject("log") ?: JSONObject()
                    val allDays = (logObj.keys().asSequence().toSet() + dailyCards.keys)
                    allDays.forEach { d ->
                        val best = maxOf(logObj.optInt(d, 0), dailyCards[d] ?: 0)
                        if (best > 0) {
                            dailyCards[d] = best
                            logObj.put(d, best)
                        }
                    }
                    if (!out.has("daily")) out.put("daily", JSONObject().put("d", todayKey()).put("n", dailyCards[todayKey()] ?: 0))
                    if (!out.has("deck")) out.put("deck", "words")
                    if (!out.has("dir")) out.put("dir", "jp")
                    if (!out.has("newPerDay")) out.put("newPerDay", 15)
                    val weakObj = out.optJSONObject("weak") ?: JSONObject()
                    out.put("cards", cardsObj).put("custom", customArr).put("log", logObj).put("weak", weakObj)
                    persistCards(); persistMine(); persistIntMap("daily_cards", dailyCards)
                }
                "czb.jcloze.v1" -> {
                    val statsObj = out.optJSONObject("stats") ?: JSONObject()
                    val allP = (statsObj.keys().asSequence().toSet() + particleTotal.keys)
                    allP.forEach { pt ->
                        val rs = statsObj.optJSONObject(pt)
                        val n = maxOf(rs?.optInt("n", 0) ?: 0, particleTotal[pt] ?: 0)
                        val ok = maxOf(rs?.optInt("ok", 0) ?: 0, particleOk[pt] ?: 0).coerceAtMost(n)
                        if (n > 0) {
                            particleTotal[pt] = n
                            particleOk[pt] = ok
                            statsObj.put(pt, JSONObject().put("n", n).put("ok", ok))
                        }
                    }
                    val missedObj = out.optJSONObject("missed") ?: JSONObject()
                    if (isFirstSync || remoteNewer) {
                        missedObj.keys().forEach { s -> missedClozeJps[s] = true }
                    }
                    missedClozeJps.keys.forEach { s -> missedObj.put(s, 1) }
                    out.put("stats", statsObj).put("missed", missedObj)
                    if (!out.has("rounds")) out.put("rounds", 0)
                    if (!out.has("best")) out.put("best", 0)
                    persistParticles(); persistBoolMap("missed_cloze", missedClozeJps)
                }
                "czb.jplay.v1" -> {
                    val matchObj = out.optJSONObject("match") ?: JSONObject().put("boards", 0).put("best", JSONObject())
                    val bestObj = matchObj.optJSONObject("best") ?: JSONObject()
                    val remBest = bestObj.optInt("words", 0)
                    val mergedBest = when {
                        remBest > 0 && bestMatchSec > 0 -> minOf(remBest, bestMatchSec)
                        remBest > 0 -> remBest
                        else -> bestMatchSec
                    }
                    if (mergedBest > 0) {
                        bestMatchSec = mergedBest
                        prefs.edit().putInt("best_match_sec", bestMatchSec).apply()
                        bestObj.put("words", mergedBest)
                    }
                    matchObj.put("best", bestObj)
                    if (!out.has("build")) out.put("build", JSONObject().put("rounds", 0).put("n", 0).put("ok", 0))
                    if (!out.has("listen")) out.put("listen", JSONObject().put("rounds", 0).put("n", 0).put("ok", 0))
                    if (!out.has("missed")) out.put("missed", JSONObject())
                    if (!out.has("lv")) out.put("lv", JSONObject().put("build", 1).put("listen", 1))
                    out.put("match", matchObj)
                }
                "czb.jtype.v1" -> {
                    typeTotal = maxOf(typeTotal, out.optInt("asked", 0))
                    typeOk = maxOf(typeOk, out.optInt("ok", 0)).coerceAtMost(typeTotal)
                    out.put("asked", typeTotal).put("ok", typeOk)
                    if (!out.has("rounds")) out.put("rounds", 0)
                    if (!out.has("best")) out.put("best", 0)
                    if (!out.has("by")) out.put("by", JSONObject())
                    if (!out.has("mode")) out.put("mode", "reading")
                    persistMeta()
                }
                "czb.jweak.v1" -> {
                    if (remoteNewer && remoteJson != null && remoteJson.has("auto")) {
                        autoFlagWeak = remoteJson.optBoolean("auto", autoFlagWeak)
                        prefs.edit().putBoolean("auto_weak", autoFlagWeak).apply()
                    }
                    val daysObj = out.optJSONObject("days") ?: JSONObject()
                    val allDays = (daysObj.keys().asSequence().toSet() + dailyRoad.keys + dailyWrite.keys + dailyDrills.keys)
                    allDays.forEach { d ->
                        val o = daysObj.optJSONObject(d) ?: JSONObject()
                        val r = maxOf(o.optInt("road", 0), dailyRoad[d] ?: 0)
                        val w = maxOf(o.optInt("write", 0), dailyWrite[d] ?: 0)
                        val dr = maxOf(o.optInt("play", 0), dailyDrills[d] ?: 0)
                        if (r > 0) { o.put("road", r); dailyRoad[d] = r }
                        if (w > 0) { o.put("write", w); dailyWrite[d] = w }
                        if (dr > 0) { o.put("play", dr); dailyDrills[d] = dr }
                        val sum = r + w + (dailyCards[d] ?: 0) + dr
                        if (sum > (dailyTotal[d] ?: 0)) dailyTotal[d] = sum
                        if (o.length() > 0) daysObj.put(d, o)
                    }
                    out.put("auto", autoFlagWeak).put("days", daysObj)
                    if (!out.has("seen")) out.put("seen", JSONObject())
                    persistIntMap("daily_road", dailyRoad); persistIntMap("daily_write", dailyWrite)
                    persistIntMap("daily_drills", dailyDrills); persistIntMap("daily_total", dailyTotal)
                }
                "czb.jtools.v1" -> {
                    if (remoteNewer && remoteJson != null) {
                        furiMode = remoteJson.optString("furi", furiMode)
                        showRomaji = remoteJson.optBoolean("romaji", showRomaji)
                        coverEnglish = remoteJson.optBoolean("cover", coverEnglish)
                        textScale = remoteJson.optDouble("size", textScale.toDouble()).toFloat().coerceIn(0.8f, 1.6f)
                        trackingMode = remoteJson.optString("track", trackingMode)
                        speechRate = remoteJson.optDouble("rate", speechRate.toDouble()).toFloat().coerceIn(0.6f, 1.2f)
                        noteImeEnabled = remoteJson.optBoolean("ime", noteImeEnabled)
                        prefs.edit()
                            .putString("furi_mode", furiMode).putBoolean("show_romaji", showRomaji)
                            .putBoolean("cover_english", coverEnglish).putFloat("text_scale", textScale)
                            .putString("tracking_mode", trackingMode).putFloat("speech_rate", speechRate)
                            .putBoolean("note_ime", noteImeEnabled).apply()
                    }
                    out.put("furi", furiMode).put("romaji", showRomaji).put("cover", coverEnglish)
                        .put("size", textScale.toDouble()).put("track", trackingMode)
                        .put("rate", speechRate.toDouble()).put("ime", noteImeEnabled)
                }
                "czb.jtools.known.v1" -> {
                    if (isFirstSync || remoteNewer) {
                        if (remoteNewer && !isFirstSync && remoteJson != null) {
                            knownWords.clear()
                        }
                        remoteJson?.keys()?.forEach { w -> if (remoteJson.optInt(w, 1) != 0) knownWords[w] = true }
                        persistBoolMap("known", knownWords)
                    }
                    val clean = JSONObject()
                    knownWords.keys.forEach { clean.put(it, 1) }
                    return clean
                }
                "codex_progress_v1" -> {
                    // Preserve ALL other books & web-only fields; merge ONLY bajap101 slices!
                    val exObj = out.optJSONObject("exercises") ?: JSONObject()
                    doneItems.keys.forEach { id ->
                        val k = if (id.startsWith("bajap101:")) id else "bajap101:$id"
                        exObj.put(k, true)
                    }
                    exObj.keys().forEach { k ->
                        if (k.startsWith("bajap101:") && exObj.optBoolean(k, false)) {
                            doneItems[k.removePrefix("bajap101:")] = true
                        }
                    }
                    val wqArr = out.optJSONArray("wrongQuizIds") ?: JSONArray()
                    val nonJpWq = mutableListOf<String>()
                    val jpWq = mutableSetOf<String>()
                    for (i in 0 until wqArr.length()) {
                        val s = wqArr.optString(i)
                        if (s.startsWith("bajap101-")) jpWq.add(s.removePrefix("bajap101-"))
                        else if (s.isNotEmpty()) nonJpWq.add(s)
                    }
                    if (isFirstSync || remoteNewer) wrongQuizIds.putAll(jpWq.associateWith { true })
                    val mergedWq = JSONArray()
                    nonJpWq.forEach { mergedWq.put(it) }
                    wrongQuizIds.keys.forEach { id ->
                        mergedWq.put(if (id.startsWith("bajap101-")) id else "bajap101-$id")
                    }
                    val actObj = out.optJSONObject("activity") ?: JSONObject()
                    dailyDrills.forEach { (d, cnt) ->
                        val dayO = actObj.optJSONObject(d) ?: JSONObject().put("ex", 0).put("quizQ", 0).put("quizCorrect", 0)
                        dayO.put("quizQ", maxOf(dayO.optInt("quizQ", 0), cnt))
                        actObj.put(d, dayO)
                    }
                    out.put("exercises", exObj).put("wrongQuizIds", mergedWq).put("activity", actObj)
                    if (!out.has("mistakeNotes")) out.put("mistakeNotes", JSONObject())
                    if (!out.has("plans")) out.put("plans", JSONObject())
                    if (!out.has("quizHistory")) out.put("quizHistory", JSONArray())
                    if (!out.has("scratchpads")) out.put("scratchpads", JSONObject())
                    if (!out.has("topicStats")) out.put("topicStats", JSONObject())
                    persistBoolMap("done_items", doneItems); persistBoolMap("wrong_quiz", wrongQuizIds)
                }
            }
            bump()
        } finally {
            applyingRemote = prevApplying
        }
        return out
    }

    private fun loadIntMap(key: String, target: MutableMap<String, Int>) {
        prefs.getString(key, null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { k -> target[k] = o.optInt(k) }
        } }
    }
    private fun loadBoolMap(key: String, target: MutableMap<String, Boolean>) {
        prefs.getString(key, null)?.let { runCatching {
            val a = JSONArray(it); for (i in 0 until a.length()) target[a.getString(i)] = true
        } }
    }

    private fun loadAll() {
        loadIntMap("daily_total", dailyTotal)
        loadIntMap("daily_road", dailyRoad)
        loadIntMap("daily_write", dailyWrite)
        loadIntMap("daily_cards", dailyCards)
        loadIntMap("daily_drills", dailyDrills)
        loadIntMap("weak", weakWords)
        loadIntMap("mixups", mixups)
        loadBoolMap("known", knownWords)
        loadBoolMap("checked_vocab", checkedVocab)
        loadBoolMap("missed_cloze", missedClozeJps)
        loadBoolMap("done_items", doneItems)
        loadBoolMap("bookmarked", bookmarkedItems)
        loadBoolMap("wrong_quiz", wrongQuizIds)

        prefs.getString("chars", null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { k ->
                val v = o.getJSONObject(k)
                charMap[k] = CharMastery(v.optInt("lv"), v.optLong("due"), v.optDouble("ease", 1.0).toFloat(), v.optInt("seen"), v.optInt("miss"))
            }
        } }
        prefs.getString("write_boxes", null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { k ->
                val v = o.getJSONObject(k)
                writeBoxMap[k] = WriteRecallState(v.optInt("b"), v.optLong("d"), v.optInt("c"), v.optInt("m"))
            }
        } }
        prefs.getString("cards", null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { k ->
                val v = o.getJSONObject(k)
                cardMap[k] = Sm2State(v.optInt("r"), v.optInt("i"), v.optDouble("e", 2.5).toFloat(), v.optLong("d"), v.optInt("l"))
            }
        } }
        prefs.getString("mine", null)?.let { runCatching {
            val a = JSONArray(it); for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val id = o.getString("id")
                mineDeck[id] = FlashcardItem(id, o.getString("f"), o.optString("r"), o.optString("g"), "mine")
            }
        } }
        prefs.getString("particles", null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { p ->
                val v = o.getJSONObject(p); particleOk[p] = v.optInt("ok"); particleTotal[p] = v.optInt("tot")
            }
        } }
        prefs.getString("type_by", null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { m ->
                val v = o.getJSONObject(m); typeModeOk[m] = v.optInt("ok"); typeModeTotal[m] = v.optInt("tot")
            }
        } }
        loadBoolMap("weak_seen", weakSeen)
        prefs.getString("notes", null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { k -> notesMap[k] = o.optString(k) }
        } }
        prefs.getString("snoozed_pairs", null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { k -> snoozedPairs[k] = o.optLong(k) }
        } }
        prefs.getString("char_stats", null)?.let { runCatching {
            val o = JSONObject(it); o.keys().forEach { k ->
                val v = o.getJSONObject(k)
                charStatsOk[k] = v.optDouble("ok", 0.0).toFloat()
                charStatsTot[k] = v.optDouble("tot", 0.0).toFloat()
            }
        } }
    }
}
