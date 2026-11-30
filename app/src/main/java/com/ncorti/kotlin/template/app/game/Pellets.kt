package com.ncorti.kotlin.template.app.game

/** Special pellets. Kind 0 is the ordinary pellet; the others are rare, bigger and do something extra. */
class PelletKind(
    val id: Int,
    val name: String,
    val desc: String,
    val color: Int,
    val color2: Int,
    /** How much mass it is worth (ordinary pellets are 1-2). */
    val value: Float,
    /** Relative spawn weight among the special kinds. */
    val weight: Int,
    /** Mod pellets only: what eating one gives (see [Pellets.applyGive]). */
    val give: Map<String, Float> = emptyMap(),
)

object Pellets {
    const val NORMAL = 0
    const val GOLD = 1
    const val DIAMOND = 2
    const val COSMIC = 3
    const val ENERGY = 4
    const val HASTE = 5
    const val AEGIS = 6
    const val COIN = 7

    /** Share of ambient pellet clusters that become one special pellet. */
    const val SPECIAL_CHANCE = 0.05f
    const val COIN_BONUS = 5
    const val ENERGY_GAIN = 60f
    const val HASTE_TIME = 2.5f
    const val AEGIS_TIME = 3f

    val all: List<PelletKind> = listOf(
        PelletKind(NORMAL, "Pellet", "Plain food.", 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 1f, 0),
        PelletKind(GOLD, "Gold Pellet", "Worth 20 normal pellets.", 0xFFFFD700.toInt(), 0xFFFFF3A0.toInt(), 20f, 34),
        PelletKind(DIAMOND, "Diamond", "Worth 50 normal pellets.", 0xFF5CE1FF.toInt(), 0xFFE8FBFF.toInt(), 50f, 9),
        PelletKind(COSMIC, "Cosmic Core", "Rare. Worth 120 normal pellets.", 0xFFFF3DAA.toInt(), 0xFFB06BFF.toInt(), 120f, 3),
        PelletKind(ENERGY, "Energy Cell", "Refills 60 boost energy.", 0xFF4DFF88.toInt(), 0xFFD6FFE4.toInt(), 5f, 14),
        PelletKind(HASTE, "Haste Orb", "A free speed burst.", 0xFFFF8A3D.toInt(), 0xFFFFE0C2.toInt(), 5f, 14),
        PelletKind(AEGIS, "Aegis Orb", "A short shield.", 0xFF2DE2E6.toInt(), 0xFFD9FEFF.toInt(), 5f, 14),
        PelletKind(COIN, "Coin Pellet", "Gives 5 coins (not in online guest games).", 0xFFFFB300.toInt(), 0xFFFFE066.toInt(), 5f, 12),
    )

    /** Pellet kinds from enabled mods, ids [FIRST_MOD_ID] and up (offline play only). */
    var mods: List<PelletKind> = emptyList()

    const val FIRST_MOD_ID = 8
    const val MAX_MODS = 100

    /** The special kinds the map spawns right now (online rooms never use mod pellets). */
    var pool: List<PelletKind> = all.filter { it.weight > 0 }
        private set

    fun selectPool(withMods: Boolean) {
        pool = all.filter { it.weight > 0 } + (if (withMods) mods else emptyList())
    }

    fun kind(id: Int): PelletKind =
        if (id in all.indices) all[id] else mods.firstOrNull { it.id == id } ?: all[GOLD]

    private val timed = listOf(
        "shield", "magnet", "overdrive", "freeze", "feast", "dash", "vacuum", "ghost", "titan", "timewarp", "phoenix", "siphon",
    )

    /** Keys a mod pellet's "give" may use: seconds of each effect, plus energy, haste (seconds), mass and coins. */
    val giveKeys: List<String> = timed + listOf("energy", "haste", "mass", "coins")

    /** Applies a mod pellet to the snake that ate it (coins are handled by the game session). */
    fun applyGive(s: Snake, k: PelletKind) {
        for ((key, v) in k.give) {
            when (key) {
                "energy" -> s.energy = minOf(s.maxEnergy, s.energy + v)
                "haste" -> s.rush = maxOf(s.rush, v)
                "mass" -> s.mass += v
                "shield" -> s.shield = maxOf(s.shield, v)
                "magnet" -> s.magnet = maxOf(s.magnet, v)
                "overdrive" -> s.overdrive = maxOf(s.overdrive, v)
                "freeze" -> s.freeze = maxOf(s.freeze, v)
                "feast" -> s.feast = maxOf(s.feast, v)
                "dash" -> s.dash = maxOf(s.dash, v)
                "vacuum" -> s.vacuum = maxOf(s.vacuum, v)
                "ghost" -> s.ghost = maxOf(s.ghost, v)
                "titan" -> s.titan = maxOf(s.titan, v)
                "timewarp" -> s.timewarp = maxOf(s.timewarp, v)
                "phoenix" -> s.phoenix = maxOf(s.phoenix, v)
                "siphon" -> s.siphon = maxOf(s.siphon, v)
            }
        }
    }

    /** Picks a special kind by weight; [roll] is a uniform number in 0..1. */
    fun pick(roll: Float): PelletKind {
        val list = pool
        var r = roll * list.sumOf { it.weight }
        for (k in list) {
            r -= k.weight
            if (r < 0f) return k
        }
        return list.firstOrNull() ?: all[GOLD]
    }
}
