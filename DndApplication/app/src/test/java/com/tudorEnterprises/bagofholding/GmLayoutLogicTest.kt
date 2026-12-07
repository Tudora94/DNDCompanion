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
    fun hpChangeLabels() {
        assertEquals("−6", LiveSessionLogic.signedChange(-6))
        assertEquals("+5", LiveSessionLogic.signedChange(5))
        assertEquals("0", LiveSessionLogic.signedChange(0))
        assertEquals("Deal 6 damage", LiveSessionLogic.hpApplyLabel(-6))
        assertEquals("Heal 3 HP", LiveSessionLogic.hpApplyLabel(3))
        assertEquals("Choose an amount", LiveSessionLogic.hpApplyLabel(0))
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

/** Loot, initiative and the player's turn order (#176 sections 5-7). */
class LootAndInitiativeLogicTest {
    @Test
    fun lootCardText() {
        val potion = com.tudorEnterprises.bagofholding.dataModels.SessionItem(3, "Potion of Healing", category = 4, quantity = 2, useEffect = 1, useRoll = "2d4+2")
        assertEquals("Potion of Healing ×2", LiveSessionLogic.lootTitle(potion))
        assertEquals("Regain 2d4 + 2 HP", LiveSessionLogic.lootMeta(potion))
        assertEquals("Consumable", LiveSessionLogic.categoryLabel(potion.category))
        val key = com.tudorEnterprises.bagofholding.dataModels.SessionItem(5, "Key", sectionCount = 1, preparedFor = "Drowned crypt")
        assertEquals("1 secret section · From Drowned crypt", LiveSessionLogic.lootMeta(key))
        assertEquals("Item", LiveSessionLogic.categoryLabel(null))
        assertEquals("Hand out loot (1 of 3 items given)", LiveSessionLogic.handOutLabel(1, 3))
    }

    @Test
    fun initiativeMonsterLine() {
        val ghoul = CombatantState(id = 1, kind = 1, name = "Ghoul", hp = 22, maxHp = 22, initiativeBonus = 2)
        assertEquals("HP 22 · average", LiveSessionLogic.initiativeHpLine(ghoul, rollHp = false))
        assertEquals("HP 22 · rolled when you start", LiveSessionLogic.initiativeHpLine(ghoul, rollHp = true))
        assertEquals("HP 4 / 9 · hurt in the last fight", LiveSessionLogic.initiativeHpLine(ghoul.copy(hp = 4, maxHp = 9), rollHp = false))
        assertEquals("Init +2", LiveSessionLogic.initBonusText(2))
        assertEquals("Init −1", LiveSessionLogic.initBonusText(-1))
    }

    @Test
    fun playerBannerAndRows() {
        val me = CombatantState(id = 1, kind = 0, characterId = 11, name = "Thalia", initiative = 21, hp = 38, maxHp = 52, conditions = listOf("Blessed"), conditionRounds = mapOf("Blessed" to 3))
        val ghoul = CombatantState(id = 2, kind = 1, name = "Ghoul", initiative = 4, hpStatus = "Unhurt")
        val fight = com.tudorEnterprises.bagofholding.dataModels.EncounterState(9, 2, round = 2, currentCombatantId = 2, combatants = listOf(me, ghoul))
        fun banner(f: com.tudorEnterprises.bagofholding.dataModels.EncounterState, id: Int) = LiveSessionLogic.playerTurnBanner(f, id)?.let { it.label to it.title }
        assertEquals("Get ready" to "You're next · after Ghoul", banner(fight, 11))
        assertEquals("Your turn" to "You're up!", banner(fight.copy(currentCombatantId = 1), 11))
        // Three more in the order: the one after the next waits two turns, and a defeated monster doesn't count.
        val aldric = me.copy(id = 3, characterId = 12, name = "Sir Aldric")
        val dead = ghoul.copy(id = 4, name = "Skeleton", hpStatus = "Down")
        val wren = me.copy(id = 5, characterId = 13, name = "Wren")
        val long = fight.copy(currentCombatantId = 1, combatants = listOf(me, ghoul, aldric, dead, wren))
        assertEquals("Now acting" to "Thalia · you in 3 turns", banner(long, 13))
        assertEquals("Now acting" to "Thalia", banner(long, 99))
        assertEquals(null, LiveSessionLogic.playerTurnBanner(fight.copy(status = 1), 11))
        assertEquals("Blessed · 3 rounds", LiveSessionLogic.playerRowStatus(me))
        assertEquals("38 / 52", LiveSessionLogic.playerRowRight(me))
        assertEquals("Unhurt", LiveSessionLogic.playerRowRight(ghoul))
        assertEquals("No conditions", LiveSessionLogic.playerRowStatus(ghoul))
    }
}
