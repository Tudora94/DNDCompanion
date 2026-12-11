package com.tudorEnterprises.bagofholding.dataModels

/** A character sheet, matching the server's CharacterSheetModel. */
data class CharacterSheet(
    val characterId: Int = 0,
    val className: String = "",
    val race: String = "",
    val level: Int = 1,
    val maxHp: Int = 0,
    val currentHp: Int = 0,
    val tempHp: Int = 0,
    val armorClass: Int = 10,
    val speed: Int = 30,
    val strength: Int = 10,
    val dexterity: Int = 10,
    val constitution: Int = 10,
    val intelligence: Int = 10,
    val wisdom: Int = 10,
    val charisma: Int = 10,
    val gold: Int = 0,
    val conditions: List<String>? = emptyList(),
    val notes: String? = "",
    val updateTime: Long = 0,
    /** False until the player first saves the sheet. */
    val exists: Boolean = false,
    /** The class's Hit Die, worked out by the server (8 if it doesn't know the class). */
    val hitDie: Int = 8,
    /** Hit Dice spent on short rests; a long rest gives them back. */
    val hitDiceSpent: Int = 0,
    val copper: Int = 0,
    val silver: Int = 0,
    val electrum: Int = 0,
    val platinum: Int = 0,
    /** Proficiencies set by hand ("save:wis", "skill:arcana", "expertise:stealth"). Null: use the build's. */
    val proficiencies: List<String>? = null,
    /** The GM has awarded a level that hasn't been taken yet (set by the server; never sent back). */
    val levelUpPending: Boolean = false,
    /** The class's spell slots at each spell level, 1 to 9, at this character's level (set by the server). */
    val spellSlots: List<Int>? = null,
    /** Slots spent at each spell level, 1 to 9. Changed one level at a time through SetSpellSlotsUsed. */
    val spellSlotsUsed: List<Int>? = null,
    /** Warlock Pact Magic: the slots also come back on a short rest. */
    val pactMagic: Boolean = false,
    /** The class whose level table gave the slots, e.g. "wizard" (set by the server; null if it doesn't know it). */
    val spellcastingClass: String? = null,
    /** How many cantrips the class knows, and how many spells it can prepare, at this level (set by the server). */
    val cantripsKnown: Int = 0,
    val preparedSpells: Int = 0,
    /** The character's spells (#136), cantrips first. Changed through SetCharacterSpells, never in a sheet save. */
    val spells: List<CharacterSpell>? = null,
)

/** One of a character's spells: an SRD spell's key, with its name and level from the server, and whether it's prepared. */
data class CharacterSpell(val key: String = "", val name: String = "", val level: Int = 0, val prepared: Boolean = false)
