package com.ncorti.kotlin.template.app.game

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteExtractTest {
    private fun red(c: Int) = (c shr 16) and 255
    private fun green(c: Int) = (c shr 8) and 255
    private fun blue(c: Int) = c and 255

    private fun image(w: Int, h: Int, f: (Int, Int) -> Int): IntArray = IntArray(w * h) { f(it % w, it / w) }

    @Test
    fun picksTheTwoMainColoursAndIgnoresBlackBackground() {
        val orange = 0xFFFF8C00.toInt()
        val blue = 0xFF1E3CFF.toInt()
        val px = image(32, 32) { x, y -> if (x < 3 || y < 3) 0xFF000000.toInt() else if (x < 16) orange else blue }
        val c = PaletteExtract.fromPixels(px, 32, 32)!!
        val a = c.head
        val b = c.tail
        val warm = if (red(a) > blue(a)) a else b
        val cold = if (blue(a) > red(a)) a else b
        assertTrue("one warm colour", red(warm) > 200 && blue(warm) < 120)
        assertTrue("one cold colour", blue(cold) > 100 && red(cold) < 120)
        assertTrue("head is the bright one", maxOf(red(c.head), green(c.head), blue(c.head)) >= 230)
    }

    @Test
    fun theLogoCornerIsIgnored() {
        val px = image(40, 40) { x, y -> if (x > 30 && y > 36) 0xFF00FF00.toInt() else 0xFFFF2020.toInt() }
        val c = PaletteExtract.fromPixels(px, 40, 40)!!
        assertTrue("no green from the logo corner", green(c.head) < 120 && green(c.tail) < 120)
    }

    @Test
    fun oneColourStillGivesAHeadAndATail() {
        val px = image(32, 32) { _, _ -> 0xFF22CC66.toInt() }
        val c = PaletteExtract.fromPixels(px, 32, 32)!!
        assertTrue(green(c.head) > 200)
        assertTrue("tail is darker", green(c.tail) < green(c.head))
    }

    @Test
    fun blackPicturesGiveNothingAndGreyOnesGiveGrey() {
        assertNull(PaletteExtract.fromPixels(IntArray(32 * 32) { 0xFF000000.toInt() }, 32, 32))
        val grey = PaletteExtract.fromPixels(IntArray(32 * 32) { 0xFF808080.toInt() }, 32, 32)
        assertNotNull(grey)
        assertNull(PaletteExtract.fromPixels(IntArray(4), 32, 32))
    }
}
