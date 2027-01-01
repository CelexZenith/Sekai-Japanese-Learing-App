package com.nihongosky.studio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.*
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp
import com.nihongosky.studio.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun RoadmapScreen(
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onWriteChar: (String) -> Unit,
    onToast: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
    onFullScreenChanged: (Boolean) -> Unit,
) {
    val p = LocalStudioPalette.current
    var script by remember { mutableStateOf("hira") }
    var showDakuten by remember { mutableStateOf(false) }
    var kanjiQuery by remember { mutableStateOf("") }
    var kanjiLevel by remember { mutableStateOf("all") }

    var activePlan by remember { mutableStateOf<RoadLessonPlan?>(null) }
    var activeSummary by remember { mutableStateOf<RoadSummary?>(null) }
    var showMixupsPicker by remember { mutableStateOf(false) }
    var lastStartParams by remember { mutableStateOf<Triple<String?, Boolean, Pair<String, String>?>>(Triple(null, false, null)) }

    val inFullScreen = activePlan != null || activeSummary != null || showMixupsPicker
    LaunchedEffect(inFullScreen) { onFullScreenChanged(inFullScreen) }
    DisposableEffect(Unit) { onDispose { onFullScreenChanged(false) } }

    fun launchLesson(clicked: String? = null, review: Boolean = false, confusePair: Pair<String, String>? = null) {
        val plan = repo.buildRoadLessonPlan(script, store, clicked = clicked, review = review, confusePair = confusePair, levelFilter = kanjiLevel)
        if (plan == null || plan.queue.size < 10) {
            onToast(
                when {
                    confusePair != null -> "That mix-up can’t be drilled right now."
                    review -> "Nothing to review yet. Learn some characters first."
                    else -> "Nothing to practise in this tab yet."
                }
            )
            return
        }
        lastStartParams = Triple(clicked, review, confusePair)
        showMixupsPicker = false
        activeSummary = null
        activePlan = plan
    }

    // 1. Summary Screen (after completing a lesson)
    val summary = activeSummary
    if (summary != null) {
        BackHandler { activeSummary = null }
        RoadSummaryFullScreen(
            summary = summary,
            repo = repo,
            onSpeak = onSpeak,
            onContinue = { activeSummary = null },
            onDrillSuggested = { pair -> launchLesson(confusePair = pair.a to pair.b) },
            onPracticeAgain = {
                val (clk, rev, pair) = lastStartParams
                val validPair = if (pair != null && (store.mixups.containsKey(listOf(pair.first, pair.second).sorted().joinToString("|")) || repo.isLookalikePair(pair.first, pair.second))) pair else null
                launchLesson(clicked = clk, review = rev, confusePair = validPair)
            },
        )
        return
    }

    // 2. Full-screen Lesson Runner
    val plan = activePlan
    if (plan != null) {
        var confirmQuit by remember(plan) { mutableStateOf(false) }
        BackHandler { confirmQuit = true }
        RoadLessonFullScreen(
            plan = plan,
            repo = repo,
            store = store,
            onSpeak = onSpeak,
            onWriteFull = { ch -> activePlan = null; onWriteChar(ch) },
            onComplete = { perCharStats, xpEarned, okCount, origCount, mixErrs ->
                val isSeed = plan.drill && plan.pairKey != null && (store.mixups[plan.pairKey] ?: 0) == 0 &&
                    plan.focus.size == 2 && repo.isLookalikePair(plan.focus[0], plan.focus[1])
                val res = store.commitRoadLesson(
                    tab = plan.tab,
                    focus = plan.focus,
                    perCharStats = perCharStats,
                    review = plan.review,
                    drill = plan.drill,
                    pairKey = plan.pairKey,
                    mixErrs = mixErrs,
                    isLookalikeSeed = isSeed,
                    xpEarned = xpEarned,
                    origCount = origCount,
                    okCount = okCount,
                    repo = repo,
                )
                activePlan = null
                activeSummary = res
            },
            onClose = { confirmQuit = true }, // Quitting awards NOTHING!
        )
        if (confirmQuit) {
            AlertDialog(
                onDismissRequest = { confirmQuit = false },
                containerColor = p.bgElevated,
                title = { Text("Exit lesson?", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, color = p.textPrimary) },
                text = { Text("Progress from this lesson won’t be saved until you finish.", fontFamily = NotoSansJp, color = p.textSecondary) },
                confirmButton = {
                    TextButton(onClick = { confirmQuit = false; activePlan = null }) {
                        Text("Exit", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, color = p.hanko)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmQuit = false }) {
                        Text("Keep going", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, color = p.accent)
                    }
                },
            )
        }
        return
    }

    // 3. Full-screen Mix-ups Picker
    if (showMixupsPicker) {
        BackHandler { showMixupsPicker = false }
        MixupsPickerFullScreen(
            script = script,
            repo = repo,
            store = store,
            onPickPair = { pair -> launchLesson(confusePair = pair.a to pair.b) },
            onBack = { showMixupsPicker = false },
        )
        return
    }

    // 4. Roadmap Home Screen
    val _v = store.version
    val activeFlat = remember(script, showDakuten, kanjiLevel, repo.loaded) {
        if (script == "kanji") repo.kanjiByLevel(kanjiLevel).map { it.ch } else repo.flatKana(script, showDakuten)
    }
    val masteredCount = activeFlat.count { store.charLevel(it) >= 5 }
    val practicedCount = activeFlat.count { store.charLevel(it) > 0 }
    val dueChars = activeFlat.filter { store.isCharDue(it) }
    val progress = if (activeFlat.isNotEmpty()) activeFlat.sumOf { store.charLevel(it) } / (activeFlat.size * 5f) else 0f

    val mixPairs = remember(script, _v, repo.loaded) { store.mixupsForTab(script, repo, minSlips = 2) }
    val seedPairs = remember(script, _v, repo.loaded) { store.seedLookalikePairs(script, repo) }
    val totalMixCount = mixPairs.size + seedPairs.size

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.bgElevated).border(1.dp, p.sakura.copy(alpha = 0.4f), RoundedCornerShape(20.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ProgressRing(progress = progress, label = "${(progress * 100).toInt()}%", size = 62.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("CHARACTER ROADMAP · ${script.uppercase()}", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.sakura)
                        Text("$masteredCount / ${activeFlat.size} mastered", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = p.textPrimary)
                        Text("$practicedCount practiced · ${store.xp} XP · ${store.lessonsDone} lessons", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
                    }
                }
                TactileButton(
                    text = "LEARN THE CHARACTERS",
                    onClick = { launchLesson() },
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = p.accent,
                    contentColor = p.onAccent,
                    height = 48.dp,
                    enabled = activeFlat.isNotEmpty(),
                )
                if (script == "kanji") {
                    val recNext = remember(kanjiLevel, _v, repo.loaded) {
                        repo.recommendedNextKanji(store, levelFilter = kanjiLevel, limit = 5)
                    }
                    if (recNext.isNotEmpty()) {
                        val recLv = recNext.first().level.ifEmpty { "N5" }
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                "UP NEXT · $recLv BASE BUILDING BLOCKS",
                                fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 10.sp,
                                letterSpacing = 0.6.sp, color = p.jade,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                recNext.forEach { k ->
                                    val sub = if (k.usedInCount >= 2) "${k.ch} · ×${k.usedInCount}" else k.ch
                                    StatusPill(
                                        label = sub,
                                        textColor = p.textPrimary,
                                        bgColor = p.bgCard,
                                        borderColor = p.jade.copy(alpha = 0.45f),
                                        onClick = { launchLesson(clicked = k.ch) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (dueChars.isNotEmpty() || totalMixCount > 0) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (totalMixCount > 0) {
                            TactileButton(
                                text = "⇄ FIX MIX-UPS · $totalMixCount",
                                onClick = { showMixupsPicker = true },
                                modifier = Modifier.weight(1f),
                                containerColor = p.hanko.copy(alpha = 0.16f),
                                contentColor = p.hanko,
                                borderColor = p.hanko.copy(alpha = 0.55f),
                                height = 44.dp,
                                fontSize = 12,
                            )
                        }
                        if (dueChars.isNotEmpty()) {
                            TactileButton(
                                text = "↻ REVIEW ${dueChars.size} DUE",
                                onClick = { launchLesson(review = true) },
                                modifier = Modifier.weight(1f),
                                containerColor = p.bgCard,
                                contentColor = p.gold,
                                borderColor = p.gold.copy(alpha = 0.6f),
                                height = 44.dp,
                                fontSize = 12,
                            )
                        }
                    }
                }
            }
        }

        item { HankoReceiptRow(days = store.last7Receipts()) }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SegmentedPills(
                    options = listOf("hira" to "HIRAGANA", "kata" to "KATAKANA", "kanji" to "KANJI"),
                    selectedId = script,
                    onSelect = { script = it },
                    modifier = Modifier.weight(1f),
                )
                if (script != "kanji") {
                    StatusPill(
                        label = if (showDakuten) "Hide Dak" else "Show Dak",
                        textColor = if (showDakuten) p.jade else p.textSecondary,
                        borderColor = if (showDakuten) p.jade.copy(alpha = 0.6f) else p.borderSubtle,
                        onClick = { showDakuten = !showDakuten },
                    )
                }
            }
        }

        if (script == "kanji") {
            item {
                val counts = remember(repo.loaded) {
                    mapOf(
                        "all" to repo.orderedKanji.size,
                        "N5" to repo.kanjiByLevel("N5").size,
                        "N4" to repo.kanjiByLevel("N4").size,
                        "N3" to repo.kanjiByLevel("N3").size,
                        "BAJAP101" to repo.kanjiByLevel("BAJAP101").size,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "all" to "All (${counts["all"]})",
                        "N5" to "N5 (${counts["N5"]})",
                        "N4" to "N4 (${counts["N4"]})",
                        "N3" to "N3 (${counts["N3"]})",
                        "BAJAP101" to "Extra (${counts["BAJAP101"]})",
                    ).filter { (id, _) -> id == "all" || (counts[id] ?: 0) > 0 }.forEach { (id, label) ->
                        val act = kanjiLevel == id
                        StatusPill(
                            label = label,
                            textColor = if (act) p.onAccent else p.textSecondary,
                            bgColor = if (act) p.accent else p.bgCard,
                            borderColor = if (act) p.accent else p.borderSubtle,
                            onClick = { kanjiLevel = id },
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = kanjiQuery,
                    onValueChange = { kanjiQuery = it },
                    placeholder = { Text("Filter kanji by character or meaning…", fontSize = 13.5.sp, color = p.textMuted, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = p.textMuted) },
                    trailingIcon = {
                        if (kanjiQuery.isNotEmpty()) IconButton(onClick = { kanjiQuery = "" }) { Icon(Icons.Rounded.Close, null, tint = p.textMuted) }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val filtered = repo.kanjiByLevel(kanjiLevel).filter {
                val q = kanjiQuery.trim().lowercase()
                q.isEmpty() || it.ch.contains(q) || it.meaning.lowercase().contains(q) || it.on.contains(q) || it.kun.contains(q) || it.category.lowercase().contains(q)
            }.chunked(4)
            items(filtered) { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        val meta = repo.roadCharMeta(k.ch, "kanji")
                        KanaTile(
                            glyph = k.ch,
                            sub = meta.sub,
                            level = store.charLevel(k.ch),
                            due = store.isCharDue(k.ch),
                            onClick = { launchLesson(clicked = k.ch) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else {
            val rows = when (script) {
                "hira" -> repo.hiraMain + if (showDakuten) repo.hiraDakuten else emptyList()
                else -> repo.kataMain + if (showDakuten) repo.kataDakuten else emptyList()
            }
            items(rows) { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    for (col in 0 until 5) {
                        val ch = row.getOrNull(col)
                        if (ch == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            KanaTile(
                                glyph = ch,
                                sub = repo.roadCharMeta(ch, script).sub,
                                level = store.charLevel(ch),
                                due = store.isCharDue(ch),
                                onClick = { launchLesson(clicked = ch) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen Roadmap Lesson Runner matching jroad.js 1:1:
 * - Single (`S`): Audio + prompt (NO answer kanji/kana shown!), 4 char options (or 2 in head-to-head S2)
 * - Word (`W`): Audio + romaji prompt, 4 word options, final word tagged HARD EXERCISE
 * - Kanji Reading (`R`): Audio + big kanji + 4 kana reading options
 * - Kanji Meaning (`M`): Audio + big kanji + 4 English meaning options
 * - Trace (`T`): Audio + label + Stroke guide link + KanjiVG canvas w/ dashed blue guide arrow
 * - Pairs (`P`): 2 columns, left plays audio, 2+ mistakes re-queue once
 * - Two-step CHECK -> Feedback -> CONTINUE flow, deferred progress commit on Summary!
 */
@Composable
private fun RoadLessonFullScreen(
    plan: RoadLessonPlan,
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onWriteFull: (String) -> Unit,
    onComplete: (Map<String, Pair<Int, Int>>, Int, Int, Int, Int) -> Unit,
    onClose: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val origCount = plan.queue.size
    val queue = remember(plan) { mutableStateListOf<RoadExercise>().apply { addAll(plan.queue) } }
    var idx by remember(plan) { mutableIntStateOf(0) }
    var xpEarned by remember(plan) { mutableIntStateOf(0) }
    var okCount by remember(plan) { mutableIntStateOf(0) }
    var retriesQueued by remember(plan) { mutableIntStateOf(0) }
    var mixErrs by remember(plan) { mutableIntStateOf(0) }
    val perCharOk = remember(plan) { mutableMapOf<String, Int>() }
    val perCharTot = remember(plan) { mutableMapOf<String, Int>() }

    fun noteStat(chars: List<String>, okFn: (String) -> Boolean) {
        for (c in chars) {
            perCharTot[c] = (perCharTot[c] ?: 0) + 1
            if (okFn(c)) perCharOk[c] = (perCharOk[c] ?: 0) + 1
        }
    }

    fun queueRetry(ex: RoadExercise): Boolean {
        if (ex.retry || retriesQueued >= 5) return false
        retriesQueued++
        queue.add(ex.copy(retry = true, hard = false, options = if (ex.options.isNotEmpty()) ex.options.shuffled() else ex.options))
        return true
    }

    val ex = queue.getOrNull(idx)
    if (ex == null) {
        LaunchedEffect(Unit) {
            val stats = plan.focus.associateWith { c -> (perCharOk[c] ?: 0) to (perCharTot[c] ?: 0) }
            onComplete(stats, xpEarned, okCount, origCount, mixErrs)
        }
        return
    }

    // Per-exercise state (keyed on idx so retries get fresh state!)
    var selectedOpt by remember(idx) { mutableStateOf<String?>(null) }
    var checked by remember(idx) { mutableStateOf(false) }
    var wasOk by remember(idx) { mutableStateOf(false) }
    var feedbackMain by remember(idx) { mutableStateOf("") }
    var feedbackExtra by remember(idx) { mutableStateOf("") }
    var retryNote by remember(idx) { mutableStateOf(false) }

    // Trace state
    val glyph = if (ex.kind == "T") repo.strokesMap[ex.target] else null
    var doneStrokes by remember(idx) { mutableIntStateOf(0) }
    var misses by remember(idx) { mutableIntStateOf(0) }
    var forgiven by remember(idx) { mutableIntStateOf(0) }
    var pulseGuide by remember(idx) { mutableStateOf(false) }
    var livePts by remember(idx) { mutableStateOf<List<Offset>>(emptyList()) }
    var badPts by remember(idx) { mutableStateOf<List<Offset>>(emptyList()) }
    var traceMsg by remember(idx) { mutableStateOf("Follow the dashed blue arrow") }
    var traceIsBad by remember(idx) { mutableStateOf(false) }
    var snapStrokeIdx by remember(idx) { mutableIntStateOf(-1) }
    val snapProgress = remember(idx) { Animatable(1f) }
    val shakeOffset = remember(idx) { Animatable(0f) }
    val pulseTransition = rememberInfiniteTransition(label = "guidePulse")
    val pulsePhase by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulsePhase",
    )
    val density = LocalDensity.current

    // Pairs state
    val leftItems = remember(idx) { ex.pairs.map { it.first }.shuffled() }
    val rightItems = remember(idx) { ex.pairs.shuffled() }
    var selLeft by remember(idx) { mutableStateOf<String?>(null) }
    var selRight by remember(idx) { mutableStateOf<String?>(null) }
    val matched = remember(idx) { mutableStateListOf<String>() }
    var badLeft by remember(idx) { mutableStateOf<String?>(null) }
    var badRight by remember(idx) { mutableStateOf<String?>(null) }
    var pairMistakes by remember(idx) { mutableIntStateOf(0) }
    val pairMissChars = remember(idx) { mutableStateListOf<String>() }

    // Auto-speak audio on question load (matches jroad.js!)
    LaunchedEffect(idx) {
        if (ex.kind == "T" && glyph == null) {
            // No stroke data: don't trap the learner
            checked = true
            wasOk = true
            xpEarned += 10
            noteStat(listOf(ex.target)) { true }
            traceMsg = "Stroke data unavailable for this character"
        } else if (ex.speakText.isNotEmpty()) {
            onSpeak(ex.speakText)
        }
    }

    val advance: () -> Unit = {
        if (idx + 1 < queue.size) {
            idx++
        } else {
            val stats = plan.focus.associateWith { c -> (perCharOk[c] ?: 0) to (perCharTot[c] ?: 0) }
            onComplete(stats, xpEarned, okCount, origCount, mixErrs)
        }
    }

    fun checkChoice() {
        val pick = selectedOpt ?: return
        val ok = pick == ex.answer
        checked = true
        wasOk = ok
        if (!ex.retry) noteStat(ex.chars) { ok }
        if (!ok && !ex.retry) {
            val slips = mutableListOf<Pair<String, String>>()
            when {
                ex.kind == "S" -> slips.add(ex.target to pick)
                ex.kind == "W" && pick.length == ex.answer.length -> {
                    for (i in ex.answer.indices) {
                        if (ex.answer[i] != pick[i]) slips.add(ex.answer[i].toString() to pick[i].toString())
                    }
                    if (slips.size > 2) slips.clear()
                }
            }
            if (plan.drill) {
                if (slips.isNotEmpty()) mixErrs++
            } else {
                slips.forEach { (r, w) -> store.recordConfusion(r, w) }
            }
        }
        if (ok) {
            if (!ex.retry) okCount++
            xpEarned += if (ex.retry) 5 else if (ex.hard) 15 else 10
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else {
            retryNote = queueRetry(ex)
        }
        feedbackMain = if (ok) "Nicely done!" else "Correct answer: ${ex.answer}"
        feedbackExtra = when (ex.kind) {
            "W" -> ex.gloss
            "R", "M" -> ex.extraInfo
            else -> ""
        }
        onSpeak(ex.speakText.ifEmpty { ex.answer })
    }

    fun handlePairMatchCheck(lv: String, rv: String) {
        if (lv == rv) {
            matched.add(lv)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (matched.size >= ex.pairs.size) {
                checked = true
                wasOk = true
                if (!ex.retry && pairMistakes == 0) okCount++
                xpEarned += if (ex.retry) 5 else 15
                if (!ex.retry) noteStat(ex.chars) { c -> c !in pairMissChars }
                if (pairMistakes >= 2) queueRetry(ex)
            }
        } else {
            pairMistakes++
            pairMissChars.add(lv)
            pairMissChars.add(rv)
            if (!ex.retry) {
                if (plan.drill) mixErrs++ else store.recordConfusion(lv, rv)
            }
            badLeft = lv
            badRight = rv
            scope.launch { delay(380); badLeft = null; badRight = null }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top Bar: ✕ + Progress Bar + Live ⚡ XP
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(12.dp)),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Exit Lesson", tint = p.textPrimary)
            }
            Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(999.dp)).background(p.bgCard)) {
                val pct = (idx.toFloat() / queue.size.coerceAtLeast(1)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth(pct).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(if (ex.retry) p.warn else p.jade))
            }
            StatusPill("⚡ $xpEarned", textColor = p.gold, bgColor = p.bgElevated)
        }

        // Badge banner (RETRY / HARD EXERCISE / REVIEW LESSON)
        when {
            ex.retry -> StatusPill("↻ TRY AGAIN", textColor = p.warn, borderColor = p.warn.copy(alpha = 0.6f))
            ex.hard -> StatusPill("● HARD EXERCISE", textColor = p.hanko, borderColor = p.hanko.copy(alpha = 0.6f))
            plan.review && idx == 0 -> StatusPill("↻ REVIEW LESSON", textColor = p.gold, borderColor = p.gold.copy(alpha = 0.6f))
        }

        // Main Exercise Stage
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (ex.kind) {
                "T" -> {
                    val meta = repo.roadCharMeta(ex.target, ex.tab)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Trace the character", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 23.sp, color = p.textPrimary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            IconButton(
                                onClick = { onSpeak(ex.speakText.ifEmpty { ex.target }) },
                                modifier = Modifier.size(46.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.18f)).border(1.5.dp, p.accent, CircleShape),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Play sound", tint = p.accent)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(meta.label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = p.textSecondary)
                                Text(ex.target, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = p.textPrimary)
                            }
                            StatusPill("Stroke guide ↗", textColor = p.accent) { onWriteFull(ex.target) }
                        }

                        // Smooth KanjiVG Cubic-Bézier Trace Canvas (exact match with web jroad.js!)
                        val boardPadDp = 14.dp
                        val boardPadPx = with(density) { boardPadDp.toPx() }
                        val shakePx = with(density) { 5.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .heightIn(max = 330.dp)
                                .graphicsLayer { translationX = shakeOffset.value * shakePx }
                                .clip(RoundedCornerShape(26.dp))
                                .background(p.bgCard)
                                .border(2.dp, when { checked -> p.jade; traceIsBad -> p.hanko; else -> p.borderStrong }, RoundedCornerShape(26.dp))
                                .smoothTraceInput(
                                    key = idx,
                                    key2 = Triple(doneStrokes, misses, checked),
                                    enabled = glyph != null && !checked,
                                    padPx = boardPadPx,
                                    minStep109 = 0.5f,
                                    onStrokeStart = { s ->
                                        badPts = emptyList()
                                        traceIsBad = false
                                        livePts = listOf(s)
                                    },
                                    onStrokePoint = { pt ->
                                        livePts = livePts + pt
                                    },
                                    onStrokeEnd = { drawnPts, drawLen109, innerSize ->
                                        val g = glyph
                                        if (g != null && doneStrokes < g.strokes.size) {
                                            val expLen = StrokeGrader.strokeLength(g.strokes[doneStrokes])
                                            // Ignore accidental tiny taps on long strokes (jroad.js guard)
                                            if (drawLen109 < 1.6f && expLen >= 14f) {
                                                livePts = emptyList()
                                                return@smoothTraceInput
                                            }
                                            val ptsForJudge = if (drawnPts.size < 3) {
                                                drawnPts + List(3 - drawnPts.size) { drawnPts.last() }
                                            } else drawnPts
                                            val v = StrokeGrader.judge(ptsForJudge, innerSize, g.strokes, doneStrokes, strictReversal = true)
                                            if (v == StrokeVerdict.OK) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val acceptedIdx = doneStrokes
                                                doneStrokes++
                                                misses = 0
                                                pulseGuide = false
                                                traceIsBad = false
                                                snapStrokeIdx = acceptedIdx
                                                scope.launch {
                                                    snapProgress.snapTo(0f)
                                                    snapProgress.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
                                                }
                                                if (doneStrokes >= g.strokes.size) {
                                                    val clean = forgiven == 0
                                                    checked = true
                                                    wasOk = clean
                                                    if (clean) okCount++
                                                    xpEarned += 10
                                                    noteStat(listOf(ex.target)) { clean }
                                                    traceMsg = if (clean) "Great! ✓" else "Done: practise this one again soon"
                                                    onSpeak(ex.speakText.ifEmpty { ex.target })
                                                } else {
                                                    traceMsg = "Nice · stroke ${doneStrokes + 1} of ${g.strokes.size}"
                                                }
                                            } else if (misses >= 2) {
                                                // 3rd attempt snaps the stroke in (forgiven)
                                                val acceptedIdx = doneStrokes
                                                forgiven++
                                                doneStrokes++
                                                misses = 0
                                                pulseGuide = false
                                                traceIsBad = false
                                                snapStrokeIdx = acceptedIdx
                                                scope.launch {
                                                    snapProgress.snapTo(0f)
                                                    snapProgress.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
                                                }
                                                if (doneStrokes >= g.strokes.size) {
                                                    checked = true
                                                    wasOk = false
                                                    xpEarned += 10
                                                    noteStat(listOf(ex.target)) { false }
                                                    traceMsg = "Done: practise this one again soon"
                                                    onSpeak(ex.speakText.ifEmpty { ex.target })
                                                } else {
                                                    traceMsg = "Hint used · stroke ${doneStrokes + 1} of ${g.strokes.size}"
                                                }
                                            } else {
                                                misses++
                                                badPts = drawnPts
                                                traceIsBad = true
                                                if (misses >= 2) pulseGuide = true
                                                traceMsg = when (v) {
                                                    StrokeVerdict.DIR -> "Other direction: start at the arrow"
                                                    StrokeVerdict.ORDER -> "Wrong stroke: follow the stroke order"
                                                    else -> "Trace along the dashed blue line"
                                                }
                                                scope.launch {
                                                    shakeOffset.snapTo(1f)
                                                    shakeOffset.animateTo(-0.8f, tween(55))
                                                    shakeOffset.animateTo(0.55f, tween(55))
                                                    shakeOffset.animateTo(-0.3f, tween(55))
                                                    shakeOffset.animateTo(0f, tween(60))
                                                }
                                                scope.launch { delay(340); badPts = emptyList(); traceIsBad = false }
                                            }
                                        }
                                        livePts = emptyList()
                                    },
                                    onStrokeCancel = { livePts = emptyList() },
                                ),
                        ) {
                            key(glyph?.ch, idx) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(boardPadDp)
                                        .drawWithCache {
                                        val sc = size.width / 109f
                                        val cachedPaths = glyph?.let { buildGlyphStrokePaths(it, sc) }.orEmpty()
                                        val crossDash = PathEffect.dashPathEffect(floatArrayOf(2.5f * sc, 2.5f * sc))
                                        val guideDash = PathEffect.dashPathEffect(floatArrayOf(2.4f * sc, 2.2f * sc))
                                        val ghostStroke = Stroke(5.5f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        val doneStroke = Stroke(4.5f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        val liveStroke = Stroke(4.0f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        val guideBlue = p.accent
                                        onDrawBehind {
                                            drawLine(p.borderSubtle, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 0.8f * sc, pathEffect = crossDash)
                                            drawLine(p.borderSubtle, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 0.8f * sc, pathEffect = crossDash)

                                            // 1. Soft ghost silhouette of all strokes
                                            cachedPaths.forEach { gp ->
                                                drawPath(gp, p.textPrimary.copy(alpha = 0.16f), style = ghostStroke)
                                            }
                                            // 2. Completed strokes (with snap settle animation on latest accepted stroke!)
                                            for (i in 0 until minOf(doneStrokes, cachedPaths.size)) {
                                                if (i == snapStrokeIdx && snapProgress.value < 1f) {
                                                    val t = snapProgress.value
                                                    val w = (7.0f - 2.5f * t) * sc
                                                    val a = 0.45f + 0.55f * t
                                                    drawPath(cachedPaths[i], p.jade.copy(alpha = a), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                                } else {
                                                    drawPath(cachedPaths[i], p.jade, style = doneStroke)
                                                }
                                            }
                                            // 3. Active guide curve (exact cubic Bézier + crisp dp-scaled dashes + arrow badge!)
                                            val g = glyph
                                            if (!checked && g != null && doneStrokes in cachedPaths.indices) {
                                                val pBoost = if (pulseGuide) pulsePhase else 0f
                                                val guideAlpha = if (pulseGuide) (0.35f + 0.65f * pulsePhase) else 0.95f
                                                val guideW = (if (pulseGuide) 2.5f else 1.85f) * sc
                                                drawPath(
                                                    cachedPaths[doneStrokes],
                                                    guideBlue.copy(alpha = guideAlpha),
                                                    style = Stroke(guideW, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = guideDash),
                                                )
                                                drawStartArrowBadge(
                                                    pts = g.strokes[doneStrokes],
                                                    scale = sc,
                                                    fillColor = guideBlue,
                                                    arrowColor = p.onAccent,
                                                    radiusUnits = 4.4f,
                                                    pulseBoost = pBoost,
                                                )
                                            }
                                            // 4. Smooth quadratic-Bézier user ink (pixel-exact under finger!)
                                            if (badPts.size >= 2) {
                                                drawPath(buildSmoothInkPath(badPts), p.hanko.copy(alpha = 0.85f), style = liveStroke)
                                            }
                                            if (livePts.isNotEmpty()) {
                                                drawPath(buildSmoothInkPath(livePts), guideBlue, style = liveStroke)
                                            }
                                        }
                                    },
                                )
                            }
                        }

                        Text(
                            traceMsg,
                            fontFamily = NotoSansJp,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp,
                            color = when { checked -> p.jade; traceIsBad -> p.hanko; else -> p.accent },
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                "P" -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Tap the matching pairs", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 23.sp, color = p.textPrimary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                leftItems.forEach { ch ->
                                    val done = ch in matched
                                    val sel = selLeft == ch
                                    val bad = badLeft == ch
                                    Box(
                                        Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(16.dp))
                                            .background(when { done -> p.jade.copy(alpha = 0.16f); bad -> p.hanko.copy(alpha = 0.22f); sel -> p.accent.copy(alpha = 0.22f); else -> p.bgCard })
                                            .border(1.5.dp, when { done -> p.jade; bad -> p.hanko; sel -> p.accent; else -> p.borderSubtle }, RoundedCornerShape(16.dp))
                                            .clickable(enabled = !done && !checked) {
                                                if (selLeft == ch) { selLeft = null; return@clickable }
                                                selLeft = ch
                                                onSpeak(ch)
                                                val r = selRight
                                                if (r != null) {
                                                    selLeft = null; selRight = null
                                                    handlePairMatchCheck(ch, r)
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = if (done) p.jade else p.textPrimary)
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                rightItems.forEach { (ch, label) ->
                                    val done = ch in matched
                                    val sel = selRight == ch
                                    val bad = badRight == ch
                                    Box(
                                        Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(16.dp))
                                            .background(when { done -> p.jade.copy(alpha = 0.16f); bad -> p.hanko.copy(alpha = 0.22f); sel -> p.accent.copy(alpha = 0.22f); else -> p.bgCard })
                                            .border(1.5.dp, when { done -> p.jade; bad -> p.hanko; sel -> p.accent; else -> p.borderSubtle }, RoundedCornerShape(16.dp))
                                            .clickable(enabled = !done && !checked) {
                                                if (selRight == ch) { selRight = null; return@clickable }
                                                selRight = ch
                                                val l = selLeft
                                                if (l != null) {
                                                    selLeft = null; selRight = null
                                                    handlePairMatchCheck(l, ch)
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (done) p.jade else p.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 6.dp))
                                    }
                                }
                            }
                        }
                        if (checked) {
                            Text(
                                if (pairMistakes == 0) "Perfect match! +${if (ex.retry) 5 else 15} XP" else if (pairMistakes >= 2) "Matched! You’ll retry this round at the end." else "Matched! +${if (ex.retry) 5 else 15} XP",
                                fontFamily = NotoSansJp,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                color = p.jade,
                            )
                        }
                    }
                }

                else -> {
                    // Single (S), Word (W), Kanji Reading (R), Kanji Meaning (M)
                    val isTextOpts = ex.kind == "R" || ex.kind == "M"
                    val showBigKanji = ex.kind == "R" || ex.kind == "M"
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            IconButton(
                                onClick = { onSpeak(ex.speakText.ifEmpty { ex.answer }) },
                                modifier = Modifier.size(50.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.18f)).border(1.5.dp, p.accent, CircleShape),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Play sound", tint = p.accent)
                            }
                            Text(
                                ex.prompt,
                                fontFamily = NotoSerifJp,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = p.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (showBigKanji) {
                            Box(
                                modifier = Modifier
                                    .size(148.dp)
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(p.bgCard)
                                    .border(1.5.dp, p.borderStrong, RoundedCornerShape(28.dp))
                                    .clickable { onSpeak(ex.speakText.ifEmpty { ex.target }) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(ex.target, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 76.sp, color = p.textPrimary)
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        val cols = if (ex.options.size == 2) 2 else 2
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            ex.options.chunked(cols).forEach { rowOpts ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    rowOpts.forEach { opt ->
                                        val isRight = opt == ex.answer
                                        val isSelected = selectedOpt == opt
                                        val bg = when {
                                            checked && isRight -> p.jade.copy(alpha = 0.22f)
                                            checked && isSelected && !isRight -> p.hanko.copy(alpha = 0.22f)
                                            !checked && isSelected -> p.accent.copy(alpha = 0.22f)
                                            else -> p.bgElevated
                                        }
                                        val borderCol = when {
                                            checked && isRight -> p.jade
                                            checked && isSelected && !isRight -> p.hanko
                                            !checked && isSelected -> p.accent
                                            else -> p.borderStrong
                                        }
                                        val textSize = when {
                                            ex.kind == "M" -> 16.sp
                                            ex.kind == "R" -> 22.sp
                                            ex.kind == "W" -> 26.sp
                                            ex.isTwoWay -> 56.sp
                                            else -> 40.sp
                                        }
                                        val cardH = if (ex.isTwoWay) 136.dp else if (isTextOpts) 74.dp else 94.dp
                                        Box(
                                            Modifier.weight(1f).height(cardH).clip(RoundedCornerShape(18.dp))
                                                .background(bg)
                                                .border(if (isSelected || (checked && isRight)) 2.dp else 1.dp, borderCol, RoundedCornerShape(18.dp))
                                                .clickable(enabled = !checked) { selectedOpt = opt }
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                opt,
                                                fontFamily = if (ex.kind == "M") NotoSansJp else NotoSerifJp,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = textSize,
                                                color = if (checked && isRight) p.jade else if (checked && isSelected && !isRight) p.hanko else p.textPrimary,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                    repeat(cols - rowOpts.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }

                        if (checked) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background((if (wasOk) p.jade else p.hanko).copy(alpha = 0.14f))
                                    .border(1.dp, (if (wasOk) p.jade else p.hanko).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    if (feedbackExtra.isNotEmpty()) "$feedbackMain — $feedbackExtra" else feedbackMain,
                                    fontFamily = NotoSansJp,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = if (wasOk) p.jade else p.hanko,
                                )
                                if (retryNote) {
                                    Text("You’ll see this one again at the end.", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pinned Bottom Action Bar: CHECK (for choice questions before grading) -> CONTINUE
        val isChoice = ex.kind in listOf("S", "W", "R", "M")
        val ctaLabel = when {
            !checked && isChoice -> "CHECK"
            idx + 1 >= queue.size -> "FINISH LESSON"
            else -> "CONTINUE"
        }
        val ctaEnabled = if (!checked && isChoice) selectedOpt != null else checked
        val ctaColor = when {
            checked && wasOk -> p.jade
            checked && !wasOk -> p.hanko
            else -> p.accent
        }
        TactileButton(
            text = ctaLabel,
            onClick = { if (!checked && isChoice) checkChoice() else advance() },
            modifier = Modifier.fillMaxWidth(),
            containerColor = ctaColor,
            contentColor = p.onAccent,
            height = 56.dp,
            fontSize = 15,
            enabled = ctaEnabled,
        )
    }
}

@Composable
private fun MixupsPickerFullScreen(
    script: String,
    repo: StudyRepository,
    store: ProgressStore,
    onPickPair: (MixupPairEntry) -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val _v = store.version
    val yours = remember(script, _v, repo.loaded) { store.mixupsForTab(script, repo, minSlips = 2) }
    val seeds = remember(script, _v, repo.loaded) { store.seedLookalikePairs(script, repo).take(12) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(12.dp)),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = p.textPrimary)
            }
            Text("Letters you mix up", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = p.textPrimary)
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (yours.isNotEmpty()) {
                item {
                    Text("Pairs you have slipped on. Pick one for a head-to-head drill.", fontFamily = NotoSansJp, fontSize = 13.sp, color = p.textSecondary)
                }
                items(yours) { pair ->
                    MixupPairCard(pair, script, repo, onClick = { onPickPair(pair) })
                }
            }
            if (seeds.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("LOOK-ALIKES WORTH A DRILL", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.sakura)
                    Text("You know both of these and they are easy to mix up. Drill them before they trip you.", fontFamily = NotoSansJp, fontSize = 13.sp, color = p.textSecondary)
                }
                items(seeds) { pair ->
                    MixupPairCard(pair, script, repo, onClick = { onPickPair(pair) })
                }
            }
            if (yours.isEmpty() && seeds.isEmpty()) {
                item {
                    Text(
                        if (script == "kanji") "Nothing to drill yet. Look-alike kanji appear here once you have practised both, and your own slips will show up too."
                        else "No mix-ups yet. Keep practising and this will fill in on its own.",
                        fontFamily = NotoSansJp,
                        fontSize = 14.sp,
                        color = p.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun MixupPairCard(
    pair: MixupPairEntry,
    script: String,
    repo: StudyRepository,
    onClick: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val ma = repo.roadCharMeta(pair.a, script)
    val mb = repo.roadCharMeta(pair.b, script)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(p.bgElevated)
            .border(1.dp, if (pair.seed) p.accent.copy(alpha = 0.45f) else p.hanko.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(pair.a, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = p.textPrimary)
        Text("⇄", fontSize = 18.sp, color = p.hanko)
        Text(pair.b, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = p.textPrimary)
        Text("${ma.sub} / ${mb.sub}", fontFamily = NotoSansJp, fontSize = 13.sp, color = p.textSecondary, modifier = Modifier.weight(1f))
        StatusPill(
            label = if (pair.seed) "look-alike" else "×${pair.slips}",
            textColor = if (pair.seed) p.accent else p.hanko,
            borderColor = (if (pair.seed) p.accent else p.hanko).copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun RoadSummaryFullScreen(
    summary: RoadSummary,
    repo: StudyRepository,
    onSpeak: (String) -> Unit,
    onContinue: () -> Unit,
    onDrillSuggested: (MixupPairEntry) -> Unit,
    onPracticeAgain: () -> Unit,
) {
    val p = LocalStudioPalette.current
    var animateBars by remember(summary) { mutableStateOf(false) }
    LaunchedEffect(summary) { delay(120); animateBars = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                when {
                    summary.drill -> "Mix-up drill complete!"
                    summary.review -> "Review complete!"
                    else -> "Lesson complete!"
                },
                fontFamily = NotoSerifJp,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                color = p.textPrimary,
                textAlign = TextAlign.Center,
            )

            summary.mixOutcome?.let { mo ->
                val msg = when {
                    mo.cleared && mo.clean -> "Nice. You no longer mix these two up."
                    mo.cleared -> "Much better. This pair is off your list for now."
                    mo.improved -> "Getting better. Drill it again soon (${mo.left} left)."
                    else -> "Still shaky. Drill it again soon (${mo.left} left)."
                }
                Text(
                    msg,
                    fontFamily = NotoSansJp,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = if (mo.cleared) p.jade else p.warn,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background((if (mo.cleared) p.jade else p.warn).copy(alpha = 0.14f))
                        .border(1.dp, (if (mo.cleared) p.jade else p.warn).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryStatCard("+${summary.xpEarned}", "XP earned", p.gold, Modifier.weight(1f))
                SummaryStatCard("${summary.accuracyPct}%", "Accuracy", p.jade, Modifier.weight(1f))
                SummaryStatCard("${summary.results.size}", "Characters", p.accent, Modifier.weight(1f))
            }

            Text("PROGRESS", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.textMuted, modifier = Modifier.fillMaxWidth())

            summary.results.forEach { r ->
                val meta = repo.roadCharMeta(r.ch, summary.tab)
                val targetPct = (if (animateBars) r.after else r.before) / 5f
                val animPct by animateFloatAsState(targetPct, animationSpec = tween(600), label = "bar")
                val gainLabel = when {
                    summary.drill -> if (summary.mixOutcome?.cleared == true) "Cleared ✓" else "Keep drilling"
                    r.credited -> "+1"
                    r.refreshed -> "Refreshed ↻"
                    r.slipped -> "−1 · review again"
                    r.after >= 5 && r.before >= 5 -> "Mastered"
                    else -> "Keep practising"
                }
                val gainCol = when {
                    r.credited || r.refreshed || (summary.drill && summary.mixOutcome?.cleared == true) -> p.jade
                    r.slipped -> p.hanko
                    r.after >= 5 -> p.gold
                    else -> p.textSecondary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.bgElevated)
                        .border(1.dp, if (r.after >= 5) p.gold.copy(alpha = 0.6f) else p.borderSubtle, RoundedCornerShape(16.dp))
                        .clickable { onSpeak(meta.speak) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(r.ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = if (r.after >= 5) p.gold else p.textPrimary)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("${meta.sub} · ${r.after}/5", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.textPrimary)
                            Text(gainLabel, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = gainCol)
                        }
                        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)).background(p.bgCard)) {
                            Box(Modifier.fillMaxWidth(animPct).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(if (r.after >= 5) p.gold else p.jade))
                        }
                        r.nextDueDays?.let { d ->
                            Text(if (d == 0) "review due now" else "review in ${d}d", fontFamily = NotoSansJp, fontSize = 11.5.sp, color = p.textMuted)
                        }
                    }
                }
            }
        }

        TactileButton("CONTINUE", onContinue, Modifier.fillMaxWidth(), p.accent, p.onAccent, height = 54.dp, fontSize = 15)
        summary.suggestedPair?.let { sp ->
            TactileButton(
                text = "⇄ ${if (sp.seed) "Drill look-alikes" else "Drill your mix-up"}: ${sp.a} ⇄ ${sp.b}",
                onClick = { onDrillSuggested(sp) },
                modifier = Modifier.fillMaxWidth(),
                containerColor = p.hanko.copy(alpha = 0.14f),
                contentColor = p.hanko,
                borderColor = p.hanko.copy(alpha = 0.5f),
                height = 46.dp,
                fontSize = 13,
            )
        }
        TactileButton(
            text = "Practice Again",
            onClick = onPracticeAgain,
            modifier = Modifier.fillMaxWidth(),
            containerColor = p.bgCard,
            contentColor = p.textPrimary,
            borderColor = p.borderSubtle,
            height = 46.dp,
            fontSize = 13,
        )
    }
}

@Composable
private fun SummaryStatCard(value: String, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val p = LocalStudioPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(p.bgElevated)
            .border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp))
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = color)
        Text(label, fontFamily = NotoSansJp, fontSize = 11.5.sp, color = p.textMuted)
    }
}
