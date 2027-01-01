package com.nihongosky.studio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.*
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp
import com.nihongosky.studio.ui.SegmentedPills
import com.nihongosky.studio.ui.StatusPill
import com.nihongosky.studio.ui.TactileButton
import com.nihongosky.studio.ui.parseSvgPathToComposePath
import kotlinx.coroutines.delay

@Composable
fun KanjiLearningScreen(
    repo: StudyRepository,
    store: ProgressStore,
    speech: SpeechManager,
    initialSubMode: String = "families",
    initialChar: String = "本",
    openWriteNonce: Int = 0,
    onToast: (String) -> Unit,
    onFullScreenChanged: (Boolean) -> Unit,
) {
    val p = LocalStudioPalette.current
    var subMode by remember { mutableStateOf(initialSubMode) }
    var writeChar by remember { mutableStateOf(initialChar) }

    var selectedFamily by remember { mutableStateOf<KanjiFamily?>(null) }
    var activeCardIdx by remember { mutableIntStateOf(-1) } // -1 = Tree Overview, >= 0 = Step-through card
    var activeQuiz by remember { mutableStateOf<Pair<KanjiFamily, List<FamilyQuizQuestion>>?>(null) }
    var autoNarrate by remember { mutableStateOf(true) }

    // Jump straight into Write studio when requested from Flashcards / Roadmap / Dict popup!
    LaunchedEffect(openWriteNonce) {
        if (openWriteNonce > 0) {
            speech.stopNarration()
            selectedFamily = null
            activeCardIdx = -1
            activeQuiz = null
            writeChar = initialChar
            subMode = "write"
        }
    }

    val inFullScreen = selectedFamily != null || activeQuiz != null
    LaunchedEffect(inFullScreen) { onFullScreenChanged(inFullScreen) }
    DisposableEffect(Unit) {
        onDispose {
            speech.stopNarration()
            onFullScreenChanged(false)
        }
    }

    fun jumpToTrace(ch: String) {
        speech.stopNarration()
        selectedFamily = null
        activeCardIdx = -1
        activeQuiz = null
        writeChar = ch
        subMode = "write"
    }

    fun openFamilyById(famId: String, memberCh: String? = null) {
        val fam = repo.familyById[famId] ?: return
        speech.stopNarration()
        activeQuiz = null
        selectedFamily = fam
        val idx = if (memberCh != null) fam.members.indexOfFirst { it.ch == memberCh } else -1
        activeCardIdx = idx
    }

    // 1. Full-screen Family Mini-Quiz
    val quizState = activeQuiz
    if (quizState != null) {
        BackHandler {
            speech.stopNarration()
            activeQuiz = null
        }
        FamilyQuizFullScreen(
            family = quizState.first,
            questions = quizState.second,
            speech = speech,
            onFinish = { correct, total ->
                store.recordFamilyQuizResult(quizState.first.id, correct, total)
                onToast("Quiz done! +${correct * 12 + if (correct == total) 15 else 0} XP")
            },
            onClose = {
                speech.stopNarration()
                activeQuiz = null
            },
        )
        return
    }

    // 2. Full-screen Family Tree Overview or Step-through Narrated Cards
    val fam = selectedFamily
    if (fam != null) {
        if (activeCardIdx >= 0 && activeCardIdx < fam.members.size) {
            BackHandler {
                speech.stopNarration()
                activeCardIdx = -1
            }
            FamilyCardFlowScreen(
                family = fam,
                memberIdx = activeCardIdx,
                repo = repo,
                store = store,
                speech = speech,
                autoNarrate = autoNarrate,
                onToggleAutoNarrate = {
                    autoNarrate = !autoNarrate
                    if (!autoNarrate) speech.stopNarration()
                },
                onSelectIdx = { idx ->
                    speech.stopNarration()
                    activeCardIdx = idx.coerceIn(0, fam.members.lastIndex)
                },
                onTrace = { ch -> jumpToTrace(ch) },
                onStartQuiz = {
                    speech.stopNarration()
                    val qs = repo.buildFamilyQuiz(fam)
                    if (qs.isNotEmpty()) activeQuiz = fam to qs
                    else onToast("Need at least 2 kanji for a quiz.")
                },
                onBackToTree = {
                    speech.stopNarration()
                    activeCardIdx = -1
                },
            )
        } else {
            BackHandler {
                speech.stopNarration()
                selectedFamily = null
            }
            FamilyTreeOverviewScreen(
                family = fam,
                store = store,
                speech = speech,
                onPickMember = { idx -> activeCardIdx = idx },
                onStartStory = { activeCardIdx = 0 },
                onStartQuiz = {
                    val qs = repo.buildFamilyQuiz(fam)
                    if (qs.isNotEmpty()) activeQuiz = fam to qs
                    else onToast("Need at least 2 kanji for a quiz.")
                },
                onBack = {
                    speech.stopNarration()
                    selectedFamily = null
                },
            )
        }
        return
    }

    // 3. Kanji Learning Studio Home: [ Families | Write ]
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SegmentedPills(
                options = listOf("families" to "Families (${repo.kanjiFamilies.size})", "write" to "Write & Trace"),
                selectedId = subMode,
                onSelect = {
                    speech.stopNarration()
                    subMode = it
                },
                modifier = Modifier.weight(1f),
            )
        }

        AnimatedContent(
            targetState = subMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "kanjiSubFade",
            modifier = Modifier.weight(1f),
        ) { mode ->
            if (mode == "families") {
                FamiliesBrowserView(
                    repo = repo,
                    store = store,
                    speech = speech,
                    onOpenFamily = { f -> selectedFamily = f; activeCardIdx = -1 },
                    onRandomStory = {
                        // Prefer curated family containing the user's earliest unlearned N5 kanji!
                        val nextBases = repo.recommendedNextKanji(store, levelFilter = "all", limit = 12).map { it.ch }
                        val smartPick = nextBases.firstNotNullOfOrNull { ch ->
                            repo.familiesByKanji[ch]?.firstOrNull { it.curated }
                        } ?: repo.kanjiFamilies.firstOrNull { it.curated && it.members.any { m -> m.level == "N5" && store.charLevel(m.ch) < 5 } }
                            ?: repo.kanjiFamilies.filter { it.curated }.randomOrNull()
                            ?: repo.kanjiFamilies.randomOrNull()
                        if (smartPick != null) {
                            selectedFamily = smartPick
                            activeCardIdx = 0
                        }
                    },
                )
            } else {
                WritingScreen(
                    repo = repo,
                    store = store,
                    initialChar = writeChar,
                    onSpeak = { speech.speak(it, store.speechRate) },
                    onToast = onToast,
                    onOpenFamily = { ch ->
                        val f = repo.familiesByKanji[ch]?.firstOrNull()
                        if (f != null) openFamilyById(f.id, ch)
                    },
                )
            }
        }
    }
}

@Composable
private fun FamiliesBrowserView(
    repo: StudyRepository,
    store: ProgressStore,
    speech: SpeechManager,
    onOpenFamily: (KanjiFamily) -> Unit,
    onRandomStory: () -> Unit,
) {
    val p = LocalStudioPalette.current
    var query by remember { mutableStateOf("") }
    var levelFilter by remember { mutableStateOf("all") }

    val curatedCount = remember(repo.loaded) { repo.kanjiFamilies.count { it.curated } }
    val filtered = remember(repo.loaded, query, levelFilter) {
        val q = query.trim().lowercase()
        repo.kanjiFamilies.filter { f ->
            val matchLv = levelFilter == "all" || f.members.any { it.level == levelFilter }
            val matchQ = q.isEmpty() ||
                f.root.contains(q) ||
                f.title.lowercase().contains(q) ||
                f.members.any { it.ch.contains(q) || it.meaning.lowercase().contains(q) || it.reading.contains(q) }
            matchLv && matchQ
        }
    }
    val heroFamilies = filtered.filter { it.curated }
    val autoFamilies = filtered.filter { !it.curated }
    val totalCovered = remember(repo.loaded) { repo.kanjiFamilies.flatMap { f -> f.members.map { it.ch } }.distinct().size }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(p.bgElevated)
                    .border(1.dp, p.gold.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "KANJI FAMILY TREES",
                        fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        letterSpacing = 0.8.sp, color = p.gold,
                    )
                    StatusPill("$curatedCount narrated", textColor = p.jade, bgColor = p.bgCard)
                }
                Text(
                    "Learn related kanji from one root",
                    fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 21.sp,
                    color = p.textPrimary,
                )
                Text(
                    "Start with N5 building blocks that unlock N4 & N3 — with real KanjiVG highlights and studio narration.",
                    fontFamily = NotoSansJp, fontSize = 13.sp, lineHeight = 18.sp, color = p.textSecondary,
                )
                val n5Bases = remember(repo.loaded, store.version) {
                    repo.recommendedNextKanji(store, levelFilter = "N5", limit = 4)
                }
                if (n5Bases.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("N5 bases:", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = p.textMuted)
                        n5Bases.forEach { k ->
                            val lbl = if (k.usedInCount >= 2) "${k.ch} ×${k.usedInCount}" else k.ch
                            StatusPill(
                                label = lbl,
                                textColor = p.textPrimary,
                                bgColor = p.bgCanvas,
                                borderColor = p.jade.copy(alpha = 0.45f),
                                onClick = {
                                    val fam = repo.familiesByKanji[k.ch]?.firstOrNull()
                                    if (fam != null) onOpenFamily(fam)
                                },
                            )
                        }
                    }
                }
                val suggestedFam = remember(repo.loaded, store.version) {
                    val nb = repo.recommendedNextKanji(store, levelFilter = "all", limit = 12).map { it.ch }
                    nb.firstNotNullOfOrNull { ch -> repo.familiesByKanji[ch]?.firstOrNull { it.curated } }
                        ?: repo.kanjiFamilies.firstOrNull { it.curated }
                }
                val ctaCol = suggestedFam?.let { parseFamilyColor(it.colorHex, p) } ?: p.accent
                TactileButton(
                    text = if (suggestedFam != null) "Play Next N5 Story: ${suggestedFam.root} ${suggestedFam.title}  →" else "Play a Narrated Family →",
                    onClick = onRandomStory,
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = ctaCol,
                    contentColor = onFamilyColor(ctaCol),
                    height = 46.dp,
                    fontSize = 13,
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("all" to "All (${repo.kanjiFamilies.size})", "N5" to "N5", "N4" to "N4", "N3" to "N3").forEach { (id, lbl) ->
                    val act = levelFilter == id
                    StatusPill(
                        label = lbl,
                        textColor = if (act) p.onAccent else p.textSecondary,
                        bgColor = if (act) p.accent else p.bgCard,
                        borderColor = if (act) p.accent else p.borderSubtle,
                        onClick = { levelFilter = id },
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search root, meaning, or kanji…", fontSize = 13.5.sp, color = p.textMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = p.textMuted) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, null, tint = p.textMuted) }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.accent,
                    unfocusedBorderColor = p.borderStrong,
                    focusedTextColor = p.textPrimary,
                    unfocusedTextColor = p.textPrimary,
                    cursorColor = p.accent,
                    focusedContainerColor = p.bgCard,
                    unfocusedContainerColor = p.bgCard,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (heroFamilies.isNotEmpty()) {
            item {
                Text(
                    "GUIDED & NARRATED FAMILIES (${heroFamilies.size})",
                    fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                    letterSpacing = 0.7.sp, color = p.accent,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(heroFamilies.chunked(2), key = { it.joinToString("-") { f -> f.id } }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { fam ->
                        FamilyDeckCard(
                            family = fam,
                            store = store,
                            hasStudioAudio = fam.members.any { speech.hasNarratorClip(it.audioId) },
                            onClick = { onOpenFamily(fam) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        if (autoFamilies.isNotEmpty()) {
            item {
                Text(
                    "MORE KANJIVG COMPONENT FAMILIES (${autoFamilies.size})",
                    fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                    letterSpacing = 0.7.sp, color = p.textMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            items(autoFamilies.chunked(2), key = { it.joinToString("-") { f -> f.id } }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { fam ->
                        FamilyDeckCard(
                            family = fam,
                            store = store,
                            hasStudioAudio = false,
                            onClick = { onOpenFamily(fam) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Text(
                    "No kanji families match “$query”.",
                    fontFamily = NotoSansJp, fontSize = 13.5.sp, color = p.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun FamilyDeckCard(
    family: KanjiFamily,
    store: ProgressStore,
    hasStudioAudio: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalStudioPalette.current
    val famCol = remember(family.colorHex, p.id) { parseFamilyColor(family.colorHex, p) }
    val mastered = family.members.count { store.charLevel(it.ch) >= 5 || (store.writeBoxMap[it.ch]?.box ?: 0) >= 3 }
    val progress = if (family.members.isNotEmpty()) mastered.toFloat() / family.members.size else 0f

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(p.bgCard)
            .border(1.2.dp, famCol.copy(alpha = if (family.curated) 0.55f else 0.30f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(famCol.copy(alpha = 0.16f))
                    .border(1.dp, famCol.copy(alpha = 0.5f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(family.root, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = famCol)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "${family.members.size} kanji",
                    fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.textMuted,
                )
                if (hasStudioAudio || family.curated) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(famCol.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(famCol))
                        Text(if (hasStudioAudio) "Voice" else "TTS", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, color = famCol)
                    }
                }
            }
        }

        Text(
            family.title,
            fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 15.5.sp,
            color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )

        Text(
            family.members.joinToString(" ") { it.ch },
            fontFamily = NotoSerifJp, fontWeight = FontWeight.Medium, fontSize = 15.sp,
            color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )

        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)).background(p.bgElevated)) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(if (progress >= 1f) p.gold else famCol))
        }
    }
}

@Composable
private fun FamilyTreeOverviewScreen(
    family: KanjiFamily,
    store: ProgressStore,
    speech: SpeechManager,
    onPickMember: (Int) -> Unit,
    onStartStory: () -> Unit,
    onStartQuiz: () -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val famCol = remember(family.colorHex, p.id) { parseFamilyColor(family.colorHex, p) }
    val memberRows = remember(family.id) {
        if (family.members.size <= 4) listOf(family.members.mapIndexed { i, m -> i to m })
        else {
            val mid = (family.members.size + 1) / 2
            listOf(
                family.members.take(mid).mapIndexed { i, m -> i to m },
                family.members.drop(mid).mapIndexed { i, m -> (i + mid) to m },
            )
        }
    }

    val famTintBg = remember(famCol, p.bgCanvas) { famCol.copy(alpha = if (p.isDark) 0.06f else 0.055f).compositeOver(p.bgCanvas) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(famTintBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Minimal top header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = p.textPrimary)
            }
            StatusPill(
                label = "KANJI FAMILY TREE · ${family.root}",
                textColor = famCol,
                bgColor = famCol.copy(alpha = 0.14f),
                borderColor = famCol.copy(alpha = 0.45f),
                modifier = Modifier.weight(1f),
            )
            StatusPill("Quiz", textColor = p.gold, bgColor = p.bgElevated, onClick = onStartQuiz)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "1 ${family.title} Root = ${family.members.size} Kanji",
                fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 26.sp,
                lineHeight = 32.sp, color = p.textPrimary, textAlign = TextAlign.Center,
            )
            Text(
                text = family.tagline,
                fontFamily = NotoSansJp, fontSize = 13.5.sp, color = p.textSecondary, textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(10.dp))

            // Root Seed Tile
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(p.bgElevated)
                    .border(2.5.dp, famCol, RoundedCornerShape(24.dp))
                    .clickable { speech.speak(family.root, store.speechRate) }
                    .padding(horizontal = 28.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(famCol)
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    Text("ROOT SEED", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.8.sp, color = onFamilyColor(famCol))
                }
                Text(family.root, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 54.sp, color = famCol)
                Text(family.title.uppercase(), fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.6.sp, color = p.textSecondary)
            }

            // Curved vector branch lines fanning down to sibling rows
            val topCount = memberRows.firstOrNull()?.size ?: 1
            Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
                val topX = size.width / 2f
                val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                for (i in 0 until topCount) {
                    val endX = size.width * (i + 0.5f) / topCount
                    val path = Path().apply {
                        moveTo(topX, 0f)
                        cubicTo(topX, size.height * 0.55f, endX, size.height * 0.35f, endX, size.height)
                    }
                    drawPath(path, famCol.copy(alpha = 0.72f), style = stroke)
                }
            }

            // Sibling kanji tree nodes
            memberRows.forEachIndexed { rowIdx, row ->
                if (rowIdx > 0) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        val count = row.size
                        for (i in 0 until count) {
                            val x = size.width * (i + 0.5f) / count
                            drawLine(famCol.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke.width, cap = StrokeCap.Round)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (idx, m) ->
                        val mastered = store.charLevel(m.ch) >= 5 || (store.writeBoxMap[m.ch]?.box ?: 0) >= 3
                        val started = store.charLevel(m.ch) > 0 || (store.writeBoxMap[m.ch]?.box ?: 0) > 0
                        val borderCol = when { mastered -> p.gold; started -> p.jade; else -> famCol.copy(alpha = 0.65f) }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(p.bgElevated)
                                .border(1.8.dp, borderCol, RoundedCornerShape(18.dp))
                                .clickable { onPickMember(idx) }
                                .padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(m.ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = p.textPrimary)
                            Text(
                                m.shortMeaning.split(" ").first(),
                                fontFamily = NotoSansJp, fontWeight = FontWeight.SemiBold, fontSize = 11.sp,
                                color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                val hasClip = remember(m.audioId) { speech.hasNarratorClip(m.audioId) }
                                Text(
                                    text = if (hasClip) "${m.level} · Voice" else m.level,
                                    fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, color = famCol,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "Tap any kanji to view its highlighted radical breakdown and play the narrated story.",
                fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textMuted, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
        }

        // Thumb-zone actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(p.bgElevated)
                .border(1.dp, p.borderSubtle)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TactileButton(
                text = "Quiz Family",
                onClick = onStartQuiz,
                containerColor = p.bgCard,
                contentColor = p.gold,
                borderColor = p.gold.copy(alpha = 0.55f),
                height = 50.dp,
                fontSize = 14,
            )
            TactileButton(
                text = "Start Guided Story →",
                onClick = onStartStory,
                modifier = Modifier.weight(1f),
                containerColor = famCol,
                contentColor = onFamilyColor(famCol),
                height = 50.dp,
                fontSize = 14,
            )
        }
    }
}

@Composable
private fun FamilyCardFlowScreen(
    family: KanjiFamily,
    memberIdx: Int,
    repo: StudyRepository,
    store: ProgressStore,
    speech: SpeechManager,
    autoNarrate: Boolean,
    onToggleAutoNarrate: () -> Unit,
    onSelectIdx: (Int) -> Unit,
    onTrace: (String) -> Unit,
    onStartQuiz: () -> Unit,
    onBackToTree: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val famCol = remember(family.colorHex, p.id) { parseFamilyColor(family.colorHex, p) }
    val member = family.members[memberIdx]
    val glyph = repo.strokesMap[member.ch]
    val hasStudioClip = remember(member.audioId) { speech.hasNarratorClip(member.audioId) }
    val playingThis = speech.isNarrating && (speech.activeAudioId == member.audioId || (member.audioId.isBlank() && speech.activeAudioId.startsWith(member.narration.take(24))))

    // Stroke-reveal replay animation when tapping the big radical card
    var replayTick by remember { mutableIntStateOf(0) }
    val revealProgress = remember { Animatable(1f) }
    LaunchedEffect(member.ch, replayTick) {
        if (replayTick > 0) {
            revealProgress.snapTo(0f)
            revealProgress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        } else {
            revealProgress.snapTo(1f)
        }
    }

    // Optional Auto-Narrate when stepping through cards
    LaunchedEffect(member.ch, autoNarrate) {
        if (autoNarrate) {
            delay(280)
            speech.narrate(
                audioId = member.audioId,
                fallbackEnglish = "${member.shortMeaning}. ${member.mnemonic}",
                fallbackJapanese = member.speakReading.ifEmpty { member.ch },
                rate = 0.96f,
            )
        }
    }

    val romaji = remember(member.speakReading, member.ch) {
        repo.toRomaji(member.speakReading.ifEmpty { member.ch }).replaceFirstChar { it.uppercase() }
    }

    val famTintBg = remember(famCol, p.bgCanvas) { famCol.copy(alpha = if (p.isDark) 0.05f else 0.04f).compositeOver(p.bgCanvas) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(famTintBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBackToTree) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Tree", tint = p.textPrimary)
            }
            Text(
                "KANJI FAMILY · ${family.title.uppercase()}",
                fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp,
                letterSpacing = 0.6.sp, color = p.textSecondary, modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            StatusPill(
                label = if (autoNarrate) "Auto Voice" else "Muted",
                textColor = if (autoNarrate) famCol else p.textMuted,
                bgColor = if (autoNarrate) famCol.copy(alpha = 0.14f) else p.bgCard,
                onClick = onToggleAutoNarrate,
            )
            StatusPill(
                label = String.format("%02d / %02d", memberIdx + 1, family.members.size),
                textColor = famCol,
                bgColor = p.bgElevated,
            )
        }

        // Top Progress Chain: [門] — [間] — [開] — [閉] — [問] — [聞]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(p.bgElevated)
                .border(1.dp, p.borderSubtle, RoundedCornerShape(16.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            family.members.forEachIndexed { i, m ->
                val isAct = i == memberIdx
                val isPast = i < memberIdx
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            when {
                                isAct -> famCol
                                isPast -> famCol.copy(alpha = 0.18f)
                                else -> p.bgCard
                            }
                        )
                        .border(
                            width = if (isAct) 2.dp else 1.dp,
                            color = if (isAct) famCol else if (isPast) famCol.copy(alpha = 0.55f) else p.borderSubtle,
                            shape = RoundedCornerShape(11.dp),
                        )
                        .clickable { onSelectIdx(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        m.ch,
                        fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                        color = if (isAct) onFamilyColor(famCol) else if (isPast) famCol else p.textSecondary,
                    )
                }
                if (i < family.members.lastIndex) {
                    Box(
                        Modifier
                            .width(16.dp)
                            .height(2.dp)
                            .background(if (i < memberIdx) famCol.copy(alpha = 0.7f) else p.borderSubtle)
                    )
                }
            }
        }

        // Thin progress track
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(p.bgElevated)
        ) {
            val pct = (memberIdx + 1).toFloat() / family.members.size.coerceAtLeast(1)
            Box(Modifier.fillMaxWidth(pct).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(famCol))
        }

        // Main Scrollable Card Body
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Component Formula Pill: [門] + 才 (wooden bolt)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.bgElevated)
                    .border(1.dp, p.borderStrong, RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.size(26.dp).clip(CircleShape).background(famCol),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(family.root, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = onFamilyColor(famCol))
                }
                Text(
                    member.formula,
                    fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp,
                    color = p.textPrimary,
                )
            }

            // Double-beveled ceramic hero card (matching Figma Screen 3!)
            Box(
                modifier = Modifier
                    .size(214.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(p.bgElevated)
                    .border(2.dp, famCol.copy(alpha = 0.45f), RoundedCornerShape(34.dp))
                    .padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(26.dp))
                        .background(famCol.copy(alpha = if (p.isDark) 0.08f else 0.04f).compositeOver(p.bgElevated))
                        .border(1.5.dp, famCol.copy(alpha = 0.20f), RoundedCornerShape(26.dp))
                        .clickable {
                            replayTick++
                            speech.speak(member.speakReading.ifEmpty { member.ch }, store.speechRate)
                        }
                        .padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                if (glyph != null && glyph.svgPaths.isNotEmpty()) {
                    val rootSet = remember(member.ch, family.id) { member.rootStrokes.toSet() }
                    val inkCol = p.textPrimary
                    key(member.ch, family.id) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithCache {
                                    val s = size.minDimension / 109f
                                    val rootPaths = mutableListOf<Path>()
                                    val extraPaths = mutableListOf<Path>()
                                    val allMeasured = glyph.svgPaths.mapIndexed { idx, d ->
                                        val path = parseSvgPathToComposePath(d, s)
                                        val isRoot = idx in rootSet
                                        if (isRoot) rootPaths.add(path) else extraPaths.add(path)
                                        Triple(path, isRoot, PathMeasure().apply { setPath(path, false) })
                                    }
                                    val strokeStyle = Stroke(width = 7.2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    val seg = Path()
                                    onDrawBehind {
                                        val prog = revealProgress.value
                                        if (prog >= 0.999f) {
                                            rootPaths.forEach { drawPath(it, famCol, style = strokeStyle) }
                                            extraPaths.forEach { drawPath(it, inkCol, style = strokeStyle) }
                                        } else {
                                            val n = allMeasured.size.coerceAtLeast(1)
                                            val scaled = prog * n
                                            allMeasured.forEachIndexed { idx, (path, isRoot, pm) ->
                                                val col = if (isRoot) famCol else inkCol
                                                when {
                                                    scaled >= idx + 1f -> drawPath(path, col, style = strokeStyle)
                                                    scaled > idx -> {
                                                        val f = scaled - idx
                                                        seg.reset()
                                                        pm.getSegment(0f, pm.length * f, seg, true)
                                                        drawPath(seg, col, style = strokeStyle)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                        )
                    }
                } else {
                    Text(member.ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 112.sp, color = famCol)
                }

                // Level badge in corner
                if (member.level.isNotEmpty()) {
                    Text(
                        member.level,
                        fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 10.sp,
                        color = famCol,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(RoundedCornerShape(999.dp))
                            .background(famCol.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                }
            }

            Text(
                "Tap kanji to replay strokes & reading",
                fontFamily = NotoSansJp, fontSize = 11.sp, color = p.textMuted,
            )

            // Reading Pill: し(める) • Shimeru
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.gold.copy(alpha = 0.18f))
                    .border(1.dp, p.gold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .clickable { speech.speak(member.speakReading.ifEmpty { member.ch }, store.speechRate) }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = p.gold, modifier = Modifier.size(16.dp))
                Text(
                    text = if (member.reading.isNotEmpty()) "${member.reading}  •  $romaji" else romaji,
                    fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.textPrimary,
                )
            }

            // Bold Meaning
            Text(
                member.shortMeaning.uppercase(),
                fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 30.sp,
                color = p.textPrimary, textAlign = TextAlign.Center,
            )
            if (member.meaning.lowercase() != member.shortMeaning.lowercase()) {
                Text(
                    member.meaning,
                    fontFamily = NotoSansJp, fontSize = 13.sp, color = p.textSecondary, textAlign = TextAlign.Center,
                )
            }

            // Visual Mnemonic + Narrator Card (thick left family-color bar!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(p.bgElevated)
                    .border(1.dp, p.borderSubtle, RoundedCornerShape(18.dp))
                    .height(IntrinsicSize.Min),
            ) {
                Box(Modifier.width(5.dp).fillMaxHeight().background(famCol))
                Column(
                    modifier = Modifier.weight(1f).padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "VISUAL MNEMONIC • RADICAL ${family.root}",
                            fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 10.5.sp,
                            letterSpacing = 0.6.sp, color = famCol,
                        )
                        Text(
                            if (hasStudioClip) "STUDIO VOICE" else "ON-DEVICE TTS",
                            fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 9.5.sp,
                            color = if (hasStudioClip) p.jade else p.textMuted,
                        )
                    }
                    Text(
                        member.mnemonic,
                        fontFamily = NotoSansJp, fontSize = 14.5.sp, lineHeight = 21.sp, color = p.textPrimary,
                    )
                    if (member.on.isNotEmpty() || member.kun.isNotEmpty()) {
                        Text(
                            listOfNotNull(
                                member.on.takeIf { it.isNotEmpty() }?.let { "On: $it" },
                                member.kun.takeIf { it.isNotEmpty() }?.let { "Kun: $it" },
                            ).joinToString("   ·   "),
                            fontFamily = NotoSansJp, fontSize = 12.sp, color = p.textMuted,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (playingThis) p.hanko.copy(alpha = 0.16f) else famCol.copy(alpha = 0.15f))
                            .border(1.dp, (if (playingThis) p.hanko else famCol).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable {
                                if (playingThis) {
                                    speech.stopNarration()
                                } else {
                                    speech.narrate(
                                        audioId = member.audioId,
                                        fallbackEnglish = "${member.shortMeaning}. ${member.mnemonic}",
                                        fallbackJapanese = member.speakReading.ifEmpty { member.ch },
                                        rate = 0.96f,
                                    )
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (playingThis) {
                            Icon(Icons.Rounded.Stop, null, tint = p.hanko, modifier = Modifier.size(16.dp))
                        } else {
                            // Crisp 4-bar audio waveform glyph (matching Figma Screen 3!)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(14.dp)) {
                                listOf(6.dp, 13.dp, 9.dp, 5.dp).forEach { h ->
                                    Box(Modifier.width(2.5.dp).height(h).clip(RoundedCornerShape(999.dp)).background(famCol))
                                }
                            }
                        }
                        Text(
                            if (playingThis) "Stop Narration" else "Play Narrated Story",
                            fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.5.sp,
                            color = if (playingThis) p.hanko else famCol,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Bottom Thumb-Zone Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(p.bgElevated)
                .border(1.dp, p.borderSubtle)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TactileButton(
                text = "‹",
                onClick = { onSelectIdx(memberIdx - 1) },
                enabled = memberIdx > 0,
                containerColor = p.bgCard,
                contentColor = p.textPrimary,
                borderColor = p.borderSubtle,
                height = 50.dp,
                fontSize = 20,
            )
            TactileButton(
                text = "Trace It",
                onClick = { onTrace(member.ch) },
                modifier = Modifier.weight(1f),
                containerColor = p.bgCard,
                contentColor = p.accent,
                borderColor = p.accent.copy(alpha = 0.55f),
                height = 50.dp,
                fontSize = 14,
            )
            val isLast = memberIdx == family.members.lastIndex
            TactileButton(
                text = if (isLast) "Quiz Family →" else "Next ›",
                onClick = { if (isLast) onStartQuiz() else onSelectIdx(memberIdx + 1) },
                modifier = Modifier.weight(1.2f),
                containerColor = famCol,
                contentColor = onFamilyColor(famCol),
                height = 50.dp,
                fontSize = 14,
            )
        }
    }
}

@Composable
private fun FamilyQuizFullScreen(
    family: KanjiFamily,
    questions: List<FamilyQuizQuestion>,
    speech: SpeechManager,
    onFinish: (Int, Int) -> Unit,
    onClose: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val famCol = remember(family.colorHex, p.id) { parseFamilyColor(family.colorHex, p) }
    var idx by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<String?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }

    val famTintBg = remember(famCol, p.bgCanvas) { famCol.copy(alpha = if (p.isDark) 0.05f else 0.04f).compositeOver(p.bgCanvas) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(famTintBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, "Close", tint = p.textPrimary)
            }
            Text(
                "${family.root} FAMILY QUIZ",
                fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                color = famCol, modifier = Modifier.weight(1f),
            )
            if (!done) StatusPill("${idx + 1} / ${questions.size}", textColor = famCol, bgColor = p.bgElevated)
        }

        if (done) {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(family.root, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 64.sp, color = famCol)
                Spacer(Modifier.height(10.dp))
                Text("Family Quiz Complete!", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = p.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text("$score / ${questions.size} correct", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = if (score == questions.size) p.gold else p.jade)
                Spacer(Modifier.height(22.dp))
                TactileButton("Back to ${family.root} Tree", onClose, Modifier.fillMaxWidth(), famCol, onFamilyColor(famCol), height = 52.dp)
            }
            return@Column
        }

        val q = questions[idx]
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StatusPill(q.badge, textColor = famCol, bgColor = famCol.copy(alpha = 0.14f))
            Text(
                q.prompt,
                fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 21.sp,
                lineHeight = 28.sp, color = p.textPrimary, textAlign = TextAlign.Center,
            )
            if (q.displayGlyph.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(p.bgElevated)
                        .border(2.dp, famCol.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                        .clickable { speech.speak(q.speakText) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(q.displayGlyph, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 68.sp, color = p.textPrimary)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                q.options.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { opt ->
                            val isSel = picked == opt
                            val isAns = opt == q.answer
                            val bg = when {
                                picked == null -> p.bgElevated
                                isAns -> p.jade.copy(alpha = 0.22f)
                                isSel -> p.hanko.copy(alpha = 0.22f)
                                else -> p.bgCard
                            }
                            val bdr = when {
                                picked == null -> p.borderStrong
                                isAns -> p.jade
                                isSel -> p.hanko
                                else -> p.borderSubtle
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = if (opt.length == 1) 84.dp else 62.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(bg)
                                    .border(1.8.dp, bdr, RoundedCornerShape(18.dp))
                                    .clickable(enabled = picked == null) {
                                        picked = opt
                                        if (opt == q.answer) score++
                                        speech.speak(q.speakText)
                                    }
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    opt,
                                    fontFamily = if (opt.length == 1) NotoSerifJp else NotoSansJp,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (opt.length == 1) 40.sp else 15.sp,
                                    color = p.textPrimary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (picked != null) {
                val correct = picked == q.answer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background((if (correct) p.jade else p.hanko).copy(alpha = 0.14f))
                        .border(1.dp, (if (correct) p.jade else p.hanko).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        if (correct) "Correct!" else "Answer: ${q.answer}",
                        fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        color = if (correct) p.jade else p.hanko,
                    )
                    Text(q.explanation, fontFamily = NotoSansJp, fontSize = 13.sp, lineHeight = 18.sp, color = p.textPrimary)
                }
            }
        }

        if (picked != null) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                val isLast = idx == questions.lastIndex
                TactileButton(
                    text = if (isLast) "Finish Quiz" else "Next Question →",
                    onClick = {
                        if (isLast) {
                            onFinish(score, questions.size)
                            done = true
                        } else {
                            idx++
                            picked = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = famCol,
                    contentColor = onFamilyColor(famCol),
                    height = 52.dp,
                )
            }
        }
    }
}

private fun blendColor(a: Color, b: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * k,
        green = a.green + (b.green - a.green) * k,
        blue = a.blue + (b.blue - a.blue) * k,
        alpha = 1f,
    )
}

/** Harmonizes every family's radical accent across all 6 Sekai themes (Sumi, Washi, Butter, Ember, Forest, Plum). */
private fun parseFamilyColor(hex: String, p: com.nihongosky.studio.theme.StudioPalette): Color {
    val base = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(p.accent)
    return if (p.isDark) {
        // Lift deep hues toward crisp light ink + whisper of palette accent so contrast holds >= 4.5:1
        val lifted = blendColor(base, Color.White, 0.30f)
        blendColor(lifted, p.accent, 0.14f)
    } else if (p.id == "butter") {
        // Gently warm & ground colors on cream butter paper
        blendColor(base, p.textPrimary, 0.12f)
    } else {
        // Washi Rice Paper: slightly deepen very light tones
        val lum = 0.299f * base.red + 0.587f * base.green + 0.114f * base.blue
        if (lum > 0.55f) blendColor(base, p.textPrimary, 0.18f) else base
    }
}

private fun onFamilyColor(bg: Color): Color {
    val lum = 0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue
    return if (lum > 0.60f) Color(0xFF141210) else Color.White
}
