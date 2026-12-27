package com.nihongosky.studio.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class StudyRepository(private val context: Context) {

    var hiraMain: List<List<String?>> = emptyList()
    var hiraDakuten: List<List<String?>> = emptyList()
    var kataMain: List<List<String?>> = emptyList()
    var kataDakuten: List<List<String?>> = emptyList()
    var simGroups: List<String> = emptyList()
    var kanjiLookalikes: List<String> = emptyList()
    var kataExtra: List<Pair<String, String>> = emptyList() // 153 loanwords!
    var vBase: String = "かきくけこさしすせそたちつてとはひふへほ"
    var vDak: String = "がぎぐげござじずぜぞだぢづでどばびぶべぼ"
    var sBase: String = "はひふへほ"
    var sDak: String = "ぱぴぷぺぽ"

    var kanaToRomaji: Map<String, String> = emptyMap()
    var yoonMap: Map<String, String> = emptyMap()
    var romajiExceptions: Map<String, String> = emptyMap()
    var romajiToHira: Map<String, String> = emptyMap()
    var imePunct: Map<String, String> = emptyMap()
    var smallKanaDesc: Map<String, String> = emptyMap()
    var strokeColorsHex: List<String> = listOf("#6FA8FF", "#38C998", "#F4A5C0", "#F5B74C", "#A855F7", "#14B8A6")

    var particles: List<String> = emptyList()
    var particleTips: Map<String, String> = emptyMap()

    var wordsBySurface: Map<String, WordEntry> = emptyMap()
    var maxWordLen: Int = 16
    var allWords: List<WordEntry> = emptyList()
    var kanjiMap: Map<String, KanjiEntry> = emptyMap()
    var orderedKanji: List<KanjiEntry> = emptyList()
    var strokesMap: Map<String, StrokeGlyph> = emptyMap()

    var wordCards: List<FlashcardItem> = emptyList()
    var verbCards: List<FlashcardItem> = emptyList()
    var kanjiCards: List<FlashcardItem> = emptyList()

    var sentences: List<SentenceItem> = emptyList()
    var chapters: List<CurriculumChapter> = emptyList()
    var refTables: List<RefTable> = emptyList()
    var mcqs: List<McqItem> = emptyList()
    var mcqTopics: List<String> = emptyList()
    var mockExams: List<MockExam> = emptyList()

    var exercises: List<ExerciseItem> = emptyList()
    var papers: List<PaperMeta> = emptyList()
    var paperModules: List<String> = emptyList()
    var paperQuestions: List<PaperQuestion> = emptyList()

    var loaded: Boolean = false
        private set

    fun loadAll() {
        if (loaded) return
        loadRules()
        loadLexicon()
        loadStrokes()
        loadFlashcards()
        loadSentences()
        loadCurriculum()
        loadReference()
        loadQuizzes()
        loadWorkbooks()
        loaded = true
    }

    private fun readJson(file: String): JSONObject {
        val text = context.assets.open("bajap101/$file").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return JSONObject(text)
    }

    private fun parseGrid(arr: JSONArray?): List<List<String?>> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val row = arr.optJSONArray(i) ?: continue
                add(buildList {
                    for (j in 0 until row.length()) {
                        add(if (row.isNull(j)) null else row.optString(j).takeIf { it.isNotEmpty() && it != "null" })
                    }
                })
            }
        }
    }

    private fun loadRules() {
        val root = readJson("rules.json")
        root.optJSONObject("roadmap")?.let { rm ->
            hiraMain = parseGrid(rm.optJSONArray("HIRA_MAIN"))
            hiraDakuten = parseGrid(rm.optJSONArray("HIRA_DAKUTEN"))
            kataMain = parseGrid(rm.optJSONArray("KATA_MAIN"))
            kataDakuten = parseGrid(rm.optJSONArray("KATA_DAKUTEN"))
            simGroups = rm.optJSONArray("SIM").toStringList()
            kanjiLookalikes = rm.optJSONArray("KANJI_LOOKALIKES").toStringList()
            vBase = rm.optString("V_BASE", vBase)
            vDak = rm.optString("V_DAK", vDak)
            sBase = rm.optString("S_BASE", sBase)
            sDak = rm.optString("S_DAK", sDak)
            val ke = rm.optJSONArray("KATA_EXTRA")
            kataExtra = buildList {
                if (ke != null) {
                    for (i in 0 until ke.length()) {
                        val el = ke.opt(i)
                        when (el) {
                            is JSONArray -> if (el.length() >= 2) add(el.optString(0) to el.optString(1))
                            is JSONObject -> add(el.optString("w", el.optString("jp")) to el.optString("g", el.optString("en")))
                            is String -> add(el to toRomaji(el))
                        }
                    }
                }
            }
        }
        root.optJSONObject("particles")?.let { pt ->
            particles = pt.optJSONArray("particles").toStringList()
            particleTips = pt.optJSONObject("explanations").toStringMap()
        }
        root.optJSONObject("readerTools")?.let { rt ->
            kanaToRomaji = rt.optJSONObject("kanaToRomaji").toStringMap()
            yoonMap = rt.optJSONObject("yoonMap").toStringMap()
            romajiExceptions = rt.optJSONObject("romajiExceptions").toStringMap()
        }
        root.optJSONObject("typingIme")?.let { ti ->
            romajiToHira = ti.optJSONObject("romajiToHiragana").toStringMap()
            imePunct = ti.optJSONObject("punctuationMap").toStringMap()
        }
        root.optJSONObject("writingStudio")?.let { ws ->
            smallKanaDesc = ws.optJSONObject("smallKanaDescriptions").toStringMap()
            val cols = ws.optJSONArray("strokeComponentColors").toStringList()
            if (cols.isNotEmpty()) strokeColorsHex = cols
        }
    }

    private fun loadLexicon() {
        val root = readJson("lexicon.json")
        val wArr = root.optJSONArray("words")
        val wList = ArrayList<WordEntry>(wArr?.length() ?: 0)
        val wMap = HashMap<String, WordEntry>((wArr?.length() ?: 0) * 2)
        if (wArr != null) {
            for (i in 0 until wArr.length()) {
                val o = wArr.optJSONObject(i) ?: continue
                val s = o.optString("s")
                if (s.isEmpty()) continue
                val entry = WordEntry(
                    surface = s,
                    reading = o.optString("r"),
                    gloss = o.optString("g"),
                    tag = o.optString("t"),
                    base = o.optString("b").ifEmpty { s },
                )
                wList.add(entry)
                wMap.putIfAbsent(s, entry)
            }
        }
        allWords = wList
        wordsBySurface = wMap
        maxWordLen = (wMap.keys.maxOfOrNull { it.length } ?: 16).coerceIn(8, 24)

        val kObj = root.optJSONObject("kanji")
        val kMap = LinkedHashMap<String, KanjiEntry>()
        if (kObj != null) {
            val keys = kObj.keys()
            while (keys.hasNext()) {
                val ch = keys.next()
                val ko = kObj.optJSONObject(ch) ?: continue
                kMap[ch] = KanjiEntry(
                    ch = ch,
                    meaning = ko.optString("m"),
                    on = ko.optString("on"),
                    kun = ko.optString("kun"),
                    hook = ko.optString("h"),
                    strokeCount = ko.optInt("n", 0),
                )
            }
        }
        kanjiMap = kMap
        orderedKanji = kMap.values.toList()
    }

    private fun loadStrokes() {
        val root = readJson("strokes.json")
        val map = LinkedHashMap<String, StrokeGlyph>(root.length())
        val keys = root.keys()
        while (keys.hasNext()) {
            val ch = keys.next()
            val obj = root.optJSONObject(ch) ?: continue
            val ptsArr = obj.optJSONArray("pts") ?: continue
            val strokes = ArrayList<List<StrokePoint>>(ptsArr.length())
            for (i in 0 until ptsArr.length()) {
                val poly = ptsArr.optJSONArray(i) ?: continue
                val pts = ArrayList<StrokePoint>(poly.length())
                for (j in 0 until poly.length()) {
                    val p = poly.optJSONArray(j) ?: continue
                    pts.add(StrokePoint(p.optDouble(0, 0.0).toFloat(), p.optDouble(1, 0.0).toFloat()))
                }
                if (pts.isNotEmpty()) strokes.add(pts)
            }
            if (strokes.isNotEmpty()) map[ch] = StrokeGlyph(ch, strokes)
        }
        strokesMap = map
    }

    private fun parseCardList(arr: JSONArray?, isKanji: Boolean = false): List<FlashcardItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    FlashcardItem(
                        id = o.optString("id"),
                        front = o.optString("front"),
                        reading = o.optString("reading"),
                        gloss = o.optString("gloss"),
                        tag = o.optString("tag"),
                        hook = o.optString("hook"),
                        isKanji = isKanji || o.optBoolean("kanji", false),
                    )
                )
            }
        }
    }

    private fun loadFlashcards() {
        val root = readJson("flashcards.json")
        wordCards = parseCardList(root.optJSONArray("words"))
        verbCards = parseCardList(root.optJSONArray("verbs"))
        kanjiCards = parseCardList(root.optJSONArray("kanji"), isKanji = true)
    }

    private fun loadSentences() {
        val root = readJson("sentences.json")
        val arr = root.optJSONArray("all") ?: root.optJSONArray("extra") ?: return
        sentences = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val jp = o.optString("jp")
                if (jp.isEmpty()) continue
                add(
                    SentenceItem(
                        jp = jp,
                        en = o.optString("en"),
                        ro = o.optString("ro"),
                        chapter = o.optInt("ch", 0),
                        chunks = o.optJSONArray("ck").toStringList(),
                    )
                )
            }
        }
    }

    private fun parseBlocks(arr: JSONArray?): List<DocBlock> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rubyArr = o.optJSONArray("ruby")
                val ruby = buildList {
                    if (rubyArr != null) {
                        for (r in 0 until rubyArr.length()) {
                            val ro = rubyArr.optJSONObject(r) ?: continue
                            add(RubyPair(ro.optString("k"), ro.optString("r")))
                        }
                    }
                }
                val rowsArr = o.optJSONArray("rows")
                val rows = buildList {
                    if (rowsArr != null) {
                        for (r in 0 until rowsArr.length()) {
                            add(rowsArr.optJSONArray(r).toStringList())
                        }
                    }
                }
                add(
                    DocBlock(
                        type = o.optString("t"),
                        text = o.optString("text"),
                        title = o.optString("title"),
                        jp = o.optString("jp"),
                        ro = o.optString("ro"),
                        en = o.optString("en"),
                        speaker = o.optString("spk"),
                        variant = o.optString("variant", o.optString("kind")),
                        ruby = ruby,
                        headers = o.optJSONArray("headers").toStringList(),
                        rows = rows,
                        items = o.optJSONArray("items").toStringList(),
                        blocks = parseBlocks(o.optJSONArray("blocks")),
                        cells = o.optJSONArray("cells").toStringList(),
                    )
                )
            }
        }
    }

    private fun loadCurriculum() {
        val root = readJson("curriculum.json")
        val chArr = root.optJSONArray("chapters") ?: return
        chapters = buildList {
            for (i in 0 until chArr.length()) {
                val c = chArr.optJSONObject(i) ?: continue
                val secArr = c.optJSONArray("sections")
                val secs = buildList {
                    if (secArr != null) {
                        for (j in 0 until secArr.length()) {
                            val s = secArr.optJSONObject(j) ?: continue
                            add(CurriculumSection(s.optString("id"), s.optString("title"), parseBlocks(s.optJSONArray("blocks"))))
                        }
                    }
                }
                add(CurriculumChapter(c.optString("id"), c.optInt("number", i), c.optString("title"), c.optString("pill"), c.optString("summary"), secs))
            }
        }
    }

    private fun loadReference() {
        val root = readJson("reference.json")
        val arr = root.optJSONArray("tables") ?: return
        refTables = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(RefTable(o.optString("group"), o.optString("name"), parseBlocks(o.optJSONArray("blocks"))))
            }
        }
    }

    private fun loadQuizzes() {
        val root = readJson("quizzes.json")
        val mArr = root.optJSONArray("mcqs")
        mcqs = buildList {
            if (mArr != null) {
                for (i in 0 until mArr.length()) {
                    val o = mArr.optJSONObject(i) ?: continue
                    add(
                        McqItem(
                            id = o.optString("id"),
                            chapter = o.optString("chapter"),
                            group = o.optString("group"),
                            topic = o.optString("topic"),
                            stem = o.optString("stem"),
                            options = o.optJSONArray("options").toStringList(),
                            correct = o.optInt("correct", 0),
                            rationale = o.optString("rationale"),
                        )
                    )
                }
            }
        }
        mcqTopics = mcqs.map { it.topic }.filter { it.isNotEmpty() }.distinct().sorted()
        val eArr = root.optJSONArray("mockExams")
        mockExams = buildList {
            if (eArr != null) {
                for (i in 0 until eArr.length()) {
                    val o = eArr.optJSONObject(i) ?: continue
                    val ids = o.optJSONArray("ids").toStringList().ifEmpty { o.optJSONArray("questionIds").toStringList() }
                    val topics = o.optJSONArray("topics").toStringList()
                    val paperFilter = o.optString("paper")
                    val resolvedIds = if (ids.isNotEmpty()) ids else mcqs.filter { m ->
                        (topics.isEmpty() || m.topic in topics) && (paperFilter.isEmpty() || m.chapter == paperFilter)
                    }.take(o.optInt("count", 30)).map { it.id }
                    add(
                        MockExam(
                            id = o.optString("id", "mock-$i"),
                            title = o.optString("title", o.optString("name", "Mock Exam ${i + 1}")),
                            subtitle = o.optString("desc", o.optString("subtitle", "${resolvedIds.size} Q")),
                            durationMin = o.optInt("minutes", o.optInt("durationMin", 30)),
                            questionIds = resolvedIds,
                        )
                    )
                }
            }
        }
    }

    private fun loadWorkbooks() {
        val root = readJson("workbooks.json")
        exercises = buildList {
            val arr = root.optJSONArray("exercises") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    ExerciseItem(
                        id = o.optString("id"),
                        set = o.optString("set"),
                        chapter = o.optString("chapter"),
                        chapterTitle = o.optString("chapterTitle"),
                        difficulty = o.optString("difficulty", "guided"),
                        label = o.optString("label"),
                        questionBlocks = parseBlocks(o.optJSONArray("question_blocks")),
                        hint = o.optString("hint"),
                        solutionBlocks = parseBlocks(o.optJSONArray("solution_blocks")),
                    )
                )
            }
        }
        papers = buildList {
            val arr = root.optJSONArray("papers") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    PaperMeta(
                        id = o.optString("id"),
                        exam = o.optString("exam"),
                        slot = o.optString("slot"),
                        date = o.optString("date"),
                        maxMarks = o.optInt("max", 50),
                        sem = o.optString("sem"),
                        label = o.optString("label"),
                    )
                )
            }
        }
        paperModules = root.optJSONArray("paper_modules").toStringList()
        paperQuestions = buildList {
            val arr = root.optJSONArray("paper_questions") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    PaperQuestion(
                        id = o.optString("id", "pq-$i"),
                        paperId = o.optString("paper", o.optString("paperId")),
                        exam = o.optString("exam"),
                        module = o.optString("module", o.optString("mod")),
                        subtopic = o.optString("subtopic", o.optString("topic")),
                        label = o.optString("label", o.optString("title", "Question ${i + 1}")),
                        marks = o.optInt("marks", 10),
                        questionBlocks = parseBlocks(o.optJSONArray("question_blocks")),
                        solutionBlocks = parseBlocks(o.optJSONArray("solution_blocks")),
                    )
                )
            }
        }
    }

    fun isKanji(ch: Char): Boolean = ch.code in 0x4E00..0x9FAF || ch.code in 0x3400..0x4DBF
    fun isKana(ch: Char): Boolean = ch.code in 0x3040..0x30FF

    private fun kataToHira(ch: Char): Char =
        if (ch.code in 0x30A1..0x30F6) (ch.code - 0x60).toChar() else ch

    fun toRomaji(input: String): String {
        if (input.isEmpty()) return ""
        romajiExceptions[input.trim()]?.let { return it }
        val sb = StringBuilder()
        val norm = input.map { kataToHira(it) }.joinToString("")
        var i = 0
        while (i < norm.length) {
            val ch = norm[i]
            if (ch == 'っ' && i + 1 < norm.length) {
                val nxt = yoonMap[norm.substring(i + 1, minOf(i + 3, norm.length))] ?: kanaToRomaji[norm[i + 1].toString()]
                if (!nxt.isNullOrEmpty()) sb.append(if (nxt[0] == 'c') 't' else nxt[0])
                i++
                continue
            }
            if (i + 1 < norm.length) {
                val y = yoonMap[norm.substring(i, i + 2)]
                if (y != null) { sb.append(y); i += 2; continue }
            }
            val single = kanaToRomaji[ch.toString()]
            when {
                single != null -> sb.append(single)
                ch == 'ー' && sb.isNotEmpty() -> sb.append(sb.last())
                else -> sb.append(ch)
            }
            i++
        }
        // Labial assimilation: nb/nm/np -> mb/mm/mp
        return sb.toString()
            .replace("nb", "mb")
            .replace("nm", "mm")
            .replace("np", "mp")
    }

    /**
     * Exact DP lowest-cost tokenizer from jtools.js:
     * Matched word = +1 (+1.6 single kana to prefer multi-char words); unmatched char = +3.
     * Aligns trailing okurigana so furigana sits only over the kanji stem!
     */
    fun segment(rawText: String, knownSet: Set<String> = emptySet()): List<SegmentedToken> {
        val text = rawText.replace(" ", "").replace("　", "")
        val n = text.length
        if (n == 0) return emptyList()
        val dp = FloatArray(n + 1) { Float.MAX_VALUE }
        val back = IntArray(n + 1) { -1 }
        val match = arrayOfNulls<WordEntry>(n + 1)
        dp[0] = 0f

        for (i in 0 until n) {
            if (dp[i] == Float.MAX_VALUE) continue
            // Try dictionary words up to longest entry in lexicon (fixes phrases like おはようございます = 9 chars!)
            val maxLen = minOf(maxWordLen, n - i)
            for (len in maxLen downTo 1) {
                val sub = text.substring(i, i + len)
                val entry = wordsBySurface[sub]
                if (entry != null) {
                    val cost = if (len == 1 && isKana(sub[0])) 1.6f else 1f
                    if (dp[i] + cost < dp[i + len]) {
                        dp[i + len] = dp[i] + cost
                        back[i + len] = i
                        match[i + len] = entry
                    }
                }
            }
            val skipCost = if (text[i] in listOf('。', '、', '！', '？', '「', '」')) 0.5f else 3f
            if (dp[i] + skipCost < dp[i + 1]) {
                dp[i + 1] = dp[i] + skipCost
                back[i + 1] = i
                match[i + 1] = null
            }
        }

        val out = mutableListOf<SegmentedToken>()
        var cur = n
        while (cur > 0) {
            val prev = back[cur].coerceAtLeast(0)
            val surf = text.substring(prev, cur)
            val entry = match[cur]
            if (entry != null) {
                val (head, oku) = splitOkurigana(surf, entry.reading)
                val readHead = if (oku.isNotEmpty() && entry.reading.endsWith(oku)) {
                    entry.reading.removeSuffix(oku)
                } else entry.reading
                out.add(
                    SegmentedToken(
                        surface = surf,
                        reading = readHead,
                        kanjiHead = head,
                        okurigana = oku,
                        gloss = entry.gloss,
                        tag = entry.tag,
                        baseKey = entry.base,
                        known = knownSet.contains(entry.base) || knownSet.contains(surf),
                        found = true,
                    )
                )
            } else {
                out.add(
                    SegmentedToken(
                        surface = surf,
                        reading = "",
                        kanjiHead = surf,
                        okurigana = "",
                        gloss = "",
                        tag = "unknown",
                        baseKey = surf,
                        known = false,
                        found = false,
                    )
                )
            }
            cur = prev
        }
        return out.asReversed()
    }

    private fun splitOkurigana(surface: String, reading: String): Pair<String, String> {
        if (surface.none { isKanji(it) } || reading.isEmpty()) return surface to ""
        var sEnd = surface.length
        var rEnd = reading.length
        while (sEnd > 0 && rEnd > 0 && isKana(surface[sEnd - 1]) && kataToHira(surface[sEnd - 1]) == kataToHira(reading[rEnd - 1])) {
            sEnd--
            rEnd--
        }
        return surface.substring(0, sEnd) to surface.substring(sEnd)
    }

    fun lookupPopup(surface: String, fallbackReading: String = "", fallbackGloss: String = ""): PopupData {
        val clean = surface.trim().trim('。', '、', '？', '！', '「', '」', ' ', '・')
        val entry = wordsBySurface[clean]
            ?: wordsBySurface[clean.removeSuffix("を").removeSuffix("は").removeSuffix("が").removeSuffix("に").removeSuffix("で").removeSuffix("と")]
        val reading = fallbackReading.ifEmpty { entry?.reading ?: "" }.ifEmpty {
            kanjiMap[clean]?.kun?.ifEmpty { kanjiMap[clean]?.on ?: "" } ?: clean
        }
        val gloss = fallbackGloss.ifEmpty { entry?.gloss ?: "" }.ifEmpty {
            kanjiMap[clean]?.meaning ?: "Tap + Flashcards to save"
        }
        val seen = HashSet<String>()
        val kList = buildList {
            for (c in clean) {
                val s = c.toString()
                if (isKanji(c) && seen.add(s)) kanjiMap[s]?.let { add(it) }
            }
        }
        return PopupData(
            surface = clean,
            reading = reading,
            romaji = toRomaji(reading.ifEmpty { clean }),
            gloss = gloss,
            tag = entry?.tag ?: if (kList.isNotEmpty()) "kanji breakdown" else "word",
            baseKey = entry?.base ?: clean,
            kanjiList = kList,
        )
    }

    fun strokeChars(group: String): List<String> = when (group) {
        "hira" -> strokesMap.keys.filter { it.length == 1 && it[0].code in 0x3040..0x309F }
        "kata" -> strokesMap.keys.filter { it.length == 1 && it[0].code in 0x30A0..0x30FF }
        else -> strokesMap.keys.filter { it.length == 1 && isKanji(it[0]) }
    }

    fun lookalikesFor(ch: String, script: String): List<String> {
        val pool = if (script == "kanji") kanjiLookalikes else simGroups
        return pool.filter { it.contains(ch) }
            .flatMap { grp -> grp.map { it.toString() } }
            .filter { it != ch }
            .distinct()
    }

    fun voicedPartner(ch: String): String? {
        val vi = vBase.indexOf(ch)
        if (vi >= 0 && vi < vDak.length) return vDak[vi].toString()
        val di = vDak.indexOf(ch)
        if (di >= 0 && di < vBase.length) return vBase[di].toString()
        val si = sBase.indexOf(ch)
        if (si >= 0 && si < sDak.length) return sDak[si].toString()
        return null
    }

    /**
     * FULL Roadmap Lesson Generator matching jroad.js:
     * Mixes Single-char (S), LIVE KanjiVG Tracing (T), Multi-char Word w/ KATA_EXTRA (W),
     * Matching Pairs w/ voiced partners (P), Kanji Reading (R) & Kanji Meaning (M)!
     */
    fun buildRoadLesson(
        focus: List<String>,
        script: String,
        store: ProgressStore,
    ): List<RoadExercise> {
        val isKanji = script == "kanji"
        val pool = if (isKanji) orderedKanji.map { it.ch } else flatKana(script, includeDakuten = false)
        val out = mutableListOf<RoadExercise>()

        fun distractorsFor(ch: String, wantMeaning: Boolean = false): List<String> {
            val personal = store.confusedPartnersFor(ch)
            val sim = lookalikesFor(ch, script)
            val candChars = (personal + sim + pool.shuffled()).filter { it != ch }.distinct()
            if (isKanji && wantMeaning) {
                return candChars.mapNotNull { kanjiMap[it]?.meaning?.split(";", ",")?.firstOrNull()?.trim() }
                    .distinct().take(3)
            }
            return candChars.map { if (isKanji) (kanjiMap[it]?.kun?.ifEmpty { kanjiMap[it]?.on } ?: it) else toRomaji(it) }
                .distinct().take(3)
        }

        for (ch in focus.take(3)) {
            if (isKanji) {
                val kj = kanjiMap[ch]
                val reading = kj?.kun?.split(",", "、", " ")?.firstOrNull()?.ifEmpty { kj.on } ?: toRomaji(ch)
                val meaning = kj?.meaning?.split(";", ",")?.firstOrNull()?.trim() ?: ch
                // Kanji Reading MCQ
                val rOpts = (listOf(reading) + distractorsFor(ch, false).filter { it != reading }).distinct().take(4).shuffled()
                out.add(RoadExercise("R", ch, "How is this kanji read?", kj?.on?.let { "On: $it" } ?: "", reading, rOpts))
                // Kanji Meaning MCQ
                val mOpts = (listOf(meaning) + distractorsFor(ch, true).filter { it != meaning }).distinct().take(4).shuffled()
                out.add(RoadExercise("M", ch, "What does this kanji mean?", "Kanji · ${kj?.strokeCount ?: 0} strokes", meaning, mOpts))
            } else {
                val ro = toRomaji(ch)
                val opts = (listOf(ro) + distractorsFor(ch).filter { it != ro }).distinct().take(4).shuffled()
                out.add(RoadExercise("S", ch, "Which sound is this?", "Tap audio to listen", ro, opts))
            }

            // LIVE KanjiVG Stroke Tracing exercise right inside Roadmap!
            if (strokesMap.containsKey(ch)) {
                val sub = if (isKanji) {
                    val k = kanjiMap[ch]
                    "${k?.meaning ?: ""} · ${strokesMap[ch]?.strokes?.size ?: 0} strokes"
                } else "Trace “${toRomaji(ch)}” following the dot & direction"
                out.add(RoadExercise("T", ch, "Write $ch", sub, ch))
            }
        }

        // Multi-char Word Recognition (book lexicon + 153 KATA_EXTRA loanwords!)
        if (!isKanji && focus.isNotEmpty()) {
            val anchor = focus.first()
            val wordHit = if (script == "kata") {
                kataExtra.firstOrNull { it.first.contains(anchor) }
                    ?: allWords.firstOrNull { it.surface.contains(anchor) && it.surface.length in 2..6 }?.let { it.surface to it.gloss }
            } else {
                allWords.firstOrNull { it.surface.contains(anchor) && it.surface.length in 2..6 && it.surface.none { c -> isKanji(c) } }
                    ?.let { it.surface to it.gloss }
            }
            if (wordHit != null) {
                val (word, gloss) = wordHit
                val look = lookalikesFor(anchor, script).firstOrNull() ?: pool.firstOrNull { it != anchor } ?: anchor
                val wOpts = (listOf(word, word.replaceFirst(anchor, look)) + allWords.filter { it.surface.length in 2..5 && it.surface != word }.shuffled().take(2).map { it.surface })
                    .distinct().take(4).shuffled()
                out.add(RoadExercise("W", word, "Which word means “$gloss”?", "Watch out for look-alikes!", word, wOpts))
            }
        }

        // Matching Pairs exercise (kana includes voiced/semi-voiced partners!)
        val pairSeed = buildList {
            for (c in focus) {
                add(c)
                if (!isKanji) voicedPartner(c)?.let { add(it) }
            }
            addAll(pool.filter { it !in focus }.shuffled())
        }.distinct().take(4)
        if (pairSeed.size >= 3) {
            val pairs = pairSeed.map { c ->
                val right = if (isKanji) (kanjiMap[c]?.meaning?.split(";", ",")?.firstOrNull()?.trim() ?: c) else toRomaji(c)
                c to right
            }
            out.add(RoadExercise("P", focus.first(), "Tap matching pairs", "Connect left and right", "", pairs = pairs))
        }

        return out.take(12)
    }

    fun buildParticleQuestions(count: Int = 10, prioritizedJps: List<String> = emptyList()): List<ClozeQuestion> {
        val targets = particles.ifEmpty { listOf("は", "が", "を", "に", "で", "へ", "も", "と", "の", "か") }
        val out = mutableListOf<ClozeQuestion>()
        val prio = sentences.filter { it.jp.replace(" ", "") in prioritizedJps }.take(3)
        val pool = (prio + sentences.shuffled()).distinctBy { it.jp }
        for (s in pool) {
            if (out.size >= count) break
            val jp = s.jp.replace(" ", "")
            if (jp.length < 6 || jp.length > 28) continue
            for (p in targets) {
                val idx = jp.indexOf(p)
                if (idx in 1 until jp.length - 2) {
                    val opts = (listOf(p) + targets.filter { it != p }.shuffled().take(3)).shuffled()
                    out.add(
                        ClozeQuestion(
                            before = jp.substring(0, idx),
                            after = jp.substring(idx + 1),
                            answer = p,
                            options = opts,
                            translation = s.en,
                            explanation = particleTips[p] ?: "Pay attention to how $p links the surrounding words.",
                            fullJp = jp,
                        )
                    )
                    break
                }
            }
        }
        return out.ifEmpty {
            listOf(ClozeQuestion("公園", "本を読みます。", "で", listOf("は", "に", "で", "を"), "I read a book at the park.", particleTips["で"] ?: ""))
        }
    }

    fun buildSentenceQuestions(level: Int = 1, count: Int = 8): List<SentenceBuildQuestion> {
        val decoyCount = level.coerceIn(1, 3)
        val valid = sentences.filter { it.en.isNotEmpty() && it.jp.isNotEmpty() }.shuffled()
        val allChunksPool = sentences.flatMap { s ->
            if (s.chunks.isNotEmpty()) s.chunks else s.jp.split(" ", "　").filter { it.isNotBlank() }
        }.filter { it.length in 1..5 }.distinct()

        return buildList {
            for (s in valid) {
                if (size >= count) break
                val chunks = if (s.chunks.size >= 2) s.chunks else {
                    val sp = s.jp.split(" ", "　").filter { it.isNotBlank() && it != "。" }
                    if (sp.size >= 2) sp else segment(s.jp).map { it.surface }.filter { it !in setOf("。", "、", "！", "？", "「", "」") }
                }
                if (chunks.size !in 3..7) continue
                val decoys = allChunksPool.filter { it !in chunks }.shuffled().take(decoyCount)
                add(SentenceBuildQuestion(s.en, chunks, (chunks + decoys).shuffled(), s.ro, s.jp.replace(" ", "")))
            }
        }
    }

    fun buildTypingQuestions(mode: String, weakKeys: Set<String>, count: Int = 10): List<TypingQuestion> {
        val source = when (mode) {
            "reading", "kanji" -> {
                val base = allWords.filter { w -> w.surface.any { isKanji(it) } && w.reading.isNotEmpty() && w.gloss.isNotEmpty() }.distinctBy { it.surface }
                val weak = base.filter { it.surface in weakKeys }.shuffled()
                (weak + base.shuffled()).distinctBy { it.surface }.take(count)
            }
            else -> {
                val base = wordCards.filter { it.reading.isNotEmpty() && it.gloss.isNotEmpty() }
                val weak = base.filter { it.front in weakKeys }.shuffled()
                (weak + base.shuffled()).distinctBy { it.id }.take(count)
                    .map { WordEntry(it.front, it.reading, it.gloss, it.tag) }
            }
        }
        return source.map { w ->
            when (mode) {
                "reading" -> TypingQuestion("reading", w.surface, w.gloss, w.reading, w.surface)
                "kanji" -> {
                    val firstK = w.surface.firstOrNull { isKanji(it) }?.toString() ?: ""
                    val simChars = lookalikesFor(firstK, "kanji")
                    val dists = buildList {
                        simChars.take(2).forEach { sc -> add(w.surface.replaceFirst(firstK, sc)) }
                        addAll(allWords.filter { it.surface != w.surface && it.surface.any { c -> isKanji(c) } }.shuffled().take(4).map { it.surface })
                    }.filter { it != w.surface }.distinct().take(4)
                    TypingQuestion("kanji", w.gloss, "Type reading → pick kanji form", w.reading, w.surface, (listOf(w.surface) + dists).shuffled())
                }
                else -> TypingQuestion("kana", w.gloss, "Type the Japanese in romaji or kana", w.reading, w.surface)
            }
        }
    }

    fun buildAudioSlotWords(count: Int = 8): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val pool = allWords.filter { w ->
            w.surface.length in 2..4 && w.gloss.isNotEmpty() && w.surface.all { strokesMap.containsKey(it.toString()) }
        }.distinctBy { it.surface }.shuffled()
        for (w in pool) {
            if (out.size >= count) break
            out.add(w.surface to w.gloss)
        }
        return out.ifEmpty { orderedKanji.take(count).map { it.ch to it.meaning } }
    }

    fun flatKana(script: String, includeDakuten: Boolean): List<String> {
        val rows = when (script) {
            "hira" -> hiraMain + if (includeDakuten) hiraDakuten else emptyList()
            else -> kataMain + if (includeDakuten) kataDakuten else emptyList()
        }
        return rows.flatten().filterNotNull()
    }

    fun findMixupPairs(script: String): List<Pair<String, String>> {
        val src = if (script == "kanji") kanjiLookalikes else simGroups
        return src.filter { it.length >= 2 }.map { it[0].toString() to it[1].toString() }.take(8)
    }

    fun exampleWordsForChar(ch: String): List<WordEntry> =
        allWords.filter { it.surface.contains(ch) || it.reading.contains(ch) }.distinctBy { it.surface }.take(4)

    fun searchDictionary(query: String): Pair<List<KanjiEntry>, List<WordEntry>> {
        val q = JapaneseIme.foldMacrons(query.trim().lowercase())
        if (q.isEmpty()) return orderedKanji.take(6) to allWords.take(30)
        val kHits = orderedKanji.filter {
            it.ch.contains(q) || it.meaning.lowercase().contains(q) || it.on.contains(q) || it.kun.contains(q) ||
                toRomaji(it.kun).contains(q) || toRomaji(it.on).contains(q)
        }.take(8)
        val wHits = allWords.filter {
            it.surface.contains(q) || it.reading.contains(q) || it.gloss.lowercase().contains(q) ||
                JapaneseIme.foldMacrons(toRomaji(it.reading)).contains(q)
        }.distinctBy { it.surface }.take(40)
        return kHits to wHits
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList { for (i in 0 until length()) if (!isNull(i)) add(optString(i)) }
    }

    private fun JSONObject?.toStringMap(): Map<String, String> {
        if (this == null) return emptyMap()
        return buildMap { val ks = keys(); while (ks.hasNext()) { val k = ks.next(); put(k, optString(k)) } }
    }
}
