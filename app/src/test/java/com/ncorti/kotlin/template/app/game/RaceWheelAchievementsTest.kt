package com.ncorti.kotlin.template.app.game

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RaceWheelAchievementsTest {
    // ------------------------------------------------------------------ wheel

    @Test
    fun wheelHasTenSlicesAndWeightsAddUp() {
        assertEquals(10, Wheel.segments.size)
        assertEquals(100, Wheel.totalWeight)
        assertEquals("JACKPOT", Wheel.segments[Wheel.JACKPOT_INDEX].label)
        assertEquals(1000, Wheel.segments[Wheel.JACKPOT_INDEX].amount)
        // The jackpot is the rarest slice.
        assertTrue(Wheel.segments.all { it.weight >= Wheel.segments[Wheel.JACKPOT_INDEX].weight })
        assertEquals(200, Wheel.BUY_COST)
        assertEquals(5, Wheel.DAILY_FREE)
    }

    @Test
    fun wheelPickFollowsTheWeights() {
        val rnd = Random(42)
        val n = 100_000
        val counts = IntArray(Wheel.segments.size)
        repeat(n) { counts[Wheel.pick(rnd)]++ }
        for (i in Wheel.segments.indices) {
            val expected = Wheel.percent(i) / 100f * n
            assertTrue("slice $i: ${counts[i]} vs $expected", abs(counts[i] - expected) < expected * 0.12f + 60f)
        }
        assertTrue(counts[Wheel.JACKPOT_INDEX] > 0)
    }

    @Test
    fun wheelSliceAnglesAreCentred() {
        assertEquals(18f, Wheel.centreDegrees(0), 0.001f)
        assertEquals(342f, Wheel.centreDegrees(9), 0.001f)
    }

    @Test
    fun wheelAnimationLandsOnThePrizeSlice() {
        val rnd = Random(8)
        var rot = 0f
        repeat(300) {
            val seg = rnd.nextInt(Wheel.segments.size)
            val jitter = rnd.nextFloat() * 2f - 1f
            val target = Wheel.targetRotation(rot, seg, 5, jitter)
            assertTrue("must spin forward at least 5 turns", target >= rot + 360f * 5)
            assertEquals("slice under pointer", seg, Wheel.segmentAt(target))
            rot = target
        }
        // Slice 0 sits at the pointer with no turning.
        assertEquals(0, Wheel.segmentAt(0f))
        // Turning clockwise by 1 degree brings the last slice up to the pointer.
        assertEquals(9, Wheel.segmentAt(1f))
        assertEquals(0, Wheel.segmentAt(-1f))
        assertEquals(1, Wheel.segmentAt(-40f))
    }

    // ------------------------------------------------------------------ course

    @Test
    fun courseGenerationIsValidAndRepeatable() {
        val rnd = Random(5)
        repeat(40) {
            val seed = rnd.nextLong()
            val r = Race.generate(Random(1), 8, seed)
            assertTrue(r.gateCount in Race.MIN_GATES..Race.MAX_GATES)
            assertTrue(r.arena in Race.ARENAS.toList())
            assertTrue(r.theme in RaceThemes.all.indices)
            for (g in 0 until r.gateCount) {
                val d = sqrt(r.gateX(g) * r.gateX(g) + r.gateY(g) * r.gateY(g))
                assertTrue("gate $g is outside the map", d <= r.arena * 0.8f + 1f)
            }
            val again = Race.generate(Random(99), 8, seed)
            assertEquals(r.theme, again.theme)
            assertEquals(r.gateCount, again.gateCount)
            assertTrue(r.gates.contentEquals(again.gates))
        }
    }

    @Test
    fun differentSeedsGiveDifferentMaps() {
        val rnd = Random(3)
        val keys = HashSet<String>()
        repeat(30) {
            val r = Race.generate(rnd, 8)
            keys.add("${r.theme}/${r.arena}/${r.gateCount}/${r.gates[0].toInt()}")
        }
        assertTrue("maps barely change: ${keys.size}", keys.size >= 20)
        val themes = (0 until 60).map { Race.generate(rnd, 8).theme }.toSet()
        assertTrue(themes.size >= 4)
    }

    @Test
    fun segmentDistanceCatchesFastMovers() {
        // A head that jumps from far left to far right still passes through a gate in the middle.
        assertEquals(0f, Race.segmentDistance(0f, 0f, -500f, 0f, 500f, 0f), 0.001f)
        assertEquals(30f, Race.segmentDistance(0f, 30f, -500f, 0f, 500f, 0f), 0.001f)
        // Past the end of the segment the nearest point is the end itself.
        assertEquals(100f, Race.segmentDistance(600f, 0f, -500f, 0f, 500f, 0f), 0.001f)
        // A segment of length zero is just a point.
        assertEquals(5f, Race.segmentDistance(3f, 4f, 0f, 0f, 0f, 0f), 0.001f)
    }

    @Test
    fun rewardsFallWithPlace() {
        assertEquals(120, Race.coinsFor(1))
        for (p in 1..7) assertTrue(Race.coinsFor(p) >= Race.coinsFor(p + 1))
        assertTrue(Race.coinsFor(8) > 0)
    }

    // ------------------------------------------------------------------ racing

    private fun raceWorld(seed: Int): Pair<World, Race> {
        val rnd = Random(seed)
        val race = Race.generate(rnd, 8)
        val w = World(rnd, botCount = 7, deadlyWalls = false, playerSkin = Skins.all[0], ambientFood = 0, arenaRadius = race.arena)
        w.startRace(race)
        return w to race
    }

    /** Steers the player like a hard bot would. */
    private fun driveHard(w: World, race: Race) {
        val p = w.player
        if (race.hasFinished(0)) return
        val g = race.reached[0]
        val dx = race.gateX(g) - p.xs[0]
        val dy = race.gateY(g) - p.ys[0]
        p.targetAngle = atan2(dy, dx)
        p.boosting = abs(angleDiff(p.targetAngle, p.angle)) < 0.35f && sqrt(dx * dx + dy * dy) > 420f && p.energy > 30f
    }

    @Test
    fun everyoneIsHeldStillUntilGo() {
        val (w, race) = raceWorld(11)
        val before = w.snakes.map { it.xs[0] to it.ys[0] }
        var steps = 0
        while (!race.started) {
            w.step(Cfg.STEP)
            steps++
            assertTrue(steps < 600)
        }
        // Nobody moved during the countdown, and it lasted about three seconds.
        assertTrue(steps * Cfg.STEP in 3.0f..3.5f)
        // The step that rang GO moved nobody either (the countdown returns before moving snakes).
        for ((i, s) in w.snakes.withIndex()) {
            assertEquals(before[i].first, s.xs[0], 0.001f)
            assertEquals(before[i].second, s.ys[0], 0.001f)
        }
        assertTrue(race.goFlash > 0f)
        assertEquals(0, race.finishedCount)
    }

    @Test
    fun lineUpPutsEveryoneBehindTheStartAndFacingTheFirstGate() {
        val (w, race) = raceWorld(12)
        assertEquals(8, w.snakes.size)
        for (s in w.snakes) {
            assertTrue(s.alive)
            assertEquals(0f, abs(angleDiff(race.startHeading, s.angle)), 0.05f)
        }
        // Positions are all distinct.
        val spots = w.snakes.map { "${(it.xs[0] / 10).toInt()},${(it.ys[0] / 10).toInt()}" }.toSet()
        assertEquals(8, spots.size)
        // Boost pads were laid along the course and nothing else is on the map.
        assertEquals(race.gateCount * 2, w.aliveFood)
        for (i in 0 until Cfg.FOOD_CAP) {
            if (w.falive[i]) assertTrue(w.fkind[i].toInt() == Pellets.HASTE || w.fkind[i].toInt() == Pellets.ENERGY)
        }
    }

    @Test
    fun aFullRaceEndsWithEveryoneFinishingAndNobodyEliminated() {
        for (seed in 20..24) {
            val (w, race) = raceWorld(seed)
            var steps = 0
            val max = ((Race.TIME_LIMIT + 10f) / Cfg.STEP).toInt()
            var deaths = 0
            w.listener = object : WorldListener {
                override fun onSnakeDied(snake: Snake, killer: Snake?) { deaths++ }
            }
            while (race.finishedCount < 8 && steps < max) {
                driveHard(w, race)
                w.step(Cfg.STEP)
                steps++
            }
            assertEquals("seed $seed: nobody may be eliminated", 0, deaths)
            assertEquals("seed $seed: everyone should finish within the limit", 8, race.finishedCount)
            val t = race.finishTime
            assertTrue("seed $seed: winner too fast ${t.minOrNull()}", t.minOrNull()!! > 15f)
            assertTrue("seed $seed: last bot too slow ${t.maxOrNull()}", t.maxOrNull()!! < Race.TIME_LIMIT)
            // Places are 1..8 with no ties.
            val places = (0 until 8).map { race.placeOf(w, it) }.sorted()
            assertEquals((1..8).toList(), places)
        }
    }

    @Test
    fun placesFollowProgressWhileRacing() {
        val (w, race) = raceWorld(31)
        // Let the field run for a while with the player parked: the parked player must fall behind.
        var steps = 0
        while (steps < (20f / Cfg.STEP).toInt()) {
            w.player.boosting = false
            w.player.targetAngle = w.player.angle
            w.step(Cfg.STEP)
            steps++
        }
        assertTrue(race.placeOf(w, 0) >= 5)
        val leader = (0 until 8).minByOrNull { race.placeOf(w, it) }!!
        assertEquals(1, race.placeOf(w, leader))
    }

    @Test
    fun aWarpDoesNotSkipAGate() {
        val (w, race) = raceWorld(40)
        while (!race.started) w.step(Cfg.STEP)
        val p = w.player
        // Put the player just before gate 0 and warp straight through it in one step.
        val gx = race.gateX(0)
        val gy = race.gateY(0)
        val a = atan2(gy - p.ys[0], gx - p.xs[0])
        p.place(gx - kotlin.math.cos(a) * 300f, gy - kotlin.math.sin(a) * 300f, a, Cfg.START_MASS)
        race.prime(w)
        p.warp(600f, w.radius)
        w.step(Cfg.STEP)
        assertEquals(1, race.reached[0])
    }

    @Test
    fun passingTheLastGateFinishesTheRace() {
        val (w, race) = raceWorld(41)
        while (!race.started) w.step(Cfg.STEP)
        // Pretend the player already passed every gate but the last.
        race.reached[0] = race.gateCount - 1
        val p = w.player
        val g = race.gateCount - 1
        val a = atan2(race.gateY(g) - p.ys[0], race.gateX(g) - p.xs[0])
        p.place(race.gateX(g) - kotlin.math.cos(a) * 120f, race.gateY(g) - kotlin.math.sin(a) * 120f, a, Cfg.START_MASS)
        race.prime(w)
        p.targetAngle = a
        var steps = 0
        while (!race.hasFinished(0) && steps < 300) {
            w.step(Cfg.STEP)
            steps++
        }
        assertTrue(race.hasFinished(0))
        assertEquals(1, race.placeOf(w, 0))
        assertTrue(race.finishTime[0] > 0f)
    }

    // ------------------------------------------------------------------ achievements

    @Test
    fun thereAreAtLeastFiftyAchievementsWithSaneData() {
        val all = Achievements.all
        assertTrue("only ${all.size}", all.size >= 50)
        assertEquals("duplicate ids", all.size, all.map { it.id }.toSet().size)
        assertEquals("duplicate titles", all.size, all.map { it.title }.toSet().size)
        for (a in all) {
            assertTrue(a.id, a.percent in 0.1f..100f)
            assertTrue(a.id, a.title.isNotBlank() && a.desc.isNotBlank())
        }
        assertEquals(0.1f, all.minOf { it.percent }, 0.0001f)
        // Every rarity tier is used, and the rarest tier is the 0.1% - 0.4% band.
        assertEquals(Rarity.values().toSet(), all.map { it.rarity }.toSet())
        assertTrue(all.filter { it.rarity == Rarity.MYTHIC }.all { it.percent < 0.4f })
    }

    @Test
    fun nothingIsEarnedOnAFreshInstall() {
        assertTrue(Achievements.earned(AchStats()).isEmpty())
    }

    @Test
    fun rulesFireAtTheirThresholds() {
        fun has(id: String, s: AchStats) = id in Achievements.earned(s)
        assertFalse(has("first_run", AchStats(games = 0)))
        assertTrue(has("first_run", AchStats(games = 1)))
        assertTrue(has("games_1000", AchStats(games = 1000)))
        assertFalse(has("games_1000", AchStats(games = 999)))
        assertTrue(has("run_kills_50", AchStats(bestKills = 50)))
        assertFalse(has("run_kills_50", AchStats(bestKills = 49)))
        assertTrue(has("rank_1", AchStats(bestRank = 1)))
        assertFalse(has("rank_1", AchStats(bestRank = 2)))
        assertFalse(has("rank_1", AchStats(bestRank = 0)))
        assertTrue(has("max_all", AchStats(powersMaxed = Powers.all.size)))
        assertFalse(has("max_all", AchStats(powersMaxed = Powers.all.size - 1)))
        assertTrue(has("skin_all", AchStats(skinsOwned = Skins.all.size)))
        assertTrue(has("jackpot", AchStats(jackpots = 1)))
        assertTrue(has("spin_1", AchStats(spins = 1)))
        assertTrue(has("race_win_1", AchStats(raceWins = 1)))
        assertTrue(has("race_themes", AchStats(raceThemesWon = RaceThemes.all.size)))
        assertFalse(has("race_themes", AchStats(raceThemesWon = RaceThemes.all.size - 1)))
    }

    @Test
    fun raceTimeAchievementsNeedARealWin() {
        fun has(id: String, s: AchStats) = id in Achievements.earned(s)
        // 0 means "no win yet" and must never count as the fastest time.
        assertFalse(has("race_fast_60", AchStats(bestRaceTenths = 0)))
        assertTrue(has("race_fast_60", AchStats(bestRaceTenths = 599)))
        assertFalse(has("race_fast_60", AchStats(bestRaceTenths = 601)))
        assertTrue(has("race_fast_40", AchStats(bestRaceTenths = 399)))
        assertFalse(has("race_fast_40", AchStats(bestRaceTenths = 450)))
    }

    @Test
    fun completionistNeedsEveryOtherAchievement() {
        assertFalse("completionist" in Achievements.earned(AchStats(unlocked = Achievements.TOTAL - 2)))
        assertTrue("completionist" in Achievements.earned(AchStats(unlocked = Achievements.TOTAL - 1)))
    }

    @Test
    fun rarerAchievementsPayMoreSpinsAndPercentsAreReadable() {
        val byRarity = Rarity.values().associateWith { r -> Achievements.all.first { it.rarity == r }.spinReward }
        assertEquals(0, byRarity[Rarity.COMMON])
        assertEquals(0, byRarity[Rarity.UNCOMMON])
        assertTrue(byRarity[Rarity.RARE]!! >= 1)
        assertTrue(byRarity[Rarity.MYTHIC]!! > byRarity[Rarity.LEGENDARY]!!)
        assertEquals("0.1%", Achievements.byId("completionist")!!.percentText)
        assertEquals("92%", Achievements.byId("first_run")!!.percentText)
        assertEquals("0.3%", Achievements.byId("jackpot")!!.percentText)
        assertNotEquals(null, Achievements.byId("race_win_1"))
    }
}
