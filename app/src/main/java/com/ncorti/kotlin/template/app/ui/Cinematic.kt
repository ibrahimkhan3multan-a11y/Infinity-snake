package com.ncorti.kotlin.template.app.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.ncorti.kotlin.template.app.AppState
import com.ncorti.kotlin.template.app.ENTRY_TIME
import com.ncorti.kotlin.template.app.GameSession
import com.ncorti.kotlin.template.app.IntroState
import com.ncorti.kotlin.template.app.audio.Sfx
import com.ncorti.kotlin.template.app.game.TWO_PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.delay

private fun clamp01(x: Float) = if (x < 0f) 0f else if (x > 1f) 1f else x
private fun easeOut(x: Float): Float { val k = 1f - clamp01(x); return 1f - k * k * k }
private fun easeInOut(x: Float): Float { val k = clamp01(x); return k * k * (3f - 2f * k) }
private fun easeOutBack(x: Float): Float {
    val k = clamp01(x) - 1f
    return 1f + 2.4f * k * k * k + 1.4f * k * k
}
/** Maps [t] from the window [a, b] to 0..1. */
private fun win(t: Float, a: Float, b: Float) = clamp01((t - a) / (b - a))

private fun glowPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    textAlign = Paint.Align.CENTER
}

/** Draws centred text with a neon glow. Native canvas text carries no accessibility node, so UI tests never see it. */
private fun DrawScope.glowText(
    paint: Paint, text: String, x: Float, y: Float, size: Float, color: Color, glow: Color,
    alpha: Float, spacing: Float,
) {
    if (alpha <= 0.01f) return
    paint.textSize = size
    paint.letterSpacing = spacing
    paint.color = color.copy(alpha = alpha).toArgb()
    paint.setShadowLayer(size * 0.35f, 0f, 0f, glow.copy(alpha = alpha).toArgb())
    drawIntoCanvas { it.nativeCanvas.drawText(text, x, y, paint) }
}

// ------------------------------------------------------------------------------------------ match start

/**
 * The fly-in at the start of a match: black screen opens like a shutter into a letterbox, the camera
 * swoops down onto your snake, the arena's name fades in and out, then a big "GO!" with a flash.
 * It only draws (no touch handling), so the game underneath is playable the whole time.
 */
@Composable
fun EntryOverlay(session: GameSession) {
    val t = session.entryT
    if (t >= ENTRY_TIME) return
    val paint = remember { glowPaint() }
    val p = t / ENTRY_TIME
    val title = session.entryTitle
    val name = session.modeName.uppercase()
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val open = easeInOut(p / 0.4f)
        val away = easeInOut((p - 0.72f) / 0.28f)
        val bar = h * 0.5f * (1f - open) + h * 0.09f * open * (1f - away)
        if (bar > 0.5f) {
            drawRect(Color.Black, Offset.Zero, Size(w, bar))
            drawRect(Color.Black, Offset(0f, h - bar), Size(w, bar))
        }
        if (!title) return@Canvas
        val s = min(h * 0.085f, w * 0.075f)
        val fade = win(p, 0.12f, 0.3f) * (1f - win(p, 0.6f, 0.76f))
        val shrink = 1.25f - 0.25f * easeOut(win(p, 0.12f, 0.6f))
        glowText(paint, name, w / 2f, h * 0.5f, s * shrink, Neon.Cyan, Neon.Violet, fade, 0.22f)
        glowText(paint, "EAT  ·  GROW  ·  RULE THE ARENA", w / 2f, h * 0.5f + s * 1.1f, s * 0.36f, Neon.Text, Neon.Violet, fade * 0.85f, 0.18f)
        val g = win(p, 0.78f, 1f)
        if (g > 0f) {
            val pop = 1.9f - 0.9f * easeOut(g * 2.6f)
            glowText(paint, "GO!", w / 2f, h * 0.5f + h * 0.07f, h * 0.2f * pop, Color.White, Neon.Pink, (1f - g * g), 0.08f)
            drawRect(Color.White.copy(alpha = 0.28f * (1f - g)), Offset.Zero, size)
        }
    }
}

// ------------------------------------------------------------------------------------------ app launch

private const val INTRO_MS = 4600

/** The launch intro: warp-speed stars, a neon snake draws an infinity sign, the title slams in. Tap to skip. */
@Composable
fun IntroScreen(app: AppState) {
    // Driven by the frame clock. One slow frame never jumps the intro ahead (each frame advances at most 0.25 s), so a
    // busy device still shows every beat; tap or the Settings switch skips it.
    var progress by remember { mutableFloatStateOf(0f) }
    val paint = remember { glowPaint() }
    val stars = remember { buildStars() }
    val sparks = remember { buildSparks() }
    LaunchedEffect(Unit) {
        var last = -1L
        while (progress < 1f) {
            val now = withFrameNanos { it }
            if (last >= 0L) {
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.25f)
                progress = (progress + dt * 1000f / INTRO_MS).coerceAtMost(1f)
            }
            last = now
        }
        app.finishIntro()
    }
    LaunchedEffect(Unit) {
        delay((INTRO_MS * 0.5f).toLong())
        app.audio.play(Sfx.BOOM)
        app.vibrate(35)
    }
    DisposableEffect(Unit) { onDispose { IntroState.played = true } }
    Canvas(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { app.finishIntro() },
    ) {
        drawIntro(progress * INTRO_MS / 1000f, paint, stars, sparks)
    }
}

private class Star(val angle: Float, val phase: Float, val size: Float, val hue: Float)
private class Spark(val angle: Float, val speed: Float, val size: Float, val hue: Float)

private fun buildStars(): List<Star> {
    val r = Random(11)
    return List(150) { Star(r.nextFloat() * TWO_PI, r.nextFloat(), 0.6f + r.nextFloat() * 1.8f, r.nextFloat()) }
}

private fun buildSparks(): List<Spark> {
    val r = Random(5)
    return List(70) { Spark(r.nextFloat() * TWO_PI, 0.3f + r.nextFloat() * 0.9f, 1.5f + r.nextFloat() * 3.5f, r.nextFloat()) }
}

/** Colour along the snake: cyan head, through lime, orange and pink, to violet tail (f = 0 head .. 1 tail). */
private fun bodyColor(f: Float): Color = when {
    f < 0.3f -> mix(Neon.Cyan, Color(0xFFB6FF5C), f / 0.3f)
    f < 0.6f -> mix(Color(0xFFB6FF5C), Color(0xFFFFB347), (f - 0.3f) / 0.3f)
    f < 0.8f -> mix(Color(0xFFFFB347), Color(0xFFFF3DAA), (f - 0.6f) / 0.2f)
    else -> mix(Color(0xFFFF3DAA), Color(0xFF8B3DFF), (f - 0.8f) / 0.2f)
}

private fun DrawScope.drawIntro(t: Float, paint: Paint, stars: List<Star>, sparks: List<Spark>) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h * 0.46f
    val maxR = sqrt(cx * cx + h * h / 4f) * 1.1f
    drawRect(Brush.radialGradient(listOf(Color(0xFF2A0F5C), Color(0xFF0B0518), Color(0xFF03010A)), Offset(cx, cy), maxR))

    // 1) Warp stars: streak outward fast, then glide to a calm drift.
    val speed = if (t < 1.8f) 0.35f + 1.6f * easeOut(t / 1.8f) else 1.95f - 1.6f * easeInOut((t - 1.8f) / 1.8f)
    val streak = 0.02f + 0.12f * speed
    for (s in stars) {
        val travel = (s.phase + t * 0.22f * speed) % 1f
        val r0 = travel * travel * maxR
        val r1 = max(0f, (travel - streak) * (travel - streak)) * maxR
        val a = (travel * 1.4f).coerceAtMost(1f) * (1f - win(t, 3.6f, 4.4f) * 0.7f)
        val c = mix(Color.White, if (s.hue < 0.5f) Neon.Cyan else Neon.Pink, 0.45f).copy(alpha = a)
        val ca = cos(s.angle)
        val sa = sin(s.angle)
        drawLine(c, Offset(cx + ca * r1, cy + sa * r1), Offset(cx + ca * r0, cy + sa * r0), s.size * (0.6f + travel))
    }

    // 2) The neon snake draws an infinity sign (lemniscate) and keeps gliding along it.
    val appear = easeOut(win(t, 0.4f, 1.3f))
    val loopA = min(w * 0.33f, h * 0.62f) * (0.55f + 0.45f * easeOut(win(t, 0.3f, 2.6f)))
    val head = -1.9f + (t - 0.4f) * 2.15f
    val segs = 80
    val cap = if (t < 0.4f) 0 else (segs * appear).toInt()
    val hit = win(t, 2.3f, 2.6f)
    for (k in cap - 1 downTo 0) {
        val u = head - k * 0.065f
        val sn = sin(u)
        val den = 1f + sn * sn
        val x = cx + loopA * cos(u) / den
        val y = cy + loopA * 0.9f * sn * cos(u) / den
        val f = k / (segs - 1f)
        val col = bodyColor(f)
        val r = h * (0.062f - 0.030f * f) * (1f + 0.12f * sin(t * 6f - k * 0.3f))
        drawCircle(col.copy(alpha = 0.16f), r * 2.4f, Offset(x, y))
        drawCircle(Color(0xFF0A0418), r * 1.12f, Offset(x, y))
        drawCircle(col, r, Offset(x, y))
        if (k % 3 == 0) drawCircle(Color.White.copy(alpha = 0.13f), r * 0.45f, Offset(x - r * 0.28f, y - r * 0.32f))
        if (k == 0) {
            val nx = cos(u + 0.01f) / (1f + sin(u + 0.01f) * sin(u + 0.01f)) - cos(u) / den
            val ny = 0.9f * (sin(u + 0.01f) * cos(u + 0.01f) / (1f + sin(u + 0.01f) * sin(u + 0.01f)) - sn * cos(u) / den)
            val ang = kotlin.math.atan2(ny, nx)
            val ca = cos(ang)
            val sa = sin(ang)
            for (sgn in intArrayOf(-1, 1)) {
                val ex = x + ca * r * 0.35f - sa * r * 0.5f * sgn
                val ey = y + sa * r * 0.35f + ca * r * 0.5f * sgn
                drawCircle(Color.White, r * 0.38f, Offset(ex, ey))
                drawCircle(Color(0xFF16102B), r * 0.2f, Offset(ex + ca * r * 0.1f, ey + sa * r * 0.1f))
            }
        }
    }

    // 3) Title slam with shockwave, flash and sparks.
    val slam = win(t, 2.4f, 3.0f)
    if (slam > 0f) {
        val ring = easeOut(win(t, 2.4f, 3.4f))
        drawCircle(Neon.Cyan.copy(alpha = 0.6f * (1f - ring)), maxR * ring * 0.9f, Offset(cx, cy), style = Stroke(6f * (1f - ring) + 1f))
        drawCircle(Neon.Pink.copy(alpha = 0.45f * (1f - ring)), maxR * ring * 0.65f, Offset(cx, cy), style = Stroke(4f * (1f - ring) + 1f))
        val sp = win(t, 2.4f, 4.0f)
        for (s in sparks) {
            val d = easeOut(sp * s.speed) * maxR * 0.75f
            val a = (1f - sp) * 0.9f
            if (a > 0f) {
                drawCircle(bodyColor(s.hue).copy(alpha = a), s.size * (1f - sp * 0.5f), Offset(cx + cos(s.angle) * d, cy + sin(s.angle) * d))
            }
        }
        val flash = 0.35f * (1f - win(t, 2.4f, 2.8f))
        if (flash > 0f) drawRect(Color.White.copy(alpha = flash), Offset.Zero, size)
    }
    val titleSize = min(h * 0.17f, w * 0.1f)
    val big = easeOutBack(win(t, 2.4f, 3.0f))
    val sc = 2.6f - 1.6f * big
    glowText(paint, "INFINITY", cx, h * 0.80f, titleSize * sc, Neon.Text, Neon.Violet, easeOut(win(t, 2.4f, 2.7f)), 0.12f)
    val sub = easeOut(win(t, 3.0f, 3.7f))
    glowText(paint, "SNAKE", cx, h * 0.80f + titleSize * 1.05f, titleSize * 0.82f * (1.15f - 0.15f * sub), Neon.Cyan, Neon.Cyan, sub, 0.5f - 0.3f * sub)

    // Cinematic bars (thin letterbox that opens at the end) and the final fade to black.
    val bars = h * 0.09f * (1f - easeInOut(win(t, 3.9f, 4.4f))) * easeOut(win(t, 0f, 0.5f))
    if (bars > 0.5f) {
        drawRect(Color.Black, Offset.Zero, Size(w, bars))
        drawRect(Color.Black, Offset(0f, h - bars), Size(w, bars))
    }
    val out = win(t, 4.25f, 4.6f)
    if (out > 0f) drawRect(Color.Black.copy(alpha = out), Offset.Zero, size)
    val inn = 1f - win(t, 0f, 0.5f)
    if (inn > 0f) drawRect(Color.Black.copy(alpha = inn), Offset.Zero, size)
}
