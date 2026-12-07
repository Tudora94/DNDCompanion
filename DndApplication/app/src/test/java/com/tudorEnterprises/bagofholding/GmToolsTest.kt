package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterGold
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.dataModels.PreparedLoot
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.NpcSection
import com.tudorEnterprises.bagofholding.dataModels.groupedByCampaign
import com.tudorEnterprises.bagofholding.dataModels.matchingMonsters
import com.tudorEnterprises.bagofholding.dataModels.matchingNpcs
import com.tudorEnterprises.bagofholding.dataModels.monsterDeleteWarning
import com.tudorEnterprises.bagofholding.dataModels.parseToHit
import com.tudorEnterprises.bagofholding.dataModels.partyText
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster
import com.tudorEnterprises.bagofholding.dataModels.roleLine
import com.tudorEnterprises.bagofholding.dataModels.statLine
import com.tudorEnterprises.bagofholding.dataModels.tag
import com.tudorEnterprises.bagofholding.dataModels.usedInEncounters
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GmToolsTest {
    private val ysolde = Npc(
        id = 1, campaignId = 10, campaignName = "Ashen Saint", name = "Mother Ysolde", shownName = "The innkeeper", nameRevealed = false,
        role = "Innkeeper", location = "The Gilded Stag", maxHp = 9, currentHp = 4,
        sections = listOf(NpcSection(1, "Her brother", "", isRevealed = true), NpcSection(2, "Debt", "")),
    )

    @Test
    fun aCoverNameHidesTheRealOneUntilRevealed() {
        assertTrue(ysolde.nameHidden)
        assertEquals("The innkeeper", ysolde.partyName)
        assertFalse(ysolde.copy(nameRevealed = true).nameHidden)
        assertFalse("a blank cover name hides nothing", ysolde.copy(shownName = " ").nameHidden)
    }

    @Test
    fun npcRowLinesAndTags() {
        assertEquals("Innkeeper · The Gilded Stag", ysolde.roleLine())
        assertEquals("No role yet", Npc(name = "X").roleLine())
        assertEquals("AC 10 · HP 4 of 9 · Init +0", ysolde.statLine())
        assertEquals("Not met", ysolde.tag())
        assertEquals("Met · secrets kept", ysolde.copy(introduced = true).tag())
        assertEquals("Met", ysolde.copy(introduced = true, nameRevealed = true, sections = emptyList()).tag())
        assertEquals("status wins over met", "Dead", ysolde.copy(introduced = true, status = 2).tag())
    }

    @Test
    fun partyTextSaysWhatThePartyKnows() {
        assertEquals("The party hasn't met The innkeeper yet.", ysolde.partyText())
        assertEquals("The party knows them as \"The innkeeper\". Their real name is still secret.", ysolde.copy(introduced = true).partyText())
        assertEquals("The party knows them as Mother Ysolde. 1 secret still hidden.", ysolde.copy(introduced = true, nameRevealed = true).partyText())
    }

    @Test
    fun npcSearchAndGrouping() {
        val caddoc = Npc(id = 2, campaignId = 10, campaignName = "Ashen Saint", name = "Brother Caddoc", location = "Chapel")
        val wren = Npc(id = 3, campaignId = 11, campaignName = "Frostmaw", name = "Wren", faction = "Gilded Hand")
        val all = listOf(ysolde, caddoc, wren)
        assertEquals(listOf(1), all.matchingNpcs("stag").map { it.id })
        assertEquals("cover names are searchable", listOf(1), all.matchingNpcs("innkeeper").map { it.id })
        assertEquals(listOf(1, 3), all.matchingNpcs("gilded").map { it.id })
        assertEquals(3, all.matchingNpcs(" ").size)
        assertEquals(listOf("Ashen Saint" to listOf(1, 2), "Frostmaw" to listOf(3)), all.groupedByCampaign().map { (c, g) -> c to g.map { it.id } })
    }

    @Test
    fun npcsKeptInGmToolsComeFirstUnderTheirOwnHeading() {
        // The server lists NPCs kept in GM tools first; they group under one heading, not a campaign's (#222).
        val all = listOf(Npc(4, null, "", "Vessa"), Npc(5, null, "", "Orrin"), Npc(1, 7, "Ashen Saint", "Bram"))
        assertEquals(listOf("Not in a campaign yet" to listOf(4, 5), "Ashen Saint" to listOf(1)), all.groupedByCampaign().map { (c, g) -> c to g.map { it.id } })
        // An NPC with no campaign comes without one.
        assertEquals(null, Gson().fromJson("""{"id":9,"name":"Kit"}""", Npc::class.java).campaignId)
    }

    @Test
    fun encounterLootAndWaitingGoldLines() {
        val ambush = PreparedEncounter(1, null, "Goblin ambush", lootGold = 120, loot = listOf(PreparedLoot(3, "Amulet of Whispers")))
        assertEquals("Loot: 120 gp, Amulet of Whispers", LiveSessionLogic.encounterLootLine(ambush))
        assertEquals("Loot: 120 gp", LiveSessionLogic.encounterLootLine(ambush.copy(loot = null)))
        assertEquals(null, LiveSessionLogic.encounterLootLine(ambush.copy(loot = emptyList(), lootGold = 0)))
        assertEquals("150 gp from Goblin ambush", LiveSessionLogic.encounterGoldLine(EncounterGold(4, "Goblin ambush", 150)))
        assertEquals("30 gp from the last fight", LiveSessionLogic.encounterGoldLine(EncounterGold(5, "", 30)))
        // Gold is 0 when an older server leaves it out.
        assertEquals(0, Gson().fromJson("""{"id":2,"campaignId":3,"name":"Crypt"}""", PreparedEncounter::class.java).lootGold)
    }

    @Test
    fun monsterLinesSearchAndDeleteWarning() {
        val wight = Monster(1, "Ash wight", "Ash-covered corpse", 45, "6d8 + 18", 14, 2, "3")
        assertEquals("CR 3 · AC 14 · HP 45 · Init +2", wight.statLine())
        assertEquals("AC 12 · HP 7 · Init -1", Monster(name = "Rat", hp = 7, armorClass = 12, initiativeBonus = -1).statLine())
        assertEquals(listOf(1), listOf(wight).matchingMonsters("corpse").map { it.id })
        assertEquals("Not in any prepared encounter yet.", usedInEncounters(null))
        assertEquals("Used in Crypt (Ashen Saint).", usedInEncounters(listOf("Crypt (Ashen Saint)")))
        assertTrue(monsterDeleteWarning(listOf("Crypt")).contains("that encounter"))
        assertTrue(monsterDeleteWarning(listOf("Crypt", "Bridge")).contains("those encounters"))
        assertTrue(monsterDeleteWarning(emptyList()).startsWith("It isn't in any"))
    }

    @Test
    fun toHitParsing() {
        assertEquals(4 to true, parseToHit("+4"))
        assertEquals(-1 to true, parseToHit("-1"))
        assertEquals(null to true, parseToHit(" "))
        assertEquals(null to false, parseToHit("+x"))
        assertEquals(null to false, parseToHit("99"))
    }

    @Test
    fun pickingNpcsAndLibraryMonsters() {
        val npc = NewMonster("Brother Caddoc", 30, 14, 2, 1, npcId = 5)
        val wight = NewMonster("Ash wight", 45, 14, 2, 1, monsterId = 7)
        var picked = LiveSessionLogic.addPicked(emptyList(), npc)
        picked = LiveSessionLogic.addPicked(picked, npc)
        assertEquals("an NPC is only added once", 1, picked.size)
        picked = LiveSessionLogic.addPicked(picked, wight)
        picked = LiveSessionLogic.addPicked(picked, wight)
        assertEquals("a library monster added again goes up by one", listOf(1, 2), picked.map { it.count })
        picked = LiveSessionLogic.changeCount(picked, 1, -1)
        assertEquals(1, picked[1].count)
        picked = LiveSessionLogic.changeCount(picked, 0, 1)
        assertEquals("an NPC's count stays 1", 1, picked[0].count)
        picked = LiveSessionLogic.changeCount(picked, 1, -1)
        assertEquals("at 0 it's removed", listOf(5), picked.map { it.npcId })
        assertTrue(LiveSessionLogic.isLinked(npc))
        assertFalse(LiveSessionLogic.isLinked(NewMonster("Rat", 3, 10, 0, 1)))
    }

    @Test
    fun customMonstersKeepTheirCoverName() {
        val (m, error) = LiveSessionLogic.parseMonster(LiveSessionLogic.MonsterDraft("Rat", "3", "10", "0", "2", shownName = " Something small "))
        assertNull(error)
        assertEquals("Something small", m!!.shownName)
        assertEquals("Something small", LiveSessionLogic.toDraft(m).shownName)
        assertNull(LiveSessionLogic.parseMonster(LiveSessionLogic.MonsterDraft("Rat", "3")).first!!.shownName)
        assertEquals("2× Rat (seen as Something small)", LiveSessionLogic.monsterLine(m))
    }

    @Test
    fun olderServerResponsesStillRead() {
        val c = Gson().fromJson("""{"id":1,"kind":1,"name":"Skeleton"}""", CombatantState::class.java)
        assertNull(c.realName)
        assertNull(c.npcId)
        val m = Gson().fromJson("""{"name":"Skeleton","hp":13,"armorClass":13,"initiativeBonus":2,"count":2}""", NewMonster::class.java)
        assertNull(m.npcId)
        assertNull(m.monsterId)
    }
}
