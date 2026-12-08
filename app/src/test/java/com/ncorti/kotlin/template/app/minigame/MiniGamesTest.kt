package com.ncorti.kotlin.template.app.minigame

import com.ncorti.kotlin.template.app.minigame.GridEngine.Companion.cell
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniGamesTest {
    private fun clearFood(e: GridEngine) = e.foods.clear()

    @Test
    fun thereAreNineGames() {
        assertEquals(9, MiniMode.values().size)
        assertEquals(9, MiniMode.values().map { it.id }.toSet().size)
        // Saved progress uses the position of each game, so the first six must never move.
        assertEquals(
            listOf("classic", "wrap", "maze", "feast", "tron", "duel"),
            MiniMode.values().take(6).map { it.id },
        )
    }

    @Test
    fun classicMovesOneCellPerStepAndGrowsWhenEating() {
        val e = GridEngine(MiniMode.CLASSIC, 1)
        assertEquals(3, e.player.body.size)
        assertEquals(cell(6, 8), e.player.head)
        clearFood(e)
        e.step()
        assertEquals(cell(7, 8), e.player.head)
        assertEquals(3, e.player.body.size)
        // Food straight ahead: eat it, then the snake grows by one on the next move.
        e.foods.clear()
        e.foods.add(cell(8, 8))
        e.step()
        assertEquals(10, e.score)
        assertEquals(1, e.player.foods)
        assertEquals(1, e.foods.size) // a new one appeared
        e.foods.clear()
        e.step()
        assertEquals(4, e.player.body.size)
        assertFalse(e.over)
    }

    @Test
    fun turningBackOnYourselfIsIgnored() {
        val e = GridEngine(MiniMode.CLASSIC, 2)
        clearFood(e)
        e.turn(3) // snake is heading right: straight back is not allowed
        e.step()
        assertEquals(cell(7, 8), e.player.head)
        e.turn(0)
        e.step()
        assertEquals(cell(7, 7), e.player.head)
        // Two quick swipes are both used, one per step.
        e.turn(1)
        e.turn(2)
        e.step()
        assertEquals(cell(8, 7), e.player.head)
        e.step()
        assertEquals(cell(8, 8), e.player.head)
    }

    @Test
    fun classicDiesOnTheWall() {
        val e = GridEngine(MiniMode.CLASSIC, 3)
        var steps = 0
        while (!e.over && steps < 60) {
            clearFood(e)
            e.step()
            steps++
        }
        assertTrue(e.over)
        assertFalse(e.won)
        assertEquals("Hit the wall", e.reason)
        assertEquals(22, steps)
    }

    @Test
    fun wrapGoesThroughTheEdges() {
        val e = GridEngine(MiniMode.WRAP, 4)
        var wrapped = false
        var last = e.player.head
        repeat(80) {
            clearFood(e)
            e.step()
            if (GridEngine.cx(e.player.head) < GridEngine.cx(last)) wrapped = true
            last = e.player.head
        }
        assertFalse("wrap must not kill", e.over)
        assertTrue(wrapped)
    }

    @Test
    fun bitingYourselfEndsTheGame() {
        val e = GridEngine(MiniMode.CLASSIC, 5)
        clearFood(e)
        e.player.body.clear()
        listOf(cell(10, 8), cell(11, 8), cell(11, 9), cell(10, 9), cell(9, 9), cell(9, 8), cell(8, 8)).forEach { e.player.body.addLast(it) }
        e.player.dir = 3
        e.step()
        assertTrue(e.over)
        assertEquals("Bit yourself", e.reason)
        assertEquals(cell(9, 8), e.crashCell)
    }

    @Test
    fun followingYourOwnTailIsSafe() {
        val e = GridEngine(MiniMode.CLASSIC, 6)
        clearFood(e)
        e.player.body.clear()
        // A 2x2 loop: the head moves into the cell the tail is leaving.
        listOf(cell(10, 8), cell(10, 9), cell(9, 9), cell(9, 8)).forEach { e.player.body.addLast(it) }
        e.player.dir = 3
        e.step()
        assertFalse(e.over)
    }

    @Test
    fun feastPoisonShrinksAndBonusPays() {
        val e = GridEngine(MiniMode.FEAST, 7)
        clearFood(e)
        e.player.body.clear()
        for (i in 0 until 6) e.player.body.addLast(cell(10 - i, 8))
        e.player.dir = 1
        e.poisons.add(cell(11, 8))
        e.step()
        assertEquals(4, e.player.body.size)
        assertEquals(0, e.score) // never below zero
        assertFalse(e.over)
        assertTrue(e.poisons.isEmpty())
        // Eating food 4 spawns a bonus.
        val f = GridEngine(MiniMode.FEAST, 8)
        repeat(4) {
            f.foods.clear()
            f.foods.add(f.next(f.player.head, f.player.dir))
            f.step()
        }
        assertEquals(40, f.score)
        assertTrue("bonus should be on the board", f.bonus >= 0)
        assertTrue(f.bonusLeft in 1..GridEngine.BONUS_TICKS)
    }

    @Test
    fun mazesAreOpenAtTheStartAndEveryFreeCellIsReachable() {
        for (level in 1..GridEngine.MAZE_LEVELS) {
            val w = GridEngine.mazeWalls(level)
            assertFalse("start blocked in $level", w[GridEngine.START])
            val seen = BooleanArray(GridEngine.N)
            val stack = ArrayList<Int>()
            stack.add(GridEngine.START)
            seen[GridEngine.START] = true
            var reach = 0
            while (stack.isNotEmpty()) {
                val c = stack.removeAt(stack.size - 1)
                reach++
                for (d in 0..3) {
                    val nx = GridEngine.cx(c) + GridEngine.DX[d]
                    val ny = GridEngine.cy(c) + GridEngine.DY[d]
                    if (nx !in 0 until GridEngine.COLS || ny !in 0 until GridEngine.ROWS) continue
                    val n = cell(nx, ny)
                    if (!w[n] && !seen[n]) {
                        seen[n] = true
                        stack.add(n)
                    }
                }
            }
            val free = w.count { !it }
            assertEquals("pockets in $level", free, reach)
            assertTrue("level $level too crowded: $free free", free >= 250)
        }
        // Mazes differ from each other.
        assertFalse(GridEngine.mazeWalls(2).contentEquals(GridEngine.mazeWalls(3)))
        assertTrue(GridEngine.mazeWalls(1).none { it })
    }

    @Test
    fun mazeAdvancesAfterSixFoodsAndFinishesAfterTen() {
        val e = GridEngine(MiniMode.MAZE, 9)
        repeat(GridEngine.MAZE_FOODS) {
            e.foods.clear()
            e.foods.add(e.next(e.player.head, e.player.dir))
            e.step()
        }
        assertEquals(2, e.level)
        assertEquals("LEVEL 2", e.event)
        assertEquals(cell(6, 8), e.player.head)
        assertEquals(3, e.player.body.size)
        assertEquals(1, e.foods.size)
        assertTrue(e.score >= 160)
        // Cheat through every maze: the game is won at the end.
        var guard = 0
        while (!e.over && guard < 200) {
            e.foods.clear()
            e.foods.add(e.next(e.player.head, e.player.dir))
            e.step()
            guard++
        }
        assertTrue(e.over)
        assertTrue(e.won)
        assertEquals(GridEngine.MAZE_LEVELS, e.level)
    }

    @Test
    fun speedRisesWithScoreAndHasAFloor() {
        val e = GridEngine(MiniMode.CLASSIC, 10)
        val start = e.interval
        repeat(10) {
            e.foods.clear()
            e.foods.add(e.next(e.player.head, e.player.dir))
            e.step()
            assertFalse(e.over)
        }
        assertTrue(e.interval < start)
        assertTrue(e.interval >= 0.065f)
    }

    @Test
    fun tronTrailsGrowEveryStepAndTheRoundEnds() {
        val e = GridEngine(MiniMode.TRON, 11)
        assertEquals(4, e.snakes.size)
        assertEquals(0, e.foods.size)
        val before = e.player.body.size
        e.step()
        if (e.player.alive) assertEquals(before + 1, e.player.body.size)
        var steps = 0
        while (!e.over && steps < 300) {
            e.step()
            steps++
        }
        assertTrue("tron round never ended", e.over)
        assertTrue(e.score > 0)
    }

    @Test
    fun duelEndsWhenSomeoneCrashesOrReachesTheGoal() {
        for (seed in 1..6) {
            val e = GridEngine(MiniMode.DUEL, seed.toLong())
            assertEquals(2, e.snakes.size)
            assertEquals(3, e.foods.size)
            var steps = 0
            while (!e.over && steps < 400) {
                e.step()
                steps++
                assertEquals("always 3 foods in a duel", 3, e.foods.size)
            }
            assertTrue("duel $seed never ended", e.over)
            assertTrue(e.reason.isNotEmpty())
        }
    }

    @Test
    fun theBotCanPlayClassicAndKeepsEating() {
        var best = 0
        for (seed in 1..5) {
            val e = GridEngine(MiniMode.CLASSIC, seed.toLong())
            val rnd = Random(seed)
            var steps = 0
            while (!e.over && steps < 600) {
                e.turn(MiniAI.choose(e, e.player, rnd))
                e.step()
                steps++
            }
            best = maxOf(best, e.score)
            assertTrue("bot ate only ${e.player.foods} in seed $seed ($steps steps)", e.player.foods >= 5)
        }
        assertTrue(best >= 80)
    }

    @Test
    fun theTronBotsSurviveALongTimeInsideTheirOwnTrails() {
        // Four bots, no human: the round should last a while and never crash the program.
        val e = GridEngine(MiniMode.TRON, 12)
        val rnd = Random(12)
        var steps = 0
        while (!e.over && steps < 500) {
            e.turn(MiniAI.choose(e, e.player, rnd))
            e.step()
            steps++
        }
        assertTrue("round ended too fast: $steps", steps >= 15)
    }

    @Test
    fun sameSeedGivesTheSameGame() {
        val a = GridEngine(MiniMode.FEAST, 99)
        val b = GridEngine(MiniMode.FEAST, 99)
        assertEquals(a.foods, b.foods)
        repeat(30) {
            for (e in listOf(a, b)) {
                e.step()
            }
            assertEquals(a.player.head, b.player.head)
            assertEquals(a.over, b.over)
        }
    }
}
