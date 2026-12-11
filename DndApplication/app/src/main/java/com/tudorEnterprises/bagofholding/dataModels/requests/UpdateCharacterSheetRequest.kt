package com.tudorEnterprises.bagofholding.dataModels.requests

import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet

/** Spends or gets back spell slots at one spell level (1-9): [used] is how many are now spent. */
data class SetSpellSlotsUsedRequest(val userId: Int, val characterId: Int, val level: Int, val used: Int)

/** Replaces a character's spells (#136). */
data class SetCharacterSpellsRequest(val userId: Int, val characterId: Int, val spells: List<SpellChoice>)

data class SpellChoice(val key: String, val prepared: Boolean)

data class UpdateCharacterSheetRequest(
    val userId: Int,
    val updateTime: Long,
    val characterId: Int,
    val className: String,
    val race: String,
    val level: Int,
    val maxHp: Int,
    val currentHp: Int,
    val tempHp: Int,
    val armorClass: Int,
    val speed: Int,
    val strength: Int,
    val dexterity: Int,
    val constitution: Int,
    val intelligence: Int,
    val wisdom: Int,
    val charisma: Int,
    val gold: Int,
    val conditions: List<String>,
    val notes: String,
    val hitDiceSpent: Int,
    val copper: Int,
    val silver: Int,
    val electrum: Int,
    val platinum: Int,
    /** Null leaves the stored list as it is. */
    val proficiencies: List<String>?,
    /** Null leaves the spent slots as they are; a long rest sends all zeros. */
    val spellSlotsUsed: List<Int>? = null,
) {
    companion object {
        fun from(sheet: CharacterSheet, userId: Int, updateTime: Long, spellSlotsUsed: List<Int>? = null) = UpdateCharacterSheetRequest(
            userId, updateTime, sheet.characterId, sheet.className, sheet.race, sheet.level, sheet.maxHp,
            sheet.currentHp, sheet.tempHp, sheet.armorClass, sheet.speed, sheet.strength, sheet.dexterity,
            sheet.constitution, sheet.intelligence, sheet.wisdom, sheet.charisma, sheet.gold,
            sheet.conditions ?: emptyList(), sheet.notes ?: "",
            sheet.hitDiceSpent, sheet.copper, sheet.silver, sheet.electrum, sheet.platinum, sheet.proficiencies,
            spellSlotsUsed,
        )
    }
}
