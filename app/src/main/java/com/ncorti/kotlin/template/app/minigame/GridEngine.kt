package com.ncorti.kotlin.template.app.minigame

import kotlin.random.Random

/** The classic 2D snake games. New games are added at the end so saved progress keeps its meaning. */
enum class MiniMode(val id: String, val title: String, val blurb: String) {
    CLASSIC("classic", "Classic", "The original. Walls are deadly. Eat to grow, don't bite yourself."),
    WRAP("wrap", "Wrap Around", "No walls: leave one side and come back on the other. Don't bite yourself."),
    MAZE("maze", "Maze Run", "Ten mazes. Eat 6 to open the next one. Walls everywhere, and it gets faster."),
    FEAST("feast", "Feast", "Bonus food that vanishes fast, and poison apples that shrink you."),
    TRON("tron", "Light Trails", "Everyone leaves a wall behind them. Be the last one alive against 3 bots."),
    DUEL("duel", "Duel", "You against a bot snake with 3 foods on the board. First to 15 wins, a crash loses."),
    TIMED("timed", "Time Attack", "30 seconds on the clock and every food adds 1 more. Eat 20 before time runs out to win."),
    PORTAL("portal", "Portals", "Two pairs of portals. Go in one and come out of its twin. Walls are deadly."),
    MIRROR("mirror", "Mirror Mind", "Your controls are reversed: swipe up and you go down. Walls are deadly."),
}

/** One snake on the grid. [body] holds cell numbers, head first. */
class MiniSnake(val id: Int, val ai: Boolean) {
    val body = ArrayDeque<Int>()
    var dir = 1
    var alive = true
    var grow = 0
    var foods = 0
    val head: Int get() = body.first()
}

/**
 * The rules of every mini game, with no Android code in it so it can be unit tested.
 * The board is [COLS] x [ROWS] cells; a cell is numbered y * COLS + x. Directions: 0 up, 1 right, 2 down, 3 left.
 * Call [turn] for the player's input and [step] once per game tick (see [interval]).
 */
class GridEngine(val mode: MiniMode, seed: Long = System.nanoTime()) {
    companion object {
        const val COLS = 28
        const val ROWS = 16
        const val N = COLS * ROWS
        val DX = intArrayOf(0, 1, 0, -1)
        val DY = intArrayOf(-1, 0, 1, 0)

        const val MAZE_FOODS = 6
        const val MAZE_LEVELS = 10
        const val DUEL_GOAL = 15
        const val BONUS_TICKS = 45
        const val POISON_MAX = 3
        const val TIME_START = 30f
        const val TIME_PER_FOOD = 1f
        const val TIME_GOAL = 20

        fun cell(x: Int, y: Int) = y * COLS + x
        fun cx(c: Int) = c % COLS
        fun cy(c: Int) = c / COLS

        /** Portal cells: the first two are twins, and so are the last two. */
        val PORTALS = intArrayOf(cell(4, 3), cell(23, 12), cell(23, 3), cell(4, 12))

        /** Where the player starts in every mode except Tron and Duel. */
        val START = cell(6, 8)

        private fun inStartZone(x: Int, y: Int) = x in 0..10 && y in 6..10

        /** The walls of maze [level] (1..10). Pockets the snake could never reach are filled in. */
        fun mazeWalls(level: Int): BooleanArray {
            val w = BooleanArray(N)
            fun rect(x1: Int, y1: Int, x2: Int, y2: Int) {
                for (y in y1..y2) for (x in x1..x2) if (x in 0 until COLS && y in 0 until ROWS) w[cell(x, y)] = true
            }
            when (level) {
                1 -> {}
                2 -> { rect(8, 3, 19, 3); rect(8, 12, 19, 12) }
                3 -> rect(14, 2, 14, 13)
                4 -> for (x in 12..24 step 4) for (y in 3..12 step 3) rect(x, y, x, y)
                5 -> {
                    rect(2, 2, 7, 2); rect(2, 2, 2, 5); rect(20, 2, 25, 2); rect(25, 2, 25, 5)
                    rect(2, 13, 7, 13); rect(2, 10, 2, 13); rect(20, 13, 25, 13); rect(25, 10, 25, 13)
                }
                6 -> { rect(13, 2, 13, 9); rect(18, 6, 18, 13); rect(24, 2, 24, 9) }
                7 -> {
                    rect(11, 4, 17, 4); rect(11, 11, 17, 11)
                    rect(11, 4, 11, 6); rect(11, 9, 11, 11); rect(17, 4, 17, 6); rect(17, 9, 17, 11)
                }
                8 -> for (x in 12..26 step 2) for (y in 2..13) if ((x / 2 + y) % 3 == 0) rect(x, y, x, y)
                9 -> for (i in 0..9) { rect(12 + i, 3 + i, 12 + i, 3 + i); rect(26 - i, 2 + i, 26 - i, 2 + i) }
                else -> { rect(8, 3, 19, 3); rect(8, 12, 19, 12); rect(14, 5, 14, 10); rect(22, 5, 22, 10) }
            }
            // The start area is always open.
            for (y in 0 until ROWS) for (x in 0 until COLS) if (inStartZone(x, y)) w[cell(x, y)] = false
            // Fill pockets nobody can reach, so food never lands somewhere impossible.
            val seen = BooleanArray(N)
            val queue = IntArray(N)
            var qh = 0
            var qt = 0
            queue[qt++] = START
            seen[START] = true
            while (qh < qt) {
                val c = queue[qh++]
                for (d in 0..3) {
                    val nx = cx(c) + DX[d]
                    val ny = cy(c) + DY[d]
                    if (nx !in 0 until COLS || ny !in 0 until ROWS) continue
                    val nc = cell(nx, ny)
                    if (!w[nc] && !seen[nc]) {
                        seen[nc] = true
                        queue[qt++] = nc
                    }
                }
            }
            for (c in 0 until N) if (!seen[c]) w[c] = true
            return w
        }
    }

    private val rnd = Random(seed)
    val wrap: Boolean = mode == MiniMode.WRAP
    private val growsForever: Boolean = mode == MiniMode.TRON

    val snakes = ArrayList<MiniSnake>()
    val player: MiniSnake get() = snakes[0]
    var walls = BooleanArray(N)
        private set
    val foods = ArrayList<Int>()
    val poisons = ArrayList<Int>()
    var bonus = -1
        private set
    var bonusLeft = 0
        private set

    var score = 0
        private set
    var level = 1
        private set
    var ticks = 0
        private set
    var over = false
        private set
    /** True if the player won (Duel, Tron, finishing all mazes). */
    var won = false
        private set
    var reason = ""
        private set
    /** Short message for the screen ("LEVEL 3", "BONUS!"), with the tick it appeared on. */
    var event = ""
        private set
    var eventTick = -100
        private set
    /** Where the player crashed, for the screen. -1 if not crashed. */
    var crashCell = -1
        private set
    /** Seconds left in Time Attack. */
    var timeLeft = TIME_START
        private set

    /** The portal cells in this game (empty unless the mode is Portals). */
    val portals: IntArray = if (mode == MiniMode.PORTAL) PORTALS else IntArray(0)

    private val queue = ArrayDeque<Int>()
    private val occ = BooleanArray(N)
    private val owner = IntArray(N)
    private var foodsThisLevel = 0

    init {
        reset()
    }

    /** Seconds between ticks right now: games speed up as you score. */
    val interval: Float
        get() = when (mode) {
            MiniMode.CLASSIC, MiniMode.WRAP -> (0.15f - 0.0025f * player.foods).coerceAtLeast(0.065f)
            MiniMode.MAZE -> (0.16f - 0.008f * level).coerceAtLeast(0.08f)
            MiniMode.FEAST -> (0.14f - 0.0025f * player.foods).coerceAtLeast(0.07f)
            MiniMode.TRON -> 0.085f
            MiniMode.DUEL -> 0.12f
            MiniMode.TIMED -> (0.1f - 0.001f * player.foods).coerceAtLeast(0.075f)
            MiniMode.PORTAL -> (0.15f - 0.002f * player.foods).coerceAtLeast(0.08f)
            MiniMode.MIRROR -> (0.17f - 0.003f * player.foods).coerceAtLeast(0.09f)
        }

    fun reset() {
        snakes.clear()
        foods.clear()
        poisons.clear()
        queue.clear()
        bonus = -1
        bonusLeft = 0
        score = 0
        level = 1
        ticks = 0
        over = false
        won = false
        reason = ""
        event = ""
        eventTick = -100
        crashCell = -1
        timeLeft = TIME_START
        foodsThisLevel = 0
        walls = if (mode == MiniMode.MAZE) mazeWalls(1) else BooleanArray(N)
        when (mode) {
            MiniMode.TRON -> {
                add(false, 4, 8, 1, 2)
                add(true, 23, 8, 3, 2)
                add(true, 14, 2, 2, 2)
                add(true, 14, 13, 0, 2)
            }
            MiniMode.DUEL -> {
                add(false, 5, 8, 1, 3)
                add(true, 22, 8, 3, 3)
            }
            else -> add(false, 6, 8, 1, 3)
        }
        val wanted = when (mode) {
            MiniMode.TRON -> 0
            MiniMode.DUEL -> 3
            else -> 1
        }
        repeat(wanted) { spawnFood() }
    }

    /** Adds a snake whose head is at (x, y) pointing [dir], with [len] cells trailing behind it. */
    private fun add(ai: Boolean, x: Int, y: Int, dir: Int, len: Int) {
        val s = MiniSnake(snakes.size, ai)
        s.dir = dir
        for (i in 0 until len) {
            s.body.addLast(cell(x - DX[dir] * i, y - DY[dir] * i))
        }
        snakes.add(s)
    }

    /** The neighbouring cell in direction [d], or -1 if that is off the board (and the board does not wrap). */
    fun next(c: Int, d: Int): Int {
        var nx = cx(c) + DX[d]
        var ny = cy(c) + DY[d]
        if (wrap) {
            nx = (nx + COLS) % COLS
            ny = (ny + ROWS) % ROWS
        } else if (nx !in 0 until COLS || ny !in 0 until ROWS) {
            return -1
        }
        return portalExit(cell(nx, ny))
    }

    /** Stepping onto a portal puts you out of its twin; any other cell is itself. */
    fun portalExit(c: Int): Int {
        if (portals.isEmpty()) return c
        for (i in portals.indices) if (portals[i] == c) return portals[i xor 1]
        return c
    }

    /** Player input. A turn straight back, or the same way, is ignored. Up to two turns are kept for fast swipes. */
    fun turn(want: Int) {
        if (over || want !in 0..3) return
        val d = if (mode == MiniMode.MIRROR) (want + 2) % 4 else want
        val last = queue.lastOrNull() ?: player.dir
        if (d == last || d == (last + 2) % 4) return
        if (queue.size < 2) queue.addLast(d)
    }

    /** Cells that are blocked for a move this tick: walls and every body except tails that are about to move away. */
    private fun buildOccupancy() {
        occ.fill(false)
        owner.fill(-1)
        for (s in snakes) {
            if (!s.alive) continue
            val keepTail = growsForever || s.grow > 0
            val last = s.body.size - 1
            for ((i, c) in s.body.withIndex()) {
                if (i == last && !keepTail) continue
                occ[c] = true
                owner[c] = s.id
            }
        }
    }

    /** Brings the blocked-cell map up to date with where everyone is now (the bots call this before choosing). */
    fun refreshOccupancy() = buildOccupancy()

    fun isBlocked(c: Int): Boolean = c < 0 || walls[c] || occ[c]

    fun step() {
        if (over) return
        ticks++
        if (mode == MiniMode.TIMED) timeLeft -= interval
        buildOccupancy()
        for (s in snakes) {
            if (!s.alive) continue
            if (s.ai) {
                s.dir = MiniAI.choose(this, s, rnd)
            } else if (queue.isNotEmpty()) {
                s.dir = queue.removeFirst()
            }
        }
        // Where everybody is heading.
        val target = IntArray(snakes.size) { -1 }
        val dead = BooleanArray(snakes.size)
        val why = Array(snakes.size) { "" }
        for ((i, s) in snakes.withIndex()) {
            if (!s.alive) continue
            val n = next(s.head, s.dir)
            if (n < 0) {
                dead[i] = true
                why[i] = "Hit the wall"
            } else {
                target[i] = n
            }
        }
        for ((i, s) in snakes.withIndex()) {
            if (!s.alive || target[i] < 0) continue
            val t = target[i]
            if (walls[t]) {
                dead[i] = true
                why[i] = "Hit a wall block"
            } else if (occ[t]) {
                dead[i] = true
                why[i] = if (owner[t] == s.id) "Bit yourself" else "Crashed into a snake"
            } else {
                for ((j, o) in snakes.withIndex()) {
                    if (j != i && o.alive && target[j] == t) {
                        dead[i] = true
                        why[i] = "Head-on crash"
                    }
                }
            }
        }
        var crashes = 0
        for ((i, s) in snakes.withIndex()) {
            if (!s.alive) continue
            if (dead[i]) {
                s.alive = false
                if (i == 0) {
                    reason = why[i]
                    crashCell = if (target[i] >= 0) target[i] else s.head
                } else {
                    crashes++
                    s.body.clear()
                }
                continue
            }
            s.body.addFirst(target[i])
            if (s.grow > 0) s.grow-- else if (!growsForever) s.body.removeLast()
        }
        // Eating.
        for (s in snakes) if (s.alive) eat(s)
        // Timers and mode rules.
        if (bonus >= 0) {
            bonusLeft--
            if (bonusLeft <= 0) bonus = -1
        }
        when (mode) {
            MiniMode.TRON -> {
                if (player.alive) {
                    score += 1 + crashes * 100
                    if (crashes > 0) say("CRASHED ONE!")
                }
                if (!player.alive || snakes.none { it.ai && it.alive }) {
                    over = true
                    won = player.alive
                    if (won) {
                        score += 300
                        reason = "Last one alive!"
                    } else if (snakes.none { it.ai && it.alive }) {
                        reason = "Everyone crashed: a draw"
                    }
                }
            }
            MiniMode.DUEL -> {
                val ai = snakes[1]
                if (!player.alive || !ai.alive) {
                    over = true
                    won = player.alive && !ai.alive
                    if (won) {
                        score += 150
                        reason = "The bot crashed. You win!"
                    } else if (!player.alive && !ai.alive) {
                        reason = "Both crashed: a draw"
                    } else {
                        reason = "You crashed. The bot wins."
                    }
                } else if (player.foods >= DUEL_GOAL || ai.foods >= DUEL_GOAL) {
                    over = true
                    won = player.foods >= DUEL_GOAL && player.foods >= ai.foods
                    if (won) score += 150
                    reason = if (won) "You got to $DUEL_GOAL first!" else "The bot got to $DUEL_GOAL first."
                }
            }
            MiniMode.TIMED -> {
                if (!player.alive) {
                    over = true
                } else if (timeLeft <= 0f) {
                    timeLeft = 0f
                    over = true
                    won = player.foods >= TIME_GOAL
                    reason = if (won) "Time's up, and you ate ${player.foods}!" else "Time's up: ${player.foods} of $TIME_GOAL"
                }
            }
            else -> {
                if (!player.alive) over = true
            }
        }
    }

    private fun say(text: String) {
        event = text
        eventTick = ticks
    }

    private fun eat(s: MiniSnake) {
        val h = s.head
        val isPlayer = s.id == 0
        val fi = foods.indexOf(h)
        if (fi >= 0) {
            foods.removeAt(fi)
            s.grow += 1
            s.foods += 1
            if (isPlayer) {
                score += 10
                foodsThisLevel++
                if (mode == MiniMode.TIMED) timeLeft += TIME_PER_FOOD
                if (mode == MiniMode.FEAST) {
                    if (s.foods % 4 == 0 && bonus < 0) {
                        bonus = randomFree()
                        bonusLeft = BONUS_TICKS
                        if (bonus >= 0) say("BONUS!")
                    }
                    if (s.foods % 3 == 0) {
                        val p = randomFree()
                        if (p >= 0) {
                            poisons.add(p)
                            if (poisons.size > POISON_MAX) poisons.removeAt(0)
                        }
                    }
                }
            }
            if (mode == MiniMode.MAZE && isPlayer && foodsThisLevel >= MAZE_FOODS) {
                nextMaze()
                return
            }
            spawnFood()
        }
        if (isPlayer && h == bonus) {
            score += 30 + bonusLeft
            bonus = -1
            s.grow += 1
            say("+BONUS")
        }
        val pi = poisons.indexOf(h)
        if (pi >= 0) {
            poisons.removeAt(pi)
            if (isPlayer) {
                score = (score - 10).coerceAtLeast(0)
                say("POISON!")
            }
            s.grow = 0
            repeat(2) { if (s.body.size > 2) s.body.removeLast() }
        }
    }

    /** Opens the next maze: new walls, snake back at the start, speed up. */
    private fun nextMaze() {
        score += 100
        if (level >= MAZE_LEVELS) {
            over = true
            won = true
            reason = "All $MAZE_LEVELS mazes cleared!"
            return
        }
        level++
        foodsThisLevel = 0
        walls = mazeWalls(level)
        foods.clear()
        val s = player
        s.body.clear()
        for (i in 0 until 3) s.body.addLast(cell(6 - i, 8))
        s.dir = 1
        s.grow = 0
        queue.clear()
        say("LEVEL $level")
        spawnFood()
    }

    private fun spawnFood() {
        val c = randomFree()
        if (c >= 0) foods.add(c)
    }

    /** A random empty cell, or -1 if the board is full. */
    private fun randomFree(): Int {
        val taken = BooleanArray(N)
        for (s in snakes) for (c in s.body) taken[c] = true
        for (c in foods) taken[c] = true
        for (c in poisons) taken[c] = true
        for (c in portals) taken[c] = true
        if (bonus >= 0) taken[bonus] = true
        var count = 0
        for (c in 0 until N) if (!walls[c] && !taken[c]) count++
        if (count == 0) return -1
        var pick = rnd.nextInt(count)
        for (c in 0 until N) {
            if (walls[c] || taken[c]) continue
            if (pick == 0) return c
            pick--
        }
        return -1
    }
}
