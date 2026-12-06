package com.tudorEnterprises.bagofholding.objects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app's copy of the server's level up rules (LevelUpRules.cs); the e2e campaign suite checks the same numbers. */
class LevelUpLogicTest {
    @Test
    fun averageIsHalfTheDiePlusOne() {
        assertEquals(4, LevelUpLogic.average(6))
        assertEquals(5, LevelUpLogic.average(8))
        assertEquals(7, LevelUpLogic.average(12))
    }

    @Test
    fun improvementLevels() {
        assertTrue(LevelUpLogic.givesImprovement("Wizard", 4))
        assertTrue(LevelUpLogic.givesImprovement("Wizard", 19))
        assertFalse(LevelUpLogic.givesImprovement("Wizard", 6))
        assertTrue(LevelUpLogic.givesImprovement("Fighter", 6))
        assertTrue(LevelUpLogic.givesImprovement(" rogue ", 10))
        assertFalse(LevelUpLogic.givesImprovement("Bard", 10))
    }

    @Test
    fun hpGain() {
        // As the e2e test: average d6 (4), CON 13 -> 14 raises the modifier, at level 4: 4 + 1 + 1 per level
        assertEquals(9, LevelUpLogic.hpGain(4, 13, 14, 4))
        // A roll of 1 with CON +2 at level 5
        assertEquals(3, LevelUpLogic.hpGain(1, 14, 14, 5))
        // Never less than 1, even with a Constitution penalty
        assertEquals(1, LevelUpLogic.hpGain(1, 6, 6, 3))
    }

    @Test
    fun tappingSpendsAndTakesBackPoints() {
        var m = LevelUpLogic.tap(emptyMap(), "int", 18)
        assertEquals(mapOf("int" to 1), m)
        m = LevelUpLogic.tap(m, "int", 18)
        assertEquals("18 can take both points", mapOf("int" to 2), m)
        m = LevelUpLogic.tap(m, "con", 12)
        assertEquals("no points left: tapping another score does nothing", mapOf("int" to 2), m)
        m = LevelUpLogic.tap(m, "int", 18)
        assertEquals("tapping a raised score takes its points back", emptyMap<String, Int>(), m)
        assertEquals("19 can take one point", mapOf("str" to 1), LevelUpLogic.tap(emptyMap(), "str", 19))
        assertEquals("then a tap takes it back rather than going past 20", emptyMap<String, Int>(), LevelUpLogic.tap(mapOf("str" to 1), "str", 19))
        assertEquals("20 is the most", emptyMap<String, Int>(), LevelUpLogic.tap(emptyMap(), "str", 20))
    }
}
