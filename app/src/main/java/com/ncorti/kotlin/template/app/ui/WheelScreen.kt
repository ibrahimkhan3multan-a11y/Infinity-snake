package com.ncorti.kotlin.template.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ncorti.kotlin.template.app.AppState
import com.ncorti.kotlin.template.app.audio.Sfx
import com.ncorti.kotlin.template.app.game.SpinResult
import com.ncorti.kotlin.template.app.game.Wheel
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch

private val SpinEasing = CubicBezierEasing(0.08f, 0.6f, 0.12f, 1f)

/** Spin the Wheel: 5 free spins a day, buy more for 200 coins, win one by winning a Snake Race. */
@Composable
fun WheelScreen(app: AppState) {
    val s = app.settings
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SpinResult?>(null) }
    // The prize is decided and paid the moment you spin; the coin counter just waits for the wheel to stop.
    var shownCoins by remember { mutableStateOf<Int?>(null) }
    val rnd = remember { Random(System.nanoTime()) }

    fun spin() {
        if (spinning) return
        val before = s.coins
        val r = s.spinWheel(rnd) ?: return
        shownCoins = before
        result = null
        spinning = true
        app.audio.play(Sfx.START)
        scope.launch {
            val target = Wheel.targetRotation(rotation.value, r.segment, 5, rnd.nextFloat() * 2f - 1f)
            rotation.animateTo(target, tween(4200, easing = SpinEasing))
            result = r
            spinning = false
            shownCoins = null
            app.audio.play(if (r.segment == Wheel.JACKPOT_INDEX) Sfx.FANFARE else Sfx.CLICK)
            app.vibrate(if (r.segment == Wheel.JACKPOT_INDEX) 120 else 30)
        }
    }

    ScreenFrame("Spin the Wheel", onBack = { if (!spinning) app.back() }) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelCanvas(rotation.value, Modifier.size(250.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Neon.Surface)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text("FREE TODAY: ${s.freeSpinsLeft()} / ${Wheel.DAILY_FREE}", color = Neon.Lime, fontWeight = FontWeight.Black, fontSize = 15.sp)
                    Text("SPINS OWNED: ${s.bonusSpins}", color = Neon.Cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("COINS: ${shownCoins ?: s.coins}", color = Neon.Amber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                NeonButton(
                    if (spinning) "SPINNING…" else "SPIN",
                    { spin() },
                    Modifier.fillMaxWidth().height(50.dp),
                    primary = !spinning && s.spinsAvailable() > 0,
                    accent = Neon.Pink,
                )
                NeonButton(
                    "BUY A SPIN  ·  ${Wheel.BUY_COST} coins",
                    { if (!spinning && s.buySpin()) app.audio.play(Sfx.CLICK) },
                    Modifier.fillMaxWidth().height(42.dp),
                    primary = false,
                    accent = Neon.Amber,
                )
                val r = result
                Text(
                    if (r != null) "You won: ${r.text}" else if (spinning) "Good luck…" else if (s.spinsAvailable() > 0) "Tap SPIN!" else "No spins left. Come back tomorrow, buy one, or win a Snake Race.",
                    color = if (r != null) Neon.Lime else Neon.Text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Text(
            "5 free spins every day  ·  win a Snake Race for +1 spin  ·  or buy one for ${Wheel.BUY_COST} coins. " +
                "Rare achievements pay spins too. Slices: " + Wheel.segments.indices.joinToString("  ") { "${Wheel.segments[it].label} ${"%.0f".format(Wheel.percent(it))}%" },
            color = Neon.Dim,
            fontSize = 11.sp,
            textAlign = TextAlign.Start,
            modifier = Modifier.widthIn(max = 600.dp),
        )
    }
}

@Composable
private fun WheelCanvas(rotationDeg: Float, modifier: Modifier) {
    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
            color = android.graphics.Color.WHITE
        }
    }
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f - 14.dp.toPx()
        val n = Wheel.segments.size
        val sweep = 360f / n
        // Outer rim.
        drawCircle(Color(0xFF2A1B4D), r + 10.dp.toPx(), c)
        drawCircle(Neon.Violet, r + 10.dp.toPx(), c, style = Stroke(3.dp.toPx()))
        rotate(rotationDeg, c) {
            for (i in 0 until n) {
                val seg = Wheel.segments[i]
                // Slice i spans [i * sweep, (i + 1) * sweep] clockwise from the top.
                drawArc(
                    Color(seg.color).copy(alpha = if (i == Wheel.JACKPOT_INDEX) 1f else 0.85f),
                    startAngle = -90f + i * sweep,
                    sweepAngle = sweep,
                    useCenter = true,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                )
                drawArc(
                    Color.Black.copy(alpha = 0.35f),
                    startAngle = -90f + i * sweep,
                    sweepAngle = sweep,
                    useCenter = true,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(1.5f.dp.toPx()),
                )
                // Label, written along the slice's middle line.
                val mid = Math.toRadians((-90f + (i + 0.5f) * sweep).toDouble())
                val tx = c.x + cos(mid).toFloat() * r * 0.66f
                val ty = c.y + sin(mid).toFloat() * r * 0.66f
                paint.textSize = (if (seg.label.length > 4) 11.sp else 17.sp).toPx()
                paint.color = if (i == Wheel.JACKPOT_INDEX) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                drawContext.canvas.nativeCanvas.save()
                drawContext.canvas.nativeCanvas.rotate((-90f + (i + 0.5f) * sweep) + 90f, tx, ty)
                drawContext.canvas.nativeCanvas.drawText(seg.label, tx, ty + paint.textSize * 0.33f, paint)
                drawContext.canvas.nativeCanvas.restore()
            }
        }
        drawCircle(Color(0xFF14002B), 18.dp.toPx(), c)
        drawCircle(Neon.Pink, 18.dp.toPx(), c, style = Stroke(3.dp.toPx()))
        pointer(c, r)
    }
}

private fun DrawScope.pointer(c: Offset, r: Float) {
    val tip = Offset(c.x, c.y - r + 10.dp.toPx())
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x - 11.dp.toPx(), tip.y - 24.dp.toPx())
        lineTo(tip.x + 11.dp.toPx(), tip.y - 24.dp.toPx())
        close()
    }
    drawPath(path, Color.White)
    drawPath(path, Neon.Pink, style = Stroke(2.dp.toPx()))
}
