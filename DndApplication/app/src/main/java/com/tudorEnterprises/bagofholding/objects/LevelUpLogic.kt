package com.tudorEnterprises.bagofholding.objects

import kotlin.math.floor
import kotlin.math.max

/**
 * Taking a level the GM awarded (SRD 5.2.1): hit points, then an Ability Score Improvement at the levels that give
 * one. Mirrors the server's LevelUpRules.cs, which has the final say. New spells are in LevelUpSpells (#277); other feats aren't offered yet.
 */
object LevelUpLogic {
    val ABILITIES = listOf("str", "dex", "con", "int", "wis", "cha")

    fun modifier(score: Int): Int = floor((score - 10) / 2.0).toInt()

    /** Half the Hit Die plus one: 4 for a d6, 5 for a d8. */
    fun average(hitDie: Int): Int = hitDie / 2 + 1

    /** True if reaching [level] gives this class an Ability Score Improvement. */
    fun givesImprovement(className: String, level: Int): Boolean {
        if (level in setOf(4, 8, 12, 16, 19)) return true
        val c = className.trim().lowercase()
        if ("fighter" in c && (level == 6 || level == 14)) return true
        if ("rogue" in c && level == 10) return true
        return false
    }

    /**
     * The hit points the level adds: the roll (or average) plus the Constitution modifier, at least 1, and one more for
     * every level if the improvement raised the Constitution modifier.
     */
    fun hpGain(roll: Int, oldCon: Int, newCon: Int, newLevel: Int): Int {
        val before = modifier(oldCon)
        val after = modifier(newCon)
        return max(1, roll + before) + max(0, after - before) * newLevel
    }

    /**
     * One tap on an ability while spending the improvement's 2 points: adds a point if there's one left, the score stays
     * at 20 or under and it has had fewer than 2; otherwise takes its points back.
     */
    fun tap(increases: Map<String, Int>, ability: String, score: Int): Map<String, Int> {
        val used = increases.values.sum()
        val add = increases[ability] ?: 0
        return when {
            used < 2 && score + add < 20 && add < 2 -> increases + (ability to add + 1)
            add > 0 -> increases - ability
            else -> increases
        }
    }
}
