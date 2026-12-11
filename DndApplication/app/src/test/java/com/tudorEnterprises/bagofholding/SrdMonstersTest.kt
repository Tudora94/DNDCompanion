package com.tudorEnterprises.bagofholding

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.objects.SrdMonster
import com.tudorEnterprises.bagofholding.objects.SrdMonsters
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The SRD monsters in the monster search, and copying one into the GM's library (#134). */
class SrdMonstersTest {
    // As seeded by SQL/SeedSrd521Reference.sql.
    private val goblinJson = """{"line":"CR 1/4 · Small fey · 10 HP · AC 15","size":"Small","type":"fey","alignment":"chaotic neutral","ac":15,"hp":10,"hpDice":"3d6","speed":"30 ft.","abilities":{"str":8,"dex":15,"con":10,"int":10,"wis":8,"cha":8},"initiativeBonus":2,"cr":"1/4","xp":50,"proficiencyBonus":2,"passivePerception":9,"languages":"Common, Goblin","acNote":"Leather Armor, Shield","skills":{"Stealth":6},"senses":"Darkvision 60 ft.","actions":[{"name":"Scimitar","desc":"Melee Attack Roll: +4, reach 5 ft. Hit: 5 (1d6 + 2) Slashing damage, plus 2 (1d4) Slashing damage if the attack roll had Advantage.","attackBonus":4,"damage":["1d6+2 slashing","1d4 slashing"]},{"name":"Shortbow","desc":"Ranged Attack Roll: +4, range 80/320 ft. Hit: 5 (1d6 + 2) Piercing damage.","attackBonus":4,"damage":["1d6+2 piercing"]}],"bonusActions":[{"name":"Nimble Escape","desc":"The goblin takes the Disengage or Hide action."}],"gear":"Leather Armor, Scimitar, Shield, Shortbow"}"""
    private val dragonJson = """{"line":"CR 3 · Medium dragon · 60 HP · AC 17","size":"Medium","type":"dragon","alignment":"lawful good","ac":17,"hp":60,"hpDice":"8d8 + 24","speed":"30 ft., fly 60 ft.","abilities":{"str":19,"dex":14,"con":17,"int":14,"wis":11,"cha":16},"initiativeBonus":2,"cr":"3","saves":{"dex":4,"wis":2},"immunities":["fire"],"senses":"Darkvision 60 ft., Blindsight 10 ft.","passivePerception":14,"traits":[{"name":"Amphibious","desc":"The dragon can breathe air and water."}],"actions":[{"name":"Multiattack","desc":"The dragon makes two Rend attacks."},{"name":"Fire Breath","desc":"Dexterity Saving Throw: DC 13.","usage":"Recharge 5–6","damage":["4d10 fire"]},{"name":"Rend","desc":"Melee Attack Roll: +6, reach 5 ft.","attackBonus":6,"damage":["1d10+4 slashing"]}]}"""

    private fun obj(json: String): JsonObject = JsonParser.parseString(json).asJsonObject
    private fun srd(key: String, name: String, json: String = "{}") = SrdMonster(key, name, obj(json).let { if (it.has("line")) it.get("line").asString else "" }, obj(json))

    private val srdList = listOf(
        srd("goblin-warrior", "Goblin Warrior", goblinJson),
        srd("goblin-boss", "Goblin Boss"),
        srd("hobgoblin-warrior", "Hobgoblin Warrior"),
        srd("gold-dragon-wyrmling", "Gold Dragon Wyrmling", dragonJson),
    )

    @Test
    fun parseKeepsMonstersInSortOrderAndSkipsBrokenOnes() {
        val parsed = SrdMonsters.parse(
            listOf(
                RulesEntryDto("monster", "b", "Bandit", "SRD 5.2.1", 2, obj("""{"line":"CR 1/8"}""")),
                RulesEntryDto("monster", "a", "Aboleth", "SRD 5.2.1", 1, null),
                RulesEntryDto("monster", "", "No key", "SRD 5.2.1", 3, null),
                RulesEntryDto("spell", "fireball", "Fireball", "SRD 5.2.1", 0, null),
            )
        )
        assertEquals(listOf("Aboleth", "Bandit"), parsed.map { it.name })
        assertEquals("CR 1/8", parsed[1].line)
        assertEquals("", parsed[0].line)
    }

    @Test
    fun searchListsYoursFirstAndSrdOnlyWhenTyping() {
        val mine = listOf(Monster(id = 1, name = "Bog Goblin"), Monster(id = 2, name = "Skeleton"))
        val empty = SrdMonsters.search(mine, srdList, "", mineOnly = false)
        assertEquals(2, empty.mine.size)
        assertTrue(empty.srd.isEmpty())

        val goblins = SrdMonsters.search(mine, srdList, "gob", mineOnly = false)
        assertEquals(listOf("Bog Goblin"), goblins.mine.map { it.name })
        // Names starting with the search come first; the rest keep their order.
        assertEquals(listOf("Goblin Warrior", "Goblin Boss", "Hobgoblin Warrior"), goblins.srd.map { it.name })
        assertFalse(goblins.moreSrd)
    }

    @Test
    fun mineOnlyLeavesTheSrdOut() {
        val mine = listOf(Monster(id = 1, name = "Bog Goblin"))
        val r = SrdMonsters.search(mine, srdList, "goblin", mineOnly = true)
        assertEquals(listOf("Bog Goblin"), r.mine.map { it.name })
        assertTrue(r.srd.isEmpty())
    }

    @Test
    fun yourCopyOfAnSrdMonsterIsStillSrd() {
        val mine = listOf(Monster(id = 1, name = "Bog Goblin"), Monster(id = 7, name = "Goblin Warrior", srdKey = "goblin-warrior"))
        val r = SrdMonsters.search(mine, srdList, "goblin", mineOnly = false)
        assertEquals(listOf(1), r.mine.map { it.id })
        // The copy is listed on the SRD side, in place of the SRD entry it came from.
        assertEquals(listOf(7), r.srdCopies.map { it.id })
        assertEquals(listOf("Goblin Boss", "Hobgoblin Warrior"), r.srd.map { it.name })
        // Mine only shows only the monsters you made, not your SRD copies (#266).
        val only = SrdMonsters.search(mine, srdList, "goblin", mineOnly = true)
        assertEquals(listOf(1), only.mine.map { it.id })
        assertTrue(only.srdCopies.isEmpty() && only.srd.isEmpty())
        val all = SrdMonsters.search(mine, srdList, "", mineOnly = true)
        assertEquals(listOf(1), all.mine.map { it.id })
    }

    @Test
    fun aMonsterYouMadeWithAnSrdNameDoesntHideTheSrdOne() {
        val mine = listOf(Monster(id = 3, name = "Goblin Warrior"))
        val r = SrdMonsters.search(mine, srdList, "goblin warrior", mineOnly = false)
        assertEquals(listOf(3), r.mine.map { it.id })
        assertEquals(listOf("goblin-warrior", "hobgoblin-warrior"), r.srd.map { it.key })
    }

    @Test
    fun copiesAndSrdMatchesShareTheLimit() {
        val copies = (1..4).map { Monster(id = it, name = "Rat copy $it", srdKey = "rat-copy-$it") }
        val many = (1..40).map { srd("rat-$it", "Rat $it") }
        val r = SrdMonsters.search(copies, many, "rat", mineOnly = false)
        assertEquals(4, r.srdCopies.size)
        assertEquals(SrdMonsters.SRD_LIMIT - 4, r.srd.size)
        assertTrue(r.moreSrd)
    }

    @Test
    fun searchMatchesTheNamePlayersSeeAndCapsSrdMatches() {
        val mine = listOf(Monster(id = 1, name = "Lich", shownName = "Hooded figure"))
        assertEquals(1, SrdMonsters.search(mine, emptyList(), "hooded", mineOnly = false).mine.size)
        val many = (1..40).map { srd("rat-$it", "Rat $it") }
        val r = SrdMonsters.search(emptyList(), many, "rat", mineOnly = false)
        assertEquals(SrdMonsters.SRD_LIMIT, r.srd.size)
        assertTrue(r.moreSrd)
    }

    @Test
    fun copyFillsInHpAcInitiativeAndAttacks() {
        val m = SrdMonsters.toLibraryMonster(srdList[0])
        assertEquals("Goblin Warrior", m.name)
        assertEquals(0, m.id)
        assertEquals("goblin-warrior", m.srdKey)
        assertEquals(10, m.hp)
        assertEquals("3d6", m.hpDice)
        assertEquals(15, m.armorClass)
        assertEquals(2, m.initiativeBonus)
        assertEquals("1/4", m.cr)
        assertNull(m.shownName)
        assertEquals(listOf("Scimitar", "Shortbow"), m.attacks.orEmpty().map { it.name })
        assertEquals(4, m.attacks!![0].toHit)
        // Only the first damage dice, so Roll in the tracker works; the rest is in the stat block text.
        assertEquals("1d6+2 slashing", m.attacks!![0].damage)
    }

    @Test
    fun copyPutsTheStatBlockInTheText() {
        val text = SrdMonsters.toLibraryMonster(srdList[3]).abilities.orEmpty()
        assertTrue(text, text.startsWith("Medium dragon, lawful good\nCR 3"))
        assertTrue(text, text.contains("STR 19 (+4) · DEX 14 (+2) · CON 17 (+3) · INT 14 (+2) · WIS 11 (+0) · CHA 16 (+3)"))
        assertTrue(text, text.contains("Saves DEX +4, WIS +2"))
        assertTrue(text, text.contains("Immunities fire"))
        assertTrue(text, text.contains("Senses Darkvision 60 ft., Blindsight 10 ft.; Passive Perception 14"))
        assertTrue(text, text.contains("TRAITS\nAmphibious. The dragon can breathe air and water."))
        assertTrue(text, text.contains("Fire Breath (Recharge 5–6). Dexterity Saving Throw: DC 13."))
        assertTrue(text, text.contains("Multiattack. The dragon makes two Rend attacks."))
    }

    @Test
    fun copyListsAttackRollsBeforeSavesAndSkipsActionsWithoutDice() {
        val attacks = SrdMonsters.toLibraryMonster(srdList[3]).attacks.orEmpty()
        assertEquals(listOf("Rend", "Fire Breath"), attacks.map { it.name })
        assertEquals(6, attacks[0].toHit)
        assertNull(attacks[1].toHit)
        assertEquals("4d10 fire", attacks[1].damage)
    }

    @Test
    fun copyKeepsWithinWhatTheServerAccepts() {
        val huge = srd("tarrasque", "Tarrasque", """{"hp":99999,"ac":99,"initiativeBonus":40,"cr":"30 and then some","hpDice":"${"1d6+".repeat(20)}"}""")
        val m = SrdMonsters.toLibraryMonster(huge)
        assertEquals(9999, m.hp)
        assertEquals(50, m.armorClass)
        assertEquals(20, m.initiativeBonus)
        assertTrue(m.cr!!.length <= 10)
        assertTrue(m.hpDice!!.length <= 30)
        // No initiativeBonus given: the DEX modifier.
        assertEquals(-1, SrdMonsters.toLibraryMonster(srd("x", "X", """{"abilities":{"dex":8}}""")).initiativeBonus)
        assertEquals(1, SrdMonsters.toLibraryMonster(srd("y", "Y")).hp)
    }
}
