package com.ncorti.kotlin.template.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ncorti.kotlin.template.app.game.AchStats
import com.ncorti.kotlin.template.app.game.Achievement
import com.ncorti.kotlin.template.app.game.Achievements
import com.ncorti.kotlin.template.app.game.Cfg
import com.ncorti.kotlin.template.app.game.Race
import com.ncorti.kotlin.template.app.minigame.Daily
import com.ncorti.kotlin.template.app.minigame.MiniMode
import com.ncorti.kotlin.template.app.game.SpinResult
import com.ncorti.kotlin.template.app.game.Wheel
import com.ncorti.kotlin.template.app.game.Challenge
import com.ncorti.kotlin.template.app.game.KillFx
import com.ncorti.kotlin.template.app.game.KillFxs
import com.ncorti.kotlin.template.app.game.PowerBar
import com.ncorti.kotlin.template.app.game.Skin
import com.ncorti.kotlin.template.app.mod.ModStore
import com.ncorti.kotlin.template.app.game.SkinLab
import com.ncorti.kotlin.template.app.game.Challenges
import com.ncorti.kotlin.template.app.game.Codes
import com.ncorti.kotlin.template.app.game.Quest
import com.ncorti.kotlin.template.app.game.Quests
import com.ncorti.kotlin.template.app.game.Rebirth
import com.ncorti.kotlin.template.app.game.RunStats
import com.ncorti.kotlin.template.app.game.Power
import com.ncorti.kotlin.template.app.game.Powers
import com.ncorti.kotlin.template.app.game.Skins

/** Everything the game stores locally (SharedPreferences). No accounts, no network. */
class Settings(context: Context) {
    private val sp = context.getSharedPreferences("infinity_snake", Context.MODE_PRIVATE)

    var highScore by mutableIntStateOf(sp.getInt("high_score", 0))
        private set
    /** Best (lowest) arena rank ever reached; 0 means none yet. */
    var bestRank by mutableIntStateOf(sp.getInt("best_rank", 0))
        private set
    var coins by mutableIntStateOf(sp.getInt("coins", 0))
        private set
    var gamesPlayed by mutableIntStateOf(sp.getInt("games", 0))
        private set
    /** How many times you have been reborn (see [Rebirth]). */
    var rebirths by mutableIntStateOf(sp.getInt("rebirths", 0))
        private set

    /** Imported mods (see [ModStore]). Created first so mod skins, powers and codes exist before anything reads them. */
    val mods = ModStore(java.io.File(context.applicationContext.filesDir, "mods"), sp)

    /** The selected mod game mode id, or "" for the built-in modes. */
    var modModeId by mutableStateOf(sp.getString("mod_mode", "") ?: "")
        private set
    fun updateModMode(id: String) { modModeId = id; sp.edit().putString("mod_mode", id).apply() }

    var selectedSkin by mutableIntStateOf(sp.getInt("skin", 0))
        private set
    var unlocked by mutableStateOf(parseSet(sp.getString("unlocked", "0,1")))
        private set

    /** Skins made in the Skin Lab. */
    var customSkins by mutableStateOf(loadCustomSkins().also { Skins.custom = it })
        private set

    /** Skin Lab may ask the free online AI for a design (sends the typed words to the internet). */
    var aiSkins by mutableStateOf(sp.getBoolean("ai_skins", false))
        private set
    fun updateAiSkins(v: Boolean) { aiSkins = v; sp.edit().putBoolean("ai_skins", v).apply() }

    /** Owned kill animations and the equipped one (0 = the free Pop). */
    var killFxOwned by mutableStateOf(parseSet(sp.getString("killfx_owned", "0"), addDefaults = false) + 0)
        private set
    var killFxSelected by mutableIntStateOf(sp.getInt("killfx", 0))
        private set

    /** Permanent power levels by id (0 = locked). */
    var powers by mutableStateOf(Powers.all.associate { it.id to sp.getInt("plevel_${it.id}", 0) })
        private set
    /** Permanent boost-tank upgrade level, 0..Powers.TANK_MAX. */
    var tankLevel by mutableIntStateOf(sp.getInt("tank", 0))
        private set

    var playerName by mutableStateOf(sp.getString("name", null) ?: "Player${100 + (System.nanoTime() % 900).toInt().let { if (it < 0) -it else it }}")
        private set
    /** Menu mode toggle: false = Arena (with bots), true = Solo. */
    /** One of GameMode (Classic, Bomb Rain, ...). */
    var gameMode by mutableStateOf(sp.getInt("game_mode", 0).coerceIn(0, 3))
        private set
    /** Tilted 3D camera instead of the flat top-down view. */
    var cinematicIntro by mutableStateOf(sp.getBoolean("cinematic_intro", true))
    fun updateCinematicIntro(v: Boolean) { cinematicIntro = v; sp.edit().putBoolean("cinematic_intro", v).apply() }
    var view3d by mutableStateOf(sp.getBoolean("view3d", false))
        private set
    var arenaSize by mutableStateOf(sp.getInt("arena_size", 1).coerceIn(0, Cfg.ARENA_SIZES.size - 1))
    fun updateArenaSize(v: Int) { arenaSize = v.coerceIn(0, Cfg.ARENA_SIZES.size - 1); sp.edit().putInt("arena_size", arenaSize).apply() }
    fun updateGameMode(v: Int) {
        gameMode = v.coerceIn(0, 3)
        modModeId = ""
        sp.edit().putInt("game_mode", gameMode).putString("mod_mode", "").apply()
    }
    fun updateView3d(v: Boolean) { view3d = v; sp.edit().putBoolean("view3d", v).apply() }

    var soloMode by mutableStateOf(sp.getBoolean("solo_mode", false))
        private set
    var challengeDone by mutableStateOf(parseSet(sp.getString("ch_done", ""), addDefaults = false))
        private set
    var challengeBest by mutableStateOf(Challenges.all.associate { it.id to sp.getInt("ch_best_${it.id}", 0) })
        private set
    /** Day number (UTC days since 1970) of the last daily reward claim; -1 = never. */
    var dailyDay by mutableIntStateOf(sp.getInt("daily_day", -1))
        private set

    var sound by mutableStateOf(sp.getBoolean("sound", true))
        private set
    var music by mutableStateOf(sp.getBoolean("music", true))
        private set
    var vibration by mutableStateOf(sp.getBoolean("vibration", true))
        private set
    var walls by mutableStateOf(sp.getBoolean("walls", true))
        private set
    var sensitivity by mutableFloatStateOf(sp.getFloat("sensitivity", 1f))
        private set
    /** 0 = low, 1 = medium, 2 = high. */
    var quality by mutableIntStateOf(sp.getInt("quality", 1))
        private set
    /** 0 = on-screen joystick (default), 1 = touch and drag. */
    var controlMode by mutableIntStateOf(sp.getInt("control", 0))

    /** Address of the relay server used for online rooms (empty until the player enters one). */
    var serverUrl by mutableStateOf(sp.getString("server", "") ?: "")

    /** Last Wi-Fi host address typed when joining a friend on the same network. */
    var lanHost by mutableStateOf(sp.getString("lan", "") ?: "")
        private set

    fun updateName(v: String) {
        val clean = v.trim().take(12)
        if (clean.isEmpty()) return
        playerName = clean
        sp.edit().putString("name", clean).apply()
    }

    fun updateSoloMode(v: Boolean) { soloMode = v; sp.edit().putBoolean("solo_mode", v).apply() }

    fun today(): Int = (System.currentTimeMillis() / 86_400_000L).toInt()
    fun canClaimDaily(): Boolean = dailyDay != today()

    /** Claims the once-a-day coin reward. Returns the coins granted, or 0 if already claimed today. */
    fun claimDaily(): Int {
        if (!canClaimDaily()) return 0
        dailyDay = today()
        coins += DAILY_COINS
        sp.edit().putInt("daily_day", dailyDay).putInt("coins", coins).apply()
        addStat("daily", 1)
        checkAchievements()
        return DAILY_COINS
    }

    /** Applies a finished run to the challenges; returns the ones completed by it (rewards are granted). */
    fun applyChallenges(score: Int, kills: Int, rank: Int, solo: Boolean): List<Challenge> {
        val done = ArrayList<Challenge>()
        val best = challengeBest.toMutableMap()
        val ed = sp.edit()
        for (c in Challenges.all) {
            if (c.id in challengeDone) continue
            val p = Challenges.progress(c.id, score, kills, rank, solo)
            if (p > (best[c.id] ?: 0)) {
                best[c.id] = minOf(p, c.goal)
                ed.putInt("ch_best_${c.id}", best[c.id]!!)
            }
            if (p >= c.goal) {
                done.add(c)
                challengeDone = challengeDone + c.id
                coins += c.rewardCoins
                c.rewardSkin?.let { unlocked = unlocked + it }
            }
        }
        challengeBest = best
        ed.putString("ch_done", challengeDone.joinToString(","))
            .putInt("coins", coins)
            .putString("unlocked", unlocked.joinToString(","))
            .apply()
        return done
    }

    fun updateSound(v: Boolean) { sound = v; sp.edit().putBoolean("sound", v).apply() }
    fun updateMusic(v: Boolean) { music = v; sp.edit().putBoolean("music", v).apply() }
    fun updateVibration(v: Boolean) { vibration = v; sp.edit().putBoolean("vibration", v).apply() }
    fun updateWalls(v: Boolean) { walls = v; sp.edit().putBoolean("walls", v).apply() }
    fun updateSensitivity(v: Float) { sensitivity = v; sp.edit().putFloat("sensitivity", v).apply() }
    fun updateQuality(v: Int) { quality = v; sp.edit().putInt("quality", v).apply() }

    /** How power buttons look in a match (see [PowerBar]). */
    var powerStyle by mutableIntStateOf(sp.getInt("power_style", PowerBar.CLASSIC).coerceIn(0, PowerBar.styleNames.size - 1))
        private set
    fun updatePowerStyle(v: Int) { powerStyle = v.coerceIn(0, PowerBar.styleNames.size - 1); sp.edit().putInt("power_style", powerStyle).apply() }

    /** Power ids chosen for the Loadout style, oldest pick first. */
    var loadout by mutableStateOf((sp.getString("loadout", "") ?: "").split(",").filter { it.isNotEmpty() })
        private set
    fun toggleLoadout(id: String) {
        loadout = PowerBar.toggle(loadout, id)
        sp.edit().putString("loadout", loadout.joinToString(",")).apply()
    }
    fun updateLanHost(v: String) { lanHost = v.trim(); sp.edit().putString("lan", lanHost).apply() }
    fun updateServerUrl(v: String) { serverUrl = v.trim(); sp.edit().putString("server", serverUrl).apply() }
    fun updateControlMode(v: Int) { controlMode = v; sp.edit().putInt("control", v).apply() }

    fun selectSkin(id: Int) {
        if (id in unlocked) {
            selectedSkin = id
            sp.edit().putInt("skin", id).apply()
        }
    }

    /** Spends coins to unlock a skin. Returns false if it is already owned or unaffordable. */
    fun unlockSkin(id: Int): Boolean {
        val skin = Skins.byId(id)
        if (id in unlocked || coins < skin.cost) return false
        coins -= skin.cost
        unlocked = unlocked + id
        sp.edit()
            .putInt("coins", coins)
            .putString("unlocked", unlocked.joinToString(","))
            .apply()
        return true
    }

    // ---------------------------------------------------------------- skin lab

    private fun loadCustomSkins(): List<Skin> {
        val raw = sp.getString("custom_skins", "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return try {
            val a = org.json.JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Skin(o.getInt("id"), o.getString("name"), 0, o.getInt("head"), o.getInt("tail"), o.getBoolean("glow"), o.getBoolean("rainbow"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveCustomSkins() {
        val a = org.json.JSONArray()
        for (k in customSkins) {
            a.put(
                org.json.JSONObject().put("id", k.id).put("name", k.name).put("head", k.head).put("tail", k.tail)
                    .put("glow", k.glow).put("rainbow", k.rainbow),
            )
        }
        sp.edit().putString("custom_skins", a.toString()).apply()
        Skins.custom = customSkins
    }

    /** Buys a Skin Lab creation for [SkinLab.COST] coins and equips it. False if unaffordable or the slots are full. */
    fun createCustomSkin(look: SkinLab.Look): Boolean {
        if (coins < SkinLab.COST || customSkins.size >= SkinLab.MAX_CUSTOM) return false
        val id = maxOf(SkinLab.FIRST_ID, (customSkins.maxOfOrNull { it.id } ?: 0) + 1)
        coins -= SkinLab.COST
        customSkins = customSkins + Skin(id, look.name, 0, look.head, look.tail, look.glow, look.rainbow)
        unlocked = unlocked + id
        selectedSkin = id
        sp.edit()
            .putInt("coins", coins)
            .putString("unlocked", unlocked.joinToString(","))
            .putInt("skin", id)
            .apply()
        saveCustomSkins()
        return true
    }

    /** Removes a Skin Lab creation (no refund) to free a slot. */
    fun deleteCustomSkin(id: Int) {
        if (customSkins.none { it.id == id }) return
        customSkins = customSkins.filter { it.id != id }
        unlocked = unlocked - id
        if (selectedSkin == id) selectedSkin = 0
        sp.edit().putString("unlocked", unlocked.joinToString(",")).putInt("skin", selectedSkin).apply()
        saveCustomSkins()
    }

    // ---------------------------------------------------------------- kill animations

    val killFx: KillFx get() = KillFxs.byId(killFxSelected)

    fun buyKillFx(id: Int): Boolean {
        val fx = KillFxs.byId(id)
        if (id in killFxOwned || coins < fx.cost) return false
        coins -= fx.cost
        killFxOwned = killFxOwned + id
        sp.edit().putInt("coins", coins).putString("killfx_owned", killFxOwned.joinToString(",")).apply()
        selectKillFx(id)
        return true
    }

    fun selectKillFx(id: Int) {
        if (id !in killFxOwned) return
        killFxSelected = id
        sp.edit().putInt("killfx", id).apply()
    }

    /** Level of a permanent power: 0 = locked, 1..Powers.MAX_LEVEL. */
    fun powerLevel(id: String): Int = powers[id] ?: sp.getInt("plevel_$id", 0)

    /** Unlocks the power (level 0 -> 1) or upgrades it one level. False if maxed or unaffordable. */
    fun upgradePower(p: Power): Boolean {
        val level = powerLevel(p.id)
        if (level >= Powers.MAX_LEVEL) return false
        val cost = p.costFor(level)
        if (coins < cost) return false
        coins -= cost
        powers = powers + (p.id to level + 1)
        sp.edit().putInt("coins", coins).putInt("plevel_${p.id}", level + 1).apply()
        return true
    }

    fun upgradeTank(): Boolean {
        if (tankLevel >= Powers.TANK_MAX) return false
        val cost = Powers.tankCost(tankLevel)
        if (coins < cost) return false
        coins -= cost
        tankLevel += 1
        sp.edit().putInt("coins", coins).putInt("tank", tankLevel).apply()
        return true
    }

    /** Records a finished run: high score, best rank (arena only), games and earned coins. */
    fun recordRun(score: Int, rank: Int, solo: Boolean, kills: Int = 0, bonusCoins: Int = 0): Int {
        val mult = Rebirth.coinMultiplier(rebirths) + killFx.coinPercent / 100f
        val earned = ((score / 4 + kills * 5 + bonusCoins) * mult).toInt()
        highScore = maxOf(highScore, score)
        if (!solo && (bestRank == 0 || rank < bestRank)) bestRank = rank
        coins += earned
        gamesPlayed += 1
        sp.edit()
            .putInt("high_score", highScore)
            .putInt("best_rank", bestRank)
            .putInt("coins", coins)
            .putInt("games", gamesPlayed)
            .apply()
        return earned
    }


    // ---------------------------------------------------------------- stats and achievements

    private fun stat(key: String): Int = sp.getInt("st_$key", 0)
    private fun setStat(key: String, v: Int) { sp.edit().putInt("st_$key", v).apply() }
    private fun addStat(key: String, d: Int) = setStat(key, stat(key) + d)
    private fun bestStat(key: String, v: Int) { if (v > stat(key)) setStat(key, v) }

    /** Ids of the achievements earned so far. */
    var achUnlocked by mutableStateOf((sp.getString("ach", "") ?: "").split(",").filter { it.isNotEmpty() }.toSet())
        private set

    /** Newly earned achievements waiting to be announced (the toast takes them one at a time). */
    val achToasts = androidx.compose.runtime.mutableStateListOf<Achievement>()

    fun achStats(): AchStats = AchStats(
        games = gamesPlayed,
        highScore = highScore,
        bestRank = bestRank,
        totalKills = stat("kills"),
        totalFood = stat("food"),
        totalPowers = stat("powers"),
        totalSeconds = stat("seconds"),
        bestKills = stat("best_kills"),
        bestFood = stat("best_food"),
        bestSeconds = stat("best_seconds"),
        bestPowers = stat("best_powers"),
        onlineGames = stat("online"),
        nightRuns = stat("night"),
        earlyRuns = stat("early"),
        peakCoins = maxOf(stat("peak"), coins),
        skinsOwned = unlocked.size,
        powersUnlocked = Powers.all.count { powerLevel(it.id) >= 1 },
        powersMaxed = Powers.all.count { powerLevel(it.id) >= Powers.MAX_LEVEL },
        fxOwned = killFxOwned.size,
        tankLevel = tankLevel,
        rebirths = rebirths,
        dailyClaims = stat("daily"),
        questsClaimed = stat("quests"),
        modsInstalled = mods.mods.size,
        customSkins = customSkins.size,
        customPowerStyle = powerStyle != 0,
        spins = stat("spins"),
        jackpots = stat("jackpots"),
        wheelPrizes = stat("prizes"),
        racesPlayed = stat("races"),
        raceWins = stat("race_wins"),
        racePodiums = stat("race_podiums"),
        bestRaceTenths = stat("race_best"),
        bestRaceStreak = stat("race_streak_best"),
        raceThemesWon = Integer.bitCount(stat("race_themes")),
        miniPlays = stat("mini_plays"),
        miniTried = Integer.bitCount(stat("mini_mask")),
        miniWins = stat("mini_wins"),
        classicBest = miniBest("classic"),
        mazeClears = stat("mg_wins_maze"),
        tronWins = stat("mg_wins_tron"),
        duelWins = stat("mg_wins_duel"),
        dailyPlays = stat("mg_daily_plays"),
        bestDailyStreak = stat("mg_daily_streak_best"),
        timedBest = miniBest("timed"),
        portalBest = miniBest("portal"),
        mirrorBest = miniBest("mirror"),
        unlocked = achUnlocked.size,
    )

    /**
     * Awards every achievement whose rule now holds. Rare ones also pay free wheel spins (never
     * coins, so nothing else you own changes). Returns the newly earned ones.
     */
    fun checkAchievements(): List<Achievement> {
        if (coins > stat("peak")) setStat("peak", coins)
        val fresh = ArrayList<Achievement>()
        var changed = true
        while (changed) {
            changed = false
            val stats = achStats()
            for (a in Achievements.all) {
                if (a.id in achUnlocked || !a.check(stats)) continue
                achUnlocked = achUnlocked + a.id
                fresh.add(a)
                if (a.spinReward > 0) bonusSpins += a.spinReward
                changed = true
            }
        }
        if (fresh.isNotEmpty()) {
            sp.edit().putString("ach", achUnlocked.joinToString(",")).putInt("spins_bonus", bonusSpins).apply()
            // After an update a lot can unlock at once: announce only the three rarest.
            achToasts.addAll(fresh.sortedBy { it.percent }.take(3))
        }
        return fresh
    }

    /** Adds a finished arena run to the lifetime totals and awards achievements. */
    fun recordAchievementRun(run: RunStats, solo: Boolean) {
        addStat("kills", run.kills)
        addStat("food", run.food)
        addStat("powers", run.powers)
        addStat("seconds", run.seconds)
        bestStat("best_kills", run.kills)
        bestStat("best_food", run.food)
        bestStat("best_seconds", run.seconds)
        bestStat("best_powers", run.powers)
        if (run.online) addStat("online", 1)
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        if (hour in 0..3) addStat("night", 1)
        if (hour in 5..6) addStat("early", 1)
        checkAchievements()
    }

    // ---------------------------------------------------------------- spin the wheel

    /** Spins you own (bought, won in races, or earned from achievements), on top of the free daily ones. */
    var bonusSpins by mutableIntStateOf(sp.getInt("spins_bonus", 0))
        private set
    private var wheelDay by mutableIntStateOf(sp.getInt("wheel_day", -1))
    private var wheelUsed by mutableIntStateOf(sp.getInt("wheel_used", 0))

    /** Free spins left today; they come back every day. */
    fun freeSpinsLeft(): Int =
        if (wheelDay != today()) Wheel.DAILY_FREE else (Wheel.DAILY_FREE - wheelUsed).coerceAtLeast(0)

    fun spinsAvailable(): Int = freeSpinsLeft() + bonusSpins

    /** Buys one spin for [Wheel.BUY_COST] coins. False if you can't afford it. */
    fun buySpin(): Boolean {
        if (coins < Wheel.BUY_COST) return false
        coins -= Wheel.BUY_COST
        bonusSpins += 1
        sp.edit().putInt("coins", coins).putInt("spins_bonus", bonusSpins).apply()
        return true
    }

    fun grantSpins(n: Int) {
        if (n <= 0) return
        bonusSpins += n
        sp.edit().putInt("spins_bonus", bonusSpins).apply()
    }

    /**
     * Uses one spin (the free daily ones first) and gives the prize right away; the wheel on screen
     * only animates toward the slice returned. Null if you have no spins left.
     */
    fun spinWheel(rnd: kotlin.random.Random): SpinResult? {
        if (spinsAvailable() <= 0) return null
        if (freeSpinsLeft() > 0) {
            if (wheelDay != today()) {
                wheelDay = today()
                wheelUsed = 0
            }
            wheelUsed += 1
        } else {
            bonusSpins -= 1
        }
        val idx = Wheel.pick(rnd)
        val seg = Wheel.segments[idx]
        var prize = false
        fun coinsText(n: Int): String { coins += n; return "+$n coins" }
        val text = when (seg.kind) {
            Wheel.Kind.COINS -> coinsText(seg.amount)
            Wheel.Kind.SPIN -> { bonusSpins += seg.amount; "+${seg.amount} free spin" }
            Wheel.Kind.SKIN -> {
                val locked = Skins.all.filter { it.cost > 0 && it.id !in unlocked }
                if (locked.isEmpty()) {
                    coinsText(Wheel.FALLBACK_COINS) + " (you own every skin)"
                } else {
                    val skin = locked[rnd.nextInt(locked.size)]
                    unlocked = unlocked + skin.id
                    sp.edit().putString("unlocked", unlocked.joinToString(",")).apply()
                    prize = true
                    "Skin unlocked: ${skin.name}"
                }
            }
            Wheel.Kind.POWER -> {
                val open = Powers.all.filter { powerLevel(it.id) < Powers.MAX_LEVEL }
                if (open.isEmpty()) {
                    coinsText(Wheel.FALLBACK_COINS) + " (every power is maxed)"
                } else {
                    val p = open[rnd.nextInt(open.size)]
                    val level = powerLevel(p.id) + 1
                    powers = powers + (p.id to level)
                    sp.edit().putInt("plevel_${p.id}", level).apply()
                    prize = true
                    if (level == 1) "Power unlocked: ${p.name}" else "${p.name} upgraded to level $level"
                }
            }
            Wheel.Kind.FX -> {
                val locked = KillFxs.all.filter { it.cost > 0 && it.id !in killFxOwned }
                if (locked.isEmpty()) {
                    coinsText(Wheel.FALLBACK_COINS) + " (you own every animation)"
                } else {
                    val fx = locked[rnd.nextInt(locked.size)]
                    killFxOwned = killFxOwned + fx.id
                    sp.edit().putString("killfx_owned", killFxOwned.joinToString(",")).apply()
                    prize = true
                    "Kill animation unlocked: ${fx.name}"
                }
            }
        }
        sp.edit()
            .putInt("coins", coins)
            .putInt("spins_bonus", bonusSpins)
            .putInt("wheel_day", wheelDay)
            .putInt("wheel_used", wheelUsed)
            .apply()
        addStat("spins", 1)
        if (idx == Wheel.JACKPOT_INDEX) addStat("jackpots", 1)
        if (prize) addStat("prizes", 1)
        checkAchievements()
        return SpinResult(idx, text)
    }

    // ---------------------------------------------------------------- mini games

    /** Goes up each time a mini game result is saved, so the list screen refreshes its bests. */
    var miniVersion by mutableIntStateOf(0)
        private set

    fun miniBest(id: String): Int = sp.getInt("mg_best_$id", 0)
    fun miniPlays(id: String): Int = stat("mg_plays_$id")

    /** Saves a finished mini game. Returns true if [score] is a new best for that game. */
    fun recordMini(mode: MiniMode, score: Int, won: Boolean): Boolean {
        val newBest = score > miniBest(mode.id)
        if (newBest) sp.edit().putInt("mg_best_${mode.id}", score).apply()
        addStat("mini_plays", 1)
        addStat("mg_plays_${mode.id}", 1)
        setStat("mini_mask", stat("mini_mask") or (1 shl mode.ordinal))
        if (won) {
            addStat("mini_wins", 1)
            addStat("mg_wins_${mode.id}", 1)
        }
        miniVersion += 1
        checkAchievements()
        return newBest
    }

    // ---------------------------------------------------------------- daily snake

    /** Best score in today's Daily Snake (0 if not played today). */
    fun dailyMiniBest(day: Int): Int = if (sp.getInt("mg_daily_day", -1) == day) sp.getInt("mg_daily_best", 0) else 0

    /** Days in a row you have played the Daily Snake, as of [day] (0 if the streak is broken). */
    fun dailyMiniStreak(day: Int): Int = Daily.liveStreak(sp.getInt("mg_daily_last", -100), sp.getInt("mg_daily_streak", 0), day)

    /** Saves a finished Daily Snake. Returns true if it is today's best. Call [recordMini] as well for the normal best. */
    fun recordDailyMini(day: Int, score: Int): Boolean {
        val newBest = score > dailyMiniBest(day)
        val streak = Daily.streakAfterPlaying(sp.getInt("mg_daily_last", -100), sp.getInt("mg_daily_streak", 0), day)
        val e = sp.edit().putInt("mg_daily_last", day).putInt("mg_daily_streak", streak)
        if (newBest) e.putInt("mg_daily_day", day).putInt("mg_daily_best", score)
        e.apply()
        addStat("mg_daily_plays", 1)
        if (streak > stat("mg_daily_streak_best")) setStat("mg_daily_streak_best", streak)
        miniVersion += 1
        checkAchievements()
        return newBest
    }

    // ---------------------------------------------------------------- snake race

    /**
     * Records a finished Snake Race: coins for the place (with your usual coin bonuses), and a free
     * wheel spin for winning. Returns the coins earned.
     */
    fun recordRace(place: Int, seconds: Float, theme: Int): Int {
        val mult = Rebirth.coinMultiplier(rebirths) + killFx.coinPercent / 100f
        val earned = (Race.coinsFor(place) * mult).toInt()
        coins += earned
        sp.edit().putInt("coins", coins).apply()
        addStat("races", 1)
        if (place <= 3) addStat("race_podiums", 1)
        if (place == 1) {
            addStat("race_wins", 1)
            val streak = stat("race_streak") + 1
            setStat("race_streak", streak)
            bestStat("race_streak_best", streak)
            val tenths = (seconds * 10f).toInt().coerceAtLeast(1)
            val best = stat("race_best")
            if (best == 0 || tenths < best) setStat("race_best", tenths)
            setStat("race_themes", stat("race_themes") or (1 shl theme.coerceIn(0, 30)))
            grantSpins(Wheel.RACE_WIN_SPINS)
        } else {
            setStat("race_streak", 0)
        }
        checkAchievements()
        return earned
    }


    // ---------------------------------------------------------------- backup and restore

    /**
     * Everything saved on this phone as one line of text, so progress can be kept across a reinstall
     * or moved to another phone. Paste it into Restore on the new install.
     */
    fun exportBackup(): String {
        val o = org.json.JSONObject()
        for ((k, v) in sp.all) {
            val entry = org.json.JSONArray()
            when (v) {
                is Int -> entry.put("i").put(v)
                is Long -> entry.put("l").put(v)
                is Float -> entry.put("f").put(v.toDouble())
                is Boolean -> entry.put("b").put(v)
                is String -> entry.put("s").put(v)
                else -> continue
            }
            o.put(k, entry)
        }
        val bytes = o.toString().toByteArray(Charsets.UTF_8)
        return BACKUP_PREFIX + android.util.Base64.encodeToString(bytes, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP)
    }

    /** Replaces everything saved with the backup. False (and nothing changed) if the text isn't a backup. */
    fun importBackup(code: String): Boolean {
        val text = code.trim().filter { !it.isWhitespace() }
        if (!text.startsWith(BACKUP_PREFIX)) return false
        val o = try {
            val raw = android.util.Base64.decode(text.removePrefix(BACKUP_PREFIX), android.util.Base64.URL_SAFE)
            org.json.JSONObject(String(raw, Charsets.UTF_8))
        } catch (e: Exception) {
            return false
        }
        val ed = sp.edit().clear()
        for (k in o.keys()) {
            val e = o.optJSONArray(k) ?: return false
            when (e.optString(0)) {
                "i" -> ed.putInt(k, e.getInt(1))
                "l" -> ed.putLong(k, e.getLong(1))
                "f" -> ed.putFloat(k, e.getDouble(1).toFloat())
                "b" -> ed.putBoolean(k, e.getBoolean(1))
                "s" -> ed.putString(k, e.getString(1))
                else -> return false
            }
        }
        return ed.commit()
    }

    // ---------------------------------------------------------------- rebirth

    fun rebirthCost(): Int? = Rebirth.cost(rebirths)
    fun canRebirth(): Boolean = rebirthCost()?.let { coins >= it } ?: false

    /**
     * Starts over: you lose ALL coins and every skin except the two free ones, and gain the next
     * rebirth's bonuses. Powers, upgrades, scores and quests are kept. False if you can't afford it.
     */
    fun rebirth(): Boolean {
        if (!canRebirth()) return false
        coins = 0
        unlocked = setOf(0, 1) + customSkins.map { it.id }
        selectedSkin = 0
        rebirths += 1
        sp.edit()
            .putInt("coins", 0)
            .putString("unlocked", unlocked.joinToString(","))
            .putInt("skin", 0)
            .putInt("rebirths", rebirths)
            .apply()
        return true
    }

    fun devSetRebirths(n: Int) {
        rebirths = n.coerceIn(0, Rebirth.MAX)
        sp.edit().putInt("rebirths", rebirths).apply()
    }

    // ---------------------------------------------------------------- daily quests

    /** Day number the saved quest progress belongs to. */
    private var questDay by mutableIntStateOf(sp.getInt("quest_day", -1))
    private var questProgress by mutableStateOf(parseMap(sp.getString("quest_prog", "")))
    private var questClaimed by mutableStateOf(parseSet(sp.getString("quest_claimed", ""), addDefaults = false))
    private var questBonusTaken by mutableStateOf(sp.getBoolean("quest_bonus", false))

    fun dailyQuests(): List<Quest> = Quests.forDay(today())

    private fun rollQuestDay() {
        if (questDay == today()) return
        questDay = today()
        questProgress = emptyMap()
        questClaimed = emptySet()
        questBonusTaken = false
        saveQuests()
    }

    private fun saveQuests() {
        sp.edit()
            .putInt("quest_day", questDay)
            .putString("quest_prog", questProgress.entries.joinToString(",") { "${it.key}:${it.value}" })
            .putString("quest_claimed", questClaimed.joinToString(","))
            .putBoolean("quest_bonus", questBonusTaken)
            .apply()
    }

    fun questProgressOf(q: Quest): Int = if (questDay == today()) questProgress[q.id] ?: 0 else 0
    fun questDone(q: Quest): Boolean = questProgressOf(q) >= q.goal
    fun questClaimed(q: Quest): Boolean = questDay == today() && q.id in questClaimed
    fun questsClaimable(): Int = dailyQuests().count { questDone(it) && !questClaimed(it) }
    fun allQuestsClaimed(): Boolean = dailyQuests().all { questClaimed(it) }
    fun bonusTaken(): Boolean = questDay == today() && questBonusTaken

    /** Adds a finished run to today's quests. */
    fun recordQuests(run: RunStats) {
        rollQuestDay()
        val map = questProgress.toMutableMap()
        for (q in dailyQuests()) map[q.id] = q.after(map[q.id] ?: 0, run)
        questProgress = map
        saveQuests()
    }

    /** Pays out a finished quest. Returns the coins granted (0 if not done or already claimed). */
    fun claimQuest(q: Quest): Int {
        rollQuestDay()
        if (!questDone(q) || q.id in questClaimed) return 0
        questClaimed = questClaimed + q.id
        coins += q.reward
        var granted = q.reward
        if (!questBonusTaken && dailyQuests().all { it.id in questClaimed }) {
            questBonusTaken = true
            coins += Quests.ALL_DONE_BONUS
            granted += Quests.ALL_DONE_BONUS
        }
        sp.edit().putInt("coins", coins).apply()
        saveQuests()
        addStat("quests", 1)
        checkAchievements()
        return granted
    }

    // ---------------------------------------------------------------- redeem codes

    var redeemedNames by mutableStateOf((sp.getString("redeemed_codes", "") ?: "").split(",").filter { it.isNotEmpty() }.toSet())
        private set

    sealed class Redeem {
        class Ok(val text: String) : Redeem()
        object Used : Redeem()
        object Invalid : Redeem()
        object Secret : Redeem()
    }

    fun redeem(raw: String): Redeem {
        if (Codes.isSecret(raw)) {
            devUnlock()
            return Redeem.Secret
        }
        val code = Codes.normalize(raw)
        val reward = Codes.find(raw) ?: return Redeem.Invalid
        if (code in redeemedNames) return Redeem.Used
        redeemedNames = redeemedNames + code
        coins += reward.coins
        reward.skin?.let { unlocked = unlocked + it }
        reward.power?.let { id ->
            if (powerLevel(id) == 0) {
                powers = powers + (id to 1)
                sp.edit().putInt("plevel_$id", 1).apply()
            }
        }
        sp.edit()
            .putString("redeemed_codes", redeemedNames.joinToString(","))
            .putInt("coins", coins)
            .putString("unlocked", unlocked.joinToString(","))
            .apply()
        return Redeem.Ok(reward.text)
    }

    // ---------------------------------------------------------------- tester menu

    /** Tester options. Only the tester menu can turn these on. */
    var devNoCooldown by mutableStateOf(sp.getBoolean("dev_nocd", false))
        private set
    var devGod by mutableStateOf(sp.getBoolean("dev_god", false))
        private set
    var devBigStart by mutableStateOf(sp.getBoolean("dev_big", false))
        private set

    /** True once the tester code was entered: the floating mod-menu button may be shown. */
    var devUnlocked by mutableStateOf(sp.getBoolean("dev_unlocked", false))
        private set
    /** Whether the floating button is currently on screen. */
    var devButton by mutableStateOf(sp.getBoolean("dev_button", false))
        private set
    /** Saved position of the floating button in pixels (-1 = not placed yet). */
    var devX by mutableFloatStateOf(sp.getFloat("dev_x", -1f))
        private set
    var devY by mutableFloatStateOf(sp.getFloat("dev_y", -1f))
        private set

    fun devUnlock() {
        devUnlocked = true
        devButton = true
        sp.edit().putBoolean("dev_unlocked", true).putBoolean("dev_button", true).apply()
    }

    fun devSetButton(v: Boolean) { devButton = v; sp.edit().putBoolean("dev_button", v).apply() }

    fun devSetPos(x: Float, y: Float) {
        devX = x
        devY = y
        sp.edit().putFloat("dev_x", x).putFloat("dev_y", y).apply()
    }

    fun devSetNoCooldown(v: Boolean) { devNoCooldown = v; sp.edit().putBoolean("dev_nocd", v).apply() }
    fun devSetGod(v: Boolean) { devGod = v; sp.edit().putBoolean("dev_god", v).apply() }
    fun devSetBigStart(v: Boolean) { devBigStart = v; sp.edit().putBoolean("dev_big", v).apply() }

    fun devAddCoins(n: Int) {
        coins = (coins + n).coerceAtLeast(0)
        sp.edit().putInt("coins", coins).apply()
    }

    fun devSetCoins(n: Int) {
        coins = n.coerceAtLeast(0)
        sp.edit().putInt("coins", coins).apply()
    }

    fun devUnlockAllSkins() {
        unlocked = Skins.all.map { it.id }.toSet()
        sp.edit().putString("unlocked", unlocked.joinToString(",")).apply()
    }

    fun devLockSkins() {
        unlocked = setOf(0, 1)
        selectedSkin = 0
        sp.edit().putString("unlocked", "0,1").putInt("skin", 0).apply()
    }

    fun devSetAllPowers(level: Int) {
        powers = Powers.all.associate { it.id to level.coerceIn(0, Powers.MAX_LEVEL) }
        tankLevel = if (level > 0) Powers.TANK_MAX else 0
        val ed = sp.edit().putInt("tank", tankLevel)
        for ((id, l) in powers) ed.putInt("plevel_$id", l)
        ed.apply()
    }

    /** Makes today's quests brand new and unclaimed, or finishes them all. */
    fun devQuests(complete: Boolean) {
        questDay = today()
        questClaimed = emptySet()
        questBonusTaken = false
        questProgress = if (complete) dailyQuests().associate { it.id to it.goal } else emptyMap()
        saveQuests()
    }

    fun devResetDailyReward() {
        dailyDay = -1
        sp.edit().putInt("daily_day", -1).apply()
    }

    fun devResetCodes() {
        redeemedNames = emptySet()
        sp.edit().putString("redeemed_codes", "").apply()
    }

    fun devResetChallenges() {
        challengeDone = emptySet()
        challengeBest = Challenges.all.associate { it.id to 0 }
        val ed = sp.edit().putString("ch_done", "")
        for (c in Challenges.all) ed.putInt("ch_best_${c.id}", 0)
        ed.apply()
    }

    fun devSetHighScore(n: Int) {
        highScore = n.coerceAtLeast(0)
        sp.edit().putInt("high_score", highScore).apply()
    }

    private fun parseMap(csv: String?): Map<Int, Int> =
        csv.orEmpty().split(",").mapNotNull {
            val p = it.split(":")
            val k = p.getOrNull(0)?.toIntOrNull()
            val v = p.getOrNull(1)?.toIntOrNull()
            if (k != null && v != null) k to v else null
        }.toMap()

    private fun parseSet(csv: String?, addDefaults: Boolean = true): Set<Int> {
        val set = csv.orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.toMutableSet()
        if (addDefaults) {
            set.add(0)
            set.add(1)
        }
        return set
    }

    companion object {
        const val DAILY_COINS = 25
        const val BACKUP_PREFIX = "IS1-"
    }
}
