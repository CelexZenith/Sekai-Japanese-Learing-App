package com.nihongosky.studio.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import com.nihongosky.studio.data.StrokeGlyph
import com.nihongosky.studio.data.StrokePoint
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

private val SVG_TOKEN_REGEX = Regex("""[MmCcSsLlHhVvQqZz]|[-+]?(?:\d*\.\d+|\d+)(?:[eE][-+]?\d+)?""")

/**
 * Parses an exact KanjiVG SVG path (`M/m/C/c/S/s/L/l/H/h/V/v/Q/q/Z/z`) into a native Compose
 * [Path] using true cubic Bézier curves (`cubicTo`), matching the web SVG rendering with zero
 * polygonal corners at any display resolution.
 */
fun parseSvgPathToComposePath(d: String, scale: Float): Path {
    val path = Path()
    if (d.isBlank()) return path
    val tokens = SVG_TOKEN_REGEX.findAll(d).map { it.value }.toList()
    var idx = 0
    var cmd = ' '
    var cx = 0f
    var cy = 0f
    var sx = 0f
    var sy = 0f
    var prevCtrlX = 0f
    var prevCtrlY = 0f
    var prevCmd = ' '

    fun isCmd(tok: String): Boolean = tok.length == 1 && tok[0].isLetter()
    fun nextFloat(): Float {
        if (idx >= tokens.size) return 0f
        return tokens[idx++].toFloatOrNull() ?: 0f
    }

    while (idx < tokens.size) {
        if (isCmd(tokens[idx])) {
            cmd = tokens[idx][0]
            idx++
        }
        when (cmd) {
            'M', 'm' -> {
                var x = nextFloat()
                var y = nextFloat()
                if (cmd == 'm') { x += cx; y += cy }
                cx = x; cy = y; sx = x; sy = y
                path.moveTo(cx * scale, cy * scale)
                prevCmd = cmd
                cmd = if (cmd == 'M') 'L' else 'l'
            }
            'L', 'l' -> {
                var x = nextFloat()
                var y = nextFloat()
                if (cmd == 'l') { x += cx; y += cy }
                cx = x; cy = y
                path.lineTo(cx * scale, cy * scale)
                prevCmd = cmd
            }
            'H', 'h' -> {
                val x = nextFloat()
                cx = if (cmd == 'h') cx + x else x
                path.lineTo(cx * scale, cy * scale)
                prevCmd = cmd
            }
            'V', 'v' -> {
                val y = nextFloat()
                cy = if (cmd == 'v') cy + y else y
                path.lineTo(cx * scale, cy * scale)
                prevCmd = cmd
            }
            'C', 'c' -> {
                var x1 = nextFloat(); var y1 = nextFloat()
                var x2 = nextFloat(); var y2 = nextFloat()
                var x = nextFloat(); var y = nextFloat()
                if (cmd == 'c') {
                    x1 += cx; y1 += cy
                    x2 += cx; y2 += cy
                    x += cx; y += cy
                }
                path.cubicTo(x1 * scale, y1 * scale, x2 * scale, y2 * scale, x * scale, y * scale)
                prevCtrlX = x2; prevCtrlY = y2
                cx = x; cy = y
                prevCmd = cmd
            }
            'S', 's' -> {
                var x2 = nextFloat(); var y2 = nextFloat()
                var x = nextFloat(); var y = nextFloat()
                if (cmd == 's') {
                    x2 += cx; y2 += cy
                    x += cx; y += cy
                }
                val x1: Float
                val y1: Float
                if (prevCmd == 'C' || prevCmd == 'c' || prevCmd == 'S' || prevCmd == 's') {
                    x1 = 2f * cx - prevCtrlX
                    y1 = 2f * cy - prevCtrlY
                } else {
                    x1 = cx; y1 = cy
                }
                path.cubicTo(x1 * scale, y1 * scale, x2 * scale, y2 * scale, x * scale, y * scale)
                prevCtrlX = x2; prevCtrlY = y2
                cx = x; cy = y
                prevCmd = cmd
            }
            'Q', 'q' -> {
                var x1 = nextFloat(); var y1 = nextFloat()
                var x = nextFloat(); var y = nextFloat()
                if (cmd == 'q') {
                    x1 += cx; y1 += cy
                    x += cx; y += cy
                }
                path.quadraticTo(x1 * scale, y1 * scale, x * scale, y * scale)
                prevCtrlX = x1; prevCtrlY = y1
                cx = x; cy = y
                prevCmd = cmd
            }
            'Z', 'z' -> {
                path.close()
                cx = sx; cy = sy
                prevCmd = cmd
            }
            else -> idx++ // Skip unexpected token safely
        }
    }
    return path
}

/**
 * Fallback smooth quadratic Bézier midpoint spline from sampled [StrokePoint]s,
 * used only if an SVG string is missing.
 */
fun smoothStrokePointsToPath(pts: List<StrokePoint>, scale: Float): Path {
    val path = Path()
    if (pts.isEmpty()) return path
    path.moveTo(pts[0].x * scale, pts[0].y * scale)
    if (pts.size == 1) {
        path.lineTo(pts[0].x * scale + 0.01f, pts[0].y * scale)
        return path
    }
    if (pts.size == 2) {
        path.lineTo(pts[1].x * scale, pts[1].y * scale)
        return path
    }
    for (i in 1 until pts.lastIndex) {
        val midX = (pts[i].x + pts[i + 1].x) * 0.5f * scale
        val midY = (pts[i].y + pts[i + 1].y) * 0.5f * scale
        path.quadraticTo(pts[i].x * scale, pts[i].y * scale, midX, midY)
    }
    val last = pts.last()
    path.lineTo(last.x * scale, last.y * scale)
    return path
}

/** Builds true cubic Bézier [Path]s for every stroke in [glyph] scaled to a square canvas. */
fun buildGlyphStrokePaths(glyph: StrokeGlyph, scale: Float): List<Path> =
    glyph.strokes.indices.map { i ->
        val d = glyph.svgPaths.getOrNull(i)
        if (!d.isNullOrBlank()) parseSvgPathToComposePath(d, scale)
        else smoothStrokePointsToPath(glyph.strokes[i], scale)
    }

/**
 * Converts live finger touch samples into a silky-smooth quadratic Bézier midpoint curve
 * (eliminating jagged straight-line corners during fast curves!).
 */
fun buildSmoothInkPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (points.size == 1) {
        path.lineTo(points[0].x + 0.1f, points[0].y)
        return path
    }
    if (points.size == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }
    for (i in 1 until points.lastIndex) {
        val curr = points[i]
        val next = points[i + 1]
        val midX = (curr.x + next.x) * 0.5f
        val midY = (curr.y + next.y) * 0.5f
        path.quadraticTo(curr.x, curr.y, midX, midY)
    }
    val last = points.last()
    path.lineTo(last.x, last.y)
    return path
}

/** Computes a stable initial tangent angle in degrees for the directional start arrow. */
fun startTangentAngleDeg(pts: List<StrokePoint>): Float {
    if (pts.size < 2) return 0f
    val p0 = pts.first()
    var target = pts.last()
    for (i in 1 until pts.size) {
        val p = pts[i]
        if (hypot(p.x - p0.x, p.y - p0.y) >= 4.5f) {
            target = p
            break
        }
    }
    return (atan2(target.y - p0.y, target.x - p0.x) * 180.0 / PI).toFloat()
}

/** Draws the crisp start circle + chevron direction arrow matching jroad.js. */
fun DrawScope.drawStartArrowBadge(
    pts: List<StrokePoint>,
    scale: Float,
    fillColor: Color,
    arrowColor: Color,
    haloAlpha: Float = 0.24f,
    radiusUnits: Float = 4.4f,
    pulseBoost: Float = 0f,
) {
    if (pts.isEmpty()) return
    val p0 = pts.first()
    val center = Offset(p0.x * scale, p0.y * scale)
    val r = radiusUnits * scale
    val deg = startTangentAngleDeg(pts)
    drawCircle(
        color = fillColor.copy(alpha = (haloAlpha + pulseBoost * 0.16f).coerceIn(0f, 0.55f)),
        radius = r * (1.55f + pulseBoost * 0.35f),
        center = center,
    )
    drawCircle(color = fillColor, radius = r, center = center)
    rotate(degrees = deg, pivot = center) {
        val w = r * 0.38f
        val chevron = Path().apply {
            moveTo(center.x - w * 0.7f, center.y - w)
            lineTo(center.x + w * 0.9f, center.y)
            lineTo(center.x - w * 0.7f, center.y + w)
        }
        drawPath(
            path = chevron,
            color = arrowColor,
            style = Stroke(width = (r * 0.34f).coerceAtLeast(1.8f), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Low-latency, zero-touch-slop gesture tracker for calligraphy tracing:
 * - Captures exact finger-down position immediately (zero slop delay!)
 * - Drains coalesced `historical` touch events for 120Hz silky-smooth curves
 * - Applies a jitter filter in 109-viewBox space (matching jroad.js `0.45`)
 * - Subtracts [padPx] immediately on capture so ink renders pixel-exact under the fingertip!
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.smoothTraceInput(
    key: Any?,
    key2: Any?,
    enabled: Boolean,
    padPx: Float,
    minStep109: Float = 0.5f,
    onStrokeStart: (Offset) -> Unit,
    onStrokePoint: (Offset) -> Unit,
    onStrokeEnd: (points: List<Offset>, drawLen109: Float, innerSizePx: Float) -> Unit,
    onStrokeCancel: () -> Unit,
): Modifier = this.pointerInput(key, key2, enabled) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        val innerSize = (size.width - padPx * 2f).coerceAtLeast(1f)
        val to109 = 109f / innerSize
        val minStepPx = minStep109 / to109
        val pts = ArrayList<Offset>(64)
        var drawLen109 = 0f

        fun toLocal(p: Offset): Offset = Offset(p.x - padPx, p.y - padPx)
        fun pushPoint(raw: Offset) {
            val local = toLocal(raw)
            val prev = pts.lastOrNull()
            if (prev != null) {
                val dx = local.x - prev.x
                val dy = local.y - prev.y
                val d = hypot(dx, dy)
                if (d < minStepPx) return
                drawLen109 += d * to109
            }
            pts.add(local)
            onStrokePoint(local)
        }

        val startLocal = toLocal(down.position)
        pts.add(startLocal)
        onStrokeStart(startLocal)

        val pointerId = down.id
        var finished = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
            if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                change.consume()
                // Include final touch-up point if distinct
                val endLocal = toLocal(change.position)
                val prev = pts.lastOrNull()
                if (prev != null) {
                    val d = hypot(endLocal.x - prev.x, endLocal.y - prev.y)
                    if (d >= minStepPx * 0.5f) {
                        drawLen109 += d * to109
                        pts.add(endLocal)
                    }
                }
                finished = true
                onStrokeEnd(pts.toList(), drawLen109, innerSize)
                break
            }
            // Drain all historical coalesced points for buttery-smooth high-speed curves!
            for (h in change.historical) {
                pushPoint(h.position)
            }
            pushPoint(change.position)
            change.consume()
        }
        if (!finished) onStrokeCancel()
    }
}
