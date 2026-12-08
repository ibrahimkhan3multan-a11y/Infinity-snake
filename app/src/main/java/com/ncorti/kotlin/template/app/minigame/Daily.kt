package com.ncorti.kotlin.template.app.minigame

/**
 * The Daily Snake: one mini game and one fixed seed per calendar day, so the foods appear in the same
 * places all day and you can chase your own best. Playing on consecutive days builds a streak.
 */
object Daily {
    /** Modes that can be the daily game (the bot games are left out so the daily stays a pure solo run). */
    val rotation: List<MiniMode> = listOf(
        MiniMode.CLASSIC, MiniMode.WRAP, MiniMode.MAZE, MiniMode.FEAST,
        MiniMode.TIMED, MiniMode.PORTAL, MiniMode.MIRROR,
    )

    /** Which game is the daily on [day] (a day number, see [dayNumber]). */
    fun modeFor(day: Int): MiniMode = rotation[Math.floorMod(day, rotation.size)]

    /** The seed for [day]: the same for everyone, different every day. */
    fun seedFor(day: Int): Long = day.toLong() * 7919L + 17L

    /** Calendar day number in the phone's own time zone, so "today" ends at local midnight. */
    fun dayNumber(nowMillis: Long = System.currentTimeMillis()): Int {
        val offset = java.util.TimeZone.getDefault().getOffset(nowMillis)
        return Math.floorDiv(nowMillis + offset, 86_400_000L).toInt()
    }

    /** The streak that is still alive on [today], given the last day played and the streak then. */
    fun liveStreak(last: Int, streak: Int, today: Int): Int = if (last == today || last == today - 1) streak else 0

    /** The streak after playing on [today]. */
    fun streakAfterPlaying(last: Int, streak: Int, today: Int): Int = when (last) {
        today -> streak.coerceAtLeast(1)
        today - 1 -> streak + 1
        else -> 1
    }
}
