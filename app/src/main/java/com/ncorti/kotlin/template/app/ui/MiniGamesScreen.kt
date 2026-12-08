package com.ncorti.kotlin.template.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ncorti.kotlin.template.app.AppState
import com.ncorti.kotlin.template.app.Screen
import com.ncorti.kotlin.template.app.audio.Sfx
import com.ncorti.kotlin.template.app.minigame.Daily
import com.ncorti.kotlin.template.app.minigame.GridEngine
import com.ncorti.kotlin.template.app.minigame.MiniMode
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.isActive

private fun emoji(m: MiniMode) = when (m) {
    MiniMode.CLASSIC -> "🐍"
    MiniMode.WRAP -> "🔁"
    MiniMode.MAZE -> "🧱"
    MiniMode.FEAST -> "🍎"
    MiniMode.TRON -> "⚡"
    MiniMode.DUEL -> "⚔️"
    MiniMode.TIMED -> "⏱️"
    MiniMode.PORTAL -> "🌀"
    MiniMode.MIRROR -> "🪞"
}

/** The list of mini games, each with its best score. */
@Composable
fun MiniGamesScreen(app: AppState) {
    val s = app.settings
    val bests = remember(s.miniVersion) { MiniMode.values().associateWith { s.miniBest(it.id) } }
    val day = remember { Daily.dayNumber() }
    val dailyMode = Daily.modeFor(day)
    val dailyBest = remember(s.miniVersion) { s.dailyMiniBest(day) }
    val streak = remember(s.miniVersion) { s.dailyMiniStreak(day) }
    ScreenFrame("Mini Games", onBack = { app.back() }) {
        Text(
            "Nine classic 2D snake games in the old-school style. Swipe anywhere or use the arrow keys. Best scores are saved on this phone.",
            color = Neon.Dim,
            fontSize = 12.sp,
        )
        // Today's Daily Snake.
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Neon.Surface)
                .border(2.dp, Neon.Amber, RoundedCornerShape(14.dp))
                .clickable { app.audio.play(Sfx.CLICK); app.playDailyMini() }
                .semantics { contentDescription = "Play Daily Snake" }
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("📅", fontSize = 30.sp)
            Column(Modifier.weight(1f)) {
                Text("Daily Snake", color = Neon.Amber, fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text(
                    "Today: ${dailyMode.title}. Same food spots all day, so chase your best. Play every day to build a streak.",
                    color = Neon.Dim,
                    fontSize = 12.sp,
                )
                Text(if (streak > 0) "🔥 Streak: $streak day${if (streak == 1) "" else "s"}" else "No streak yet", color = Neon.Text, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("TODAY", color = Neon.Dim, fontSize = 9.sp, letterSpacing = 1.sp)
                Text(dailyBest.toString(), color = Neon.Amber, fontWeight = FontWeight.Black, fontSize = 20.sp)
            }
        }
        for (m in MiniMode.values()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Neon.Surface)
                    .border(1.dp, Neon.Violet.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .clickable { app.audio.play(Sfx.CLICK); app.playMini(m) }
                    .semantics { contentDescription = "Play ${m.title}" }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(emoji(m), fontSize = 30.sp)
                Column(Modifier.weight(1f)) {
                    Text(m.title, color = Neon.Text, fontWeight = FontWeight.Black, fontSize = 17.sp)
                    Text(m.blurb, color = Neon.Dim, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("BEST", color = Neon.Dim, fontSize = 9.sp, letterSpacing = 1.sp)
                    Text((bests[m] ?: 0).toString(), color = Neon.Amber, fontWeight = FontWeight.Black, fontSize = 20.sp)
                }
            }
        }
    }
}

private val LcdBg = Color(0xFF111A0C)
private val LcdBoard = Color(0xFFB7CF8E)
private val LcdGrid = Color(0xFFA9C281)
private val LcdInk = Color(0xFF2B3A1F)
private val TronColors = listOf(Neon.Cyan, Neon.Pink, Neon.Lime, Neon.Amber)

private fun isLcd(m: MiniMode) = m != MiniMode.TRON && m != MiniMode.DUEL

/** Playing one mini game. Swipe anywhere or use the arrow keys. */
@Composable
fun MiniPlayScreen(app: AppState) {
    val engine = app.miniEngine
    if (engine == null) {
        LaunchedEffect(Unit) { app.open(Screen.MINIGAMES) }
        return
    }
    val mode = engine.mode
    val lcd = isLcd(mode)
    val s = app.settings
    var tick by remember(engine) { mutableIntStateOf(0) }
    var started by remember(engine) { mutableStateOf(false) }
    var running by remember(engine) { mutableStateOf(false) }
    var recorded by remember(engine) { mutableStateOf(false) }
    var newBest by remember(engine) { mutableStateOf(false) }
    var bestShown by remember(engine) { mutableIntStateOf(s.miniBest(mode.id)) }
    val daily = app.miniDaily
    var dailyNew by remember(engine) { mutableStateOf(false) }
    var dailyBestShown by remember(engine) { mutableIntStateOf(0) }

    // The game clock: one engine step every engine.interval seconds while running.
    LaunchedEffect(engine, running) {
        if (!running) return@LaunchedEffect
        var last = 0L
        var acc = 0f
        while (isActive && !engine.over) {
            withFrameNanos { now ->
                if (last == 0L) last = now
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
                last = now
                acc += dt
                var n = 0
                while (acc >= engine.interval && !engine.over && n < 4) {
                    acc -= engine.interval
                    n++
                    val before = engine.player.foods
                    engine.step()
                    if (engine.player.foods > before) app.audio.play(Sfx.EAT)
                }
                if (n > 0) tick++
            }
        }
    }

    val over = run { tick; engine.over }
    LaunchedEffect(over) {
        if (over && !recorded) {
            recorded = true
            running = false
            val before = s.miniBest(mode.id)
            newBest = s.recordMini(mode, engine.score, engine.won)
            if (app.miniDaily) {
                val todayBefore = s.dailyMiniBest(app.miniDailyDay)
                dailyNew = s.recordDailyMini(app.miniDailyDay, engine.score)
                dailyBestShown = maxOf(todayBefore, engine.score)
            }
            bestShown = maxOf(before, engine.score)
            app.audio.play(if (engine.won) Sfx.FANFARE else Sfx.BOOM)
            app.vibrate(if (engine.won) 40 else 90)
        }
    }

    BackHandler {
        if (started && running && !over) running = false else app.open(Screen.MINIGAMES)
    }

    Box(Modifier.fillMaxSize().background(if (lcd) LcdBg else Neon.Bg)) {
        Row(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(engine) {
                            var ax = 0f
                            var ay = 0f
                            detectDragGestures(
                                onDragStart = { ax = 0f; ay = 0f },
                                onDrag = { change, drag ->
                                    change.consume()
                                    ax += drag.x
                                    ay += drag.y
                                    val th = 28f
                                    if (abs(ax) > th || abs(ay) > th) {
                                        val d = if (abs(ax) > abs(ay)) { if (ax > 0) 1 else 3 } else { if (ay > 0) 2 else 0 }
                                        engine.turn(d)
                                        ax = 0f
                                        ay = 0f
                                    }
                                },
                            )
                        },
                ) {
                    tick // redraw after every step
                    drawBoard(engine, lcd)
                }
                // Short messages: LEVEL 3, BONUS!, POISON!
                if (engine.ticks - engine.eventTick < 14 && engine.event.isNotEmpty()) {
                    Text(
                        engine.event,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
                        color = if (lcd) LcdInk else Neon.Amber,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                    )
                }
                if (!started) {
                    Panel(Modifier.align(Alignment.Center), lcd) {
                        Text(mode.title.uppercase(), color = if (lcd) LcdInk else Neon.Cyan, fontWeight = FontWeight.Black, fontSize = 24.sp)
                        if (daily) Text("DAILY SNAKE", color = if (lcd) LcdInk else Neon.Amber, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 2.sp)
                        Text(mode.blurb, color = if (lcd) LcdInk else Neon.Text, fontSize = 12.sp, textAlign = TextAlign.Center)
                        NeonButton("START", { started = true; running = true }, Modifier.fillMaxWidth().height(46.dp))
                    }
                } else if (over) {
                    Panel(Modifier.align(Alignment.Center), lcd) {
                        Text(
                            if (engine.won) "YOU WIN!" else "GAME OVER",
                            color = if (engine.won) (if (lcd) LcdInk else Neon.Lime) else (if (lcd) LcdInk else Neon.Pink),
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                        )
                        if (engine.reason.isNotEmpty()) Text(engine.reason, color = if (lcd) LcdInk else Neon.Text, fontSize = 13.sp, textAlign = TextAlign.Center)
                        Text("SCORE ${engine.score}", color = if (lcd) LcdInk else Neon.Amber, fontWeight = FontWeight.Black, fontSize = 20.sp)
                        Text(
                            if (newBest) "NEW BEST!" else "BEST $bestShown",
                            color = if (lcd) LcdInk else Neon.Dim,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                        if (daily) {
                            Text(
                                (if (dailyNew) "TODAY'S BEST!" else "TODAY'S BEST $dailyBestShown") +
                                    "  ·  🔥 ${s.dailyMiniStreak(app.miniDailyDay)}",
                                color = if (lcd) LcdInk else Neon.Amber,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                        NeonButton("PLAY AGAIN", { if (daily) app.playDailyMini() else app.playMini(mode) }, Modifier.fillMaxWidth().height(44.dp))
                        NeonButton("MINI GAMES", { app.open(Screen.MINIGAMES) }, Modifier.fillMaxWidth().height(40.dp), primary = false)
                    }
                } else if (!running) {
                    Panel(Modifier.align(Alignment.Center), lcd) {
                        Text("PAUSED", color = if (lcd) LcdInk else Neon.Cyan, fontWeight = FontWeight.Black, fontSize = 24.sp)
                        NeonButton("RESUME", { running = true }, Modifier.fillMaxWidth().height(44.dp))
                        NeonButton("MINI GAMES", { app.open(Screen.MINIGAMES) }, Modifier.fillMaxWidth().height(40.dp), primary = false)
                    }
                }
            }
            Column(
                Modifier.width(146.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val ink = if (lcd) Color(0xFFB7CF8E) else Neon.Text
                    Text(mode.title.uppercase() + if (daily) " · DAILY" else "", color = ink, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.sp)
                    Text("SCORE", color = Neon.Dim, fontSize = 9.sp, letterSpacing = 1.sp)
                    Text(run { tick; engine.score }.toString(), color = if (lcd) Color(0xFFB7CF8E) else Neon.Amber, fontWeight = FontWeight.Black, fontSize = 26.sp)
                    Text("BEST ${maxOf(bestShown, engine.score)}", color = Neon.Dim, fontSize = 11.sp)
                    val extra = run { tick; modeLine(engine) }
                    if (extra.isNotEmpty()) Text(extra, color = ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                if (started && !over) {
                    NeonButton(
                        if (running) "PAUSE" else "RESUME",
                        { running = !running },
                        Modifier.fillMaxWidth().height(38.dp),
                        primary = false,
                    )
                } else {
                    Spacer(Modifier.height(38.dp))
                }
                DPad { engine.turn(it) }
            }
        }
    }
}

private fun modeLine(e: GridEngine): String = when (e.mode) {
    MiniMode.MAZE -> "MAZE ${e.level}/${GridEngine.MAZE_LEVELS}"
    MiniMode.DUEL -> "YOU ${e.snakes[0].foods}  BOT ${e.snakes[1].foods}  (to ${GridEngine.DUEL_GOAL})"
    MiniMode.TRON -> "BOTS LEFT ${e.snakes.count { it.ai && it.alive }}"
    MiniMode.FEAST -> if (e.bonus >= 0) "BONUS ${e.bonusLeft}" else ""
    MiniMode.TIMED -> "TIME ${kotlin.math.ceil(e.timeLeft).toInt()}s  ·  ${e.player.foods}/${GridEngine.TIME_GOAL}"
    MiniMode.MIRROR -> "CONTROLS REVERSED  ·  LENGTH ${e.player.body.size}"
    else -> "LENGTH ${e.player.body.size}"
}

@Composable
private fun Panel(modifier: Modifier, lcd: Boolean, content: @Composable () -> Unit) {
    Column(
        modifier
            .width(260.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (lcd) Color(0xEEB7CF8E) else Color(0xF014002B))
            .border(2.dp, if (lcd) LcdInk else Neon.Violet, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun DPad(onTurn: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PadKey("▲", "UP") { onTurn(0) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PadKey("◀", "LEFT") { onTurn(3) }
            Spacer(Modifier.size(46.dp))
            PadKey("▶", "RIGHT") { onTurn(1) }
        }
        PadKey("▼", "DOWN") { onTurn(2) }
    }
}

@Composable
private fun PadKey(label: String, desc: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(46.dp)
            .clip(shape)
            .background(Neon.Surface)
            .border(1.dp, Neon.Violet, shape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Neon.Text, fontSize = 20.sp)
    }
}

/** Draws the whole board: LCD style for the old-school games, neon for Duel and Light Trails. */
private fun DrawScope.drawBoard(e: GridEngine, lcd: Boolean) {
    val cs = min(size.width / GridEngine.COLS, size.height / GridEngine.ROWS)
    val bw = cs * GridEngine.COLS
    val bh = cs * GridEngine.ROWS
    val ox = (size.width - bw) / 2f
    val oy = (size.height - bh) / 2f
    val board = if (lcd) LcdBoard else Color(0xFF0E0A1E)
    val ink = if (lcd) LcdInk else Neon.Violet
    drawRect(board, Offset(ox, oy), Size(bw, bh))
    // Grid.
    val gridCol = if (lcd) LcdGrid else Color(0xFF1B1433)
    for (x in 1 until GridEngine.COLS) drawLine(gridCol, Offset(ox + x * cs, oy), Offset(ox + x * cs, oy + bh), 1f)
    for (y in 1 until GridEngine.ROWS) drawLine(gridCol, Offset(ox, oy + y * cs), Offset(ox + bw, oy + y * cs), 1f)
    // The wrap game has no border to hit, so draw it dashed-looking and dim.
    drawRect(
        if (e.wrap) ink.copy(alpha = 0.35f) else ink,
        Offset(ox, oy),
        Size(bw, bh),
        style = Stroke(if (e.wrap) 2f else 4f),
    )

    fun topLeft(c: Int) = Offset(ox + GridEngine.cx(c) * cs, oy + GridEngine.cy(c) * cs)
    val pad = cs * 0.08f
    val blk = Size(cs - pad * 2, cs - pad * 2)

    // Walls.
    for (c in 0 until GridEngine.N) {
        if (!e.walls[c]) continue
        val t = topLeft(c)
        drawRect(if (lcd) ink else Neon.Violet.copy(alpha = 0.8f), t + Offset(pad, pad), blk)
        drawRect(board, t + Offset(cs * 0.3f, cs * 0.3f), Size(cs * 0.4f, cs * 0.4f))
    }
    // Portals: twin rings in matching colours.
    for ((i, c) in e.portals.withIndex()) {
        val t = topLeft(c)
        val col = if (lcd) ink else if (i < 2) Neon.Cyan else Neon.Pink
        val mid = t + Offset(cs / 2, cs / 2)
        drawCircle(col, cs * 0.44f, mid, style = Stroke(cs * 0.12f))
        drawCircle(col, cs * 0.22f, mid, style = Stroke(cs * 0.1f))
        if (lcd && i < 2) drawCircle(ink, cs * 0.07f, mid)
    }
    // Food.
    for (c in e.foods) {
        val t = topLeft(c)
        if (lcd) {
            drawRect(ink, t + Offset(cs * 0.2f, cs * 0.2f), Size(cs * 0.6f, cs * 0.6f), style = Stroke(cs * 0.18f))
        } else {
            drawCircle(Neon.Lime.copy(alpha = 0.25f), cs * 0.55f, t + Offset(cs / 2, cs / 2))
            drawCircle(Neon.Lime, cs * 0.3f, t + Offset(cs / 2, cs / 2))
        }
    }
    // Poison apples: a box with a cross.
    for (c in e.poisons) {
        val t = topLeft(c)
        val col = if (lcd) ink else Neon.Pink
        drawRect(col, t + Offset(pad, pad), blk, style = Stroke(cs * 0.12f))
        drawLine(col, t + Offset(cs * 0.28f, cs * 0.28f), t + Offset(cs * 0.72f, cs * 0.72f), cs * 0.12f)
        drawLine(col, t + Offset(cs * 0.72f, cs * 0.28f), t + Offset(cs * 0.28f, cs * 0.72f), cs * 0.12f)
    }
    // Bonus food: big, blinks when about to vanish, with a timer bar above the board.
    if (e.bonus >= 0) {
        val blink = e.bonusLeft < 12 && e.bonusLeft % 2 == 0
        if (!blink) {
            val t = topLeft(e.bonus)
            val col = if (lcd) ink else Neon.Amber
            drawRect(col, t, Size(cs, cs))
            drawRect(board, t + Offset(cs * 0.3f, cs * 0.3f), Size(cs * 0.4f, cs * 0.4f))
        }
        drawRect(if (lcd) ink else Neon.Amber, Offset(ox, oy - 6f), Size(bw * e.bonusLeft / GridEngine.BONUS_TICKS, 4f))
    }
    // Snakes.
    for (s in e.snakes) {
        val col = if (lcd) ink else TronColors[s.id % TronColors.size]
        val dim = if (lcd) ink else col.copy(alpha = if (s.alive) 0.75f else 0.3f)
        for ((i, c) in s.body.withIndex()) {
            val t = topLeft(c)
            if (i == 0) {
                drawRect(col, t + Offset(pad * 0.4f, pad * 0.4f), Size(cs - pad * 0.8f, cs - pad * 0.8f))
                // Eyes.
                val ec = if (lcd) board else Color.Black
                val dx = GridEngine.DX[s.dir]
                val dy = GridEngine.DY[s.dir]
                val cxm = t.x + cs / 2 + dx * cs * 0.18f
                val cym = t.y + cs / 2 + dy * cs * 0.18f
                val px = -dy * cs * 0.18f
                val py = dx * cs * 0.18f
                drawCircle(ec, cs * 0.09f, Offset(cxm + px, cym + py))
                drawCircle(ec, cs * 0.09f, Offset(cxm - px, cym - py))
            } else {
                drawRect(dim, t + Offset(pad, pad), blk)
            }
        }
    }
    // Where the player crashed.
    if (e.crashCell >= 0) {
        val t = topLeft(e.crashCell)
        val col = if (lcd) ink else Color(0xFFFF5A5F)
        drawLine(col, t + Offset(pad, pad), t + Offset(cs - pad, cs - pad), cs * 0.2f)
        drawLine(col, t + Offset(cs - pad, pad), t + Offset(pad, cs - pad), cs * 0.2f)
    }
}
