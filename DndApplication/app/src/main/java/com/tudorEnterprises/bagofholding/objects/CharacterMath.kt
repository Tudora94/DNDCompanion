package com.tudorEnterprises.bagofholding.objects

/** 5e rules arithmetic used on the character sheet. */
object CharacterMath {
    /** Ability modifier: (score - 10) / 2, rounded down (so 9 gives -1, not 0). */
    fun abilityModifier(score: Int): Int = Math.floorDiv(score - 10, 2)

    /** Proficiency bonus by character level: +2 at levels 1-4, rising by 1 every 4 levels to +6 at 17-20. */
    fun proficiencyBonus(level: Int): Int = 2 + (level.coerceIn(1, 20) - 1) / 4

    fun formatModifier(modifier: Int): String = if (modifier >= 0) "+$modifier" else "$modifier"
}
