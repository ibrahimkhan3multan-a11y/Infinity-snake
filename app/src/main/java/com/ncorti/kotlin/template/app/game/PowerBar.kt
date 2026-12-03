package com.ncorti.kotlin.template.app.game

/** How the power buttons are shown in a match. The player picks one in Settings. */
object PowerBar {
    const val CLASSIC = 0
    const val LOADOUT = 1
    const val STRIP = 2
    const val CYCLE = 3

    /** How many powers a loadout holds. */
    const val LOADOUT_MAX = 5

    val styleNames = listOf("Classic", "Loadout", "Strip", "Cycle")

    val styleHints = listOf(
        "Every power you own, as buttons in rows (the original look).",
        "Only the powers you pick below are shown. Frees the most screen.",
        "All your powers in one thin row. Swipe it sideways to reach the rest.",
        "One big button. Use the arrows to switch power, tap the button to fire.",
    )

    /** The powers a Loadout match shows: your picks that you still own, or the first few you own if you picked none. */
    fun loadoutPowers(owned: List<Power>, loadout: List<String>): List<Power> {
        val picked = loadout.mapNotNull { id -> owned.firstOrNull { it.id == id } }.take(LOADOUT_MAX)
        return if (picked.isEmpty()) owned.take(LOADOUT_MAX) else picked
    }

    /** Adds or removes [id]. A full loadout drops its oldest pick to make room. */
    fun toggle(loadout: List<String>, id: String): List<String> = when {
        id in loadout -> loadout - id
        loadout.size >= LOADOUT_MAX -> loadout.drop(loadout.size - LOADOUT_MAX + 1) + id
        else -> loadout + id
    }

    /** The next index when cycling [step] places through [size] powers (wraps around). */
    fun cycle(index: Int, size: Int, step: Int): Int = if (size <= 0) 0 else Math.floorMod(index + step, size)
}
