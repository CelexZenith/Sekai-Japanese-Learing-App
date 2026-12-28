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
                            is JSONObject -> {
                                val s = el.optString("s").ifEmpty { el.optString("w", el.optString("jp")) }
                                val g = el.optString("g").ifEmpty { el.optString("en") }
                                if (s.isNotEmpty()) add(s to g)
                            }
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
        val svgRoot = runCatching { readJson("strokes_svg.json") }.getOrNull()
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
            val svgObj = svgRoot?.optJSONObject(ch)
            val svgPaths = svgObj?.optJSONArray("s").toStringList()
            val pArr = svgObj?.optJSONArray("p") ?: obj.optJSONArray("p")
            val partIndices = buildList {
                if (pArr != null) {
                    for (i in 0 until pArr.length()) add(pArr.optInt(i, i))
                }
            }
            if (strokes.isNotEmpty()) {
                map[ch] = StrokeGlyph(
                    ch = ch,
                    strokes = strokes,
                    svgPaths = if (svgPaths.size == strokes.size) svgPaths else emptyList(),
                    partIndices = if (partIndices.size == strokes.size) partIndices else List(strokes.size) { it },
                )
            }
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
        val norm = input.map { kataToHira(it) }.joinToString("")
        val sb = StringBuilder()
        var i = 0
        var dbl = false
        while (i < norm.length) {
            val ch = norm[i]
            val nxt = norm.getOrNull(i + 1)
            if (ch == 'っ') {
                dbl = true
                i++
                continue
            }
            if (ch == 'ー') {
                if (sb.isNotEmpty()) sb.append(sb.last())
                i++
                continue
            }
            var r: String?
            val yoon = if (nxt != null) yoonMap[nxt.toString()] else null
            val base = kanaToRomaji[ch.toString()]
            if (yoon != null && base != null && base.endsWith('i')) {
                r = if (base == "shi" || base == "chi" || base == "ji") {
                    base.dropLast(1) + yoon.drop(1)
                } else {
                    base.dropLast(1) + yoon
                }
                i += 2
            } else {
                r = base
                i++
            }
            if (r == null) {
                sb.append(ch)
                dbl = false
                continue
            }
            if (dbl && r.isNotEmpty()) {
                r = (if (r[0] == 'c') 't' else r[0]) + r
                dbl = false
            }
            sb.append(r)
        }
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

    fun voicedPartner(ch: String): String? = voicedPartners(ch, if (ch.any { it.code in 0x30A1..0x30F6 }) "kata" else "hira").firstOrNull()

    fun voicedPartners(ch: String, script: String): List<String> {
        if (script != "hira" && script != "kata") return emptyList()
        if (ch.isEmpty()) return emptyList()
        val h = kataToHira(ch[0])
        val out = mutableListOf<Char>()
        vBase.indexOf(h).takeIf { it >= 0 && it < vDak.length }?.let { out.add(vDak[it]) }
        sBase.indexOf(h).takeIf { it >= 0 && it < sDak.length }?.let { out.add(sDak[it]) }
        vDak.indexOf(h).takeIf { it >= 0 && it < vBase.length }?.let { out.add(vBase[it]) }
        sDak.indexOf(h).takeIf { it >= 0 && it < sBase.length }?.let { out.add(sBase[it]) }
        return out.map { c -> if (script == "kata" && c.code in 0x3041..0x3096) (c.code + 0x60).toChar().toString() else c.toString() }
    }

    fun isLookalikePair(a: String, b: String): Boolean =
        kanjiLookalikes.any { it.contains(a) && it.contains(b) }

    data class RoadCharMeta(val label: String, val sub: String, val reading: String, val full: String, val speak: String)

    fun roadCharMeta(ch: String, script: String): RoadCharMeta {
        if (script != "kanji") {
            val r = if (ch == "を" || ch == "ヲ") "o" else toRomaji(ch)
            return RoadCharMeta(label = r, sub = r, reading = r, full = r, speak = ch)
        }
        val ki = kanjiMap[ch]
        val m = (ki?.meaning ?: "").split(";", ",", "(").firstOrNull()?.trim().orEmpty()
        val rdRaw = (ki?.kun?.ifEmpty { ki.on } ?: "").split("、", ",", " ").firstOrNull().orEmpty()
        val rd = rdRaw.replace("-", "").replace(".", "")
        val label = m.ifEmpty { rd }.ifEmpty { ch }
        val sub = if (m.isNotEmpty()) m else rd
        val speak = rd.ifEmpty { ch }.replace("(", "").replace(")", "").replace("（", "").replace("）", "")
        return RoadCharMeta(label = label, sub = sub, reading = rd, full = ki?.meaning.orEmpty(), speak = speak)
    }

    private fun weightedPick(pool: List<String>, count: Int, weightOf: (String) -> Float): List<String> {
        val rem = pool.toMutableList()
        val out = mutableListOf<String>()
        while (out.size < count && rem.isNotEmpty()) {
            val total = rem.sumOf { weightOf(it).toDouble() }.coerceAtLeast(0.001)
            var r = Math.random() * total
            var pickIdx = rem.lastIndex
            for (i in rem.indices) {
                r -= weightOf(rem[i]).toDouble()
                if (r <= 0.0) { pickIdx = i; break }
            }
            out.add(rem.removeAt(pickIdx))
        }
        return out
    }

    /**
     * Exact focus-set selection from jroad.js chooseFocus():
     * - LEARN: 2–3 random unmastered letters (2.5× due boost × up to 2.5× weak boost)
     * - Tile click: clicked letter + 1–2 unlearned neighbors (fallback: other unlearned, then mastered neighbors)
     * - REVIEW: most overdue letters first (top 8), weighted by weakBoost
     */
    fun chooseRoadFocus(
        script: String,
        store: ProgressStore,
        clicked: String? = null,
        review: Boolean = false,
    ): List<String> {
        val main = if (script == "kanji") orderedKanji.map { it.ch } else flatKana(script, includeDakuten = false)
        val dak = if (script == "kanji") emptyList() else flatKana(script, includeDakuten = true).filter { it !in main }
        val all = main + dak
        if (all.isEmpty()) return emptyList()
        val n = if (Math.random() < 0.5) 2 else 3

        if (review) {
            val due = all.filter { store.isCharDue(it) }.sortedBy { store.daysUntilDue(it) }.toMutableList()
            if (due.size < 2) {
                due.addAll(all.filter { store.charLevel(it) > 0 && it !in due })
            }
            val top = due.take(8)
            return if (top.isNotEmpty()) weightedPick(top, minOf(n, top.size)) { store.weakBoost(it) } else emptyList()
        }

        if (!clicked.isNullOrEmpty() && clicked in all) {
            val out = mutableListOf(clicked)
            val group = when {
                clicked in main -> main
                clicked in dak -> dak
                else -> all
            }
            val idx = group.indexOf(clicked)
            val near = buildList {
                for (d in 1..6) {
                    group.getOrNull(idx - d)?.let { add(it) }
                    group.getOrNull(idx + d)?.let { add(it) }
                }
            }
            val cands = (near.filter { store.charLevel(it) < 5 }.shuffled() +
                all.filter { it !in near && store.charLevel(it) < 5 }.shuffled() +
                near.shuffled())
            for (c in cands) {
                if (out.size >= n) break
                if (c != clicked && c !in out) out.add(c)
            }
            return out
        }

        val pool = main.filter { store.charLevel(it) < 5 }
            .ifEmpty { all.filter { store.charLevel(it) < 5 } }
            .ifEmpty { main.ifEmpty { all } }
        return weightedPick(pool, minOf(n, pool.size)) { ch ->
            (if (store.isCharDue(ch)) 2.5f else 1f) * store.weakBoost(ch)
        }
    }

    private data class RoadWord(val surface: String, val reading: String, val romaji: String, val gloss: String, val combo: Boolean = false)

    private fun roadWordBank(script: String): List<RoadWord> {
        val out = mutableListOf<RoadWord>()
        val seen = HashSet<String>()
        val noise = Regex("[〜~…・\\sA-Za-z0-9]")
        val src = buildList {
            addAll(allWords)
            if (script == "kata") {
                kataExtra.forEach { (w, g) -> add(WordEntry(w, w, g, "loan")) }
            }
        }
        for (w in src) {
            if (w.surface.isEmpty() || w.reading.isEmpty() || !seen.add(w.surface)) continue
            if (noise.containsMatchIn(w.surface)) continue
            if (w.tag.contains(" of ")) continue
            val okScript = when (script) {
                "hira" -> w.surface.length in 2..4 && w.surface.all { it.code in 0x3041..0x3096 }
                "kata" -> w.surface.length in 2..4 && w.surface.all { it.code in 0x30A1..0x30F6 || it == 'ー' }
                else -> w.surface.length in 2..4 && w.surface.any { isKanji(it) }
            }
            if (!okScript) continue
            val ro = toRomaji(if (script == "kanji") w.reading else w.surface)
            if (ro.isEmpty() || ro.any { it.code > 127 }) continue
            val gloss = w.gloss.split(";", "(").firstOrNull()?.trim().orEmpty()
            out.add(RoadWord(w.surface, w.reading, ro, gloss))
        }
        return out
    }

    private fun comboWords(focus: List<String>, script: String): List<RoadWord> {
        val f = focus.take(3)
        val seen = HashSet<String>()
        val out = mutableListOf<RoadWord>()
        fun push(chars: List<String>) {
            val s = chars.joinToString("")
            if (!seen.add(s)) return
            val ro = toRomaji(s).takeIf { it.isNotEmpty() && it.all { c -> c.code <= 127 } }
                ?: chars.joinToString("") { roadCharMeta(it, script).label }
            out.add(RoadWord(s, s, ro, "", combo = true))
        }
        fun perms(arr: List<String>): List<List<String>> {
            if (arr.size <= 1) return listOf(arr)
            val res = mutableListOf<List<String>>()
            arr.forEachIndexed { i, x ->
                perms(arr.filterIndexed { j, _ -> j != i }).forEach { p -> res.add(listOf(x) + p) }
            }
            return res
        }
        if (f.size >= 2) perms(f).forEach { push(it.take(2)) }
        if (f.size == 3) perms(f).forEach { push(it) }
        f.forEach { push(listOf(it, it)) }
        if (f.size >= 2) f.forEachIndexed { i, c -> push(listOf(c, f[(i + 1) % f.size], c)) }
        val sh = out.shuffled()
        return sh.filter { it.surface.toSet().size == it.surface.length } + sh.filter { it.surface.toSet().size != it.surface.length }
    }

    private fun wordDistractors(word: RoadWord, pool: List<String>, script: String, swapMap: Map<String, String>?, store: ProgressStore): List<String> {
        val chars = word.surface.map { it.toString() }
        val opts = mutableListOf(word.surface)
        val seen = hashSetOf(word.surface)
        fun add(cand: String): Boolean {
            if (cand.isEmpty() || cand.length != word.surface.length || !seen.add(cand)) return false
            if (script != "kanji" && toRomaji(cand) == word.romaji) return false
            opts.add(cand)
            return true
        }
        var swaps = 0
        chars.forEachIndexed { i, c ->
            val partner = swapMap?.get(c) ?: store.confusedPartnersFor(c).firstOrNull { it in pool }
            if (partner != null && swaps < 2) {
                val cp = chars.toMutableList()
                cp[i] = partner
                if (add(cp.joinToString(""))) swaps++
            }
        }
        if (chars.size > 1) add(chars.asReversed().joinToString(""))
        if (chars.size > 2) add((chars.drop(1) + chars.first()).joinToString(""))
        var tries = 0
        while (opts.size < 4 && tries++ < 120) {
            val cp = chars.toMutableList()
            var idx = (Math.random() * cp.size).toInt()
            if (script == "kanji" && cp[idx].none { isKanji(it) }) {
                val ki = cp.indexOfFirst { it.any { c -> isKanji(c) } }
                if (ki >= 0) idx = ki
            }
            val sims = lookalikesFor(cp[idx], script).filter { it in pool }
            val rep = if (sims.isNotEmpty() && Math.random() < 0.5) sims.random() else pool.random()
            if (rep == cp[idx]) continue
            cp[idx] = rep
            add(cp.joinToString(""))
        }
        while (opts.size < 4) {
            val pad = (0 until word.surface.length).joinToString("") { pool.randomOrNull() ?: chars[it] }
            if (!add(pad)) break
        }
        return opts.shuffled()
    }

    /**
     * FULL jroad.js Lesson Plan Generator (11–12 exercises, MIN_Q = 10):
     * - Kana:   S, T, S, T, W, P, S, T, W, S, W!
     * - Kanji:  S, T, R, T, W, P, M, T, W, R, W!, M
     * - Mix-up: S2, T, S2, T, W, P, S, S2, W, S, W!
     */
    fun buildRoadLessonPlan(
        script: String,
        store: ProgressStore,
        clicked: String? = null,
        review: Boolean = false,
        confusePair: Pair<String, String>? = null,
    ): RoadLessonPlan? {
        val isKanji = script == "kanji"
        val all = if (isKanji) orderedKanji.map { it.ch } else flatKana(script, includeDakuten = true)
        if (all.isEmpty()) return null

        val drill = confusePair != null && confusePair.first in all && confusePair.second in all
        val focus = if (drill) listOf(confusePair!!.first, confusePair.second)
        else chooseRoadFocus(script, store, clicked, review)
        if (focus.isEmpty()) return null

        val swapMap = if (drill) mapOf(confusePair!!.first to confusePair.second, confusePair.second to confusePair.first) else null
        val fSet = focus.toSet()
        val allowed = (fSet + all.filter { store.charLevel(it) > 0 }).toSet()

        fun makeSingle(ch: String, twoWay: Boolean): RoadExercise {
            val m = roadCharMeta(ch, script)
            val usedLabels = hashSetOf(m.label)
            val distractors = mutableListOf<String>()
            fun take(c: String?) {
                if (distractors.size >= 3 || c == null || c == ch || c in distractors || c !in all) return
                val lbl = roadCharMeta(c, script).label
                if (!usedLabels.add(lbl)) return
                distractors.add(c)
            }
            val partner = swapMap?.get(ch)
            if (partner != null) take(partner)
            val prompt = if (isKanji) "Select the kanji for “${m.label}”" else "Select the correct character for “${m.label}”"
            if (twoWay && distractors.isNotEmpty()) {
                return RoadExercise(
                    kind = "S", target = ch, prompt = prompt, sub = "", answer = ch,
                    options = (listOf(ch) + distractors).shuffled(),
                    chars = listOf(ch), speakText = m.speak, isTwoWay = true, tab = script,
                )
            }
            store.confusedPartnersFor(ch).filter { it in all }.take(2).forEach { take(it) }
            val sims = lookalikesFor(ch, script).filter { it in all }.shuffled().take(2)
            sims.forEach { take(it) }
            val idx = all.indexOf(ch)
            val near = buildList {
                for (d in 1..4) {
                    all.getOrNull(idx - d)?.let { add(it) }
                    all.getOrNull(idx + d)?.let { add(it) }
                }
            }.shuffled().take(3)
            near.forEach { take(it) }
            all.shuffled().forEach { take(it) }
            return RoadExercise(
                kind = "S", target = ch, prompt = prompt, sub = "", answer = ch,
                options = (listOf(ch) + distractors).shuffled(),
                chars = listOf(ch), speakText = m.speak, tab = script,
            )
        }

        val readingPool = if (isKanji) all.map { roadCharMeta(it, "kanji").reading }.filter { it.isNotEmpty() }.distinct() else emptyList()
        fun makeReading(ch: String): RoadExercise? {
            val m = roadCharMeta(ch, "kanji")
            if (m.reading.isEmpty()) return null
            val isKataR = m.reading.any { it.code in 0x30A1..0x30F6 }
            val pool = readingPool.filter { it != m.reading }
            val sameKind = pool.filter { r -> (r.any { it.code in 0x30A1..0x30F6 } == isKataR) && kotlin.math.abs(r.length - m.reading.length) <= 1 }.shuffled()
            val d = (sameKind + pool.shuffled()).distinct().take(3)
            if (d.size < 3) return null
            return RoadExercise(
                kind = "R", target = ch, prompt = "What is the reading of this kanji?", sub = "",
                answer = m.reading, options = (listOf(m.reading) + d).shuffled(),
                chars = listOf(ch), speakText = m.speak, extraInfo = m.full.ifEmpty { m.label }, tab = "kanji",
            )
        }

        fun makeMeaning(ch: String): RoadExercise? {
            val m = roadCharMeta(ch, "kanji")
            if (m.label.isEmpty() || m.label == ch) return null
            val seenL = hashSetOf(m.label)
            val d = mutableListOf<String>()
            for (c in all.shuffled()) {
                if (d.size >= 3 || c == ch) continue
                val l = roadCharMeta(c, "kanji").label
                if (l.isEmpty() || l == c || !seenL.add(l)) continue
                d.add(l)
            }
            if (d.size < 3) return null
            return RoadExercise(
                kind = "M", target = ch, prompt = "What does this kanji mean?", sub = "",
                answer = m.label, options = (listOf(m.label) + d).shuffled(),
                chars = listOf(ch), speakText = m.speak, extraInfo = m.reading, tab = "kanji",
            )
        }

        // Words strictly built from focus + already learned letters (t1), fallback t2 (kanji) or comboWords (kana)
        val wb = roadWordBank(script)
        val t1 = mutableListOf<RoadWord>()
        val t2 = mutableListOf<RoadWord>()
        for (w in wb) {
            val cs = w.surface.map { it.toString() }
            if (cs.none { it in fSet }) continue
            val inside = cs.all { c -> if (isKanji) (c.none { isKanji(it) } || c in allowed) else c in allowed }
            if (inside) t1.add(w) else if (isKanji) t2.add(w)
        }
        t1.shuffle(); t2.shuffle()
        val combos = if (isKanji) emptyList() else comboWords(focus, script)
        val usedWords = HashSet<String>()
        fun nextWord(prefer: String): RoadWord? {
            val lists = if (isKanji) listOf(t1, t2) else listOf(t1, combos)
            for (lst in lists) {
                val fresh = lst.filter { it.surface !in usedWords }
                if (fresh.isEmpty()) continue
                val picked = fresh.firstOrNull { it.surface.contains(prefer) } ?: fresh.first()
                usedWords.add(picked.surface)
                return picked
            }
            return null
        }

        fun makeWord(prefer: String, hard: Boolean): RoadExercise? {
            val w = nextWord(prefer) ?: return null
            val inWord = w.surface.map { it.toString() }.filter { it in fSet }.distinct().ifEmpty { listOf(prefer) }
            return RoadExercise(
                kind = "W", target = w.surface, prompt = "Select the correct characters for “${w.romaji}”",
                sub = if (w.gloss.isNotEmpty()) w.gloss else "",
                answer = w.surface, options = wordDistractors(w, all, script, swapMap, store),
                chars = inWord, speakText = w.reading.ifEmpty { w.surface },
                hard = hard, romaji = w.romaji, gloss = w.gloss, tab = script,
            )
        }

        fun makePairs(): RoadExercise? {
            val chars = focus.toMutableList()
            val labels = focus.map { roadCharMeta(it, script).label }.toMutableSet()
            if (!isKanji) {
                for (c in focus.shuffled()) {
                    for (v in voicedPartners(c, script)) {
                        val lb = roadCharMeta(v, script).label
                        if (chars.size < 4 && v !in chars && labels.add(lb)) {
                            chars.add(v)
                        }
                    }
                }
            }
            val seenL = HashSet<String>()
            val finalChars = chars.filter { seenL.add(roadCharMeta(it, script).label) }
            if (finalChars.size < 2) return null
            val pairs = finalChars.map { c -> c to roadCharMeta(c, script).label }
            val focusInPairs = focus.filter { it in finalChars }
            return RoadExercise(
                kind = "P", target = focus.first(), prompt = "Tap the matching pairs",
                sub = "", answer = "", pairs = pairs,
                chars = focusInPairs.ifEmpty { finalChars }, speakText = "", tab = script,
            )
        }

        val plan = when {
            drill -> listOf("S2", "T", "S2", "T", "W", "P", "S", "S2", "W", "S", "W!")
            isKanji -> listOf("S", "T", "R", "T", "W", "P", "M", "T", "W", "R", "W!", "M")
            else -> listOf("S", "T", "S", "T", "W", "P", "S", "T", "W", "S", "W!")
        }
        var sc = 0; var tc = 0; var wc = 0; var rc = 0; var mc = 0
        val queue = mutableListOf<RoadExercise>()
        for (slot in plan) {
            var ex: RoadExercise? = when {
                slot == "T" && tc < focus.size -> {
                    val tch = focus[tc++]
                    if (strokesMap.containsKey(tch)) {
                        val m = roadCharMeta(tch, script)
                        RoadExercise(
                            kind = "T", target = tch, prompt = "Trace the character",
                            sub = m.label, answer = tch, chars = listOf(tch),
                            speakText = m.speak, tab = script,
                        )
                    } else null
                }
                slot == "R" -> makeReading(focus[rc++ % focus.size])
                slot == "M" -> makeMeaning(focus[mc++ % focus.size])
                slot == "P" -> makePairs()
                slot == "W" || slot == "W!" -> makeWord(focus[wc++ % focus.size], slot == "W!")
                else -> null
            }
            if (ex == null) {
                val sch = focus[sc++ % focus.size]
                ex = makeSingle(sch, twoWay = (slot == "S2"))
            }
            queue.add(ex)
        }
        while (queue.size < 10) {
            queue.add(makeSingle(focus[sc++ % focus.size], twoWay = false))
        }
        for (c in focus) {
            if (queue.none { it.kind == "S" && it.target == c }) {
                val pos = 1 + (Math.random() * queue.size).toInt().coerceAtMost(queue.size - 1)
                queue.add(pos, makeSingle(c, twoWay = false))
            }
        }
        // Tag the last real word question as hard
        val lastW = queue.indexOfLast { it.kind == "W" }
        if (lastW >= 0) {
            for (i in queue.indices) {
                if (queue[i].kind == "W") queue[i] = queue[i].copy(hard = (i == lastW))
            }
        }
        val pk = if (drill) listOf(confusePair!!.first, confusePair.second).sorted().joinToString("|") else null
        return RoadLessonPlan(tab = script, focus = focus, queue = queue, review = review, drill = drill, pairKey = pk)
    }

    /** Backwards-compatible wrapper for any caller expecting List<RoadExercise>. */
    fun buildRoadLesson(
        focus: List<String>,
        script: String,
        store: ProgressStore,
    ): List<RoadExercise> = buildRoadLessonPlan(script, store, clicked = focus.firstOrNull())?.queue.orEmpty()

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
