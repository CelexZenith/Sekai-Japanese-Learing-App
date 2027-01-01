package com.nihongosky.studio.data

data class WordEntry(
    val surface: String,
    val reading: String,
    val gloss: String,
    val tag: String,
    val base: String = surface,
)

data class KanjiEntry(
    val ch: String,
    val meaning: String,
    val on: String,
    val kun: String,
    val hook: String,
    val strokeCount: Int,
    val level: String = "",
    val category: String = "",
    val usedInCount: Int = 0,
    val prerequisites: List<String> = emptyList(),
)

data class StrokePoint(val x: Float, val y: Float)

data class StrokeGlyph(
    val ch: String,
    val strokes: List<List<StrokePoint>>,
    val svgPaths: List<String> = emptyList(),
    val partIndices: List<Int> = emptyList(),
)

data class FlashcardItem(
    val id: String,
    val front: String,
    val reading: String,
    val gloss: String,
    val tag: String,
    val hook: String = "",
    val isKanji: Boolean = false,
    val on: String = "",
    val kun: String = "",
    val level: String = "",
)

data class Sm2State(
    val reps: Int = 0,
    val intervalDays: Int = 0,
    val ease: Float = 2.5f,
    val dueMs: Long = 0L,
    val lapses: Int = 0,
)

data class SentenceItem(
    val jp: String,
    val en: String,
    val ro: String,
    val chapter: Int = 0,
    val chunks: List<String> = emptyList(),
)

data class RubyPair(val kanji: String, val reading: String)

data class DocBlock(
    val type: String,
    val text: String = "",
    val title: String = "",
    val jp: String = "",
    val ro: String = "",
    val en: String = "",
    val speaker: String = "",
    val variant: String = "",
    val ruby: List<RubyPair> = emptyList(),
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val items: List<String> = emptyList(),
    val blocks: List<DocBlock> = emptyList(),
    val cells: List<String> = emptyList(),
)

data class CurriculumSection(
    val id: String,
    val title: String,
    val blocks: List<DocBlock>,
)

data class CurriculumChapter(
    val id: String,
    val number: Int,
    val title: String,
    val pill: String,
    val summary: String,
    val sections: List<CurriculumSection>,
)

data class RefTable(
    val group: String,
    val name: String,
    val blocks: List<DocBlock>,
)

data class McqItem(
    val id: String,
    val chapter: String,
    val group: String,
    val topic: String,
    val stem: String,
    val options: List<String>,
    val correct: Int,
    val rationale: String,
)

data class MockExam(
    val id: String,
    val title: String,
    val subtitle: String,
    val durationMin: Int,
    val questionIds: List<String>,
    val kind: String = "",
    val totalMarks: Int = questionIds.size,
    val marksPerQuestion: Int = 1,
)

data class ExerciseItem(
    val id: String,
    val set: String,
    val chapter: String,
    val chapterTitle: String,
    val difficulty: String,
    val label: String,
    val questionBlocks: List<DocBlock>,
    val hint: String,
    val solutionBlocks: List<DocBlock>,
)

data class PaperMeta(
    val id: String,
    val exam: String,
    val slot: String,
    val date: String,
    val maxMarks: Int,
    val sem: String,
    val label: String,
)

data class PaperQuestion(
    val id: String,
    val paperId: String,
    val exam: String,
    val module: String,
    val subtopic: String,
    val label: String,
    val marks: Int,
    val questionBlocks: List<DocBlock>,
    val solutionBlocks: List<DocBlock>,
)

data class ClozeQuestion(
    val before: String,
    val after: String,
    val answer: String,
    val options: List<String>,
    val translation: String,
    val explanation: String,
    val fullJp: String = before + answer + after,
    val ro: String = "",
)

data class SentenceBuildQuestion(
    val en: String,
    val targetChunks: List<String>,
    val bankChunks: List<String>,
    val ro: String,
    val fullJp: String,
    val chunkRomaji: Map<String, String> = emptyMap(),
)

data class ListeningQuestion(
    val kind: String, // wpick | wtype | spick
    val answer: String,
    val reading: String,
    val gloss: String,
    val options: List<String> = emptyList(),
    val optRomaji: Map<String, String> = emptyMap(),
)

data class TypingQuestion(
    val mode: String, // reading | kana | kanji
    val prompt: String,
    val subPrompt: String,
    val expectedReading: String,
    val expectedSurface: String,
    val candidates: List<String> = emptyList(),
)

data class RoadExercise(
    val kind: String, // S | T | W | P | R | M
    val target: String,
    val prompt: String,
    val sub: String,
    val answer: String,
    val options: List<String> = emptyList(),
    val pairs: List<Pair<String, String>> = emptyList(),
    val chars: List<String> = if (target.isNotEmpty()) listOf(target) else emptyList(),
    val speakText: String = target,
    val hard: Boolean = false,
    val retry: Boolean = false,
    val extraInfo: String = "",
    val romaji: String = "",
    val gloss: String = "",
    val isTwoWay: Boolean = false,
    val tab: String = "",
)

data class RoadLessonPlan(
    val tab: String,
    val focus: List<String>,
    val queue: List<RoadExercise>,
    val review: Boolean = false,
    val drill: Boolean = false,
    val pairKey: String? = null,
)

data class RoadCharResult(
    val ch: String,
    val before: Int,
    val after: Int,
    val credited: Boolean,
    val refreshed: Boolean,
    val slipped: Boolean,
    val nextDueDays: Int?,
    val acc: Float,
)

data class MixupOutcome(
    val cleared: Boolean,
    val clean: Boolean,
    val left: Int = 0,
    val improved: Boolean = false,
)

data class MixupPairEntry(
    val key: String,
    val a: String,
    val b: String,
    val slips: Int = 0,
    val seed: Boolean = false,
)

data class RoadSummary(
    val tab: String,
    val results: List<RoadCharResult>,
    val xpEarned: Int,
    val accuracyPct: Int,
    val review: Boolean,
    val drill: Boolean,
    val mixOutcome: MixupOutcome? = null,
    val suggestedPair: MixupPairEntry? = null,
)

data class CharMastery(
    val level: Int = 0,
    val dueMs: Long = 0L,
    val ease: Float = 1.0f,
    val seen: Int = 0,
    val misses: Int = 0,
)

data class WriteRecallState(
    val box: Int = 0,
    val dueMs: Long = 0L,
    val cleans: Int = 0,
    val lastMistakes: Int = 0,
)

data class SegmentedToken(
    val surface: String,
    val reading: String,
    val kanjiHead: String,
    val okurigana: String,
    val gloss: String,
    val tag: String,
    val baseKey: String,
    val known: Boolean,
    val found: Boolean,
)

data class PopupData(
    val surface: String,
    val reading: String,
    val romaji: String,
    val gloss: String,
    val tag: String,
    val baseKey: String,
    val kanjiList: List<KanjiEntry>,
)

data class DayReceipt(
    val dateKey: String,
    val label: String,
    val road: Int,
    val write: Int,
    val cards: Int,
    val drills: Int,
    val total: Int,
    val modesHit: Int, // 0 none, 1 check, 2+ Hanko seal!
)

data class KanjiFamilyMember(
    val ch: String,
    val level: String,
    val meaning: String,
    val shortMeaning: String,
    val reading: String,
    val speakReading: String,
    val on: String,
    val kun: String,
    val formula: String,
    val mnemonic: String,
    val rootStrokes: List<Int>,
    val audioId: String,
    val narration: String,
    val curated: Boolean,
)

data class KanjiFamily(
    val id: String,
    val root: String,
    val title: String,
    val colorHex: String,
    val tagline: String,
    val curated: Boolean,
    val seedInApp: Boolean,
    val members: List<KanjiFamilyMember>,
)

data class FamilyQuizQuestion(
    val prompt: String,
    val badge: String,
    val displayGlyph: String = "",
    val options: List<String>,
    val answer: String,
    val speakText: String,
    val explanation: String,
)

enum class StudioTab(val jp: String, val label: String) {
    ROAD("道", "Road"),
    WRITE("漢", "Kanji"),
    CARDS("札", "Cards"),
    PLAY("遊", "Play"),
    CODEX("典", "More"),
}
