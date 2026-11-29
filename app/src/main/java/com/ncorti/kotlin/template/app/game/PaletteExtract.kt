package com.ncorti.kotlin.template.app.game

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Picks a snake's two colours (head, tail) from the pixels of a picture, ignoring dull background and the
 * bottom-right corner (where the image service puts its logo). Pure functions, no Android types.
 */
object PaletteExtract {
    class Colors(val head: Int, val tail: Int)

    private const val BINS = 24

    private fun hsv(c: Int): FloatArray {
        val r = ((c shr 16) and 255) / 255f
        val g = ((c shr 8) and 255) / 255f
        val b = (c and 255) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        var h = when {
            d == 0f -> 0f
            mx == r -> ((g - b) / d) % 6f
            mx == g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
        if (h < 0f) h += 360f
        return floatArrayOf(h, if (mx == 0f) 0f else d / mx, mx)
    }

    private fun rgb(h: Float, s: Float, v: Float): Int {
        val hh = ((h % 360f) + 360f) % 360f / 60f
        val i = hh.toInt()
        val f = hh - i
        val p = v * (1 - s)
        val q = v * (1 - s * f)
        val t = v * (1 - s * (1 - f))
        val (r, g, b) = when (i) {
            0 -> Triple(v, t, p)
            1 -> Triple(q, v, p)
            2 -> Triple(p, v, t)
            3 -> Triple(p, q, v)
            4 -> Triple(t, p, v)
            else -> Triple(v, p, q)
        }
        return (255 shl 24) or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
    }

    /** Colours for a [w] x [h] picture given as ARGB [pixels]; null if the picture has no usable colour. */
    fun fromPixels(pixels: IntArray, w: Int, h: Int): Colors? {
        if (w <= 0 || h <= 0 || pixels.size < w * h) return null
        val weight = FloatArray(BINS)
        val sumS = FloatArray(BINS)
        val sumV = FloatArray(BINS)
        var grayV = 0f
        var grayN = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (x > w * 0.68f && y > h * 0.82f) continue // logo corner
                val px = hsv(pixels[y * w + x])
                if (px[2] < 0.12f) continue // background black
                if (px[1] < 0.15f) {
                    grayV += px[2]
                    grayN++
                    continue
                }
                val bin = ((px[0] / 360f) * BINS).toInt().coerceIn(0, BINS - 1)
                val wgt = px[1] * px[2]
                weight[bin] += wgt
                sumS[bin] += px[1] * wgt
                sumV[bin] += px[2] * wgt
            }
        }
        var a = -1
        for (i in 0 until BINS) if (a < 0 || weight[i] > weight[a]) a = i
        if (a < 0 || weight[a] <= 0.5f) {
            if (grayN < 8) return null
            val v = grayV / grayN
            return Colors(rgb(0f, 0f, min(1f, v + 0.35f)), rgb(0f, 0f, max(0.12f, v * 0.35f)))
        }
        var b = -1
        for (i in 0 until BINS) {
            val dist = min(abs(i - a), BINS - abs(i - a))
            if (dist < 3 || weight[i] < weight[a] * 0.25f) continue
            if (b < 0 || weight[i] > weight[b]) b = i
        }
        fun cluster(bin: Int): FloatArray {
            val hue = (bin + 0.5f) * 360f / BINS
            return floatArrayOf(hue, sumS[bin] / weight[bin], sumV[bin] / weight[bin])
        }
        val ca = cluster(a)
        val cb = if (b >= 0) cluster(b) else floatArrayOf((ca[0] + 28f) % 360f, ca[1], ca[2])
        // The lighter cluster becomes the head; keep both vivid and give the tail some depth.
        val (light, dark) = if (ca[2] >= cb[2]) ca to cb else cb to ca
        val head = rgb(light[0], light[1].coerceIn(0.35f, 1f), 0.95f)
        val tail = rgb(dark[0], dark[1].coerceIn(0.5f, 1f), min(dark[2], 0.55f).coerceAtLeast(0.3f))
        return Colors(head, tail)
    }
}
