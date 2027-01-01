package com.nihongosky.studio.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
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
fun WritingScreen(
    repo: StudyRepository,
    store: ProgressStore,
    initialChar: String,
    onSpeak: (String) -> Unit,
    onToast: (String) -> Unit,
    onOpenFamily: ((String) -> Unit)? = null,
) {
    val p = LocalStudioPalette.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val initGroup = remember(initialChar) {
        val c = initialChar.firstOrNull() ?: '本'
        when {
            c.code in 0x3040..0x309F -> "hira"
            c.code in 0x30A0..0x30FF -> "kata"
            else -> "kanji"
        }
    }
    var group by remember { mutableStateOf(initGroup) }
    val chars = remember(group, repo.loaded) { repo.strokeChars(group) }
    var currentChar by remember(initialChar) { mutableStateOf(if (repo.strokesMap.containsKey(initialChar)) initialChar else "本") }
    var mode by remember { mutableStateOf("trace") }
    var showPicker by remember { mutableStateOf(false) }
    var showHintStroke by remember { mutableStateOf(false) }

    // Drill & Audio Slot Quiz queues + summary results
    var drillMode by remember { mutableStateOf("") } // "" | "blank" | "audio"
    var drillQueue by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var drillIdx by remember { mutableIntStateOf(0) }
    var drillSubIdx by remember { mutableIntStateOf(0) }
    var drillItemMisses by remember { mutableIntStateOf(0) }
    var drillItemShown by remember { mutableStateOf(false) }
    val drillResults = remember { mutableStateListOf<Triple<String, Int, Boolean>>() } // (word/char, misses, shown)
    var showDrillSummary by remember { mutableStateOf(false) }
    var lastDrillMode by remember { mutableStateOf("") }

    val glyph = repo.strokesMap[currentChar] ?: repo.strokesMap["本"]
    val totalStrokes = glyph?.strokes?.size ?: 0
    var doneCount by remember(currentChar, mode) { mutableIntStateOf(0) }
    var mistakes by remember(currentChar, mode) { mutableIntStateOf(0) }
    var rowMisses by remember(currentChar, mode) { mutableIntStateOf(0) }
    var livePoints by remember(currentChar) { mutableStateOf<List<Offset>>(emptyList()) }
    var badFlash by remember(currentChar) { mutableStateOf<List<Offset>>(emptyList()) }
    var statusMsg by remember(currentChar, mode) {
        mutableStateOf(
            when (mode) {
                "watch" -> "Watch radical-colored strokes, then switch to Trace!"
                "blank" -> "Draw from memory — auto-reveals after 3 misses."
                else -> "Stroke 1 of $totalStrokes · Start at the red dot"
            }
        )
    }

    val animProgress = remember { Animatable(0f) }
    var animStrokeIdx by remember { mutableIntStateOf(-1) }
    var playTrigger by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }
    val density = LocalDensity.current

    val componentColors = remember(repo.loaded) {
        repo.strokeColorsHex.mapNotNull { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
            .ifEmpty { listOf(Color(0xFF6FA8FF), Color(0xFF38C998), Color(0xFFF4A5C0), Color(0xFFF5B74C)) }
    }

    LaunchedEffect(initialChar) {
        if (repo.strokesMap.containsKey(initialChar)) {
            currentChar = initialChar
            group = initGroup
        }
    }

    LaunchedEffect(currentChar, mode, playTrigger, store.writeSpeed) {
        if ((mode == "watch" || playTrigger > 0) && glyph != null) {
            doneCount = 0
            for (i in glyph.strokes.indices) {
                animStrokeIdx = i
                val sLen = StrokeGrader.strokeLength(glyph.strokes[i])
                val dur = (maxOf(260f, sLen * 13f) / store.writeSpeed.coerceAtLeast(0.5f)).toInt().coerceIn(180, 1400)
                animProgress.snapTo(0f)
                animProgress.animateTo(1f, tween(dur, easing = FastOutSlowInEasing))
                doneCount = i + 1
                delay((120f / store.writeSpeed.coerceAtLeast(0.5f)).toLong().coerceAtLeast(60L))
            }
            animStrokeIdx = -1
            statusMsg = "Done! Switch to Trace → Hint → Blank."
        }
    }

    val kjInfo = repo.kanjiMap[currentChar]
    val recall = store.writeBoxMap[currentChar]
    val smallDesc = repo.smallKanaDesc[currentChar]
    val exampleWords = remember(currentChar, repo.loaded) { repo.exampleWordsForChar(currentChar) }

    fun advanceDrillItem(shown: Boolean) {
        if (drillMode.isEmpty() || drillQueue.isEmpty()) return
        val w = drillQueue[drillIdx].first
        if (drillSubIdx + 1 < w.length) {
            drillSubIdx++
            currentChar = w[drillSubIdx].toString()
            doneCount = 0
            rowMisses = 0
            mistakes = 0
            showHintStroke = false
        } else {
            drillResults.add(Triple(w, drillItemMisses, drillItemShown || shown))
            drillItemMisses = 0
            drillItemShown = false
            if (drillIdx + 1 < drillQueue.size) {
                drillIdx++; drillSubIdx = 0
                currentChar = drillQueue[drillIdx].first[0].toString()
                doneCount = 0
                rowMisses = 0
                mistakes = 0
                showHintStroke = false
                if (drillMode == "audio") onSpeak(drillQueue[drillIdx].first)
            } else {
                lastDrillMode = drillMode
                drillMode = ""
                showDrillSummary = true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showDrillSummary && drillResults.isNotEmpty()) {
            val cleanCount = drillResults.count { !it.third && it.second <= 1 }
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.bgElevated).border(1.dp, p.jade.copy(alpha = 0.5f), RoundedCornerShape(20.dp)).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(if (lastDrillMode == "audio") "Audio Slot Quiz Complete!" else "10-Char Drill Complete!", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = p.textPrimary)
                Text("$cleanCount / ${drillResults.size} clean", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = if (cleanCount * 5 >= drillResults.size * 4) p.jade else p.gold)
                Text("0–1 mistakes counts as clean · recall boxes updated.", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
                drillResults.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (itemTxt, misses, wasShown) ->
                            val col = when { wasShown -> p.hanko; misses <= 1 -> p.jade; else -> p.warn }
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(p.bgCard).border(1.dp, col.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).clickable { onSpeak(itemTxt); currentChar = itemTxt.first().toString(); showDrillSummary = false }.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(itemTxt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = if (itemTxt.length == 1) 24.sp else 16.sp, color = p.textPrimary)
                                Text(if (wasShown) "shown" else "$misses miss", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = col)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TactileButton("Done", { showDrillSummary = false }, Modifier.weight(1f), p.bgCard, p.textPrimary, p.borderSubtle, height = 46.dp)
                    TactileButton("Another Round", {
                        showDrillSummary = false
                        drillResults.clear()
                        drillItemMisses = 0
                        drillItemShown = false
                        if (lastDrillMode == "audio") {
                            val picked = repo.buildAudioSlotWords(8)
                            if (picked.isNotEmpty()) {
                                drillMode = "audio"; drillQueue = picked; drillIdx = 0; drillSubIdx = 0
                                currentChar = picked[0].first[0].toString(); mode = "blank"; doneCount = 0
                                onSpeak(picked[0].first)
                            }
                        } else {
                            val picked = chars.shuffled().take(10).map { ch -> ch to (repo.kanjiMap[ch]?.meaning ?: repo.toRomaji(ch)) }
                            if (picked.isNotEmpty()) {
                                drillMode = "blank"; drillQueue = picked; drillIdx = 0; drillSubIdx = 0
                                currentChar = picked[0].first; mode = "blank"; doneCount = 0
                            }
                        }
                    }, Modifier.weight(1f), p.accent, p.onAccent, height = 46.dp)
                }
            }
            return@Column
        }
        SegmentedPills(
            options = listOf("watch" to "Watch", "trace" to "Trace", "hint" to "Hint", "blank" to "Blank"),
            selectedId = mode,
            onSelect = {
                drillMode = ""
                mode = it
                doneCount = 0
                animStrokeIdx = -1
                showHintStroke = false
                if (it == "watch") playTrigger++
            },
        )

        // Audio-to-Writing Slot Quiz / Blank Drill Banner
        if (drillMode.isNotEmpty() && drillQueue.isNotEmpty()) {
            val (word, gloss) = drillQueue[drillIdx]
            val slotView = word.mapIndexed { i, _ -> if (i == drillSubIdx) "?" else if (i < drillSubIdx) word[i] else "□" }.joinToString(" ")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.sakura.copy(alpha = 0.14f))
                    .border(1.dp, p.sakura.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clickable { onSpeak(word) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (drillMode == "audio") "AUDIO SLOT ${drillIdx + 1}/${drillQueue.size}  ·  [ $slotView ]" else "10-CHAR DRILL ${drillIdx + 1}/${drillQueue.size}",
                        fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.sakura,
                    )
                    Text("“$gloss” — tap to replay audio", fontFamily = NotoSansJp, fontSize = 13.5.sp, color = p.textPrimary)
                }
                StatusPill("Exit", onClick = { drillMode = ""; drillResults.clear() })
            }
        }

        // Character Summary Card + Spaced-Recall Mastery Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(p.bgCard)
                .border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp))
                .clickable { onSpeak(currentChar) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (drillMode.isNotEmpty()) "?" else currentChar,
                fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = p.textPrimary,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = kjInfo?.meaning ?: repo.toRomaji(currentChar),
                    fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.textPrimary,
                )
                Text(
                    text = smallDesc ?: if (kjInfo != null) "${if (kjInfo.level.isNotEmpty()) "${kjInfo.level} · " else ""}${kjInfo.on.ifEmpty { "-" }} / ${kjInfo.kun.ifEmpty { "-" }} · $totalStrokes str" else "${repo.toRomaji(currentChar)} · $totalStrokes str",
                    fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary,
                )
                val famForChar = remember(currentChar, repo.loaded) { repo.familiesByKanji[currentChar]?.firstOrNull() }
                if (famForChar != null && onOpenFamily != null && drillMode.isEmpty()) {
                    Text(
                        text = "${famForChar.root} Family (${famForChar.title}) →",
                        fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp,
                        color = p.sakura,
                        modifier = Modifier.clickable { onOpenFamily(currentChar) },
                    )
                }
            }
            val boxLabel = when {
                (recall?.box ?: 0) >= 3 || (recall?.cleans ?: 0) >= 3 -> "Mastered"
                (recall?.box ?: 0) > 0 -> "Recall ${recall?.box}/3"
                else -> "New"
            }
            StatusPill(boxLabel, textColor = if ((recall?.box ?: 0) >= 3 || (recall?.cleans ?: 0) >= 3) p.gold else p.jade)
            StatusPill("Pick ▾", textColor = p.accent, onClick = { showPicker = true })
        }

        // Smooth KanjiVG Cubic-Bézier Interactive Canvas (zero offset, 120Hz coalesced input!)
        val boardPadDp = 12.dp
        val boardPadPx = with(density) { boardPadDp.toPx() }
        val shakePx = with(density) { 4.5.dp.toPx() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer { translationX = shakeOffset.value * shakePx }
                .clip(RoundedCornerShape(24.dp))
                .background(p.bgCard)
                .border(1.5.dp, p.borderStrong, RoundedCornerShape(24.dp))
                .smoothTraceInput(
                    key = "$currentChar|$mode|$drillMode",
                    key2 = Pair(doneCount, rowMisses),
                    enabled = glyph != null && totalStrokes > 0 && mode != "watch",
                    padPx = boardPadPx,
                    minStep109 = 0.5f,
                    onStrokeStart = { start ->
                        badFlash = emptyList()
                        livePoints = listOf(start)
                    },
                    onStrokePoint = { pt ->
                        livePoints = livePoints + pt
                    },
                    onStrokeEnd = { drawnPts, drawLen109, inner ->
                        val g = glyph
                        if (g != null && doneCount < totalStrokes) {
                            val expLen = StrokeGrader.strokeLength(g.strokes[doneCount])
                            if (drawLen109 < 1.6f && expLen >= 14f) {
                                livePoints = emptyList()
                                return@smoothTraceInput
                            }
                            val ptsForJudge = if (drawnPts.size < 3) {
                                drawnPts + List(3 - drawnPts.size) { drawnPts.last() }
                            } else drawnPts
                            val verdict = StrokeGrader.judge(ptsForJudge, inner, g.strokes, doneCount, strictReversal = false)
                            if (verdict == StrokeVerdict.OK) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                doneCount++; rowMisses = 0; showHintStroke = false
                                if (doneCount >= totalStrokes) {
                                    val fromMem = (mode == "blank" || drillMode.isNotEmpty())
                                    val recallMsg = store.recordWriteSession(currentChar, mistakes, fromMemory = fromMem)
                                    onToast("$currentChar · +${if (mistakes <= 1) 12 else 5} XP")
                                    statusMsg = recallMsg
                                    if (drillMode.isNotEmpty() && drillQueue.isNotEmpty()) {
                                        drillItemMisses += mistakes
                                        advanceDrillItem(shown = false)
                                    }
                                } else {
                                    statusMsg = StrokeGrader.verdictMessage(verdict, doneCount + 1, totalStrokes)
                                }
                            } else {
                                mistakes++; rowMisses++; badFlash = drawnPts
                                statusMsg = if (rowMisses >= 3) {
                                    doneCount++; rowMisses = 0
                                    "Auto-revealed after 3 misses — keep going!"
                                } else StrokeGrader.verdictMessage(verdict, doneCount + 1, totalStrokes)
                                scope.launch {
                                    shakeOffset.snapTo(1f)
                                    shakeOffset.animateTo(-0.75f, tween(55))
                                    shakeOffset.animateTo(0.45f, tween(55))
                                    shakeOffset.animateTo(0f, tween(60))
                                }
                                scope.launch { delay(360); badFlash = emptyList() }
                            }
                        }
                        livePoints = emptyList()
                    },
                    onStrokeCancel = { livePoints = emptyList() },
                ),
        ) {
            val partIndices = glyph?.partIndices.orEmpty()
            key(glyph?.ch) {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(boardPadDp)
                        .drawWithCache {
                        val sc = size.width / 109f
                        val cachedPaths = glyph?.let { buildGlyphStrokePaths(it, sc) }.orEmpty()
                        val pathMeasure = PathMeasure()
                        val partialPath = Path()
                        val crossDash = PathEffect.dashPathEffect(floatArrayOf(3f * sc, 3f * sc))
                        val guideDash = PathEffect.dashPathEffect(floatArrayOf(2.4f * sc, 2.2f * sc))
                        val ghostStroke = Stroke(3.0f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val nextStroke = Stroke(2.8f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = guideDash)
                        val solidStroke = Stroke(3.2f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val liveStroke = Stroke(2.8f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val textPaint = android.graphics.Paint().apply {
                            color = android.graphics.Color.WHITE
                            textSize = 4.6f * sc
                            textAlign = android.graphics.Paint.Align.CENTER
                            isFakeBoldText = true
                            isAntiAlias = true
                        }
                        val strokes = glyph?.strokes.orEmpty()
                        onDrawBehind {
                            drawLine(p.borderSubtle, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 0.8f * sc, pathEffect = crossDash)
                            drawLine(p.borderSubtle, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 0.8f * sc, pathEffect = crossDash)

                            // Ghost outlines (exact cubic Bézier curves!)
                            cachedPaths.forEachIndexed { idx, path ->
                                val showGuide = when {
                                    idx < doneCount -> false
                                    mode == "blank" -> showHintStroke && idx == doneCount
                                    mode == "hint" -> showHintStroke && idx == doneCount
                                    else -> true
                                }
                                if (showGuide) {
                                    val isNext = idx == doneCount
                                    drawPath(
                                        path = path,
                                        color = if (isNext && mode != "watch") p.accent.copy(alpha = 0.72f) else p.textPrimary.copy(alpha = 0.20f),
                                        style = if (isNext && mode != "watch") nextStroke else ghostStroke,
                                    )
                                }
                            }

                            // Completed strokes (component-colored in Watch mode, crisp solid in practice!)
                            for (i in 0 until minOf(doneCount, cachedPaths.size)) {
                                val ci = partIndices.getOrElse(i) { i }
                                val col = if (mode == "watch") componentColors[ci % componentColors.size] else p.jade
                                drawPath(cachedPaths[i], color = col, style = solidStroke)
                            }

                            // Smooth PathMeasure arc-length animation for Watch mode!
                            if (animStrokeIdx in cachedPaths.indices) {
                                val full = cachedPaths[animStrokeIdx]
                                pathMeasure.setPath(full, forceClosed = false)
                                val len = pathMeasure.length
                                partialPath.reset()
                                if (len > 0f && pathMeasure.getSegment(0f, len * animProgress.value, partialPath, startWithMoveTo = true)) {
                                    val ci = partIndices.getOrElse(animStrokeIdx) { animStrokeIdx }
                                    val col = componentColors[ci % componentColors.size]
                                    drawPath(partialPath, color = col, style = solidStroke)
                                }
                            }

                            // Numbered start badges / directional start arrow in Trace & Hint modes
                            if (store.showStrokeNumbers) {
                                strokes.forEachIndexed { i, pts ->
                                    val showNum = mode == "watch" || i <= doneCount || (mode == "hint" && i == doneCount)
                                    if (showNum && (mode != "blank" || showHintStroke)) {
                                        val st = pts.first()
                                        val cx = st.x * sc; val cy = st.y * sc
                                        drawCircle(if (i == doneCount) p.hanko else p.bgElevated.copy(alpha = 0.92f), 3.6f * sc, Offset(cx, cy))
                                        drawContext.canvas.nativeCanvas.drawText("${i + 1}", cx, cy + 1.65f * sc, textPaint)
                                    }
                                }
                            } else if (doneCount in strokes.indices && animStrokeIdx < 0 && mode != "blank") {
                                drawStartArrowBadge(
                                    pts = strokes[doneCount],
                                    scale = sc,
                                    fillColor = p.accent,
                                    arrowColor = p.onAccent,
                                    radiusUnits = 3.6f,
                                )
                            }

                            // Smooth quadratic-Bézier user ink (pixel-exact under finger!)
                            if (badFlash.size >= 2) drawPath(buildSmoothInkPath(badFlash), color = p.hanko.copy(alpha = 0.8f), style = liveStroke)
                            if (livePoints.isNotEmpty()) drawPath(buildSmoothInkPath(livePoints), color = p.accent, style = liveStroke)
                        }
                    },
                )
            }
        }

        Text(statusMsg, fontFamily = NotoSansJp, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = p.sakura, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

        // Speed & Numbers pills
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            StatusPill("Speed ${String.format("%.2g", store.writeSpeed)}×", textColor = p.accent, onClick = { store.cycleWriteSpeed() })
            StatusPill(if (store.showStrokeNumbers) "Nums ON" else "Nums OFF", textColor = if (store.showStrokeNumbers) p.jade else p.textMuted, onClick = { store.toggleStrokeNums() })
            StatusPill("Clear", textColor = p.textSecondary, onClick = { doneCount = 0; rowMisses = 0 })
            if (drillMode.isNotEmpty()) {
                StatusPill("Show me", textColor = p.hanko, borderColor = p.hanko.copy(alpha = 0.55f)) {
                    drillItemShown = true
                    doneCount = totalStrokes
                    store.recordWriteSession(currentChar, 9, fromMemory = true)
                    onSpeak(currentChar)
                    statusMsg = "It was $currentChar — marked for review."
                    scope.launch { delay(900); advanceDrillItem(shown = true) }
                }
            }
        }

        // Thumb-Zone Playback Dock (52dp!)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TactileButton("‹", { val i = chars.indexOf(currentChar).coerceAtLeast(0); if (chars.isNotEmpty()) currentChar = chars[(i - 1 + chars.size) % chars.size] }, containerColor = p.bgElevated, contentColor = p.textPrimary, borderColor = p.borderSubtle, height = 52.dp, fontSize = 18)
            TactileButton("▶ Play", { playTrigger++ }, Modifier.weight(1f), p.accent, p.onAccent, height = 52.dp)
            TactileButton("Step", { if (doneCount < totalStrokes) { doneCount++; statusMsg = "Stroke $doneCount/$totalStrokes" } else doneCount = 0 }, containerColor = p.bgElevated, contentColor = p.textPrimary, borderColor = p.borderSubtle, height = 52.dp, fontSize = 12)
            TactileButton("Hint", { showHintStroke = true }, containerColor = p.bgElevated, contentColor = p.gold, borderColor = p.borderSubtle, height = 52.dp, fontSize = 12)
            TactileButton("›", { val i = chars.indexOf(currentChar).coerceAtLeast(0); if (chars.isNotEmpty()) currentChar = chars[(i + 1) % chars.size] }, containerColor = p.bgElevated, contentColor = p.textPrimary, borderColor = p.borderSubtle, height = 52.dp, fontSize = 18)
        }

        // 10-Char Blank Drill + Audio Slot Quiz
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TactileButton(
                text = "10-Char Drill",
                onClick = {
                    val picked = chars.shuffled().take(10).map { ch -> ch to (repo.kanjiMap[ch]?.meaning ?: repo.toRomaji(ch)) }
                    if (picked.isNotEmpty()) {
                        drillResults.clear(); drillItemMisses = 0; drillItemShown = false; showDrillSummary = false
                        drillMode = "blank"; drillQueue = picked; drillIdx = 0; drillSubIdx = 0
                        currentChar = picked[0].first; mode = "blank"; doneCount = 0
                    }
                },
                modifier = Modifier.weight(1f), containerColor = p.jade, contentColor = p.onAccent, height = 44.dp, fontSize = 12,
            )
            TactileButton(
                text = "Audio Slot Quiz",
                onClick = {
                    val picked = repo.buildAudioSlotWords(8)
                    if (picked.isNotEmpty()) {
                        drillResults.clear(); drillItemMisses = 0; drillItemShown = false; showDrillSummary = false
                        drillMode = "audio"; drillQueue = picked; drillIdx = 0; drillSubIdx = 0
                        currentChar = picked[0].first[0].toString(); mode = "blank"; doneCount = 0
                        onSpeak(picked[0].first)
                    }
                },
                modifier = Modifier.weight(1f), containerColor = p.hanko, contentColor = Color.White, height = 44.dp, fontSize = 12,
            )
        }

        if (kjInfo != null && kjInfo.hook.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("MNEMONIC HOOK", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.gold)
                Text(kjInfo.hook, fontFamily = NotoSansJp, fontSize = 13.5.sp, lineHeight = 18.sp, color = p.textSecondary)
            }
        }
        if (exampleWords.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("EXAMPLE WORDS", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent)
                exampleWords.forEach { w ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { onSpeak(w.surface) }, verticalAlignment = Alignment.CenterVertically) {
                        Text("${w.surface} (${w.reading})", fontFamily = NotoSerifJp, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = p.textPrimary, modifier = Modifier.weight(1f))
                        Text(w.gloss.take(26), fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
                    }
                }
            }
        }
    }

    if (showPicker) {
        CharacterPickerSheet(repo, store, group, currentChar, { group = it }, { currentChar = it; drillMode = ""; showPicker = false }, { showPicker = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterPickerSheet(
    repo: StudyRepository,
    store: ProgressStore,
    group: String,
    selected: String,
    onChangeGroup: (String) -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalStudioPalette.current
    var q by remember { mutableStateOf("") }
    var kanjiLevel by remember { mutableStateOf("all") }
    val hiraCount = remember(repo.loaded) { repo.strokeChars("hira").size }
    val kataCount = remember(repo.loaded) { repo.strokeChars("kata").size }
    val kanjiCount = remember(repo.loaded) { repo.strokeChars("kanji").size }
    val list = remember(group, kanjiLevel, q, repo.loaded) {
        repo.strokeChars(group, levelFilter = if (group == "kanji") kanjiLevel else "all").filter { ch ->
            val s = q.trim().lowercase()
            s.isEmpty() || ch.contains(s) || repo.toRomaji(ch).contains(s) || (repo.kanjiMap[ch]?.meaning?.lowercase()?.contains(s) == true)
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.bgElevated, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp).navigationBarsPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SegmentedPills(listOf("hira" to "Hira ($hiraCount)", "kata" to "Kata ($kataCount)", "kanji" to "Kanji ($kanjiCount)"), group, onChangeGroup)
            if (group == "kanji") {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("all" to "All", "N5" to "N5", "N4" to "N4", "N3" to "N3", "BAJAP101" to "Extra").forEach { (id, lbl) ->
                        val act = kanjiLevel == id
                        val cnt = repo.strokeChars("kanji", id).size
                        if (id == "all" || cnt > 0) {
                            StatusPill(
                                label = "$lbl ($cnt)",
                                textColor = if (act) p.onAccent else p.textSecondary,
                                bgColor = if (act) p.accent else p.bgCard,
                                borderColor = if (act) p.accent else p.borderSubtle,
                                onClick = { kanjiLevel = id },
                            )
                        }
                    }
                }
            }
            OutlinedTextField(value = q, onValueChange = { q = it }, leadingIcon = { Icon(Icons.Rounded.Search, null, tint = p.textMuted) }, placeholder = { Text("Filter character or meaning…", fontSize = 13.5.sp, color = p.textMuted) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
            LazyVerticalGrid(columns = GridCells.Fixed(5), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(list) { ch ->
                    val isSel = ch == selected
                    val wb = store.writeBoxMap[ch]
                    val box = wb?.box ?: 0
                    val isMastered = box >= 3 || (wb?.cleans ?: 0) >= 3
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .background(when { isSel -> p.sakura.copy(alpha = 0.24f); isMastered -> p.jade.copy(alpha = 0.24f); box == 2 -> p.accent.copy(alpha = 0.20f); box == 1 -> p.gold.copy(alpha = 0.16f); else -> p.bgCard })
                            .border(if (isSel) 1.5.dp else 1.dp, if (isSel) p.sakura else if (isMastered) p.jade else if (box == 2) p.accent.copy(alpha = 0.5f) else if (box == 1) p.gold.copy(alpha = 0.5f) else p.borderSubtle, RoundedCornerShape(12.dp))
                            .clickable { onPick(ch) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, color = if (isSel) p.sakura else p.textPrimary)
                        if (isMastered) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(6.dp).clip(CircleShape).background(p.jade))
                    }
                }
            }
        }
    }
}
