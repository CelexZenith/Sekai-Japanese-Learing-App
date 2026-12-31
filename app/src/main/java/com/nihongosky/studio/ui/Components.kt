package com.nihongosky.studio.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.data.DayReceipt
import com.nihongosky.studio.data.PopupData
import com.nihongosky.studio.data.StudioTab
import com.nihongosky.studio.data.StudyRepository
import com.nihongosky.studio.theme.AllStudioPalettes
import com.nihongosky.studio.theme.LocalStudioPalette
import com.nihongosky.studio.theme.NotoSansJp
import com.nihongosky.studio.theme.NotoSerifJp

// Regex finding contiguous Japanese text runs (hiragana, katakana, kanji, prolonged mark, JP punctuation) inside mixed text
private val JP_RUN_REGEX = Regex("[\\u3040-\\u30FF\\u3400-\\u4DBF\\u4E00-\\u9FAFー。、！？「」]+")
private val JP_PUNCT_SET = setOf("。", "、", "！", "？", "「", "」", "・")

/**
 * Site-faithful inline Japanese line with:
 * - Crisp Noto Sans JP typography matching the reference screenshots
 * - Rounded indigo-slate pill highlight (`border-radius: 6dp`) around ONLY the tapped word (punctuation stays outside!)
 * - Optional inline okurigana <ruby> furigana directly above ONLY the kanji stem (`Off` / `On` / `Smart` hiding known words!)
 * - Zero clunky bordered boxes around words when idle — reads as clean, calm flowing Japanese prose!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RubyJapaneseFlow(
    text: String,
    repo: StudyRepository,
    selectedWord: String?,
    furiMode: String,
    knownWords: Set<String>,
    onWordTap: (String) -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 19.sp,
    letterSpacing: TextUnit = 0.6.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    color: Color? = null,
) {
    val p = LocalStudioPalette.current
    val baseColor = color ?: p.textPrimary
    val highlightBg = Color(0xFF474263).copy(alpha = if (p.isDark) 0.88f else 0.25f)
    val groups = remember(text, knownWords) {
        // Split by explicit spaces in book HTML/JSON so natural phrase spacing stays identical to the site!
        text.split(" ", "　").filter { it.isNotEmpty() }.map { chunk ->
            repo.segment(chunk, knownWords)
        }
    }
    val hasAnyVisibleRuby = remember(groups, furiMode) {
        if (furiMode == "off") false else groups.any { g ->
            g.any { t ->
                t.reading.isNotEmpty() && t.kanjiHead.any { repo.isKanji(it) } && (furiMode == "on" || !t.known)
            }
        }
    }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalArrangement = Arrangement.spacedBy(if (hasAnyVisibleRuby) 6.dp else 2.dp, Alignment.Bottom),
    ) {
        groups.forEachIndexed { gIdx, tokens ->
            tokens.forEach { tok ->
                val isPunct = tok.surface in JP_PUNCT_SET
                val isSel = !isPunct && !selectedWord.isNullOrEmpty() && selectedWord == tok.surface
                val showRuby = !isPunct && tok.reading.isNotEmpty() && tok.kanjiHead.any { repo.isKanji(it) } &&
                    when (furiMode) { "off" -> false; "smart" -> !tok.known; else -> true }

                if (isPunct) {
                    Text(
                        text = tok.surface,
                        fontFamily = NotoSansJp,
                        fontWeight = fontWeight,
                        fontSize = fontSize,
                        color = baseColor,
                        modifier = Modifier.padding(bottom = 1.dp),
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSel) highlightBg else Color.Transparent)
                            .clickable { onWordTap(tok.surface) }
                            .padding(horizontal = if (isSel) 3.dp else 0.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (showRuby) {
                                Text(
                                    text = tok.reading,
                                    fontFamily = NotoSansJp,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = (fontSize.value * 0.48f).sp,
                                    lineHeight = (fontSize.value * 0.56f).sp,
                                    color = p.textSecondary.copy(alpha = 0.85f),
                                    maxLines = 1,
                                )
                            } else if (hasAnyVisibleRuby) {
                                Spacer(Modifier.height((fontSize.value * 0.56f).dp))
                            }
                            Text(
                                text = tok.kanjiHead,
                                fontFamily = NotoSansJp,
                                fontWeight = fontWeight,
                                fontSize = fontSize,
                                letterSpacing = letterSpacing,
                                color = if (isSel && p.isDark) Color.White else baseColor,
                                maxLines = 1,
                            )
                        }
                        if (tok.okurigana.isNotEmpty()) {
                            Text(
                                text = tok.okurigana,
                                fontFamily = NotoSansJp,
                                fontWeight = fontWeight,
                                fontSize = fontSize,
                                letterSpacing = letterSpacing,
                                color = if (isSel && p.isDark) Color.White else baseColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            if (gIdx < groups.lastIndex) {
                Spacer(Modifier.width((fontSize.value * 0.42f).dp))
            }
        }
    }
}

/**
 * Makes EVERY Japanese word inside mixed English/Japanese text (paragraphs, tables, lists, callouts, quizzes)
 * directly tappable inline — uses crisp Noto Sans JP for Japanese words and keeps punctuation clean outside highlights!
 */
@Composable
fun InteractiveJapaneseText(
    text: String,
    repo: StudyRepository,
    selectedWord: String?,
    onWordTap: (String) -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 15.sp,
    lineHeight: TextUnit = TextUnit.Unspecified,
    letterSpacing: TextUnit = 0.3.sp,
    fontFamily: FontFamily = NotoSerifJp,
    fontWeight: FontWeight = FontWeight.Normal,
    jpFontWeight: FontWeight = FontWeight.SemiBold,
    color: Color? = null,
    knownWords: Set<String> = emptySet(),
    underlineSubtle: Boolean = false,
) {
    val p = LocalStudioPalette.current
    val baseColor = color ?: p.textPrimary
    val highlightBg = Color(0xFF474263).copy(alpha = if (p.isDark) 0.88f else 0.25f)

    val annotated = remember(text, selectedWord, knownWords, p.id, underlineSubtle, jpFontWeight) {
        buildAnnotatedString {
            var cursor = 0
            JP_RUN_REGEX.findAll(text).forEach { match ->
                if (match.range.first > cursor) append(text.substring(cursor, match.range.first))
                val tokens = repo.segment(match.value, knownWords)
                if (tokens.isEmpty()) {
                    append(match.value)
                } else {
                    tokens.forEach { tok ->
                        val surf = tok.surface
                        if (surf in JP_PUNCT_SET) {
                            pushStyle(SpanStyle(fontFamily = NotoSansJp, fontWeight = jpFontWeight, color = baseColor))
                            append(surf)
                            pop()
                        } else {
                            val isSel = !selectedWord.isNullOrEmpty() && selectedWord == surf
                            val style = SpanStyle(
                                fontFamily = NotoSansJp,
                                fontWeight = jpFontWeight,
                                background = if (isSel) highlightBg else Color.Transparent,
                                color = if (isSel) (if (p.isDark) Color.White else p.textPrimary) else baseColor,
                                textDecoration = if (underlineSubtle && tok.found && !isSel) TextDecoration.Underline else TextDecoration.None,
                            )
                            val link = LinkAnnotation.Clickable(
                                tag = "jw:$surf",
                                styles = TextLinkStyles(style = style),
                                linkInteractionListener = { onWordTap(surf) },
                            )
                            withLink(link) { append(surf) }
                        }
                    }
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
    }

    Text(
        text = annotated,
        modifier = modifier,
        style = TextStyle(
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            fontSize = fontSize,
            lineHeight = if (lineHeight != TextUnit.Unspecified) lineHeight else fontSize * 1.50f,
            letterSpacing = letterSpacing,
            color = baseColor,
        ),
    )
}

@Composable
fun HankoSeal(text: String = "あ", size: Dp = 36.dp) {
    val p = LocalStudioPalette.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.30f))
            .background(p.hanko)
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(size * 0.30f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = NotoSerifJp,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.52f).sp,
            color = Color.White,
            lineHeight = (size.value * 0.56f).sp,
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    textColor: Color? = null,
    bgColor: Color? = null,
    borderColor: Color? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val p = LocalStudioPalette.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor ?: p.bgElevated)
            .border(1.dp, borderColor ?: p.borderSubtle, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = NotoSansJp,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = textColor ?: p.textSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TactileButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentColor: Color? = null,
    borderColor: Color? = null,
    height: Dp = 48.dp,
    fontSize: Int = 13,
    enabled: Boolean = true,
) {
    val p = LocalStudioPalette.current
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btnScale",
    )
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier
            .scale(scale)
            .height(height)
            .clip(shape)
            .background(if (enabled) (containerColor ?: p.accent) else p.bgSoft)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = NotoSansJp,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize.sp,
            color = if (enabled) (contentColor ?: p.onAccent) else p.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SegmentedPills(
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalStudioPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(p.bgCard)
            .border(1.dp, p.borderSubtle, RoundedCornerShape(13.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (id, label) ->
            val active = id == selectedId
            val bg by animateColorAsState(if (active) p.accent else Color.Transparent, label = "segBg")
            val fg by animateColorAsState(if (active) p.onAccent else p.textSecondary, label = "segFg")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .clickable { onSelect(id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = fg, maxLines = 1)
            }
        }
    }
}

@Composable
fun ProgressRing(progress: Float, label: String, size: Dp = 64.dp) {
    val p = LocalStudioPalette.current
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessVeryLow), label = "ring")
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            val inset = 4.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(p.borderSubtle, 0f, 360f, false, Offset(inset, inset), arcSize, style = stroke)
            drawArc(p.jade, -90f, 360f * anim, false, Offset(inset, inset), arcSize, style = stroke)
        }
        Text(label, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.jade)
    }
}

@Composable
fun HankoReceiptRow(days: List<DayReceipt>, modifier: Modifier = Modifier) {
    val p = LocalStudioPalette.current
    var selected by remember { mutableStateOf<DayReceipt?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(p.bgCard)
            .border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            days.forEachIndexed { idx, d ->
                val isToday = idx == days.lastIndex
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable { selected = if (selected?.dateKey == d.dateKey) null else d },
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    d.modesHit >= 2 -> p.hanko
                                    d.modesHit == 1 -> p.jade
                                    else -> if (isToday) p.bgElevated else p.bgSoft
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            d.modesHit >= 2 -> Text("済", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color.White)
                            d.modesHit == 1 -> Text("✓", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.onAccent)
                            d.total > 0 || isToday -> {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(
                                        color = if (d.total > 0) p.gold else p.sakura,
                                        style = Stroke(1.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))),
                                    )
                                }
                                Text("•", color = if (d.total > 0) p.gold else p.sakura, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                            }
                        }
                    }
                    Text(d.label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (isToday) p.sakura else p.textMuted)
                }
            }
        }
        val sel = selected
        Text(
            text = if (sel != null) {
                val st = when { sel.modesHit >= 2 -> "Hanko Seal!"; sel.modesHit == 1 -> "1 Goal Done"; sel.total > 0 -> "Partial"; else -> "Rest" }
                "${sel.dateKey} · $st · Road ${sel.road}/1 · Write ${sel.write}/5 · Cards ${sel.cards}/10 · Drills ${sel.drills}/8"
            } else "Tap any day for receipt · 2+ goals = Hanko seal (済)",
            fontFamily = NotoSansJp,
            fontSize = 11.5.sp,
            color = if (sel != null) p.textSecondary else p.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun KanaTile(
    glyph: String,
    sub: String,
    level: Int,
    due: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalStudioPalette.current
    val shape = RoundedCornerShape(14.dp)
    val bg = if (level == 0) p.bgSoft else p.bgElevated
    val border = when {
        level >= 5 -> p.gold.copy(alpha = 0.78f)
        level >= 3 -> p.jade.copy(alpha = 0.45f)
        else -> p.borderSubtle
    }
    val pipColor = when {
        level >= 5 -> p.gold
        level >= 3 -> p.jade
        else -> p.accent
    }
    Box(
        modifier = modifier
            .height(74.dp)
            .clip(shape)
            .background(bg)
            .border(if (level >= 5) 1.5.dp else 1.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 5.dp),
    ) {
        if (due) {
            Box(Modifier.align(Alignment.TopEnd).padding(end = 4.dp).size(7.dp).clip(CircleShape).background(p.accent))
        }
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            Text(glyph, fontFamily = NotoSerifJp, fontWeight = FontWeight.SemiBold, fontSize = if (glyph.length == 1) 23.sp else 17.sp, color = if (level == 0) p.textMuted else p.textPrimary, maxLines = 1)
            Text(
                text = sub,
                fontFamily = NotoSansJp,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                color = if (level >= 5) p.gold else p.textSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 0 until 5) {
                    Box(Modifier.width(7.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (i < level) pipColor else p.borderSubtle))
                }
            }
        }
    }
}

@Composable
fun FloatingBottomNav(activeTab: StudioTab, onSelect: (StudioTab) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalStudioPalette.current
    val haptics = LocalHapticFeedback.current
    Box(modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.bgSide.copy(alpha = 0.96f)).border(1.dp, p.borderStrong, RoundedCornerShape(22.dp)).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            StudioTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val bg by animateColorAsState(if (selected) p.accent.copy(alpha = 0.18f) else Color.Transparent, label = "navBg")
                Column(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(bg)
                        .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(tab) }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(tab.jp, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (selected) p.accent else p.textMuted)
                    Text(tab.label, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (selected) p.textPrimary else p.textMuted)
                }
            }
        }
    }
}

/**
 * Matches the reference site's crisp word popup card (`さようなら`, `きゅう`, `おはようございます`):
 * large Japanese surface + top-right speaker icon, reading + italic jade romaji, gloss, uppercase tag,
 * Kanji breakdown cards + Stroke order button when kanji exist, hairline divider, Mark as known + ✓ In your cards!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanjiBottomSheet(
    popup: PopupData,
    isKnown: Boolean,
    isInCards: Boolean,
    hasStrokeFor: (String) -> Boolean,
    onDismiss: () -> Unit,
    onSpeak: (String) -> Unit,
    onWriteChar: (String) -> Unit,
    onAddCard: () -> Unit,
    onToggleKnown: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.bgCard,
        scrimColor = Color.Black.copy(alpha = 0.45f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 4.dp).width(42.dp).height(4.dp).clip(RoundedCornerShape(999.dp)).background(p.borderStrong))
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = popup.surface,
                        fontFamily = NotoSansJp,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        color = p.textPrimary,
                        lineHeight = 36.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (popup.reading.isNotEmpty()) {
                            Text(popup.reading, fontFamily = NotoSansJp, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = p.textPrimary)
                        }
                        if (popup.romaji.isNotEmpty()) {
                            Text(popup.romaji, fontFamily = NotoSerifJp, fontStyle = FontStyle.Italic, fontSize = 15.sp, color = p.jade)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.bgElevated)
                        .border(1.dp, p.borderStrong, RoundedCornerShape(12.dp))
                        .clickable { onSpeak(popup.surface) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Listen", tint = p.accent, modifier = Modifier.size(20.dp))
                }
            }

            Text(popup.gloss, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = p.textPrimary)
            Text(popup.tag.uppercase(), fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, letterSpacing = 0.8.sp, color = p.textSecondary)

            // Kanji Breakdown Cards (when kanji exist inside the tapped word)
            popup.kanjiList.take(3).forEach { kj ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.bgElevated).border(1.dp, p.borderSubtle, RoundedCornerShape(14.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(kj.ch, fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 38.sp, color = p.sakura)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${kj.meaning} · ${kj.strokeCount} strokes", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.accent)
                        Text("On: ${kj.on.ifEmpty { "-" }} · Kun: ${kj.kun.ifEmpty { "-" }}", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = p.textSecondary)
                        if (kj.hook.isNotEmpty()) Text(kj.hook, fontFamily = NotoSansJp, fontSize = 12.5.sp, lineHeight = 15.sp, color = p.textSecondary)
                    }
                    if (hasStrokeFor(kj.ch)) {
                        StatusPill("✍ Write", textColor = p.sakura) { onWriteChar(kj.ch) }
                    }
                }
            }

            HorizontalDivider(color = p.borderSubtle, thickness = 1.dp, modifier = Modifier.padding(vertical = 4.dp))

            // Exact site-style bottom pill row: "Mark as known" + "✓ In your cards" / "+ Flashcards"
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TactileButton(
                    text = if (isKnown) "✓ Known" else "Mark as known",
                    onClick = onToggleKnown,
                    modifier = Modifier.weight(1f),
                    containerColor = if (isKnown) p.jade.copy(alpha = 0.22f) else p.bgElevated,
                    contentColor = if (isKnown) p.jade else p.textPrimary,
                    borderColor = if (isKnown) p.jade else p.borderStrong,
                    height = 44.dp,
                    fontSize = 12,
                )
                TactileButton(
                    text = if (isInCards) "✓ In your cards" else "+ Flashcards",
                    onClick = onAddCard,
                    modifier = Modifier.weight(1f),
                    containerColor = if (isInCards) p.bgElevated else p.jade,
                    contentColor = if (isInCards) p.textSecondary else p.onAccent,
                    borderColor = if (isInCards) p.borderSubtle else null,
                    height = 44.dp,
                    fontSize = 12,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreMenuSheet(
    currentThemeId: String,
    speechRate: Float,
    hasJapaneseVoice: Boolean,
    cloudSummary: String,
    cloudOnline: Boolean,
    cloudSignedIn: Boolean,
    updateStatus: String = "",
    hasUpdate: Boolean = false,
    onCheckUpdate: () -> Unit = {},
    onDownloadLatestApk: () -> Unit = {},
    onOpenTtsSettings: () -> Unit = {},
    onSyncNow: () -> Unit,
    onSelectTheme: (String) -> Unit,
    onCycleRate: () -> Unit,
    onOpenTrials: () -> Unit,
    onOpenProgress: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalStudioPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.bgElevated, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Studio Controls", fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = p.textPrimary)
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = p.bgCard, border = BorderStroke(1.dp, p.borderSubtle), onClick = onSyncNow) {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(when { !cloudOnline -> p.warn; cloudSignedIn -> p.jade; else -> p.accent }))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("CZs4DCache Cloud · bajap101", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.textPrimary)
                        Text(cloudSummary, fontFamily = NotoSansJp, fontSize = 12.sp, color = p.textSecondary)
                    }
                    StatusPill(if (cloudSignedIn) "Sync" else "Sign In", textColor = if (cloudSignedIn) p.jade else p.accent)
                }
            }
            Text("LIVE THEME (6 MODES)", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = p.sakura)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AllStudioPalettes.take(3).forEach { pal -> ThemeSwatchChip(pal.name, pal.bgCard, pal.hanko, pal.accent, pal.id == currentThemeId, Modifier.weight(1f)) { onSelectTheme(pal.id) } }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AllStudioPalettes.drop(3).forEach { pal -> ThemeSwatchChip(pal.name, pal.bgCard, pal.hanko, pal.accent, pal.id == currentThemeId, Modifier.weight(1f)) { onSelectTheme(pal.id) } }
            }
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = p.bgCard, border = BorderStroke(1.dp, p.borderSubtle), onClick = onCycleRate) {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = p.accent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Voice Speed", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.textPrimary)
                        Text(if (hasJapaneseVoice) "Device ja-JP TTS ready" else "Install ja-JP voice in Android TTS", fontFamily = NotoSansJp, fontSize = 12.5.sp, color = if (hasJapaneseVoice) p.textSecondary else p.warn)
                    }
                    StatusPill("${String.format("%.2g", speechRate)}×", textColor = p.accent)
                }
            }
            if (!hasJapaneseVoice) {
                TactileButton("Open Android TTS Settings →", onOpenTtsSettings, Modifier.fillMaxWidth(), p.warn.copy(alpha = 0.2f), p.warn, p.warn.copy(alpha = 0.55f), height = 42.dp, fontSize = 12)
            }
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = p.bgCard, border = BorderStroke(1.dp, if (hasUpdate) p.jade.copy(alpha = 0.6f) else p.borderSubtle), onClick = onCheckUpdate) {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("App Updates", fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = p.textPrimary)
                        Text(updateStatus.ifEmpty { "Check for newer version (Drive direct download)" }, fontFamily = NotoSansJp, fontSize = 12.sp, color = if (hasUpdate) p.jade else p.textSecondary)
                    }
                    StatusPill(if (hasUpdate) "Download" else "Check", textColor = if (hasUpdate) p.jade else p.accent)
                }
            }
            if (!hasUpdate) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "Direct APK download (Google Drive) ↗",
                        fontFamily = NotoSansJp,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = p.accent,
                        modifier = Modifier.clickable(onClick = onDownloadLatestApk).padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TactileButton("Trials & Papers", { onDismiss(); onOpenTrials() }, Modifier.weight(1f), p.bgCard, p.sakura, p.sakura.copy(alpha = 0.55f))
                TactileButton("Progress & Stats", { onDismiss(); onOpenProgress() }, Modifier.weight(1f), p.accent, p.onAccent)
            }
        }
    }
}

@Composable
private fun ThemeSwatchChip(name: String, bg: Color, hanko: Color, accent: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalStudioPalette.current
    Column(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(bg).border(if (selected) 2.dp else 1.dp, if (selected) accent else p.borderSubtle, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(hanko))
            Box(Modifier.size(12.dp).clip(CircleShape).background(accent))
        }
        Text(name, fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = if (bg.red + bg.green + bg.blue > 1.8f) Color(0xFF191716) else Color(0xFFF3F1EC))
    }
}
