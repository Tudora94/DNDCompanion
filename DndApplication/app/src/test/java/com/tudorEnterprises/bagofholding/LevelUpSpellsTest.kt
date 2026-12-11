package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice
import com.tudorEnterprises.bagofholding.objects.LevelSpellcasting
import com.tudorEnterprises.bagofholding.objects.LevelUpSpells
import com.tudorEnterprises.bagofholding.objects.SrdSpell
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The spells a level up adds (#277), from the class tables (values as in the SRD 5.2.1 seed). */
class LevelUpSpellsTest {
    private fun row(cls: String, level: Int, cantrips: Int, prepared: Int, vararg slots: Int) = RulesEntryDto(
        "class-level", "$cls-$level", "$cls $level",
        data = JsonParser.parseString("""{"class":"$cls","level":$level,"spellcasting":{"cantrips":$cantrips,"prepared":$prepared,"slots":${slots.toList()}}}""").asJsonObject,
    )

    private val tables = listOf(
        row("wizard", 3, 3, 6, 4, 2), row("wizard", 4, 4, 7, 4, 3), row("wizard", 5, 4, 9, 4, 3, 2),
        row("cleric", 1, 3, 4, 2), row("cleric", 2, 3, 5, 3),
        row("paladin", 1, 0, 2, 2), row("paladin", 2, 0, 3, 2),
        row("warlock", 2, 2, 3, 2), row("warlock", 3, 2, 4, 0, 2),
        RulesEntryDto("class-level", "fighter-3", "fighter 3", data = JsonParser.parseString("""{"class":"fighter","level":3}""").asJsonObject),
    )

    private fun sheet(cls: String?, level: Int, spells: String = "[]") = Gson().fromJson(
        """{"characterId":1,"className":"${cls ?: "Fighter"}","level":$level,"spellcastingClass":${cls?.let { "\"$it\"" } ?: "null"},"spells":$spells}""",
        CharacterSheet::class.java,
    )

    private fun sp(key: String, level: Int, vararg classes: String) = SrdSpell(key, key, level, classes = classes.toList())

    private val spells = listOf(
        sp("fire-bolt", 0, "wizard"), sp("light", 0, "wizard", "cleric"), sp("mage-hand", 0, "wizard"), sp("guidance", 0, "cleric"),
        sp("magic-missile", 1, "wizard"), sp("shield", 1, "wizard"), sp("bless", 1, "cleric", "paladin"), sp("cure-wounds", 1, "cleric", "paladin"),
        sp("misty-step", 2, "wizard", "warlock"), sp("hold-person", 2, "wizard", "cleric", "warlock"), sp("fireball", 3, "wizard"),
        sp("hex", 1, "warlock"),
    )

    @Test
    fun readsATableRow() {
        assertEquals(LevelSpellcasting(4, 9, 3), LevelUpSpells.spellcasting(tables, "wizard", 5))
        assertNull(LevelUpSpells.spellcasting(tables, "fighter", 3))
        assertNull(LevelUpSpells.spellcasting(tables, "wizard", 6))
    }

    @Test
    fun aWizardAddsTwoSpellbookSpellsAndAnyNewCantrip() {
        val plan = LevelUpSpells.plan(sheet("wizard", 3), tables)!!
        assertEquals(1, plan.cantrips)
        assertEquals(2, plan.spells)
        assertEquals(2, plan.maxSpellLevel)
        val toFive = LevelUpSpells.plan(sheet("wizard", 4), tables)!!
        assertEquals(0, toFive.cantrips)
        assertEquals(3, toFive.maxSpellLevel)
    }

    @Test
    fun otherClassesAddTheIncreaseInPreparedSpells() {
        val cleric = LevelUpSpells.plan(sheet("cleric", 1), tables)!!
        assertEquals(0, cleric.cantrips)
        assertEquals(1, cleric.spells)
        assertEquals(1, cleric.maxSpellLevel)
        val warlock = LevelUpSpells.plan(sheet("warlock", 2), tables)!!
        assertEquals(1, warlock.spells)
        assertEquals("Pact Magic's slot level counts", 2, warlock.maxSpellLevel)
    }

    @Test
    fun noPlanWithoutASpellcastingClassOrTheNewLevelsRow() {
        assertNull(LevelUpSpells.plan(sheet(null, 3), tables))
        assertNull(LevelUpSpells.plan(sheet("wizard", 5), tables))
    }

    @Test
    fun optionsAreTheClassListUpToTheNewLevelLeavingOutWhatTheyHave() {
        val s = sheet("wizard", 3, """[{"key":"fire-bolt","name":"Fire Bolt","level":0,"prepared":true},{"key":"shield","name":"Shield","level":1,"prepared":true}]""")
        val plan = LevelUpSpells.plan(s, tables)!!
        assertEquals(listOf("light", "mage-hand"), LevelUpSpells.options(spells, s, plan, cantrips = true).map { it.key })
        assertEquals(listOf("magic-missile", "hold-person", "misty-step"), LevelUpSpells.options(spells, s, plan, cantrips = false).map { it.key })
    }

    @Test
    fun aShortListLowersWhatsNeeded() {
        val s = sheet("cleric", 1, """[{"key":"bless","name":"Bless","level":1,"prepared":true},{"key":"cure-wounds","name":"Cure Wounds","level":1,"prepared":true}]""")
        val plan = LevelUpSpells.plan(s, tables)!!
        assertEquals(0, LevelUpSpells.needed(spells, s, plan, cantrips = false))
        assertTrue(LevelUpSpells.complete(spells, s, plan, emptyList(), emptyList()))
        val paladin = sheet("paladin", 1)
        val pPlan = LevelUpSpells.plan(paladin, tables)!!
        assertFalse(LevelUpSpells.complete(spells, paladin, pPlan, emptyList(), emptyList()))
        assertTrue(LevelUpSpells.complete(spells, paladin, pPlan, emptyList(), listOf("bless")))
    }

    @Test
    fun newSpellsArePreparedWhileThereIsRoom() {
        val six = (1..6).joinToString(",") { """{"key":"s$it","name":"S$it","level":1,"prepared":true}""" }
        val s = sheet("wizard", 3, "[$six]")
        val plan = LevelUpSpells.plan(s, tables)!!
        assertEquals(1, plan.preparedRoom)
        assertEquals(
            listOf(SpellChoice("light", true), SpellChoice("magic-missile", true), SpellChoice("misty-step", false)),
            LevelUpSpells.toAdd(plan, listOf("light"), listOf("magic-missile", "misty-step")),
        )
    }
}
