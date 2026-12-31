package com.nihongosky.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.JapaneseIme
import com.nihongosky.studio.data.ProgressStore
import com.nihongosky.studio.data.SentenceBuildQuestion
import com.nihongosky.studio.data.StudyRepository
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp
import com.nihongosky.studio.ui.StatusPill
import com.nihongosky.studio.ui.TactileButton
import kotlinx.coroutines.delay

@Composable
fun PracticeScreen(
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onSpeakRate: (String, Float) -> Unit = { txt, _ -> onSpeak(txt) },
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    var mode by remember { mutableStateOf("cloze") }
    var level by remember { mutableIntStateOf(1) } // 1=Easy, 2=Med, 3=Hard
    val tapSpeak: (String) -> Unit = { txt -> if (store.soundOnTap) onSpeak(txt) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Practice Controls (always visible, never scrolled away!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("cloze" to "Particles", "build" to "Sentence", "listen" to "Listen", "match" to "Match", "type" to "Typing IME").forEach { (id, lbl) ->
                val act = mode == id
                StatusPill(lbl, if (act) p.onAccent else p.textSecondary, if (act) p.accent else p.bgCard, if (act) p.accent else p.borderSubtle) { mode = id }
            }
            StatusPill(when (level) { 1 -> "Easy"; 2 -> "Med"; else -> "Hard" }, textColor = p.gold) { level = (level % 3) + 1 }
            StatusPill(
                label = if (store.soundOnTap) "Sound ON" else "Sound OFF",
                textColor = if (store.soundOnTap) p.jade else p.textMuted,
                borderColor = if (store.soundOnTap) p.jade.copy(alpha = 0.5f) else p.borderSubtle,
            ) { store.toggleSoundOnTap() }
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (mode) {
                "cloze" -> ParticleClozeSection(repo, store, onSpeak, tapSpeak, onToast)
                "build" -> SentenceBuilderSection(repo, store, level, onSpeak, tapSpeak, onToast)
                "listen" -> ListeningSection(repo, store, level, onSpeak, onSpeakRate, onToast)
                "match" -> MatchPairsSection(repo, store, tapSpeak, onToast)
                else -> TypingImeSection(repo, store, onSpeak, onToast)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParticleClozeSection(
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    tapSpeak: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    val haptics = LocalHapticFeedback.current
    var roundKey by remember { mutableIntStateOf(0) }
    val questions = remember(roundKey, repo.loaded) { repo.buildParticleQuestions(10, store.missedClozeJps.keys.toList()) }
    var idx by remember(roundKey) { mutableIntStateOf(0) }
    var chosen by remember(roundKey, idx) { mutableStateOf<String?>(null) }
    var streak by remember(roundKey) { mutableIntStateOf(0) }
    val q = questions.getOrNull(idx) ?: return

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(22.dp)).clickable { onSpeak(q.fullJp) }.padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusPill("Q ${idx + 1}/${questions.size} · ${streak}-STREAK", textColor = p.gold, bgColor = p.bgCard)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                if (q.before.isNotEmpty()) Text(q.before, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 23.sp, color = p.textPrimary)
                val slotCol = when { chosen == null -> p.accent; chosen == q.answer -> p.jade; else -> p.hanko }
                Box(Modifier.defaultMinSize(46.dp, 40.dp).clip(RoundedCornerShape(12.dp)).background(slotCol.copy(alpha = 0.2f)).border(2.dp, slotCol, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                    Text(if (chosen == null) "？" else q.answer, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = slotCol)
                }
                if (q.after.isNotEmpty()) Text(q.after, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 23.sp, color = p.textPrimary)
            }
            if (q.translation.isNotEmpty()) Text("“${q.translation}”", fontFamily = NotoSansJp, fontSize = 14.5.sp, color = p.textSecondary, textAlign = TextAlign.Center)
            if (chosen != null && q.ro.isNotEmpty()) {
                Text(q.ro, fontFamily = NotoSerifJp, fontStyle = FontStyle.Italic, fontSize = 13.5.sp, color = p.jade, textAlign = TextAlign.Center)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            q.options.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { opt ->
                        val isRight = opt == q.answer; val isPicked = chosen == opt
                        Column(
                            modifier = Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(16.dp))
                                .background(when { chosen == null -> p.bgElevated; isRight -> p.jade.copy(alpha = 0.22f); isPicked -> p.hanko.copy(alpha = 0.2f); else -> p.bgCard })
                                .border(if (chosen != null && isRight) 2.dp else 1.dp, when { chosen == null -> p.borderStrong; isRight -> p.jade; isPicked -> p.hanko; else -> p.borderSubtle }, RoundedCornerShape(16.dp))
                                .clickable(enabled = chosen == null) {
                                    chosen = opt
                                    val ok = opt == q.answer
                                    store.recordParticle(q.answer, ok, q.fullJp)
                                    if (ok) { streak++; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) } else streak = 0
                                    tapSpeak(q.fullJp)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(opt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = if (chosen != null && isRight) p.jade else p.textPrimary)
                            if (chosen != null && isRight) Text("Correct!", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.jade)
                        }
                    }
                }
            }
        }

        if (chosen != null) {
            val acc = store.particleAccuracy(q.answer)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.accent.copy(alpha = 0.12f)).border(1.dp, p.accent.copy(alpha = 0.42f), RoundedCornerShape(14.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (acc >= 0) "WHY ${q.answer}? ($acc% ACCURACY)" else "WHY ${q.answer}?", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent)
                Text(q.explanation, fontFamily = NotoSansJp, fontSize = 13.5.sp, lineHeight = 17.sp, color = p.textPrimary)
            }
        }

        // All 10 core particle accuracy bars (color-coded <60% / <85% / 85%+)
        val allParticles = repo.particles.ifEmpty { listOf("は", "が", "を", "に", "で", "へ", "も", "と", "の", "か") }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val weakest = allParticles.filter { store.particleAccuracy(it) >= 0 }.minByOrNull { store.particleAccuracy(it) }
            Text(if (weakest != null) "ACCURACY BY PARTICLE · WEAKEST: $weakest" else "ACCURACY BY PARTICLE", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.textMuted)
            allParticles.chunked(5).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { pt ->
                        val a = store.particleAccuracy(pt)
                        val col = when { a < 0 -> p.textMuted; a < 60 -> p.hanko; a < 85 -> p.gold; else -> p.jade }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("$pt ${if (a < 0) "–" else "$a%"}", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = col)
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)).background(p.bgSoft)) {
                                if (a >= 0) Box(Modifier.fillMaxWidth(a / 100f).fillMaxHeight().background(col))
                            }
                        }
                    }
                }
            }
        }

        TactileButton(
            text = if (idx + 1 >= questions.size) "New Round →" else "Next Question →",
            onClick = {
                if (idx + 1 >= questions.size) {
                    store.syncWeakFromMistakes(repo)
                    roundKey++
                    onToast("Round complete!")
                } else idx++
            },
            modifier = Modifier.fillMaxWidth(),
            containerColor = p.accent,
            contentColor = p.onAccent,
            height = 52.dp,
            enabled = chosen != null,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SentenceBuilderSection(
    repo: StudyRepository,
    store: ProgressStore,
    level: Int,
    onSpeak: (String) -> Unit,
    tapSpeak: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    var round by remember(level) { mutableIntStateOf(0) }
    val initial = remember(round, level, repo.loaded) { repo.buildSentenceQuestions(level, 8, store.missedClozeJps.keys) }
    var queue by remember(initial) { mutableStateOf(initial) }
    val retries = remember(initial) { mutableStateListOf<SentenceBuildQuestion>() }
    var idx by remember(initial) { mutableIntStateOf(0) }
    // Defaults match jplay.js: Easy = romaji ON, Med/Hard = romaji OFF (toggleable mid-round!)
    var showRo by remember(level) { mutableStateOf(level == 1) }
    val pickedIdx = remember(idx, queue) { mutableStateListOf<Int>() }
    var checked by remember(idx, queue) { mutableStateOf<Boolean?>(null) }

    val q = queue.getOrNull(idx) ?: return

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusPill("SENTENCE ${idx + 1}/${queue.size}", textColor = p.gold)
            Spacer(Modifier.weight(1f))
            StatusPill(
                label = if (showRo) "Romaji ON" else "Romaji OFF",
                textColor = if (showRo) p.jade else p.textMuted,
                borderColor = if (showRo) p.jade.copy(alpha = 0.5f) else p.borderSubtle,
            ) { showRo = !showRo }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(18.dp)).clickable { onSpeak(q.fullJp) }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("TRANSLATE INTO JAPANESE", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.sakura)
            Text(q.en, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = p.textPrimary)
            if (showRo && q.ro.isNotEmpty() && checked != null) Text(q.ro, fontFamily = NotoSerifJp, fontStyle = FontStyle.Italic, fontSize = 13.sp, color = p.jade)
        }
        // Assembled answer strip
        FlowRow(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 68.dp).clip(RoundedCornerShape(16.dp)).background(p.bgCard)
                .border(1.5.dp, when (checked) { true -> p.jade; false -> p.hanko; else -> p.borderStrong }, RoundedCornerShape(16.dp)).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (pickedIdx.isEmpty()) Text("Tap chunks below to assemble…", fontFamily = NotoSansJp, fontSize = 13.5.sp, color = p.textMuted)
            pickedIdx.forEach { bIdx ->
                val ch = q.bankChunks[bIdx]
                val ro = q.chunkRomaji[ch].orEmpty()
                Column(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(p.accent.copy(alpha = 0.2f)).border(1.dp, p.accent, RoundedCornerShape(10.dp)).clickable(enabled = checked == null) { pickedIdx.remove(bIdx) }.padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = p.textPrimary)
                    if (showRo && ro.isNotEmpty()) Text(ro, fontFamily = NotoSansJp, fontSize = 10.sp, color = p.textSecondary)
                }
            }
        }
        // Chunk bank (with per-chunk romaji helper + decoys!)
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            q.bankChunks.forEachIndexed { bIdx, chunk ->
                val used = pickedIdx.contains(bIdx)
                val ro = q.chunkRomaji[chunk].orEmpty()
                Column(
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (used) p.bgSoft else p.bgElevated).border(1.dp, if (used) p.borderSubtle else p.borderStrong, RoundedCornerShape(12.dp))
                        .clickable(enabled = !used && checked == null) { pickedIdx.add(bIdx); if (level < 3) tapSpeak(chunk) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(chunk, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if (used) p.textMuted else p.textPrimary)
                    if (showRo && ro.isNotEmpty()) Text(ro, fontFamily = NotoSansJp, fontSize = 10.5.sp, color = if (used) p.textMuted.copy(alpha = 0.5f) else p.jade)
                }
            }
        }
        if (checked == false) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.hanko.copy(alpha = 0.12f)).border(1.dp, p.hanko.copy(alpha = 0.45f), RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Answer: ${q.targetChunks.joinToString("")}", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = p.jade)
                if (q.ro.isNotEmpty()) Text(q.ro, fontFamily = NotoSerifJp, fontStyle = FontStyle.Italic, fontSize = 13.sp, color = p.textSecondary)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (checked == null) {
                TactileButton("← Undo", { if (pickedIdx.isNotEmpty()) pickedIdx.removeAt(pickedIdx.lastIndex) }, containerColor = p.bgCard, contentColor = p.textSecondary, borderColor = p.borderSubtle, height = 50.dp)
                TactileButton("Check →", {
                    val built = pickedIdx.joinToString("") { q.bankChunks[it] }
                    val target = q.targetChunks.joinToString("")
                    val ok = built == target
                    checked = ok
                    if (!ok) retries.add(q)
                    store.recordModeActivity("drills", if (ok) 14 else 2, 1, isProduction = true)
                    onSpeak(q.fullJp)
                }, Modifier.weight(1f), p.accent, p.onAccent, height = 50.dp, enabled = pickedIdx.size >= 2)
            } else {
                TactileButton("Next →", {
                    if (idx + 1 < queue.size) idx++
                    else if (retries.isNotEmpty()) { queue = retries.toList(); retries.clear(); idx = 0; onToast("Retry round!") }
                    else { round++; onToast("Sentence round done!") }
                }, Modifier.fillMaxWidth(), if (checked == true) p.jade else p.accent, p.onAccent, height = 50.dp)
            }
        }
    }
}

@Composable
private fun ListeningSection(
    repo: StudyRepository,
    store: ProgressStore,
    level: Int,
    onSpeak: (String) -> Unit,
    onSpeakRate: (String, Float) -> Unit,
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    var round by remember(level) { mutableIntStateOf(0) }
    val questions = remember(round, level, repo.loaded) { repo.buildListeningQuestions(level, store.weakWords.keys) }
    var idx by remember(questions) { mutableIntStateOf(0) }
    var showRo by remember(level) { mutableStateOf(level == 1) }
    var slowMode by remember(level) { mutableStateOf(level == 1) }
    var picked by remember(questions, idx) { mutableStateOf<String?>(null) }
    var dictation by remember(questions, idx) { mutableStateOf("") }
    var dictDone by remember(questions, idx) { mutableStateOf<Boolean?>(null) }

    val q = questions.getOrNull(idx) ?: return
    val speakText = if (q.kind == "spick") q.answer else q.reading
    val playAudio: () -> Unit = { if (slowMode) onSpeakRate(speakText, 0.6f) else onSpeak(speakText) }
    LaunchedEffect(questions, idx) { playAudio() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (q.kind != "wtype") {
                StatusPill(
                    label = if (showRo) "Romaji ON" else "Romaji OFF",
                    textColor = if (showRo) p.jade else p.textMuted,
                    borderColor = if (showRo) p.jade.copy(alpha = 0.5f) else p.borderSubtle,
                ) { showRo = !showRo }
            }
            StatusPill(
                label = if (slowMode) "Slow 0.6× ON" else "Slow 0.6×",
                textColor = if (slowMode) p.gold else p.accent,
                borderColor = (if (slowMode) p.gold else p.accent).copy(alpha = 0.5f),
            ) { slowMode = !slowMode; if (slowMode) onSpeakRate(speakText, 0.6f) }
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(22.dp)).clickable { playAudio() }.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val tag = when (q.kind) { "wtype" -> "DICTATION"; "spick" -> "SENTENCE LISTEN"; else -> "WORD LISTEN" }
            StatusPill("$tag ${idx + 1}/${questions.size}", textColor = p.sakura, bgColor = p.bgCard)
            val answered = picked != null || dictDone != null
            Text(
                text = if (!answered) "音" else q.answer,
                fontFamily = NotoSerifJp,
                fontWeight = FontWeight.Bold,
                fontSize = if (!answered) 54.sp else if (q.kind == "spick") 22.sp else 40.sp,
                color = if (answered) p.jade else p.accent,
                textAlign = TextAlign.Center,
            )
            Text(
                text = when {
                    !answered -> "Tap card to replay audio"
                    q.kind == "spick" -> q.gloss
                    q.answer != q.reading -> "${q.reading} · ${q.gloss}"
                    else -> q.gloss
                },
                fontFamily = NotoSansJp,
                fontSize = 14.sp,
                color = p.textSecondary,
                textAlign = TextAlign.Center,
            )
        }

        if (q.kind == "wtype") {
            val liveKana = JapaneseIme.convertRomajiToHiragana(dictation, repo.romajiToHira, repo.imePunct, flushTrailingN = true)
            OutlinedTextField(
                value = dictation,
                onValueChange = { dictation = it },
                placeholder = { Text("Type romaji (e.g. gakkou)…", fontSize = 13.5.sp, color = p.textMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (dictation.isNotBlank()) {
                Text("Kana: $liveKana", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = p.sakura)
            }
            if (dictDone == null) {
                TactileButton("Check Dictation", {
                    val clean = liveKana.trim()
                    val ok = clean == q.reading || dictation.trim() == q.reading || dictation.trim() == q.answer
                    dictDone = ok
                    store.recordTyping(ok, q.answer, mode = "listen")
                }, Modifier.fillMaxWidth(), p.accent, p.onAccent, height = 50.dp, enabled = dictation.isNotBlank())
            } else {
                Text(if (dictDone == true) "Spot on!" else "Expected: ${q.reading} (${q.answer})", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = if (dictDone == true) p.jade else p.hanko)
                TactileButton("Next →", { if (idx + 1 >= questions.size) { round++; onToast("Listening round done!") } else idx++ }, Modifier.fillMaxWidth(), p.accent, p.onAccent, height = 50.dp)
            }
        } else {
            val isSent = q.kind == "spick"
            q.options.forEach { opt ->
                val isRight = opt == q.answer
                val ro = q.optRomaji[opt].orEmpty()
                Column(
                    Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(RoundedCornerShape(14.dp))
                        .background(when { picked == null -> p.bgElevated; isRight -> p.jade.copy(alpha = 0.22f); picked == opt -> p.hanko.copy(alpha = 0.2f); else -> p.bgCard })
                        .border(if (picked != null && isRight) 2.dp else 1.dp, if (picked != null && isRight) p.jade else if (picked == opt) p.hanko else p.borderSubtle, RoundedCornerShape(14.dp))
                        .clickable(enabled = picked == null) {
                            picked = opt
                            val ok = opt == q.answer
                            if (!ok && q.kind == "wpick" && store.autoFlagWeak) store.flagWeak(q.answer)
                            store.recordModeActivity("drills", if (ok) 10 else 2, 1, isProduction = false)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(opt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = if (isSent) 15.sp else 18.sp, color = if (picked != null && isRight) p.jade else p.textPrimary)
                    if (showRo && ro.isNotEmpty()) Text(ro, fontFamily = NotoSansJp, fontStyle = FontStyle.Italic, fontSize = 11.5.sp, color = p.jade)
                }
            }
            if (picked != null) TactileButton("Next →", { if (idx + 1 >= questions.size) { round++; onToast("Listening round done!") } else idx++ }, Modifier.fillMaxWidth(), p.accent, p.onAccent, height = 50.dp)
        }
    }
}

@Composable
private fun MatchPairsSection(
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    var kind by remember { mutableStateOf("words") } // words | kanji | kana
    var seed by remember(kind) { mutableIntStateOf(0) }
    val pairs = remember(seed, kind, repo.loaded) {
        when (kind) {
            "kanji" -> repo.orderedKanji.shuffled().take(6).map { Triple(it.ch, it.ch, it.meaning.split(";", ",").first().trim()) }
            "kana" -> {
                val hiraPool = repo.matchKanaPool.ifEmpty { repo.flatKana("hira", includeDakuten = true) }
                hiraPool.shuffled().take(6).map { h ->
                    val k = h.map { c -> if (c.code in 0x3041..0x3096) (c.code + 0x60).toChar() else c }.joinToString("")
                    Triple(h, h, k)
                }
            }
            else -> repo.wordCards.shuffled().take(6).map { Triple(it.id, it.front, it.gloss.split(";", ",").first().trim()) }
        }
    }
    val left = remember(pairs) { pairs.map { it.first to it.second }.shuffled() }
    val right = remember(pairs) { pairs.map { it.first to it.third }.shuffled() }
    var selLeft by remember(seed, kind) { mutableStateOf<String?>(null) }
    val matched = remember(seed, kind) { mutableStateListOf<String>() }
    val missCount = remember(seed, kind) { mutableStateMapOf<String, Int>() }
    var elapsedSec by remember(seed, kind) { mutableIntStateOf(0) }

    LaunchedEffect(seed, kind, matched.size) {
        while (matched.size < pairs.size) {
            delay(1000)
            elapsedSec++
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("words" to "Words", "kanji" to "Kanji", "kana" to "あ↔ア").forEach { (id, lbl) ->
                val act = kind == id
                StatusPill(lbl, if (act) p.onAccent else p.textSecondary, if (act) p.accent else p.bgCard, if (act) p.accent else p.borderSubtle) { kind = id }
            }
            Spacer(Modifier.weight(1f))
            StatusPill("⏱ ${elapsedSec}s" + if (store.bestMatchSec > 0) " · best ${store.bestMatchSec}s" else "", textColor = p.gold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                left.forEach { (id, txt) ->
                    val done = matched.contains(id); val sel = selLeft == id
                    Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp)).background(if (done) p.jade.copy(alpha = 0.16f) else if (sel) p.accent.copy(alpha = 0.22f) else p.bgElevated).border(1.5.dp, if (done) p.jade else if (sel) p.accent else p.borderSubtle, RoundedCornerShape(14.dp)).clickable(enabled = !done) { selLeft = id; onSpeak(txt) }, contentAlignment = Alignment.Center) {
                        Text(txt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (done) p.jade else p.textPrimary)
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                right.forEach { (id, txt) ->
                    val done = matched.contains(id)
                    Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp)).background(if (done) p.jade.copy(alpha = 0.16f) else p.bgElevated).border(1.dp, if (done) p.jade else p.borderSubtle, RoundedCornerShape(14.dp)).clickable(enabled = !done && selLeft != null) {
                        if (selLeft == id) {
                            matched.add(id)
                            if (matched.size == pairs.size) { store.recordMatchTime(elapsedSec); onToast("Matched all 6 in ${elapsedSec}s!") }
                        } else {
                            val key = selLeft!!
                            val mc = (missCount[key] ?: 0) + 1
                            missCount[key] = mc
                            if (mc >= 2 && store.autoFlagWeak) store.flagWeak(key.removePrefix("w:").substringBefore("|"))
                        }
                        selLeft = null
                    }.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                        Text(txt, fontFamily = if (kind == "kana") NotoSerifJp else NotoSansJp, fontWeight = FontWeight.Bold, fontSize = if (kind == "kana") 20.sp else 13.5.sp, color = if (done) p.jade else p.textPrimary, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        TactileButton("New 6-Pair Board", { seed++ }, Modifier.fillMaxWidth(), if (matched.size == pairs.size) p.accent else p.bgCard, if (matched.size == pairs.size) p.onAccent else p.textPrimary, p.borderSubtle)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypingImeSection(
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    var typeMode by remember { mutableStateOf("reading") } // reading | kana | kanji
    var round by remember(typeMode) { mutableIntStateOf(0) }
    val questions = remember(typeMode, round, repo.loaded) { repo.buildTypingQuestions(typeMode, store.weakWords.keys, 10) }
    var idx by remember(questions) { mutableIntStateOf(0) }
    var input by remember(questions, idx) { mutableStateOf("") }
    var verdict by remember(questions, idx) { mutableStateOf<Boolean?>(null) }

    val q = questions.getOrNull(idx) ?: return
    val liveKana = JapaneseIme.convertRomajiToHiragana(input, repo.romajiToHira, repo.imePunct, flushTrailingN = true)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("reading" to "Reading", "kana" to "Kana", "kanji" to "Kanji IME").forEach { (id, lbl) ->
                val act = typeMode == id
                StatusPill(lbl, if (act) p.onAccent else p.textSecondary, if (act) p.sakura else p.bgCard, if (act) p.sakura else p.borderSubtle) { typeMode = id }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(20.dp)).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusPill("TYPING ${idx + 1}/${questions.size}", textColor = p.gold, bgColor = p.bgCard)
            Text(q.prompt, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = if (typeMode == "reading") 38.sp else 22.sp, color = p.textPrimary, textAlign = TextAlign.Center)
            Text(q.subPrompt, fontFamily = NotoSansJp, fontSize = 13.5.sp, color = p.textSecondary)
        }
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text("Type romaji (live → hiragana)…", fontSize = 14.5.sp, color = p.textMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        if (input.isNotBlank()) {
            Text("Kana preview:  $liveKana", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = p.sakura)
        }
        if (typeMode == "kanji" && (liveKana == q.expectedReading || input.trim() == q.expectedReading) && verdict == null) {
            Text("PICK WRITTEN FORM CANDIDATE:", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                q.candidates.forEach { cand ->
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(p.bgElevated).border(1.dp, p.accent, RoundedCornerShape(12.dp)).clickable {
                        val ok = cand == q.expectedSurface
                        verdict = ok; store.recordTyping(ok, q.expectedSurface, mode = "kanji"); onSpeak(q.expectedSurface)
                    }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(cand, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = p.textPrimary)
                    }
                }
            }
        }
        if (verdict != null) {
            Text(if (verdict == true) "Correct! ${q.expectedSurface} (${q.expectedReading})" else "Expected: ${q.expectedSurface} (${q.expectedReading})", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = if (verdict == true) p.jade else p.hanko)
            TactileButton("Next →", { if (idx + 1 >= questions.size) { round++; onToast("Typing round complete!") } else idx++ }, Modifier.fillMaxWidth(), p.accent, p.onAccent, height = 50.dp)
        } else if (typeMode != "kanji") {
            TactileButton("Check →", {
                val ok = liveKana.trim() == q.expectedReading || input.trim() == q.expectedReading || input.trim() == q.expectedSurface
                verdict = ok; store.recordTyping(ok, q.expectedSurface, mode = typeMode); onSpeak(q.expectedSurface)
            }, Modifier.fillMaxWidth(), p.accent, p.onAccent, height = 50.dp, enabled = input.isNotBlank())
        } else if (input.isNotBlank() && liveKana != q.expectedReading) {
            TactileButton("Check Reading →", {
                verdict = false
                store.recordTyping(false, q.expectedSurface, mode = "kanji")
                onSpeak(q.expectedSurface)
            }, Modifier.fillMaxWidth(), p.bgCard, p.textSecondary, p.borderSubtle, height = 46.dp)
        }

        // Per-mode accuracy bars matching jtype.js!
        val modes = listOf("reading" to "Reading", "kana" to "Kana", "kanji" to "Kanji IME")
        if (modes.any { store.typeModeAccuracy(it.first) >= 0 }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("ACCURACY BY MODE", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.textMuted)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    modes.forEach { (id, lbl) ->
                        val a = store.typeModeAccuracy(id)
                        val col = when { a < 0 -> p.textMuted; a < 60 -> p.hanko; a < 85 -> p.gold; else -> p.jade }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("$lbl ${if (a < 0) "–" else "$a%"}", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = col)
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)).background(p.bgSoft)) {
                                if (a >= 0) Box(Modifier.fillMaxWidth(a / 100f).fillMaxHeight().background(col))
                            }
                        }
                    }
                }
            }
        }
    }
}
