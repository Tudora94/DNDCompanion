package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.ConditionTone
import org.junit.Assert.assertEquals
import org.junit.Test

/** Text and colours for the GM's table and combat layout (#176 sections 5-6). */
class GmLayoutLogicTest {
    private val minute = 60_000L

    @Test
    fun clockShowsHoursAndMinutes() {
        assertEquals("0:42", LiveSessionLogic.clockText(1_000, 1_000 + 42 * minute))
        assertEquals("2:05", LiveSessionLogic.clockText(1_000, 1_000 + 125 * minute))
        assertEquals("0:00", LiveSessionLogic.clockText(5_000, 1_000)) // clocks a little out
        assertEquals("", LiveSessionLogic.clockText(0, 1_000))
    }

    @Test
    fun statusLineSaysWhoIsConnected() {
        assertEquals("Live · 0:42 · 4 of 4 connected", LiveSessionLogic.sessionStatusText("0:42", 4, 4, selfOffline = false))
        assertEquals("Offline · 0:42", LiveSessionLogic.sessionStatusText("0:42", 4, 4, selfOffline = true))
        assertEquals("Live", LiveSessionLogic.sessionStatusText("", 0, 0, selfOffline = false))
    }

    @Test
    fun conditionToneIsBadIfAnyHinders() {
        assertEquals(ConditionTone.NONE, LiveSessionLogic.conditionTone(emptyList()))
        assertEquals(ConditionTone.GOOD, LiveSessionLogic.conditionTone(listOf("Blessed")))
        assertEquals(ConditionTone.BAD, LiveSessionLogic.conditionTone(listOf("Blessed", "Poisoned")))
        assertEquals("No conditions", LiveSessionLogic.tileConditions(null))
        assertEquals("Poisoned · Prone", LiveSessionLogic.tileConditions(listOf("Poisoned", "Prone")))
    }

    @Test
    fun combatRowStatus() {
        val base = CombatantState(id = 1, kind = 0, name = "Thalia", hp = 38, maxHp = 52)
        assertEquals("No conditions", LiveSessionLogic.combatRowStatus(base))
        assertEquals("Blessed · 3 rounds left", LiveSessionLogic.combatRowStatus(base.copy(conditions = listOf("Blessed"), conditionRounds = mapOf("Blessed" to 3))))
        assertEquals("Frightened · 1 round left", LiveSessionLogic.combatRowStatus(base.copy(conditions = listOf("Frightened"), conditionRounds = mapOf("Frightened" to 1))))
        assertEquals("Prone · +1", LiveSessionLogic.combatRowStatus(base.copy(conditions = listOf("Prone", "Poisoned"))))
        assertEquals("Death saves ✓1 ✗2", LiveSessionLogic.combatRowStatus(base.copy(hp = 0, deathSuccesses = 1, deathFailures = 2)))
        assertEquals("Fled", LiveSessionLogic.combatRowStatus(base.copy(kind = 1, fate = 3)))
    }

    @Test
    fun combatRowHp() {
        val monster = CombatantState(id = 2, kind = 1, name = "Ghoul", hp = 9, maxHp = 22)
        assertEquals("9/22", LiveSessionLogic.combatRowHp(monster))
        assertEquals("Down", LiveSessionLogic.combatRowHp(monster.copy(hp = 0)))
        assertEquals("—", LiveSessionLogic.combatRowHp(monster.copy(fate = 1)))
        // A player's view of a monster has no numbers, only how hurt it looks.
        assertEquals("Bloodied", LiveSessionLogic.combatRowHp(monster.copy(hp = 0, maxHp = 0, hpStatus = "Bloodied")))
    }

    @Test
    fun hpPreviewStaysInRange() {
        assertEquals("HP 38 → 33 of 52", LiveSessionLogic.hpPreview(38, 52, -5))
        assertEquals("HP 50 → 52 of 52", LiveSessionLogic.hpPreview(50, 52, 10))
        assertEquals("HP 3 → 0 of 52", LiveSessionLogic.hpPreview(3, 52, -20))
        assertEquals("Wizard 7 · AC 13", LiveSessionLogic.tileMeta("Wizard", 7, 13))
        assertEquals("7 · AC 13", LiveSessionLogic.tileMeta(null, 7, 13))
    }
}
