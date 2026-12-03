package com.ncorti.kotlin.template.app.game

import org.junit.Assert.assertEquals
import org.junit.Test

class PowerBarTest {
    private val owned = Powers.all.take(8)

    @Test
    fun loadoutShowsOnlyYourPicksInPickOrder() {
        val shown = PowerBar.loadoutPowers(owned, listOf("freeze", "shield"))
        assertEquals(listOf("freeze", "shield"), shown.map { it.id })
    }

    @Test
    fun loadoutIgnoresPowersYouNoLongerOwnAndFallsBackToTheFirstFew() {
        assertEquals(listOf("shield"), PowerBar.loadoutPowers(owned, listOf("titan-not-owned", "shield")).map { it.id })
        assertEquals(owned.take(5).map { it.id }, PowerBar.loadoutPowers(owned, emptyList()).map { it.id })
        assertEquals(owned.take(5).map { it.id }, PowerBar.loadoutPowers(owned, listOf("nope")).map { it.id })
        assertEquals(emptyList<String>(), PowerBar.loadoutPowers(emptyList(), listOf("shield")).map { it.id })
    }

    @Test
    fun toggleAddsRemovesAndDropsTheOldestWhenFull() {
        var l = emptyList<String>()
        for (id in listOf("a", "b", "c", "d", "e")) l = PowerBar.toggle(l, id)
        assertEquals(listOf("a", "b", "c", "d", "e"), l)
        l = PowerBar.toggle(l, "f")
        assertEquals(listOf("b", "c", "d", "e", "f"), l)
        l = PowerBar.toggle(l, "c")
        assertEquals(listOf("b", "d", "e", "f"), l)
        assertEquals(PowerBar.LOADOUT_MAX, 5)
    }

    @Test
    fun cycleWrapsBothWaysAndSurvivesAnEmptyList() {
        assertEquals(1, PowerBar.cycle(0, 3, 1))
        assertEquals(0, PowerBar.cycle(2, 3, 1))
        assertEquals(2, PowerBar.cycle(0, 3, -1))
        assertEquals(0, PowerBar.cycle(5, 0, 1))
    }

    @Test
    fun everyStyleHasANameAndAHint() {
        assertEquals(4, PowerBar.styleNames.size)
        assertEquals(PowerBar.styleNames.size, PowerBar.styleHints.size)
        assertEquals("Classic", PowerBar.styleNames[PowerBar.CLASSIC])
    }
}
