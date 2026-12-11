package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import com.tudorEnterprises.bagofholding.dataModels.cleaned
import com.tudorEnterprises.bagofholding.dataModels.statLine
import com.tudorEnterprises.bagofholding.dataStorage.tables.toData
import com.tudorEnterprises.bagofholding.dataStorage.tables.toSheet
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.SheetLogic
import com.tudorEnterprises.bagofholding.ui.screens.gearMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetLogicTest {
    // Level 7 (proficiency +3): STR 8 (-1), DEX 14 (+2), CON 12 (+1), INT 18 (+4), WIS 12 (+1), CHA 10 (+0)
    private val wizard = CharacterSheet(
        className = "Wizard", race = "Half-Elf", level = 7, maxHp = 52, currentHp = 30, tempHp = 5, armorClass = 13,
        strength = 8, dexterity = 14, constitution = 12, intelligence = 18, wisdom = 12, charisma = 10,
        hitDie = 6, hitDiceSpent = 2,
    )

    @Test
    fun proficienciesSetByHandWinOverTheBuild() {
        val build = setOf("save:int")
        assertEquals(build, SheetLogic.effective(wizard, build))
        assertEquals(setOf("save:wis"), SheetLogic.effective(wizard.copy(proficiencies = listOf("save:wis")), build))
        assertEquals(emptySet<String>(), SheetLogic.effective(wizard.copy(proficiencies = emptyList()), build))
        assertEquals(emptySet<String>(), SheetLogic.effective(wizard, null))
    }

    @Test
    fun buildKeysMatchTheSheetKeys() {
        assertEquals(
            setOf("save:int", "save:wis", "skill:arcana", "expertise:history"),
            SheetLogic.fromBuild(listOf("int", "wis"), listOf("arcana"), listOf("history")),
        )
    }

    @Test
    fun savesAndSkillsAddProficiencyOnceOrTwice() {
        val profs = setOf("save:int", "skill:arcana", "expertise:history")
        assertEquals(7, SheetLogic.saveBonus(wizard, "int", profs))
        assertEquals(-1, SheetLogic.saveBonus(wizard, "str", profs))
        fun skill(key: String) = SheetLogic.SKILLS.first { it.key == key }
        assertEquals(7, SheetLogic.skillBonus(wizard, skill("arcana"), profs))
        assertEquals(10, SheetLogic.skillBonus(wizard, skill("history"), profs))
        assertEquals(2, SheetLogic.skillBonus(wizard, skill("stealth"), profs))
        assertTrue(SheetLogic.isSkilled(skill("history"), profs))
        assertEquals(11, SheetLogic.passivePerception(wizard, profs))
        assertEquals(14, SheetLogic.passivePerception(wizard, profs + "skill:perception"))
    }

    @Test
    fun everySkillHasAnAbility() {
        assertEquals(18, SheetLogic.SKILLS.size)
        val abilities = SheetLogic.ABILITIES.map { it.key }.toSet()
        assertTrue(SheetLogic.SKILLS.all { it.ability in abilities })
    }

    @Test
    fun coreStatsAndHeaderText() {
        assertEquals(listOf("AC" to "13", "INIT" to "+2", "SPEED" to "30", "PROF" to "+3"), SheetLogic.coreStats(wizard))
        assertEquals("Level 7 Half-Elf Wizard", SheetLogic.summaryLine(wizard))
        assertEquals("Level 1", SheetLogic.summaryLine(CharacterSheet()))
        assertNull(SheetLogic.conditionPill(emptyList()))
        assertEquals("Blessed", SheetLogic.conditionPill(listOf("Blessed")))
        assertEquals("Blessed +2", SheetLogic.conditionPill(listOf("Blessed", "Prone", "Poisoned")))
    }

    @Test
    fun attacksUseTheRightAbility() {
        val fighter = wizard.copy(strength = 16, dexterity = 14) // STR +3, DEX +2, proficiency +3
        val sword = SheetLogic.attackFor(fighter, 1, "Longsword", ItemDetails(category = 1, damage = "1d8 slashing"))!!
        assertEquals(6, sword.bonus)
        assertEquals("Melee · 1d8 slashing + 3", sword.meta)
        val bow = SheetLogic.attackFor(fighter, 2, "Longbow", ItemDetails(category = 1, damage = "1d8 piercing", properties = "Ammunition, Heavy"))!!
        assertEquals(5, bow.bonus)
        assertEquals("Ranged · 1d8 piercing + 2", bow.meta)
        val dagger = SheetLogic.attackFor(wizard, 3, "Dagger", ItemDetails(category = 1, damage = "1d4 piercing", properties = "Finesse, Light"))!!
        assertEquals(5, dagger.bonus) // DEX beats STR
        val staff = SheetLogic.attackFor(wizard, 4, "Quarterstaff", ItemDetails(category = 1, damage = "1d6"))!!
        assertEquals("1d6 − 1", staff.damage)
        assertNull(SheetLogic.attackFor(wizard, 5, "Rope", ItemDetails(category = 5)))
        assertNull(SheetLogic.attackFor(wizard, 6, "Odd sword", ItemDetails(category = 1)))
    }

    @Test
    fun aMagicWeaponAddsItsBonusToAttackAndDamage() {
        val fighter = wizard.copy(strength = 16) // STR +3, proficiency +3
        val sword = SheetLogic.attackFor(fighter, 1, "Longsword +2", ItemDetails(category = 1, damage = "1d8 slashing", magicBonus = 2))!!
        assertEquals(8, sword.bonus)
        assertEquals("1d8 slashing + 5", sword.damage)
        val staff = SheetLogic.attackFor(wizard, 2, "Staff +1", ItemDetails(category = 1, damage = "1d6", magicBonus = 1))!!
        assertEquals("1d6", staff.damage) // STR −1 and +1 cancel out
        assertEquals(9, SheetLogic.attackFor(fighter, 3, "Odd", ItemDetails(category = 1, damage = "1d6", magicBonus = 7))!!.bonus) // at most +3
    }

    @Test
    fun aMagicBonusIsOnlyKeptOnWeapons() {
        assertEquals(2, ItemDetails(category = 1, magicBonus = 2).cleaned().magicBonus)
        assertEquals(3, ItemDetails(category = 1, magicBonus = 9).cleaned().magicBonus)
        assertEquals(0, ItemDetails(category = 3, magicBonus = 2).cleaned().magicBonus)
        assertEquals("+1 · 1d8 slashing", ItemDetails(category = 1, damage = "1d8 slashing", magicBonus = 1).statLine())
    }

    @Test
    fun shortRestSpendsHitDiceAndHeals() {
        assertEquals(5, SheetLogic.hitDiceLeft(wizard))
        val rested = SheetLogic.shortRest(wizard, dice = 2, rolled = 7) // 7 + 2 × CON 1
        assertEquals(39, rested.currentHp)
        assertEquals(4, rested.hitDiceSpent)
        assertEquals(52, SheetLogic.shortRest(wizard, dice = 5, rolled = 30).currentHp) // stops at max
        assertEquals(5 + 2, SheetLogic.shortRest(wizard, dice = 9, rolled = 10).hitDiceSpent) // only the dice left
        assertEquals(wizard, SheetLogic.shortRest(wizard.copy(hitDiceSpent = 7), 1, 4).copy(hitDiceSpent = 2))
        val frail = wizard.copy(constitution = 6) // CON -2: a roll of 1 heals nothing, not less than nothing
        assertEquals(30, SheetLogic.shortRest(frail, 1, 1).currentHp)
        assertEquals(2..12, SheetLogic.rollRange(2, 6))
    }

    @Test
    fun longRestRestoresEverything() {
        val rested = SheetLogic.longRest(wizard)
        assertEquals(52, rested.currentHp)
        assertEquals(0, rested.tempHp)
        assertEquals(0, rested.hitDiceSpent)
        assertEquals(List(9) { 0 }, rested.spellSlotsUsed)
    }

    @Test
    fun notesSplitOnHeadings() {
        val text = "Owes Bob 5gp\n\n## Bonds\nSir Aldric saved me.\n\n## Leads\nThe innkeeper knows.\nAsk again."
        assertEquals(
            listOf(
                SheetLogic.Note("Notes", "Owes Bob 5gp"),
                SheetLogic.Note("Bonds", "Sir Aldric saved me."),
                SheetLogic.Note("Leads", "The innkeeper knows.\nAsk again."),
            ),
            SheetLogic.parseNotes(text),
        )
        assertEquals(emptyList<SheetLogic.Note>(), SheetLogic.parseNotes(""))
        assertEquals(emptyList<SheetLogic.Note>(), SheetLogic.parseNotes("## Goals\n   "))
    }

    @Test
    fun addNoteAppendsAHeadedNote() {
        assertEquals("## Goals\nFind the crypt", SheetLogic.addNote(null, "Goals", " Find the crypt "))
        val added = SheetLogic.addNote("Owes Bob 5gp\n", "Leads", "Ask the innkeeper")
        assertEquals("Owes Bob 5gp\n\n## Leads\nAsk the innkeeper", added)
        assertEquals(listOf("Notes", "Leads"), SheetLogic.parseNotes(added).map { it.heading })
    }

    @Test
    fun coinsInOrder() {
        val s = CharacterSheet(copper = 1, silver = 2, electrum = 3, gold = 4, platinum = 5)
        assertEquals(listOf("CP" to 1, "SP" to 2, "EP" to 3, "GP" to 4, "PP" to 5), SheetLogic.coins(s))
    }

    @Test
    fun gearLinesSayWhatMatters() {
        assertEquals("Weapon · 1d8 slashing", gearMeta(ItemDetails(category = 1, damage = "1d8 slashing")))
        assertEquals("Attunement · Wondrous · 2 / 3 charges", gearMeta(ItemDetails(category = 3, attunement = true, maxCharges = 3, charges = 2)))
        assertEquals("", gearMeta(ItemDetails()))
    }

    @Test
    fun newSheetFieldsSurviveTheLocalCache() {
        val s = wizard.copy(copper = 3, platinum = 1, proficiencies = listOf("save:int"))
        assertEquals(s, s.toData().toSheet())
    }

    @Test
    fun gearTabSaysStartingEquipmentComesWithACampaign() {
        // A wizard-made character's starting items are made when it first joins a campaign (#228).
        assertEquals(SheetLogic.STARTING_EQUIPMENT_LATER, SheetLogic.emptyGearText(inCampaign = false, madeInWizard = true))
        // Once it's in one, or for a name-only character, the usual empty text.
        assertEquals(SheetLogic.NO_ITEMS, SheetLogic.emptyGearText(inCampaign = true, madeInWizard = true))
        assertEquals(SheetLogic.NO_ITEMS, SheetLogic.emptyGearText(inCampaign = false, madeInWizard = false))
        assertEquals(SheetLogic.NO_ITEMS, SheetLogic.emptyGearText(inCampaign = true, madeInWizard = false))
    }

    // ---- Spell slots (#135) ----

    private val caster = wizard.copy(spellSlots = listOf(4, 3, 2, 0, 0, 0, 0, 0, 0), spellSlotsUsed = listOf(1, 3, 0, 0, 0, 0, 0, 0, 0))

    @Test
    fun slotRowsListOnlyTheLevelsTheClassHas() {
        assertEquals(
            listOf(SheetLogic.SlotRow(1, 4, 1), SheetLogic.SlotRow(2, 3, 3), SheetLogic.SlotRow(3, 2, 0)),
            SheetLogic.slotRows(caster),
        )
        assertTrue(SheetLogic.hasSpellSlots(caster))
        // A class without spellcasting, or a sheet from before the server sent slots, has none: no Spells tab.
        assertFalse(SheetLogic.hasSpellSlots(wizard.copy(spellSlots = List(9) { 0 })))
        assertFalse(SheetLogic.hasSpellSlots(wizard.copy(spellSlots = null, spellSlotsUsed = null)))
    }

    @Test
    fun slotsSpentNeverShowAboveTheTotal() {
        // After a level down, say, the server could still have more spent than the class now has.
        assertEquals(listOf(SheetLogic.SlotRow(1, 2, 2)), SheetLogic.slotRows(listOf(2, 0, 0, 0, 0, 0, 0, 0, 0), listOf(4, 1)))
    }

    @Test
    fun tappingAPipSpendsOrGetsBackFromTheLeft() {
        val row = SheetLogic.SlotRow(1, 4, 1)
        assertEquals(2, SheetLogic.usedAfterTap(row, 1))   // the first available pip spends one more
        assertEquals(4, SheetLogic.usedAfterTap(row, 3))   // the last spends every one before it too
        assertEquals(0, SheetLogic.usedAfterTap(row, 0))   // the spent pip gets it back
        val full = SheetLogic.SlotRow(2, 3, 3)
        assertEquals(1, SheetLogic.usedAfterTap(full, 1))  // a spent pip in the middle gets it and the ones after it back
    }

    @Test
    fun aTapChangesOnlyItsLevel() {
        assertEquals(listOf(1, 3, 2, 0, 0, 0, 0, 0, 0), SheetLogic.withSlotsUsed(caster, 3, 2).spellSlotsUsed)
        assertEquals(listOf(0, 0, 0, 0, 1, 0, 0, 0, 0), SheetLogic.withSlotsUsed(wizard.copy(spellSlotsUsed = null), 5, 1).spellSlotsUsed)
    }

    @Test
    fun theGmSeesSlotsLeftPerLevel() {
        assertEquals("Level 1: 3 of 4 left · Level 2: 0 of 3 left · Level 3: 2 of 2 left", SheetLogic.slotSummary(SheetLogic.slotRows(caster)))
        assertNull(SheetLogic.slotSummary(emptyList()))
    }

    @Test
    fun pactMagicSaysSlotsComeBackOnAShortRest() {
        assertTrue("short" in SheetLogic.slotRecovery(pactMagic = true))
        assertFalse("short" in SheetLogic.slotRecovery(pactMagic = false))
    }

    @Test
    fun anAttendeeRestsWithTheSameMaths() {
        val a = com.tudorEnterprises.bagofholding.dataModels.Attendee(
            characterId = 7, ownerUserId = 1, name = "Tarn", level = 3, currentHp = 10, maxHp = 28,
            hitDie = 10, hitDiceSpent = 1, constitution = 16,
        )
        val sheet = SheetLogic.restSheet(a)
        assertEquals(2, SheetLogic.hitDiceLeft(sheet))
        // 2d10 rolling 13, +3 Constitution per die: 19, capped at 28.
        assertEquals(18, SheetLogic.shortRestGain(sheet, 2, 13))
        assertEquals(LiveSessionLogic.hitDiceLine(a), "Hit Dice 2 of 3 left · d10")
    }

    @Test
    fun spellSlotsSurviveTheLocalCache() {
        assertEquals(caster.copy(pactMagic = true), caster.copy(pactMagic = true).toData().toSheet())
    }
}
