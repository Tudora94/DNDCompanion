package com.tudorEnterprises.bagofholding.wizard

import android.content.Context
import com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice
import com.tudorEnterprises.bagofholding.objects.SrdKindCache
import com.tudorEnterprises.bagofholding.objects.SrdSpell
import com.tudorEnterprises.bagofholding.objects.SrdSpellRepository

/** How many cantrips a class knows and spells it prepares at level 1 (from its `class-level` entry). */
data class LevelOneSpellcasting(val cantrips: Int, val prepared: Int)

/** What the creator's Spells step needs: the SRD spells and each spellcasting class's level 1 counts. */
data class CreatorSpellData(val spells: List<SrdSpell>, val classes: Map<String, LevelOneSpellcasting>) {
    fun spell(key: String) = spells.firstOrNull { it.key == key }
}

/**
 * One set of spells to choose in the creator: [count] spells of [level], from the lists in [lists] (null: any class's),
 * Ritual spells only if [ritualOnly]. [from] limits the choice to spells already picked in another group (the Wizard
 * prepares from the spellbook). [prepared] says whether the chosen spells start prepared.
 */
data class SpellGroup(
    val id: String,
    val title: String,
    val count: Int,
    val level: Int,
    val lists: List<String>?,
    val prepared: Boolean,
    val ritualOnly: Boolean = false,
    val from: String? = null,
    val note: String = "",
)

/** A spell the character gets without choosing it, and where from (e.g. "High Elf"). */
data class GrantedSpell(val key: String, val source: String, val prepared: Boolean)

/**
 * Choosing spells in the character creator (#275), at level 1 in the SRD 5.2.1. The picks are kept in
 * [CharacterBuild.spellChoices] by group id; picks that no longer fit (the class or Magic Initiate list changed) are
 * ignored. RULES VERSION: the granted spells below follow the 2024 species and invocations.
 */
object CreatorSpells {
    const val CLASS_CANTRIPS = "class-cantrips"
    const val CLASS_SPELLS = "class-spells"
    const val WIZARD_PREPARED = "wizard-prepared"
    const val TOME_CANTRIPS = "tome-cantrips"
    const val TOME_RITUALS = "tome-rituals"
    private const val WIZARD_SPELLBOOK = 6

    /** Spells a species choice or an invocation gives (choice value to spell keys; the last flag: always prepared). */
    private val GRANTS: Map<String, List<Pair<String, Boolean>>> = mapOf(
        "drow" to listOf("dancing-lights" to true),
        "high-elf" to listOf("prestidigitation" to true),
        "wood-elf" to listOf("druidcraft" to true),
        "forest-gnome" to listOf("minor-illusion" to true, "speak-with-animals" to true),
        "rock-gnome" to listOf("mending" to true, "prestidigitation" to true),
        "abyssal" to listOf("poison-spray" to true),
        "chthonic" to listOf("chill-touch" to true),
        "infernal" to listOf("fire-bolt" to true),
        "armor-of-shadows" to listOf("mage-armor" to true),
        "pact-of-the-chain" to listOf("find-familiar" to true),
    )

    /** Reads the level 1 counts out of the `class-level` entries (keys like "wizard-1"). */
    fun parseClassLevels(entries: List<RulesEntryDto>?): Map<String, LevelOneSpellcasting> = entries.orEmpty()
        .filter { it.key?.endsWith("-1") == true }
        .mapNotNull { e ->
            val sc = e.data?.obj("spellcasting") ?: return@mapNotNull null
            val cls = e.data.str("class").ifEmpty { e.key!!.removeSuffix("-1") }
            cls to LevelOneSpellcasting(sc.int("cantrips", 0), sc.int("prepared", 0))
        }.toMap()

    fun granted(rules: RulesBook, build: CharacterBuild): List<GrantedSpell> {
        val list = mutableListOf<GrantedSpell>()
        val species = rules.speciesByKey(build.speciesKey)
        if (species?.key == "tiefling") list += GrantedSpell("thaumaturgy", "Tiefling", true)
        species?.choices?.forEach { c ->
            build.speciesChoices[c.key].orEmpty().forEach { picked ->
                val name = c.options.firstOrNull { it.key == picked }?.name ?: species.name
                GRANTS[picked]?.forEach { (key, prepared) -> list += GrantedSpell(key, name, prepared) }
            }
        }
        val cls = rules.classByKey(build.classKey)
        cls?.options?.forEach { o ->
            build.classOptions[o.key].orEmpty().forEach { picked ->
                val name = o.options.firstOrNull { it.key == picked }?.name ?: o.label
                GRANTS[picked]?.forEach { (key, prepared) -> list += GrantedSpell(key, name, prepared) }
            }
        }
        return list.distinctBy { it.key }
    }

    /** The groups of spells to choose, given the level 1 counts ([data] null: not loaded, so only groups needing no counts). */
    fun groups(rules: RulesBook, build: CharacterBuild, data: CreatorSpellData?): List<SpellGroup> {
        val out = mutableListOf<SpellGroup>()
        val cls = rules.classByKey(build.classKey)
        val counts = cls?.let { data?.classes?.get(it.key) }
        if (cls != null && counts != null) {
            val extraCantrip = build.classOptions.values.flatten().any { it == "thaumaturge" || it == "magician" }
            val cantrips = counts.cantrips + if (extraCantrip && counts.cantrips > 0) 1 else 0
            val lists = listOf(cls.key)
            if (cantrips > 0) out += SpellGroup(CLASS_CANTRIPS, "${cls.name} cantrips", cantrips, 0, lists, true)
            if (cls.key == "wizard") {
                out += SpellGroup(CLASS_SPELLS, "Spellbook: level 1 spells", WIZARD_SPELLBOOK, 1, lists, false,
                    note = "Your spellbook starts with $WIZARD_SPELLBOOK level 1 Wizard spells.")
                out += SpellGroup(WIZARD_PREPARED, "Prepared today", counts.prepared, 1, lists, true, from = CLASS_SPELLS,
                    note = "Choose which of your spellbook's spells are prepared. You can change them after a Long Rest.")
            } else if (counts.prepared > 0) {
                out += SpellGroup(CLASS_SPELLS, "${cls.name} level 1 spells", counts.prepared, 1, lists, true)
            }
        }
        for (source in listOf(FEAT_SOURCE_BACKGROUND, FEAT_SOURCE_SPECIES)) {
            val fc = WizardLogic.featChoice(build, source)?.takeIf { it.featKey == "magic-initiate" } ?: continue
            val list = fc.choices["spellList"].orEmpty().firstOrNull() ?: continue
            val listName = list.replaceFirstChar { it.uppercase() }
            out += SpellGroup(magicInitiate(source, 0), "Magic Initiate: $listName cantrips", 2, 0, listOf(list), true)
            out += SpellGroup(magicInitiate(source, 1), "Magic Initiate: a level 1 $listName spell", 1, 1, listOf(list), true,
                note = "Always prepared, and you can cast it once a day without a spell slot.")
        }
        if (build.classOptions.values.flatten().contains("pact-of-the-tome")) {
            out += SpellGroup(TOME_CANTRIPS, "Pact of the Tome: cantrips", 3, 0, null, true, note = "From any class's list.")
            out += SpellGroup(TOME_RITUALS, "Pact of the Tome: Ritual spells", 2, 1, null, true, ritualOnly = true,
                note = "Level 1 spells with the Ritual tag, from any class's list.")
        }
        return out
    }

    fun magicInitiate(source: String, level: Int) = "magic-initiate-$source-" + if (level == 0) "cantrips" else "spell"

    /** Whether the creator shows a Spells step: the character has spells to choose or gets some at level 1. */
    fun hasStep(rules: RulesBook, build: CharacterBuild): Boolean {
        val cls = rules.classByKey(build.classKey)
        val caster = cls != null && cls.key in com.tudorEnterprises.bagofholding.objects.SrdSpells.SPELL_ABILITY
        return caster || granted(rules, build).isNotEmpty() || groups(rules, build, null).isNotEmpty()
    }

    /** The spells [group] can choose from: its level and lists, not already granted or chosen in another group. */
    fun options(rules: RulesBook, build: CharacterBuild, data: CreatorSpellData, group: SpellGroup): List<SrdSpell> {
        if (group.from != null) {
            val source = picks(rules, build, data).getOrElse(group.from) { emptyList() }
            return source.mapNotNull { data.spell(it) }
        }
        val taken = granted(rules, build).map { it.key }.toSet() + picksOutside(rules, build, data, group.id)
        return data.spells.filter { s ->
            s.level == group.level && (group.lists == null || group.lists.any { it in s.classes }) &&
                (!group.ritualOnly || s.ritual) && s.key !in taken
        }
    }

    /** Every group's picks that still fit: on its list, at its level, not chosen twice, no more than its count. */
    fun picks(rules: RulesBook, build: CharacterBuild, data: CreatorSpellData): Map<String, List<String>> {
        val result = linkedMapOf<String, List<String>>()
        val used = granted(rules, build).map { it.key }.toMutableSet()
        for (g in groups(rules, build, data)) {
            val raw = build.spellChoices[g.id].orEmpty()
            val kept = if (g.from != null) {
                val book = result[g.from].orEmpty()
                raw.filter { it in book }
            } else {
                raw.filter { key ->
                    val s = data.spell(key)
                    s != null && s.level == g.level && (g.lists == null || g.lists.any { it in s.classes }) &&
                        (!g.ritualOnly || s.ritual) && key !in used
                }.also { used += it }
            }
            result[g.id] = kept.distinct().take(g.count)
        }
        return result
    }

    private fun picksOutside(rules: RulesBook, build: CharacterBuild, data: CreatorSpellData, groupId: String): Set<String> =
        picks(rules, build, data).filterKeys { it != groupId && it != WIZARD_PREPARED }.values.flatten().toSet()

    fun setPicks(build: CharacterBuild, groupId: String, picked: List<String>): CharacterBuild =
        build.copy(spellChoices = build.spellChoices + (groupId to picked))

    /** What's still to choose, for the review: one line per group short of its count. */
    fun open(rules: RulesBook, build: CharacterBuild, data: CreatorSpellData?): List<OpenChoice> {
        if (data == null || data.spells.isEmpty()) return emptyList()
        val picks = picks(rules, build, data)
        return groups(rules, build, data).mapNotNull { g ->
            val n = picks[g.id].orEmpty().size
            if (n >= g.count) null
            else OpenChoice(WizardStep.SPELLS, if (g.count == 1) "${g.title}: choose 1" else "${g.title}: choose ${g.count} ($n of ${g.count})")
        }
    }

    /** The spells to save with the new character, each once, and whether it's prepared. */
    fun toSave(rules: RulesBook, build: CharacterBuild, data: CreatorSpellData?): List<SpellChoice> {
        val out = linkedMapOf<String, Boolean>()
        granted(rules, build).forEach { out[it.key] = it.prepared }
        if (data != null) {
            val picks = picks(rules, build, data)
            val prepared = picks[WIZARD_PREPARED].orEmpty().toSet()
            groups(rules, build, data).filter { it.from == null }.forEach { g ->
                picks[g.id].orEmpty().forEach { key ->
                    val isPrepared = if (g.id == CLASS_SPELLS && rules.classByKey(build.classKey)?.key == "wizard") key in prepared else g.prepared
                    out[key] = (out[key] ?: false) || isPrepared
                }
            }
        }
        return out.map { (key, prepared) -> SpellChoice(key, prepared) }
    }
}

/** Loads what the Spells step needs (cached for offline use), or null if the spells have never been downloaded. */
object CreatorSpellRepository {
    suspend fun load(context: Context, version: String): CreatorSpellData? {
        val spells = SrdSpellRepository.load(context, version)
        if (spells.isEmpty()) return null
        val levels = SrdKindCache.load(context, "class-level", version)
        return CreatorSpellData(spells, CreatorSpells.parseClassLevels(levels.entries))
    }
}
