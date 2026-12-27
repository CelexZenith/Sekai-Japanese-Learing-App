package com.nihongosky.studio.ui

import android.graphics.Paint
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlin.math.*

private val Night = Color(0xFF0F0E14)
private val Coral = Color(0xFFE14E60)
private val Sakura = Color(0xFFF4A6C0)
private const val KANA = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをんアカサタナハマヤラワ"

private val sekaiStrokes = listOf(
    "M14 43L87 39", "M49 17L49 64", "M69 20L69 64",
    "M50 62L69 62", "M29 23L29 77Q29 84 37 84L85 82"
)

private fun phase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun outCubic(x: Float) = 1f - (1f - x).pow(3)

/** Draw ON TOP of the home screen. 2.4 s, or 1.3 s with quick = true. */
@Composable
fun SekaiSplash(isReady: Boolean = true, quick: Boolean = false, onFinished: () -> Unit) {
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) == 0f
    }
    val time = remember { Animatable(if (still) 2100f else if (quick) 1100f else 0f) }
    val exit = remember { Animatable(0f) }
    val ready by rememberUpdatedState(isReady)
    val done by rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        if (!still) time.animateTo(2100f, tween((2100f - time.value).toInt(), easing = LinearEasing))
        snapshotFlow { ready }.first { it }
        if (!still) exit.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        done()
    }

    val paths = remember { sekaiStrokes.map { PathParser().parsePathString(it).toPath() } }
    val measure = remember { PathMeasure() }
    val ink = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }

    Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        val t = time.value
        val c = center
        val dp = 1.dp.toPx()
        drawRect(Night)
        fun polar(a: Float, d: Float) = c + Offset(cos(a) * d, sin(a) * d)

        // Warp-speed stars
        val warp = 1f - outCubic(phase(t, 0f, 800f))
        for (i in 0 until 70) {
            val a = i * 2.39996f
            val d = (40f + (i * 53) % 420) * dp * (0.7f + 0.3f * phase(t, 0f, 2100f))
            drawLine(
                Color.White.copy(alpha = 0.15f + (i % 5) * 0.09f),
                polar(a, d), polar(a, d + (2f + 90f * warp) * dp), 1.5f * dp, StrokeCap.Round
            )
        }

        // A world made of kana: flies in, spins, collapses
        val collapse = phase(t, 1150f, 1500f).pow(3)
        if (collapse < 1f) {
            val spin = t * 0.0022f + collapse * 4f
            val n = 96
            for (i in 0 until n) {
                val y = 1f - 2f * (i + 0.5f) / n
                val rr = sqrt(1f - y * y)
                val th = i * 2.39996f + spin
                val x = cos(th) * rr
                val z = sin(th) * rr
                val persp = 2.8f / (2.8f - z)
                val arrive = outCubic(phase(t, (i % 12) * 20f, 500f + (i % 12) * 20f))
                val reach = 132f * dp * (1f + 3f * (1f - arrive)) * (1f - collapse) * persp
                val px = c.x + (x * 0.92f + y * 0.39f) * reach
                val py = c.y + (y * 0.92f - x * 0.39f) * reach
                ink.color = (if (i % 5 == 0) Sakura else Color.White)
                    .copy(alpha = arrive * (0.2f + 0.4f * (z + 1f))).toArgb()
                ink.textSize = 17f * dp * persp * (1f - 0.6f * collapse)
                drawContext.canvas.nativeCanvas.drawText(KANA[i % KANA.length].toString(), px, py, ink)
            }
        }

        // Burst: glow, sun, shockwaves, sparks
        val burst = phase(t, 1470f, 2000f)
        if (burst > 0f) {
            val grow = outCubic(phase(t, 1470f, 1750f))
            val glow = 230f * dp * grow
            if (glow > 0f) drawCircle(
                Brush.radialGradient(listOf(Coral.copy(alpha = 0.6f), Color.Transparent), c, glow),
                glow, c
            )
            drawCircle(Coral, 86f * dp * grow, c)
            for (w in 0..1) {
                val k = phase(t, 1480f + w * 130f, 2000f + w * 100f)
                if (k > 0f && k < 1f) drawCircle(
                    Sakura.copy(alpha = 1f - k),
                    (90f + 260f * outCubic(k)) * dp, c, style = Stroke((6f * (1f - k) + 1f) * dp)
                )
            }
            for (i in 0 until 28) {
                val far = (90f + (110f + (i % 4) * 35f) * outCubic(burst)) * dp
                drawLine(
                    (if (i % 2 == 0) Sakura else Color.White).copy(alpha = 1f - burst),
                    polar(i * 0.2244f, far - 40f * dp * (1f - burst)), polar(i * 0.2244f, far),
                    3f * dp, StrokeCap.Round
                )
            }
        }

        // 世 slashes in, one stroke every 100 ms
        val unit = 1.12f * dp * (1f + 0.5f * exit.value)
        translate(c.x - 50f * unit, c.y - 51f * unit) {
            scale(unit, Offset.Zero) {
                paths.forEachIndexed { n, path ->
                    val start = 1520f + n * 100f
                    val k = outCubic(phase(t, start, start + 170f))
                    if (k > 0f) {
                        measure.setPath(path, false)
                        val length = measure.length
                        var d = 0f
                        while (d <= length * k) {
                            drawCircle(
                                Color.White.copy(alpha = 1f - exit.value),
                                5.2f - 2.2f * d / length, measure.getPosition(d)
                            )
                            d += 0.8f
                        }
                    }
                }
            }
        }

        // Exit: the world opens onto your home screen
        val out = exit.value
        if (out > 0f) {
            val hole = out * hypot(size.width, size.height) / 2f
            drawCircle(Color.Black, hole, c, blendMode = BlendMode.Clear)
            drawCircle(Sakura.copy(alpha = 1f - out), hole, c, style = Stroke(5f * dp))
        }
    }
}
