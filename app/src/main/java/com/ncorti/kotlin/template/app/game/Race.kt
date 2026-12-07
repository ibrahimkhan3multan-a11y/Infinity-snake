package com.ncorti.kotlin.template.app.game

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Colours for one race map. A new theme (and course) is rolled for every race. */
class RaceTheme(
    val name: String,
    val floor: Int,
    val grid: Int,
    val dot: Int,
    val border: Int,
    val gate: Int,
)

object RaceThemes {
    val all: List<RaceTheme> = listOf(
        RaceTheme("Neon Night", 0xFF110B22.toInt(), 0xFF241A3F.toInt(), 0xFF3A2B66.toInt(), 0xFFFF3DAA.toInt(), 0xFF2DE2E6.toInt()),
        RaceTheme("Toxic Swamp", 0xFF08160C.toInt(), 0xFF123A1E.toInt(), 0xFF1F6B35.toInt(), 0xFF7CFF3A.toInt(), 0xFFFFE94D.toInt()),
        RaceTheme("Lava Fields", 0xFF1E0A06.toInt(), 0xFF3F1A10.toInt(), 0xFF7A2E16.toInt(), 0xFFFF6A1A.toInt(), 0xFFFFE08A.toInt()),
        RaceTheme("Frozen Lake", 0xFF08141F.toInt(), 0xFF16344D.toInt(), 0xFF2A5F85.toInt(), 0xFF9BE7FF.toInt(), 0xFFFFFFFF.toInt()),
        RaceTheme("Desert Dunes", 0xFF1F1608.toInt(), 0xFF3F2F12.toInt(), 0xFF7A5A1F.toInt(), 0xFFFFC04D.toInt(), 0xFFFF3DAA.toInt()),
        RaceTheme("Deep Space", 0xFF05060F.toInt(), 0xFF171B3A.toInt(), 0xFF2C3470.toInt(), 0xFFB06BFF.toInt(), 0xFF7CFF3A.toInt()),
    )
}

/**
 * One Snake Race: a course of gates on a map, everyone's progress, and the finishing order.
 * Pure logic with no Android dependencies, so it is unit tested. [World] calls [afterMove] each step.
 */
class Race(
    val seed: Long,
    val theme: Int,
    /** Map radius for this race. */
    val arena: Float,
    /** Gate centres, x and y interleaved. The last gate is the finish. */
    val gates: FloatArray,
    val racers: Int,
) {
    val gateCount: Int get() = gates.size / 2
    val themeInfo: RaceTheme get() = RaceThemes.all[theme.coerceIn(0, RaceThemes.all.size - 1)]

    /** Seconds left before GO; snakes are held still until it reaches 0. */
    var countdown = COUNTDOWN
    /** Race clock in seconds, started at GO. */
    var time = 0f
        private set
    /** Counts down from [GO_FLASH] after GO, for the "GO!" banner. */
    var goFlash = 0f

    /** Gates passed by each racer (index = snake id). */
    val reached = IntArray(racers)
    val finishTime = FloatArray(racers)
    private val finished = ArrayList<Int>()
    private val px = FloatArray(racers)
    private val py = FloatArray(racers)
    private var primed = false

    val finishedCount: Int get() = finished.size
    fun hasFinished(id: Int): Boolean = reached[id] >= gateCount
    val started: Boolean get() = countdown <= 0f

    fun gateX(i: Int) = gates[i * 2]
    fun gateY(i: Int) = gates[i * 2 + 1]

    /** Remembers where everyone is, so the first step can't count a jump from the line-up. */
    fun prime(world: World) {
        for (i in 0 until minOf(racers, world.snakes.size)) {
            px[i] = world.snakes[i].xs[0]
            py[i] = world.snakes[i].ys[0]
        }
        primed = true
    }

    /** Counts the clock down to GO. Returns true on the step when GO happens. */
    fun tickCountdown(dt: Float): Boolean {
        if (countdown <= 0f) return false
        countdown -= dt
        if (countdown <= 0f) {
            countdown = 0f
            goFlash = GO_FLASH
            return true
        }
        return false
    }

    /** Updates gate progress after everyone moved this step. */
    fun afterMove(world: World, dt: Float) {
        if (!primed) prime(world)
        if (goFlash > 0f) goFlash -= dt
        time += dt
        for (i in 0 until minOf(racers, world.snakes.size)) {
            val s = world.snakes[i]
            val cx = s.xs[0]
            val cy = s.ys[0]
            if (s.alive && reached[i] < gateCount) {
                val g = reached[i]
                val r = GATE_RADIUS + s.radius
                if (segmentDistance(gateX(g), gateY(g), px[i], py[i], cx, cy) <= r) {
                    reached[i]++
                    if (reached[i] >= gateCount) {
                        finishTime[i] = time
                        finished.add(i)
                    }
                }
            }
            px[i] = cx
            py[i] = cy
        }
    }

    /** Distance from a snake's head to the gate it is heading for (0 once finished). */
    fun distanceToNext(world: World, id: Int): Float {
        if (hasFinished(id)) return 0f
        val s = world.snakes[id]
        return hypot(gateX(reached[id]) - s.xs[0], gateY(reached[id]) - s.ys[0])
    }

    /** Current place of racer [id], 1-based: finishers by finish time, then everyone else by progress. */
    fun placeOf(world: World, id: Int): Int {
        if (hasFinished(id)) return finished.indexOf(id) + 1
        var place = finished.size + 1
        val mine = progress(world, id)
        for (o in 0 until minOf(racers, world.snakes.size)) {
            if (o == id || hasFinished(o)) continue
            if (progress(world, o) > mine) place++
        }
        return place
    }

    private fun progress(world: World, id: Int): Float = reached[id] * 100000f - distanceToNext(world, id)

    companion object {
        /** Snakes in a race: you and seven bots. */
        const val RACERS = 8
        const val COUNTDOWN = 3.2f
        const val GO_FLASH = 1.2f
        const val GATE_RADIUS = 190f
        const val TIME_LIMIT = 150f
        const val MIN_GATES = 8
        const val MAX_GATES = 12
        val ARENAS = floatArrayOf(3000f, 3600f, 4200f)

        /** Distance from point (qx, qy) to the segment (ax, ay)-(bx, by). */
        fun segmentDistance(qx: Float, qy: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            var t = if (len2 < 1e-6f) 0f else ((qx - ax) * dx + (qy - ay) * dy) / len2
            if (t < 0f) t = 0f else if (t > 1f) t = 1f
            return hypot(qx - (ax + dx * t), qy - (ay + dy * t))
        }

        /** Coins for finishing in [place]. */
        fun coinsFor(place: Int): Int = when (place) {
            1 -> 120
            2 -> 70
            3 -> 40
            4 -> 20
            else -> 10
        }

        /** Builds a fresh random race: new theme, map size and gate layout. */
        fun generate(rnd: Random, racers: Int, seed: Long = rnd.nextLong()): Race {
            val r = Random(seed)
            val arena = ARENAS[r.nextInt(ARENAS.size)]
            val theme = r.nextInt(RaceThemes.all.size)
            val count = MIN_GATES + r.nextInt(MAX_GATES - MIN_GATES + 1)
            val limit = arena * 0.8f
            val gates = FloatArray(count * 2)
            // Start on one side and wander across the map, turning a little between gates.
            var a = r.nextFloat() * TWO_PI
            var x = cos(a) * arena * 0.5f
            var y = sin(a) * arena * 0.5f
            var heading = a + PI_F + (r.nextFloat() - 0.5f) * 0.8f
            val leg = arena * (0.26f + r.nextFloat() * 0.1f)
            // Gate 0 sits a little way in front of the start line.
            for (g in 0 until count) {
                var nx = x
                var ny = y
                var h = heading
                var tries = 0
                while (true) {
                    h = heading + (r.nextFloat() - 0.5f) * 2.4f
                    nx = x + cos(h) * leg
                    ny = y + sin(h) * leg
                    val inside = sqrt(nx * nx + ny * ny) <= limit
                    var apart = true
                    for (k in 0 until g) {
                        val dx = nx - gates[k * 2]
                        val dy = ny - gates[k * 2 + 1]
                        if (dx * dx + dy * dy < 600f * 600f) apart = false
                    }
                    tries++
                    if ((inside && apart) || tries >= 40) break
                }
                if (sqrt(nx * nx + ny * ny) > limit) {
                    // Fell back to the last try but it is outside: pull it inside the map.
                    val k = limit / sqrt(nx * nx + ny * ny)
                    nx *= k
                    ny *= k
                }
                gates[g * 2] = nx
                gates[g * 2 + 1] = ny
                x = nx
                y = ny
                heading = h
            }
            val startAngle = a
            return Race(seed, theme, arena, gates, racers).also {
                it.startX = cos(startAngle) * arena * 0.5f
                it.startY = sin(startAngle) * arena * 0.5f
            }
        }
    }

    /** Where the racers line up. */
    var startX = 0f
    var startY = 0f

    /** Direction from the start line toward the first gate. */
    val startHeading: Float
        get() = kotlin.math.atan2(gateY(0) - startY, gateX(0) - startX)
}
