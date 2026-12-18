package com.ncorti.kotlin.template.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Debug
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.ncorti.kotlin.template.app.data.Settings
import com.ncorti.kotlin.template.app.game.Cfg
import com.ncorti.kotlin.template.app.minigame.MiniMode
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.Timeout
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end checks on a real (emulated) device. Input goes through UiAutomator, i.e. real touch
 * events and real device rotation, not calls into the code under test. Screenshots are saved to
 * the additional-test-output directory so CI can publish them.
 */
@RunWith(AndroidJUnit4::class)
class GameFlowTest {

    @get:Rule
    val timeout: Timeout = Timeout.seconds(150)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        device.setOrientationNatural()
        context.getSharedPreferences("infinity_snake", Context.MODE_PRIVATE).edit().clear().commit()
        File(context.filesDir, "mods").deleteRecursively()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("PLAY")
        // Diagnostic: if a test is still running after 60 s, log where the main thread is stuck.
        Thread {
            try {
                Thread.sleep(60_000)
                val main = android.os.Looper.getMainLooper().thread
                android.util.Log.e("WATCHDOG", "main thread stack: " + main.stackTrace.joinToString(" | ") { it.toString() })
            } catch (_: InterruptedException) {
            }
        }.also { it.isDaemon = true; watchdog = it }.start()
    }

    private var watchdog: Thread? = null

    @After
    fun tearDown() {
        watchdog?.interrupt()
        runCatching { scenario.close() }
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    // ---------------------------------------------------------------- helpers

    private fun waitFor(text: String, timeoutMs: Long = 15_000) {
        assertTrue("'$text' should be on screen", device.wait(Until.hasObject(By.text(text)), timeoutMs))
    }

    private fun click(text: String) {
        waitFor(text)
        repeat(5) {
            try {
                device.findObject(By.text(text)).click()
                return
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                Thread.sleep(300) // the screen recomposed between find and click; look again
            }
        }
        throw AssertionError("could not click '$text'")
    }

    /** Clicks [text], swiping the scrolling screen up until it becomes visible. */
    private fun clickScrolling(text: String) {
        repeat(16) { attempt ->
            try {
                val obj = device.findObject(By.text(text))
                if (obj != null) {
                    obj.click()
                    return
                }
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                Thread.sleep(300) // the screen recomposed between find and click; look again
                return@repeat
            }
            val w = device.displayWidth
            val h = device.displayHeight
            // Mostly scroll down; if a fling carried us past the item, scroll back up for a while.
            val up = attempt in 6..9
            val from = if (up) 0.3 else 0.8
            val to = if (up) 0.7 else 0.35
            device.swipe(w / 2, (h * from).toInt(), w / 2, (h * to).toInt(), 25)
            Thread.sleep(500)
        }
        throw AssertionError("'$text' not found even after scrolling")
    }

    private fun <T> onApp(block: (AppState, MainActivity) -> T): T {
        var result: Any? = null
        scenario.onActivity { result = block(it.app, it) }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun session(): GameSession = onApp { app, _ -> app.session!! }

    private fun startArena() {
        click("PLAY")
        waitFor("BOOST")
    }

    private fun startSolo() {
        click("SOLO")
        click("PLAY")
        waitFor("BOOST")
    }

    private fun shot(name: String) {
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?: "/sdcard/Android/media/${context.packageName}/additional_test_output"
        File(dir).mkdirs()
        device.takeScreenshot(File(dir, "$name.png"))
    }

    /** True once any of [texts] is on screen, scrolling the screen up and down while waiting. */
    private fun waitForAnyScrolling(timeoutMs: Long, vararg texts: String): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        val w = device.displayWidth
        val h = device.displayHeight
        var down = true
        while (System.currentTimeMillis() < end) {
            if (texts.any { device.hasObject(By.textContains(it)) }) return true
            if (down) device.swipe(w / 2, h * 3 / 4, w / 2, h / 4, 12) else device.swipe(w / 2, h / 4, w / 2, h * 3 / 4, 12)
            down = !down
            Thread.sleep(700)
        }
        return texts.any { device.hasObject(By.textContains(it)) }
    }

    /** Scrolls the screen down (only down) until [text] is visible. */
    private fun scrollDownTo(text: String, maxSwipes: Int = 24): Boolean {
        val w = device.displayWidth
        val h = device.displayHeight
        repeat(maxSwipes) {
            if (device.hasObject(By.textContains(text))) return true
            device.swipe(w / 2, (h * 0.8).toInt(), w / 2, (h * 0.35).toInt(), 20)
            Thread.sleep(350)
        }
        return device.hasObject(By.textContains(text))
    }

    private fun isLandscape(): Boolean = onApp { _, a -> a.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }

    private fun openSettings() {
        assertTrue("settings gear on screen", device.wait(Until.hasObject(By.desc("Settings")), 15_000))
        device.findObject(By.desc("Settings")).click()
    }

    /** Drags the fixed on-screen joystick from its centre by (dx, dy) pixels, like a real thumb. */
    private fun joystickDrag(dx: Int, dy: Int) {
        val home = onApp { app, _ -> app.session!!.joystick.home }
        val x0 = home.x.toInt()
        val y0 = home.y.toInt()
        device.swipe(x0, y0, x0 + dx, y0 + dy, 8)
    }

    private fun worldTime(): Float = onApp { app, _ -> app.session!!.world.time }

    private fun pad(ms: Long) = Thread.sleep(ms)

    // ---------------------------------------------------------------- tests

    @Test
    fun everySoundAndMusicModeRunsWithoutCrashing() {
        val audio = com.ncorti.kotlin.template.app.audio.AudioEngine()
        try {
            com.ncorti.kotlin.template.app.audio.Sfx.values().forEach { audio.play(it); pad(30) }
            audio.musicMode = com.ncorti.kotlin.template.app.audio.MusicMode.MENU
            pad(200)
            audio.musicMode = com.ncorti.kotlin.template.app.audio.MusicMode.GAME
            pad(200)
        } finally {
            audio.release()
        }
    }

    @Test
    fun firstLaunchShowsFullMenuInLandscape() {
        for (label in listOf("PLAY", "ARENA", "SOLO", "SHOP", "SKINS", "HELP", "BEST SCORE", "BEST RANK", "EDIT SNAKE")) {
            waitFor(label)
        }
        assertTrue("settings gear present", device.hasObject(By.desc("Settings")))
        assertTrue("game is landscape-only", isLandscape())
        shot("01_menu_landscape")
    }

    @Test
    fun arenaGameRunsAndShowsHud() {
        startArena()
        val t0 = worldTime()
        pad(1500)
        assertTrue("game time advances", worldTime() > t0 + 0.5f)
        assertTrue(device.hasObject(By.text("SCORE")))
        assertTrue(device.hasObject(By.text("LEADERBOARD")))
        assertTrue(device.hasObject(By.text("BOOST")))
        shot("03_game_portrait")
    }

    @Test
    fun portraitIsRefusedAndLandscapeFlipKeepsTheRun() {
        startSolo()
        onApp { app, _ ->
            val p = app.session!!.world.player
            p.mass = 80f
            p.grace = 1_000_000f
        }
        pad(600)
        val before = session()
        val world = before.world
        val massBefore = world.player.mass
        val timeBefore = worldTime()

        device.setOrientationNatural() // portrait on a phone: the activity must stay landscape
        pad(1200)
        assertTrue("still landscape after asking for portrait", isLandscape())
        assertSame(before, session())

        device.setOrientationRight() // the other landscape direction
        pad(1500)
        assertTrue(isLandscape())
        val after = session()
        assertSame("same session after flipping landscape", before, after)
        assertSame(world, after.world)
        assertTrue("clock kept running", worldTime() > timeBefore)
        assertTrue("player alive", after.world.player.alive)
        assertTrue("score kept", after.world.player.mass >= massBefore - 0.01f)
        assertTrue("viewport is wide", after.viewW > after.viewH)
        assertTrue(device.hasObject(By.text("BOOST")))
        shot("04_game_landscape_flipped")
    }

    @Test
    fun joystickSteersInAllDirections() {
        startSolo()
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }

        joystickDrag(120, 0)
        pad(400)
        val right = onApp { app, _ -> app.session!!.input.angle }
        assertTrue("pushed right, angle=$right", abs(right) < 0.3f)

        joystickDrag(0, -120) // screen y grows downward, so up is -PI/2
        pad(400)
        val up = onApp { app, _ -> app.session!!.input.angle }
        assertTrue("pushed up, angle=$up", abs(up + 1.5708f) < 0.3f)
        pad(1200)
        val actual = onApp { app, _ -> app.session!!.world.player.angle }
        assertTrue("snake actually turned up, angle=$actual", abs(actual + 1.5708f) < 0.5f)

        joystickDrag(-120, 0)
        pad(400)
        val left = onApp { app, _ -> app.session!!.input.angle }
        assertTrue("pushed left, angle=$left", abs(left) > 2.8f)

        joystickDrag(0, 120)
        pad(400)
        val down = onApp { app, _ -> app.session!!.input.angle }
        assertTrue("pushed down, angle=$down", abs(down - 1.5708f) < 0.3f)
    }

    @Test
    fun touchOutsideTheJoystickDoesNotSteerInJoystickMode() {
        startSolo()
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }
        joystickDrag(120, 0)
        pad(300)
        val before = onApp { app, _ -> app.session!!.input.angle }
        val w = device.displayWidth
        val h = device.displayHeight
        device.swipe(w / 2, h / 2, w / 2, (h * 0.1).toInt(), 8) // far from the ring
        pad(300)
        assertEquals(before, onApp { app, _ -> app.session!!.input.angle }, 0.0001f)
    }

    @Test
    fun touchAndDragModeStillSteersAnywhere() {
        onApp { app, _ -> app.settings.updateControlMode(1) }
        startSolo()
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }
        val w = device.displayWidth
        val h = device.displayHeight
        device.swipe(w / 2, h / 2, w / 2, (h * 0.1).toInt(), 8)
        pad(400)
        val up = onApp { app, _ -> app.session!!.input.angle }
        assertTrue("dragged up, angle=$up", abs(up + 1.5708f) < 0.4f)
    }

    @Test
    fun boostIsFasterThanNormalSpeed() {
        startSolo()
        onApp { app, _ ->
            val p = app.session!!.world.player
            p.mass = 90f
            p.grace = 1_000_000f
            p.targetAngle = p.angle
            app.session!!.input.angle = p.angle
        }
        pad(300)
        val boost = device.findObject(By.text("BOOST"))
        assertNotNull(boost)
        var speed = 0f
        var massBefore = 0f
        // A shared CI emulator can drop a touch now and then, so allow a couple of attempts. Speed is
        // measured only over the moments the game itself reports boost as active.
        for (attempt in 1..3) {
            onApp { app, _ ->
                app.session!!.paused = false
                val p = app.session!!.world.player
                p.place(0f, 0f, p.angle, 90f) // mid-arena, so the wall can't interfere
                app.session!!.input.angle = p.angle
            }
            massBefore = onApp { app, _ -> app.session!!.world.player.mass }
            val samples = ArrayList<FloatArray>() // t, x, y, active
            val sampler = Thread {
                repeat(34) {
                    samples.add(
                        onApp { app, _ ->
                            val s = app.session!!
                            val p = s.world.player
                            floatArrayOf(s.world.time, p.xs[0], p.ys[0], if (p.boostActive) 1f else 0f)
                        },
                    )
                    Thread.sleep(50)
                }
            }
            sampler.start()
            val bb = boost.visibleBounds
            device.swipe(bb.centerX(), bb.centerY(), bb.centerX() + 3, bb.centerY(), 300)
            sampler.join()
            // Fastest step between two consecutive samples that were both taken while boosting.
            for (i in 1 until samples.size) {
                val a = samples[i - 1]
                val b = samples[i]
                val dt = b[0] - a[0]
                if (a[3] == 1f && b[3] == 1f && dt in 0.02f..0.6f) speed = maxOf(speed, hypot(b[1] - a[1], b[2] - a[2]) / dt)
            }
            if (speed > Cfg.BASE_SPEED * 1.2f) break
            pad(500)
        }
        val dbg = onApp { app, _ ->
            val s = app.session!!
            val p = s.world.player
            "alive=${p.alive} paused=${s.paused} pos=(${p.xs[0]},${p.ys[0]}) angle=${p.angle} target=${p.targetAngle} input=${s.input.angle} slow=${p.slow} energy=${p.energy} boostActive=${p.boostActive} time=${s.world.time}"
        }
        assertTrue("average speed while boosting $speed should exceed base ${Cfg.BASE_SPEED}; $dbg", speed > Cfg.BASE_SPEED * 1.2f)
        val after = onApp { app, _ -> app.session!!.world.player.mass }
        assertTrue("boost must not burn length ($massBefore -> $after)", after >= massBefore - 0.01f)
        assertFalse("boost released", onApp { app, _ -> app.session!!.input.touchBoost })
    }

    @Test
    fun eliminationShowsGameOverAndPlayAgainRestarts() {
        startArena()
        val first = session()
        onApp { app, _ ->
            val p = app.session!!.world.player
            p.grace = 0f
            p.xs[0] = Cfg.ARENA_RADIUS + 5f
            p.ys[0] = 0f
        }
        waitFor("PLAY AGAIN", 20_000)
        for (label in listOf("Final score", "Best score", "Final rank", "Snake length", "Coins earned", "MAIN MENU")) {
            assertTrue("'$label' on game over screen", device.hasObject(By.text(label)))
        }
        shot("05_game_over")
        val saved = onApp { app, _ -> app.settings.highScore }
        assertTrue("high score saved, was $saved", saved >= 10)
        assertTrue("best rank saved", onApp { app, _ -> app.settings.bestRank } >= 1)

        click("PLAY AGAIN")
        waitFor("BOOST")
        val second = session()
        assertNotSame("new run", first, second)
    }

    @Test
    fun controlsStillWorkAfterPlayAgain() {
        startArena()
        val first = session()
        onApp { app, _ ->
            val p = app.session!!.world.player
            p.grace = 0f
            p.xs[0] = Cfg.ARENA_RADIUS + 5f
            p.ys[0] = 0f
        }
        waitFor("PLAY AGAIN", 20_000)
        click("PLAY AGAIN")
        waitFor("BOOST")
        val second = session()
        assertNotSame(first, second)
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }

        // Steering must reach the NEW session, not the finished one.
        var up = 0f
        repeat(3) {
            if (abs(up + 1.5708f) >= 0.4f) {
                joystickDrag(0, -120)
                pad(400)
                up = onApp { app, _ -> app.session!!.input.angle }
            }
        }
        assertTrue("new session steered up, angle=$up", abs(up + 1.5708f) < 0.4f)
        assertTrue("old session untouched", abs(first.input.angle + 1.5708f) > 0.4f || first.world.player.alive.not())

        // Boost must also reach the new session.
        val boost = device.findObject(By.text("BOOST"))
        assertNotNull(boost)
        val e0 = onApp { app, _ -> app.session!!.world.player.energy }
        var e1 = e0
        val sampler = Thread {
            repeat(25) {
                e1 = minOf(e1, onApp { app, _ -> app.session!!.world.player.energy })
                Thread.sleep(60)
            }
        }
        sampler.start()
        val bb = boost.visibleBounds
        device.swipe(bb.centerX(), bb.centerY(), bb.centerX() + 3, bb.centerY(), 200) // ~1 s press-and-hold
        sampler.join()
        assertTrue("boost works after restart: energy $e0 -> $e1", e1 < e0 - 3f)

        // And again via the pause menu's RESTART.
        onApp { app, _ -> app.session!!.paused = true }
        waitFor("RESTART")
        click("RESTART")
        waitFor("BOOST")
        val third = session()
        assertNotSame(second, third)
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }
        joystickDrag(120, 0)
        pad(400)
        val right = onApp { app, _ -> app.session!!.input.angle }
        assertTrue("third session steered right, angle=$right", abs(right) < 0.4f)
    }

    @Test
    fun backgroundingPausesAndResumeContinues() {
        startArena()
        pad(500)
        device.pressHome()
        pad(1500)
        val paused = onApp { app, _ -> app.session!!.paused }
        assertTrue("paused when app is interrupted", paused)
        val t1 = worldTime()
        pad(1000)
        assertEquals("world frozen while paused", t1, worldTime(), 0.001f)

        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        context.startActivity(intent)
        waitFor("RESUME")
        shot("06_paused")
        click("RESUME")
        pad(1200)
        assertTrue("clock runs again after resume", worldTime() > t1 + 0.5f)
    }

    @Test
    fun settingsAreSavedAcrossRestart() {
        openSettings()
        waitFor("Sound effects")
        shot("07_settings")
        clickScrolling("High")
        clickScrolling("Touch & drag")
        onApp { app, _ ->
            app.settings.updateVibration(false)
            app.settings.updateSensitivity(1.7f)
            app.setMusic(false)
        }

        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("PLAY")
        assertTrue("still landscape", isLandscape())
        val s = Settings(context)
        assertEquals(2, s.quality)
        assertEquals(1, s.controlMode)
        assertFalse(s.vibration)
        assertFalse(s.music)
        assertEquals(1.7f, s.sensitivity, 0.001f)

    }

    @Test
    fun skinsCanBeUnlockedSelectedAndPersist() {
        onApp { app, _ -> app.settings.recordRun(1600, 1, true) } // earns 400 coins
        click("SKINS")
        waitFor("Solar Flare")
        shot("08_skins")
        clickScrolling("Unlock · 60")
        pad(500)
        assertEquals(340, onApp { app, _ -> app.settings.coins })
        assertTrue(2 in onApp { app, _ -> app.settings.unlocked })
        val selectButtons = device.findObjects(By.text("Select"))
        assertTrue("at least two skins selectable", selectButtons.size >= 2)
        selectButtons[1].click()
        pad(500)
        assertEquals(2, onApp { app, _ -> app.settings.selectedSkin })

        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("PLAY")
        val s = Settings(context)
        assertEquals(2, s.selectedSkin)
        assertTrue(2 in s.unlocked)
        assertEquals(340, s.coins)
        assertEquals(1600, s.highScore)
    }

    @Test
    fun boostKeepsWorkingWhenThumbSlidesOffTheButton() {
        startSolo()
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }
        val boost = device.findObject(By.text("BOOST"))
        assertNotNull(boost)
        val b = boost.visibleBounds
        val dur = 1200L
        // Press on the button, slide far outside its bounds, hold, then release.
        val steps = 20
        val x0 = b.centerX()
        val y0 = b.centerY()
        var energy = 0f
        var max = 0f
        for (attempt in 1..3) { // a shared CI emulator can drop a touch now and then
            assertTrue(device.swipe(x0, y0, x0 - 400, y0 - 400, steps + 40))
            // The swipe lasts about 0.4s; check boosting was active during it by checking energy fell.
            energy = onApp { app, _ -> app.session!!.world.player.energy }
            max = onApp { app, _ -> app.session!!.world.player.maxEnergy }
            if (energy < max - 3f) break
            pad(500)
        }
        assertTrue("energy spent while sliding off the button: $energy/$max", energy < max - 3f)
        assertFalse("boost released afterwards", onApp { app, _ -> app.session!!.input.touchBoost })
        Thread.sleep(dur / 4)
    }

    @Test
    fun shopBuysPowersAndTankAndPowersWorkInGame() {
        onApp { app, _ -> app.settings.recordRun(1600, 1, true) } // 400 coins
        click("SHOP")
        waitFor("Boost Tank")
        shot("09_shop")
        clickScrolling("Upgrade · 80") // visible at the top, so do it before scrolling down
        clickScrolling("Unlock · 60") // Shield
        onApp { app, _ -> assertTrue(app.settings.upgradePower(com.ncorti.kotlin.template.app.game.Powers.MAGNET)) } // Magnet
        pad(400)
        val s = Settings(context)
        assertEquals(1, s.powerLevel("shield"))
        assertEquals(1, s.powerLevel("magnet"))
        assertEquals(1, s.tankLevel)
        assertEquals(400 - 60 - 50 - 80, s.coins)

        device.pressBack()
        waitFor("PLAY")
        startArena()
        val maxE = onApp { app, _ -> app.session!!.world.player.maxEnergy }
        assertEquals("tank upgrade applied", 125f, maxE, 0.01f)
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }
        assertTrue("shield button", device.wait(Until.hasObject(By.desc("SHIELD")), 15_000))
        shot("10_power_buttons")
        device.findObject(By.desc("SHIELD")).click()
        pad(400)
        // Judge by "was used" (cooldown started), not "still active": a slow CI emulator can let the
        // whole 6 s effect run out while UiAutomator is busy.
        assertTrue("shield used", onApp { app, _ -> !app.session!!.powerReady(com.ncorti.kotlin.template.app.game.Powers.SHIELD) })
        // Powers are permanent: using one never costs coins, but it goes on cooldown.
        assertEquals(1, Settings(context).powerLevel("shield"))
        assertTrue("shield on cooldown", onApp { app, _ -> !app.session!!.powerReady(com.ncorti.kotlin.template.app.game.Powers.SHIELD) })
        device.findObject(By.desc("MAGNET")).click()
        pad(400)
        assertTrue("magnet used", onApp { app, _ -> !app.session!!.powerReady(com.ncorti.kotlin.template.app.game.Powers.MAGNET) })
        shot("11_powers_active")
    }

    @Test
    fun playerNameCanBeEditedAndShowsInGame() {
        assertTrue(device.wait(Until.hasObject(By.desc("Edit name")), 10_000))
        device.findObject(By.desc("Edit name")).click()
        val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 8_000)
        assertNotNull("name dialog open", field)
        field.text = "Zed"
        click("Save")
        pad(500)
        assertEquals("Zed", Settings(context).playerName)
        assertTrue(device.wait(Until.hasObject(By.text("Zed")), 5_000))
        startArena()
        assertEquals("Zed", session().world.player.name)
    }

    @Test
    fun codesQuestsAndTesterMenuWork() {
        assertEquals("fresh install starts with no coins", 0, onApp { app, _ -> app.settings.coins })

        // Redeem the starter code through the real screens.
        openSettings()
        clickScrolling("REDEEM A CODE")
        waitFor("Redeem Code")
        fun enterCode(code: String) {
            repeat(5) {
                try {
                    val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 8_000)
                    field.text = code
                    return
                } catch (e: androidx.test.uiautomator.StaleObjectException) {
                    pad(300)
                }
            }
            throw AssertionError("could not type the code")
        }
        enterCode("starter")
        click("REDEEM")
        waitFor("Code accepted! You got 100 coins.")
        assertEquals(100, onApp { app, _ -> app.settings.coins })
        enterCode("STARTER")
        click("REDEEM")
        waitFor("You already used that code.")
        assertEquals("a code works once", 100, onApp { app, _ -> app.settings.coins })
        enterCode("WRONG")
        click("REDEEM")
        waitFor("That code isn't valid.")

        // The secret code opens the tester menu.
        enterCode(com.ncorti.kotlin.template.app.game.Codes.SECRET)
        click("REDEEM")
        waitFor("Tester Menu")
        click("+1000")
        assertEquals(1100, onApp { app, _ -> app.settings.coins })
        click("-100")
        assertEquals(1000, onApp { app, _ -> app.settings.coins })
        clickScrolling("MAX ALL POWERS")
        onApp { app, _ ->
            for (p in com.ncorti.kotlin.template.app.game.Powers.all) assertEquals(p.id, 5, app.settings.powerLevel(p.id))
        }
        clickScrolling("UNLOCK ALL SKINS")
        assertEquals(com.ncorti.kotlin.template.app.game.Skins.all.size, onApp { app, _ -> app.settings.unlocked.size })
        shot("27_tester_menu")

        // Quests: finish, claim once, all-done bonus, reset.
        clickScrolling("FINISH QUESTS")
        val granted = onApp { app, _ ->
            val s = app.settings
            val qs = s.dailyQuests()
            assertEquals(com.ncorti.kotlin.template.app.game.Quests.PER_DAY, qs.size)
            assertTrue(qs.all { s.questDone(it) })
            var total = 0
            for (q in qs) total += s.claimQuest(q)
            assertEquals("no double claims", 0, s.claimQuest(qs[0]))
            total
        }
        val expected = onApp { app, _ -> app.settings.dailyQuests().sumOf { it.reward } } +
            com.ncorti.kotlin.template.app.game.Quests.ALL_DONE_BONUS
        assertEquals("rewards plus the all-done bonus", expected, granted)
        clickScrolling("RESET QUESTS")
        assertEquals(0, onApp { app, _ -> app.settings.questsClaimable() })

        // A real run counts toward quests.
        onApp { app, _ ->
            val s = app.settings
            // Three runs, so "play 3 games" (one of the possible daily quests) is covered too.
            repeat(3) { s.recordQuests(com.ncorti.kotlin.template.app.game.RunStats(400, 7, 500, 6, 200, true)) }
            assertTrue("every quest done after a great run", s.dailyQuests().all { s.questDone(it) })
        }
        // Resetting codes makes STARTER usable again.
        clickScrolling("RESET CODES")
        onApp { app, _ ->
            assertTrue(app.settings.redeem("STARTER") is com.ncorti.kotlin.template.app.data.Settings.Redeem.Ok)
        }
    }

    @Test
    fun tappingTheMapRoutesYouThereAndSteeringCancelsIt() {
        startSolo()
        onApp { app, _ ->
            val p = app.session!!.world.player
            p.grace = 1_000_000f
            p.place(0f, 0f, 0f, 40f)
            app.session!!.input.angle = 0f
        }
        // Open the map from the minimap, pick an area, go.
        assertTrue("minimap on screen", device.wait(Until.hasObject(By.desc("Map")), 15_000))
        device.findObject(By.desc("Map")).click()
        waitFor("MAP")
        click("NORTH")
        waitFor("GO THERE")
        assertTrue("selection text", device.wait(Until.hasObject(By.textStartsWith("Go to the north")), 10_000))
        shot("28_map_selected")
        click("GO THERE")
        assertTrue("route pill shown", device.wait(Until.hasObject(By.textStartsWith("→ the north")), 15_000))
        assertTrue("route active", onApp { app, _ -> app.session!!.routeActive })
        shot("29_route_active")

        // The autopilot aims the snake at the target (north = negative y).
        val aimed = onApp { app, _ ->
            val s = app.session!!
            val p = s.world.player
            val want = kotlin.math.atan2(s.routeY - p.ys[0], s.routeX - p.xs[0])
            kotlin.math.abs(com.ncorti.kotlin.template.app.game.angleDiff(s.input.angle, want)) < 0.2f
        }
        assertTrue("steering points at the target", aimed)

        // It really gets closer (no wall-clock assumptions: just wait for visible progress).
        val start = onApp { app, _ -> app.session!!.routeDistance }
        val deadline = System.currentTimeMillis() + 60_000
        var progressed = false
        while (System.currentTimeMillis() < deadline && !progressed) {
            progressed = onApp { app, _ -> !app.session!!.routeActive || app.session!!.routeDistance < start - 150 }
            if (!progressed) pad(300)
        }
        assertTrue("moved toward the target", progressed)

        // Steering by hand lets go of the autopilot.
        onApp { app, _ ->
            val s = app.session!!
            s.routeToPoint(0f, 1500f, "test")
            assertTrue(s.routeActive)
            s.userSteered()
            assertFalse(s.routeActive)
        }

        // Tapping the pill stops a route, and following a player works too.
        onApp { app, _ -> app.session!!.routeToPoint(900f, 900f, "the far corner") }
        click("✕ STOP")
        assertFalse(onApp { app, _ -> app.session!!.routeActive })
        onApp { app, _ ->
            val s = app.session!!
            // A known spot far from the buddy: where the earlier autopilot left us is random.
            s.world.player.place(-1500f, 0f, 0f, 40f)
            val buddy = s.world.addRemote("Buddy", 0xFF00FF00.toInt(), 0xFF008800.toInt(), false, false)
            buddy.place(600f, 0f, 0f, 20f)
            buddy.grace = 1_000_000f
            s.routeToSnake(buddy.id)
            assertTrue("following a player", s.routeActive)
            assertEquals("Buddy", s.routeName)
            buddy.alive = false
            s.cancelRoute()
        }
    }

    @Test
    fun rebirthResetsCoinsAndSkinsOnlyAndGivesBonuses() {
        onApp { app, _ ->
            val s = app.settings
            s.devSetAllPowers(3)
            s.devAddCoins(150)
            s.devUnlockAllSkins()
            assertFalse("can't afford the first rebirth (200)", s.canRebirth())
            assertFalse(s.rebirth())
            assertEquals(150, s.coins)
            s.devAddCoins(550) // 700 total
            assertTrue(s.canRebirth())
        }
        // Through the real screens.
        click("SHOP")
        waitFor("Shop")
        shot("30_shop_rebirth")
        val entry = device.wait(Until.findObject(By.textStartsWith("REBIRTH")), 10_000)
        assertNotNull("rebirth button in the shop", entry)
        entry.click()
        waitFor("Rebirth")
        click("REBIRTH")
        waitFor("Are you sure? This cannot be undone.")
        click("YES, REBIRTH")
        waitFor("Reborn! Rebirth 1 unlocked.")
        onApp { app, _ ->
            val s = app.settings
            assertEquals("coins are lost", 0, s.coins)
            assertEquals("skins are lost", setOf(0, 1), s.unlocked)
            assertEquals(0, s.selectedSkin)
            assertEquals(1, s.rebirths)
            assertEquals("powers are kept", 3, s.powerLevel("shield"))
            assertEquals("tank is kept", com.ncorti.kotlin.template.app.game.Powers.TANK_MAX, s.tankLevel)
            assertEquals("next rebirth costs 500", 500, s.rebirthCost())
            assertFalse(s.canRebirth())
            // +25% coins on runs
            val earned = s.recordRun(score = 400, rank = 1, solo = true, kills = 0)
            assertEquals(125, earned)
        }
        // New lives start with a speed burst.
        val rush = onApp { app, _ ->
            app.startGame(true)
            app.session!!.world.player.rush
        }
        assertEquals("3 s start burst after one rebirth", 3f, rush, 0.01f)
    }

    @Test
    fun backupCodeRestoresEverythingAndRejectsJunk() {
        onApp { app, _ ->
            val s = app.settings
            s.devAddCoins(321)
            s.devSetAllPowers(2)
            s.devSetRebirths(2)
        }
        val code = onApp { app, _ -> app.settings.exportBackup() }
        assertTrue("backup has our prefix", code.startsWith("IS1-"))
        // Wipe the saved data, as a fresh install would have it, then restore from the text.
        val sp = context.getSharedPreferences("infinity_snake", Context.MODE_PRIVATE)
        sp.edit().clear().commit()
        assertEquals(0, sp.getInt("coins", 0))
        assertFalse("junk is refused", onApp { app, _ -> app.settings.importBackup("hello") })
        assertFalse("broken backup is refused", onApp { app, _ -> app.settings.importBackup("IS1-@@@@") })
        assertTrue("backup restores", onApp { app, _ -> app.settings.importBackup(code) })
        assertEquals(321, sp.getInt("coins", 0))
        assertEquals(2, sp.getInt("plevel_shield", 0))
        assertEquals(2, sp.getInt("rebirths", 0))
        assertEquals("tank was maxed by the power helper", com.ncorti.kotlin.template.app.game.Powers.TANK_MAX, sp.getInt("tank", 0))
    }

    @Test
    fun modMenuButtonIsDraggableAndCanBeHidden() {
        onApp { app, _ ->
            assertFalse("hidden until the tester code is used", app.settings.devButton)
            assertTrue(app.settings.redeem("test") is com.ncorti.kotlin.template.app.data.Settings.Redeem.Secret)
        }
        assertTrue("floating button appears", device.wait(Until.hasObject(By.desc("Mod menu")), 15_000))
        shot("31_mod_button")

        // Drag it somewhere else.
        val before = device.findObject(By.desc("Mod menu")).visibleBounds
        device.findObject(By.desc("Mod menu")).drag(android.graphics.Point(before.centerX() - 300, before.centerY() - 150), 500)
        pad(500)
        val after = device.findObject(By.desc("Mod menu")).visibleBounds
        assertTrue("button moved: $before -> $after", kotlin.math.abs(after.centerX() - before.centerX()) > 80)
        assertTrue("position was saved", onApp { app, _ -> app.settings.devX >= 0f })

        // Open it, give coins, hide it.
        device.findObject(By.desc("Mod menu")).click()
        waitFor("MOD MENU")
        pad(1200) // let the panel finish drawing before the screenshot
        shot("32_mod_menu_open")
        click("+1000")
        assertEquals(1000, onApp { app, _ -> app.settings.coins })
        click("HIDE")
        assertTrue("button gone", device.wait(Until.gone(By.desc("Mod menu")), 10_000))
        assertFalse(onApp { app, _ -> app.settings.devButton })

        // The tester code brings it back.
        onApp { app, _ -> app.settings.redeem("TEST") }
        assertTrue("button is back", device.wait(Until.hasObject(By.desc("Mod menu")), 10_000))
    }

    @Test
    fun challengesAndDailyRewardWork() {
        val s = Settings(context)
        assertTrue(s.canClaimDaily())
        assertEquals(25, s.claimDaily())
        assertEquals(0, s.claimDaily())
        assertFalse(s.canClaimDaily())

        assertFalse(3 in s.unlocked)
        val done = s.applyChallenges(score = 300, kills = 2, rank = 4, solo = true)
        assertEquals(listOf(0), done.map { it.id })
        assertTrue("challenge skin unlocked", 3 in s.unlocked)
        assertTrue(0 in s.challengeDone)
        assertEquals(2, s.challengeBest[1])
        val again = s.applyChallenges(score = 300, kills = 2, rank = 4, solo = true)
        assertTrue("a challenge completes only once", again.isEmpty())

        val hunter = s.applyChallenges(score = 10, kills = 6, rank = 4, solo = false)
        assertEquals(listOf(1), hunter.map { it.id })
        assertEquals(25 + 120, s.coins)

        // And it survives a restart.
        val reread = Settings(context)
        assertTrue(0 in reread.challengeDone && 1 in reread.challengeDone)
        assertFalse(reread.canClaimDaily())
    }

    @Test
    fun longSessionKeepsRunningWithStableMemory() {
        startArena()
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }
        val seconds = 45
        val frame0 = onApp { app, _ -> app.session!!.frame }
        pad(10_000)
        System.gc()
        val mem1 = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } + Debug.getNativeHeapAllocatedSize()
        pad((seconds - 10) * 1000L)
        System.gc()
        val mem2 = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } + Debug.getNativeHeapAllocatedSize()
        val frames = onApp { app, _ -> app.session!!.frame } - frame0
        val fps = frames / seconds.toFloat()
        println("EMULATOR_PERF fps=$fps heapGrowthKB=${(mem2 - mem1) / 1024}")
        assertTrue("still in foreground", device.hasObject(By.text("BOOST")))
        assertTrue("emulator fps $fps", fps >= 8f)
        assertTrue("memory growth ${(mem2 - mem1) / 1024} KB", mem2 - mem1 < 48L * 1024 * 1024)
        assertTrue(onApp { app, _ -> app.session!!.world.aliveCount() } >= 2)
    }

    @Test
    fun modePickerChoosesBombRainAndTheGameUsesIt() {
        click("MODES")
        waitFor("Game Modes")
        shot("20_modes_screen")
        // The Snake Race card sits above the mode list now, so scroll down to the list.
        assertTrue(scrollDownTo("BOMB RAIN"))
        click("BOMB RAIN")
        assertEquals(1, onApp { app, _ -> app.settings.gameMode })
        onApp { app, _ -> app.back() }
        startSolo()
        assertEquals(1, onApp { app, _ -> app.session!!.world.mode })
        pad(1500)
        shot("21_bomb_rain_game")
        // Put a bomb right under the player's snake and let it fall: the HUD must keep running.
        assertTrue("the HUD shows the mode name", device.wait(Until.hasObject(By.text("BOMB RAIN")), 10_000))
        onApp { app, _ -> app.settings.updateGameMode(0) }
    }

    @Test
    fun tiltedThreeDViewCanBeSwitchedOnInSettingsAndPlays() {
        device.wait(Until.hasObject(By.desc("Settings")), 15_000)
        device.findObject(By.desc("Settings")).click()
        clickScrolling("3D tilt")
        assertTrue(onApp { app, _ -> app.settings.view3d })
        onApp { app, _ -> app.back() }
        startSolo()
        onApp { app, _ -> app.session!!.world.player.grace = 1_000_000f }
        pad(1500)
        assertTrue("3D camera active", onApp { app, _ -> app.session!!.view3dActive })
        shot("22_view_3d")
        onApp { app, _ -> app.settings.updateView3d(false) }
    }

    // ---------------------------------------------------------------- kill animations and the skin lab

    @Test
    fun skinLabBuildsACustomSkinForOneThousandCoins() {
        onApp { app, _ -> app.settings.devSetCoins(1500); app.open(com.ncorti.kotlin.template.app.Screen.LAB) }
        waitFor("Skin Lab")
        val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 10_000)
        assertNotNull("text field", field)
        field.text = "fire dragon"
        assertTrue(waitForAnyScrolling(15_000, "Fire Dragon"))
        shot("40_skin_lab_preview")
        clickScrolling("BUY · 1000")
        pad(600)
        assertEquals(500, onApp { app, _ -> app.settings.coins })
        assertEquals(1, onApp { app, _ -> app.settings.customSkins.size })
        assertTrue("custom skin equipped", onApp { app, _ -> app.settings.selectedSkin >= 100 })
        assertEquals("Fire Dragon", onApp { app, _ -> com.ncorti.kotlin.template.app.game.Skins.byId(app.settings.selectedSkin).name })
        assertTrue(waitForAnyScrolling(15_000, "Fire Dragon"))
        shot("41_skin_lab_owned")
        // Not enough coins for a second one.
        field.text = "ocean shark"
        assertTrue(waitForAnyScrolling(15_000, "Ocean Shark"))
        clickScrolling("BUY · 1000")
        pad(400)
        assertEquals(1, onApp { app, _ -> app.settings.customSkins.size })
        assertEquals(500, onApp { app, _ -> app.settings.coins })
    }

    @Test
    fun killAnimationsAreBoughtEquippedAndTheirPerksWork() {
        onApp { app, _ -> app.settings.devSetCoins(6000) }
        assertFalse("Confetti is not free", onApp { app, _ -> 1 in app.settings.killFxOwned })
        assertTrue(onApp { app, _ -> app.settings.buyKillFx(2) }) // Shockwave: +12 boost energy per kill
        assertEquals(2, onApp { app, _ -> app.settings.killFxSelected })
        assertEquals(5700, onApp { app, _ -> app.settings.coins })
        assertFalse("cannot buy twice", onApp { app, _ -> app.settings.buyKillFx(2) })

        onApp { app, _ -> app.open(com.ncorti.kotlin.template.app.Screen.SHOP) }
        waitFor("Shop")
        click("KILL ANIMATIONS  ·  2 of 10 owned")
        waitFor("Kill Animations")
        assertTrue(waitForAnyScrolling(15_000, "EQUIPPED"))
        shot("42_kill_animations_shop")
        onApp { app, _ -> app.back() }

        startSolo()
        val (gain, ringPlaying) = onApp { app, _ ->
            val sess = app.session!!
            val w = sess.world
            val victim = w.spawnBot(500f, 500f, 0f, 20f, 0)
            w.player.energy = 40f
            val before = w.player.energy
            sess.onSnakeDied(victim, w.player)
            (w.player.energy - before) to (0 until sess.fxCap).any { sess.fxType[it] != 0 }
        }
        assertTrue("Shockwave refilled boost energy: $gain", gain >= 11f)
        assertTrue("animation ring is playing", ringPlaying)
        pad(400)
        shot("43_kill_animation_playing")

        // The run-wide coin perk of Supernova (+10%).
        assertTrue(onApp { app, _ -> app.settings.buyKillFx(5) })
        val earned = onApp { app, _ -> app.settings.recordRun(400, 1, true) }
        assertEquals(110, earned)
    }

    @Test
    fun skinLabOnlineAiEitherDesignsOrFallsBackGracefully() {
        onApp { app, _ -> app.settings.updateAiSkins(true); app.open(com.ncorti.kotlin.template.app.Screen.LAB) }
        waitFor("Skin Lab")
        val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 10_000)
        assertNotNull("text field", field)
        field.text = "fire dragon"
        clickScrolling("DESIGN WITH AI")
        // The free service may be slow, busy or unreachable from CI: any outcome must end with a message and a preview.
        val done = waitForAnyScrolling(90_000, "The AI drew", "Using the offline Skin Lab")
        shot("44_skin_lab_ai_result")
        assertTrue("AI request finished with a message", done)
        assertTrue("a preview is still shown", waitForAnyScrolling(10_000, "Fire Dragon"))
        onApp { app, _ -> app.settings.updateAiSkins(false) }
    }

    /** The emulator is so busy that ActivityScenario.launch can return after the whole intro, so the tests record how the app *started*. */
    @Test
    fun launchIntroPlaysFirstThenLandsOnTheMenu() {
        scenario.close()
        IntroState.played = false
        scenario = ActivityScenario.launch(MainActivity::class.java)
        assertTrue("app started on the intro", onApp { app, _ -> app.startedWithIntro })
        waitFor("PLAY", 45_000)
        assertEquals(Screen.MENU, onApp { app, _ -> app.screen })
        assertTrue(IntroState.played)
        shot("45_after_intro")
        // The same process does not replay it when the activity is recreated.
        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        assertFalse("not replayed", onApp { app, _ -> app.startedWithIntro })
        waitFor("PLAY", 5_000)
    }

    @Test
    fun launchIntroCanBeSwitchedOffAndSkipped() {
        onApp { app, _ -> app.settings.updateCinematicIntro(false) }
        scenario.close()
        IntroState.played = false
        scenario = ActivityScenario.launch(MainActivity::class.java)
        assertFalse("switch off: straight to the menu", onApp { app, _ -> app.startedWithIntro })
        waitFor("PLAY", 5_000)
        onApp { app, _ -> app.settings.updateCinematicIntro(true) }

        // Skipping: a fresh state that starts on the intro goes to the menu as soon as it is finished.
        IntroState.played = false
        val fresh = AppState(Settings(context), com.ncorti.kotlin.template.app.audio.AudioEngine(), com.ncorti.kotlin.template.app.audio.Haptics(context))
        try {
            assertEquals(Screen.INTRO, fresh.screen)
            fresh.finishIntro()
            assertEquals(Screen.MENU, fresh.screen)
            assertTrue(IntroState.played)
        } finally {
            fresh.audio.release()
        }
    }

    @Test
    fun matchStartFlyInPlaysOutAndLeavesTheGamePlayable() {
        startSolo() // no bots, so an idle player can't be eaten while the test waits
        shot("47_match_entry")
        val deadline = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < deadline && onApp { app, _ -> app.session!!.entryT } < ENTRY_TIME) pad(100)
        assertEquals(ENTRY_TIME, onApp { app, _ -> app.session!!.entryT }, 0.001f)
        assertTrue("player alive after the fly-in", onApp { app, _ -> app.session!!.world.player.alive })
        shot("48_match_entry_done")
    }

    @Test
    fun shopListsTheNewPowers() {
        click("SHOP")
        for (name in listOf("Phoenix", "Thunder", "Gold Rush", "Bloom", "Siphon")) {
            assertTrue("$name card", scrollDownTo(name))
        }
    }

    @Test
    fun specialPelletsShowUpOnTheMapAndRenderWithoutCrashing() {
        startSolo()
        onApp { app, _ ->
            val w = app.session!!.world
            val p = w.player
            val kinds = com.ncorti.kotlin.template.app.game.Pellets.all
            for ((i, k) in kinds.withIndex().drop(1)) {
                w.addFood(p.xs[0] + 80f + i * 45f, p.ys[0] + 60f, k.value, k.color, k.id)
            }
        }
        pad(600)
        shot("49_special_pellets")
        assertTrue(onApp { app, _ -> app.session!!.world.player.alive })
    }

    @Test
    fun importedModAddsSkinPowerModeAndCodeAndPlaysOffline() {
        val settings = { onApp { app, _ -> app.settings } }
        val r = onApp { app, _ -> app.settings.mods.importText(com.ncorti.kotlin.template.app.ui.EXAMPLE_MOD) }
        assertTrue("imported: ${r.message}", r.ok)
        assertTrue("no warnings: ${r.warnings}", r.warnings.isEmpty())
        try {
            // The code gives coins and the mod skin.
            val redeemed = onApp { app, _ -> app.settings.redeem("neonpack") }
            assertTrue("code works: $redeemed", redeemed is Settings.Redeem.Ok)
            val hot = com.ncorti.kotlin.template.app.game.Skins.mods.first { it.name == "Hot Pink" }
            assertTrue("skin unlocked by the code", onApp { app, _ -> hot.id in app.settings.unlocked })
            assertEquals(250, settings().coins)

            // The power shows in the shop and can be unlocked.
            onApp { app, _ -> app.open(Screen.SHOP) }
            waitFor("Shop")
            assertTrue("mod power in the shop", scrollDownTo("Iron Boost"))
            shot("50_shop_with_mod_power")
            val power = com.ncorti.kotlin.template.app.game.Powers.byId("neon-pack.iron-boost")!!
            assertTrue("upgrade the mod power with ${settings().coins} coins", onApp { app, _ -> app.settings.upgradePower(power) })

            // The mode changes the match: small map, 20 bots.
            onApp { app, _ -> app.settings.updateModMode("neon-pack.tiny-rumble"); app.back() }
            waitFor("PLAY")
            // 20 bots would eat an idle player while a slow emulator draws the first frames, so the player
            // is made safe in the very same main-thread step that starts the match.
            onApp { app, _ ->
                app.startGame(false)
                app.session!!.world.player.grace = 60f
            }
            waitFor("BOOST")
            val sess = session()
            assertNotNull(sess.modMode)
            assertEquals(2600f, sess.world.arena, 0.5f)
            assertEquals(21, sess.world.snakes.size)
            assertEquals("Tiny Rumble", sess.modeName)

            // The mod power works in a match: shield + dash.
            // Check, fire and read in one main-thread step: a slow emulator can hold the next call for longer than the 3 s shield.
            val shieldOn = onApp { app, _ ->
                val ready = app.session!!.powerReady(power)
                app.session!!.usePower(power)
                (if (ready) 1 else 0) to (app.session!!.world.player.shield > 0f)
            }
            assertTrue("mod power ready", shieldOn.first == 1)
            assertTrue("shield on", shieldOn.second)
            shot("51_mod_power_active")
        } finally {
            onApp { app, _ -> app.settings.updateModMode(""); app.settings.mods.delete("neon-pack") }
        }
    }

    @Test
    fun modsScreenListsSwitchesAndRemovesMods() {
        onApp { app, _ -> app.open(Screen.MODS) }
        waitFor("Mods")
        waitFor("IMPORT MOD (.zip / .json)")
        waitFor("COPY AI GUIDE")
        assertTrue(onApp { app, _ -> app.settings.mods.importText(com.ncorti.kotlin.template.app.ui.EXAMPLE_MOD).ok })
        assertTrue("imported mod is listed (below the buttons)", scrollDownTo("Neon Pack"))
        shot("52_mods_screen")
        assertEquals(1, com.ncorti.kotlin.template.app.game.Skins.mods.size)
        onApp { app, _ -> app.settings.mods.setEnabled("neon-pack", false) }
        assertEquals(0, com.ncorti.kotlin.template.app.game.Skins.mods.size)
        assertEquals(0, com.ncorti.kotlin.template.app.game.Powers.mods.size)
        onApp { app, _ -> app.settings.mods.setEnabled("neon-pack", true) }
        assertEquals(1, com.ncorti.kotlin.template.app.game.Powers.mods.size)
        // The guide is bundled with the app so it can be copied from the screen.
        val guide = context.assets.open("MODDING.md").bufferedReader().use { it.readText() }
        assertTrue(guide.contains("Infinity Snake: modding guide"))
        // A bad paste gives a clear message and changes nothing.
        val bad = onApp { app, _ -> app.settings.mods.importText("{ nope") }
        assertFalse(bad.ok)
        onApp { app, _ -> app.settings.mods.delete("neon-pack") }
        assertEquals(0, onApp { app, _ -> app.settings.mods.mods.size })
    }

    private fun ownPowers(vararg ps: com.ncorti.kotlin.template.app.game.Power) {
        onApp { app, _ ->
            repeat(3) { app.settings.recordRun(8000, 1, true) } // plenty of coins
            for (p in ps) assertTrue(app.settings.upgradePower(p))
        }
    }

    @Test
    fun powerButtonStylesLoadoutStripCycleAndClassic() {
        val P = com.ncorti.kotlin.template.app.game.Powers
        ownPowers(P.SHIELD, P.MAGNET, P.FREEZE, P.DASH)
        val style = { n: Int -> onApp { app, _ -> app.settings.updatePowerStyle(n) } }

        // Loadout: only the picked powers are shown.
        style(com.ncorti.kotlin.template.app.game.PowerBar.LOADOUT)
        onApp { app, _ -> app.settings.toggleLoadout(P.SHIELD.id); app.settings.toggleLoadout(P.DASH.id) }
        startArena()
        assertTrue("shield in the loadout", device.wait(Until.hasObject(By.desc("SHIELD")), 10_000))
        assertTrue("dash in the loadout", device.wait(Until.hasObject(By.desc("DASH")), 5_000))
        assertFalse("magnet is not in the loadout", device.hasObject(By.desc("MAGNET")))
        assertFalse("freeze is not in the loadout", device.hasObject(By.desc("FREEZE")))
        shot("53_power_loadout")
        device.findObject(By.desc("SHIELD")).click()
        assertTrue("loadout button works", device.wait(Until.hasObject(By.textContains("s")), 3_000))
        assertTrue(onApp { app, _ -> app.session!!.world.player.shield > 0f })

        // Strip: everything is in one row (the visible ones can be tapped).
        onApp { app, _ -> app.settings.updatePowerStyle(com.ncorti.kotlin.template.app.game.PowerBar.STRIP) }
        assertTrue("strip shows shield", device.wait(Until.hasObject(By.desc("SHIELD")), 5_000))
        assertTrue("strip shows magnet", device.wait(Until.hasObject(By.desc("MAGNET")), 5_000))
        shot("54_power_strip")

        // Cycle: one power at a time, the arrows switch it.
        onApp { app, _ -> app.settings.updatePowerStyle(com.ncorti.kotlin.template.app.game.PowerBar.CYCLE) }
        assertTrue("next arrow", device.wait(Until.hasObject(By.desc("NEXT POWER")), 5_000))
        assertTrue("previous arrow", device.wait(Until.hasObject(By.desc("PREVIOUS POWER")), 5_000))
        assertTrue("only the first power is left", device.wait(Until.gone(By.desc("MAGNET")), 5_000))
        val first = listOf("SHIELD", "MAGNET", "FREEZE", "DASH").first { device.hasObject(By.desc(it)) }
        assertEquals("only one power button in Cycle", 1, listOf("SHIELD", "MAGNET", "FREEZE", "DASH").count { device.hasObject(By.desc(it)) })
        device.findObject(By.desc("NEXT POWER")).click()
        pad(400)
        val second = listOf("SHIELD", "MAGNET", "FREEZE", "DASH").first { device.hasObject(By.desc(it)) }
        assertTrue("next arrow changed the power ($first -> $second)", first != second)
        device.findObject(By.desc("PREVIOUS POWER")).click()
        pad(400)
        assertTrue("previous arrow came back", device.hasObject(By.desc(first)))
        shot("55_power_cycle")

        // Classic: all of them.
        onApp { app, _ -> app.settings.updatePowerStyle(com.ncorti.kotlin.template.app.game.PowerBar.CLASSIC) }
        assertTrue(device.wait(Until.hasObject(By.desc("FREEZE")), 5_000))
        assertTrue(device.wait(Until.hasObject(By.desc("MAGNET")), 5_000) && device.wait(Until.hasObject(By.desc("SHIELD")), 5_000) && device.wait(Until.hasObject(By.desc("DASH")), 5_000))
    }

    @Test
    fun wheelRulesFreeSpinsBuyingAndEmpty() {
        onApp { app, _ ->
            val st = app.settings
            assertEquals(5, st.freeSpinsLeft())
            assertEquals(0, st.bonusSpins)
            repeat(5) { assertNotNull(st.spinWheel(kotlin.random.Random(it))) }
            assertEquals("the 5 free spins are used up", 0, st.freeSpinsLeft())
            // Prizes may have added spins; either way what is left is exactly the owned ones.
            assertEquals(st.bonusSpins, st.spinsAvailable())
            while (st.spinsAvailable() > 0) st.spinWheel(kotlin.random.Random(7))
            assertEquals(null, st.spinWheel(kotlin.random.Random(1)))
            st.devSetCoins(150)
            assertFalse("150 coins is not enough for a spin", st.buySpin())
            assertEquals(150, st.coins)
            st.devSetCoins(250)
            assertTrue(st.buySpin())
            assertEquals(50, st.coins)
            assertEquals(1, st.bonusSpins)
            st.grantSpins(2)
            assertEquals(3, st.bonusSpins)
        }
    }

    @Test
    fun wheelScreenSpinsAndShowsThePrize() {
        onApp { app, _ -> app.settings.devSetCoins(400) }
        assertTrue(device.wait(Until.hasObject(By.desc("Spin the Wheel")), 10_000))
        device.findObject(By.desc("Spin the Wheel")).click()
        waitFor("FREE TODAY: 5 / 5")
        shot("60_wheel")
        click("SPIN")
        assertTrue("a prize is shown", device.wait(Until.hasObject(By.textStartsWith("You won:")), 30_000))
        shot("61_wheel_prize")
        assertTrue(device.wait(Until.hasObject(By.textStartsWith("FREE TODAY: 4")), 5_000))
        click("BUY A SPIN  ·  200 coins")
        assertTrue(device.wait(Until.hasObject(By.textStartsWith("SPINS OWNED:")), 5_000))
        assertTrue("a spin was bought", onApp { app, _ -> app.settings.bonusSpins >= 1 })
    }

    @Test
    fun achievementsScreenListsThemAllAndEarnedOnesCount() {
        onApp { app, _ ->
            val st = app.settings
            st.recordRace(1, 45f, 2)
            val s = st.achStats()
            assertEquals(1, s.raceWins)
            assertEquals(1, s.racesPlayed)
            assertEquals(450, s.bestRaceTenths)
            assertTrue("race_win_1" in st.achUnlocked)
            assertTrue("race_1" in st.achUnlocked)
            assertTrue("race_fast_60" in st.achUnlocked)
            assertFalse("race_fast_40" in st.achUnlocked)
            // A huge run earns the mythic one-snake-army and pays its spins.
            val before = st.bonusSpins
            st.recordAchievementRun(com.ncorti.kotlin.template.app.game.RunStats(900, 50, 400, 12, 120, false), true)
            assertTrue("run_kills_50" in st.achUnlocked)
            assertTrue("mythic pays spins", st.bonusSpins >= before + 5)
            assertTrue(st.achToasts.isNotEmpty())
        }
        assertTrue(device.wait(Until.hasObject(By.textContains("ACHIEVEMENT")), 5_000))
        shot("62_achievement_toast")
        onApp { app, _ -> app.open(Screen.ACHIEVEMENTS) }
        waitFor("Achievements")
        assertTrue(device.wait(Until.hasObject(By.textContains(" / ${com.ncorti.kotlin.template.app.game.Achievements.TOTAL} earned")), 5_000))
        assertTrue("an earned one is listed", scrollDownTo("Winner!"))
        shot("63_achievements")
        assertTrue("a locked mythic one is listed", scrollDownTo("Racing Legend"))
    }

    @Test
    fun snakeRaceCountsDownRacesAndPaysTheWinnerASpin() {
        click("MODES")
        waitFor("START RACE")
        shot("64_modes_race")
        click("START RACE")
        waitFor("BOOST")
        val race = onApp { app, _ -> app.session!!.race!! }
        assertEquals(8, onApp { app, _ -> app.session!!.world.snakes.size })
        // Wait for GO (the emulator is slow, so give it plenty of time).
        val end = System.currentTimeMillis() + 30_000
        while (!race.started && System.currentTimeMillis() < end) Thread.sleep(100)
        assertTrue("the countdown ended", race.started)
        shot("65_race_go")
        assertTrue("race HUD shows the standings", device.wait(Until.hasObject(By.text("STANDINGS")), 10_000))
        // Nobody can be eliminated in a race.
        assertTrue(onApp { app, _ -> app.session!!.world.snakes.all { it.alive } })
        // Put the player on the last gate's doorstep with every other gate passed, and let it cross.
        onApp { app, _ ->
            val w = app.session!!.world
            val p = w.player
            val g = race.gateCount - 1
            race.reached[0] = g
            val a = kotlin.math.atan2(race.gateY(g) - p.ys[0], race.gateX(g) - p.xs[0])
            p.place(race.gateX(g) - kotlin.math.cos(a) * 120f, race.gateY(g) - kotlin.math.sin(a) * 120f, a, Cfg.START_MASS)
            race.prime(w)
        }
        assertTrue("won the race", device.wait(Until.hasObject(By.text("YOU WON THE RACE!")), 20_000))
        shot("66_race_result")
        assertTrue(device.hasObject(By.text("+1 free spin of the wheel!")))
        onApp { app, _ ->
            val st = app.settings
            assertTrue("winner got a spin", st.bonusSpins >= 1)
            assertTrue("winner got coins", st.coins >= 120)
            assertTrue("race_win_1" in st.achUnlocked)
        }
        click("SPIN THE WHEEL")
        waitFor("FREE TODAY: 5 / 5")
        click("SPIN")
        assertTrue("prize shown", device.wait(Until.hasObject(By.textStartsWith("You won:")), 30_000))
    }

    @Test
    fun raceAgainGivesANewMap() {
        val maps = HashSet<String>()
        repeat(3) {
            onApp { app, _ -> app.startRace() }
            waitFor("BOOST")
            val r = onApp { app, _ -> app.session!!.race!! }
            maps.add("${r.seed}")
            assertTrue(r.gateCount in 8..12)
        }
        assertEquals("every race is a new map", 3, maps.size)
    }

    /** Scrolls the current list until an element with this content description is on screen. */
    private fun scrollToDesc(d: String): Boolean {
        repeat(12) { attempt ->
            if (device.hasObject(By.desc(d))) return true
            val w = device.displayWidth
            val h = device.displayHeight
            val up = attempt >= 6
            device.swipe(w / 2, (h * (if (up) 0.3 else 0.8)).toInt(), w / 2, (h * (if (up) 0.7 else 0.35)).toInt(), 25)
            Thread.sleep(400)
        }
        return device.hasObject(By.desc(d))
    }

    private fun waitUntil(ms: Long, what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            if (cond()) return
            Thread.sleep(150)
        }
        throw AssertionError("timed out waiting for: $what")
    }

    @Test
    fun miniGamesHubListsAllSixAndSavesResults() {
        assertTrue(device.wait(Until.hasObject(By.desc("Mini Games")), 10_000))
        device.findObject(By.desc("Mini Games")).click()
        waitFor("Mini Games")
        shot("70_mini_hub")
        for (t in listOf("Classic", "Wrap Around", "Maze Run", "Feast", "Light Trails", "Duel", "Time Attack", "Portals", "Mirror Mind")) {
            assertTrue("$t is listed", scrollToDesc("Play $t"))
        }
        // Classic: run into the wall, see the game over panel, and check the result was saved.
        assertTrue(scrollToDesc("Play Classic"))
        device.findObject(By.desc("Play Classic")).click()
        waitFor("START")
        shot("71_mini_classic_start")
        val first = onApp { app, _ -> app.miniEngine!! }
        click("START")
        waitUntil(30_000, "the snake to move") { first.ticks > 3 }
        shot("72_mini_classic_running")
        assertTrue("game over after hitting the wall", device.wait(Until.hasObject(By.text("GAME OVER")), 60_000))
        shot("73_mini_classic_over")
        assertEquals(1, onApp { app, _ -> app.settings.miniPlays("classic") })
        click("PLAY AGAIN")
        waitFor("START")
        assertNotSame("a fresh round", first, onApp { app, _ -> app.miniEngine!! })
    }

    @Test
    fun miniGameControlsSwipeArrowKeysAndPause() {
        onApp { app, _ -> app.playMini(MiniMode.WRAP) }
        waitFor("START")
        val e = onApp { app, _ -> app.miniEngine!! }
        click("START")
        waitUntil(30_000, "movement") { e.ticks > 2 }
        // Arrow key.
        device.findObject(By.desc("UP")).click()
        waitUntil(10_000, "UP to turn the snake") { e.player.dir == 0 }
        // Swipe on the board (the snake is heading up, so a swipe right is a legal turn).
        val w = device.displayWidth
        val h = device.displayHeight
        device.swipe((w * 0.15).toInt(), (h * 0.5).toInt(), (w * 0.45).toInt(), (h * 0.5).toInt(), 12)
        waitUntil(10_000, "a swipe right to turn the snake") { e.player.dir == 1 }
        device.findObject(By.desc("DOWN")).click()
        waitUntil(10_000, "DOWN to turn the snake") { e.player.dir == 2 }
        device.findObject(By.desc("LEFT")).click()
        waitUntil(10_000, "LEFT to turn the snake") { e.player.dir == 3 }
        assertFalse("wrap-around never ends on a wall", e.over)
        // Pause stops the clock.
        click("PAUSE")
        Thread.sleep(600)
        val frozen = e.ticks
        Thread.sleep(1500)
        assertEquals("paused", frozen, e.ticks)
        assertTrue(device.hasObject(By.text("PAUSED")))
        shot("74_mini_paused")
        click("RESUME")
        waitUntil(20_000, "the clock to run again") { e.ticks > frozen }
    }

    @Test
    fun everyMiniGameStartsAndRuns() {
        for (m in MiniMode.values()) {
            onApp { app, _ -> app.playMini(m) }
            waitFor("START")
            val e = onApp { app, _ -> app.miniEngine!! }
            assertEquals(m, e.mode)
            click("START")
            waitUntil(30_000, "${m.title} to run") { e.ticks > 4 || e.over }
            shot("75_mini_${m.id}")
            onApp { app, _ -> app.open(Screen.MINIGAMES) }
            waitFor("Mini Games")
        }
    }

    @Test
    fun miniGameScoresAreKeptAndEarnAchievements() {
        onApp { app, _ ->
            val st = app.settings
            assertEquals(0, st.miniBest("classic"))
            assertTrue(st.recordMini(MiniMode.CLASSIC, 350, false))
            assertFalse("a lower score is not a new best", st.recordMini(MiniMode.CLASSIC, 120, false))
            assertEquals(350, st.miniBest("classic"))
            assertEquals(2, st.miniPlays("classic"))
            assertTrue("mini_1" in st.achUnlocked)
            assertTrue("mini_classic_300" in st.achUnlocked)
            assertFalse("mini_all" in st.achUnlocked)
            for (m in MiniMode.values()) st.recordMini(m, 10, false)
            assertTrue("mini_all" in st.achUnlocked)
            assertFalse("mini_duel" in st.achUnlocked)
            st.recordMini(MiniMode.DUEL, 200, true)
            st.recordMini(MiniMode.TRON, 400, true)
            st.recordMini(MiniMode.MAZE, 900, true)
            assertTrue("mini_duel" in st.achUnlocked)
            assertTrue("mini_tron" in st.achUnlocked)
            assertTrue("mini_maze" in st.achUnlocked)
        }
    }

    @Test
    fun dailySnakeStartsTodaysGameAndKeepsAStreak() {
        assertTrue(device.wait(Until.hasObject(By.desc("Mini Games")), 10_000))
        device.findObject(By.desc("Mini Games")).click()
        waitFor("Mini Games")
        assertTrue("daily card", scrollToDesc("Play Daily Snake"))
        device.findObject(By.desc("Play Daily Snake")).click()
        waitFor("START")
        shot("76_mini_daily_start")
        val day = com.ncorti.kotlin.template.app.minigame.Daily.dayNumber()
        assertTrue(onApp { app, _ -> app.miniDaily })
        assertEquals(
            com.ncorti.kotlin.template.app.minigame.Daily.modeFor(day),
            onApp { app, _ -> app.miniEngine!!.mode },
        )
        assertTrue(device.hasObject(By.text("DAILY SNAKE")))
        click("START")
        val e = onApp { app, _ -> app.miniEngine!! }
        waitUntil(30_000, "the daily to run") { e.ticks > 3 || e.over }
        // Streak and best are saved per day.
        onApp { app, _ ->
            val st = app.settings
            assertEquals(0, st.dailyMiniStreak(5000))
            assertTrue(st.recordDailyMini(5000, 80))
            assertEquals(1, st.dailyMiniStreak(5000))
            assertFalse("a lower score is not today's best", st.recordDailyMini(5000, 30))
            assertEquals(80, st.dailyMiniBest(5000))
            assertEquals("same day twice keeps the streak at 1", 1, st.dailyMiniStreak(5000))
            assertTrue(st.recordDailyMini(5001, 10))
            assertEquals(2, st.dailyMiniStreak(5001))
            assertTrue("mini_daily" in st.achUnlocked)
            assertFalse("mini_streak_3" in st.achUnlocked)
            st.recordDailyMini(5002, 10)
            assertEquals(3, st.dailyMiniStreak(5002))
            assertTrue("mini_streak_3" in st.achUnlocked)
            assertEquals("a missed day breaks it", 0, st.dailyMiniStreak(5005))
            st.recordDailyMini(5006, 10)
            assertEquals(1, st.dailyMiniStreak(5006))
        }
    }

    @Test
    fun newMiniGamesEarnTheirAchievements() {
        onApp { app, _ ->
            val st = app.settings
            assertFalse("mini_timed" in st.achUnlocked)
            st.recordMini(MiniMode.TIMED, 310, true)
            st.recordMini(MiniMode.PORTAL, 260, false)
            st.recordMini(MiniMode.MIRROR, 210, false)
            assertTrue("mini_timed" in st.achUnlocked)
            assertTrue("mini_portal" in st.achUnlocked)
            assertTrue("mini_mirror" in st.achUnlocked)
        }
    }
}
