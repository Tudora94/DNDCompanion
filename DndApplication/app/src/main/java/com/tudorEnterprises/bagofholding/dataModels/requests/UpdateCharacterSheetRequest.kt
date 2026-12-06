package com.tudorEnterprises.bagofholding.dataModels.requests

import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet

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
) {
    companion object {
        fun from(sheet: CharacterSheet, userId: Int, updateTime: Long) = UpdateCharacterSheetRequest(
            userId, updateTime, sheet.characterId, sheet.className, sheet.race, sheet.level, sheet.maxHp,
            sheet.currentHp, sheet.tempHp, sheet.armorClass, sheet.speed, sheet.strength, sheet.dexterity,
            sheet.constitution, sheet.intelligence, sheet.wisdom, sheet.charisma, sheet.gold,
            sheet.conditions ?: emptyList(), sheet.notes ?: "",
            sheet.hitDiceSpent, sheet.copper, sheet.silver, sheet.electrum, sheet.platinum, sheet.proficiencies,
        )
    }
}
