package com.ncorti.kotlin.template.app.net

import com.ncorti.kotlin.template.app.game.Cfg
import com.ncorti.kotlin.template.app.game.Pellets
import com.ncorti.kotlin.template.app.game.Powers
import com.ncorti.kotlin.template.app.game.Skins
import com.ncorti.kotlin.template.app.game.Snake
import com.ncorti.kotlin.template.app.game.World
import com.ncorti.kotlin.template.app.game.WorldListener
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Host and guest wired together in memory (no sockets), exactly as the relay would connect them. */
class NetTest {
    private class Room(bots: Int = 2, walls: Boolean = false, arena: Float = Cfg.ARENA_RADIUS) {
        val hostWorld = World(Random(3), botCount = bots, deadlyWalls = walls, playerSkin = Skins.all[0], arenaRadius = arena)
        val guestWorld = World(Random(4), botCount = 0, deadlyWalls = false, playerSkin = Skins.all[1], ambientFood = 0)
        lateinit var guest: GuestLogic
        val killed = ArrayList<String>()
        var over: IntArray? = null
        var respawned = 0

        val host = HostLogic(
            hostWorld,
            object : NetLink {
                override fun send(frame: JSONObject) {
                    // relay: {t:"m", to:1, m} -> guest receives {t:"m", m}
                    guest.handle(JSONObject().put("t", "m").put("m", frame.getJSONObject("m")))
                }
                override fun close() {}
            },
        )

        init {
            hostWorld.listener = object : WorldListener {
                override fun onSnakeDied(snake: Snake, killer: Snake?) = host.snakeDied(snake, killer)
            }
            guest = GuestLogic(
                guestWorld,
                object : NetLink {
                    override fun send(frame: JSONObject) {
                        // relay: guest {t:"m", m} -> host receives {t:"m", from:1, m}
                        host.handle(JSONObject().put("t", "m").put("from", 1).put("m", frame.getJSONObject("m")))
                    }
                    override fun close() {}
                },
                Protocol.hello("Bob", 0xFF00FF00.toInt(), 0xFF004400.toInt(), true, false, 2, IntArray(5) { 3 }),
                object : GuestLogic.Listener {
                    override fun onKilled(victim: String) { killed.add(victim) }
                    override fun onOver(score: Int, rank: Int, length: Int, kills: Int) { over = intArrayOf(score, rank, length, kills) }
                    override fun onRespawned() { respawned++ }
                },
            )
            host.handle(JSONObject().put("t", "peer").put("id", 1).put("name", "Bob").put("join", true))
            guest.sendHello()
        }

        fun run(seconds: Float, angle: Float? = null, boost: Boolean = false) {
            val dt = 1f / 60f
            repeat((seconds * 60).toInt()) {
                if (angle != null) guest.sendInput(angle, boost, dt)
                host.beforeStep()
                hostWorld.step(Cfg.STEP)
                host.afterFrame(dt)
                guest.update(dt)
            }
        }

        val remote: Snake get() = hostWorld.snakes.first { it.remote }
    }

    @Test
    fun guestJoinsAndSeesTheArena() {
        val r = Room()
        r.run(2f)
        assertTrue("snapshots arrive", r.guest.snapshots > 10)
        assertTrue(r.guestWorld.player.alive)
        assertEquals("start size is the standard size for everyone", Cfg.START_MASS, r.remote.mass, 6f)
        assertEquals(2, r.hostWorld.snakes.count { !it.isPlayer && !it.remote })
        // Guest sees its own body where the host has it.
        val me = r.guestWorld.player
        val host = r.remote
        assertTrue("positions match: ${me.xs[0]},${me.ys[0]} vs ${host.xs[0]},${host.ys[0]}", hypot(me.xs[0] - host.xs[0], me.ys[0] - host.ys[0]) < 25f)
        assertEquals(host.n, me.n)
        assertTrue("food was mirrored", r.guestWorld.aliveFood > 0)
        assertTrue("leaderboard mirrored", r.guest.board.isNotEmpty())
    }

    @Test
    fun guestMapKnowsEveryPlayerEvenFarAwayWithNames() {
        val r = Room(bots = 14)
        r.run(3f)
        val hostOthers = r.hostWorld.snakes.filter { it.alive && !it.remote && !it.isPlayer }
        val guestOthers = r.guestWorld.snakes.filter { it.alive && !it.isPlayer }
        // Everyone except the guest itself (host's own snake + bots) is known on the guest.
        assertEquals(hostOthers.size + 1, guestOthers.size)
        val names = guestOthers.map { it.name }.toSet()
        assertFalse("names arrived: $names", names.contains("Player"))
        for (b in hostOthers) {
            val g = guestOthers.firstOrNull { it.name == b.name }
            assertNotNull("guest knows ${b.name}", g)
            assertTrue("position close", hypot(g!!.xs[0] - b.xs[0], g.ys[0] - b.ys[0]) < 150f)
        }
    }

    @Test
    fun hostMapSizeReachesTheGuest() {
        val r = Room(bots = 4, arena = 2600f)
        r.run(1f)
        assertEquals(2600f, r.guestWorld.arena, 1f)
        assertEquals(2600f, r.guestWorld.radius, 1f)
        for (s in r.hostWorld.snakes) assertTrue("inside the small arena", hypot(s.xs[0], s.ys[0]) < 2600f)
    }

    @Test
    fun guestMotionIsSmoothBetweenSnapshots() {
        val r = Room(bots = 0)
        r.run(2f)
        // Per-frame movement of the guest's own head should stay close to the real speed (no stop-and-go).
        var prev = r.guestWorld.player.xs[0] to r.guestWorld.player.ys[0]
        var maxStep = 0f
        var minStep = 1e9f
        val dt = 1f / 60f
        repeat(120) {
            r.run(dt)
            val p = r.guestWorld.player
            val st = hypot(p.xs[0] - prev.first, p.ys[0] - prev.second)
            maxStep = maxOf(maxStep, st); minStep = minOf(minStep, st)
            prev = p.xs[0] to p.ys[0]
        }
        assertTrue("min step $minStep max $maxStep", minStep > 0.5f && maxStep < Cfg.BASE_SPEED * 2.2f * dt)
    }

    @Test
    fun guestSteeringAndBoostReachTheHostSnake() {
        val r = Room()
        r.run(1f)
        val target = 1.0f
        r.run(1.5f, angle = target, boost = true)
        assertTrue("host snake turned to the requested angle: ${r.remote.angle}", abs(r.remote.angle - target) < 0.3f)
        assertTrue("boost applied on host", r.remote.energy < r.remote.maxEnergy - 1f)
        assertEquals("tank upgrade level 2 applied", Powers.tankCapacity(2), r.remote.maxEnergy, 0.01f)
    }

    @Test
    fun guestPowersWorkWithHostSideCooldowns() {
        val r = Room()
        r.run(0.5f)
        r.guest.requestPower(0) // shield, level 3 in the hello
        r.run(0.5f)
        assertTrue("shield on host snake", r.remote.shield > 0f)
        val expected = Powers.SHIELD.duration(3)
        assertEquals(expected, r.remote.shield, 1.2f)
        assertTrue("guest HUD sees it active", r.guest.powers[0].first > 0)
        // Using it again right away does nothing (cooldown).
        val before = r.remote.shield
        r.guest.requestPower(0)
        r.run(0.1f)
        assertTrue(r.remote.shield <= before)
        r.run(Powers.SHIELD.duration(3) + 1f)
        assertTrue("now cooling down", r.guest.powers[0].second > 0)
    }

    @Test
    fun eliminationReportsToGuestAndRespawnBringsThemBack() {
        val r = Room(bots = 0, walls = true)
        r.run(0.2f)
        r.remote.grace = 0f
        r.remote.xs[0] = Cfg.ARENA_RADIUS + 20f
        r.run(0.5f)
        assertFalse(r.remote.alive)
        val o = r.over
        assertNotNull("guest told it was eliminated", o)
        r.guest.requestRespawn()
        r.run(1f)
        assertTrue(r.remote.alive)
        assertTrue("guest sees itself alive again", r.guestWorld.player.alive)
        assertEquals(1, r.respawned)
        assertEquals("respawn is standard size", Cfg.START_MASS, r.remote.mass, 3f)
    }

    @Test
    fun guestLeavingFreesTheSlotAndTurnsBodyIntoFood() {
        val r = Room(bots = 0)
        r.run(1f)
        val slot = r.remote
        val foodBefore = r.hostWorld.aliveFood
        r.host.handle(JSONObject().put("t", "peer").put("id", 1).put("join", false))
        assertTrue(slot.gone)
        assertFalse(slot.alive)
        assertTrue(r.hostWorld.aliveFood > foodBefore)
        // A new guest reuses the slot instead of growing the list forever.
        val count = r.hostWorld.snakes.size
        r.host.handle(JSONObject().put("t", "peer").put("id", 2).put("name", "Cy").put("join", true))
        r.host.handle(
            JSONObject().put("t", "m").put("from", 2)
                .put("m", Protocol.hello("Cy", 1, 2, false, false, 0, IntArray(5))),
        )
        assertEquals(count, r.hostWorld.snakes.size)
    }

    @Test
    fun bodyPackingKeepsShapeWithinAFewUnits() {
        val s = Snake(0, true, "t")
        s.place(0f, 0f, 0f, 120f) // long body
        for (i in 0 until s.n) { // bend it
            s.xs[i] = i * 8f
            s.ys[i] = kotlin.math.sin(i * 0.15f) * 40f
        }
        val packed: JSONArray = Protocol.packBody(s)
        assertTrue("downsampled to <= ${Protocol.MAX_SAMPLES} points", packed.length() / 2 <= Protocol.MAX_SAMPLES + 1)
        val ox = FloatArray(Cfg.MAX_SEGS)
        val oy = FloatArray(Cfg.MAX_SEGS)
        Protocol.unpackBody(s.n, packed, ox, oy)
        var worst = 0f
        for (i in 0 until s.n) worst = maxOf(worst, hypot(ox[i] - s.xs[i], oy[i] - s.ys[i]))
        assertTrue("max reconstruction error $worst", worst < 4f)
        assertEquals(s.xs[s.n - 1], ox[s.n - 1], 1f) // tail is exact
    }

    @Test
    fun serverAddressesAreNormalized() {
        assertEquals("ws://192.168.1.2:8080", RelayClient.normalize("192.168.1.2:8080"))
        assertEquals("wss://my.app", RelayClient.normalize("https://my.app"))
        assertEquals("ws://x.y", RelayClient.normalize(" http://x.y "))
        assertEquals("wss://x.y/z", RelayClient.normalize("wss://x.y/z"))
    }

    @Test
    fun guestPlaysTheHostsModeAndSeesBombs() {
        val r = Room(bots = 0)
        r.hostWorld.mode = com.ncorti.kotlin.template.app.game.GameMode.BOMBS
        var sawBombs = false
        var booms = 0
        r.guestWorld.onBomb = { _, _ -> booms++ }
        repeat(12) {
            r.run(1f)
            if (r.guestWorld.bombCount > 0) sawBombs = true
        }
        assertEquals(com.ncorti.kotlin.template.app.game.GameMode.BOMBS, r.guestWorld.mode)
        assertTrue(sawBombs)
        assertTrue(booms > 0)
    }

    @Test
    fun guestSeesSpecialPelletKindsAndNewPowerEffects() {
        val r = Room(bots = 0)
        r.run(1f)
        val me = r.remote
        r.hostWorld.addFood(me.xs[0] + 300f, me.ys[0], 50f, 0xFF5CE1FF.toInt(), Pellets.DIAMOND)
        me.siphon = 5f
        me.phoenix = 5f
        r.run(0.7f)
        var diamonds = 0
        for (i in 0 until Cfg.FOOD_CAP) {
            if (r.guestWorld.falive[i] && r.guestWorld.fkind[i].toInt() == Pellets.DIAMOND) diamonds++
        }
        assertTrue("guest sees a diamond pellet", diamonds >= 1)
        assertTrue(r.guestWorld.player.siphon > 0f)
        assertTrue(r.guestWorld.player.phoenix > 0f)
    }
}
