package com.ncorti.kotlin.template.app.game

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PelletsPowersTest {
    private fun emptyWorld(seed: Int = 1, walls: Boolean = false, arena: Float = Cfg.ARENA_RADIUS) =
        World(Random(seed), botCount = 0, deadlyWalls = walls, playerSkin = Skins.all[0], ambientFood = 0, arenaRadius = arena)

    private fun Snake.ready(x: Float, y: Float, ang: Float, m: Float) {
        place(x, y, ang, m)
        grace = 0f
    }

    private fun World.countKind(kind: Int): Int {
        var n = 0
        for (i in 0 until Cfg.FOOD_CAP) if (falive[i] && fkind[i].toInt() == kind) n++
        return n
    }

    @Test
    fun pelletKindsAreWellFormed() {
        assertEquals(8, Pellets.all.size)
        for ((i, k) in Pellets.all.withIndex()) assertEquals(i, k.id)
        assertTrue(Pellets.all[Pellets.GOLD].value >= 20f)
        assertTrue(Pellets.all[Pellets.DIAMOND].value > Pellets.all[Pellets.GOLD].value)
        assertTrue(Pellets.all[Pellets.COSMIC].value > Pellets.all[Pellets.DIAMOND].value)
        // The weighted pick only ever returns special kinds, and rarer ones come up less often.
        val rnd = Random(9)
        val counts = IntArray(Pellets.all.size)
        repeat(20000) { counts[Pellets.pick(rnd.nextFloat()).id]++ }
        assertEquals(0, counts[Pellets.NORMAL])
        assertTrue(counts[Pellets.GOLD] > counts[Pellets.DIAMOND])
        assertTrue(counts[Pellets.DIAMOND] > counts[Pellets.COSMIC])
        assertTrue(counts[Pellets.COSMIC] > 0)
    }

    @Test
    fun ambientSpawnMakesSomeSpecialPellets() {
        val w = World(Random(5), botCount = 0, deadlyWalls = false, playerSkin = Skins.all[0])
        var special = 0
        for (i in 0 until Cfg.FOOD_CAP) if (w.falive[i] && w.fkind[i].toInt() != 0) special++
        assertTrue("some special pellets on the map: $special", special in 15..400)
    }

    @Test
    fun goldAndDiamondGiveBigMass() {
        val w = emptyWorld()
        w.player.ready(0f, 0f, 0f, 10f)
        w.addFood(25f, 0f, 20f, 0xFFFFD700.toInt(), Pellets.GOLD)
        w.addFood(45f, 0f, 50f, 0xFF5CE1FF.toInt(), Pellets.DIAMOND)
        repeat(30) { w.step(Cfg.STEP) }
        assertTrue("ate both: ${w.player.mass}", w.player.mass >= 10f + 70f - 0.5f)
        assertEquals(0, w.countKind(Pellets.GOLD) + w.countKind(Pellets.DIAMOND))
    }

    @Test
    fun feastDoublesSpecialPelletsToo() {
        val w = emptyWorld()
        w.player.ready(0f, 0f, 0f, 10f)
        w.player.feast = 5f
        w.addFood(25f, 0f, 20f, 0xFFFFD700.toInt(), Pellets.GOLD)
        repeat(15) { w.step(Cfg.STEP) }
        assertTrue(w.player.mass >= 49.5f)
    }

    @Test
    fun energyHasteAndAegisPelletsDoTheirJob() {
        val w = emptyWorld()
        val p = w.player
        p.ready(0f, 0f, 0f, 10f)
        p.energy = 10f
        w.addFood(25f, 0f, 5f, 0xFF4DFF88.toInt(), Pellets.ENERGY)
        w.step(Cfg.STEP)
        assertTrue("energy refilled: ${p.energy}", p.energy >= 60f)
        w.addFood(p.xs[0] + 20f, p.ys[0], 5f, 0xFFFF8A3D.toInt(), Pellets.HASTE)
        w.step(Cfg.STEP)
        assertTrue("haste: ${p.rush}", p.rush > 1f)
        w.addFood(p.xs[0] + 20f, p.ys[0], 5f, 0xFF2DE2E6.toInt(), Pellets.AEGIS)
        w.step(Cfg.STEP)
        assertTrue("aegis: ${p.shield}", p.shield > 1f)
    }

    @Test
    fun listenerHearsAboutSpecialPelletsOnly() {
        val w = emptyWorld()
        val heard = ArrayList<Int>()
        w.listener = object : WorldListener {
            override fun onSpecialEaten(snake: Snake, kind: Int, x: Float, y: Float) { heard.add(kind) }
        }
        w.player.ready(0f, 0f, 0f, 10f)
        w.addFood(25f, 0f, 1f, 0xFFFFFFFF.toInt())
        w.addFood(40f, 0f, 5f, 0xFFFFB300.toInt(), Pellets.COIN)
        repeat(20) { w.step(Cfg.STEP) }
        assertEquals(listOf(Pellets.COIN), heard)
    }

    @Test
    fun bloomGrowsYouAtLeastEight() {
        val w = emptyWorld()
        val kit = PowerState()
        w.player.ready(0f, 0f, 0f, 10f)
        assertTrue(kit.use(w.player, Powers.BLOOM, 1))
        assertEquals(18f, w.player.mass, 0.01f)
        assertFalse("now cooling down", kit.use(w.player, Powers.BLOOM, 1))
        w.player.mass = 100f
        kit.reset()
        kit.use(w.player, Powers.BLOOM, 1)
        assertEquals(120f, w.player.mass, 0.01f)
    }

    @Test
    fun goldRushDropsARingOfGold() {
        val w = emptyWorld()
        val kit = PowerState()
        w.player.ready(0f, 0f, 0f, 10f)
        kit.use(w.player, Powers.GOLDRUSH, 1)
        w.step(Cfg.STEP)
        assertEquals(Cfg.GOLD_RUSH_COUNT, w.countKind(Pellets.GOLD))
    }

    @Test
    fun thunderStrikesTheNearestThreeAndSkipsFarOnes() {
        val w = emptyWorld(3)
        val kit = PowerState()
        w.player.ready(0f, 0f, 0f, 10f)
        val near = (1..4).map { k ->
            w.spawnBot(300f, k * 90f - 200f, 0f, 60f, 0).also { it.grace = 0f; it.thinkTimer = 1000f }
        }
        val far = w.spawnBot(-3000f, 0f, 0f, 60f, 0).also { it.grace = 0f; it.thinkTimer = 1000f }
        kit.use(w.player, Powers.THUNDER, 1)
        w.step(Cfg.STEP)
        val struck = near.count { it.mass < 56f }
        assertEquals("exactly three struck", 3, struck)
        assertEquals(60f, far.mass, 0.5f)
        assertTrue("their length dropped as pellets", w.aliveFood >= 3 * 6 - 3)
    }

    @Test
    fun siphonMovesMassFromCloseRivalsToYou() {
        val w = emptyWorld(4)
        val kit = PowerState()
        w.player.ready(0f, 0f, 0f, 20f)
        val rival = w.spawnBot(0f, 150f, 0f, 40f, 0).also { it.grace = 0f; it.thinkTimer = 1000f }
        val faraway = w.spawnBot(0f, 2500f, 0f, 40f, 0).also { it.grace = 0f; it.thinkTimer = 1000f }
        kit.use(w.player, Powers.SIPHON, 1)
        repeat(30) { w.step(Cfg.STEP) }
        assertTrue("rival lost ${rival.mass}", rival.mass < 37.5f)
        assertTrue("you gained ${w.player.mass}", w.player.mass > 22.5f)
        assertEquals(40f, faraway.mass, 0.01f)
    }

    @Test
    fun phoenixSavesYouFromTheWallOnceThenIsSpent() {
        val w = emptyWorld(6, walls = true)
        val p = w.player
        p.ready(w.radius - 60f, 0f, 0f, 20f)
        p.phoenix = 10f
        repeat(60) { w.step(Cfg.STEP) }
        assertTrue("still alive after the wall", p.alive)
        assertEquals(0f, p.phoenix, 0.001f)
        assertTrue("safe for a moment", p.shield > 0f)
        // Without a phoenix the same crash is fatal.
        val w2 = emptyWorld(6, walls = true)
        w2.player.ready(w2.radius - 60f, 0f, 0f, 20f)
        repeat(60) { w2.step(Cfg.STEP) }
        assertFalse(w2.player.alive)
    }

    @Test
    fun phoenixSavesYouFromAHeadOnCrash() {
        val w = emptyWorld(7)
        val p = w.player
        p.ready(0f, 0f, 0f, 30f)
        p.phoenix = 10f
        val b = w.spawnBot(200f, 0f, 3.1415927f, 30f, 0)
        b.grace = 0f
        b.thinkTimer = 1000f
        repeat(120) { w.step(Cfg.STEP) }
        assertTrue("player survived", p.alive)
    }

    @Test
    fun newPowersAreRegisteredAtTheEndSoGuestIndexesStayValid() {
        val ids = Powers.all.map { it.id }
        assertEquals(listOf("shield", "magnet", "over", "freeze", "recharge", "feast", "dash", "vacuum", "ghost", "titan", "warp", "timewarp"), ids.take(12))
        assertEquals(listOf("phoenix", "thunder", "goldrush", "bloom", "siphon"), ids.drop(12))
    }
}
