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

    private val total = all.sumOf { it.weight }

    fun kind(id: Int): PelletKind = all[id.coerceIn(0, all.size - 1)]

    /** Picks a special kind by weight; [roll] is a uniform number in 0..1. */
    fun pick(roll: Float): PelletKind {
        var r = roll * total
        for (k in all) {
            if (k.weight == 0) continue
            r -= k.weight
            if (r < 0f) return k
        }
        return all[GOLD]
    }
}
