package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.CharacterSpell
import com.tudorEnterprises.bagofholding.wizard.DEFAULT_RULES_VERSION
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import com.tudorEnterprises.bagofholding.wizard.bool
import com.tudorEnterprises.bagofholding.wizard.int
import com.tudorEnterprises.bagofholding.wizard.str
import com.tudorEnterprises.bagofholding.wizard.strList
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One SRD 5.2.1 spell (`spell` kind, docs/rules-data.md). */
data class SrdSpell(
    val key: String,
    val name: String,
    /** 0 for a cantrip. */
    val level: Int,
    val school: String = "",
    /** Class keys, e.g. "wizard". */
    val classes: List<String> = emptyList(),
    val castingTime: String = "",
    val ritual: Boolean = false,
    val range: String = "",
    val components: String = "",
    val duration: String = "",
    val concentration: Boolean = false,
    val description: String = "",
    val higherLevel: String = "",
    val line: String = "",
)

/**
 * The spellbook (#136): the SRD spells, searching them, and the character's spells on the sheet's Spells tab (save DC,
 * attack bonus, how many they may know and prepare, and the tag each one shows).
 */
object SrdSpells {
    /** How many search matches are listed at once; typing more narrows them. */
    const val LIMIT = 30

    fun parse(entries: List<RulesEntryDto>?): List<SrdSpell> = entries.orEmpty()
        .filter { it.kind.isNullOrEmpty() || it.kind == "spell" }
        .mapNotNull { e ->
            val key = e.key?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = e.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val d = e.data ?: return@mapNotNull SrdSpell(key, name, 0)
            SrdSpell(
                key, name, d.int("level", 0).coerceIn(0, 9), d.str("school"), d.strList("classes"), d.str("castingTime"),
                d.bool("ritual"), d.str("range"), d.str("components"), d.str("duration"), d.bool("concentration"),
                d.str("description"), d.str("higherLevel"), d.str("line"),
            )
        }
        .sortedWith(compareBy({ it.level }, { it.name.lowercase() }))

    /**
     * Spells whose name contains [query] (any case). With [classKey], only that class's spells up to [maxLevel] (cantrips
     * included), listed even with no query; without it, a query is needed (there are over 300). Lowest level first, then
     * by name. The flag says there were more than [limit].
     */
    fun search(all: List<SrdSpell>, query: String, classKey: String?, maxLevel: Int, limit: Int = LIMIT): Pair<List<SrdSpell>, Boolean> {
        val q = query.trim()
        if (q.isEmpty() && classKey == null) return emptyList<SrdSpell>() to false
        val matches = all.filter { s ->
            (classKey == null || (classKey in s.classes && s.level <= maxLevel)) && (q.isEmpty() || s.name.contains(q, ignoreCase = true))
        }
        return matches.take(limit) to (matches.size > limit)
    }

    /**
     * Each spellcasting class's spellcasting ability in the SRD 5.2.1. RULES VERSION: the class data doesn't carry this
     * yet; if another rules version is added, it should come from there.
     */
    val SPELL_ABILITY = mapOf(
        "bard" to "cha", "cleric" to "wis", "druid" to "wis", "paladin" to "cha",
        "ranger" to "wis", "sorcerer" to "cha", "warlock" to "cha", "wizard" to "int",
    )

    fun spellAbility(sheet: CharacterSheet): String? = sheet.spellcastingClass?.let { SPELL_ABILITY[it] }

    /** 8 + proficiency bonus + spellcasting ability modifier; null when the class's ability isn't known. */
    fun saveDc(sheet: CharacterSheet): Int? = spellAbility(sheet)?.let { 8 + SheetLogic.proficiency(sheet) + SheetLogic.modifier(sheet, it) }

    /** Proficiency bonus + spellcasting ability modifier; null when the class's ability isn't known. */
    fun attackBonus(sheet: CharacterSheet): Int? = spellAbility(sheet)?.let { SheetLogic.proficiency(sheet) + SheetLogic.modifier(sheet, it) }

    /** The highest spell level the character has slots for; 0 with none. */
    fun maxSpellLevel(sheet: CharacterSheet): Int = (sheet.spellSlots ?: emptyList()).indexOfLast { it > 0 } + 1

    /** "Cantrips 2 of 4 · Prepared 3 of 9", leaving out a part the class doesn't have; null when it has neither. */
    fun countsLine(sheet: CharacterSheet): String? {
        val spells = sheet.spells.orEmpty()
        val parts = listOfNotNull(
            "Cantrips ${spells.count { it.level == 0 }} of ${sheet.cantripsKnown}".takeIf { sheet.cantripsKnown > 0 },
            "Prepared ${spells.count { it.level > 0 && it.prepared }} of ${sheet.preparedSpells}".takeIf { sheet.preparedSpells > 0 },
        )
        return parts.joinToString(" · ").ifEmpty { null }
    }

    /** What a spell on the sheet is: a known cantrip, prepared, in a Wizard's spellbook, or not prepared. */
    fun tag(spell: CharacterSpell, classKey: String?): String = when {
        spell.level == 0 -> "Known"
        spell.prepared -> "Prepared"
        classKey == "wizard" -> "In book"
        else -> "Not prepared"
    }

    /** The casting time without its conditions: "Reaction, which you take when …" reads "Reaction". */
    fun shortCastingTime(castingTime: String): String = castingTime.substringBefore(',').trim()

    /** A spell row's second line, as the canvas has it: "Cantrip · Action · 120 feet", "Action · Self · Concentration". */
    fun meta(spell: SrdSpell): String = listOfNotNull(
        "Cantrip".takeIf { spell.level == 0 },
        shortCastingTime(spell.castingTime).takeIf { it.isNotBlank() },
        spell.range.takeIf { it.isNotBlank() },
        "Concentration".takeIf { spell.concentration },
        "Ritual".takeIf { spell.ritual },
    ).joinToString(" · ")

    /** "Level 3 Evocation" or "Evocation cantrip". */
    fun levelLine(spell: SrdSpell): String {
        val school = spell.school.replaceFirstChar { it.uppercase() }
        return if (spell.level == 0) "$school cantrip".trim().replaceFirstChar { it.uppercase() } else "Level ${spell.level} $school".trim()
    }

    /** The class names a spell is on, e.g. "Sorcerer, Wizard". */
    fun classesLine(spell: SrdSpell): String = spell.classes.joinToString(", ") { it.replaceFirstChar { c -> c.uppercase() } }

    /** The character's spells with [spell] added (prepared unless said otherwise; a cantrip is always known), in sheet order. */
    fun added(spells: List<CharacterSpell>, spell: SrdSpell, prepared: Boolean = true): List<CharacterSpell> =
        sorted(spells.filter { it.key != spell.key } + CharacterSpell(spell.key, spell.name, spell.level, prepared || spell.level == 0))

    fun removed(spells: List<CharacterSpell>, key: String): List<CharacterSpell> = spells.filter { it.key != key }

    fun withPrepared(spells: List<CharacterSpell>, key: String, prepared: Boolean): List<CharacterSpell> =
        spells.map { if (it.key == key && it.level > 0) it.copy(prepared = prepared) else it }

    /** Cantrips first, then by level and name, as the server sends them. */
    fun sorted(spells: List<CharacterSpell>): List<CharacterSpell> = spells.sortedWith(compareBy({ it.level }, { it.name.lowercase() }))
}

/** The SRD spells, downloaded once a run and cached for offline use ([SrdKindCache]). */
object SrdSpellRepository {
    private val lock = Mutex()
    private var loaded: List<SrdSpell>? = null
    private var checkedOnline = false

    /** The spells, or an empty list if they've never been downloaded and the server can't be reached. */
    suspend fun load(context: Context, version: String = DEFAULT_RULES_VERSION): List<SrdSpell> = lock.withLock {
        loaded?.takeIf { checkedOnline }?.let { return@withLock it }
        val result = SrdKindCache.load(context, "spell", version)
        checkedOnline = result.checkedOnline
        SrdSpells.parse(result.entries).also { loaded = it }
    }
}
