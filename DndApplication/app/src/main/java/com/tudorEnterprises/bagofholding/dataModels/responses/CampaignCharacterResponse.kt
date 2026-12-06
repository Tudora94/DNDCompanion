package com.tudorEnterprises.bagofholding.dataModels.responses

data class CampaignCharacterResponse(
    val id: Int,
    val username: String,
    val firstName: String,
    val charachterName: String,
    val updateTime: Long,
    // Summary of the character's sheet; defaults when hasSheet is false
    val hasSheet: Boolean = false,
    val className: String? = "",
    val level: Int = 0,
    val currentHp: Int = 0,
    val maxHp: Int = 0,
    val tempHp: Int = 0,
    val armorClass: Int = 0,
    val conditions: List<String>? = emptyList(),
    /** The GM has awarded a level that the player hasn't taken yet. */
    val levelUpPending: Boolean = false,
)
