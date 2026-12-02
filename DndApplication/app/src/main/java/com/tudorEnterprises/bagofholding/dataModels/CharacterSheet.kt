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
    val exists: Boolean = false
)
