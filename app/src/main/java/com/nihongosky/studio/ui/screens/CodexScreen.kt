package com.nihongosky.studio.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.CloudClient
import com.nihongosky.studio.data.DocBlock
import com.nihongosky.studio.data.ProgressStore
import com.nihongosky.studio.data.StudyRepository
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp
import com.nihongosky.studio.ui.InteractiveJapaneseText
import com.nihongosky.studio.ui.RubyJapaneseFlow
import com.nihongosky.studio.ui.SegmentedPills
import com.nihongosky.studio.ui.StatusPill

@Composable
fun CodexScreen(
    repo: StudyRepository,
    store: ProgressStore,
    cloud: CloudClient,
    initialSub: String = "reader",
    selectedWord: String?,
    onSpeak: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
    onToast: (String) -> Unit,
    onFullScreenChanged: (Boolean) -> Unit,
) {
    var sub by remember(initialSub) { mutableStateOf(initialSub) }

    LaunchedEffect(sub) {
        when (sub) {
            "ref" -> cloud.track("formula_loupe", mapOf("panel" to "hayamihyo"))
            "trials" -> cloud.track("workspace_workbench", mapOf("view" to "exercises"))
            "stats" -> cloud.track("jtool_dash", mapOf("view" to "stats"))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            SegmentedPills(
                options = listOf("reader" to "Reader", "dict" to "Dict", "ref" to "Ref", "trials" to "Trials", "stats" to "Stats"),
                selectedId = sub,
                onSelect = { sub = it },
            )
        }
        when (sub) {
            "reader" -> ReaderView(repo, store, cloud, selectedWord, onSpeak, onOpenPopup)
            "dict" -> DictionaryView(repo, store, onSpeak, onOpenPopup, onToast)
            "ref" -> ReferenceTablesView(repo, store, selectedWord, onSpeak, onOpenPopup)
            "trials" -> TrialsHubView(repo, store, selectedWord, onSpeak, onOpenPopup, onToast, onFullScreenChanged)
            else -> ProgressScreen(repo, store, cloud, onToast)
        }
    }
}

@Composable
private fun ReaderView(
    repo: StudyRepository,
    store: ProgressStore,
    cloud: CloudClient,
    selectedWord: String?,
    onSpeak: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    val initialCh = remember(repo.chapters.size) {
        val maxCh = (repo.chapters.size - 1).coerceAtLeast(0)
        if (store.lastChapterIdx in 0..maxCh) store.lastChapterIdx else 2.coerceAtMost(maxCh)
    }
    var chIdx by remember(initialCh) { mutableIntStateOf(initialCh) }
    var secIdx by remember(initialCh) {
        mutableIntStateOf(
            if (store.lastChapterIdx == initialCh) {
                store.lastSectionIdx.coerceIn(0, (repo.chapters.getOrNull(initialCh)?.sections?.lastIndex ?: 0).coerceAtLeast(0))
            } else 0
        )
    }
    var sectionQuery by remember { mutableStateOf("") }
    val chapter = repo.chapters.getOrNull(chIdx) ?: return
    val section = chapter.sections.getOrNull(secIdx) ?: chapter.sections.firstOrNull() ?: return

    LaunchedEffect(chIdx, secIdx) {
        store.saveLastRead(chIdx, secIdx)
        cloud.track("chapter_open", mapOf("chapterId" to chapter.id, "sectionId" to section.id))
    }

    val searchHits = remember(sectionQuery, repo.loaded) {
        val q = sectionQuery.trim().lowercase()
        if (q.length < 2) emptyList()
        else buildList {
            repo.chapters.forEachIndexed { ci, ch ->
                ch.sections.forEachIndexed { si, s ->
                    val titleHit = s.title.lowercase().contains(q) || ch.title.lowercase().contains(q)
                    val bodyHit = !titleHit && s.blocks.any { b ->
                        b.text.lowercase().contains(q) || b.jp.lowercase().contains(q) || b.en.lowercase().contains(q) || b.ro.lowercase().contains(q)
                    }
                    if (titleHit || bodyHit) add(Triple(ci, si, "${ch.pill.ifEmpty { "Ch ${ch.number}" }} · ${s.title}"))
                }
            }
        }.take(12)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = sectionQuery,
                onValueChange = { sectionQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = p.textMuted) },
                placeholder = { Text("Search chapters & sections…", fontSize = 13.5.sp, color = p.textMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (searchHits.isNotEmpty()) {
            items(searchHits) { (ci, si, lbl) ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.bgElevated).border(1.dp, p.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .clickable { chIdx = ci; secIdx = si; sectionQuery = "" }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(lbl, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.textPrimary, modifier = Modifier.weight(1f))
                    Text("Jump →", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = p.accent)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repo.chapters.forEachIndexed { i, ch ->
                    val sel = i == chIdx
                    StatusPill(ch.pill.ifEmpty { "Ch ${ch.number}" }, if (sel) p.onAccent else p.textSecondary, if (sel) p.accent else p.bgCard, if (sel) p.accent else p.borderSubtle) { chIdx = i; secIdx = 0 }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chapter.sections.forEachIndexed { j, s ->
                    val sel = j == secIdx
                    StatusPill(s.title.take(18), if (sel) p.sakura else p.textMuted, if (sel) p.bgElevated else p.bgCard, if (sel) p.sakura.copy(alpha = 0.6f) else p.borderSubtle) { secIdx = j }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill("Furi: ${store.furiMode.uppercase()}", textColor = p.sakura) { store.cycleFuriMode() }
                StatusPill(if (store.showRomaji) "Romaji ON" else "Romaji OFF", textColor = p.accent) { store.toggleRomaji() }
                StatusPill(if (store.coverEnglish) "EN Covered" else "EN Shown", textColor = if (store.coverEnglish) p.gold else p.textSecondary) { store.toggleCoverEnglish() }
                StatusPill("${(store.textScale * 100).toInt()}%", textColor = p.textSecondary) {
                    store.setScale(if (store.textScale >= 1.49f) 0.85f else store.textScale + 0.15f)
                }
                StatusPill("Track: ${store.trackingMode}", textColor = p.textSecondary) { store.cycleTracking() }
                StatusPill(
                    label = if (store.soundOnTap) "Tap Sound ON" else "Tap Sound OFF",
                    textColor = if (store.soundOnTap) p.jade else p.textMuted,
                    borderColor = if (store.soundOnTap) p.jade.copy(alpha = 0.5f) else p.borderSubtle,
                ) { store.toggleSoundOnTap() }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("PART ${chapter.number} · ${chapter.title.uppercase()}", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent)
                Text(section.title, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = p.textPrimary)
                Text("Tap any Japanese word anywhere below for instant meaning, audio & kanji breakdown.", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textMuted)
            }
        }
        items(section.blocks) { block ->
            RenderDocBlock(block, repo, store, selectedWord, onSpeak, onOpenPopup)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RenderDocBlock(
    b: DocBlock,
    repo: StudyRepository,
    store: ProgressStore,
    selectedWord: String?,
    onSpeak: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    val letterSpacing = when (store.trackingMode) { "tight" -> 0.sp; "airy" -> 1.8.sp; else -> 0.6.sp }
    // Default false so sentences & dialogues look calm and flowing like the user's site screenshots; tap 分 to expand!
    var showBreakdown by remember(b) { mutableStateOf(false) }
    var revealEn by remember(b, store.coverEnglish) { mutableStateOf(!store.coverEnglish) }
    val _v = store.version

    val handleTap: (String) -> Unit = { word ->
        if (store.soundOnTap) onSpeak(word)
        onOpenPopup(word)
    }

    when (b.type) {
        "h3", "h4", "h5" -> InteractiveJapaneseText(
            text = b.text, repo = repo, selectedWord = selectedWord, onWordTap = handleTap,
            fontSize = (if (b.type == "h3") 17 else 14).sp, fontWeight = FontWeight.Bold, color = p.gold,
            modifier = Modifier.padding(top = 6.dp),
        )
        "p" -> if (b.text.isNotEmpty()) InteractiveJapaneseText(
            text = b.text, repo = repo, selectedWord = selectedWord, onWordTap = handleTap,
            fontSize = 14.5.sp, lineHeight = 20.sp, fontFamily = NotoSansJp, fontWeight = FontWeight.Normal, color = p.textSecondary,
        )
        "callout" -> {
            val accent = when (b.variant.lowercase()) {
                "rule" -> Color(0xFF6366F1); "tip" -> Color(0xFFF59E0B); "warn" -> Color(0xFFEF4444)
                "culture" -> Color(0xFFEC4899); "try" -> Color(0xFF10B981); else -> p.accent
            }
            val hasContent = b.title.isNotEmpty() || b.text.isNotEmpty() || b.blocks.isNotEmpty()
            if (hasContent) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
                        .background(accent.copy(alpha = 0.09f)),
                ) {
                    Box(Modifier.width(3.5.dp).fillMaxHeight().background(accent))
                    Column(
                        modifier = Modifier.weight(1f).padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (b.title.isNotEmpty()) {
                            Text(
                                text = b.title.uppercase(),
                                fontFamily = NotoSansJp,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                letterSpacing = 0.7.sp,
                                color = accent,
                            )
                        }
                        if (b.text.isNotEmpty()) {
                            InteractiveJapaneseText(
                                text = b.text, repo = repo, selectedWord = selectedWord, onWordTap = handleTap,
                                fontSize = 14.5.sp, lineHeight = 22.sp, fontFamily = NotoSansJp, fontWeight = FontWeight.Normal, color = p.textPrimary,
                            )
                        }
                        b.blocks.forEach { nested ->
                            RenderDocBlock(nested, repo, store, selectedWord, onSpeak, onOpenPopup)
                        }
                    }
                }
            }
        }
        "details" -> {
            var expanded by remember(b) { mutableStateOf(false) }
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.bgCard)
                    .border(1.dp, p.borderSubtle, RoundedCornerShape(12.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = b.title.ifEmpty { "Answers (tap to reveal)" },
                        fontFamily = NotoSansJp,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = p.gold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(if (expanded) "−" else "+", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.gold)
                }
                if (expanded) {
                    b.blocks.forEach { nested ->
                        RenderDocBlock(nested, repo, store, selectedWord, onSpeak, onOpenPopup)
                    }
                }
            }
        }
        "kcells" -> if (b.cells.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                b.cells.forEach { cell ->
                    val glyph = cell.takeWhile { it.code >= 0x3000 }
                    val ro = cell.removePrefix(glyph)
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable(enabled = glyph.isNotEmpty()) { handleTap(glyph) }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(glyph.ifEmpty { cell }, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = p.textPrimary)
                        if (ro.isNotEmpty()) Text(ro, fontFamily = NotoSansJp, fontSize = 11.5.sp, color = p.jade)
                    }
                }
            }
        }
        "sent", "dl" -> {
            val isDl = b.type == "dl"
            val tokens = remember(b.jp, _v) {
                if (showBreakdown) repo.segment(b.jp, store.knownWords.keys)
                    .filter { it.surface !in setOf("。", "、", "！", "？", "「", "」") }
                else emptyList()
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (isDl && b.speaker.isNotEmpty()) {
                    // Clean circular A/B speaker badge matching user's site screenshot #4!
                    val spkBg = if (b.speaker == "A") Color(0xFFB3A7DE) else Color(0xFFD99BB5)
                    Box(
                        modifier = Modifier.padding(top = 4.dp).size(26.dp).clip(CircleShape).background(spkBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(b.speaker, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF1A1614))
                    }
                } else {
                    // Subtle thin left rule matching screenshot #2 (`だいがくせいです。` / `じゅうきゅうさいです。`)
                    Box(Modifier.width(1.5.dp).heightIn(min = 56.dp).background(p.borderStrong))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        // Crisp Noto Sans JP inline ruby + rounded pill word highlight matching site!
                        RubyJapaneseFlow(
                            text = b.jp,
                            repo = repo,
                            selectedWord = selectedWord,
                            furiMode = store.furiMode,
                            knownWords = store.knownWords.keys,
                            onWordTap = handleTap,
                            fontSize = (18.5f * store.textScale).sp,
                            letterSpacing = letterSpacing,
                            fontWeight = FontWeight.SemiBold,
                            color = p.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        // Subtle muted minimal action icons (no loud pill clutter!)
                        Text(
                            text = "分",
                            fontFamily = NotoSansJp,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = if (showBreakdown) p.sakura else p.textMuted.copy(alpha = 0.72f),
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { showBreakdown = !showBreakdown }.padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Listen",
                            tint = p.textMuted.copy(alpha = 0.8f),
                            modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).clickable { onSpeak(b.jp) }.padding(5.dp),
                        )
                    }
                    // Optional expandable role-colored breakdown strip (toggled via 分)
                    if (showBreakdown && tokens.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                            tokens.take(14).forEach { tok ->
                                val (role, color) = classifySpecRole(tok.tag, tok.surface, tok.found)
                                val showRuby = tok.reading.isNotEmpty() && when (store.furiMode) { "off" -> false; "smart" -> !tok.known; else -> true }
                                Column(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(8.dp)).clickable { handleTap(tok.surface) },
                                ) {
                                    Box(Modifier.fillMaxWidth().height(3.dp).background(color))
                                    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        if (showRuby && tok.kanjiHead.any { repo.isKanji(it) }) {
                                            Text(tok.reading, fontFamily = NotoSansJp, fontSize = 11.sp, color = p.sakura, lineHeight = 11.sp)
                                        }
                                        Text(tok.surface, fontFamily = NotoSansJp, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = p.textPrimary)
                                        Text(role, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = color)
                                    }
                                }
                            }
                        }
                    }
                    // Italic sage-jade romaji line matching user's site screenshots!
                    if (store.showRomaji && b.ro.isNotEmpty()) {
                        Text(b.ro, fontFamily = NotoSerifJp, fontStyle = FontStyle.Italic, fontSize = 13.5.sp, color = p.jade)
                    }
                    if (b.en.isNotEmpty()) {
                        Text(
                            text = b.en, fontFamily = NotoSansJp, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, color = p.textSecondary,
                            modifier = Modifier.then(if (!revealEn) Modifier.blur(6.dp) else Modifier).clickable { revealEn = !revealEn },
                        )
                    }
                }
            }
        }
        "list" -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            b.items.forEach {
                InteractiveJapaneseText(
                    text = "• $it", repo = repo, selectedWord = selectedWord, onWordTap = handleTap,
                    fontSize = 13.5.sp, lineHeight = 19.sp, fontFamily = NotoSansJp, fontWeight = FontWeight.Normal, color = p.textSecondary,
                )
            }
        }
        "table" -> if (b.rows.isNotEmpty()) {
            // Compute ONE shared colWidths array so every header and vertical divider aligns PIXEL-EXACTLY with its body cells!
            val colCount = maxOf(b.headers.size, b.rows.maxOfOrNull { it.size } ?: 0)
            val colWidths = remember(b.headers, b.rows, colCount) {
                (0 until colCount).map { ci ->
                    val hdrLen = b.headers.getOrNull(ci)?.length ?: 0
                    val maxBodyLen = b.rows.take(15).maxOfOrNull { it.getOrNull(ci)?.length ?: 0 } ?: 0
                    val peak = maxOf(hdrLen, maxBodyLen)
                    when {
                        peak <= 6 -> 104.dp
                        peak <= 14 -> 138.dp
                        peak <= 28 -> 174.dp
                        peak <= 50 -> 210.dp
                        else -> 236.dp
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(12.dp)).background(p.bgCard.copy(alpha = 0.72f)).border(1.dp, p.borderSubtle, RoundedCornerShape(12.dp)),
            ) {
                if (b.headers.isNotEmpty()) {
                    Row(Modifier.height(IntrinsicSize.Min).background(p.bgElevated), verticalAlignment = Alignment.CenterVertically) {
                        for (hi in 0 until colCount) {
                            if (hi > 0) Box(Modifier.fillMaxHeight().width(1.dp).background(p.borderSubtle))
                            Text(
                                text = b.headers.getOrNull(hi).orEmpty(),
                                fontFamily = NotoSansJp,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = p.gold,
                                modifier = Modifier.width(colWidths[hi]).padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = p.borderSubtle, thickness = 1.dp)
                }
                b.rows.forEachIndexed { rIdx, r ->
                    if (rIdx > 0) HorizontalDivider(color = p.borderSubtle, thickness = 0.9.dp)
                    Row(modifier = Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                        for (ci in 0 until colCount) {
                            if (ci > 0) Box(Modifier.fillMaxHeight().width(1.dp).background(p.borderSubtle))
                            val cell = r.getOrNull(ci).orEmpty()
                            val hasJp = cell.any { repo.isKana(it) || repo.isKanji(it) }
                            val isRomajiCol = !hasJp && ci == 1 && colCount >= 3
                            Box(modifier = Modifier.width(colWidths[ci]).padding(horizontal = 12.dp, vertical = 11.dp), contentAlignment = Alignment.CenterStart) {
                                if (hasJp && ci == 0) {
                                    RubyJapaneseFlow(
                                        text = cell,
                                        repo = repo,
                                        selectedWord = selectedWord,
                                        furiMode = "off",
                                        knownWords = store.knownWords.keys,
                                        onWordTap = handleTap,
                                        fontSize = 15.sp,
                                        letterSpacing = 0.3.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                    )
                                } else if (hasJp) {
                                    InteractiveJapaneseText(
                                        text = cell,
                                        repo = repo,
                                        selectedWord = selectedWord,
                                        onWordTap = handleTap,
                                        fontSize = 14.5.sp,
                                        lineHeight = 21.sp,
                                        fontFamily = NotoSansJp,
                                        fontWeight = FontWeight.Normal,
                                        jpFontWeight = FontWeight.SemiBold,
                                        color = p.textPrimary,
                                    )
                                } else {
                                    Text(
                                        text = cell,
                                        fontFamily = if (isRomajiCol) NotoSerifJp else NotoSansJp,
                                        fontStyle = if (isRomajiCol) FontStyle.Italic else FontStyle.Normal,
                                        fontWeight = if (isRomajiCol) FontWeight.Medium else FontWeight.Normal,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        color = if (isRomajiCol) p.jade else p.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun classifySpecRole(tag: String, surface: String, found: Boolean): Pair<String, Color> {
    if (!found) return "?" to Color(0xFF64748B)
    val t = tag.lowercase()
    return when {
        "particle" in t || surface in setOf("は", "が", "を", "に", "で", "へ", "も", "と", "の", "か") -> "PARTICLE" to Color(0xFF3B82F6)
        "verb" in t -> "VERB" to Color(0xFF10B981)
        "adj" in t -> "ADJ" to Color(0xFFF59E0B)
        "ending" in t || "copula" in t || surface in setOf("です", "でした", "ます") -> "ENDING" to Color(0xFFA855F7)
        "adverb" in t || "conj" in t -> "ADVERB" to Color(0xFF14B8A6)
        "demon" in t || "question" in t || (surface.startsWith("こ") && surface.length == 2) -> "POINTER" to Color(0xFFEC4899)
        else -> "NOUN" to Color(0xFF94A3B8)
    }
}

@Composable
private fun DictionaryView(
    repo: StudyRepository,
    store: ProgressStore,
    onSpeak: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    var q by remember { mutableStateOf("") }
    val (kanjiHits, wordHits) = remember(q, repo.loaded) { repo.searchDictionary(q) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = q, onValueChange = { q = it },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = p.textMuted) },
            placeholder = { Text("Search 5,638 words + 300 kanji (macron-folded)…", fontSize = 13.5.sp, color = p.textMuted) },
            singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (kanjiHits.isNotEmpty()) {
                item { Text("KANJI (${kanjiHits.size})", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.sakura) }
                items(kanjiHits) { k ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgElevated).border(1.dp, p.sakura.copy(alpha = 0.3f), RoundedCornerShape(14.dp)).clickable { onSpeak(k.ch); onOpenPopup(k.ch) }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(k.ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = p.sakura)
                        Column(Modifier.weight(1f)) {
                            Text("${k.meaning} · ${k.strokeCount} strokes", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.textPrimary)
                            Text("On: ${k.on.ifEmpty { "-" }} · Kun: ${k.kun.ifEmpty { "-" }}", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
                        }
                    }
                }
            }
            item { Text("WORDS (${wordHits.size})", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.accent) }
            items(wordHits) { w ->
                val inCards = store.hasInCards(w.surface, repo)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).clickable { onSpeak(w.surface); onOpenPopup(w.surface) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(w.surface, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = p.textPrimary)
                        Text("${w.reading} · ${repo.toRomaji(w.reading)}", fontFamily = NotoSerifJp, fontStyle = FontStyle.Italic, fontSize = 13.5.sp, color = p.jade)
                        Text(w.gloss, fontFamily = NotoSansJp, fontSize = 13.5.sp, color = p.textSecondary)
                    }
                    StatusPill(if (inCards) "✓ Card" else "+ Card", textColor = if (inCards) p.textSecondary else p.jade) {
                        val added = store.addToMine(w.surface, w.reading, w.gloss)
                        onToast(if (added) "Added ${w.surface} to Mine!" else "Already in your cards.")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceTablesView(
    repo: StudyRepository,
    store: ProgressStore,
    selectedWord: String?,
    onSpeak: (String) -> Unit,
    onOpenPopup: (String) -> Unit,
) {
    val p = LocalStudioPalette.current
    val groups = remember(repo.loaded) { listOf("All") + repo.refTables.map { it.group }.distinct() }
    var group by remember { mutableStateOf("All") }
    var expandedIdx by remember { mutableIntStateOf(0) }
    val filtered = repo.refTables.filter { group == "All" || it.group == group }

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                groups.forEach { g ->
                    val sel = g == group
                    StatusPill(g, if (sel) p.onAccent else p.textSecondary, if (sel) p.accent else p.bgCard, if (sel) p.accent else p.borderSubtle) { group = g; expandedIdx = 0 }
                }
            }
        }
        items(filtered.size) { i ->
            val tbl = filtered[i]
            val open = expandedIdx == i
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgCard).border(1.dp, if (open) p.accent.copy(alpha = 0.5f) else p.borderSubtle, RoundedCornerShape(14.dp)).clickable { expandedIdx = if (open) -1 else i }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tbl.group.uppercase(), fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = p.sakura)
                        Text(tbl.name, fontFamily = NotoSerifJp, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = p.textPrimary)
                    }
                    Text(if (open) "−" else "+", color = p.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                if (open) {
                    tbl.blocks.forEach { b ->
                        RenderDocBlock(b, repo, store, selectedWord, onSpeak, onOpenPopup)
                    }
                }
            }
        }
    }
}
