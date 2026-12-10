package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.objects.DiceLogic
import com.tudorEnterprises.bagofholding.objects.DiceLogic.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DiceLogicTest {
    @Test
    fun rollsStayOnTheDie() {
        val random = Random(1)
        DiceLogic.SIDES.forEach { sides ->
            repeat(200) {
                val r = DiceLogic.roll(sides, Mode.Normal, 0, random)
                assertTrue(r.kept in 1..sides)
                assertEquals(1, r.faces.size)
            }
        }
    }

    @Test
    fun advantageKeepsTheHigherAndDisadvantageTheLower() {
        val random = Random(7)
        repeat(100) {
            val adv = DiceLogic.roll(20, Mode.Advantage, 3, random)
            assertEquals(adv.faces.max(), adv.kept)
            assertEquals(adv.kept + 3, adv.total)
            val dis = DiceLogic.roll(20, Mode.Disadvantage, 0, random)
            assertEquals(dis.faces.min(), dis.kept)
        }
    }

    @Test
    fun advantageOnlyAppliesToTheD20() {
        val r = DiceLogic.roll(8, Mode.Advantage, 2, Random(3))
        assertEquals(1, r.faces.size)
        assertEquals("d8 + 2", r.label)
    }

    @Test
    fun wordingMatchesTheCanvas() {
        val hit = DiceLogic.Roll(20, Mode.Normal, 7, listOf(12), 12)
        assertEquals(19, hit.total)
        assertEquals("d20 (12) + 7", hit.breakdown)
        assertEquals("d20 + 7", hit.label)
        val crit = DiceLogic.Roll(20, Mode.Advantage, -1, listOf(20, 4), 20)
        assertEquals(DiceLogic.Crit.Natural20, crit.crit)
        assertEquals("d20 adv (20, 4) − 1 · Natural 20!", crit.breakdown)
        val fumble = DiceLogic.Roll(20, Mode.Disadvantage, 0, listOf(1, 9), 1)
        assertEquals("d20 dis (1, 9) · Natural 1", fumble.breakdown)
        assertEquals(DiceLogic.Crit.None, DiceLogic.Roll(6, Mode.Normal, 0, listOf(1), 1).crit)
        assertEquals("+0", DiceLogic.signed(0))
        assertEquals("−2", DiceLogic.signed(-2))
    }

    @Test
    fun recentRollsKeepTheLastThreeNewestFirst() {
        val rolls = (1..5).map { DiceLogic.Roll(6, Mode.Normal, 0, listOf(it), it) }
        val history = rolls.fold(emptyList<DiceLogic.Roll>()) { h, r -> DiceLogic.remember(h, r) }
        assertEquals(listOf(5, 4, 3), history.map { it.kept })
    }

    @Test
    fun d20RollsOnceByDefaultAndTwiceWithAdvantageOrDisadvantage() {
        val random = Random(11)
        repeat(100) {
            val normal = DiceLogic.d20(Mode.Normal, 2, random)
            assertEquals(20, normal.sides)
            assertEquals(1, normal.faces.size)
            assertEquals(normal.kept + 2, normal.total)
            val adv = DiceLogic.d20(Mode.Advantage, 2, random)
            assertEquals(2, adv.faces.size)
            assertEquals(adv.faces.max(), adv.kept)
            val dis = DiceLogic.d20(Mode.Disadvantage, -1, random)
            assertEquals(2, dis.faces.size)
            assertEquals(dis.faces.min(), dis.kept)
            assertEquals(dis.kept - 1, dis.total)
        }
    }

    @Test
    fun summaryShowsBothDiceWhenTwoWereRolled() {
        assertEquals(
            "Rolled 14 and 6, kept 14 (advantage) + 3 = 17",
            DiceLogic.Roll(20, Mode.Advantage, 3, listOf(14, 6), 14).summary,
        )
        assertEquals(
            "Rolled 14 and 6, kept 6 (disadvantage) − 2 = 4",
            DiceLogic.Roll(20, Mode.Disadvantage, -2, listOf(14, 6), 6).summary,
        )
    }

    @Test
    fun summaryForASingleDie() {
        assertEquals("Rolled 12 + 4 = 16", DiceLogic.Roll(20, Mode.Normal, 4, listOf(12), 12).summary)
        assertEquals("Rolled 12", DiceLogic.Roll(20, Mode.Normal, 0, listOf(12), 12).summary)
    }
}
