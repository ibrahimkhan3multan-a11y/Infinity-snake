package com.ncorti.kotlin.template.app.minigame

import com.ncorti.kotlin.template.app.minigame.GridEngine.Companion.cell
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreMiniGamesTest {
    @Test
    fun timeAttackCountsDownAndEndsWhenTheClockRunsOut() {
        val e = GridEngine(MiniMode.TIMED, 3)
        e.foods.clear()
        assertEquals(GridEngine.TIME_START, e.timeLeft, 0.001f)
        // Circle in a tiny loop that never eats anything, so only the clock can end the game.
        val loop = intArrayOf(1, 2, 3, 0)
        var steps = 0
        while (!e.over && steps < 500) {
            e.turn(loop[steps % 4])
            e.step()
            steps++
        }
        assertTrue("the clock never ran out", e.over)
        assertTrue("ended too early: $steps", steps > 250)
        assertEquals(0f, e.timeLeft, 0.0001f)
        assertFalse("no food eaten, so not a win", e.won)
        assertTrue(e.reason.startsWith("Time's up"))
    }

    @Test
    fun eatingAddsTimeInTimeAttack() {
        val e = GridEngine(MiniMode.TIMED, 4)
        e.foods.clear()
        e.foods.add(cell(7, 8))
        e.step()
        val expected = GridEngine.TIME_START - 0.1f + GridEngine.TIME_PER_FOOD
        assertEquals(expected, e.timeLeft, 0.01f)
        assertEquals(1, e.player.foods)
    }

    @Test
    fun portalsSendYouOutOfTheirTwin() {
        val e = GridEngine(MiniMode.PORTAL, 5)
        assertEquals(4, e.portals.size)
        for (i in 0 until 4) {
            val twin = e.portals[i xor 1]
            assertEquals(twin, e.portalExit(e.portals[i]))
        }
        e.foods.clear()
        // Put the snake just left of the first portal, heading into it.
        e.player.body.clear()
        e.player.body.addLast(cell(3, 3))
        e.player.body.addLast(cell(2, 3))
        e.player.body.addLast(cell(1, 3))
        e.player.dir = 1
        assertEquals(cell(23, 12), e.next(cell(3, 3), 1))
        e.step()
        assertFalse(e.over)
        assertEquals(cell(23, 12), e.player.head)
        e.step()
        assertEquals(cell(24, 12), e.player.head)
    }

    @Test
    fun foodNeverLandsOnAPortalAndTheBotCanUseThem() {
        var best = 0
        for (seed in 1..4) {
            val e = GridEngine(MiniMode.PORTAL, seed.toLong())
            val rnd = Random(seed)
            var steps = 0
            while (!e.over && steps < 500) {
                e.turn(MiniAI.choose(e, e.player, rnd))
                e.step()
                steps++
                assertTrue("food on a portal", e.foods.none { it in e.portals })
            }
            best = maxOf(best, e.score)
        }
        assertTrue("the bot never ate in Portals: $best", best >= 30)
    }

    @Test
    fun mirrorMindReversesEveryControl() {
        val e = GridEngine(MiniMode.MIRROR, 6)
        e.foods.clear()
        e.turn(0) // UP is pressed, the snake goes down
        e.step()
        assertEquals(cell(6, 9), e.player.head)
        e.turn(1) // RIGHT is pressed, the snake goes left
        e.step()
        assertEquals(cell(5, 9), e.player.head)
        assertFalse(e.over)
    }

    @Test
    fun mirrorMindIgnoresTheReverseOfTheCurrentWay() {
        val e = GridEngine(MiniMode.MIRROR, 7)
        e.foods.clear()
        e.turn(3) // LEFT is pressed: mirrored to RIGHT, which is where the snake already goes
        e.step()
        assertEquals(cell(7, 8), e.player.head)
    }

    @Test
    fun theDailyGameRotatesAndEveryDayHasItsOwnSeed() {
        val seen = (0 until 7).map { Daily.modeFor(1000 + it) }.toSet()
        assertEquals(Daily.rotation.size, seen.size)
        assertEquals(Daily.modeFor(500), Daily.modeFor(500 + Daily.rotation.size))
        assertNotEquals(Daily.seedFor(500), Daily.seedFor(501))
        assertEquals(Daily.seedFor(777), Daily.seedFor(777))
        assertTrue(Daily.modeFor(-3) in Daily.rotation)
    }

    @Test
    fun theSameDayGivesTheSameRound() {
        val day = 20_000
        val mode = Daily.modeFor(day)
        val a = GridEngine(mode, Daily.seedFor(day))
        val b = GridEngine(mode, Daily.seedFor(day))
        assertEquals(a.foods.toList(), b.foods.toList())
        val ra = Random(1)
        val rb = Random(1)
        repeat(120) {
            if (!a.over) { a.turn(MiniAI.choose(a, a.player, ra)); a.step() }
            if (!b.over) { b.turn(MiniAI.choose(b, b.player, rb)); b.step() }
        }
        assertEquals(a.score, b.score)
        assertEquals(a.player.head, b.player.head)
        assertEquals(a.foods.toList(), b.foods.toList())
    }

    @Test
    fun theStreakGrowsOnConsecutiveDaysAndBreaksOtherwise() {
        assertEquals(3, Daily.liveStreak(last = 10, streak = 3, today = 10))
        assertEquals(3, Daily.liveStreak(last = 10, streak = 3, today = 11))
        assertEquals(0, Daily.liveStreak(last = 10, streak = 3, today = 12))
        assertEquals(4, Daily.streakAfterPlaying(last = 10, streak = 3, today = 11))
        assertEquals(3, Daily.streakAfterPlaying(last = 10, streak = 3, today = 10))
        assertEquals(1, Daily.streakAfterPlaying(last = 10, streak = 3, today = 13))
        assertEquals(1, Daily.streakAfterPlaying(last = -100, streak = 0, today = 5))
    }

    @Test
    fun dayNumberMovesForwardOneDayAtATime() {
        val t = 1_800_000_000_000L
        assertEquals(Daily.dayNumber(t) + 1, Daily.dayNumber(t + 86_400_000L))
    }
}
