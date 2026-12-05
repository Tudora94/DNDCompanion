package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.CombatAttack
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterState
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.RollResultState
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.Dice
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The live table, combat and player session logic (#176 sections 5-7). */
class LiveTableLogicTest {
    /** A Random that hands out the given numbers in turn (for nextInt(from, until)). */
    private class Fixed(vararg val values: Int) : Random() {
        private var i = 0
        override fun nextBits(bitCount: Int): Int = error("not used")
        override fun nextInt(from: Int, until: Int): Int = values[i++ % values.size].also { require(it in from until until) }
    }

    @Test fun readsDice() {
        assertEquals(Dice(2, 6, 3), LiveSessionLogic.parseDice("2d6+3"))
        assertEquals(Dice(1, 20, 0), LiveSessionLogic.parseDice("d20"))
        assertEquals(Dice(1, 8, -1), LiveSessionLogic.parseDice("1d8 - 1"))
        assertEquals(Dice(2, 6, 3), LiveSessionLogic.parseDice("2d6+3 slashing"))
        assertEquals(Dice(0, 0, 5), LiveSessionLogic.parseDice("5"))
        assertNull(LiveSessionLogic.parseDice("dagger"))
        assertNull(LiveSessionLogic.parseDice(""))
        assertNull(LiveSessionLogic.parseDice("1d1"))
        assertEquals("2d4 + 2", Dice(2, 4, 2).toString())
        assertEquals("slashing", LiveSessionLogic.damageType("2d6+3 slashing"))
    }

    @Test fun rollsDice() {
        assertEquals(9, LiveSessionLogic.roll(Dice(2, 6, 3), Fixed(4, 2)))
        // A critical hit rolls the dice twice over; the modifier counts once.
        assertEquals(17, LiveSessionLogic.roll(Dice(2, 6, 3), Fixed(4, 2, 5, 3), doubleDice = true))
        assertEquals(0, LiveSessionLogic.roll(Dice(1, 4, -5), Fixed(1)))
    }

    @Test fun rollsAttacks() {
        val scimitar = CombatAttack("Scimitar", 4, "1d6+2 slashing")
        val hit = LiveSessionLogic.rollAttack(scimitar, Fixed(14, 3))
        assertEquals("Scimitar · d20 rolled 14", hit.title)
        assertEquals("18 to hit", hit.hitText)
        assertEquals("5 slashing", hit.damageText)

        val crit = LiveSessionLogic.rollAttack(scimitar, Fixed(20, 3, 6))
        assertEquals("Critical hit!", crit.hitText)
        assertEquals("11 slashing (dice doubled)", crit.damageText)

        assertEquals("Natural 1, misses", LiveSessionLogic.rollAttack(scimitar, Fixed(1, 3)).hitText)
        assertEquals("", LiveSessionLogic.rollAttack(CombatAttack("Gaze", null, "see notes"), Fixed(7)).damageText)
        assertEquals("Scimitar +4 · 1d6+2 slashing", LiveSessionLogic.attackLine(scimitar))
    }

    @Test fun conditionsShowRoundsLeft() {
        assertEquals("Poisoned (2) · Prone", LiveSessionLogic.conditionsText(listOf("Poisoned", "Prone"), mapOf("poisoned" to 2)))
        assertEquals("Until removed", LiveSessionLogic.roundsLabel(0))
        assertEquals("1 round", LiveSessionLogic.roundsLabel(1))
        assertEquals("3 rounds", LiveSessionLogic.roundsLabel(3))
    }

    private fun monster(id: Int, hp: Int, fate: Int? = null, npcId: Int? = null) =
        CombatantState(id, 1, null, "M$id", 10, 0, hp, 10, 0, 12, if (hp <= 0) "Down" else "Healthy", npcId = npcId, fate = fate)

    @Test fun nextUpSkipsMonstersThatAreOut() {
        val pc = CombatantState(1, 0, 5, "Mira", 15, 0, 0, 20)
        val fight = EncounterState(1, 2, 1, currentCombatantId = 1, combatants = listOf(pc, monster(2, 5, fate = 3), monster(3, 0), monster(4, 7)))
        assertEquals(4, LiveSessionLogic.nextUp(fight)?.id)
        // A character at 0 HP still gets a turn: they roll death saves.
        val back = fight.copy(currentCombatantId = 4)
        assertEquals(1, LiveSessionLogic.nextUp(back)?.id)
    }

    @Test fun asksForAnNpcsFateOnlyOnce() {
        assertTrue(LiveSessionLogic.needsFate(monster(1, 0, npcId = 9)))
        assertFalse(LiveSessionLogic.needsFate(monster(1, 0, fate = 1, npcId = 9)))
        assertFalse(LiveSessionLogic.needsFate(monster(1, 0)))
        assertFalse(LiveSessionLogic.needsFate(monster(1, 3, npcId = 9)))
    }

    @Test fun deathSaves() {
        assertEquals(LiveSessionLogic.DownState.DYING, LiveSessionLogic.downState(2, 2))
        assertEquals(LiveSessionLogic.DownState.STABLE, LiveSessionLogic.downState(3, 1))
        assertEquals(LiveSessionLogic.DownState.DEAD, LiveSessionLogic.downState(1, 3))
        assertEquals("You rolled a 1: two failures.", LiveSessionLogic.deathSaveText(1))
        assertEquals("You rolled 9: a failure.", LiveSessionLogic.deathSaveText(9))
        assertEquals("You rolled 10: a success.", LiveSessionLogic.deathSaveText(10))
        assertEquals("You rolled a 20: you're back up with 1 HP.", LiveSessionLogic.deathSaveText(20))
        assertEquals("Successes 1 of 3 · failures 2 of 3", LiveSessionLogic.savesText(1, 2))
    }

    @Test fun rollRequests() {
        assertEquals("Wisdom saving throw", LiveSessionLogic.rollName(2, "WIS"))
        assertEquals("Strength check", LiveSessionLogic.rollName(1, "str"))
        val results = listOf(RollResultState(1, "Mira", 14, true), RollResultState(2, "Svalbard", 8, false), RollResultState(3, "Wren"))
        assertEquals(listOf("Pass", "Fail", "Rolling…"), results.map { LiveSessionLogic.rollVerdict(it) })
        assertEquals("2 of 3 in", LiveSessionLogic.rollProgress(results))
    }

    @Test fun usingItems() {
        val potion = SessionItem(1, "Potion of Healing", category = 4, quantity = 2, useEffect = 1, useRoll = "2d4+2")
        assertTrue(LiveSessionLogic.canUse(potion))
        assertEquals("×2", LiveSessionLogic.itemBadge(potion))
        assertEquals("Heals 2d4 + 2. It's used up afterwards, and the GM sees it in the session log.", LiveSessionLogic.useNote(potion))
        val wand = SessionItem(2, "Wand", category = 3, charges = 0, maxCharges = 7)
        assertFalse(LiveSessionLogic.canUse(wand))
        assertEquals("0/7 charges", LiveSessionLogic.itemBadge(wand))
        assertFalse(LiveSessionLogic.canUse(SessionItem(3, "Longsword", category = 1)))
    }

    @Test fun splitsCoinsLikeTheServer() {
        assertEquals(listOf("Wren" to 113, "Mira" to 113, "Party fund" to 1), LiveSessionLogic.coinSplit(227, listOf("Wren", "Mira"), true))
        assertEquals(listOf("Wren" to 114, "Mira" to 113), LiveSessionLogic.coinSplit(227, listOf("Wren", "Mira"), false))
        assertEquals(listOf("Party fund" to 50), LiveSessionLogic.coinSplit(50, emptyList(), true))
        assertTrue(LiveSessionLogic.coinSplit(50, emptyList(), false).isEmpty())
        assertEquals("113 gp each, 1 gp to the party fund", LiveSessionLogic.coinSplitText(227, listOf("Wren", "Mira"), true))
        assertEquals("113 gp each, 1 gp extra to Wren", LiveSessionLogic.coinSplitText(227, listOf("Wren", "Mira"), false))
        assertEquals("All of it goes to Wren", LiveSessionLogic.coinSplitText(50, listOf("Wren"), false))
        assertEquals("All of it goes to the party fund", LiveSessionLogic.coinSplitText(50, emptyList(), true))
    }

    @Test fun readsTheServersNewFields() {
        val json = """{"success":true,"isDm":true,"partyGold":12,
            "attendees":[{"characterId":5,"ownerUserId":2,"name":"Mira","currentHp":0,"maxHp":21,"online":false,"deathSuccesses":1,"deathFailures":2,
              "items":[{"id":9,"name":"Potion","category":4,"quantity":2,"charges":null,"useEffect":1,"useRoll":"2d4+2"}]}],
            "events":[{"id":3,"kind":8,"text":"x","createdTime":1,"canUndo":true}],
            "notices":[{"id":4,"characterId":5,"title":"t","kind":2}],
            "rollRequest":{"id":1,"kind":2,"ability":"WIS","dc":13,"everyone":true,"results":[{"characterId":5,"name":"Mira","total":null,"passed":null,"bonus":3}]},
            "encounter":{"id":1,"status":2,"round":3,"combatants":[{"id":7,"kind":1,"name":"Hooded monk","realName":"Brother Caddoc","npcId":2,"hp":0,"maxHp":30,
              "conditionRounds":{"Poisoned":2},"fate":3,"attacks":[{"name":"Mace","toHit":4,"damage":"1d6+2"}],"abilities":"Pack tactics"}]}}"""
        val s = Gson().fromJson(json, LiveSessionState::class.java)
        val mira = s.attendees!![0]
        assertTrue(mira.isDown)
        assertFalse(mira.online)
        assertEquals(2, mira.deathFailures)
        assertTrue(LiveSessionLogic.canUse(mira.items!![0]))
        assertTrue(s.events!![0].canUndo)
        assertEquals(2, s.notices!![0].kind)
        assertEquals(3, s.rollRequest!!.results!![0].bonus)
        assertNull(s.rollRequest!!.results!![0].total)
        assertEquals(12, s.partyGold)
        val monk = s.encounter!!.combatants!![0]
        assertEquals(2, monk.conditionRounds!!["Poisoned"])
        assertEquals(LiveSessionLogic.Fate.Fled, LiveSessionLogic.Fate.fromValue(monk.fate))
        assertTrue(monk.isOut)
        assertEquals("Mace +4 · 1d6+2", LiveSessionLogic.attackLine(monk.attacks!![0]))
    }

    @Test fun labelsAndSearch() {
        assertEquals("Secret revealed", LiveSessionLogic.noticeLabel(2))
        assertEquals("From the GM", LiveSessionLogic.noticeLabel(0))
        val npcs = listOf(Npc(id = 1, name = "Ysolde", location = "Saltmarsh"), Npc(id = 2, name = "Brother Caddoc", shownName = "The hooded monk", nameRevealed = false))
        assertEquals(listOf(1), LiveSessionLogic.searchNpcs(npcs, "salt").map { it.id })
        assertEquals(listOf(2), LiveSessionLogic.searchNpcs(npcs, "hooded").map { it.id })
        assertEquals(2, LiveSessionLogic.searchNpcs(npcs, " ").size)
        assertEquals("3h 10m", LiveSessionLogic.durationText(0 + 1, 1 + 190 * 60_000L))
        assertEquals("45m", LiveSessionLogic.durationText(1000, 1000 + 45 * 60_000L))
    }
}
