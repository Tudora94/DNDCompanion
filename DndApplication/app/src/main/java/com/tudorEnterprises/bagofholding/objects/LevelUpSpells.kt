package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice
import com.tudorEnterprises.bagofholding.wizard.DEFAULT_RULES_VERSION
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import com.tudorEnterprises.bagofholding.wizard.int
import com.tudorEnterprises.bagofholding.wizard.obj

/** A class's spellcasting at one level of its table: cantrips known, spells prepared, and the highest spell level it can cast. */
data class LevelSpellcasting(val cantrips: Int, val prepared: Int, val maxSpellLevel: Int)

/**
 * The spells a level up adds (#277): [cantrips] new cantrips and [spells] new spells of level 1 to [maxSpellLevel], from
 * [classKey]'s list. A Wizard adds 2 spells to the spellbook every level; [preparedRoom] says how many of the new
 * spells can be prepared straight away.
 */
data class LevelUpSpellPlan(
    val classKey: String,
    val cantrips: Int,
    val spells: Int,
    val maxSpellLevel: Int,
    val preparedRoom: Int,
) {
    val isEmpty get() = cantrips == 0 && spells == 0
}

object LevelUpSpells {
    private const val WIZARD_SPELLBOOK_PER_LEVEL = 2

    /** The class's table row for [level] (the `class-level` entry "<class>-<level>"), or null if it has no spellcasting. */
    fun spellcasting(entries: List<RulesEntryDto>, classKey: String, level: Int): LevelSpellcasting? {
        val sc = entries.firstOrNull { it.key == "$classKey-$level" }?.data?.obj("spellcasting") ?: return null
        val slots = sc.getAsJsonArray("slots")?.mapNotNull { runCatching { it.asInt }.getOrNull() }.orEmpty()
        return LevelSpellcasting(sc.int("cantrips", 0), sc.int("prepared", 0), slots.indexOfLast { it > 0 } + 1)
    }

    /**
     * What the level from [sheet]'s level to the next adds, comparing the table rows for the two levels. Null if the
     * character has no spellcasting class or the table doesn't have the new level.
     */
    fun plan(sheet: CharacterSheet, entries: List<RulesEntryDto>): LevelUpSpellPlan? {
        val cls = sheet.spellcastingClass?.takeIf { it.isNotBlank() } ?: return null
        val next = spellcasting(entries, cls, sheet.level + 1) ?: return null
        val now = spellcasting(entries, cls, sheet.level) ?: LevelSpellcasting(sheet.cantripsKnown ?: 0, sheet.preparedSpells ?: 0, 0)
        val newPrepared = (next.prepared - now.prepared).coerceAtLeast(0)
        val spells = if (cls == "wizard") WIZARD_SPELLBOOK_PER_LEVEL else newPrepared
        val preparedNow = sheet.spells.orEmpty().count { it.level > 0 && it.prepared }
        return LevelUpSpellPlan(
            classKey = cls,
            cantrips = (next.cantrips - now.cantrips).coerceAtLeast(0),
            spells = spells,
            maxSpellLevel = next.maxSpellLevel.coerceAtLeast(if (spells > 0) 1 else 0),
            preparedRoom = (next.prepared - preparedNow).coerceIn(0, spells),
        )
    }

    /** The spells to choose from: the class's cantrips, or its spells up to the new highest level, that the character doesn't have. */
    fun options(all: List<SrdSpell>, sheet: CharacterSheet, plan: LevelUpSpellPlan, cantrips: Boolean): List<SrdSpell> {
        val have = sheet.spells.orEmpty().map { it.key }.toSet()
        return all.filter { s ->
            plan.classKey in s.classes && s.key !in have &&
                (if (cantrips) s.level == 0 else s.level in 1..plan.maxSpellLevel)
        }.sortedWith(compareBy({ it.level }, { it.name.lowercase() }))
    }

    /** How many the player must choose: the plan's count, or fewer if there aren't that many to choose from. */
    fun needed(all: List<SrdSpell>, sheet: CharacterSheet, plan: LevelUpSpellPlan, cantrips: Boolean): Int =
        minOf(if (cantrips) plan.cantrips else plan.spells, options(all, sheet, plan, cantrips).size)

    /** True once every new cantrip and spell is chosen. */
    fun complete(all: List<SrdSpell>, sheet: CharacterSheet, plan: LevelUpSpellPlan, cantrips: List<String>, spells: List<String>): Boolean =
        cantrips.size >= needed(all, sheet, plan, true) && spells.size >= needed(all, sheet, plan, false)

    /** The new spells to send with the level: cantrips prepared, new spells prepared while there's room. */
    fun toAdd(plan: LevelUpSpellPlan, cantrips: List<String>, spells: List<String>): List<SpellChoice> =
        cantrips.map { SpellChoice(it, true) } + spells.mapIndexed { i, key -> SpellChoice(key, i < plan.preparedRoom) }
}

/** The spells and class tables a level up needs, cached for offline use. Null if the spells have never been downloaded. */
object LevelUpSpellRepository {
    data class Loaded(val spells: List<SrdSpell>, val classLevels: List<RulesEntryDto>)

    suspend fun load(context: Context, version: String = DEFAULT_RULES_VERSION): Loaded? {
        val spells = SrdSpellRepository.load(context, version)
        if (spells.isEmpty()) return null
        val levels = SrdKindCache.load(context, "class-level", version).entries
        if (levels.isEmpty()) return null
        return Loaded(spells, levels)
    }
}
