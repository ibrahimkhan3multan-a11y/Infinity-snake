package com.ncorti.kotlin.template.app.game

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One snake. The body is a chain of points in preallocated arrays: index 0 is the head and each
 * following point is pulled toward the previous one to keep a fixed spacing, so the body follows
 * the head naturally without any per-frame allocation.
 */
class Snake(val id: Int, val isPlayer: Boolean, var name: String) {
    /** Controlled by a remote player (online rooms). Never driven by the bot brain or auto-respawned. */
    var remote = false
    /** A remote player's slot that nobody uses any more; skipped by everything until reused. */
    var gone = false
    val human: Boolean get() = isPlayer || remote

    val xs = FloatArray(Cfg.MAX_SEGS)
    val ys = FloatArray(Cfg.MAX_SEGS)
    var n = 0
    var angle = 0f
    var targetAngle = 0f
    var mass = Cfg.START_MASS
    var boosting = false
    var boostActive = false
    var energy = Cfg.MAX_ENERGY
    var maxEnergy = Cfg.MAX_ENERGY
    var shield = 0f
    var magnet = 0f
    var overdrive = 0f
    var feast = 0f
    var dash = 0f
    /** Free speed burst at the start of a life (from rebirths). Moves like Dash. */
    var rush = 0f
    var vacuum = 0f
    /** Ghost: no snake collisions at all. Titan: giant. Time Warp: everybody else is slowed. */
    var ghost = 0f
    var titan = 0f
    var timewarp = 0f
    /** Phoenix: survive one deadly hit. Siphon: steal mass from rivals close by. */
    var phoenix = 0f
    var siphon = 0f
    /** One-shot casts the world performs on its next step (Thunder, Gold Rush). */
    var castThunder = false
    var castGold = false
    /** Freeze power: rivals within [Cfg.FREEZE_RADIUS] get slowed. */
    var freeze = 0f
    /** Seconds of slowdown left (refreshed by a nearby freezer). */
    var slow = 0f
    var alive = false
    var grace = 0f
    var turnMul = 1f
    var headColor = 0
    var tailColor = 0
    var glow = false
    var rainbow = false
    var level = 1
    var kills = 0
    var deaths = 0
    var lastRank = 1
    var respawnTimer = 0f
    var thinkTimer = 0f

    /** Size from mass alone (what body spacing follows, so a Titan doesn't stretch its body). */
    private val baseRadius: Float
        get() = minOf(Cfg.MAX_RADIUS, Cfg.BASE_RADIUS + sqrt(mass) * 0.6f)

    val radius: Float
        get() = baseRadius * (if (titan > 0f) Cfg.TITAN_SCALE else 1f)

    val spacing: Float
        get() = max(7f, baseRadius * 0.9f)

    /** Jumps [dist] forward along the heading (the whole body moves with the head), staying inside [limit]. */
    fun warp(dist: Float, limit: Float) {
        var d = dist
        val hx = xs[0] + cos(angle) * d
        val hy = ys[0] + sin(angle) * d
        val hr = sqrt(hx * hx + hy * hy)
        if (hr > limit) {
            // Land on the wall circle instead: the part of the jump that stays inside.
            val k = limit / hr
            d = ((hx * k - xs[0]) * cos(angle) + (hy * k - ys[0]) * sin(angle)).coerceIn(0f, d)
        }
        val dx = cos(angle) * d
        val dy = sin(angle) * d
        for (i in 0 until n) {
            xs[i] += dx
            ys[i] += dy
        }
        grace = max(grace, 0.7f)
    }

    val targetSegs: Int
        get() = (Cfg.START_SEGS + mass * Cfg.SEGS_PER_MASS).toInt().coerceIn(Cfg.START_SEGS, Cfg.MAX_SEGS)

    val score: Int
        get() = mass.toInt()

    /** Puts the snake alive at (x, y) heading [ang], body trailing straight behind the head. */
    fun place(x: Float, y: Float, ang: Float, m: Float) {
        mass = m
        angle = ang
        targetAngle = ang
        xs[0] = x
        ys[0] = y
        n = 1
        val want = targetSegs
        val sp = spacing
        val cx = cos(ang)
        val sy = sin(ang)
        while (n < want) {
            xs[n] = x - cx * sp * n
            ys[n] = y - sy * sp * n
            n++
        }
        alive = true
        boosting = false
        boostActive = false
        energy = maxEnergy
        shield = 0f
        magnet = 0f
        overdrive = 0f
        feast = 0f
        dash = 0f
        rush = 0f
        vacuum = 0f
        ghost = 0f
        titan = 0f
        timewarp = 0f
        phoenix = 0f
        siphon = 0f
        castThunder = false
        castGold = false
        freeze = 0f
        slow = 0f
    }

    fun step(dt: Float, world: World) {
        if (grace > 0f) grace = max(0f, grace - dt)

        val r = radius
        val maxTurn = Cfg.TURN_RATE * turnMul / (1f + (r - Cfg.BASE_RADIUS) * 0.05f) * dt
        angle += angleDiff(targetAngle, angle).coerceIn(-maxTurn, maxTurn)
        if (angle > PI_F) angle -= TWO_PI else if (angle < -PI_F) angle += TWO_PI

        if (shield > 0f) shield = max(0f, shield - dt)
        if (magnet > 0f) magnet = max(0f, magnet - dt)
        if (overdrive > 0f) overdrive = max(0f, overdrive - dt)
        if (feast > 0f) feast = max(0f, feast - dt)
        if (dash > 0f) dash = max(0f, dash - dt)
        if (rush > 0f) rush = max(0f, rush - dt)
        if (vacuum > 0f) vacuum = max(0f, vacuum - dt)
        if (ghost > 0f) ghost = max(0f, ghost - dt)
        if (titan > 0f) titan = max(0f, titan - dt)
        if (timewarp > 0f) timewarp = max(0f, timewarp - dt)
        if (phoenix > 0f) phoenix = max(0f, phoenix - dt)
        if (siphon > 0f) siphon = max(0f, siphon - dt)
        if (freeze > 0f) freeze = max(0f, freeze - dt)
        if (slow > 0f) slow = max(0f, slow - dt)

        // Boost runs on its own energy bar: it never burns length or drops pellets. After running
        // dry it needs a little energy back before it can start again.
        val burst = dash > 0f || rush > 0f
        val free = overdrive > 0f || burst
        val wantBoost = boosting || free
        boostActive = wantBoost && (free || energy > (if (boostActive) 0f else Cfg.BOOST_MIN_START))
        val speed = when {
            burst -> Cfg.BOOST_SPEED * Cfg.DASH_MULT
            else -> (if (boostActive) Cfg.BOOST_SPEED else Cfg.BASE_SPEED) * (if (slow > 0f) Cfg.FREEZE_SLOW else 1f)
        }
        if (boostActive) {
            if (!free) energy = max(0f, energy - Cfg.BOOST_DRAIN * dt)
        } else {
            energy = minOf(maxEnergy, energy + Cfg.ENERGY_REGEN * dt)
        }

        val vel = speed * world.speedMul
        xs[0] += cos(angle) * vel * dt
        ys[0] += sin(angle) * vel * dt

        val want = targetSegs
        while (n < want) {
            xs[n] = xs[n - 1]
            ys[n] = ys[n - 1]
            n++
        }
        if (n > want) n = want

        val sp = spacing
        for (i in 1 until n) {
            val dx = xs[i - 1] - xs[i]
            val dy = ys[i - 1] - ys[i]
            val d = sqrt(dx * dx + dy * dy)
            if (d > sp) {
                val f = (d - sp) / d
                xs[i] += dx * f
                ys[i] += dy * f
            }
        }
    }
}
