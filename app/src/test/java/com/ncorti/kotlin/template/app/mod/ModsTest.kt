package com.ncorti.kotlin.template.app.mod

import com.ncorti.kotlin.template.app.game.Cfg
import com.ncorti.kotlin.template.app.game.PelletKind
import com.ncorti.kotlin.template.app.game.Pellets
import com.ncorti.kotlin.template.app.game.PowerState
import com.ncorti.kotlin.template.app.game.Powers
import com.ncorti.kotlin.template.app.game.Skins
import com.ncorti.kotlin.template.app.game.Snake
import com.ncorti.kotlin.template.app.game.World
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModsTest {
    /** The example from the modding guide, so the guide itself is tested. */
    private val guideExample: String = run {
        val t = java.io.File("src/main/assets/MODDING.md").readText()
        t.substring(t.lastIndexOf("```json") + 7, t.lastIndexOf("```")).trim()
    }

    @After
    fun cleanUp() {
        Skins.mods = emptyList()
        Powers.mods = emptyList()
        Pellets.mods = emptyList()
        Pellets.selectPool(false)
    }

    private fun ok(text: String): LoadedMod = (ModParser.parse(text) as ParseResult.Ok).mod

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((n, c) in files) {
                z.putNextEntry(ZipEntry(n))
                z.write(c.toByteArray())
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun theGuidesCompleteExampleLoadsWithoutAnyWarning() {
        val m = ok(guideExample)
        assertEquals("neon-pack", m.id)
        assertEquals(2, m.skins.size)
        assertEquals(2, m.powers.size)
        assertEquals(2, m.pellets.size)
        assertEquals(2, m.modes.size)
        assertEquals(2, m.codes.size)
        assertTrue("no warnings: ${m.warnings}", m.warnings.isEmpty())
        assertEquals("2 skins, 2 powers, 2 pellets, 2 modes, 2 codes", m.summary)
    }

    @Test
    fun codesPointAtTheModsOwnSkinsAndPowers() {
        val m = ok(guideExample)
        val hot = m.skins.first { it.name == "Hot Pink" }
        assertEquals(hot.id, m.codes["NEONPACK"]!!.skin)
        assertEquals(250, m.codes["NEONPACK"]!!.coins)
        assertEquals("neon-pack.berry-storm", m.codes["STORMY"]!!.power)
        assertTrue(hot.id >= Skins.FIRST_MOD_ID)
        // Ids stay the same between loads, so unlocked skins survive a restart.
        assertEquals(hot.id, ok(guideExample).skins.first { it.name == "Hot Pink" }.id)
    }

    @Test
    fun badEntriesAreSkippedWithWarningsNotRejected() {
        val m = ok(
            """{ "name": "Messy",
              "skins": [ {"name":"No colour"}, {"name":"Fine","head":"red"}, "oops" ],
              "powers": [ {"name":"Nothing","effects":["laser"]}, {"name":"Mixed","effects":["shield","laser"]} ],
              "pellets": [ {"name":"x"} ],
              "modes": [ {"name":"M","bots":999,"speed":50} ],
              "codes": [ {"code":"ab"}, {"code":"OKAY","coins":5,"power":"missing"} ] }""",
        )
        assertEquals(listOf("Fine"), m.skins.map { it.name })
        assertEquals(listOf("Mixed"), m.powers.map { it.name })
        assertEquals(listOf("shield"), m.powers[0].effects)
        assertEquals(0, m.pellets.size)
        assertEquals(40, m.modes[0].bots)
        assertEquals(2f, m.modes[0].speed, 0.001f)
        assertEquals(setOf("OKAY"), m.codes.keys)
        assertTrue("explains each problem: ${m.warnings}", m.warnings.size >= 6)
        assertTrue(m.warnings.any { it.contains("laser") })
    }

    @Test
    fun failuresAreClear() {
        assertTrue(ModParser.parse("not json") is ParseResult.Fail)
        assertTrue(ModParser.parse("{}") is ParseResult.Fail)
        assertTrue((ModParser.parse("{\"description\":\"x\"}") as ParseResult.Fail).message.contains("name"))
        assertTrue(ModParser.parseFile(zip("readme.txt" to "hi")) is ParseResult.Fail)
        // An empty mod is accepted but warned about.
        assertTrue(ok("{\"name\":\"Empty\"}").warnings.isNotEmpty())
    }

    @Test
    fun colourFormatsAreForgiving() {
        assertEquals(0xFFFF3DAA.toInt(), ModParser.color("#FF3DAA"))
        assertEquals(0xFFFF3DAA.toInt(), ModParser.color("ff3daa"))
        assertEquals(0xFFFFEE00.toInt(), ModParser.color("#fe0"))
        assertEquals(0x80112233.toInt(), ModParser.color("#80112233"))
        assertEquals(0xFFFFD700.toInt(), ModParser.color("gold"))
        assertNull(ModParser.color("#12"))
        assertNull(ModParser.color("banana"))
        assertNull(ModParser.color(5))
    }

    @Test
    fun zipsAreReadFromTheRootOrOneFolderAndPlainJsonToo() {
        val json = "{\"name\":\"Zipped\",\"skins\":[{\"name\":\"A\",\"head\":\"red\"}]}"
        assertEquals("Zipped", ok(ModParser.manifestFromZip(zip("mod.json" to json))!!).name)
        val inFolder = ModParser.parseFile(zip("pack/mod.json" to json, "pack/readme.md" to "x"))
        assertEquals("Zipped", (inFolder as ParseResult.Ok).mod.name)
        val plain = ModParser.parseFile(json.toByteArray())
        assertEquals("Zipped", (plain as ParseResult.Ok).mod.name)
        // The root file wins over a nested one.
        val both = ModParser.parseFile(zip("deep/x/mod.json" to json.replace("Zipped", "Deep"), "mod.json" to json))
        assertEquals("Zipped", (both as ParseResult.Ok).mod.name)
        assertTrue(ModParser.parseFile(ByteArray(6_000_000)) is ParseResult.Fail)
    }

    @Test
    fun modPowerFiresAllItsEffectsAndTracksThem() {
        val m = ok("""{"name":"P","powers":[{"name":"Combo","effects":["shield","magnet","bloom"],"duration":5,"cooldown":20}]}""")
        Powers.mods = m.powers
        val combo = Powers.byId("p.combo")!!
        val w = World(Random(1), botCount = 0, deadlyWalls = false, playerSkin = Skins.all[0], ambientFood = 0)
        val kit = PowerState()
        val s: Snake = w.player
        s.place(0f, 0f, 0f, 20f)
        assertTrue(kit.ready(s, combo, 1))
        assertTrue(kit.use(s, combo, 1))
        assertEquals(5f, s.shield, 0.01f)
        assertEquals(5f, s.magnet, 0.01f)
        assertEquals(28f, s.mass, 0.01f)
        assertTrue(kit.isActive(s, combo))
        assertFalse("not ready while active", kit.ready(s, combo, 1))
        assertEquals(10f, combo.duration(5), 0.01f)
        assertEquals(10f, combo.cooldown(5), 0.01f)
        // Built-in powers keep their indexes: mods come after them.
        assertEquals(Powers.all.size, Powers.indexOf(combo))
        assertEquals(Powers.all, Powers.available(true))
        assertEquals(Powers.all + combo, Powers.available(false))
    }

    @Test
    fun aPowerWhoseModWasSwitchedOffDoesNotCrashTheHud() {
        val m = ok("""{"name":"Q","powers":[{"name":"Gone","effects":["shield"]}]}""")
        Powers.mods = m.powers
        val gone = Powers.byId("q.gone")!!
        val kit = PowerState()
        Powers.mods = emptyList()
        val s = World(Random(1), botCount = 0, deadlyWalls = false, playerSkin = Skins.all[0], ambientFood = 0).player
        s.place(0f, 0f, 0f, 20f)
        assertEquals(0, kit.cooldownSeconds(s, gone))
        assertFalse(kit.isActive(s, gone))
    }

    @Test
    fun modPelletsSpawnOfflineGiveTheirEffectsAndStayOutOfOnlineRooms() {
        val ids = listOf(PelletKind(Pellets.FIRST_MOD_ID, "Zap", "", 0xFFFF0000.toInt(), 0xFFFFFFFF.toInt(), 30f, 100, mapOf("energy" to 40f, "shield" to 4f)))
        Pellets.mods = ids
        Pellets.selectPool(true)
        assertTrue(Pellets.pool.any { it.id == Pellets.FIRST_MOD_ID })
        assertEquals("Zap", Pellets.kind(Pellets.FIRST_MOD_ID).name)
        Pellets.selectPool(false)
        assertFalse(Pellets.pool.any { it.id == Pellets.FIRST_MOD_ID })

        val w = World(Random(2), botCount = 0, deadlyWalls = false, playerSkin = Skins.all[0], ambientFood = 0)
        w.player.place(0f, 0f, 0f, 10f)
        w.player.energy = 10f
        w.addFood(25f, 0f, 30f, 0xFFFF0000.toInt(), Pellets.FIRST_MOD_ID)
        repeat(10) { w.step(Cfg.STEP) }
        assertTrue("grew: ${w.player.mass}", w.player.mass >= 39.5f)
        assertTrue("energy: ${w.player.energy}", w.player.energy >= 49f)
        assertTrue("shield: ${w.player.shield}", w.player.shield > 3f)
    }

    @Test
    fun modWorldRulesApply() {
        val w = World(Random(3), botCount = 5, deadlyWalls = true, playerSkin = Skins.all[0], ambientFood = 100, startMass = 77f)
        assertEquals(77f, w.player.mass, 0.01f)
        assertTrue(w.snakes.drop(1).all { it.mass == 77f })
        val none = World(Random(4), botCount = 0, deadlyWalls = false, playerSkin = Skins.all[0], ambientFood = 800, specialChance = 0f)
        var special = 0
        for (i in 0 until Cfg.FOOD_CAP) if (none.falive[i] && none.fkind[i].toInt() != 0) special++
        assertEquals(0, special)
    }

    @Test
    fun modModesParseWithTheirOverrides() {
        val m = ok("""{"name":"M","modes":[{"name":"Rush","base":"frenzy","arena":"large","bots":3,"food":2,"speed":1.2,"startMass":30,"walls":true,"specialPellets":4},{"name":"Plain"}]}""")
        val r = m.modes[0]
        assertEquals("m.rush", r.id)
        assertEquals(3, r.base)
        assertEquals(6000f, r.arena)
        assertEquals(3, r.bots)
        assertEquals(30f, r.startMass)
        assertEquals(true, r.walls)
        val p = m.modes[1]
        assertEquals(0, p.base)
        assertNull(p.arena)
        assertNull(p.bots)
        assertNull(p.walls)
        assertEquals(1f, p.specialPellets, 0.001f)
    }
}
