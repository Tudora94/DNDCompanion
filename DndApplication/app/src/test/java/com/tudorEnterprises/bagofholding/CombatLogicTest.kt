package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterState
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.MonsterDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CombatLogicTest {

    private fun pc(id: Int, init: Int?) = CombatantState(id, 0, id * 10, "PC$id", init, 0, 10, 10, 0, 12, "Healthy")
    private fun mon(id: Int, init: Int?, status: String = "Healthy") = CombatantState(id, 1, null, "M$id", init, 0, 0, 0, 0, 0, status)

    @Test
    fun nextUpWrapsAndSkipsDefeatedMonsters() {
        val fight = EncounterState(1, 2, 1, currentCombatantId = 2, combatants = listOf(mon(1, 20), pc(2, 15), mon(3, 12, "Down"), pc(4, 9)))
        assertEquals(4, LiveSessionLogic.nextUp(fight)?.id)
        assertEquals(1, LiveSessionLogic.nextUp(fight.copy(currentCombatantId = 4))?.id)
        assertEquals(2, LiveSessionLogic.nextUp(fight.copy(currentCombatantId = 1))?.id)
    }

    @Test
    fun nextUpIsNullWhileRollingOrAlone() {
        assertNull(LiveSessionLogic.nextUp(EncounterState(1, 1, combatants = listOf(pc(1, null)))))
        assertNull(LiveSessionLogic.nextUp(EncounterState(1, 2, currentCombatantId = 1, combatants = listOf(pc(1, 10), mon(2, 5, "Down")))))
        assertNull(LiveSessionLogic.nextUp(null))
    }

    @Test
    fun roundTags() {
        assertEquals("", LiveSessionLogic.roundTag(null))
        assertEquals("Setup", LiveSessionLogic.roundTag(0))
        assertEquals("R3", LiveSessionLogic.roundTag(3))
    }

    @Test
    fun waitingCountsOnlyCharactersWithoutARoll() {
        val rolling = EncounterState(1, 1, combatants = listOf(pc(1, null), pc(2, 14), mon(3, 11), pc(4, null)))
        assertEquals(2, LiveSessionLogic.waitingForInitiative(rolling))
        assertEquals(0, LiveSessionLogic.waitingForInitiative(rolling.copy(status = 2)))
    }

    @Test
    fun monsterFormParsing() {
        val ok = LiveSessionLogic.parseMonster(MonsterDraft("Skeleton", "13", "13", "+2", "2")).first
        assertNotNull(ok)
        assertEquals(2, ok!!.initiativeBonus)
        assertEquals(2, ok.count)
        val defaults = LiveSessionLogic.parseMonster(MonsterDraft("Rat", "7", "", "", "")).first!!
        assertEquals(10, defaults.armorClass)
        assertEquals(0, defaults.initiativeBonus)
        assertEquals(1, defaults.count)
        assertEquals("Give each monster a name", LiveSessionLogic.parseMonster(MonsterDraft("", "7")).second)
        assertEquals("Rat needs HP between 1 and 9999", LiveSessionLogic.parseMonster(MonsterDraft("Rat", "0")).second)
        assertEquals("Add between 1 and 20 of Rat", LiveSessionLogic.parseMonster(MonsterDraft("Rat", "7", count = "21")).second)
        assertEquals("Rat's initiative bonus must be between -10 and +20", LiveSessionLogic.parseMonster(MonsterDraft("Rat", "7", bonus = "-11")).second)
    }

    @Test
    fun parsesTheServersEncounterJson() {
        // Field names as the server sends them (checked against a real GetLiveSession response during a fight).
        val json = """{"success":true,"session":{"id":1,"campaignId":1,"sessionNumber":1,"status":1},"isDm":false,"attendees":[],"events":[{"id":9,"kind":1,"text":"x","createdTime":1,"round":2}],
            "encounter":{"id":4,"status":2,"round":2,"currentCombatantId":7,"combatants":[{"id":7,"kind":1,"characterId":null,"name":"Drowned Priest","initiative":25,
            "initiativeBonus":0,"hp":0,"maxHp":0,"tempHp":0,"armorClass":0,"hpStatus":"Bloodied","conditions":["Prone"]}]}}"""
        val state = Gson().fromJson(json, LiveSessionState::class.java)
        val fight = state.encounter!!
        assertEquals(true, fight.isFighting)
        assertEquals("Bloodied", fight.combatants!![0].hpStatus)
        assertEquals(true, fight.combatants!![0].isMonster)
        assertEquals(2, state.events!![0].round)
    }
}

class PrepLogicTest {
    @org.junit.Test
    fun monsterSummary() {
        val monsters = listOf(com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster("Skeleton", 13, 13, 2, 2), com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster("Drowned Priest", 27, 12, 0, 1))
        org.junit.Assert.assertEquals("2× Skeleton, Drowned Priest", LiveSessionLogic.monsterSummary(monsters))
        org.junit.Assert.assertEquals("No monsters", LiveSessionLogic.monsterSummary(emptyList()))
    }

    @org.junit.Test
    fun savedMonstersRoundTripThroughTheForm() {
        val m = com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster("Bandit", 11, 12, -1, 4)
        org.junit.Assert.assertEquals(m, LiveSessionLogic.parseMonster(LiveSessionLogic.toDraft(m)).first)
    }
}

class HeldItemLabelTest {
    @org.junit.Test
    fun heldItemLabelsForTheDm() {
        org.junit.Assert.assertEquals("Item", LiveSessionLogic.heldItemLabel(0, 0))
        org.junit.Assert.assertEquals("Quest item · 1 secret still hidden", LiveSessionLogic.heldItemLabel(1, 1))
        org.junit.Assert.assertEquals("Handout · 2 secrets still hidden", LiveSessionLogic.heldItemLabel(2, 2))
    }
}
