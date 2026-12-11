package com.tudorEnterprises.bagofholding.dataModels

/** Taking the level the GM awarded. [hpMethod] is "average" or "roll"; [increases] maps "str", "dex", ... to 1 or 2. */
data class LevelUpRequest(
    val userId: Int,
    val characterId: Int,
    val updateTime: Long,
    val hpMethod: String,
    val hpRoll: Int = 0,
    val increases: Map<String, Int> = emptyMap(),
    /** New cantrips and spells the level adds (#277). */
    val newSpells: List<com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice> = emptyList(),
)

data class LevelUpResult(
    val level: Int = 0,
    val hpGain: Int = 0,
    val maxHp: Int = 0,
    val currentHp: Int = 0,
    val strength: Int = 10,
    val dexterity: Int = 10,
    val constitution: Int = 10,
    val intelligence: Int = 10,
    val wisdom: Int = 10,
    val charisma: Int = 10,
)

data class LevelUpResponse(val success: Boolean = false, val message: String? = "", val result: LevelUpResult? = null)
