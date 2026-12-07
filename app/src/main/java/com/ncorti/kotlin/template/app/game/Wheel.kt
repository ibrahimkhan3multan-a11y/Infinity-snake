package com.ncorti.kotlin.template.app.game

import kotlin.random.Random

/**
 * Spin the Wheel. You get 5 free spins a day, can buy a spin for [BUY_COST] coins, and win one by
 * coming first in a Snake Race. The prize is decided by weighted chance; the wheel on screen only
 * animates toward it.
 */
object Wheel {
    const val BUY_COST = 200
    const val DAILY_FREE = 5
    const val RACE_WIN_SPINS = 1

    /** What a slice gives. SKIN, POWER and FX pick something you don't have yet (or pay [FALLBACK_COINS]). */
    enum class Kind { COINS, SKIN, POWER, FX, SPIN }

    class Segment(val label: String, val kind: Kind, val amount: Int, val weight: Int, val color: Int)

    /** Coins paid instead when there is nothing left to unlock for a SKIN, POWER or FX slice. */
    const val FALLBACK_COINS = 300

    /** The ten slices in wheel order. */
    val segments: List<Segment> = listOf(
        Segment("25", Kind.COINS, 25, 22, 0xFF3A86FF.toInt()),
        Segment("SKIN", Kind.SKIN, 0, 6, 0xFFB06BFF.toInt()),
        Segment("50", Kind.COINS, 50, 20, 0xFF2DE2E6.toInt()),
        Segment("POWER", Kind.POWER, 0, 7, 0xFFFF7A1A.toInt()),
        Segment("100", Kind.COINS, 100, 16, 0xFF7CFF3A.toInt()),
        Segment("+1 SPIN", Kind.SPIN, 1, 10, 0xFFFF3DAA.toInt()),
        Segment("250", Kind.COINS, 250, 9, 0xFFFFB02E.toInt()),
        Segment("FX", Kind.FX, 0, 5, 0xFF4DD0FF.toInt()),
        Segment("500", Kind.COINS, 500, 4, 0xFFFF5A5F.toInt()),
        Segment("JACKPOT", Kind.COINS, 1000, 1, 0xFFFFD700.toInt()),
    )

    val totalWeight: Int = segments.sumOf { it.weight }

    const val JACKPOT_INDEX = 9

    /** Chooses a slice index by weight. */
    fun pick(rnd: Random): Int {
        var roll = rnd.nextInt(totalWeight)
        for (i in segments.indices) {
            roll -= segments[i].weight
            if (roll < 0) return i
        }
        return segments.size - 1
    }

    /** Chance of slice [i] as a percentage. */
    fun percent(i: Int): Float = segments[i].weight * 100f / totalWeight

    /** Which slice is under the pointer (top) when the wheel has been turned clockwise by [rotation] degrees. */
    fun segmentAt(rotation: Float): Int {
        val a = ((-rotation % 360f) + 360f) % 360f
        return (a / (360f / segments.size)).toInt().coerceIn(0, segments.size - 1)
    }

    /**
     * Rotation to animate to so slice [segment] ends under the pointer: at least [turns] full turns past
     * [current], and [jitter] (-1..1) moves the stop around inside the slice without leaving it.
     */
    fun targetRotation(current: Float, segment: Int, turns: Int, jitter: Float): Float {
        val half = 360f / segments.size / 2f
        val wanted = 360f - (centreDegrees(segment) + jitter.coerceIn(-1f, 1f) * half * 0.7f)
        var t = current - (current % 360f) + wanted + 360f * turns
        while (t < current + 360f * turns) t += 360f
        return t
    }

    /** Angle (degrees, clockwise from the top) at the middle of slice [i]. */
    fun centreDegrees(i: Int): Float = (i + 0.5f) * 360f / segments.size
}

/** What one spin gave, for the screen to show. */
class SpinResult(val segment: Int, val text: String)
