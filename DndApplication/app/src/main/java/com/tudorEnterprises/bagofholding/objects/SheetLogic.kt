package com.tudorEnterprises.bagofholding.objects

import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.ItemCategory
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails

/**
 * The character sheet's rules arithmetic and wording (SRD 5.2.1): saving throws, skills, attacks, rests and notes.
 * Pure functions, so they're unit tested on the JVM.
 */
object SheetLogic {
    data class Ability(val key: String, val short: String)
    data class Skill(val key: String, val name: String, val ability: String)

    val ABILITIES = listOf(
        Ability("str", "STR"), Ability("dex", "DEX"), Ability("con", "CON"),
        Ability("int", "INT"), Ability("wis", "WIS"), Ability("cha", "CHA"),
    )

    /** The 18 skills, keyed as the rules data keys them. */
    val SKILLS = listOf(
        Skill("acrobatics", "Acrobatics", "dex"), Skill("animal-handling", "Animal Handling", "wis"),
        Skill("arcana", "Arcana", "int"), Skill("athletics", "Athletics", "str"),
        Skill("deception", "Deception", "cha"), Skill("history", "History", "int"),
        Skill("insight", "Insight", "wis"), Skill("intimidation", "Intimidation", "cha"),
        Skill("investigation", "Investigation", "int"), Skill("medicine", "Medicine", "wis"),
        Skill("nature", "Nature", "int"), Skill("perception", "Perception", "wis"),
        Skill("performance", "Performance", "cha"), Skill("persuasion", "Persuasion", "cha"),
        Skill("religion", "Religion", "int"), Skill("sleight-of-hand", "Sleight of Hand", "dex"),
        Skill("stealth", "Stealth", "dex"), Skill("survival", "Survival", "wis"),
    )

    /** Headings for notes, as the canvas offers them. */
    val NOTE_HEADINGS = listOf("Backstory", "Bonds", "Leads", "Goals", "Other")

    fun score(sheet: CharacterSheet, ability: String): Int = when (ability) {
        "str" -> sheet.strength
        "dex" -> sheet.dexterity
        "con" -> sheet.constitution
        "int" -> sheet.intelligence
        "wis" -> sheet.wisdom
        else -> sheet.charisma
    }

    fun modifier(sheet: CharacterSheet, ability: String): Int = CharacterMath.abilityModifier(score(sheet, ability))

    fun proficiency(sheet: CharacterSheet): Int = CharacterMath.proficiencyBonus(sheet.level)

    /** Proficiency keys from the creation wizard: its saves, skills and expertise. */
    fun fromBuild(saves: List<String>, skills: List<String>, expertise: List<String>): Set<String> =
        saves.map { "save:$it" }.toSet() + skills.map { "skill:$it" } + expertise.map { "expertise:$it" }

    /** The proficiencies the sheet uses: the ones set by hand if there are any, else the build's, else none. */
    fun effective(sheet: CharacterSheet, build: Set<String>?): Set<String> =
        sheet.proficiencies?.toSet() ?: build ?: emptySet()

    fun saveBonus(sheet: CharacterSheet, ability: String, profs: Set<String>): Int =
        modifier(sheet, ability) + if ("save:$ability" in profs) proficiency(sheet) else 0

    /** Proficient skills add the proficiency bonus; expertise adds it twice. */
    fun skillBonus(sheet: CharacterSheet, skill: Skill, profs: Set<String>): Int {
        val times = when {
            "expertise:${skill.key}" in profs -> 2
            "skill:${skill.key}" in profs -> 1
            else -> 0
        }
        return modifier(sheet, skill.ability) + times * proficiency(sheet)
    }

    fun isSkilled(skill: Skill, profs: Set<String>) = "skill:${skill.key}" in profs || "expertise:${skill.key}" in profs

    fun passivePerception(sheet: CharacterSheet, profs: Set<String>): Int =
        10 + skillBonus(sheet, SKILLS.first { it.key == "perception" }, profs)

    /** AC, Initiative, Speed, Proficiency: the row under the HP card. */
    fun coreStats(sheet: CharacterSheet): List<Pair<String, String>> = listOf(
        "AC" to sheet.armorClass.toString(),
        "INIT" to CharacterMath.formatModifier(modifier(sheet, "dex")),
        "SPEED" to sheet.speed.toString(),
        "PROF" to CharacterMath.formatModifier(proficiency(sheet)),
    )

    /** "Level 7 Half-Elf Wizard". */
    fun summaryLine(sheet: CharacterSheet): String =
        listOf("Level ${sheet.level}", sheet.race, sheet.className).filter { it.isNotBlank() }.joinToString(" ")

    /** The header pill: "Blessed", or "Blessed +2" for three conditions. Null with none. */
    fun conditionPill(conditions: List<String>?): String? {
        val list = conditions.orEmpty()
        return when (list.size) {
            0 -> null
            1 -> list[0]
            else -> "${list[0]} +${list.size - 1}"
        }
    }

    // ---- Attacks ------------------------------------------------------------------------------------------------

    data class Attack(val itemId: Int, val name: String, val meta: String, val bonus: Int, val damage: String)

    /**
     * An attack for a weapon the character holds: a weapon with damage dice. Ranged weapons (Ammunition) use DEX,
     * Finesse ones the better of STR and DEX, the rest STR. Proficiency is assumed, as most characters are proficient
     * with the weapons they carry. A magic weapon's bonus (+1 to +3) adds to both the attack and the damage.
     */
    fun attackFor(sheet: CharacterSheet, itemId: Int, name: String, details: ItemDetails): Attack? {
        if (ItemCategory.fromValue(details.category) != ItemCategory.Weapon) return null
        val damage = details.damage?.trim().orEmpty()
        if (damage.isEmpty()) return null
        val props = details.properties.orEmpty().lowercase()
        val ranged = "ammunition" in props
        val ability = when {
            ranged -> "dex"
            "finesse" in props -> if (modifier(sheet, "dex") > modifier(sheet, "str")) "dex" else "str"
            else -> "str"
        }
        val magic = details.magicBonus.coerceIn(0, 3)
        val mod = modifier(sheet, ability) + magic
        val damageText = if (mod == 0) damage else "$damage ${if (mod > 0) "+" else "−"} ${kotlin.math.abs(mod)}"
        val meta = listOf(if (ranged) "Ranged" else "Melee", damageText).joinToString(" · ")
        return Attack(itemId, name, meta, mod + proficiency(sheet), damageText)
    }

    // ---- Hit Dice and rests ------------------------------------------------------------------------------------

    fun hitDiceLeft(sheet: CharacterSheet): Int = (sheet.level - sheet.hitDiceSpent).coerceIn(0, sheet.level)

    /**
     * A short rest spending [dice] Hit Dice that rolled [rolled] in total: each die also adds the Constitution
     * modifier (at least 0 per die). HP can't go over the maximum.
     */
    fun shortRest(sheet: CharacterSheet, dice: Int, rolled: Int): CharacterSheet {
        val n = dice.coerceIn(0, hitDiceLeft(sheet))
        if (n == 0) return sheet
        val gain = maxOf(0, rolled + n * modifier(sheet, "con"))
        val ceiling = if (sheet.maxHp > 0) sheet.maxHp else Int.MAX_VALUE
        return sheet.copy(currentHp = (sheet.currentHp + gain).coerceAtMost(ceiling), hitDiceSpent = sheet.hitDiceSpent + n)
    }

    /** What a short rest would heal, for the sheet's button label. */
    fun shortRestGain(sheet: CharacterSheet, dice: Int, rolled: Int): Int =
        shortRest(sheet, dice, rolled).currentHp - sheet.currentHp

    /**
     * A long rest: full HP, temporary HP gone, and every spent Hit Die and spell slot back (SRD 5.2.1).
     * RULES VERSION: the 2014 rules give back only half the Hit Dice (at least one). If a 2014 option is added, this
     * and SessionSql.LongRest on the server must follow the character's rules version (docs/decisions.md).
     */
    fun longRest(sheet: CharacterSheet): CharacterSheet =
        sheet.copy(currentHp = sheet.maxHp, tempHp = 0, hitDiceSpent = 0, spellSlotsUsed = NO_SLOTS_USED)

    // ---- Spell slots (#135) --------------------------------------------------------------------------------------

    /** Nothing spent at any of the nine spell levels: what a long rest sends. */
    val NO_SLOTS_USED: List<Int> = List(9) { 0 }

    /** One spell level's slots: [total] from the class, [used] spent (never more than [total]). */
    data class SlotRow(val level: Int, val total: Int, val used: Int) {
        val left get() = total - used
    }

    /** The spell levels the class has slots at, lowest first. Empty for a class without spellcasting. */
    fun slotRows(slots: List<Int>?, used: List<Int>?): List<SlotRow> =
        (0 until 9).mapNotNull { i ->
            val total = slots?.getOrNull(i)?.coerceIn(0, 9) ?: 0
            if (total == 0) null else SlotRow(i + 1, total, (used?.getOrNull(i) ?: 0).coerceIn(0, total))
        }

    fun slotRows(sheet: CharacterSheet): List<SlotRow> = slotRows(sheet.spellSlots, sheet.spellSlotsUsed)

    fun hasSpellSlots(sheet: CharacterSheet): Boolean = slotRows(sheet).isNotEmpty()

    /** The Spells tab shows for a class with spell slots or cantrips, or a character who has spells anyway (#136). */
    fun hasSpellsTab(sheet: CharacterSheet): Boolean = hasSpellSlots(sheet) || sheet.cantripsKnown > 0 || !sheet.spells.isNullOrEmpty()

    /**
     * How many slots are spent after tapping pip [index] (0 = the first): pips fill from the left, so tapping a spent
     * one gets it and every one after it back, and tapping an available one spends it and every one before it.
     */
    fun usedAfterTap(row: SlotRow, index: Int): Int = if (index < row.used) index else (index + 1).coerceAtMost(row.total)

    /** The sheet with [level]'s spent slots set to [used]: the screen shows it straight away while it saves. */
    fun withSlotsUsed(sheet: CharacterSheet, level: Int, used: Int): CharacterSheet {
        val list = (sheet.spellSlotsUsed ?: NO_SLOTS_USED).let { if (it.size == 9) it.toMutableList() else NO_SLOTS_USED.toMutableList() }
        list[level - 1] = used.coerceIn(0, 9)
        return sheet.copy(spellSlotsUsed = list)
    }

    /** "Level 1: 3 of 4 left · Level 2: 2 of 2 left" for the GM's view of a player, or null without slots. */
    fun slotSummary(rows: List<SlotRow>): String? =
        rows.takeIf { it.isNotEmpty() }?.joinToString(" · ") { "Level ${it.level}: ${it.left} of ${it.total} left" }

    /** What the Spells tab says about when the slots come back. */
    fun slotRecovery(pactMagic: Boolean): String =
        if (pactMagic) "Pact Magic: your slots come back on a short or long rest." else "Your slots come back on a long rest."

    /**
     * A live attendee as a sheet, for spending Hit Dice in the GM's short rest with the same maths and sheet as the
     * character sheet's own short rest.
     */
    fun restSheet(a: com.tudorEnterprises.bagofholding.dataModels.Attendee): CharacterSheet = CharacterSheet(
        characterId = a.characterId, className = a.className ?: "", level = a.level, maxHp = a.maxHp, currentHp = a.currentHp,
        tempHp = a.tempHp, constitution = a.constitution, hitDie = a.hitDie, hitDiceSpent = a.hitDiceSpent,
        spellSlots = a.spellSlots, spellSlotsUsed = a.spellSlotsUsed, pactMagic = a.pactMagic, exists = true,
    )

    /** The lowest and highest a roll of [dice] Hit Dice can be. */
    fun rollRange(dice: Int, hitDie: Int): IntRange = dice..(dice * hitDie)

    // ---- Notes ---------------------------------------------------------------------------------------------------

    data class Note(val heading: String, val body: String)

    /**
     * Notes are one text, so older apps and the GM still read them as they are. A line "## Heading" starts a headed
     * note; anything before the first heading is shown under "Notes".
     */
    fun parseNotes(text: String?): List<Note> {
        val notes = mutableListOf<Note>()
        var heading = "Notes"
        val body = StringBuilder()
        fun flush() {
            val b = body.toString().trim()
            if (b.isNotEmpty()) notes += Note(heading, b)
            body.clear()
        }
        text.orEmpty().lines().forEach { line ->
            if (line.startsWith("## ")) {
                flush()
                heading = line.removePrefix("## ").trim().ifEmpty { "Notes" }
            } else {
                body.appendLine(line)
            }
        }
        flush()
        return notes
    }

    /** Adds a headed note at the end. */
    fun addNote(text: String?, heading: String, body: String): String {
        val existing = text.orEmpty().trimEnd()
        val note = "## ${heading.trim()}\n${body.trim()}"
        return if (existing.isEmpty()) note else "$existing\n\n$note"
    }

    // ---- Gear ----------------------------------------------------------------------------------------------------

    const val NO_ITEMS = "No items yet. Items the GM gives you, or that you add, show here."
    const val STARTING_EQUIPMENT_LATER = "Your starting equipment arrives when you join a campaign."

    /**
     * What the Gear tab says with no items. A character made in the creation wizard gets its starting equipment when
     * it first joins a campaign (#228), so until then it says so; name-only characters have none to wait for.
     */
    fun emptyGearText(inCampaign: Boolean, madeInWizard: Boolean): String =
        if (!inCampaign && madeInWizard) STARTING_EQUIPMENT_LATER else NO_ITEMS

    // ---- Coins ---------------------------------------------------------------------------------------------------

    fun coins(sheet: CharacterSheet): List<Pair<String, Int>> = listOf(
        "CP" to sheet.copper, "SP" to sheet.silver, "EP" to sheet.electrum, "GP" to sheet.gold, "PP" to sheet.platinum,
    )
}
