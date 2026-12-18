package com.ncorti.kotlin.template.app.game

/** Everything the achievements look at, gathered in one plain snapshot so the rules are unit testable. */
class AchStats(
    val games: Int = 0,
    val highScore: Int = 0,
    val bestRank: Int = 0,
    val totalKills: Int = 0,
    val totalFood: Int = 0,
    val totalPowers: Int = 0,
    val totalSeconds: Int = 0,
    val bestKills: Int = 0,
    val bestFood: Int = 0,
    val bestSeconds: Int = 0,
    val bestPowers: Int = 0,
    val onlineGames: Int = 0,
    val nightRuns: Int = 0,
    val earlyRuns: Int = 0,
    val peakCoins: Int = 0,
    val skinsOwned: Int = 0,
    val powersUnlocked: Int = 0,
    val powersMaxed: Int = 0,
    val fxOwned: Int = 0,
    val tankLevel: Int = 0,
    val rebirths: Int = 0,
    val dailyClaims: Int = 0,
    val questsClaimed: Int = 0,
    val modsInstalled: Int = 0,
    val customSkins: Int = 0,
    val customPowerStyle: Boolean = false,
    val spins: Int = 0,
    val jackpots: Int = 0,
    val wheelPrizes: Int = 0,
    val racesPlayed: Int = 0,
    val raceWins: Int = 0,
    val racePodiums: Int = 0,
    /** Fastest race win in tenths of a second; 0 = none yet. */
    val bestRaceTenths: Int = 0,
    val bestRaceStreak: Int = 0,
    val raceThemesWon: Int = 0,
    val miniPlays: Int = 0,
    /** How many of the mini games have been played at least once. */
    val miniTried: Int = 0,
    val miniWins: Int = 0,
    val classicBest: Int = 0,
    val mazeClears: Int = 0,
    val tronWins: Int = 0,
    val duelWins: Int = 0,
    val dailyPlays: Int = 0,
    val bestDailyStreak: Int = 0,
    val timedBest: Int = 0,
    val portalBest: Int = 0,
    val mirrorBest: Int = 0,
    /** Achievements unlocked so far (for the completionist one). */
    val unlocked: Int = 0,
)

enum class Rarity(val label: String, val color: Long) {
    COMMON("Common", 0xFF9C93BD),
    UNCOMMON("Uncommon", 0xFF7CFF3A),
    RARE("Rare", 0xFF2DE2E6),
    EPIC("Epic", 0xFFB06BFF),
    LEGENDARY("Legendary", 0xFFFFB02E),
    MYTHIC("Mythic", 0xFFFF3DAA),
}

/**
 * One achievement. [percent] is an ESTIMATE of how many players might earn it, set by the game's
 * author. The game is offline and collects nothing, so it is not measured from real players.
 */
class Achievement(
    val id: String,
    val title: String,
    val desc: String,
    val percent: Float,
    val check: (AchStats) -> Boolean,
) {
    val rarity: Rarity
        get() = when {
            percent >= 40f -> Rarity.COMMON
            percent >= 15f -> Rarity.UNCOMMON
            percent >= 5f -> Rarity.RARE
            percent >= 1.5f -> Rarity.EPIC
            percent >= 0.4f -> Rarity.LEGENDARY
            else -> Rarity.MYTHIC
        }

    /** Rare tiers also pay a free wheel spin. */
    val spinReward: Int
        get() = when (rarity) {
            Rarity.COMMON, Rarity.UNCOMMON -> 0
            Rarity.RARE -> 1
            Rarity.EPIC -> 2
            Rarity.LEGENDARY -> 3
            Rarity.MYTHIC -> 5
        }

    val percentText: String
        get() = (if (percent >= 10f) "%.0f" else "%.1f").format(percent) + "%"
}

object Achievements {
    /** Number of mini games (kept here so the rule stays pure). */
    const val MINI_GAMES = 9

    private fun a(id: String, title: String, desc: String, pct: Float, check: (AchStats) -> Boolean) =
        Achievement(id, title, desc, pct, check)

    val all: List<Achievement> = listOf(
        // ---- playing
        a("first_run", "First Slither", "Finish your first game.", 92f) { it.games >= 1 },
        a("games_10", "Getting Hooked", "Play 10 games.", 64f) { it.games >= 10 },
        a("games_50", "Regular", "Play 50 games.", 36f) { it.games >= 50 },
        a("games_200", "Veteran", "Play 200 games.", 14f) { it.games >= 200 },
        a("games_500", "Snake Charmer", "Play 500 games.", 4.5f) { it.games >= 500 },
        a("games_1000", "Infinity Loop", "Play 1000 games.", 0.8f) { it.games >= 1000 },

        // ---- score
        a("score_250", "Warming Up", "Score 250 in one game.", 68f) { it.highScore >= 250 },
        a("score_1000", "Big Snake", "Score 1,000 in one game.", 38f) { it.highScore >= 1000 },
        a("score_3000", "Giant", "Score 3,000 in one game.", 16f) { it.highScore >= 3000 },
        a("score_8000", "Leviathan", "Score 8,000 in one game.", 5f) { it.highScore >= 8000 },
        a("score_20000", "World Eater", "Score 20,000 in one game.", 1.2f) { it.highScore >= 20000 },
        a("score_50000", "Infinite Appetite", "Score 50,000 in one game.", 0.2f) { it.highScore >= 50000 },
        a("rank_1", "King of the Hill", "Finish a game ranked #1.", 22f) { it.bestRank == 1 },

        // ---- eliminations
        a("kill_1", "First Blood", "Eliminate a snake.", 74f) { it.totalKills >= 1 },
        a("kill_10", "Hunter", "Eliminate 10 snakes in total.", 46f) { it.totalKills >= 10 },
        a("kill_50", "Predator", "Eliminate 50 snakes in total.", 24f) { it.totalKills >= 50 },
        a("kill_200", "Apex", "Eliminate 200 snakes in total.", 9f) { it.totalKills >= 200 },
        a("kill_1000", "Exterminator", "Eliminate 1,000 snakes in total.", 1.6f) { it.totalKills >= 1000 },
        a("kill_5000", "Snake Slayer", "Eliminate 5,000 snakes in total.", 0.3f) { it.totalKills >= 5000 },
        a("run_kills_5", "Rampage", "Eliminate 5 snakes in one game.", 30f) { it.bestKills >= 5 },
        a("run_kills_12", "Massacre", "Eliminate 12 snakes in one game.", 7f) { it.bestKills >= 12 },
        a("run_kills_25", "Unstoppable", "Eliminate 25 snakes in one game.", 1.0f) { it.bestKills >= 25 },
        a("run_kills_50", "One Snake Army", "Eliminate 50 snakes in one game.", 0.1f) { it.bestKills >= 50 },

        // ---- food and surviving
        a("food_100", "Snacker", "Eat 100 pellets in total.", 80f) { it.totalFood >= 100 },
        a("food_1000", "Feaster", "Eat 1,000 pellets in total.", 50f) { it.totalFood >= 1000 },
        a("food_10000", "Glutton", "Eat 10,000 pellets in total.", 12f) { it.totalFood >= 10000 },
        a("food_50000", "Bottomless", "Eat 50,000 pellets in total.", 1.8f) { it.totalFood >= 50000 },
        a("food_200000", "Black Hole", "Eat 200,000 pellets in total.", 0.2f) { it.totalFood >= 200000 },
        a("run_food_300", "Buffet", "Eat 300 pellets in one game.", 20f) { it.bestFood >= 300 },
        a("survive_60", "Still Here", "Survive 1 minute in one game.", 70f) { it.bestSeconds >= 60 },
        a("survive_300", "Survivor", "Survive 5 minutes in one game.", 18f) { it.bestSeconds >= 300 },
        a("survive_900", "Marathon", "Survive 15 minutes in one game.", 3f) { it.bestSeconds >= 900 },
        a("survive_1800", "Immortal", "Survive 30 minutes in one game.", 0.4f) { it.bestSeconds >= 1800 },
        a("time_1h", "Hour of Slither", "Play for 1 hour in total.", 26f) { it.totalSeconds >= 3600 },
        a("time_10h", "No Life", "Play for 10 hours in total.", 2.4f) { it.totalSeconds >= 36000 },

        // ---- powers
        a("power_10", "Power Up", "Use powers 10 times in total.", 56f) { it.totalPowers >= 10 },
        a("power_200", "Power Hungry", "Use powers 200 times in total.", 16f) { it.totalPowers >= 200 },
        a("power_2000", "Power Overwhelming", "Use powers 2,000 times in total.", 1.4f) { it.totalPowers >= 2000 },
        a("run_power_8", "Combo Master", "Use 8 powers in one game.", 11f) { it.bestPowers >= 8 },
        a("unlock_3", "Collector", "Own 3 powers.", 33f) { it.powersUnlocked >= 3 },
        a("unlock_9", "Arsenal", "Own 9 powers.", 6f) { it.powersUnlocked >= 9 },
        a("unlock_all", "Full Arsenal", "Own every power.", 0.9f) { it.powersUnlocked >= Powers.all.size },
        a("max_1", "Maxed Out", "Take one power to level 5.", 9f) { it.powersMaxed >= 1 },
        a("max_all", "Godlike", "Take every power to level 5.", 0.1f) { it.powersMaxed >= Powers.all.size },

        // ---- collecting and money
        a("skin_5", "Fashion Snake", "Own 5 skins.", 34f) { it.skinsOwned >= 5 },
        a("skin_all", "Wardrobe Complete", "Own every skin.", 0.5f) { it.skinsOwned >= Skins.all.size },
        a("fx_3", "Showman", "Own 3 kill animations.", 15f) { it.fxOwned >= 3 },
        a("fx_all", "Special Effects", "Own every kill animation.", 0.7f) { it.fxOwned >= KillFxs.all.size },
        a("tank_max", "Full Tank", "Upgrade the boost tank to its maximum.", 2.0f) { it.tankLevel >= Powers.TANK_MAX },
        a("coins_1000", "Pocket Money", "Hold 1,000 coins at once.", 44f) { it.peakCoins >= 1000 },
        a("coins_10000", "Rich Snake", "Hold 10,000 coins at once.", 7f) { it.peakCoins >= 10000 },
        a("coins_100000", "Tycoon", "Hold 100,000 coins at once.", 0.4f) { it.peakCoins >= 100000 },
        a("rebirth_1", "Reborn", "Rebirth for the first time.", 3.5f) { it.rebirths >= 1 },
        a("rebirth_max", "Eternal", "Reach the highest rebirth.", 0.1f) { it.rebirths >= Rebirth.MAX },

        // ---- daily habits
        a("daily_3", "Habit Forming", "Claim the daily reward 3 times.", 40f) { it.dailyClaims >= 3 },
        a("daily_30", "Dedicated", "Claim the daily reward 30 times.", 3f) { it.dailyClaims >= 30 },
        a("daily_100", "Centurion", "Claim the daily reward 100 times.", 0.1f) { it.dailyClaims >= 100 },
        a("quest_10", "Quest Hunter", "Claim 10 daily quest rewards.", 21f) { it.questsClaimed >= 10 },
        a("quest_100", "Quest Master", "Claim 100 daily quest rewards.", 1.3f) { it.questsClaimed >= 100 },

        // ---- spin the wheel
        a("spin_1", "Feeling Lucky", "Spin the wheel once.", 55f) { it.spins >= 1 },
        a("spin_25", "Wheel Fan", "Spin the wheel 25 times.", 12f) { it.spins >= 25 },
        a("spin_250", "Wheel of Fortune", "Spin the wheel 250 times.", 0.8f) { it.spins >= 250 },
        a("jackpot", "JACKPOT!", "Land the 1,000 coin jackpot.", 0.3f) { it.jackpots >= 1 },
        a("prize_10", "Lucky Streak", "Win 10 skin, power or animation prizes from the wheel.", 1.1f) { it.wheelPrizes >= 10 },

        // ---- Snake Race
        a("race_1", "On Your Marks", "Finish a Snake Race.", 48f) { it.racesPlayed >= 1 },
        a("race_10", "Racer", "Finish 10 Snake Races.", 17f) { it.racesPlayed >= 10 },
        a("race_50", "Track Veteran", "Finish 50 Snake Races.", 2.6f) { it.racesPlayed >= 50 },
        a("race_win_1", "Winner!", "Win a Snake Race.", 24f) { it.raceWins >= 1 },
        a("race_win_10", "Champion", "Win 10 Snake Races.", 3.8f) { it.raceWins >= 10 },
        a("race_win_50", "Grand Champion", "Win 50 Snake Races.", 0.6f) { it.raceWins >= 50 },
        a("race_win_100", "Racing Legend", "Win 100 Snake Races.", 0.1f) { it.raceWins >= 100 },
        a("race_podium_10", "Podium Regular", "Finish on the podium 10 times.", 8f) { it.racePodiums >= 10 },
        a("race_fast_60", "Quick Slither", "Win a race in under 60 seconds.", 6f) { it.bestRaceTenths in 1..600 },
        a("race_fast_40", "Speed Demon", "Win a race in under 40 seconds.", 0.9f) { it.bestRaceTenths in 1..400 },
        a("race_streak_3", "Hat Trick", "Win 3 races in a row.", 1.9f) { it.bestRaceStreak >= 3 },
        a("race_streak_6", "Untouchable", "Win 6 races in a row.", 0.2f) { it.bestRaceStreak >= 6 },
        a("race_themes", "World Tour", "Win a race on every map style.", 0.3f) { it.raceThemesWon >= RaceThemes.all.size },

        // ---- the odd ones
        a("online_1", "Social Snake", "Play an online game.", 18f) { it.onlineGames >= 1 },
        a("online_25", "Online Regular", "Play 25 online games.", 2.2f) { it.onlineGames >= 25 },
        a("night_owl", "Night Owl", "Finish a game between midnight and 4 am.", 8f) { it.nightRuns >= 1 },
        a("early_bird", "Early Bird", "Finish a game between 5 and 7 am.", 6f) { it.earlyRuns >= 1 },
        a("modder", "Modder", "Install a mod.", 5f) { it.modsInstalled >= 1 },
        a("artist", "Skin Artist", "Make your own skin in the Skin Lab.", 12f) { it.customSkins >= 1 },
        a("tinkerer", "Tinkerer", "Change the power button style.", 15f) { it.customPowerStyle },
        // ---- mini games
        a("mini_1", "Retro Revival", "Play a mini game.", 42f) { it.miniPlays >= 1 },
        a("mini_all", "Arcade Tour", "Play every mini game at least once.", 9f) { it.miniTried >= MINI_GAMES },
        a("mini_classic_300", "Nokia Legend", "Score 300 in Classic.", 12f) { it.classicBest >= 300 },
        a("mini_classic_1000", "Pixel Perfect", "Score 1,000 in Classic.", 0.6f) { it.classicBest >= 1000 },
        a("mini_maze", "Maze Master", "Clear all ten mazes in Maze Run.", 1.0f) { it.mazeClears >= 1 },
        a("mini_tron", "Last Light", "Win a round of Light Trails.", 20f) { it.tronWins >= 1 },
        a("mini_duel", "Duelist", "Win a Duel against the bot.", 30f) { it.duelWins >= 1 },
        a("mini_wins_25", "Arcade Champ", "Win 25 mini games.", 2.0f) { it.miniWins >= 25 },
        a("mini_daily", "Daily Driver", "Play the Daily Snake.", 30f) { it.dailyPlays >= 1 },
        a("mini_streak_3", "Triple Slither", "Play the Daily Snake 3 days in a row.", 8f) { it.bestDailyStreak >= 3 },
        a("mini_streak_7", "Week of Snakes", "Play the Daily Snake 7 days in a row.", 1.5f) { it.bestDailyStreak >= 7 },
        a("mini_timed", "Beat the Clock", "Score 300 in Time Attack.", 6f) { it.timedBest >= 300 },
        a("mini_portal", "Wormhole", "Score 250 in Portals.", 7f) { it.portalBest >= 250 },
        a("mini_mirror", "Mind Over Mirror", "Score 200 in Mirror Mind.", 4f) { it.mirrorBest >= 200 },
        a("completionist", "Infinity", "Earn every other achievement.", 0.1f) { it.unlocked >= TOTAL - 1 },
    )

    val TOTAL: Int get() = all.size

    fun byId(id: String): Achievement? = all.firstOrNull { it.id == id }

    /** Ids of achievements whose rule now holds. */
    fun earned(stats: AchStats): Set<String> = all.filter { it.check(stats) }.map { it.id }.toSet()
}
