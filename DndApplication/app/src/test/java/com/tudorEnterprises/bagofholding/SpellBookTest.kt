package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.CharacterSpell
import com.tudorEnterprises.bagofholding.objects.SheetLogic
import com.tudorEnterprises.bagofholding.objects.SrdSpell
import com.tudorEnterprises.bagofholding.objects.SrdSpells
import com.tudorEnterprises.bagofholding.wizard.GetRulesResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The spellbook on the sheet's Spells tab (#136), against real SRD spells from `screenshots/srd-reference-sample.json`. */
class SpellBookTest {
    private val spells = SrdSpells.parse(
        Gson().fromJson(javaClass.classLoader!!.getResource("screenshots/srd-reference-sample.json")!!.readText(), GetRulesResponse::class.java).entries
    )
    private fun spell(key: String): SrdSpell = spells.first { it.key == key }

    /** Wizard 5: INT 17 (+3), proficiency +3; slots up to level 3; 4 cantrips, 9 prepared. */
    private val wizard = CharacterSheet(
        className = "Wizard", level = 5, intelligence = 17, spellSlots = listOf(4, 3, 2, 0, 0, 0, 0, 0, 0),
        spellcastingClass = "wizard", cantripsKnown = 4, preparedSpells = 9, exists = true,
    )

    @Test
    fun parseReadsTheSpellsFieldsAndSortsByLevelThenName() {
        assertEquals(spells.sortedWith(compareBy({ it.level }, { it.name.lowercase() })), spells)
        val fireball = spell("fireball")
        assertEquals(3, fireball.level)
        assertEquals("Evocation", fireball.school)
        assertEquals("150 feet", fireball.range)
        assertEquals("V, S, M (a ball of bat guano and sulfur)", fireball.components)
        assertTrue(fireball.description.isNotBlank())
        assertTrue(fireball.higherLevel.isNotBlank())
        assertTrue(spell("detect-magic").ritual && spell("detect-magic").concentration)
    }

    @Test
    fun searchByClassListsUpToTheHighestSlotLevelWithoutTyping() {
        val (wiz, _) = SrdSpells.search(spells, "", "wizard", SrdSpells.maxSpellLevel(wizard))
        assertTrue(wiz.isNotEmpty())
        assertTrue(wiz.all { "wizard" in it.classes && it.level <= 3 })
        assertTrue(wiz.any { it.key == "fireball" })
        assertFalse(wiz.any { it.key == "polymorph" })
        assertFalse(wiz.any { it.key == "cure-wounds" })
        assertEquals(emptyList<SrdSpell>() to false, SrdSpells.search(spells, "  ", null, 9))
        assertEquals(listOf("Polymorph"), SrdSpells.search(spells, "POLY", null, 9).first.map { it.name })
        val (few, more) = SrdSpells.search(spells, "", "wizard", 9, limit = 2)
        assertEquals(2, few.size)
        assertTrue(more)
    }

    @Test
    fun saveDcAndAttackUseTheClassAbility() {
        assertEquals(14, SrdSpells.saveDc(wizard))
        assertEquals(6, SrdSpells.attackBonus(wizard))
        val cleric = wizard.copy(spellcastingClass = "cleric", wisdom = 10)
        assertEquals(11, SrdSpells.saveDc(cleric))
        assertNull(SrdSpells.saveDc(wizard.copy(spellcastingClass = null)))
        assertNull(SrdSpells.attackBonus(wizard.copy(spellcastingClass = "fighter")))
        assertEquals(8, SrdSpells.SPELL_ABILITY.size)
    }

    @Test
    fun countsAndTagsFollowTheClass() {
        val mine = listOf(
            CharacterSpell("fire-bolt", "Fire Bolt", 0, true),
            CharacterSpell("shield", "Shield", 1, true),
            CharacterSpell("fireball", "Fireball", 3, true),
            CharacterSpell("polymorph", "Polymorph", 4, false),
        )
        assertEquals("Cantrips 1 of 4 · Prepared 2 of 9", SrdSpells.countsLine(wizard.copy(spells = mine)))
        assertEquals("Prepared 0 of 5", SrdSpells.countsLine(wizard.copy(cantripsKnown = 0, preparedSpells = 5)))
        assertNull(SrdSpells.countsLine(wizard.copy(cantripsKnown = 0, preparedSpells = 0)))
        assertEquals(listOf("Known", "Prepared", "Prepared", "In book"), mine.map { SrdSpells.tag(it, "wizard") })
        assertEquals("Not prepared", SrdSpells.tag(mine[3], "cleric"))
    }

    @Test
    fun rowsReadLikeTheCanvas() {
        assertEquals("Cantrip · Action · 120 feet", SrdSpells.meta(spell("fire-bolt")))
        assertEquals("Reaction · Self", SrdSpells.meta(spell("shield")))
        assertEquals("Action · Self · Concentration · Ritual", SrdSpells.meta(spell("detect-magic")))
        assertEquals("Level 3 Evocation", SrdSpells.levelLine(spell("fireball")))
        assertEquals("Evocation cantrip", SrdSpells.levelLine(spell("fire-bolt")))
        assertEquals("Sorcerer, Wizard", SrdSpells.classesLine(spell("fireball")))
    }

    @Test
    fun addingPreparingAndRemovingKeepTheSheetOrder() {
        var mine = SrdSpells.added(emptyList(), spell("fireball"))
        mine = SrdSpells.added(mine, spell("fire-bolt"), prepared = false)
        mine = SrdSpells.added(mine, spell("shield"))
        assertEquals(listOf("fire-bolt", "shield", "fireball"), mine.map { it.key })
        assertTrue("a cantrip is always known", mine[0].prepared)
        mine = SrdSpells.withPrepared(mine, "fireball", false)
        assertFalse(mine.first { it.key == "fireball" }.prepared)
        assertTrue("a cantrip can't be unprepared", SrdSpells.withPrepared(mine, "fire-bolt", false)[0].prepared)
        assertEquals(3, SrdSpells.added(mine, spell("shield")).size)
        assertEquals(listOf("fire-bolt", "fireball"), SrdSpells.removed(mine, "shield").map { it.key })
    }

    @Test
    fun theSpellsTabShowsForCastersAndAnyoneWithSpells() {
        assertTrue(SheetLogic.hasSpellsTab(wizard))
        val fighter = CharacterSheet(className = "Fighter", level = 3, spellSlots = List(9) { 0 }, exists = true)
        assertFalse(SheetLogic.hasSpellsTab(fighter))
        assertTrue(SheetLogic.hasSpellsTab(fighter.copy(spells = listOf(CharacterSpell("light", "Light", 0, true)))))
        assertEquals(0, SrdSpells.maxSpellLevel(fighter))
        assertEquals(3, SrdSpells.maxSpellLevel(wizard))
    }
}
