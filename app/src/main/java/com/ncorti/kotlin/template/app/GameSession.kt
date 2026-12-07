package com.ncorti.kotlin.template.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.ncorti.kotlin.template.app.audio.Sfx
import com.ncorti.kotlin.template.app.game.Cfg
import com.ncorti.kotlin.template.app.game.GameMode
import com.ncorti.kotlin.template.app.game.PI_F
import com.ncorti.kotlin.template.app.game.Particles
import com.ncorti.kotlin.template.app.game.Pellets
import com.ncorti.kotlin.template.app.game.Race
import com.ncorti.kotlin.template.app.game.Power
import com.ncorti.kotlin.template.app.game.PowerState
import com.ncorti.kotlin.template.app.game.Powers
import com.ncorti.kotlin.template.app.game.Rebirth
import com.ncorti.kotlin.template.app.game.RunStats
import com.ncorti.kotlin.template.app.game.Skins
import com.ncorti.kotlin.template.app.game.Snake
import com.ncorti.kotlin.template.app.game.KillFx
import com.ncorti.kotlin.template.app.game.TWO_PI
import com.ncorti.kotlin.template.app.game.World
import com.ncorti.kotlin.template.app.mod.ModMode
import com.ncorti.kotlin.template.app.mod.ModModes
import com.ncorti.kotlin.template.app.net.GuestLogic
import com.ncorti.kotlin.template.app.net.HostLogic
import com.ncorti.kotlin.template.app.net.RelayClient
import org.json.JSONObject
import com.ncorti.kotlin.template.app.game.WorldListener
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** The online room a session belongs to. */
class OnlineRoom(
    val client: RelayClient,
    val code: String,
    val isHost: Boolean,
    val bots: Int = 0,
    /** Hosting on Wi-Fi: the address friends type to join (shown in the room label). */
    val address: String? = null,
    /** Guests only: the introduction sent to the host (skin, upgrade levels). */
    val hello: JSONObject? = null,
)

class BoardEntry(val name: String, val score: Int, val isYou: Boolean)

/** One line of the final standings in a Snake Race. [seconds] is null for someone who didn't finish. */
class RaceRow(val name: String, val place: Int, val seconds: Float?, val isYou: Boolean)

/** How a Snake Race ended for you. */
class RaceResult(
    val place: Int,
    val racers: Int,
    val seconds: Float,
    val finished: Boolean,
    val coins: Int,
    val wonSpin: Boolean,
    val mapName: String,
    val rows: List<RaceRow>,
)

class RunResult(
    val score: Int,
    val best: Int,
    val rank: Int,
    val length: Int,
    val earnedCoins: Int,
    val kills: Int,
    val challenges: List<String>,
    val newHighScore: Boolean,
    val solo: Boolean,
)

/** Raw input, written by the UI and read once per tick. */
class InputState {
    var angle = 0f
    var touchBoost = false
    var keyBoost = false
    var left = false
    var right = false
    val keyTurn: Int get() = (if (right) 1 else 0) - (if (left) 1 else 0)
}

/** Virtual joystick visuals (state so the overlay recomposes while dragging). */
class JoystickState {
    /** Where the fixed joystick ring sits (screen px) and how big it is; set by the layout. */
    var home = Offset.Zero
    var radius = 100f
    var active by mutableStateOf(false)
    var knob by mutableStateOf(Offset.Zero)
}

/** How long the fly-in at the start of a match lasts, in seconds. */
const val ENTRY_TIME = 2.8f

/**
 * One run of the game: the world plus camera, particles, HUD values and game-over bookkeeping.
 * It lives in [AppState], not in a composable, so rotating the device never restarts the run.
 */
class GameSession(
    private val app: AppState,
    val solo: Boolean,
    /** Non-null for an online room: this phone is either the host (runs the arena) or a guest. */
    val room: OnlineRoom? = null,
    /** True for a Snake Race (offline only): new map every time, no eliminations. */
    raceRun: Boolean = false,
) : WorldListener {
    private val settings = app.settings
    private val rnd = Random(System.nanoTime())
    private val isGuest = room != null && !room.isHost

    /** The selected mod game mode (offline only: online rooms always use the built-in modes). */
    /** The course for a Snake Race, or null in an ordinary match. */
    val race: Race? = if (raceRun && room == null) Race.generate(rnd, Race.RACERS) else null
    val isRace: Boolean get() = race != null

    val modMode: ModMode? = if (room == null && race == null) ModModes.byId(settings.modModeId) else null

    /** Mod pellets only spawn offline, so online players all see the same pellets. */
    private val pelletPool = Pellets.selectPool(room == null)

    val world = World(
        rnd = rnd,
        botCount = when {
            race != null -> Race.RACERS - 1
            room != null -> if (room.isHost) room.bots else 0
            modMode?.bots != null -> modMode?.bots ?: 0
            solo -> 0
            else -> Cfg.BOT_COUNT
        },
        deadlyWalls = if (race != null) false else modMode?.walls ?: settings.walls,
        playerSkin = Skins.byId(settings.selectedSkin),
        listener = null,
        ambientFood = when {
            isGuest || race != null -> 0
            else -> {
                val a = modMode?.arena ?: Cfg.ARENA_SIZES[settings.arenaSize]
                val mode = modMode?.base ?: settings.gameMode
                val base = (if (mode == GameMode.FRENZY) 3600f else Cfg.AMBIENT_FOOD.toFloat()) * (modMode?.food ?: 1f)
                (base * (a / Cfg.ARENA_RADIUS) * (a / Cfg.ARENA_RADIUS)).toInt().coerceIn(900, Cfg.FOOD_CAP - 200)
            }
        },
        playerName = settings.playerName,
        arenaRadius = race?.arena ?: if (isGuest) Cfg.ARENA_RADIUS else modMode?.arena ?: Cfg.ARENA_SIZES[settings.arenaSize],
        startMass = modMode?.startMass ?: Cfg.START_MASS,
        specialChance = if (race != null) 0f else (Pellets.SPECIAL_CHANCE * (modMode?.specialPellets ?: 1f)).coerceAtMost(0.9f),
    )
    private val host: HostLogic? = if (room != null && room.isHost) HostLogic(world, room.client) else null
    private val guest: GuestLogic? = if (isGuest) {
        GuestLogic(
            world, room!!.client, room.hello!!,
            object : GuestLogic.Listener {
                override fun onKilled(victim: String) {
                    guestKills++
                    val fx = settings.killFx
                    killBonusCoins += fx.coinsPerKill
                    val v = world.snakes.firstOrNull { it.name == victim && !it.isPlayer }
                    val me = world.player
                    playKillFx(fx, v?.xs?.get(0) ?: me.xs[0], v?.ys?.get(0) ?: me.ys[0], me.xs[0], me.ys[0], v?.headColor ?: 0xFFFFFFFF.toInt())
                    showBanner("You eliminated $victim!" + (if (fx.coinsPerKill > 0) "  +${fx.coinsPerKill} coins" else ""), Sfx.KILL)
                }
                override fun onOver(score: Int, rank: Int, length: Int, kills: Int) = finalizeWith(score, rank, length, kills)
                override fun onRespawned() = resetAfterRespawn()
            },
        )
    } else {
        null
    }

    // ---- Travel route: tap the map, and the snake steers itself there until you steer or arrive.
    var routeActive by mutableStateOf(false)
        private set
    var routeName by mutableStateOf("")
        private set
    /** Where the route ends right now (world units). For a followed player this tracks their head. */
    var routeX = 0f
        private set
    var routeY = 0f
        private set
    private var routeSnakeId = -1

    /** Distance (world units) from the player to the end of the route. */
    var routeDistance by mutableIntStateOf(0)
        private set

    fun routeToPoint(x: Float, y: Float, name: String = "that spot") {
        val lim = world.radius - 160f
        val d = sqrt(x * x + y * y)
        val k = if (d > lim) lim / d else 1f
        routeX = x * k
        routeY = y * k
        routeSnakeId = -1
        routeName = name
        routeActive = world.player.alive
        tickRoute(world.player)
    }

    fun routeToSnake(snakeId: Int) {
        val t = world.snakes.firstOrNull { it.id == snakeId && it.alive && !it.isPlayer } ?: return
        routeSnakeId = snakeId
        routeName = t.name
        routeX = t.xs[0]
        routeY = t.ys[0]
        routeActive = world.player.alive
        tickRoute(world.player)
    }

    fun cancelRoute() {
        routeActive = false
        routeSnakeId = -1
    }

    /** Call whenever the player steers by hand: the autopilot lets go. */
    fun userSteered() {
        if (routeActive) cancelRoute()
    }

    private fun tickRoute(p: Snake) {
        if (!routeActive) return
        if (!p.alive) {
            cancelRoute()
            return
        }
        if (routeSnakeId >= 0) {
            val t = world.snakes.firstOrNull { it.id == routeSnakeId }
            if (t == null || !t.alive) {
                cancelRoute()
                showBanner("$routeName is gone", Sfx.POWER)
                return
            }
            routeX = t.xs[0]
            routeY = t.ys[0]
        }
        val dx = routeX - p.xs[0]
        val dy = routeY - p.ys[0]
        val d = sqrt(dx * dx + dy * dy)
        routeDistance = d.toInt()
        if (d < 130f + p.radius * 2f) {
            cancelRoute()
            showBanner(if (routeSnakeId >= 0) "Reached $routeName" else "Arrived", Sfx.POWER)
            return
        }
        input.angle = kotlin.math.atan2(dy, dx)
    }

    // Counters for the quests; reset on every new life.
    private var guestKills = 0
    /** Coins earned from the equipped kill animation's per-kill perk this life. */
    private var killBonusCoins = 0

    // Expanding rings and lightning bolts from kill animations (drawn by the renderer).
    val fxCap = 12
    val fxType = IntArray(fxCap)
    val fxX = FloatArray(fxCap)
    val fxY = FloatArray(fxCap)
    val fxX2 = FloatArray(fxCap)
    val fxY2 = FloatArray(fxCap)
    val fxAge = FloatArray(fxCap)
    val fxMax = FloatArray(fxCap)
    val fxSize = FloatArray(fxCap)
    val fxColor = IntArray(fxCap)
    private var fxCursor = 0

    private fun addFx(type: Int, x: Float, y: Float, x2: Float, y2: Float, max: Float, color: Int, size: Float) {
        val i = fxCursor
        fxCursor = (fxCursor + 1) % fxCap
        fxType[i] = type; fxX[i] = x; fxY[i] = y; fxX2[i] = x2; fxY2[i] = y2
        fxAge[i] = 0f; fxMax[i] = max; fxColor[i] = color; fxSize[i] = size
    }

    private fun updateFx(dt: Float) {
        for (i in 0 until fxCap) {
            if (fxType[i] == 0) continue
            fxAge[i] += dt
            if (fxAge[i] >= fxMax[i]) fxType[i] = 0
        }
    }

    /** Plays the equipped kill animation where [vx],[vy] died; [hx],[hy] is where the killer is. */
    private fun playKillFx(fx: KillFx, vx: Float, vy: Float, hx: Float, hy: Float, victimColor: Int) {
        val q = settings.quality
        val mul = when { q >= 3 -> 2f; q >= 2 -> 1.4f; q == 0 -> 0.35f; else -> 1f }
        fun n(b: Int) = (b * mul).toInt().coerceAtLeast(3)
        val rainbow = intArrayOf(0xFFFF5252.toInt(), 0xFFFFAB40.toInt(), 0xFFFFEE58.toInt(), 0xFF69F0AE.toInt(), 0xFF40C4FF.toInt(), 0xFF7C4DFF.toInt(), 0xFFFF4081.toInt())
        when (fx.kind) {
            0 -> particles.burst(vx, vy, victimColor, n(26), 260f, 6f, rnd)
            1 -> for (c in rainbow) particles.burst(vx, vy, c, n(7), 320f, 5f, rnd)
            2 -> {
                addFx(1, vx, vy, 0f, 0f, 0.6f, fx.color, 280f)
                addFx(1, vx, vy, 0f, 0f, 0.95f, fx.color2, 420f)
                particles.burst(vx, vy, fx.color, n(18), 220f, 4f, rnd)
            }
            3 -> {
                addFx(3, vx, vy, hx, hy, 0.4f, fx.color, 0f)
                particles.burst(vx, vy, fx.color, n(20), 340f, 4f, rnd)
                particles.burst(hx, hy, fx.color2, n(8), 200f, 3f, rnd)
            }
            4 -> {
                particles.burst(vx, vy, fx.color, n(44), 230f, 8f, rnd)
                particles.burst(vx, vy, fx.color2, n(20), 150f, 5f, rnd)
                addFx(1, vx, vy, 0f, 0f, 0.5f, fx.color, 160f)
            }
            5 -> {
                particles.burst(vx, vy, 0xFFFFFFFF.toInt(), n(50), 460f, 7f, rnd)
                particles.burst(vx, vy, fx.color2, n(40), 320f, 6f, rnd)
                addFx(1, vx, vy, 0f, 0f, 0.5f, 0xFFFFFFFF.toInt(), 300f)
                addFx(1, vx, vy, 0f, 0f, 0.8f, fx.color2, 520f)
                addFx(1, vx, vy, 0f, 0f, 1.1f, fx.color, 760f)
                shakeTime = maxOf(shakeTime, 0.3f)
            }
            6 -> {
                for (k in 0 until n(34)) {
                    val a = rnd.nextFloat() * TWO_PI
                    val d = 140f + rnd.nextFloat() * 60f
                    particles.spawn(vx + cos(a) * d, vy + sin(a) * d, -cos(a) * 380f, -sin(a) * 380f, 0.5f, if (k % 2 == 0) fx.color else fx.color2, 5f)
                }
                addFx(2, vx, vy, 0f, 0f, 0.7f, fx.color, 200f)
            }
            7 -> {
                particles.burst(vx, vy, fx.color, n(36), 280f, 7f, rnd)
                particles.burst(vx, vy, fx.color2, n(20), 200f, 5f, rnd)
                for (k in 0 until n(22)) {
                    particles.spawn(vx + (rnd.nextFloat() - 0.5f) * 60f, vy, (rnd.nextFloat() - 0.5f) * 90f, -(220f + rnd.nextFloat() * 260f), 0.9f, if (k % 2 == 0) fx.color else fx.color2, 6f)
                }
                addFx(1, vx, vy, 0f, 0f, 0.6f, fx.color2, 240f)
            }
            8 -> {
                for (k in 0 until n(46)) {
                    val a = k * 0.55f
                    val s = 60f + k * 6f
                    particles.spawn(vx, vy, cos(a) * s, sin(a) * s, 0.9f, if (k % 2 == 0) fx.color else fx.color2, 4.5f)
                }
                addFx(1, vx, vy, 0f, 0f, 0.8f, fx.color, 300f)
            }
            else -> {
                for ((i, c) in rainbow.withIndex()) particles.burst(vx, vy, c, n(9), 360f + i * 15f, 6f, rnd)
                addFx(1, vx, vy, 0f, 0f, 0.6f, rainbow[0], 300f)
                addFx(1, vx, vy, 0f, 0f, 0.9f, rainbow[4], 480f)
                addFx(3, vx, vy, hx, hy, 0.4f, 0xFFFFFFFF.toInt(), 0f)
                shakeTime = maxOf(shakeTime, 0.3f)
            }
        }
    }
    private var foodEaten = 0
    private var powersUsed = 0
    private var aliveTime = 0f

    /** Set when the connection to the room is lost: a message to show. */
    var disconnected by mutableStateOf<String?>(null)
        private set
    val isOnline: Boolean get() = room != null
    var peerCount by mutableIntStateOf(0)
        private set

    /** Power (active, cooldown) pairs mirrored from the host, for guests. */
    private val remotePower: Array<Pair<Int, Int>>? get() = guest?.powers
    val particles = Particles(300)
    val input = InputState()
    val joystick = JoystickState()

    var paused by mutableStateOf(false)
    var over by mutableStateOf(false)
    var result by mutableStateOf<RunResult?>(null)
        private set

    // HUD mirrors, refreshed a few times a second (not every frame).
    var hudScore by mutableIntStateOf(Cfg.START_MASS.toInt())
        private set
    var hudLength by mutableIntStateOf(0)
        private set
    var hudRank by mutableIntStateOf(1)
        private set
    var hudAlive by mutableIntStateOf(1)
        private set
    /** Boost energy 0..1; written every frame, read only by the boost button. */
    var hudEnergy by mutableFloatStateOf(1f)
        private set
    var hudBoard by mutableStateOf<List<BoardEntry>>(emptyList())
        private set
    /** Snake Race HUD: your place, gates passed, clock (seconds), and the big countdown text ("3", "2", "1", "GO!"). */
    var hudPlace by mutableIntStateOf(1)
        private set
    var hudGate by mutableIntStateOf(0)
        private set
    var hudRaceTime by mutableFloatStateOf(0f)
        private set
    var raceCall by mutableStateOf("")
        private set
    var raceResult by mutableStateOf<RaceResult?>(null)
        private set
    /** Short event text such as "You eliminated Viper"; empty when nothing to show. */
    var banner by mutableStateOf("")
        private set
    private var bannerTimer = 0f

    /** Bumped every frame so the canvas redraws; read only inside the draw phase. */
    var frame by mutableLongStateOf(0L)
        private set

    // Camera and viewport (plain fields: written by the renderer, read by tick/input).
    var camX = 0f
    var camY = 0f
    var zoom = 1f
    /** True when the 3D tilted camera is on (Settings). */
    val view3d: Boolean get() = settings.view3d

    // Set by the renderer each frame while the 3D view is on: screen -> flat sheet mapping.
    var view3dActive = false
    val invProj = android.graphics.Matrix()
    var virtPlayerX = 0f
    var virtPlayerY = 0f
    private val pt = FloatArray(2)

    /** Maps a screen point to the flat sheet that the 3D view bends (so steering works under tilt). */
    fun screenToSheet(x: Float, y: Float): Offset {
        pt[0] = x
        pt[1] = y
        invProj.mapPoints(pt)
        return Offset(pt[0], pt[1])
    }

    var viewW = 1080f
    var viewH = 1920f
    private var camInit = false

    // Screen shake offset (world units), applied by the renderer.
    var shakeX = 0f
    var shakeY = 0f
    private var shakeTime = 0f
    private var wasBoosting = false
    private var warned = false

    private var acc = 0f
    private var hudTimer = 0f
    private var overTimer = -1f
    private var finalized = false

    init {
        world.listener = this
        if (race != null) {
            world.startRace(race)
        } else if (!isGuest) {
            world.mode = modMode?.base ?: settings.gameMode
            world.arena = modMode?.arena ?: Cfg.ARENA_SIZES[settings.arenaSize]
            modMode?.let { world.scaleSpeed(it.speed) }
        }
        world.onBomb = { x, y -> bombBlast(x, y) }
        guest?.sendHello()
        val me = world.player
        me.maxEnergy = Powers.tankCapacity(settings.tankLevel)
        me.energy = me.maxEnergy
        if (settings.devBigStart && guest == null && race == null) me.mass = 400f
        if (guest == null) me.rush = Rebirth.startBoost(settings.rebirths)
        input.angle = world.player.angle
        camX = world.player.xs[0]
        camY = world.player.ys[0]
        refreshHud()
    }

    fun tick(dtRaw: Float) {
        frame++
        // An online arena keeps running while the pause menu is open: other people are in it.
        if (paused && room == null) return
        val dt = dtRaw.coerceIn(0f, 0.1f)
        val p = world.player

        if (room != null) pollNet()
        if (guest != null) {
            tickGuest(dt, p)
            return
        }

        tickRoute(p)
        if (p.alive && !paused) {
            if (input.keyTurn != 0) {
                input.angle += input.keyTurn * 3.2f * dt
                if (input.angle > PI_F) input.angle -= TWO_PI else if (input.angle < -PI_F) input.angle += TWO_PI
            }
            p.targetAngle = input.angle
            p.boosting = input.touchBoost || input.keyBoost
            p.turnMul = settings.sensitivity
        }

        if (p.alive && !paused) aliveTime += dt
        powers.noCooldown = settings.devNoCooldown
        powers.warpLimit = world.radius - 150f
        if (settings.devGod && p.alive) p.shield = maxOf(p.shield, 5f)
        host?.beforeStep()
        acc += dt
        var steps = 0
        while (acc >= Cfg.STEP && steps < 5) {
            world.step(Cfg.STEP)
            acc -= Cfg.STEP
            steps++
        }
        if (steps == 5) acc = 0f

        host?.afterFrame(dt)
        tickRace(dt)
        particles.update(dt)
        updateFx(dt)
        tickPowers(dt)
        updateCamera(dt, p)
        if (bannerTimer > 0f) {
            bannerTimer -= dt
            if (bannerTimer <= 0f) banner = ""
        }
        hudEnergy = if (p.maxEnergy > 0f) p.energy / p.maxEnergy else 0f

        // Boost feedback: whoosh on start, a particle trail while it runs, a warning when nearly empty.
        val boostNow = p.alive && p.boostActive
        if (boostNow && !wasBoosting) app.audio.play(Sfx.BOOST)
        wasBoosting = boostNow
        if (boostNow && p.overdrive <= 0f) {
            if (hudEnergy < 0.12f && !warned) {
                warned = true
                app.audio.play(Sfx.WARN)
            }
        } else if (hudEnergy > 0.3f) {
            warned = false
        }
        if (boostNow && settings.quality > 0 && (frame and 1L) == 0L) {
            val a = p.angle
            val jx = (rnd.nextFloat() - 0.5f) * 50f
            val jy = (rnd.nextFloat() - 0.5f) * 50f
            particles.spawn(
                p.xs[0] - cos(a) * p.radius,
                p.ys[0] - sin(a) * p.radius,
                -cos(a) * 70f + jx,
                -sin(a) * 70f + jy,
                0.35f,
                if (p.overdrive > 0f) 0xFFFFD45C.toInt() else p.headColor,
                3.5f,
            )
        }
        if (shakeTime > 0f && settings.quality > 0) {
            shakeTime -= dt
            val m = 16f * (shakeTime / 0.45f).coerceAtLeast(0f)
            shakeX = (rnd.nextFloat() - 0.5f) * 2f * m
            shakeY = (rnd.nextFloat() - 0.5f) * 2f * m
        } else {
            shakeX = 0f
            shakeY = 0f
        }

        hudTimer -= dt
        if (hudTimer <= 0f) {
            hudTimer = 0.2f
            refreshHud()
        }

        if (!p.alive && !finalized) finalizeRun(p)
        if (overTimer >= 0f) {
            overTimer -= dt
            if (overTimer < 0f) {
                over = true
                result?.let { if (it.newHighScore || it.challenges.isNotEmpty()) app.audio.play(Sfx.FANFARE) }
            }
        }
    }

    private fun pollNet() {
        val client = room!!.client
        while (true) {
            val f = client.inbox.poll() ?: break
            when (f.optString("t")) {
                "_closed" -> {
                    disconnected = if (disconnected == null) "Connection lost" else disconnected
                    payoutUnfinished()
                }
                "closed" -> {
                    disconnected = "The host left the room"
                    payoutUnfinished()
                }
                "error" -> {
                    disconnected = f.optString("msg", "Error")
                    payoutUnfinished()
                }
                else -> {
                    host?.handle(f)
                    guest?.handle(f)
                }
            }
        }
        peerCount = host?.guestCount ?: 0
    }

    private fun tickGuest(dt: Float, p: Snake) {
        val g = guest!!
        if (input.keyTurn != 0) {
            input.angle += input.keyTurn * 3.2f * dt
            if (input.angle > PI_F) input.angle -= TWO_PI else if (input.angle < -PI_F) input.angle += TWO_PI
        }
        tickRoute(p)
        val before = g.snapshots
        g.sendInput(input.angle, input.touchBoost || input.keyBoost, dt)
        if (g.update(dt)) {
            foodEaten++
            app.audio.playEat()
        }
        if (p.alive && !paused) aliveTime += dt
        if (before == 0 && g.snapshots > 0) camInit = false
        particles.update(dt)
        updateFx(dt)
        updateCamera(dt, p)
        hudEnergy = if (g.maxEnergy > 0f) g.energy / g.maxEnergy else 0f
        if (bannerTimer > 0f) {
            bannerTimer -= dt
            if (bannerTimer <= 0f) banner = ""
        }
        val boostNow = p.alive && p.boostActive
        if (boostNow && !wasBoosting) app.audio.play(Sfx.BOOST)
        wasBoosting = boostNow
        tickPowers(dt)
        hudTimer -= dt
        if (hudTimer <= 0f) {
            hudTimer = 0.2f
            refreshHud()
        }
        if (overTimer >= 0f) {
            overTimer -= dt
            if (overTimer < 0f) {
                over = true
                result?.let { if (it.newHighScore || it.challenges.isNotEmpty()) app.audio.play(Sfx.FANFARE) }
            }
        }
    }

    private fun showBanner(text: String, sfx: Sfx) {
        banner = text
        bannerTimer = 2.5f
        app.audio.play(sfx)
    }

    /** A guest asks the host for a fresh snake after elimination. */
    private fun resetAfterRespawn() {
        finalized = false
        guestKills = 0
        killBonusCoins = 0
        foodEaten = 0
        powersUsed = 0
        aliveTime = 0f
        overTimer = -1f
        over = false
        result = null
        camInit = false
        entryT = ENTRY_TIME * 0.5f
        entryTitle = false
    }

    /** Online: bring the local player back into the same running arena (host) or ask the host (guest). */
    fun respawnInRoom() {
        if (guest != null) {
            guest.requestRespawn()
            return
        }
        val me = world.player
        world.respawnRemote(me)
        me.rush = Rebirth.startBoost(settings.rebirths)
        me.maxEnergy = Powers.tankCapacity(settings.tankLevel)
        me.energy = me.maxEnergy
        powers.reset()
        resetAfterRespawn()
        input.angle = me.angle
        hudEnergy = 1f
    }

    /**
     * Pays out a run that was still going when the room ended (host left, connection lost, or you
     * left): you keep coins for your size and eliminations instead of losing them.
     */
    private fun payoutUnfinished() {
        if (finalized || room == null) return
        val p = world.player
        if (!p.alive) return
        val g = guest
        if (g != null) finalizeWith(g.score, g.rank, maxOf(p.n, g.length), maxOf(guestKills, p.kills)) else finalizeRun(p)
    }

    /** Leaves the room and drops the connection. */
    fun close() {
        payoutUnfinished()
        room?.client?.close()
    }

    /** Seconds into the fly-in at the start of a life (ENTRY_TIME = finished). Drives the overlay and the camera swoop. */
    var entryT by mutableFloatStateOf(0f)
        private set
    /** The arena-name card and GO! only play for a fresh match, not for a respawn. */
    var entryTitle = true
        private set

    init {
        // A race opens with its own countdown instead of the fly-in.
        if (race != null) {
            entryT = ENTRY_TIME
            entryTitle = false
        }
    }

    private fun updateCamera(dt: Float, p: Snake) {
        val minDim = minOf(viewW, viewH)
        if (entryT < ENTRY_TIME && !paused && viewW > 0f) {
            val before = entryT
            entryT = minOf(ENTRY_TIME, entryT + dt)
            val go = ENTRY_TIME * 0.78f
            if (entryTitle && before < go && entryT >= go && p.alive) {
                addFx(1, p.xs[0], p.ys[0], 0f, 0f, 0.9f, 0xFF2DE2E6.toInt(), 420f)
                addFx(1, p.xs[0], p.ys[0], 0f, 0f, 1.2f, 0xFFFF3DAA.toInt(), 620f)
                particles.burst(p.xs[0], p.ys[0], p.headColor, 36, 320f, 5f, rnd)
                app.vibrate(30)
            }
        }
        val q = (entryT / ENTRY_TIME).coerceIn(0f, 1f)
        val swoop = 1f - (1f - q) * (1f - q) * (1f - q)
        val targetZoom = minDim / (400f + 12f * sqrt(p.mass)) * (0.4f + 0.6f * swoop)
        if (!camInit) {
            camInit = true
            zoom = targetZoom
            camX = p.xs[0]
            camY = p.ys[0]
            return
        }
        if (p.alive) {
            val k = 1f - exp(-12f * dt)
            camX += (p.xs[0] - camX) * k
            camY += (p.ys[0] - camY) * k
        }
        zoom += (targetZoom - zoom) * (1f - exp(-3f * dt))
    }

    // ---- Powers: permanent, with a cooldown that starts when the effect ends.

    private val powers = PowerState()
    /** Bumped ~10x a second so power buttons redraw their ring. */
    var hudPowerTick by mutableIntStateOf(0)
        private set
    private var powerTickTimer = 0f

    /** Whole seconds of an active effect left (0 when inactive). */
    fun activeSeconds(power: Power): Int {
        hudPowerTick
        return remotePower?.get(Powers.all.indexOf(power))?.first ?: powers.activeSeconds(world.player, power)
    }

    /** Whole seconds until a power can be used again, once its effect has ended (0 = ready). */
    fun cooldownSeconds(power: Power): Int {
        hudPowerTick
        return remotePower?.get(Powers.all.indexOf(power))?.second ?: powers.cooldownSeconds(world.player, power)
    }

    /** 0 = ready, 1 = just started cooling down; drives the ring sweep. */
    fun cooldownFraction(power: Power): Float {
        val level = settings.powerLevel(power.id)
        if (level <= 0) return 0f
        val total = power.cooldown(level)
        return if (total <= 0f) 0f else (cooldownSeconds(power) / total).coerceIn(0f, 1f)
    }

    fun powerReady(power: Power): Boolean {
        val level = settings.powerLevel(power.id)
        if (level <= 0) return false
        val rp = remotePower
        if (rp != null) {
            val i = Powers.all.indexOf(power)
            return world.player.alive && rp[i].first <= 0 && rp[i].second <= 0
        }
        return powers.ready(world.player, power, level)
    }

    /** Activates a power if it is unlocked, off cooldown and you are alive. */
    fun usePower(power: Power) {
        val p = world.player
        if (!p.alive || paused || over || race?.started == false || !powerReady(power)) return
        if (guest != null) {
            guest.requestPower(Powers.all.indexOf(power))
        } else {
            val level = settings.powerLevel(power.id)
            if (!powers.use(p, power, level)) return
            refreshHud()
        }
        powersUsed++
        hudPowerTick++
        app.audio.play(
            when (power.id) {
                Powers.SHIELD.id -> Sfx.SHIELD
                Powers.MAGNET.id -> Sfx.MAGNET
                Powers.OVERDRIVE.id -> Sfx.OVERDRIVE
                else -> Sfx.POWER
            },
        )
        app.vibrate(25)
    }

    private fun tickPowers(dt: Float) {
        powers.tick(dt)
        powerTickTimer -= dt
        if (powerTickTimer <= 0f) {
            powerTickTimer = 0.1f
            hudPowerTick++
        }
    }

    private fun refreshHud() {
        val g = guest
        if (g != null) {
            hudScore = g.score
            hudLength = g.length
            hudRank = g.rank
            hudAlive = g.alive
            hudBoard = g.board
            return
        }
        val r = race
        if (r != null) {
            hudPlace = r.placeOf(world, 0)
            hudGate = r.reached[0]
            hudRaceTime = r.time
            val order = (0 until Race.RACERS).sortedBy { r.placeOf(world, it) }
            hudBoard = order.take(6).map { id -> BoardEntry(world.snakes[id].name, r.reached[id], id == 0) }
            hudScore = world.player.score
            hudLength = world.player.n
            hudRank = hudPlace
            hudAlive = Race.RACERS
            return
        }
        val p = world.player
        hudScore = p.score
        hudLength = p.n
        hudRank = if (p.alive) world.rankOf(p) else p.lastRank
        hudAlive = world.aliveCount()
        val list = ArrayList<BoardEntry>(world.boardCount)
        for (i in 0 until world.boardCount) {
            val s = world.board[i] ?: continue
            list.add(BoardEntry(s.name, s.score, s.isPlayer))
        }
        hudBoard = list
    }

    /** Snake Race: the 3-2-1-GO call, and the end of the race (you finish, or time runs out). */
    private fun tickRace(dt: Float) {
        val r = race ?: return
        val call = when {
            !r.started -> kotlin.math.ceil(r.countdown.toDouble()).toInt().coerceAtLeast(1).toString()
            r.goFlash > 0f -> "GO!"
            else -> ""
        }
        if (call != raceCall) {
            raceCall = call
            if (call == "GO!") {
                app.audio.play(Sfx.START)
                app.vibrate(40)
            } else if (call.isNotEmpty()) {
                app.audio.play(Sfx.CLICK)
            }
        }
        if (!finalized && (r.hasFinished(0) || r.time >= Race.TIME_LIMIT)) finalizeRace(r)
    }

    private fun finalizeRace(r: Race) {
        if (finalized) return
        finalized = true
        cancelRoute()
        val finished = r.hasFinished(0)
        val place = r.placeOf(world, 0)
        val seconds = if (finished) r.finishTime[0] else r.time
        // Running out of time never counts as a win.
        val scored = if (finished) place else maxOf(place, 2)
        val coins = settings.recordRace(scored, seconds, r.theme)
        val order = (0 until Race.RACERS).sortedBy { r.placeOf(world, it) }
        raceResult = RaceResult(
            place = scored,
            racers = Race.RACERS,
            seconds = seconds,
            finished = finished,
            coins = coins,
            wonSpin = finished && place == 1,
            mapName = r.themeInfo.name,
            rows = order.map { id ->
                RaceRow(world.snakes[id].name, r.placeOf(world, id), if (r.hasFinished(id)) r.finishTime[id] else null, id == 0)
            },
        )
        if (scored == 1) app.audio.play(Sfx.FANFARE)
        overTimer = 1.0f
    }

    private fun finalizeRun(p: Snake) = finalizeWith(p.score, p.lastRank, p.n, p.kills)

    private fun finalizeWith(score: Int, rank: Int, length: Int, kills: Int) {
        if (finalized) return
        cancelRoute()
        finalized = true
        val previousBest = settings.highScore
        val earned = settings.recordRun(score, rank, solo, kills, killBonusCoins)
        val completed = settings.applyChallenges(score, kills, rank, solo)
        val runStats = RunStats(score, kills, foodEaten, powersUsed, aliveTime.toInt(), isOnline)
        settings.recordQuests(runStats)
        settings.recordAchievementRun(runStats, solo)
        result = RunResult(
            score = score,
            best = settings.highScore,
            rank = rank,
            length = length,
            earnedCoins = earned,
            kills = kills,
            challenges = completed.map { "${it.title}: ${it.rewardText}" },
            newHighScore = score > previousBest,
            solo = solo,
        )
        hudScore = score
        hudRank = rank
        overTimer = 1.2f
    }

    /** Name of the running mode, shown in the HUD for non-classic matches. */
    val modeName: String get() = if (race != null) "Snake Race" else modMode?.name ?: GameMode.name(world.mode)

    /** Powers you can use in this match (online rooms know only the built-in ones). */
    val availablePowers: List<Power> get() = Powers.available(isOnline)

    private fun bombBlast(x: Float, y: Float) {
        if (settings.quality > 0) {
            particles.burst(x, y, 0xFFFFA040.toInt(), if (settings.quality >= 3) 60 else if (settings.quality >= 2) 34 else 16, 340f, 7f, rnd)
        }
        val p = world.player
        val dx = p.xs[0] - x
        val dy = p.ys[0] - y
        if (dx * dx + dy * dy < 900f * 900f) {
            app.audio.play(Sfx.BOOM)
            if (dx * dx + dy * dy < 420f * 420f) shakeTime = maxOf(shakeTime, 0.25f)
        }
    }

    // ---- WorldListener: effects only, never game logic.

    override fun onFoodEaten(snake: Snake) {
        if (!snake.isPlayer) return
        foodEaten++
        if (settings.quality > 0) {
            particles.burst(snake.xs[0], snake.ys[0], snake.headColor, 2, 90f, 3f, rnd)
        }
        app.audio.playEat()
    }

    override fun onSpecialEaten(snake: Snake, kind: Int, x: Float, y: Float) {
        val k = Pellets.kind(kind)
        val near = snake.isPlayer || run {
            val dx = x - world.player.xs[0]
            val dy = y - world.player.ys[0]
            dx * dx + dy * dy < 700f * 700f
        }
        if (near && settings.quality > 0) {
            val n = if (kind == Pellets.COSMIC) 46 else if (kind == Pellets.DIAMOND) 30 else 18
            particles.burst(x, y, k.color, n, 240f, 5f, rnd)
            particles.burst(x, y, k.color2, n / 2, 160f, 3.5f, rnd)
            addFx(1, x, y, 0f, 0f, 0.5f, k.color, if (kind == Pellets.COSMIC) 360f else 200f)
        }
        if (!snake.isPlayer) return
        when (kind) {
            Pellets.COIN -> {
                killBonusCoins += Pellets.COIN_BONUS
                showBanner("Coin pellet!  +${Pellets.COIN_BONUS} coins")
            }
            in Pellets.FIRST_MOD_ID..Int.MAX_VALUE -> {
                val coins = (k.give["coins"] ?: 0f).toInt()
                killBonusCoins += coins
                showBanner("${k.name}!" + (if (coins > 0) "  +$coins coins" else "  +${k.value.toInt()}"))
            }
            Pellets.GOLD -> showBanner("Gold pellet!  +${k.value.toInt()}")
            Pellets.DIAMOND -> showBanner("Diamond!  +${k.value.toInt()}")
            Pellets.COSMIC -> {
                showBanner("COSMIC CORE!  +${k.value.toInt()}")
                shakeTime = maxOf(shakeTime, 0.25f)
            }
            Pellets.ENERGY -> showBanner("Energy cell: boost refilled")
            Pellets.HASTE -> showBanner("Haste orb!")
            Pellets.AEGIS -> showBanner("Aegis orb: shielded")
        }
        if (kind == Pellets.GOLD || kind == Pellets.DIAMOND || kind == Pellets.COSMIC || kind == Pellets.COIN) app.audio.play(Sfx.KILL)
    }

    private fun showBanner(text: String) {
        banner = text
        bannerTimer = 2f
    }

    override fun onThunder(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        addFx(3, fromX, fromY, toX, toY, 0.45f, 0xFFFFF176.toInt(), 0f)
        if (settings.quality > 0) particles.burst(toX, toY, 0xFFFFF176.toInt(), 22, 320f, 5f, rnd)
        shakeTime = maxOf(shakeTime, 0.3f)
        app.audio.playBoom()
    }

    override fun onGoldRush(snake: Snake) {
        if (settings.quality > 0) particles.burst(snake.xs[0], snake.ys[0], 0xFFFFD700.toInt(), 30, 300f, 5f, rnd)
        addFx(1, snake.xs[0], snake.ys[0], 0f, 0f, 0.6f, 0xFFFFD700.toInt(), 300f)
    }

    override fun onPhoenix(snake: Snake) {
        val fire = intArrayOf(0xFFFF7A1A.toInt(), 0xFFFFC04D.toInt(), 0xFFFF3D3D.toInt())
        if (settings.quality > 0 || snake.isPlayer) {
            for (c in fire) particles.burst(snake.xs[0], snake.ys[0], c, 24, 340f, 6f, rnd)
        }
        addFx(1, snake.xs[0], snake.ys[0], 0f, 0f, 0.7f, fire[1], 380f)
        if (snake.isPlayer) {
            showBanner("PHOENIX! You rise again")
            shakeTime = maxOf(shakeTime, 0.3f)
            app.vibrate(40)
        }
    }

    override fun onSnakeDied(snake: Snake, killer: Snake?) {
        host?.snakeDied(snake, killer)
        var played = false
        if (killer != null && killer.isPlayer && !snake.isPlayer) {
            val fx = settings.killFx
            killBonusCoins += fx.coinsPerKill
            killer.energy = minOf(killer.maxEnergy, killer.energy + fx.energyPerKill)
            killer.rush += fx.burstPerKill
            killer.mass += fx.massPerKill
            banner = "You eliminated ${snake.name}!" + (if (fx.coinsPerKill > 0) "  +${fx.coinsPerKill} coins" else "")
            app.audio.play(Sfx.KILL)
            bannerTimer = 2.5f
            playKillFx(fx, snake.xs[0], snake.ys[0], killer.xs[0], killer.ys[0], snake.headColor)
            played = true
        }
        if (!played && settings.quality > 0) {
            val count = if (settings.quality >= 3) 50 else if (settings.quality >= 2) 28 else 14
            particles.burst(snake.xs[0], snake.ys[0], snake.headColor, count, 260f, 6f, rnd)
        }
        if (snake.isPlayer) {
            shakeTime = 0.45f
            app.audio.playBoom()
            app.vibrate(70)
        }
    }
}
