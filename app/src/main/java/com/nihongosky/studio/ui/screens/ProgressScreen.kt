package com.nihongosky.studio.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.*
import com.nihongosky.studio.theme.AllStudioPalettes
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp
import com.nihongosky.studio.ui.InteractiveJapaneseText
import com.nihongosky.studio.ui.StatusPill
import com.nihongosky.studio.ui.TactileButton
import kotlinx.coroutines.delay

@Composable
fun TrialsHubView(
    repo: StudyRepository,
    store: ProgressStore,
    selectedWord: String?,
    onSpeak: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
    onToast: (String) -> Unit,
    onFullScreenChanged: (Boolean) -> Unit,
) {
    val p = LocalStudioPalette.current
    var tab by remember { mutableStateOf("quiz") }
    var activeQuiz by remember { mutableStateOf<Triple<String, List<McqItem>, Int>?>(null) }

    LaunchedEffect(activeQuiz != null) { onFullScreenChanged(activeQuiz != null) }
    DisposableEffect(Unit) { onDispose { onFullScreenChanged(false) } }

    // Push Timed/Practice Quiz into a dedicated FULL-SCREEN window!
    val qz = activeQuiz
    if (qz != null) {
        BackHandler { activeQuiz = null }
        TimedQuizFullScreen(
            title = qz.first,
            questions = qz.second,
            minutes = qz.third,
            repo = repo,
            store = store,
            selectedWord = selectedWord,
            onSpeak = onSpeak,
            onOpenPopup = onOpenPopup,
            onClose = { activeQuiz = null },
            onComplete = { s, t ->
                activeQuiz = null
                onToast("${qz.first}: $s / $t")
            },
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("quiz" to "Quiz (${repo.mcqs.size})", "mock" to "Mocks (${repo.mockExams.size})", "ex" to "Exercises (${repo.exercises.size})", "papers" to "Papers (${repo.paperQuestions.size})", "weak" to "Weak (${store.weakWords.size})").forEach { (id, lbl) ->
                val act = tab == id
                StatusPill(lbl, if (act) p.onAccent else p.textSecondary, if (act) p.sakura else p.bgCard, if (act) p.sakura else p.borderSubtle) { tab = id }
            }
        }

        when (tab) {
            "quiz" -> {
                var count by remember { mutableIntStateOf(10) }
                var timed by remember { mutableStateOf(false) }
                var topic by remember { mutableStateOf("All") }
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("CUSTOM QUIZ ENGINE", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.gold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(5, 10, 20, 40).forEach { c ->
                                    StatusPill("$c Q", if (count == c) p.onAccent else p.textSecondary, if (count == c) p.accent else p.bgElevated) { count = c }
                                }
                                Spacer(Modifier.weight(1f))
                                StatusPill(if (timed) "Timed Exam" else "Practice", textColor = if (timed) p.hanko else p.jade) { timed = !timed }
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                (listOf("All") + repo.mcqTopics).forEach { t ->
                                    StatusPill(t, if (topic == t) p.onAccent else p.textMuted, if (topic == t) p.sakura else p.bgElevated) { topic = t }
                                }
                            }
                            TactileButton(
                                text = "Launch ${if (timed) "Timed Exam" else "Practice"} ($count Q) →",
                                onClick = {
                                    val pool = repo.mcqs.filter { topic == "All" || it.topic == topic }.shuffled().take(count)
                                    if (pool.isNotEmpty()) activeQuiz = Triple(if (topic == "All") "Mixed Trial" else topic, pool, if (timed) maxOf(5, count) else 0)
                                },
                                modifier = Modifier.fillMaxWidth(), containerColor = p.accent, contentColor = p.onAccent,
                            )
                        }
                    }
                }
            }
            "mock" -> LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(repo.mockExams) { mock ->
                    TrialCardRow(mock.title, "${mock.durationMin} min · ${mock.questionIds.size} Q · ${mock.subtitle}", p.sakura) {
                        val map = repo.mcqs.associateBy { it.id }
                        val qs = mock.questionIds.mapNotNull { map[it] }.ifEmpty { repo.mcqs.shuffled().take(20) }
                        activeQuiz = Triple(mock.title, qs, mock.durationMin)
                    }
                }
            }
            "ex" -> {
                var filter by remember { mutableStateOf("all") }
                var expanded by remember { mutableStateOf<String?>(null) }
                val list = repo.exercises.filter {
                    when (filter) { "saved" -> store.bookmarkedItems[it.id] == true; "todo" -> store.doneItems[it.id] != true; else -> true }
                }
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("all" to "All", "saved" to "★ Saved", "todo" to "○ Todo").forEach { (id, lbl) ->
                                StatusPill(lbl, if (filter == id) p.onAccent else p.textSecondary, if (filter == id) p.accent else p.bgCard) { filter = id }
                            }
                        }
                    }
                    items(list) { ex ->
                        ExerciseAccordion(ex.id, "${ex.set} · ${ex.difficulty.uppercase()}", ex.label, ex.questionBlocks, ex.hint, ex.solutionBlocks, expanded == ex.id, repo, store, selectedWord, onSpeak, onOpenPopup) { expanded = if (expanded == ex.id) null else ex.id }
                    }
                }
            }
            "papers" -> {
                var examFilter by remember { mutableStateOf("All") }
                var modFilter by remember { mutableStateOf("All") }
                var expanded by remember { mutableStateOf<String?>(null) }
                val exams = listOf("All") + repo.paperQuestions.map { it.exam }.filter { it.isNotEmpty() }.distinct()
                val mods = listOf("All") + repo.paperModules
                val list = repo.paperQuestions.filter { (examFilter == "All" || it.exam == examFilter) && (modFilter == "All" || it.module == modFilter) }
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            exams.forEach { e -> StatusPill(e, if (examFilter == e) p.onAccent else p.textSecondary, if (examFilter == e) p.hanko else p.bgCard) { examFilter = e } }
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            mods.forEach { m -> StatusPill(m.take(10), if (modFilter == m) p.onAccent else p.textMuted, if (modFilter == m) p.accent else p.bgCard) { modFilter = m } }
                        }
                    }
                    items(list) { pq ->
                        ExerciseAccordion(pq.id, "${pq.exam} · ${pq.module} · ${pq.marks}M", pq.label, pq.questionBlocks, "", pq.solutionBlocks, expanded == pq.id, repo, store, selectedWord, onSpeak, onOpenPopup) { expanded = if (expanded == pq.id) null else pq.id }
                    }
                }
            }
            else -> {
                val _v = store.version
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto-flag Weak items", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.textPrimary, modifier = Modifier.weight(1f))
                            Switch(checked = store.autoFlagWeak, onCheckedChange = { store.toggleAutoWeak() })
                        }
                    }
                    if (store.weakWords.isEmpty()) {
                        item { Text("No weak spots waiting right now!", fontFamily = NotoSansJp, fontSize = 14.5.sp, color = p.jade, modifier = Modifier.padding(16.dp)) }
                    } else {
                        items(store.weakWords.entries.sortedByDescending { it.value }) { (w, cnt) ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.bgElevated).clickable { onSpeak(w); onOpenPopup(w) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(w, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = p.sakura, modifier = Modifier.weight(1f))
                                StatusPill("×$cnt", textColor = p.warn)
                                Spacer(Modifier.width(8.dp))
                                StatusPill("Clear", textColor = p.jade) { store.clearWeak(w) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseAccordion(
    id: String,
    meta: String,
    title: String,
    qBlocks: List<DocBlock>,
    hint: String,
    solBlocks: List<DocBlock>,
    open: Boolean,
    repo: StudyRepository,
    store: ProgressStore,
    selectedWord: String?,
    onSpeak: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
    onToggle: () -> Unit,
) {
    val p = LocalStudioPalette.current
    var showHint by remember(id) { mutableStateOf(false) }
    var showSol by remember(id) { mutableStateOf(false) }
    var note by remember(id) { mutableStateOf(store.notesMap[id] ?: "") }
    val isDone = store.doneItems[id] == true
    val isFav = store.bookmarkedItems[id] == true

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, if (isDone) p.jade.copy(alpha = 0.55f) else p.borderSubtle, RoundedCornerShape(14.dp)).clickable(onClick = onToggle).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(meta, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.sakura)
                Text(title, fontFamily = NotoSerifJp, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = p.textPrimary)
            }
            Text(if (isFav) "★" else "☆", color = if (isFav) p.gold else p.textMuted, fontSize = 18.sp, modifier = Modifier.clickable { store.toggleBookmark(id) }.padding(horizontal = 6.dp))
            Text(if (isDone) "✓" else "○", color = if (isDone) p.jade else p.textMuted, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { store.toggleDone(id) }.padding(horizontal = 4.dp))
        }
        if (open) {
            qBlocks.forEach { RenderDocBlock(it, repo, store, selectedWord, onSpeak, onOpenPopup) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hint.isNotEmpty()) StatusPill(if (showHint) "Hide Hint" else "Hint", textColor = p.gold) { showHint = !showHint }
                StatusPill(if (showSol) "Hide Answer" else "Solution", textColor = p.jade) { showSol = !showSol }
                StatusPill(if (store.noteImeEnabled) "IME ON" else "IME OFF", textColor = p.accent) { store.toggleNoteIme() }
            }
            if (showHint && hint.isNotEmpty()) Text("Hint: $hint", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.gold)
            if (showSol) solBlocks.forEach { RenderDocBlock(it, repo, store, selectedWord, onSpeak, onOpenPopup) }
            OutlinedTextField(
                value = note,
                onValueChange = { raw ->
                    val next = if (store.noteImeEnabled) JapaneseIme.convertNoteTrailing(raw, repo.romajiToHira, repo.imePunct) else raw
                    note = next; store.saveNote(id, next)
                },
                label = { Text("Scratchpad (lowercase romaji → kana when IME ON)", fontSize = 11.5.sp) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
            )
        }
    }
}

@Composable
fun ProgressScreen(repo: StudyRepository, store: ProgressStore, cloud: CloudClient, onToast: (String) -> Unit) {
    val p = LocalStudioPalette.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val _v = store.version
    var emailInput by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }

    val wordsDone = store.cardMap.entries.count { it.key.startsWith("w:") && it.value.intervalDays >= 7 }
    val kanjiDone = store.cardMap.entries.count { it.key.startsWith("k:") && it.value.intervalDays >= 7 }
    val verbsDone = store.cardMap.entries.count { it.key.startsWith("v:") && it.value.intervalDays >= 7 }
    val hiraMastered = repo.flatKana("hira", false).count { store.charLevel(it) >= 5 }
    val quizPct = if (store.quizTotal > 0) (store.quizOk * 100) / store.quizTotal else 0
    val typePct = if (store.typeTotal > 0) (store.typeOk * 100) / store.typeTotal else 0
    val rpTot = (store.recCount + store.prodCount).coerceAtLeast(1)

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiTile("STREAK / BEST", "${store.streak} / ${store.bestStreak}d", p.gold, Modifier.weight(1f))
                    KpiTile("TODAY / XP", "${store.todayCount()} · ${store.xp}", p.jade, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiTile("KNOWN / HANKO", "${store.knownWords.size} · ${store.hankoLast30()}/30d", p.sakura, Modifier.weight(1f))
                    KpiTile("WRITE / WEAK", "${store.writeMasteredCount()} · ${store.weakWords.size}", p.accent, Modifier.weight(1f))
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("26-WEEK ACTIVITY HEATMAP (182 DAYS)", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.gold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (w in 25 downTo 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (d in 6 downTo 0) {
                                val back = w * 7 + d
                                val cnt = store.dailyTotal[store.todayKey(-back)] ?: 0
                                val sqCol = when { cnt == 0 -> p.bgSoft; cnt < 5 -> p.jade.copy(alpha = 0.34f); cnt < 15 -> p.jade.copy(alpha = 0.78f); else -> p.gold.copy(alpha = 0.9f) }
                                Box(Modifier.size(11.dp).clip(RoundedCornerShape(2.5.dp)).background(sqCol))
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("BALANCE & LIFETIME TOTALS", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent)
                Row(Modifier.fillMaxWidth()) {
                    Text("Recognition ${store.recCount}", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.accent, modifier = Modifier.weight(1f))
                    Text("Production ${store.prodCount}", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.sakura)
                }
                Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)).background(p.bgSoft)) {
                    if (store.recCount > 0) Box(Modifier.weight(store.recCount.toFloat() / rpTot).fillMaxHeight().background(p.accent))
                    if (store.prodCount > 0) Box(Modifier.weight(store.prodCount.toFloat() / rpTot).fillMaxHeight().background(p.sakura))
                }
                Text("Quiz $quizPct% · Typing $typePct% · Hira $hiraMastered/46 · Lessons ${store.lessonsDone} · Best Match ${if (store.bestMatchSec > 0) "${store.bestMatchSec}s" else "–"}", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("DECK MASTERY", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent)
                MasteryBar("Words (${repo.wordCards.size})", wordsDone, repo.wordCards.size.coerceAtLeast(1), p.jade)
                MasteryBar("Kanji (${repo.kanjiCards.size})", kanjiDone, repo.kanjiCards.size.coerceAtLeast(1), p.sakura)
                MasteryBar("Verbs (${repo.verbCards.size})", verbsDone, repo.verbCards.size.coerceAtLeast(1), p.gold)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CLOUD SYNC · CZS4DCACHE", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent, modifier = Modifier.weight(1f))
                    StatusPill(
                        label = when { cloud.isSyncing -> "SYNCING"; !cloud.isOnline -> "OFFLINE"; else -> "ONLINE" },
                        textColor = when { cloud.isSyncing -> p.gold; !cloud.isOnline -> p.warn; else -> p.jade },
                    )
                }
                Text(
                    text = "${cloud.statusSummary()} · Queue: ${cloud.pendingEventCount} event(s), ${cloud.pendingKeyCount} key(s)",
                    fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary,
                )
                if (cloud.statusMessage.isNotEmpty()) {
                    Text(cloud.statusMessage, fontFamily = NotoSansJp, fontSize = 12.sp, color = p.jade)
                }
                if (cloud.errorMessage.isNotEmpty()) {
                    Text(cloud.errorMessage, fontFamily = NotoSansJp, fontSize = 12.sp, color = p.hanko)
                }
                if (cloud.isSignedIn) {
                    Text("Account: ${cloud.signedInEmail.ifEmpty { "Signed in" }}", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = p.textPrimary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TactileButton(
                            text = if (cloud.isSyncing) "Syncing…" else "Sync Now",
                            onClick = { cloud.syncNow() },
                            modifier = Modifier.weight(1f), containerColor = p.accent, contentColor = p.onAccent, height = 44.dp, fontSize = 13,
                        )
                        TactileButton(
                            text = "Sign Out",
                            onClick = { cloud.signOut() },
                            containerColor = p.bgElevated, contentColor = p.textSecondary, borderColor = p.borderSubtle, height = 44.dp, fontSize = 13,
                        )
                    }
                } else {
                    Text(
                        "Usage logs cache offline and sync under bajap101 automatically. Sign in with your CZs4DCache account to sync progress two-way.",
                        fontFamily = NotoSansJp, fontSize = 12.sp, lineHeight = 16.sp, color = p.textMuted,
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("Email address", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                    )
                    if (cloud.otpSentTo.isNotEmpty()) {
                        OutlinedTextField(
                            value = otpInput,
                            onValueChange = { otpInput = it },
                            label = { Text("6-digit email code", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                        )
                        TactileButton(
                            text = if (cloud.authBusy) "Verifying…" else "Verify Code",
                            onClick = { cloud.verifyEmailOtp(cloud.otpSentTo, otpInput) },
                            modifier = Modifier.fillMaxWidth(), containerColor = p.jade, contentColor = p.onAccent, height = 44.dp, fontSize = 13,
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TactileButton(
                            text = if (cloud.authBusy) "Sending…" else "Email Code / Link",
                            onClick = { cloud.sendEmailOtp(emailInput) },
                            modifier = Modifier.weight(1f), containerColor = p.accent, contentColor = p.onAccent, height = 44.dp, fontSize = 12,
                        )
                        TactileButton(
                            text = "Google",
                            onClick = {
                                runCatching { context.startActivity(cloud.buildGoogleSignInIntent()) }
                                    .onFailure { onToast("Could not open browser for Google sign-in.") }
                            },
                            containerColor = p.bgElevated, contentColor = p.textPrimary, borderColor = p.borderStrong, height = 44.dp, fontSize = 12,
                        )
                    }
                    if (cloud.pendingEventCount > 0) {
                        SettingsRow("Flush Cached Events Now", "${cloud.pendingEventCount} pending ▸") { cloud.syncNow() }
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("APPEARANCE, AUDIO & BACKUP", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AllStudioPalettes.take(3).forEach { pal -> MiniThemePill(pal.name, pal.bgElevated, pal.accent, pal.hanko, pal.id == store.themeId, Modifier.weight(1f)) { store.setTheme(pal.id) } }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AllStudioPalettes.drop(3).forEach { pal -> MiniThemePill(pal.name, pal.bgElevated, pal.accent, pal.hanko, pal.id == store.themeId, Modifier.weight(1f)) { store.setTheme(pal.id) } }
                }
                SettingsRow("Voice Rate", "${String.format("%.2g", store.speechRate)}× ▸") { onToast("Voice: ${String.format("%.2g", store.cycleRate())}×") }
                SettingsRow("Export Backup JSON", "Copy ▸") { clipboard.setText(AnnotatedString(store.exportBackupJson())); onToast("Copied JSON backup!") }
                SettingsRow("Import Backup JSON", "Paste ▸") {
                    val clip = clipboard.getText()?.text.orEmpty()
                    val ok = store.importBackupJson(clip)
                    onToast(if (ok) "Backup imported!" else "Clipboard is not valid Studio JSON.")
                }
                SettingsRow("Reset All Progress", "Clear ▸") { store.resetAll(); onToast("Local progress cleared.") }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("CONTENT PACK & LICENSES", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.textMuted)
                Text("BAJAP101: 9 parts, 44 sections, 5,638 words, 300 kanji, 463 KanjiVG chars, 1,303 MCQs, 9 mocks, 87 exercises, 11 papers (85 Qs), 31 ref tables. Stroke data: KanjiVG © Ulrich Apel & contributors (CC BY-SA 3.0). Fonts: Noto Sans/Serif JP (SIL OFL 1.1).", fontFamily = NotoSansJp, fontSize = 12.5.sp, lineHeight = 16.sp, color = p.textSecondary)
            }
        }
    }
}

@Composable
private fun KpiTile(label: String, value: String, color: Color, modifier: Modifier) {
    val p = LocalStudioPalette.current
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.textMuted)
        Text(value, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = color)
    }
}

@Composable
private fun MasteryBar(label: String, done: Int, total: Int, color: Color) {
    val p = LocalStudioPalette.current
    val pct = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.textPrimary, modifier = Modifier.weight(1f))
            Text("${(pct * 100).toInt()}%", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = color)
        }
        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)).background(p.bgSoft)) {
            Box(Modifier.fillMaxWidth(pct).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(color))
        }
    }
}

@Composable
private fun TrialCardRow(title: String, subtitle: String, color: Color, onStart: () -> Unit) {
    val p = LocalStudioPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.bgElevated).clickable(onClick = onStart).padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.textPrimary)
            Text(subtitle, fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
        }
        StatusPill("Start", p.onAccent, color, color)
    }
}

@Composable
private fun MiniThemePill(name: String, bg: Color, accent: Color, hanko: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalStudioPalette.current
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(bg).border(if (selected) 2.dp else 1.dp, if (selected) accent else p.borderSubtle, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(hanko))
        Text(name, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = if (bg.red + bg.green + bg.blue > 1.8f) Color(0xFF191716) else Color(0xFFF3F1EC))
    }
}

@Composable
private fun SettingsRow(label: String, value: String, onClick: () -> Unit) {
    val p = LocalStudioPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.bgElevated).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.textPrimary, modifier = Modifier.weight(1f))
        Text(value, fontFamily = NotoSansJp, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, color = p.accent)
    }
}

@Composable
private fun TimedQuizFullScreen(
    title: String,
    questions: List<McqItem>,
    minutes: Int,
    repo: StudyRepository,
    store: ProgressStore,
    selectedWord: String?,
    onSpeak: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
    onClose: () -> Unit,
    onComplete: (Int, Int) -> Unit,
) {
    val p = LocalStudioPalette.current
    val isTimed = minutes > 0
    var idx by remember { mutableIntStateOf(0) }
    val answers = remember { mutableStateMapOf<Int, Int>() }
    var secLeft by remember { mutableIntStateOf(minutes * 60) }
    val q = questions.getOrNull(idx) ?: return

    LaunchedEffect(isTimed) {
        while (isTimed && secLeft > 0) { delay(1000); secLeft-- }
        if (isTimed && secLeft <= 0) {
            onComplete(questions.indices.count { answers[it] == questions[it].correct }, questions.size)
        }
    }

    Column(
        Modifier.fillMaxSize().background(p.bgCanvas).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = onClose, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(12.dp))) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Quiz", tint = p.textPrimary)
            }
            StatusPill("$title · ${idx + 1}/${questions.size}", textColor = p.gold)
            Spacer(Modifier.weight(1f))
            if (isTimed) StatusPill("⏱ %02d:%02d".format(secLeft / 60, secLeft % 60), textColor = p.hanko)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            questions.indices.forEach { qi ->
                val ans = answers[qi]
                val col = when { qi == idx -> p.accent; ans == null -> p.bgSoft; !isTimed && ans == questions[qi].correct -> p.jade; !isTimed -> p.hanko; else -> p.sakura }
                Box(Modifier.size(if (qi == idx) 14.dp else 10.dp).clip(CircleShape).background(col).clickable { idx = qi })
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Inline tappable Japanese words inside Quiz Stems too!
            InteractiveJapaneseText(
                text = q.stem, repo = repo, selectedWord = selectedWord,
                onWordTap = { onSpeak(it); onOpenPopup(it) },
                fontSize = 21.sp, lineHeight = 30.sp, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, color = p.textPrimary,
            )
            val picked = answers[idx]
            q.options.forEachIndexed { optIdx, opt ->
                val isRight = optIdx == q.correct; val isSel = picked == optIdx
                val showFeedback = !isTimed && picked != null
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(when { showFeedback && isRight -> p.jade.copy(alpha = 0.22f); showFeedback && isSel -> p.hanko.copy(alpha = 0.22f); isSel && isTimed -> p.accent.copy(alpha = 0.22f); else -> p.bgCard })
                        .border(1.dp, if ((showFeedback && isRight) || (isTimed && isSel)) (if (isTimed) p.accent else p.jade) else p.borderSubtle, RoundedCornerShape(14.dp))
                        .clickable { answers[idx] = optIdx; store.recordQuizAnswer(q.id, optIdx == q.correct) }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                ) { Text(opt, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.textPrimary) }
            }
            if (!isTimed && picked != null && q.rationale.isNotEmpty()) {
                InteractiveJapaneseText(
                    text = q.rationale, repo = repo, selectedWord = selectedWord,
                    onWordTap = { onSpeak(it); onOpenPopup(it) },
                    fontSize = 14.5.sp, lineHeight = 20.sp, fontFamily = NotoSansJp, fontWeight = FontWeight.Normal, color = p.textSecondary,
                )
            }
        }
        TactileButton(
            text = if (idx + 1 >= questions.size) "Submit Quiz →" else "Next Question →",
            onClick = {
                if (idx + 1 >= questions.size) onComplete(questions.indices.count { answers[it] == questions[it].correct }, questions.size)
                else idx++
            },
            modifier = Modifier.fillMaxWidth(), containerColor = p.accent, contentColor = p.onAccent, height = 56.dp, fontSize = 15,
        )
    }
}
