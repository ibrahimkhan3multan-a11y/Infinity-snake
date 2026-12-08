package com.ncorti.kotlin.template.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ncorti.kotlin.template.app.audio.AudioEngine
import com.ncorti.kotlin.template.app.audio.Haptics
import com.ncorti.kotlin.template.app.audio.MusicMode
import com.ncorti.kotlin.template.app.audio.Sfx
import com.ncorti.kotlin.template.app.data.Settings
import com.ncorti.kotlin.template.app.game.Powers
import com.ncorti.kotlin.template.app.game.Skins
import com.ncorti.kotlin.template.app.game.Rebirth
import com.ncorti.kotlin.template.app.net.FoundHost
import com.ncorti.kotlin.template.app.net.LanDiscovery
import com.ncorti.kotlin.template.app.net.LocalRelay
import com.ncorti.kotlin.template.app.net.Protocol
import com.ncorti.kotlin.template.app.net.RelayClient
import org.json.JSONObject

/** Process-wide: the launch intro plays once per app process, not on every activity recreation. */
object IntroState {
    @Volatile var played = false
}

enum class Screen { INTRO, MENU, PLAYING, SKINS, SHOP, SETTINGS, HOWTO, ONLINE, QUESTS, CODES, TESTER, REBIRTH, BACKUP, MODES, LAB, FX, MODS, WHEEL, ACHIEVEMENTS, MINIGAMES, MINIPLAY }

/**
 * Process-wide UI state. The activity handles configuration changes itself (see the manifest), so
 * this object, and the running [GameSession] inside it, survive rotation untouched.
 */
class AppState(
    val settings: Settings,
    val audio: AudioEngine,
    private val haptics: Haptics,
) {
    /** True if the app opened on the launch intro (stays true after the intro ended). */
    val startedWithIntro: Boolean = settings.cinematicIntro && !IntroState.played

    var screen by mutableStateOf(if (startedWithIntro) Screen.INTRO else Screen.MENU)
        private set
    var session by mutableStateOf<GameSession?>(null)

        private set

    init {
        audio.soundEnabled = settings.sound
        audio.musicEnabled = settings.music
    }

    // ---- Online rooms

    private class Pending(
        val client: RelayClient,
        val request: JSONObject,
        val kind: String,
        val bots: Int,
        val address: String? = null,
    )

    private var pending: Pending? = null
    private var lan: LocalRelay? = null
    private var announcer: LanDiscovery.Announcer? = null
    private var scanner: LanDiscovery.Listener? = null

    /** What the Online screen shows while connecting, or why the last attempt failed. */
    var onlineStatus by mutableStateOf("")
        private set
    var onlineBusy by mutableStateOf(false)
        private set

    /** kind: "host" (private room), "quick" (public room) or "join" (needs [code]). [url] defaults to the saved server. */
    fun connectOnline(kind: String, code: String = "", bots: Int = 0, url: String = settings.serverUrl) {
        if (onlineBusy) return
        if (url.isBlank()) {
            onlineStatus = "Enter the server address first."
            return
        }
        val request = JSONObject().put("name", settings.playerName)
        when (kind) {
            "host" -> request.put("t", "host").put("public", false)
            "quick" -> request.put("t", "quick")
            else -> request.put("t", "join").put("code", code.trim().uppercase())
        }
        begin(url, request, kind, bots, null)
    }

    /** Hosts a room on this phone itself: friends on the same Wi-Fi or hotspot join by address and code. */
    fun hostOnWifi(bots: Int) {
        if (onlineBusy) return
        val ip = LocalRelay.localAddress()
        if (ip == null) {
            onlineStatus = "No Wi-Fi or hotspot found. Connect to Wi-Fi (or turn on your hotspot) first."
            return
        }
        val relay = try {
            LocalRelay().also { it.start() }
        } catch (e: Exception) {
            try {
                LocalRelay(0).also { it.start() }
            } catch (e2: Exception) {
                onlineStatus = "Couldn't start hosting on this phone."
                return
            }
        }
        lan = relay
        announcer = LanDiscovery.Announcer(settings.playerName, relay.port).also { it.start() }
        // A public room, so a friend only needs this phone's address (no room code) to get in.
        val request = JSONObject().put("name", settings.playerName).put("t", "quick")
        val address = if (relay.port == LocalRelay.DEFAULT_PORT) ip else "$ip:${relay.port}"
        begin("127.0.0.1:${relay.port}", request, "host", bots, address)
    }

    /** Joins the game hosted by a phone on the same Wi-Fi, using only that phone's address. */
    fun joinOnWifi(address: String) {
        if (onlineBusy) return
        if (address.isBlank()) {
            onlineStatus = "Type the host's address first."
            return
        }
        settings.updateLanHost(address)
        begin(address, JSONObject().put("name", settings.playerName).put("t", "quick"), "wifijoin", 0, null)
    }

    private fun begin(url: String, request: JSONObject, kind: String, bots: Int, address: String?) {
        val client = try {
            RelayClient(url)
        } catch (e: Exception) {
            stopLan()
            onlineStatus = "That server address doesn't look right."
            return
        }
        onlineBusy = true
        onlineStatus = "Connecting…"
        pending = Pending(client, request, kind, bots, address)
        client.connect()
    }

    /** Starts listening for friends hosting on this Wi-Fi (join screen). */
    fun startScan() {
        if (scanner != null) return
        scanner = LanDiscovery.Listener(ownAddress = { LocalRelay.localAddress() }).also { it.start() }
    }

    fun stopScan() {
        scanner?.stop()
        scanner = null
    }

    fun foundHosts(): List<FoundHost> = scanner?.hosts() ?: emptyList()

    private fun stopLan() {
        announcer?.stop()
        announcer = null
        lan?.stop()
        lan = null
    }

    fun cancelOnline() {
        val p = pending
        p?.client?.close()
        pending = null
        onlineBusy = false
        if (p != null) stopLan()
    }

    /** Called ~20x a second by the Online screen while a connection attempt is running. */
    fun pollOnline() {
        val p = pending ?: return
        while (true) {
            val f = p.client.inbox.poll() ?: return
            when (f.optString("t")) {
                "_open" -> {
                    onlineStatus = "Connected, entering room…"
                    p.client.send(p.request)
                }
                "hosted" -> {
                    if (p.kind == "wifijoin") {
                        // We became alone in a brand-new room: nobody is hosting at that address.
                        onlineStatus = "No game is running at that address yet. Ask your friend to tap HOST ON WI-FI first."
                        cancelOnline()
                        return
                    }
                    pending = null
                    onlineBusy = false
                    startOnline(OnlineRoom(p.client, f.optString("code"), true, bots = p.bots, address = p.address))
                    return
                }
                "joined" -> {
                    pending = null
                    onlineBusy = false
                    val skin = Skins.byId(settings.selectedSkin)
                    val hello = Protocol.hello(
                        settings.playerName, skin.head, skin.tail, skin.glow, skin.rainbow, settings.tankLevel,
                        IntArray(Powers.all.size) { settings.powerLevel(Powers.all[it].id) },
                        Rebirth.startBoost(settings.rebirths),
                    )
                    startOnline(OnlineRoom(p.client, f.optString("code"), false, hello = hello))
                    return
                }
                "error" -> {
                    onlineStatus = f.optString("msg", "Error")
                    cancelOnline()
                    return
                }
                "_closed" -> {
                    onlineStatus = "Couldn't connect: ${f.optString("reason")}"
                    cancelOnline()
                    return
                }
            }
        }
    }

    private fun startOnline(room: OnlineRoom) {
        session?.close()
        audio.musicMode = MusicMode.GAME
        audio.play(Sfx.START)
        session = GameSession(this, false, room)
        screen = Screen.PLAYING
    }

    fun startGame(solo: Boolean) {
        session?.close()
        stopLan()
        settings.updateSoloMode(solo)
        audio.musicMode = MusicMode.GAME
        audio.play(Sfx.START)
        session = GameSession(this, solo)
        screen = Screen.PLAYING
    }

    /** The mini game being played (set by [playMini]). */
    var miniEngine by mutableStateOf<com.ncorti.kotlin.template.app.minigame.GridEngine?>(null)
        private set

    /** True while the mini game on screen is today's Daily Snake. */
    var miniDaily by mutableStateOf(false)
        private set

    /** The day number the current Daily Snake was started for. */
    var miniDailyDay = 0
        private set

    /** Starts a fresh round of a mini game. */
    fun playMini(mode: com.ncorti.kotlin.template.app.minigame.MiniMode) {
        miniDaily = false
        miniEngine = com.ncorti.kotlin.template.app.minigame.GridEngine(mode)
        screen = Screen.MINIPLAY
    }

    /** Starts today's Daily Snake: the same game and the same food spots for the whole day. */
    fun playDailyMini() {
        val day = com.ncorti.kotlin.template.app.minigame.Daily.dayNumber()
        miniDaily = true
        miniDailyDay = day
        miniEngine = com.ncorti.kotlin.template.app.minigame.GridEngine(
            com.ncorti.kotlin.template.app.minigame.Daily.modeFor(day),
            com.ncorti.kotlin.template.app.minigame.Daily.seedFor(day),
        )
        screen = Screen.MINIPLAY
    }

    /** Starts a Snake Race: offline only, a fresh map and course every time. */
    fun startRace() {
        session?.close()
        stopLan()
        audio.musicMode = MusicMode.GAME
        audio.play(Sfx.START)
        session = GameSession(this, false, null, raceRun = true)
        screen = Screen.PLAYING
    }

    fun toMenu() {
        session?.close()
        stopLan()
        audio.musicMode = MusicMode.MENU
        session = null
        screen = Screen.MENU
        settings.checkAchievements()
    }

    fun open(target: Screen) {
        // Catches achievements that came from things done outside a run (a mod, a skin, a setting).
        if (target == Screen.ACHIEVEMENTS || target == Screen.MENU) settings.checkAchievements()
        screen = target
    }

    /** Back button on the secondary screens. */
    /** Ends the launch intro (it finished or the player tapped to skip). */
    fun finishIntro() {
        IntroState.played = true
        if (screen == Screen.INTRO) screen = Screen.MENU
    }

    fun back() {
        if (screen != Screen.MENU && screen != Screen.PLAYING) screen = Screen.MENU
    }

    fun vibrate(ms: Long) {
        if (settings.vibration) haptics.buzz(ms)
    }

    fun setSound(v: Boolean) {
        settings.updateSound(v)
        audio.soundEnabled = v
    }

    fun setMusic(v: Boolean) {
        settings.updateMusic(v)
        audio.musicEnabled = v
    }

    /** App went to the background or lost focus: pause a running game. */
    fun onBackground() {
        audio.foreground = false
        session?.let { if (!it.over && !it.isOnline) it.paused = true }
    }

    fun onForeground() {
        audio.foreground = true
    }
}
