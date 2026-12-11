package com.tudorEnterprises.bagofholding.wizard

import com.tudorEnterprises.bagofholding.objects.CharacterMath

/** The steps of the character creation wizard. Spells is skipped for characters with no spells ([steps]). */
enum class WizardStep(val title: String, val label: String) {
    CLASS("Choose a class", "Class"),
    BACKGROUND("Choose a background", "Background"),
    SPECIES("Choose a species", "Species"),
    ABILITIES("Ability scores", "Abilities"),
    DETAILS("Details", "Details"),
    SPELLS("Choose spells", "Spells"),
    REVIEW("Review", "Review");

    companion object {
        /** The steps this build goes through: every step, but Spells only for a character with spells at level 1. */
        fun steps(rules: RulesBook?, build: CharacterBuild): List<WizardStep> =
            entries.filter { it != SPELLS || (rules != null && CreatorSpells.hasStep(rules, build)) }
    }
}

/** A choice still to make (or a clash to fix) before the character can be created, and the step to fix it on. */
data class OpenChoice(val step: WizardStep, val message: String)

/** Everything the review screen and the character sheet need, worked out from the build. */
data class CharacterSummary(
    val className: String,
    val race: String,
    val backgroundName: String,
    val alignment: String,
    val scores: Map<String, Int>,
    val modifiers: Map<String, Int>,
    val maxHp: Int,
    val armorClass: Int,
    val initiative: Int,
    val speed: Int,
    val hitDie: Int,
    val proficiencyBonus: Int,
    val passivePerception: Int,
    val size: String,
    val saves: List<String>,
    val skills: List<String>,
    val expertise: List<String>,
    val tools: List<String>,
    val feats: List<String>,
    val classOptions: List<String>,
    val masteries: List<String>,
    val languages: List<String>,
    val traits: List<Trait>,
    val equipment: List<String>,
    val gold: Int,
)

/**
 * The rules arithmetic and bookkeeping of the character creation wizard (SRD 5.2.1, level 1). Pure functions of
 * the rules and the build, so they're unit tested on the JVM.
 */
object WizardLogic {
    val STANDARD_ARRAY = listOf(15, 14, 13, 12, 10, 8)
    const val POINT_BUY_BUDGET = 27
    const val POINT_BUY_MIN = 8
    const val POINT_BUY_MAX = 15
    const val ROLL_MIN = 3
    const val ROLL_MAX = 18
    const val SCORE_CAP = 20
    const val STANDARD_LANGUAGE_PICKS = 2

    private val POINT_BUY_COST = mapOf(8 to 0, 9 to 1, 10 to 2, 11 to 3, 12 to 4, 13 to 5, 14 to 7, 15 to 9)

    // ---- Selection helpers ----------------------------------------------------------------------------------

    /** Adds [key] to [picked], or removes it if it's there. Adding does nothing once [max] are picked (unless max is 1, which swaps). */
    fun toggle(picked: List<String>, key: String, max: Int): List<String> = when {
        key in picked -> picked - key
        max == 1 -> listOf(key)
        picked.size >= max -> picked
        else -> picked + key
    }

    /** Choosing a class clears the choices that depend on it and suggests its standard array. */
    fun selectClass(build: CharacterBuild, rules: RulesBook, classKey: String): CharacterBuild {
        if (build.classKey == classKey) return build
        val cls = rules.classByKey(classKey)
        val previous = rules.classByKey(build.classKey)
        val abilities = backgroundAbilities(rules, build)
        // Replace the scores and boost only if they're still the previous class's suggestion (or unset).
        val suggestScores = cls != null && build.abilityMethod == METHOD_STANDARD &&
            (build.baseScores.isEmpty() || build.baseScores == previous?.standardArray)
        val suggestBoosts = build.abilityBoosts.isEmpty() || build.abilityBoosts == suggestedBoosts(previous, abilities)
        return build.copy(
            classKey = classKey,
            classSkills = emptyList(),
            classTools = emptyList(),
            weaponMasteries = emptyList(),
            classOptions = emptyMap(),
            classEquipment = "",
            spellChoices = build.spellChoices.filterKeys { it.startsWith("magic-initiate-") },
            extraLanguages = emptyList(),
            expertise = emptyList(),
            languages = build.languages.filter { it !in (cls?.fixedLanguages ?: emptyList()) },
            baseScores = if (suggestScores) cls!!.standardArray else build.baseScores,
            abilityBoosts = if (suggestBoosts) suggestedBoosts(cls, abilities) else build.abilityBoosts,
        )
    }

    /** Choosing a background clears its choices, sets up its feat, and suggests the ability boost. */
    fun selectBackground(build: CharacterBuild, rules: RulesBook, backgroundKey: String): CharacterBuild {
        if (build.backgroundKey == backgroundKey) return build
        val bg = rules.backgroundByKey(backgroundKey)
        val updated = build.copy(
            backgroundKey = backgroundKey,
            customBackground = if (bg?.custom == true) CustomBackground() else null,
            backgroundTool = "",
            backgroundEquipment = bg?.equipment?.singleOrNull()?.key ?: "",
            featChoices = build.featChoices.filter { it.source != FEAT_SOURCE_BACKGROUND } +
                listOfNotNull(bg?.feat?.let { FeatChoice(it.key, FEAT_SOURCE_BACKGROUND, it.fixed) }),
        )
        return updated.copy(abilityBoosts = suggestedBoosts(rules.classByKey(build.classKey), backgroundAbilities(rules, updated)))
    }

    /** Choosing a species clears its choices (and the Human's Versatile feat). */
    fun selectSpecies(build: CharacterBuild, rules: RulesBook, speciesKey: String): CharacterBuild {
        if (build.speciesKey == speciesKey) return build
        val species = rules.speciesByKey(speciesKey)
        val defaults = species?.choices?.filter { it.grants == "size" && species.sizes.size == 1 }
            ?.associate { it.key to listOf(species.sizes.first()) } ?: emptyMap()
        return build.copy(
            speciesKey = speciesKey,
            speciesChoices = defaults,
            featChoices = build.featChoices.filter { it.source != FEAT_SOURCE_SPECIES },
        )
    }

    /** Sets a species choice; picking the Versatile feat also sets up that feat's choices. */
    fun setSpeciesChoice(build: CharacterBuild, choice: Choice, picked: List<String>): CharacterBuild {
        var updated = build.copy(speciesChoices = build.speciesChoices + (choice.key to picked))
        if (choice.grants == "feat") {
            updated = updated.copy(
                featChoices = updated.featChoices.filter { it.source != FEAT_SOURCE_SPECIES } +
                    picked.map { FeatChoice(it, FEAT_SOURCE_SPECIES) }
            )
        }
        return updated
    }

    /** Sets the custom background's origin feat, resetting that feat's choices. */
    fun setCustomFeat(build: CharacterBuild, featKey: String): CharacterBuild = build.copy(
        customBackground = (build.customBackground ?: CustomBackground()).copy(featKey = featKey),
        featChoices = build.featChoices.filter { it.source != FEAT_SOURCE_BACKGROUND } +
            listOfNotNull(featKey.takeIf { it.isNotEmpty() }?.let { FeatChoice(it, FEAT_SOURCE_BACKGROUND) }),
    )

    /** Sets the custom background's three abilities, and re-suggests the boost. */
    fun setCustomAbilities(build: CharacterBuild, rules: RulesBook, abilities: List<String>): CharacterBuild {
        val updated = build.copy(customBackground = (build.customBackground ?: CustomBackground()).copy(abilities = abilities))
        return updated.copy(abilityBoosts = suggestedBoosts(rules.classByKey(build.classKey), abilities))
    }

    fun featChoice(build: CharacterBuild, source: String): FeatChoice? = build.featChoices.firstOrNull { it.source == source }

    fun setFeatChoice(build: CharacterBuild, source: String, key: String, picked: List<String>): CharacterBuild = build.copy(
        featChoices = build.featChoices.map { if (it.source == source) it.copy(choices = it.choices + (key to picked)) else it }
    )

    /** Switches the ability score method, starting the scores afresh. */
    fun selectMethod(build: CharacterBuild, rules: RulesBook, method: String): CharacterBuild {
        if (build.abilityMethod == method) return build
        val scores = when (method) {
            METHOD_POINT_BUY -> ABILITY_KEYS.associateWith { POINT_BUY_MIN }
            METHOD_STANDARD -> rules.classByKey(build.classKey)?.standardArray ?: emptyMap()
            else -> emptyMap()
        }
        return build.copy(abilityMethod = method, baseScores = scores)
    }

    /** Assigns a standard array value to an ability, swapping it with the ability that had it. */
    fun assignStandard(scores: Map<String, Int>, ability: String, value: Int): Map<String, Int> {
        val holder = scores.entries.firstOrNull { it.value == value && it.key != ability }?.key
        val previous = scores[ability]
        val updated = scores + (ability to value)
        return when {
            holder == null -> updated
            previous != null -> updated + (holder to previous)
            else -> updated - holder
        }
    }

    // ---- Ability scores -------------------------------------------------------------------------------------

    fun pointBuyCost(score: Int): Int? = POINT_BUY_COST[score]

    fun pointBuySpent(scores: Map<String, Int>): Int = ABILITY_KEYS.sumOf { pointBuyCost(scores[it] ?: POINT_BUY_MIN) ?: 0 }

    /** The background's three abilities (the custom background's chosen ones). */
    fun backgroundAbilities(rules: RulesBook, build: CharacterBuild): List<String> {
        val bg = rules.backgroundByKey(build.backgroundKey) ?: return emptyList()
        return if (bg.custom) build.customBackground?.abilities ?: emptyList() else bg.abilities
    }

    /** +2 to the background ability the class's standard array rates highest, +1 to the next; empty if unknown. */
    fun suggestedBoosts(cls: ClassRules?, abilities: List<String>): Map<String, Int> {
        if (abilities.size != 3) return emptyMap()
        val ranked = abilities.sortedByDescending { cls?.standardArray?.get(it) ?: 0 }
        return mapOf(ranked[0] to 2, ranked[1] to 1)
    }

    fun boostsValid(boosts: Map<String, Int>, abilities: List<String>): Boolean {
        val used = boosts.filterValues { it != 0 }
        if (abilities.size != 3 || !abilities.containsAll(used.keys)) return false
        val values = used.values.sorted()
        return values == listOf(1, 2) || values == listOf(1, 1, 1)
    }

    fun finalScores(build: CharacterBuild): Map<String, Int> = ABILITY_KEYS.associateWith { a ->
        val base = build.baseScores[a] ?: 10
        (base + (build.abilityBoosts[a] ?: 0)).coerceAtMost(SCORE_CAP)
    }

    /** Null if the base scores are complete and valid for the method, else what's wrong. */
    fun scoresProblem(build: CharacterBuild): String? {
        val scores = build.baseScores
        val missing = ABILITY_KEYS.count { it !in scores }
        return when (build.abilityMethod) {
            METHOD_STANDARD -> when {
                missing > 0 -> "Assign all six standard array scores ($missing left)"
                ABILITY_KEYS.map { scores[it] }.sortedByDescending { it } != STANDARD_ARRAY -> "Use each standard array score once"
                else -> null
            }
            METHOD_POINT_BUY -> when {
                missing > 0 -> "Set all six scores"
                ABILITY_KEYS.any { (scores[it] ?: 0) !in POINT_BUY_MIN..POINT_BUY_MAX } -> "Point buy scores are 8 to 15"
                pointBuySpent(scores) > POINT_BUY_BUDGET -> "That's ${pointBuySpent(scores)} points; you have $POINT_BUY_BUDGET"
                else -> null
            }
            METHOD_ROLL -> when {
                missing > 0 -> "Enter all six rolled scores ($missing left)"
                ABILITY_KEYS.any { (scores[it] ?: 0) !in ROLL_MIN..ROLL_MAX } -> "Rolled scores are 3 to 18"
                else -> null
            }
            else -> "Choose how to set your scores"
        }
    }

    // ---- Options ----------------------------------------------------------------------------------------------

    fun classSkillOptions(rules: RulesBook, cls: ClassRules): List<SkillRules> =
        if (cls.skillFrom.isEmpty()) rules.skills else rules.skills.filter { it.key in cls.skillFrom }

    fun toolOptions(rules: RulesBook, categories: List<String>): List<ToolRules> =
        if (categories.isEmpty()) rules.tools else rules.tools.filter { it.category in categories }

    fun masteryOptions(rules: RulesBook, cls: ClassRules): List<WeaponRules> {
        val filter = cls.masteryFilter ?: return emptyList()
        return rules.weapons.filter { w ->
            val trained = w.category == "simple" ||
                (filter.martial && (filter.martialProperties.isEmpty() || w.properties.any { it in filter.martialProperties }))
            trained && (!filter.meleeOnly || w.range == "melee")
        }
    }

    /** The standard languages a character can pick (not Common, and not ones the class already gives). */
    fun standardLanguageOptions(rules: RulesBook, cls: ClassRules?): List<LanguageRules> =
        rules.languages.filter { it.standard && it.key != "common" && it.key !in (cls?.fixedLanguages ?: emptyList()) }

    /** Any language not already known, for the Rogue's extra language. */
    fun extraLanguageOptions(rules: RulesBook, build: CharacterBuild): List<LanguageRules> {
        val known = setOf("common") + (rules.classByKey(build.classKey)?.fixedLanguages ?: emptyList()) + build.languages
        return rules.languages.filter { it.key !in known }
    }

    // ---- Proficiencies ----------------------------------------------------------------------------------------

    private data class Grant(val key: String, val step: WizardStep, val source: String, val chosen: Boolean)

    /** Every skill and tool proficiency, in the order duplicates are judged: fixed ones first, then choices. */
    private fun grants(rules: RulesBook, build: CharacterBuild): List<Grant> {
        val cls = rules.classByKey(build.classKey)
        val bg = rules.backgroundByKey(build.backgroundKey)
        val species = rules.speciesByKey(build.speciesKey)
        val list = mutableListOf<Grant>()
        val bgName = bg?.name ?: "your background"
        if (bg != null && !bg.custom) {
            bg.skills.forEach { list += Grant(it, WizardStep.BACKGROUND, bgName, false) }
            if (bg.fixedTool.isNotEmpty()) list += Grant(bg.fixedTool, WizardStep.BACKGROUND, bgName, false)
        }
        cls?.fixedTools?.forEach { list += Grant(it, WizardStep.CLASS, cls.name, false) }
        build.classSkills.forEach { list += Grant(it, WizardStep.CLASS, "your class skills", true) }
        build.classTools.forEach { list += Grant(it, WizardStep.CLASS, "your class tools", true) }
        build.customBackground?.let { c ->
            c.skills.forEach { list += Grant(it, WizardStep.BACKGROUND, "your background skills", true) }
            if (c.tool.isNotEmpty()) list += Grant(c.tool, WizardStep.BACKGROUND, "your background tool", true)
        }
        if (build.backgroundTool.isNotEmpty()) list += Grant(build.backgroundTool, WizardStep.BACKGROUND, "your background tool", true)
        species?.choices?.filter { it.grants == "skill" }?.forEach { choice ->
            build.speciesChoices[choice.key]?.forEach { list += Grant(it, WizardStep.SPECIES, species.name, true) }
        }
        build.featChoices.forEach { fc ->
            val feat = rules.featByKey(fc.featKey) ?: return@forEach
            val step = if (fc.source == FEAT_SOURCE_SPECIES) WizardStep.SPECIES else WizardStep.BACKGROUND
            feat.choices.filter { it.grants == "proficiency" || it.grants == "skill" }.forEach { choice ->
                fc.choices[choice.key]?.forEach { list += Grant(it, step, feat.name, true) }
            }
        }
        return list
    }

    fun skillProficiencies(rules: RulesBook, build: CharacterBuild): List<String> =
        grants(rules, build).map { it.key }.filter { rules.isSkill(it) }.distinct()

    fun toolProficiencies(rules: RulesBook, build: CharacterBuild): List<String> =
        grants(rules, build).map { it.key }.filter { rules.isTool(it) }.distinct()

    /** Proficiencies given twice, reported on the step whose choice should change (SRD: change the later pick). */
    fun duplicates(rules: RulesBook, build: CharacterBuild): List<OpenChoice> {
        val seen = mutableMapOf<String, Grant>()
        val problems = mutableListOf<OpenChoice>()
        for (g in grants(rules, build)) {
            val first = seen[g.key]
            if (first == null) {
                seen[g.key] = g
                continue
            }
            val name = if (rules.isSkill(g.key)) rules.skillName(g.key) else rules.toolName(g.key)
            when {
                g.chosen -> problems += OpenChoice(g.step, "$name is already given by ${first.source}. Choose a different one.")
                first.chosen -> problems += OpenChoice(first.step, "$name is already given by ${g.source}. Choose a different one.")
                // Two fixed grants (e.g. a Criminal Rogue's Thieves' Tools): nothing to choose, nothing to report.
            }
        }
        return problems.distinct()
    }

    // ---- Summary ----------------------------------------------------------------------------------------------

    fun raceLabel(rules: RulesBook, build: CharacterBuild): String {
        val species = rules.speciesByKey(build.speciesKey) ?: return ""
        val lineage = species.choices.firstOrNull { it.key == "lineage" } ?: return species.name
        val picked = build.speciesChoices[lineage.key]?.firstOrNull() ?: return species.name
        return lineage.options.firstOrNull { it.key == picked }?.name ?: species.name
    }

    fun speed(rules: RulesBook, build: CharacterBuild): Int {
        val species = rules.speciesByKey(build.speciesKey) ?: return 30
        val optionSpeed = species.choices.flatMap { c ->
            val picked = build.speciesChoices[c.key] ?: emptyList()
            c.options.filter { it.key in picked }.mapNotNull { it.speed }
        }.maxOrNull()
        return optionSpeed ?: species.speed
    }

    fun size(rules: RulesBook, build: CharacterBuild): String {
        val species = rules.speciesByKey(build.speciesKey) ?: return ""
        val sizeChoice = species.choices.firstOrNull { it.grants == "size" }
        return sizeChoice?.let { build.speciesChoices[it.key]?.firstOrNull() } ?: species.sizes.first()
    }

    /** Feat names for the sheet, e.g. "Magic Initiate (Wizard)". */
    fun featLabels(rules: RulesBook, build: CharacterBuild): List<String> {
        val labels = build.featChoices.mapNotNull { fc ->
            val feat = rules.featByKey(fc.featKey) ?: return@mapNotNull null
            val list = fc.choices["spellList"]?.firstOrNull()
            if (list != null) "${feat.name} (${feat.choices.firstOrNull { it.key == "spellList" }?.options?.firstOrNull { it.key == list }?.name ?: list})"
            else feat.name
        }
        val cls = rules.classByKey(build.classKey)
        val fighting = cls?.options?.filter { it.grants == "feat" }?.flatMap { build.classOptions[it.key] ?: emptyList() }
            ?.map { rules.featName(it) } ?: emptyList()
        return labels + fighting
    }

    fun summarize(rules: RulesBook, build: CharacterBuild): CharacterSummary {
        val cls = rules.classByKey(build.classKey)
        val bg = rules.backgroundByKey(build.backgroundKey)
        val species = rules.speciesByKey(build.speciesKey)
        val scores = finalScores(build)
        val mods = scores.mapValues { CharacterMath.abilityModifier(it.value) }
        val prof = CharacterMath.proficiencyBonus(1)
        val hitDie = cls?.hitDie ?: 8
        val maxHp = (hitDie + mods.getValue("con") + (species?.hpPerLevel ?: 0)).coerceAtLeast(1)
        val unarmored = cls?.unarmoredDefense?.takeIf { it.isNotEmpty() }?.let { mods[it] } ?: 0
        val skills = skillProficiencies(rules, build)
        val perception = when {
            "perception" in build.expertise -> 2 * prof
            "perception" in skills -> prof
            else -> 0
        }
        val classOptionLabels = cls?.options?.filter { it.grants != "feat" }?.flatMap { option ->
            val picked = build.classOptions[option.key] ?: emptyList()
            option.options.filter { it.key in picked }.map { "${option.label}: ${it.name}" }
        } ?: emptyList()
        val speciesTraits = species?.traits ?: emptyList()
        val choiceTraits = species?.choices?.filter { it.grants.isEmpty() }?.flatMap { c ->
            val picked = build.speciesChoices[c.key] ?: emptyList()
            c.options.filter { it.key in picked }.map { Trait("${c.label}: ${it.name}", it.description) }
        } ?: emptyList()
        val classPackage = cls?.equipment?.firstOrNull { it.key == build.classEquipment }
        val bgPackage = bg?.equipment?.firstOrNull { it.key == build.backgroundEquipment }
        return CharacterSummary(
            className = cls?.name ?: "",
            race = raceLabel(rules, build),
            backgroundName = bg?.name ?: "",
            alignment = build.alignment.takeIf { it.isNotEmpty() }?.let { rules.alignmentName(it) } ?: "",
            scores = scores,
            modifiers = mods,
            maxHp = maxHp,
            armorClass = 10 + mods.getValue("dex") + unarmored,
            initiative = mods.getValue("dex"),
            speed = speed(rules, build),
            hitDie = hitDie,
            proficiencyBonus = prof,
            passivePerception = 10 + mods.getValue("wis") + perception,
            size = size(rules, build),
            saves = cls?.saves ?: emptyList(),
            skills = skills,
            expertise = build.expertise,
            tools = toolProficiencies(rules, build),
            feats = featLabels(rules, build),
            classOptions = classOptionLabels,
            masteries = build.weaponMasteries,
            languages = (listOf("common") + (cls?.fixedLanguages ?: emptyList()) + build.languages + build.extraLanguages).distinct(),
            traits = speciesTraits + choiceTraits,
            equipment = listOfNotNull(classPackage?.let { "${cls?.name}: ${it.description}" }, bgPackage?.let { "${bg?.name}: ${it.description}" }),
            gold = (classPackage?.gold ?: 0) + (bgPackage?.gold ?: 0),
        )
    }

    // ---- What's left to choose -----------------------------------------------------------------------------

    private fun countMessage(what: String, needed: Int, picked: Int): String =
        if (needed == 1) "Choose $what" else "Choose $needed $what ($picked of $needed)"

    private fun featProblems(rules: RulesBook, fc: FeatChoice?, step: WizardStep): List<OpenChoice> {
        val feat = fc?.let { rules.featByKey(it.featKey) } ?: return emptyList()
        return feat.choices.mapNotNull { choice ->
            val picked = fc.choices[choice.key]?.size ?: 0
            if (picked < choice.count) OpenChoice(step, "${feat.name}: ${countMessage(choice.label.lowercase(), choice.count, picked)}") else null
        }
    }

    /**
     * What's still to choose (or to fix) before the character can be created. Spells count only once [spells] has
     * loaded: without them, spells can be added on the sheet later.
     */
    fun openChoices(rules: RulesBook, build: CharacterBuild, name: String, spells: CreatorSpellData? = null): List<OpenChoice> {
        val open = mutableListOf<OpenChoice>()
        val cls = rules.classByKey(build.classKey)
        if (cls == null) {
            open += OpenChoice(WizardStep.CLASS, "Choose a class")
        } else {
            if (build.classSkills.size < cls.skillCount) open += OpenChoice(WizardStep.CLASS, countMessage("class skills", cls.skillCount, build.classSkills.size))
            cls.toolChoice?.let { if (build.classTools.size < it.count) open += OpenChoice(WizardStep.CLASS, countMessage(it.label.lowercase(), it.count, build.classTools.size)) }
            if (build.weaponMasteries.size < cls.masteryCount) open += OpenChoice(WizardStep.CLASS, countMessage("Weapon Mastery weapons", cls.masteryCount, build.weaponMasteries.size))
            cls.options.forEach { o ->
                if ((build.classOptions[o.key]?.size ?: 0) < o.count) open += OpenChoice(WizardStep.CLASS, "Choose your ${o.label}")
            }
            if (cls.equipment.none { it.key == build.classEquipment }) open += OpenChoice(WizardStep.CLASS, "Choose your starting equipment")
        }

        val bg = rules.backgroundByKey(build.backgroundKey)
        if (bg == null) {
            open += OpenChoice(WizardStep.BACKGROUND, "Choose a background")
        } else {
            if (bg.custom) {
                val c = build.customBackground ?: CustomBackground()
                if (c.abilities.size < 3) open += OpenChoice(WizardStep.BACKGROUND, countMessage("abilities", 3, c.abilities.size))
                if (c.featKey.isEmpty()) open += OpenChoice(WizardStep.BACKGROUND, "Choose an origin feat")
                if (c.skills.size < 2) open += OpenChoice(WizardStep.BACKGROUND, countMessage("background skills", 2, c.skills.size))
                if (c.tool.isEmpty()) open += OpenChoice(WizardStep.BACKGROUND, "Choose a tool")
            } else if (bg.toolCategories.isNotEmpty() && build.backgroundTool.isEmpty()) {
                open += OpenChoice(WizardStep.BACKGROUND, "Choose ${bg.toolLabel.ifEmpty { "a tool" }}")
            }
            open += featProblems(rules, featChoice(build, FEAT_SOURCE_BACKGROUND), WizardStep.BACKGROUND)
            if (bg.equipment.none { it.key == build.backgroundEquipment }) open += OpenChoice(WizardStep.BACKGROUND, "Choose your background equipment")
        }

        val species = rules.speciesByKey(build.speciesKey)
        if (species == null) {
            open += OpenChoice(WizardStep.SPECIES, "Choose a species")
        } else {
            species.choices.forEach { c ->
                if ((build.speciesChoices[c.key]?.size ?: 0) < c.count) open += OpenChoice(WizardStep.SPECIES, "Choose your ${c.label.substringBefore(":")}")
            }
            open += featProblems(rules, featChoice(build, FEAT_SOURCE_SPECIES), WizardStep.SPECIES)
        }

        open += duplicates(rules, build)

        scoresProblem(build)?.let { open += OpenChoice(WizardStep.ABILITIES, it) }
        val boostAbilities = backgroundAbilities(rules, build)
        if (boostAbilities.size == 3 && !boostsValid(build.abilityBoosts, boostAbilities)) {
            open += OpenChoice(WizardStep.ABILITIES, "Choose your background's ability boost")
        }

        if (name.isBlank()) open += OpenChoice(WizardStep.DETAILS, "Give your character a name")
        if (build.languages.size < STANDARD_LANGUAGE_PICKS) open += OpenChoice(WizardStep.DETAILS, countMessage("languages", STANDARD_LANGUAGE_PICKS, build.languages.size))
        if (cls != null) {
            if (build.extraLanguages.size < cls.extraLanguages) open += OpenChoice(WizardStep.DETAILS, countMessage("more languages", cls.extraLanguages, build.extraLanguages.size))
            if (build.expertise.size < cls.expertise) open += OpenChoice(WizardStep.DETAILS, countMessage("Expertise skills", cls.expertise, build.expertise.size))
        }
        val skills = skillProficiencies(rules, build)
        build.expertise.filter { it !in skills }.forEach {
            open += OpenChoice(WizardStep.DETAILS, "Expertise in ${rules.skillName(it)} needs proficiency in it. Choose another skill.")
        }
        open += CreatorSpells.open(rules, build, spells)
        return open.sortedBy { it.step.ordinal }
    }

    // ---- Saving -------------------------------------------------------------------------------------------------

    /** The character sheet the build fills in. The notes list what the sheet has no fields for yet (#141). */
    fun sheet(rules: RulesBook, build: CharacterBuild): WizardSheet {
        val s = summarize(rules, build)
        val notes = buildList {
            add("Background: ${s.backgroundName}")
            if (s.alignment.isNotEmpty()) add("Alignment: ${s.alignment}")
            add("Size: ${s.size}")
            add("Saving throws: ${s.saves.joinToString { ABILITY_SHORT[it] ?: it }}")
            add("Skills: ${s.skills.joinToString { rules.skillName(it) + if (it in s.expertise) " (Expertise)" else "" }}")
            if (s.tools.isNotEmpty()) add("Tools: ${s.tools.joinToString { rules.toolName(it) }}")
            if (s.feats.isNotEmpty()) add("Feats: ${s.feats.joinToString()}")
            s.classOptions.forEach { add(it) }
            if (s.masteries.isNotEmpty()) add("Weapon Mastery: ${s.masteries.joinToString { rules.weaponName(it) }}")
            add("Languages: ${s.languages.joinToString { rules.languageName(it) }}")
            s.equipment.forEach { add("Equipment: $it") }
        }.joinToString("\n")
        return WizardSheet(
            className = s.className, race = s.race, level = 1,
            maxHp = s.maxHp, currentHp = s.maxHp, armorClass = s.armorClass, speed = s.speed,
            strength = s.scores.getValue("str"), dexterity = s.scores.getValue("dex"), constitution = s.scores.getValue("con"),
            intelligence = s.scores.getValue("int"), wisdom = s.scores.getValue("wis"), charisma = s.scores.getValue("cha"),
            gold = s.gold, notes = notes,
        )
    }
}
