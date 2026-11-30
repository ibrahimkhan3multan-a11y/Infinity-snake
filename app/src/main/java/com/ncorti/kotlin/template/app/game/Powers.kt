package com.ncorti.kotlin.template.app.game

import kotlin.math.roundToInt

/**
 * A permanent power. You unlock it once (level 1) and can upgrade it to [MAX_LEVEL]. Every use
 * lasts [duration] seconds and is followed by a [cooldown]; both improve linearly with level.
 * A duration of 0 means the power is instant (it fires once and only the cooldown matters).
 */
class Power(
    val id: String,
    val name: String,
    val desc: String,
    val unlockCost: Int,
    private val duration1: Float,
    private val duration5: Float,
    private val cooldown1: Float,
    private val cooldown5: Float,
    /** Mod powers only: the built-in power ids this one fires together (empty for built-in powers). */
    val effects: List<String> = emptyList(),
) {
    val isMod: Boolean get() = effects.isNotEmpty()

    private fun lerp(a: Float, b: Float, level: Int): Float =
        a + (b - a) * (level.coerceIn(1, Powers.MAX_LEVEL) - 1) / (Powers.MAX_LEVEL - 1)

    /** Seconds the effect lasts at [level]. */
    fun duration(level: Int): Float = lerp(duration1, duration5, level)

    /** Seconds you wait after the effect ends before it can be used again. */
    fun cooldown(level: Int): Float = lerp(cooldown1, cooldown5, level)

    /** Coins to go from [level] to level + 1 (level 0 means unlock). */
    fun costFor(level: Int): Int = if (level <= 0) unlockCost else (unlockCost * 0.8f * level).roundToInt()
}

object Powers {
    const val MAX_LEVEL = 5

    val SHIELD = Power(
        "shield", "Shield",
        "Invincible while it lasts: crashes, walls and head-ons can't eliminate you, and rivals who hit you die.",
        60, 6f, 15f, 30f, 15f,
    )
    val MAGNET = Power(
        "magnet", "Magnet",
        "A much wider pickup range: pellets fly into you from far away.",
        50, 8f, 20f, 40f, 20f,
    )
    val OVERDRIVE = Power(
        "over", "Overdrive",
        "Free, unlimited boost. Your boost energy isn't used.",
        90, 4f, 10f, 45f, 25f,
    )
    val FREEZE = Power(
        "freeze", "Freeze",
        "Rivals close to you are slowed right down, so you can cut them off or escape.",
        80, 5f, 12f, 40f, 20f,
    )
    val RECHARGE = Power(
        "recharge", "Recharge",
        "Instantly refills your boost energy. Instant: only the cooldown matters.",
        70, 0f, 0f, 60f, 25f,
    )

    val FEAST = Power(
        "feast", "Feast",
        "Every pellet you eat is worth double while it lasts.",
        85, 6f, 14f, 40f, 20f,
    )
    val DASH = Power(
        "dash", "Dash",
        "A sudden burst of speed that needs no energy and can't be slowed.",
        65, 1.2f, 3f, 20f, 10f,
    )
    val VACUUM = Power(
        "vacuum", "Vacuum",
        "Sucks up every pellet in a huge circle around you.",
        75, 0.6f, 1.5f, 45f, 20f,
    )

    val GHOST = Power(
        "ghost", "Ghost",
        "Phase through other snakes: their bodies and heads can't hurt you, and you can't hurt them. Walls still count.",
        110, 4f, 9f, 50f, 28f,
    )
    val TITAN = Power(
        "titan", "Titan",
        "You swell to a giant: a wider body, a bigger pickup reach, and you win every head-on.",
        120, 5f, 11f, 55f, 30f,
    )
    val WARP = Power(
        "warp", "Warp",
        "Instantly jump a long way forward and get a short safe moment on landing. Instant: only the cooldown matters.",
        100, 0f, 0f, 35f, 14f,
    )
    val TIMEWARP = Power(
        "timewarp", "Time Warp",
        "Every rival on the map is slowed right down while you keep full speed.",
        140, 4f, 9f, 60f, 32f,
    )

    val PHOENIX = Power(
        "phoenix", "Phoenix",
        "A second life: while it is ready, the next deadly hit doesn't kill you. You rise again with a short shield.",
        150, 15f, 30f, 70f, 40f,
    )
    val THUNDER = Power(
        "thunder", "Thunder",
        "Lightning strikes the 3 nearest rivals: each loses 30% of their length as pellets and is stunned. Instant: only the cooldown matters.",
        130, 0f, 0f, 45f, 22f,
    )
    val GOLDRUSH = Power(
        "goldrush", "Gold Rush",
        "Showers a ring of Gold Pellets around you, each worth 10 pellets. Instant: only the cooldown matters.",
        120, 0f, 0f, 40f, 18f,
    )
    val BLOOM = Power(
        "bloom", "Bloom",
        "Instantly grow by 20% of your length (at least 8). Instant: only the cooldown matters.",
        95, 0f, 0f, 50f, 22f,
    )
    val SIPHON = Power(
        "siphon", "Siphon",
        "Drains length from every rival close to you and adds it to yours while it lasts.",
        160, 5f, 10f, 55f, 30f,
    )

    // New powers are appended: guests identify powers by their index in this list.
    val all: List<Power> = listOf(SHIELD, MAGNET, OVERDRIVE, FREEZE, RECHARGE, FEAST, DASH, VACUUM, GHOST, TITAN, WARP, TIMEWARP, PHOENIX, THUNDER, GOLDRUSH, BLOOM, SIPHON)
    val inGame: List<Power> = all

    /** Powers added by enabled mods (offline play only). Set by the mod store. */
    var mods: List<Power> = emptyList()

    /** Built-in powers followed by mod powers. Built-ins keep their indexes, which guests rely on. */
    val everything: List<Power> get() = all + mods

    /** What can be used in a match: online rooms only know the built-in powers. */
    fun available(online: Boolean): List<Power> = if (online) all else everything

    fun indexOf(p: Power): Int = everything.indexOf(p)

    /** The ids a mod power can combine (every built-in power id). */
    val effectIds: List<String> get() = all.map { it.id }

    fun byId(id: String): Power? = everything.firstOrNull { it.id == id }

    const val TANK_MAX = 5
    const val TANK_STEP = 25f

    fun tankCost(level: Int): Int = 80 * (level + 1)
    fun tankCapacity(level: Int): Float = Cfg.MAX_ENERGY + TANK_STEP * level
}
