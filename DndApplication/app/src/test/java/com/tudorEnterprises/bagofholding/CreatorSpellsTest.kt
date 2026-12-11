package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice
import com.tudorEnterprises.bagofholding.objects.SrdSpell
import com.tudorEnterprises.bagofholding.wizard.CharacterBuild
import com.tudorEnterprises.bagofholding.wizard.CreatorSpellData
import com.tudorEnterprises.bagofholding.wizard.CreatorSpells
import com.tudorEnterprises.bagofholding.wizard.GetRulesResponse
import com.tudorEnterprises.bagofholding.wizard.LevelOneSpellcasting
import com.tudorEnterprises.bagofholding.wizard.RulesBook
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import com.tudorEnterprises.bagofholding.wizard.WizardLogic
import com.tudorEnterprises.bagofholding.wizard.WizardStep
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Choosing spells in the character creator (#275), against the real level 1 rules and a sample of SRD spells. */
class CreatorSpellsTest {
    private val rules: RulesBook = run {
        val text = javaClass.classLoader!!.getResource("srd-5.2.1-rules.json")!!.readText()
        val response = Gson().fromJson(text, GetRulesResponse::class.java)
        RulesBook.fromEntries(response.rulesVersion!!, response.revision!!, response.entries!!)
    }

    private fun sp(key: String, level: Int, vararg classes: String, ritual: Boolean = false) =
        SrdSpell(key, key.split('-').joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }, level, classes = classes.toList(), ritual = ritual)

    private val data = CreatorSpellData(
        spells = listOf(
            sp("fire-bolt", 0, "sorcerer", "wizard"), sp("light", 0, "bard", "cleric", "sorcerer", "wizard"),
            sp("mage-hand", 0, "bard", "sorcerer", "warlock", "wizard"), sp("minor-illusion", 0, "bard", "sorcerer", "warlock", "wizard"),
            sp("prestidigitation", 0, "sorcerer", "warlock", "wizard"), sp("ray-of-frost", 0, "sorcerer", "wizard"),
            sp("guidance", 0, "cleric", "druid"), sp("sacred-flame", 0, "cleric"), sp("thaumaturgy", 0, "cleric"),
            sp("spare-the-dying", 0, "cleric"), sp("druidcraft", 0, "druid"),
            sp("magic-missile", 1, "sorcerer", "wizard"), sp("shield", 1, "sorcerer", "wizard"), sp("sleep", 1, "bard", "sorcerer", "wizard"),
            sp("burning-hands", 1, "sorcerer", "wizard"), sp("mage-armor", 1, "sorcerer", "wizard"),
            sp("detect-magic", 1, "bard", "cleric", "druid", "paladin", "ranger", "sorcerer", "wizard", ritual = true),
            sp("identify", 1, "bard", "wizard", ritual = true), sp("find-familiar", 1, "wizard", ritual = true),
            sp("bless", 1, "cleric", "paladin"), sp("cure-wounds", 1, "bard", "cleric", "druid", "paladin", "ranger"),
            sp("healing-word", 1, "bard", "cleric", "druid"), sp("fireball", 3, "sorcerer", "wizard"),
        ),
        classes = mapOf(
            "wizard" to LevelOneSpellcasting(3, 4), "cleric" to LevelOneSpellcasting(3, 4), "warlock" to LevelOneSpellcasting(2, 2),
            "paladin" to LevelOneSpellcasting(0, 2),
        ),
    )

    private fun choose(cls: String, bg: String, species: String, vararg speciesPicks: Pair<String, String>): CharacterBuild {
        var b = WizardLogic.selectClass(CharacterBuild(), rules, cls)
        b = WizardLogic.selectBackground(b, rules, bg)
        b = WizardLogic.selectSpecies(b, rules, species)
        val sp = rules.speciesByKey(species)!!
        speciesPicks.forEach { (choice, pick) -> b = WizardLogic.setSpeciesChoice(b, sp.choices.first { it.key == choice }, listOf(pick)) }
        return b
    }

    /** A High Elf Wizard (Sage, so Magic Initiate on the Wizard list). */
    private fun highElfWizard() = choose("wizard", "sage", "elf", "lineage" to "high-elf")

    @Test
    fun readsTheLevelOneCountsFromTheClassTables() {
        val entries = listOf(
            RulesEntryDto("class-level", "wizard-1", "Wizard 1", data = JsonParser.parseString("""{"class":"wizard","level":1,"spellcasting":{"cantrips":3,"prepared":4,"slots":[2]}}""").asJsonObject),
            RulesEntryDto("class-level", "wizard-2", "Wizard 2", data = JsonParser.parseString("""{"class":"wizard","level":2,"spellcasting":{"cantrips":3,"prepared":5}}""").asJsonObject),
            RulesEntryDto("class-level", "fighter-1", "Fighter 1", data = JsonParser.parseString("""{"class":"fighter","level":1}""").asJsonObject),
        )
        assertEquals(mapOf("wizard" to LevelOneSpellcasting(3, 4)), CreatorSpells.parseClassLevels(entries))
    }

    @Test
    fun speciesAndInvocationsGiveTheirSpells() {
        assertEquals(listOf("prestidigitation"), CreatorSpells.granted(rules, highElfWizard()).map { it.key })
        val tiefling = choose("fighter", "soldier", "tiefling", "legacy" to "infernal")
        assertEquals(listOf("thaumaturgy", "fire-bolt"), CreatorSpells.granted(rules, tiefling).map { it.key })
        assertEquals("Infernal", CreatorSpells.granted(rules, tiefling)[1].source)
        val gnome = choose("fighter", "soldier", "gnome", "lineage" to "forest-gnome")
        assertEquals(listOf("minor-illusion", "speak-with-animals"), CreatorSpells.granted(rules, gnome).map { it.key })
        val chain = highElfWizard().let { WizardLogic.selectClass(it, rules, "warlock") }
            .let { it.copy(classOptions = mapOf("eldritch-invocation" to listOf("pact-of-the-chain"))) }
        assertTrue(CreatorSpells.granted(rules, chain).any { it.key == "find-familiar" && it.source == "Pact of the Chain" })
    }

    @Test
    fun aWizardChoosesCantripsASpellbookAndWhatsPrepared() {
        val groups = CreatorSpells.groups(rules, highElfWizard(), data)
        assertEquals(
            listOf(CreatorSpells.CLASS_CANTRIPS to 3, CreatorSpells.CLASS_SPELLS to 6, CreatorSpells.WIZARD_PREPARED to 4,
                "magic-initiate-background-cantrips" to 2, "magic-initiate-background-spell" to 1),
            groups.map { it.id to it.count },
        )
        assertEquals("Wizard cantrips", groups[0].title)
        assertEquals("Magic Initiate: a level 1 Wizard spell", groups[4].title)
    }

    @Test
    fun aThaumaturgeClericKnowsOneMoreCantrip() {
        val cleric = choose("cleric", "acolyte", "dwarf")
        assertEquals(3, CreatorSpells.groups(rules, cleric, data).first { it.id == CreatorSpells.CLASS_CANTRIPS }.count)
        val thaumaturge = cleric.copy(classOptions = mapOf("divine-order" to listOf("thaumaturge")))
        assertEquals(4, CreatorSpells.groups(rules, thaumaturge, data).first { it.id == CreatorSpells.CLASS_CANTRIPS }.count)
        assertEquals(4, CreatorSpells.groups(rules, cleric, data).first { it.id == CreatorSpells.CLASS_SPELLS }.count)
    }

    @Test
    fun aPaladinHasNoCantripsAndPactOfTheTomeAddsAnyClassesSpells() {
        val paladin = choose("paladin", "soldier", "human")
        assertEquals(listOf(CreatorSpells.CLASS_SPELLS), CreatorSpells.groups(rules, paladin, data).map { it.id })
        val tome = choose("warlock", "sage", "human").copy(classOptions = mapOf("eldritch-invocation" to listOf("pact-of-the-tome")))
        val rituals = CreatorSpells.groups(rules, tome, data).first { it.id == CreatorSpells.TOME_RITUALS }
        assertEquals(listOf("detect-magic", "find-familiar", "identify"), CreatorSpells.options(rules, tome, data, rituals).map { it.key }.sorted())
    }

    @Test
    fun theSpellsStepIsOnlyForCharactersWithSpells() {
        val fighter = choose("fighter", "soldier", "human")
        assertFalse(CreatorSpells.hasStep(rules, fighter))
        assertFalse(WizardStep.SPELLS in WizardStep.steps(rules, fighter))
        assertTrue(CreatorSpells.hasStep(rules, choose("fighter", "soldier", "tiefling")))
        assertTrue(CreatorSpells.hasStep(rules, choose("fighter", "sage", "human")))
        assertTrue(WizardStep.SPELLS in WizardStep.steps(rules, highElfWizard()))
        assertEquals(WizardStep.entries.size, WizardStep.steps(rules, highElfWizard()).size)
    }

    @Test
    fun optionsLeaveOutGrantedAndAlreadyChosenSpells() {
        var b = highElfWizard()
        val groups = CreatorSpells.groups(rules, b, data)
        val cantrips = groups.first { it.id == CreatorSpells.CLASS_CANTRIPS }
        val options = CreatorSpells.options(rules, b, data, cantrips).map { it.key }
        assertFalse("prestidigitation" in options)
        assertFalse("guidance" in options)
        assertTrue("fire-bolt" in options)
        b = CreatorSpells.setPicks(b, "magic-initiate-background-cantrips", listOf("fire-bolt"))
        assertFalse("fire-bolt" in CreatorSpells.options(rules, b, data, cantrips).map { it.key })
        b = CreatorSpells.setPicks(b, CreatorSpells.CLASS_SPELLS, listOf("magic-missile", "shield"))
        val prepared = groups.first { it.id == CreatorSpells.WIZARD_PREPARED }
        assertEquals(listOf("magic-missile", "shield"), CreatorSpells.options(rules, b, data, prepared).map { it.key })
    }

    @Test
    fun picksThatNoLongerFitAreIgnored() {
        var b = CreatorSpells.setPicks(highElfWizard(), CreatorSpells.CLASS_CANTRIPS, listOf("fire-bolt", "prestidigitation", "guidance", "fireball"))
        assertEquals(listOf("fire-bolt"), CreatorSpells.picks(rules, b, data)[CreatorSpells.CLASS_CANTRIPS])
        b = CreatorSpells.setPicks(b, CreatorSpells.WIZARD_PREPARED, listOf("shield"))
        assertEquals(emptyList<String>(), CreatorSpells.picks(rules, b, data)[CreatorSpells.WIZARD_PREPARED])
        b = CreatorSpells.setPicks(b, "magic-initiate-background-spell", listOf("sleep"))
        val cleric = WizardLogic.selectClass(b, rules, "cleric")
        assertEquals(mapOf("magic-initiate-background-spell" to listOf("sleep")), cleric.spellChoices)
    }

    @Test
    fun openChoicesListWhatsLeftOnlyOnceTheSpellsHaveLoaded() {
        val b = CreatorSpells.setPicks(highElfWizard(), CreatorSpells.CLASS_CANTRIPS, listOf("fire-bolt"))
        val open = CreatorSpells.open(rules, b, data)
        assertEquals(WizardStep.SPELLS, open.first().step)
        assertEquals("Wizard cantrips: choose 3 (1 of 3)", open.first().message)
        assertTrue(open.any { it.message == "Magic Initiate: a level 1 Wizard spell: choose 1" })
        assertEquals(emptyList<Any>(), CreatorSpells.open(rules, b, null))
        assertTrue(WizardLogic.openChoices(rules, b, "Mira", data).any { it.step == WizardStep.SPELLS })
        assertFalse(WizardLogic.openChoices(rules, b, "Mira").any { it.step == WizardStep.SPELLS })
    }

    @Test
    fun theSpellsSavedIncludeGrantedOnesAndTheWizardsPreparedFlags() {
        var b = highElfWizard()
        b = CreatorSpells.setPicks(b, CreatorSpells.CLASS_CANTRIPS, listOf("fire-bolt", "light", "mage-hand"))
        b = CreatorSpells.setPicks(b, CreatorSpells.CLASS_SPELLS, listOf("magic-missile", "shield", "sleep", "burning-hands", "mage-armor", "detect-magic"))
        b = CreatorSpells.setPicks(b, CreatorSpells.WIZARD_PREPARED, listOf("magic-missile", "shield", "sleep", "mage-armor"))
        b = CreatorSpells.setPicks(b, "magic-initiate-background-cantrips", listOf("minor-illusion", "ray-of-frost"))
        b = CreatorSpells.setPicks(b, "magic-initiate-background-spell", listOf("identify"))
        assertEquals(emptyList<Any>(), CreatorSpells.open(rules, b, data))
        val saved = CreatorSpells.toSave(rules, b, data)
        assertEquals(13, saved.size)
        assertEquals(SpellChoice("prestidigitation", true), saved.first())
        assertEquals(SpellChoice("burning-hands", false), saved.first { it.key == "burning-hands" })
        assertEquals(SpellChoice("shield", true), saved.first { it.key == "shield" })
        assertEquals(SpellChoice("identify", true), saved.first { it.key == "identify" })
        assertEquals(listOf(SpellChoice("prestidigitation", true)), CreatorSpells.toSave(rules, b, null))
    }

    @Test
    fun magicInitiateCanComeFromTheBackground() {
        val b = choose("fighter", "acolyte", "human")
        val groups = CreatorSpells.groups(rules, b, data)
        assertEquals(listOf("Magic Initiate: Cleric cantrips", "Magic Initiate: a level 1 Cleric spell"), groups.map { it.title })
        assertEquals(listOf("guidance", "light", "sacred-flame", "spare-the-dying", "thaumaturgy"),
            CreatorSpells.options(rules, b, data, groups[0]).map { it.key }.sorted())
    }
}
