package com.ncorti.kotlin.template.app.minigame

import kotlin.random.Random

/**
 * The bot brain for the Duel and Light Trails games. It never turns back on itself, avoids anything
 * that is blocked, and prefers moves that keep plenty of open space (so it doesn't trap itself).
 * In Duel it also heads for the nearest food; the Duel bot slips up now and then so it can be beaten.
 */
object MiniAI {
    private const val SPACE_CAP = 220

    private class Probe(val space: Int, val foodDist: Int)

    /** Breadth-first look from [start]: how many open cells can be reached (up to [SPACE_CAP]) and how far the nearest food is. */
    private fun probe(e: GridEngine, start: Int, withFood: Boolean): Probe {
        val dist = IntArray(GridEngine.N) { -1 }
        val queue = IntArray(GridEngine.N)
        var qh = 0
        var qt = 0
        queue[qt++] = start
        dist[start] = 0
        var nearest = -1
        while (qh < qt && qt < SPACE_CAP) {
            val c = queue[qh++]
            if (withFood && nearest < 0 && e.foods.contains(c)) nearest = dist[c]
            for (d in 0..3) {
                val n = e.next(c, d)
                if (n < 0 || dist[n] >= 0 || e.isBlocked(n)) continue
                dist[n] = dist[c] + 1
                queue[qt++] = n
            }
        }
        return Probe(qt, nearest)
    }

    fun choose(e: GridEngine, s: MiniSnake, rnd: Random): Int {
        e.refreshOccupancy()
        val head = s.head
        val options = ArrayList<Int>()
        for (d in 0..3) {
            if (s.body.size > 1 && d == (s.dir + 2) % 4) continue
            val n = e.next(head, d)
            if (n < 0 || e.isBlocked(n)) continue
            options.add(d)
        }
        if (options.isEmpty()) return s.dir
        val tron = e.mode == MiniMode.TRON
        // The Duel bot makes a random (but safe) move one time in twenty.
        if (!tron && rnd.nextInt(20) == 0) return options[rnd.nextInt(options.size)]
        var best = options[0]
        var bestScore = Int.MIN_VALUE
        for (d in options) {
            val n = e.next(head, d)
            val p = probe(e, n, !tron)
            var score: Int
            if (tron) {
                score = p.space * 4 + (if (d == s.dir) 6 else 0) + rnd.nextInt(5)
            } else {
                // Don't walk into a pocket the snake can't fit in.
                score = if (p.space < s.body.size + 2) -5000 + p.space else 0
                score += if (p.foodDist >= 0) 400 - p.foodDist * 12 else 0
                score += p.space.coerceAtMost(60)
                if (d == s.dir) score += 2
            }
            if (score > bestScore) {
                bestScore = score
                best = d
            }
        }
        return best
    }
}
