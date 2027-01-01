package com.nihongosky.studio.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.FlashcardItem
import com.nihongosky.studio.data.ProgressStore
import com.nihongosky.studio.data.StudyRepository
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp
import com.nihongosky.studio.ui.StatusPill
import com.nihongosky.studio.ui.TactileButton

@Composable
fun FlashcardsScreen(
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onWriteChar: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    var deckId by remember { mutableStateOf("words") }
    var kanjiLevel by remember { mutableStateOf("all") }
    var jpToEn by remember { mutableStateOf(true) }
    var extraLimit by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }

    val _v = store.version
    val fullDeck = remember(deckId, kanjiLevel, repo.loaded, _v) {
        when (deckId) {
            "words" -> repo.wordCards
            "kanji" -> if (kanjiLevel == "all") repo.kanjiCards else repo.kanjiCards.filter { it.level == kanjiLevel }
            "verbs" -> repo.verbCards
            "mine" -> store.mineDeck.values.toList()
            else -> store.weakWords.keys.map { k ->
                val pop = repo.lookupPopup(k)
                FlashcardItem("wk:$k", k, pop.reading, pop.gloss, "weak · ×${store.weakWords[k] ?: 1}")
            }
        }
    }
    var queue by remember(deckId, kanjiLevel, extraLimit, repo.loaded) {
        mutableStateOf(store.dueQueue(fullDeck, 15 + extraLimit))
    }
    val totalInitial = remember(deckId, kanjiLevel, extraLimit, repo.loaded) { maxOf(1, queue.size) }
    val doneInSession = (totalInitial - queue.size).coerceAtLeast(0)
    val card = queue.firstOrNull()
    val cardScale by animateFloatAsState(if (revealed) 1f else 0.985f, spring(), label = "cardScale")
    val knownInDeck = fullDeck.count { (store.cardMap[it.id]?.intervalDays ?: 0) >= 7 }

    LaunchedEffect(deckId, repo.loaded) {
        if (deckId == "weak" && repo.loaded) store.syncWeakFromMistakes(repo)
    }

    fun speakCard(c: FlashcardItem) {
        val txt = when {
            c.isKanji -> c.kun.split("、", ",", " ").firstOrNull { it.isNotBlank() }
                ?.replace("(", "")?.replace(")", "")?.replace("（", "")?.replace("）", "")
                ?: c.on.split("、", ",", " ").firstOrNull { it.isNotBlank() }
                ?: c.front
            c.reading.isNotEmpty() -> c.reading
            else -> c.front
        }
        onSpeak(txt)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "words" to "Words",
                "kanji" to "Kanji",
                "verbs" to "Verbs",
                "mine" to "Mine (${store.mineDeck.size})",
                "weak" to "Weak (${store.weakWords.size})",
            ).forEach { (id, label) ->
                val act = deckId == id
                StatusPill(label, if (act) p.onAccent else p.textSecondary, if (act) p.accent else p.bgCard, if (act) p.accent else p.borderSubtle) {
                    deckId = id; revealed = false; extraLimit = 0
                }
            }
            StatusPill(if (jpToEn) "JP → EN" else "EN → JP", textColor = p.sakura) { jpToEn = !jpToEn }
            StatusPill("+10 New", textColor = p.jade) { extraLimit += 10 }
        }

        if (deckId == "kanji") {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("all" to "All", "N5" to "N5", "N4" to "N4", "N3" to "N3", "BAJAP101" to "Extra").forEach { (id, lbl) ->
                    val cnt = if (id == "all") repo.kanjiCards.size else repo.kanjiCards.count { it.level == id }
                    if (id == "all" || cnt > 0) {
                        val act = kanjiLevel == id
                        StatusPill("$lbl ($cnt)", if (act) p.onAccent else p.textSecondary, if (act) p.sakura else p.bgCard, if (act) p.sakura else p.borderSubtle) {
                            kanjiLevel = id; revealed = false; extraLimit = 0
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(999.dp)).background(p.bgElevated)) {
                Box(Modifier.fillMaxWidth(if (queue.isEmpty()) 1f else doneInSession.toFloat() / totalInitial).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(p.jade))
            }
            Text("$doneInSession / $totalInitial · $knownInDeck/${fullDeck.size} known", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = p.gold)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth().weight(1f).scale(cardScale).clip(RoundedCornerShape(26.dp))
                .background(p.bgElevated).border(1.5.dp, p.borderStrong, RoundedCornerShape(26.dp))
                .clickable(enabled = card != null) { if (!revealed) { revealed = true; speakCard(card!!) } else speakCard(card!!) }
                .padding(horizontal = 22.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (card == null) {
                val nextDue = remember(fullDeck, _v) { store.nextDueText(fullDeck) }
                val emptyTitle = when {
                    deckId == "mine" && store.mineDeck.isEmpty() -> "No custom cards yet"
                    deckId == "weak" && store.weakWords.isEmpty() -> "No weak words right now"
                    else -> "Deck caught up!"
                }
                val emptySub = when {
                    deckId == "mine" && store.mineDeck.isEmpty() -> "Tap any word in the Reader or Dictionary, then tap + Card."
                    deckId == "weak" && store.weakWords.isEmpty() -> "Miss a quiz, particle, or typing question and it shows up here."
                    nextDue.isNotEmpty() -> "Next review $nextDue · tap +10 New to keep studying."
                    else -> "Tap +10 New to continue, or switch decks."
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("済", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 54.sp, color = p.jade)
                    Text(emptyTitle, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = p.textPrimary)
                    Text(emptySub, fontFamily = NotoSansJp, fontSize = 13.5.sp, color = p.textSecondary, textAlign = TextAlign.Center)
                    if (deckId != "mine" && deckId != "weak" || fullDeck.size > doneInSession) {
                        TactileButton("+10 New Cards", { extraLimit += 10 }, containerColor = p.accent, contentColor = p.onAccent)
                    }
                }
            } else {
                val showEnFront = !jpToEn && !card.isKanji
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    StatusPill(card.tag.uppercase(), textColor = p.sakura, bgColor = p.bgCard)
                    // Front side ONLY (never leaks reading/romaji before reveal!)
                    Text(
                        text = if (showEnFront) card.gloss else card.front,
                        fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold,
                        fontSize = when { showEnFront -> 28.sp; card.front.length == 1 -> 84.sp; card.front.length <= 3 -> 54.sp; else -> 36.sp },
                        color = p.textPrimary, textAlign = TextAlign.Center,
                    )
                    AnimatedVisibility(visible = revealed, enter = fadeIn()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.width(220.dp).height(1.dp).background(p.borderSubtle))
                            if (showEnFront) {
                                Text(card.front, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = p.jade, textAlign = TextAlign.Center)
                            }
                            if (card.isKanji) {
                                val readLine = listOfNotNull(
                                    card.on.takeIf { it.isNotEmpty() }?.let { "On: $it" },
                                    card.kun.takeIf { it.isNotEmpty() }?.let { "Kun: $it" },
                                ).joinToString("   ").ifEmpty { card.reading }
                                if (readLine.isNotEmpty()) {
                                    Text(readLine, fontFamily = NotoSansJp, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = p.sakura, textAlign = TextAlign.Center)
                                }
                            } else if (card.reading.isNotEmpty()) {
                                val sameKana = card.reading == card.front
                                val rom = repo.toRomaji(card.reading)
                                Text(
                                    if (sameKana) rom else "${card.reading} · $rom",
                                    fontFamily = NotoSansJp, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = p.sakura, textAlign = TextAlign.Center,
                                )
                            }
                            if (!showEnFront) {
                                Text(card.gloss, fontFamily = NotoSerifJp, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, color = p.jade, textAlign = TextAlign.Center)
                            }
                            if (card.hook.isNotEmpty()) {
                                Text(card.hook, fontFamily = NotoSansJp, fontSize = 13.5.sp, lineHeight = 18.sp, color = p.textSecondary, textAlign = TextAlign.Center)
                            }
                            val kEntries = card.front.filter { repo.isKanji(it) }.mapNotNull { repo.kanjiMap[it.toString()] }.distinctBy { it.ch }.take(2)
                            if (kEntries.isNotEmpty() && !card.isKanji) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    kEntries.forEach { k ->
                                        Row(
                                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(k.ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = p.sakura)
                                            Text(k.meaning.split(";", ",").first().trim(), fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("Listen", textColor = p.accent, bgColor = p.bgCard) { speakCard(card) }
                        val firstK = card.front.firstOrNull { repo.strokesMap.containsKey(it.toString()) }?.toString()
                        if (firstK != null) StatusPill("✍ Strokes", textColor = p.sakura, bgColor = p.bgCard) { onWriteChar(firstK) }
                    }
                }
            }
        }

        if (card != null) {
            if (!revealed) {
                TactileButton("Show Answer", { revealed = true; speakCard(card) }, Modifier.fillMaxWidth(), p.accent, p.onAccent, height = 58.dp, fontSize = 15)
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple(1, "Again", p.hanko), Triple(2, "Hard", p.warn), Triple(3, "Good", p.jade), Triple(4, "Easy", p.accent)).forEach { (rating, label, col) ->
                        val ivl = store.previewInterval(card.id, rating)
                        val wasWeak = store.weakWords.containsKey(card.front)
                        Column(
                            modifier = Modifier
                                .weight(1f).height(64.dp).clip(RoundedCornerShape(14.dp))
                                .background(col.copy(alpha = 0.20f)).border(1.2.dp, col.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
                                .clickable {
                                    store.rateFlashcard(card, rating)
                                    revealed = false
                                    // Spec: Again requeues in 3 cards!
                                    queue = if (rating == 1) {
                                        val rest = queue.drop(1).toMutableList()
                                        rest.add(minOf(3, rest.size), card)
                                        rest
                                    } else queue.drop(1)
                                    onToast(
                                        when {
                                            rating == 1 -> "Requeued in 3 cards · flagged Weak"
                                            rating >= 3 && wasWeak -> "$label ($ivl) · cleared from Weak!"
                                            else -> "$label ($ivl) · +10 XP"
                                        }
                                    )
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.textPrimary)
                            Text(ivl, fontFamily = NotoSansJp, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, color = col)
                        }
                    }
                }
            }
        }
    }
}
