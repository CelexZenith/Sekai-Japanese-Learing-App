package com.nihongosky.studio.data

object JapaneseIme {
    private val vowelMacrons = mapOf(
        'ā' to "aa", 'ī' to "ii", 'ū' to "uu", 'ē' to "ee", 'ō' to "ou",
        'Ā' to "aa", 'Ī' to "ii", 'Ū' to "uu", 'Ē' to "ee", 'Ō' to "ou",
    )

    private val defaultPunct = mapOf(
        "." to "。", "," to "、", "?" to "？", "!" to "！",
        "-" to "ー", "~" to "〜", "[" to "「", "]" to "」",
    )

    fun foldMacrons(input: String): String {
        val sb = StringBuilder()
        for (ch in input) sb.append(vowelMacrons[ch] ?: ch)
        return sb.toString()
    }

    fun convertRomajiToHiragana(
        input: String,
        table: Map<String, String>,
        punct: Map<String, String> = defaultPunct,
        flushTrailingN: Boolean = false,
    ): String {
        if (input.isEmpty()) return ""
        val src = foldMacrons(input)
        val out = StringBuilder()
        var i = 0
        while (i < src.length) {
            val ch = src[i]
            val lower = ch.lowercaseChar()
            // Preserve uppercase English words untouched
            if (ch.isUpperCase()) {
                out.append(ch)
                i++
                continue
            }
            // Punctuation
            val pHit = punct[ch.toString()] ?: defaultPunct[ch.toString()]
            if (pHit != null && ch !in listOf('-')) {
                out.append(pHit)
                i++
                continue
            }
            // Book's Hepburn assimilation: m before b/m/p -> ん (zembu, shimbun, jimmei)
            if (lower == 'm' && i + 1 < src.length && src[i + 1].lowercaseChar() in listOf('b', 'm', 'p')) {
                out.append('ん')
                i++
                continue
            }
            // Doubled consonant -> っ (except n)
            if (i + 1 < src.length && lower == src[i + 1].lowercaseChar() && lower in 'a'..'z' && lower !in listOf('a', 'i', 'u', 'e', 'o', 'n')) {
                out.append('っ')
                i++
                continue
            }
            // Special tch -> っ + ch
            if (lower == 't' && i + 2 < src.length && src[i + 1].lowercaseChar() == 'c' && src[i + 2].lowercaseChar() == 'h') {
                out.append('っ')
                i++
                continue
            }
            // nn or n' -> ん
            if (lower == 'n' && i + 1 < src.length) {
                val nxt = src[i + 1].lowercaseChar()
                if (nxt == 'n' || nxt == '\'') {
                    out.append('ん')
                    i += 2
                    continue
                }
                if (nxt !in listOf('a', 'i', 'u', 'e', 'o', 'y')) {
                    out.append('ん')
                    i++
                    continue
                }
            }
            // Try longest table match: 4, 3, 2, 1 (supports xtsu / ltsu!)
            var matched = false
            for (len in 4 downTo 1) {
                if (i + len <= src.length) {
                    val key = src.substring(i, i + len).lowercase()
                    val hit = table[key]
                    if (hit != null) {
                        out.append(hit)
                        i += len
                        matched = true
                        break
                    }
                }
            }
            if (!matched) {
                if (lower == 'n' && i == src.lastIndex && flushTrailingN) {
                    out.append('ん')
                } else {
                    out.append(ch)
                }
                i++
            }
        }
        return out.toString()
    }

    /**
     * Converts only trailing lowercase ASCII romaji run inside a note scratchpad,
     * leaving existing Japanese, numbers, spaces, and capitalized words untouched.
     */
    fun convertNoteTrailing(
        text: String,
        table: Map<String, String>,
        punct: Map<String, String>,
    ): String {
        if (text.isEmpty()) return text
        val converted = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch in 'a'..'z' || ch == '\'') {
                val start = i
                while (i < text.length && (text[i] in 'a'..'z' || text[i] == '\'')) i++
                val token = text.substring(start, i)
                converted.append(convertRomajiToHiragana(token, table, punct, flushTrailingN = false))
            } else {
                converted.append(ch)
                i++
            }
        }
        return converted.toString()
    }
}
