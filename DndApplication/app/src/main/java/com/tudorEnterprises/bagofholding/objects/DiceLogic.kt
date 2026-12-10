package com.tudorEnterprises.bagofholding.objects

import kotlin.random.Random

/** The dice tray's rolls, as the design canvas has them. Pure, so they're unit tested on the JVM. */
object DiceLogic {
    val SIDES = listOf(4, 6, 8, 10, 12, 20, 100)

    enum class Mode(val label: String, val short: String) { Normal("Normal", ""), Advantage("Advantage", "adv"), Disadvantage("Disadvantage", "dis") }

    enum class Crit { None, Natural20, Natural1 }

    /** One roll: [faces] is what the dice showed (two with advantage or disadvantage), [kept] the one that counts. */
    data class Roll(val sides: Int, val mode: Mode, val modifier: Int, val faces: List<Int>, val kept: Int) {
        val total get() = kept + modifier

        /** Advantage and disadvantage only apply to a d20. */
        val effectiveMode get() = if (sides == 20) mode else Mode.Normal

        val crit get() = when {
            sides != 20 -> Crit.None
            kept == 20 -> Crit.Natural20
            kept == 1 -> Crit.Natural1
            else -> Crit.None
        }

        /** "d20 adv + 7", for the recent rolls. */
        val label get() = "d$sides" + effectiveMode.short.let { if (it.isEmpty()) "" else " $it" } + modifierText(modifier)

        /** "d20 adv (12, 17) + 7 · Natural 20!", under the total. */
        val breakdown get() =
            "d$sides" + effectiveMode.short.let { if (it.isEmpty()) "" else " $it" } +
                " (${faces.joinToString(", ")})" + modifierText(modifier) +
                when (crit) { Crit.Natural20 -> " · Natural 20!"; Crit.Natural1 -> " · Natural 1"; Crit.None -> "" }

        /**
         * A sentence for the rolls made outside the tray (initiative, the GM's roll requests, attacks):
         * "Rolled 14 + 3 = 17", or "Rolled 14 and 6, kept 14 (advantage) + 3 = 17" when two dice were rolled.
         */
        val summary get() = buildString {
            append("Rolled ")
            if (faces.size > 1) {
                append(faces.joinToString(" and "))
                append(", kept $kept (${effectiveMode.label.lowercase()})")
            } else {
                append(kept)
            }
            if (modifier != 0) append(modifierText(modifier)).append(" = ").append(total)
        }
    }

    /** " + 7", " − 2" or nothing. */
    fun modifierText(modifier: Int) = when {
        modifier > 0 -> " + $modifier"
        modifier < 0 -> " − ${-modifier}"
        else -> ""
    }

    /** "+7" or "−2", for the stepper. */
    fun signed(modifier: Int) = if (modifier >= 0) "+$modifier" else "−${-modifier}"

    fun roll(sides: Int, mode: Mode, modifier: Int, random: Random = Random.Default): Roll {
        val first = random.nextInt(1, sides + 1)
        if (sides != 20 || mode == Mode.Normal) return Roll(sides, mode, modifier, listOf(first), first)
        val second = random.nextInt(1, sides + 1)
        val kept = if (mode == Mode.Advantage) maxOf(first, second) else minOf(first, second)
        return Roll(sides, mode, modifier, listOf(first, second), kept)
    }

    /** A d20 with the chosen Normal / Advantage / Disadvantage, for every d20 roll in the app. */
    fun d20(mode: Mode, modifier: Int, random: Random = Random.Default): Roll = roll(20, mode, modifier, random)

    /** The newest roll first, keeping the last [keep]. */
    fun remember(history: List<Roll>, roll: Roll, keep: Int = 3): List<Roll> = (listOf(roll) + history).take(keep)
}
