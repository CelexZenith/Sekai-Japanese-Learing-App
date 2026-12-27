package com.nihongosky.studio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
    var activeLesson by remember { mutableStateOf<List<RoadExercise>?>(null) }
    var activeLessonLabel by remember { mutableStateOf("Lesson") }
    var duelPair by remember { mutableStateOf<Pair<String, String>?>(null) }

    val inFullScreen = activeLesson != null || duelPair != null
    LaunchedEffect(inFullScreen) { onFullScreenChanged(inFullScreen) }
    DisposableEffect(Unit) { onDispose { onFullScreenChanged(false) } }

    // If a Lesson or Duel is active, render it as a FULL-SCREEN dedicated window!
    val lessonQs = activeLesson
    if (lessonQs != null && lessonQs.isNotEmpty()) {
        BackHandler { activeLesson = null }
        RoadLessonFullScreen(
            title = activeLessonLabel,
            initialQueue = lessonQs,
            repo = repo,
            store = store,
            onSpeak = onSpeak,
            onWriteFull = { ch -> activeLesson = null; onWriteChar(ch) },
            onComplete = { ok, tot ->
                activeLesson = null
                store.finishRoadLesson()
                onToast("Lesson complete! $ok/$tot · +25 XP · Road goal +1")
            },
            onClose = { activeLesson = null },
        )
        return
    }

    val dp = duelPair
    if (dp != null) {
        BackHandler { duelPair = null }
        MixupDuelFullScreen(
            pair = dp,
            script = script,
            repo = repo,
            store = store,
            onSpeak = onSpeak,
            onDone = { duelPair = null; onToast("Mix-up duel finished!") },
            onClose = { duelPair = null },
        )
        return
    }

    val _v = store.version
    val activeFlat = remember(script, showDakuten, repo.loaded) {
        if (script == "kanji") repo.orderedKanji.map { it.ch } else repo.flatKana(script, showDakuten)
    }
    val masteredCount = activeFlat.count { store.charLevel(it) >= 5 }
    val dueChars = activeFlat.filter { store.isCharDue(it) }
    val progress = if (activeFlat.isNotEmpty()) activeFlat.sumOf { store.charLevel(it) } / (activeFlat.size * 5f) else 0f

    val nextFocus = remember(script, showDakuten, _v) {
        if (script == "kanji") repo.orderedKanji.map { it.ch }.filter { store.charLevel(it) < 5 }.take(3)
        else {
            val rows = if (script == "hira") repo.hiraMain else repo.kataMain
            val row = rows.firstOrNull { r -> r.filterNotNull().any { store.charLevel(it) < 5 } }?.filterNotNull()
                ?: rows.firstOrNull()?.filterNotNull().orEmpty()
            row.filter { store.charLevel(it) < 5 }.ifEmpty { row }.take(3)
        }
    }
    val hotPairs = store.hotMixupPairs()
    val seedPairs = remember(script, repo.loaded) { repo.findMixupPairs(script) }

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
                        Text("NEXT LESSON · ${script.uppercase()} · TRACE + SOUND + PAIRS", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.sakura)
                        Text(nextFocus.joinToString(" · ").ifEmpty { "All mastered!" }, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = p.textPrimary)
                        Text("$masteredCount / ${activeFlat.size} mastered · ${store.lessonsDone} lessons · ${dueChars.size} due", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TactileButton(
                        text = "Start Lesson →",
                        onClick = {
                            if (nextFocus.isNotEmpty()) {
                                activeLessonLabel = "Focus: ${nextFocus.joinToString(" ")}"
                                activeLesson = repo.buildRoadLesson(nextFocus, script, store)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        containerColor = p.accent,
                        contentColor = p.onAccent,
                        height = 48.dp,
                    )
                    if (dueChars.isNotEmpty()) {
                        TactileButton(
                            text = "Review (${dueChars.size})",
                            onClick = {
                                activeLessonLabel = "Review Due"
                                activeLesson = repo.buildRoadLesson(dueChars.take(3), script, store)
                            },
                            containerColor = p.bgCard,
                            contentColor = p.gold,
                            borderColor = p.gold.copy(alpha = 0.6f),
                            height = 48.dp,
                            fontSize = 12,
                        )
                    }
                }
            }
        }

        item { HankoReceiptRow(days = store.last7Receipts()) }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SegmentedPills(
                    options = listOf("hira" to "Hiragana", "kata" to "Katakana", "kanji" to "Kanji (300)"),
                    selectedId = script,
                    onSelect = { script = it },
                    modifier = Modifier.weight(1f),
                )
                if (script != "kanji") {
                    StatusPill(
                        label = if (showDakuten) "✓ Dak" else "+ Dak",
                        textColor = if (showDakuten) p.jade else p.textSecondary,
                        borderColor = if (showDakuten) p.jade.copy(alpha = 0.6f) else p.borderSubtle,
                        onClick = { showDakuten = !showDakuten },
                    )
                }
            }
        }

        if (script == "kanji") {
            item {
                OutlinedTextField(
                    value = kanjiQuery,
                    onValueChange = { kanjiQuery = it },
                    placeholder = { Text("Search 300 kanji…", fontSize = 13.5.sp, color = p.textMuted, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = p.textMuted) },
                    trailingIcon = {
                        if (kanjiQuery.isNotEmpty()) IconButton(onClick = { kanjiQuery = "" }) { Icon(Icons.Rounded.Close, null, tint = p.textMuted) }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (script == "kanji") {
            // 4-column grid gives Kanji tiles plenty of horizontal room so full English meanings show cleanly without cutting off!
            val filtered = repo.orderedKanji.filter {
                val q = kanjiQuery.trim().lowercase()
                q.isEmpty() || it.ch.contains(q) || it.meaning.lowercase().contains(q) || it.on.contains(q) || it.kun.contains(q)
            }.chunked(4)
            items(filtered) { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        KanaTile(
                            glyph = k.ch,
                            sub = k.meaning.split(";", ",").first().trim(),
                            level = store.charLevel(k.ch),
                            due = store.isCharDue(k.ch),
                            onClick = {
                                onSpeak(k.kun.ifEmpty { k.ch })
                                activeLessonLabel = "Kanji: ${k.ch}"
                                activeLesson = repo.buildRoadLesson(listOf(k.ch), "kanji", store)
                            },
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
                            val rowFocus = row.filterNotNull().take(3)
                            KanaTile(
                                glyph = ch,
                                sub = repo.toRomaji(ch),
                                level = store.charLevel(ch),
                                due = store.isCharDue(ch),
                                onClick = {
                                    onSpeak(ch)
                                    val focus = (listOf(ch) + rowFocus.filter { it != ch }).distinct().take(2)
                                    activeLessonLabel = "Practice: $ch"
                                    activeLesson = repo.buildRoadLesson(focus, script, store)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        item {
            val pair = hotPairs.firstOrNull() ?: seedPairs.firstOrNull()
            if (pair != null) {
                val label = if (hotPairs.isNotEmpty()) "${hotPairs.size} personal mix-ups · Duel ${pair.first} vs ${pair.second}"
                else "Look-alike duel · ${pair.first} vs ${pair.second} (${seedPairs.size} seed groups)"
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.hanko.copy(alpha = 0.14f)).border(1.dp, p.hanko.copy(alpha = 0.45f), RoundedCornerShape(16.dp)).clickable { duelPair = pair }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.sakura, modifier = Modifier.weight(1f))
                    Text("Duel →", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.textPrimary)
                }
            }
        }
    }
}

/**
 * FULL-SCREEN Roadmap Lesson Window (replaces ModalBottomSheet):
 * - Clean top bar: ✕ close, smooth progress bar, exercise badge
 * - Zero bottom-sheet drag conflict when tracing KanjiVG strokes!
 * - Pinned thumb-zone bottom bar with safe-area padding
 */
@Composable
private fun RoadLessonFullScreen(
    title: String,
    initialQueue: List<RoadExercise>,
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onWriteFull: (String) -> Unit,
    onComplete: (Int, Int) -> Unit,
    onClose: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var queue by remember(initialQueue) { mutableStateOf(initialQueue) }
    val retryQueue = remember(initialQueue) { mutableStateListOf<RoadExercise>() }
    var isRetry by remember(initialQueue) { mutableStateOf(false) }
    var idx by remember(initialQueue) { mutableIntStateOf(0) }
    var okCount by remember(initialQueue) { mutableIntStateOf(0) }

    val ex = queue.getOrNull(idx) ?: return
    var chosen by remember(ex, idx, isRetry) { mutableStateOf<String?>(null) }

    val glyph = if (ex.kind == "T") repo.strokesMap[ex.target] else null
    var doneStrokes by remember(ex, idx, isRetry) { mutableIntStateOf(0) }
    var rowMisses by remember(ex, idx, isRetry) { mutableIntStateOf(0) }
    var livePts by remember(ex, idx, isRetry) { mutableStateOf<List<Offset>>(emptyList()) }
    var badPts by remember(ex, idx, isRetry) { mutableStateOf<List<Offset>>(emptyList()) }
    var traceMsg by remember(ex, idx, isRetry) { mutableStateOf("Trace from the red dot following the direction") }
    val traceComplete = ex.kind == "T" && (glyph == null || doneStrokes >= glyph.strokes.size)

    var selLeft by remember(ex, idx, isRetry) { mutableStateOf<String?>(null) }
    val matched = remember(ex, idx, isRetry) { mutableStateListOf<String>() }
    val leftItems = remember(ex) { ex.pairs.map { it.first }.shuffled() }
    val rightItems = remember(ex) { ex.pairs.shuffled() }
    val pairComplete = ex.kind == "P" && matched.size >= ex.pairs.size

    LaunchedEffect(ex, idx, isRetry) {
        if (ex.kind in listOf("S", "T", "R", "M")) onSpeak(ex.target)
    }

    val advance: () -> Unit = {
        if (idx + 1 < queue.size) idx++
        else if (retryQueue.isNotEmpty() && !isRetry) {
            queue = retryQueue.toList(); retryQueue.clear(); isRetry = true; idx = 0
        } else onComplete(okCount, initialQueue.size)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Full-Screen Header: ✕ + Progress Bar + Mode Badge
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(12.dp)),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Lesson", tint = p.textPrimary)
            }
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(999.dp)).background(p.bgCard)) {
                Box(Modifier.fillMaxWidth((idx + 1f) / queue.size.coerceAtLeast(1)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(if (isRetry) p.warn else p.jade))
            }
            val kindTag = when (ex.kind) { "T" -> "TRACE"; "W" -> "WORD"; "P" -> "PAIRS"; "R" -> "READING"; "M" -> "MEANING"; else -> "SOUND" }
            StatusPill(if (isRetry) "RETRY" else kindTag, textColor = if (isRetry) p.warn else p.sakura)
        }

        Text(
            text = "$title · Question ${idx + 1} of ${queue.size}",
            fontFamily = NotoSansJp,
            fontSize = 12.5.sp,
            color = p.textMuted,
        )

        // Centered Main Stage (expands to fill full screen!)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (ex.kind) {
                "T" -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(ex.prompt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = p.textPrimary)
                        Text(ex.sub, fontFamily = NotoSansJp, fontSize = 14.5.sp, color = p.textSecondary)

                        // HUGE unobstructed 324dp KanjiVG stroke canvas!
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .heightIn(max = 340.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(p.bgCard)
                                .border(2.dp, if (traceComplete) p.jade else p.borderStrong, RoundedCornerShape(26.dp))
                                .pointerInput(ex, doneStrokes) {
                                    if (glyph == null || traceComplete) return@pointerInput
                                    detectDragGestures(
                                        onDragStart = { s -> badPts = emptyList(); livePts = listOf(s) },
                                        onDrag = { ch, _ -> ch.consume(); livePts = livePts + ch.position },
                                        onDragEnd = {
                                            if (doneStrokes < glyph.strokes.size && livePts.size >= 3) {
                                                val padPx = 14.dp.toPx()
                                                val innerSize = (size.width - padPx * 2).coerceAtLeast(1f)
                                                val adjPts = livePts.map { Offset(it.x - padPx, it.y - padPx) }
                                                val v = StrokeGrader.judge(adjPts, innerSize, glyph.strokes, doneStrokes, strictReversal = true)
                                                if (v == StrokeVerdict.OK) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    doneStrokes++
                                                    rowMisses = 0
                                                    traceMsg = StrokeGrader.verdictMessage(v, doneStrokes + 1, glyph.strokes.size)
                                                    if (doneStrokes >= glyph.strokes.size) {
                                                        if (!isRetry) { okCount++; store.recordCharResult(ex.target, true) }
                                                        store.recordWriteSession(ex.target, 0)
                                                    }
                                                } else {
                                                    rowMisses++
                                                    badPts = livePts
                                                    traceMsg = if (rowMisses >= 3) {
                                                        doneStrokes++; rowMisses = 0
                                                        "Auto-revealed after 3 tries — keep going!"
                                                    } else StrokeGrader.verdictMessage(v, doneStrokes + 1, glyph.strokes.size)
                                                    scope.launch { delay(380); badPts = emptyList() }
                                                }
                                            }
                                            livePts = emptyList()
                                        },
                                        onDragCancel = { livePts = emptyList() },
                                    )
                                },
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                                val sc = size.width / 109f
                                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                                drawLine(p.borderSubtle, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1.4.dp.toPx(), pathEffect = dash)
                                drawLine(p.borderSubtle, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.4.dp.toPx(), pathEffect = dash)
                                val st = Stroke(8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                glyph?.strokes?.forEachIndexed { i, pts ->
                                    val path = pts.toFPath(sc)
                                    when {
                                        i < doneStrokes -> drawPath(path, p.jade, style = st)
                                        i == doneStrokes -> {
                                            drawPath(path, p.accent.copy(alpha = 0.55f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
                                            val s0 = Offset(pts.first().x * sc, pts.first().y * sc)
                                            drawCircle(p.hanko.copy(alpha = 0.30f), 13.dp.toPx(), s0)
                                            drawCircle(p.hanko, 6.5.dp.toPx(), s0)
                                        }
                                        else -> drawPath(path, p.textPrimary.copy(alpha = 0.14f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                }
                                if (badPts.size >= 2) drawPath(badPts.toFOffPath(), p.hanko.copy(alpha = 0.72f), style = st)
                                if (livePts.size >= 2) drawPath(livePts.toFOffPath(), p.sakura, style = st)
                            }
                        }

                        Text(traceMsg, fontFamily = NotoSansJp, fontWeight = FontWeight.Medium, fontSize = 14.5.sp, color = if (traceComplete) p.jade else p.sakura, textAlign = TextAlign.Center)
                        StatusPill("Open in Writing Studio →", textColor = p.textSecondary) { onWriteFull(ex.target) }
                    }
                }

                "P" -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(ex.prompt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = p.textPrimary)
                        Text(ex.sub, fontFamily = NotoSansJp, fontSize = 14.5.sp, color = p.textSecondary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                leftItems.forEach { ch ->
                                    val done = matched.contains(ch); val sel = selLeft == ch
                                    Box(
                                        Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(16.dp))
                                            .background(if (done) p.jade.copy(alpha = 0.16f) else if (sel) p.accent.copy(alpha = 0.22f) else p.bgCard)
                                            .border(1.5.dp, if (done) p.jade else if (sel) p.accent else p.borderSubtle, RoundedCornerShape(16.dp))
                                            .clickable(enabled = !done) { selLeft = ch; onSpeak(ch) },
                                        contentAlignment = Alignment.Center,
                                    ) { Text(ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = if (done) p.jade else p.textPrimary) }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                rightItems.forEach { (ch, meaning) ->
                                    val done = matched.contains(ch)
                                    Box(
                                        Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(16.dp))
                                            .background(if (done) p.jade.copy(alpha = 0.16f) else p.bgCard)
                                            .border(1.dp, if (done) p.jade else p.borderSubtle, RoundedCornerShape(16.dp))
                                            .clickable(enabled = !done && selLeft != null) {
                                                if (selLeft == ch) {
                                                    matched.add(ch)
                                                    if (matched.size >= ex.pairs.size && !isRetry) { okCount++; store.recordCharResult(ch, true) }
                                                } else if (selLeft != null && !isRetry) {
                                                    store.recordCharResult(selLeft!!, false, confusedWith = ch)
                                                }
                                                selLeft = null
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) { Text(meaning, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (done) p.jade else p.textPrimary) }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (ex.kind != "W") {
                            Box(
                                modifier = Modifier
                                    .size(168.dp)
                                    .clip(RoundedCornerShape(32.dp))
                                    .background(p.bgCard)
                                    .border(1.5.dp, p.borderStrong, RoundedCornerShape(32.dp))
                                    .clickable { onSpeak(ex.target) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(ex.target, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 84.sp, color = p.textPrimary)
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = p.accent, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(20.dp))
                            }
                        }
                        Text(ex.prompt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = p.textPrimary, textAlign = TextAlign.Center)
                        if (ex.sub.isNotEmpty()) Text(ex.sub, fontFamily = NotoSansJp, fontSize = 14.5.sp, color = p.textSecondary)

                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            ex.options.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    pair.forEach { opt ->
                                        val isRight = opt == ex.answer; val isPicked = chosen == opt
                                        Box(
                                            Modifier.weight(1f).height(76.dp).clip(RoundedCornerShape(18.dp))
                                                .background(when { chosen == null -> p.bgElevated; isRight -> p.jade.copy(alpha = 0.22f); isPicked -> p.hanko.copy(alpha = 0.22f); else -> p.bgCard })
                                                .border(if (chosen != null && isRight) 2.dp else 1.dp, if (chosen != null && isRight) p.jade else if (isPicked) p.hanko else p.borderStrong, RoundedCornerShape(18.dp))
                                                .clickable(enabled = chosen == null) {
                                                    chosen = opt
                                                    val ok = opt == ex.answer
                                                    if (!isRetry) {
                                                        if (ok) okCount++ else retryQueue.add(ex)
                                                        store.recordCharResult(ex.target.take(1), ok, confusedWith = if (!ok) opt.take(1) else null)
                                                    }
                                                    onSpeak(if (ex.kind == "W") ex.answer else ex.target)
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(opt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = if (chosen != null && isRight) p.jade else p.textPrimary, textAlign = TextAlign.Center)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pinned Thumb-Zone Bottom Action Bar
        val canProceed = when (ex.kind) {
            "T" -> true
            "P" -> pairComplete
            else -> chosen != null
        }
        val ctaText = when {
            ex.kind == "T" && traceComplete -> "Continue →"
            ex.kind == "T" -> "Skip for now →"
            idx + 1 >= queue.size && retryQueue.isEmpty() -> "Finish Lesson →"
            else -> "Continue →"
        }
        TactileButton(
            text = ctaText,
            onClick = {
                if (ex.kind == "T" && !traceComplete && !isRetry) retryQueue.add(ex)
                advance()
            },
            modifier = Modifier.fillMaxWidth(),
            containerColor = if (ex.kind == "T" && !traceComplete) p.bgCard else if (traceComplete || chosen != null && chosen == ex.answer || pairComplete) p.jade else p.accent,
            contentColor = if (ex.kind == "T" && !traceComplete) p.textSecondary else p.onAccent,
            borderColor = if (ex.kind == "T" && !traceComplete) p.borderSubtle else null,
            height = 56.dp,
            fontSize = 15,
            enabled = canProceed,
        )
    }
}

@Composable
private fun MixupDuelFullScreen(
    pair: Pair<String, String>,
    script: String,
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onDone: () -> Unit,
    onClose: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val rounds = remember(pair) { List(6) { if (it % 2 == 0) pair.first else pair.second }.shuffled() }
    var idx by remember { mutableIntStateOf(0) }
    var chosen by remember(idx) { mutableStateOf<String?>(null) }
    val target = rounds[idx]
    val clue = if (script == "kanji") repo.kanjiMap[target]?.meaning?.split(";")?.firstOrNull()?.trim() ?: target else repo.toRomaji(target)

    LaunchedEffect(idx) { onSpeak(target) }

    Column(
        modifier = Modifier.fillMaxSize().background(p.bgCanvas).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconButton(onClick = onClose, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(12.dp))) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Duel", tint = p.textPrimary)
            }
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(999.dp)).background(p.bgCard)) {
                Box(Modifier.fillMaxWidth((idx + 1f) / rounds.size).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(p.hanko))
            }
            StatusPill("DUEL ${idx + 1}/6", textColor = p.hanko)
        }
        Column(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Which one is “$clue”?", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = p.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf(pair.first, pair.second).forEach { opt ->
                    val ok = opt == target
                    Box(
                        Modifier.weight(1f).height(150.dp).clip(RoundedCornerShape(24.dp))
                            .background(when { chosen == null -> p.bgCard; ok -> p.jade.copy(alpha = 0.22f); chosen == opt -> p.hanko.copy(alpha = 0.22f); else -> p.bgCard })
                            .border(2.dp, when { chosen == null -> p.borderStrong; ok -> p.jade; chosen == opt -> p.hanko; else -> p.borderSubtle }, RoundedCornerShape(24.dp))
                            .clickable(enabled = chosen == null) {
                                chosen = opt
                                store.recordCharResult(target, opt == target, confusedWith = if (opt != target) opt else null)
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(opt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 68.sp, color = p.textPrimary) }
                }
            }
        }
        TactileButton(
            text = if (idx + 1 >= rounds.size) "Done ✓" else "Continue →",
            onClick = { if (idx + 1 >= rounds.size) onDone() else idx++ },
            modifier = Modifier.fillMaxWidth(),
            containerColor = p.accent,
            contentColor = p.onAccent,
            height = 56.dp,
            fontSize = 15,
            enabled = chosen != null,
        )
    }
}

private fun List<StrokePoint>.toFPath(scale: Float): Path = Path().apply {
    forEachIndexed { i, pt -> if (i == 0) moveTo(pt.x * scale, pt.y * scale) else lineTo(pt.x * scale, pt.y * scale) }
}
private fun List<Offset>.toFOffPath(): Path = Path().apply {
    forEachIndexed { i, pt -> if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
}
