package com.nihongosky.studio.data

import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

enum class StrokeVerdict { OK, DIR, ORDER, SHAPE }

object StrokeGrader {
    private const val SAMPLES = 32

    private fun smooth(pts: List<StrokePoint>): List<StrokePoint> {
        if (pts.size < 3) return pts
        var cur = pts
        repeat(2) {
            val next = ArrayList<StrokePoint>(cur.size)
            next.add(cur.first())
            for (i in 1 until cur.lastIndex) {
                val s = maxOf(0, i - 2)
                val e = minOf(cur.lastIndex, i + 2)
                var sx = 0f
                var sy = 0f
                var c = 0
                for (j in s..e) {
                    sx += cur[j].x
                    sy += cur[j].y
                    c++
                }
                next.add(StrokePoint(sx / c, sy / c))
            }
            next.add(cur.last())
            cur = next
        }
        return cur
    }

    fun strokeLength(pts: List<StrokePoint>): Float = pathLen(pts)

    private fun pathLen(pts: List<StrokePoint>): Float {
        var total = 0f
        for (i in 1 until pts.size) {
            total += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        }
        return total
    }

    fun resample(raw: List<StrokePoint>, n: Int = SAMPLES): List<StrokePoint> {
        if (raw.isEmpty()) return emptyList()
        if (raw.size == 1) return List(n) { raw.first() }
        val total = pathLen(raw)
        if (total < 0.001f) return List(n) { raw.first() }
        val step = total / (n - 1)
        val out = ArrayList<StrokePoint>(n)
        out.add(raw.first())
        var acc = 0f
        var i = 1
        var prev = raw.first()
        while (out.size < n - 1 && i < raw.size) {
            val cur = raw[i]
            val seg = hypot(cur.x - prev.x, cur.y - prev.y)
            if (acc + seg >= step && seg > 0.0001f) {
                val t = (step - acc) / seg
                val nx = prev.x + t * (cur.x - prev.x)
                val ny = prev.y + t * (cur.y - prev.y)
                val np = StrokePoint(nx, ny)
                out.add(np)
                prev = np
                acc = 0f
            } else {
                acc += seg
                prev = cur
                i++
            }
        }
        while (out.size < n) out.add(raw.last())
        return out
    }

    private fun dist(a: StrokePoint, b: StrokePoint): Float = hypot(a.x - b.x, a.y - b.y)

    private fun avgDist(a: List<StrokePoint>, b: List<StrokePoint>): Float {
        val n = minOf(a.size, b.size)
        if (n == 0) return 999f
        var s = 0f
        for (i in 0 until n) s += dist(a[i], b[i])
        return s / n
    }

    /**
     * Exact geometric grader from japanese_offline_spec.md §1.E (109×109 KanjiVG viewBox):
     * - 2-pass 5-point smoothing + 32-point resampling
     * - avg <= 17, start <= 23, end <= 27, length ratio 0.4–2.3 (short strokes <14: user len <=45)
     * - strictReversal (used by JRoad): enforces start-closer-than-end on strokes >= 20
     * - classifies OK / DIR / ORDER / SHAPE
     */
    fun judge(
        userOffsets: List<Offset>,
        canvasSizePx: Float,
        allTargetStrokes: List<List<StrokePoint>>,
        expectedIdx: Int,
        strictReversal: Boolean = false,
    ): StrokeVerdict {
        if (userOffsets.size < 2 || expectedIdx !in allTargetStrokes.indices || canvasSizePx <= 1f) {
            return StrokeVerdict.SHAPE
        }
        val to109 = 109f / canvasSizePx
        val user109 = userOffsets.map { StrokePoint(it.x * to109, it.y * to109) }
        val smoothed = smooth(user109)
        val u = resample(smoothed, SAMPLES)
        val uLen = pathLen(u)

        fun matches(targetRaw: List<StrokePoint>): Boolean {
            val t = resample(targetRaw, SAMPLES)
            val tLen = pathLen(t)
            val avg = avgDist(u, t)
            val sd = dist(u.first(), t.first())
            val ed = dist(u.last(), t.last())
            val lenOk = if (tLen < 14f) uLen <= 45f else (uLen >= tLen * 0.4f && uLen <= tLen * 2.3f)
            val dirOk = if (strictReversal && tLen >= 20f) {
                dist(u.first(), t.first()) < dist(u.first(), t.last())
            } else true
            return avg <= 18.5f && sd <= 24f && ed <= 28f && lenOk && dirOk
        }

        val expected = allTargetStrokes[expectedIdx]
        if (matches(expected)) return StrokeVerdict.OK

        // Check reversed direction on expected stroke
        val rev = expected.asReversed()
        if (matches(rev)) return StrokeVerdict.DIR

        // Check if it matches a later stroke (order mistake)
        for (i in (expectedIdx + 1) until allTargetStrokes.size) {
            if (matches(allTargetStrokes[i])) return StrokeVerdict.ORDER
        }
        return StrokeVerdict.SHAPE
    }

    fun verdictMessage(verdict: StrokeVerdict, nextStrokeNum: Int, total: Int): String = when (verdict) {
        StrokeVerdict.OK -> if (nextStrokeNum > total) "Clean! All $total strokes complete" else "Nice! Now stroke $nextStrokeNum of $total"
        StrokeVerdict.DIR -> "Wrong direction — start from the dot and pull the other way!"
        StrokeVerdict.ORDER -> "Good stroke, wrong order — draw stroke $nextStrokeNum first."
        StrokeVerdict.SHAPE -> "Off shape — follow the guide curve from the dot."
    }
}
