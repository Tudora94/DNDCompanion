package com.tudorEnterprises.bagofholding.ui.screens.wizard

import com.tudorEnterprises.bagofholding.ui.components.*
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.objects.CharacterMath
import com.tudorEnterprises.bagofholding.wizard.ABILITY_KEYS
import com.tudorEnterprises.bagofholding.wizard.ABILITY_SHORT
import com.tudorEnterprises.bagofholding.wizard.CharacterBuild
import com.tudorEnterprises.bagofholding.wizard.CreatorSpellData
import com.tudorEnterprises.bagofholding.wizard.CreatorSpells
import com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice
import com.tudorEnterprises.bagofholding.objects.SrdSpells
import com.tudorEnterprises.bagofholding.ui.screens.SpellSheet
import com.tudorEnterprises.bagofholding.wizard.EquipmentPackage
import com.tudorEnterprises.bagofholding.wizard.FEAT_SOURCE_BACKGROUND
import com.tudorEnterprises.bagofholding.wizard.FEAT_SOURCE_SPECIES
import com.tudorEnterprises.bagofholding.wizard.METHOD_POINT_BUY
import com.tudorEnterprises.bagofholding.wizard.METHOD_ROLL
import com.tudorEnterprises.bagofholding.wizard.METHOD_STANDARD
import com.tudorEnterprises.bagofholding.wizard.OpenChoice
import com.tudorEnterprises.bagofholding.wizard.RulesBook
import com.tudorEnterprises.bagofholding.wizard.WizardLogic
import com.tudorEnterprises.bagofholding.wizard.WizardStep

/*
 * The steps of the character creation wizard. Each one shows the rules for its choices and reports changes
 * through onBuild; the arithmetic and bookkeeping are in WizardLogic (unit tested).
 */

private fun short(ability: String) = ABILITY_SHORT[ability] ?: ability.uppercase()
private fun signed(n: Int) = CharacterMath.formatModifier(n)

/** Clashes found on this step, e.g. a class skill the background already gives. */
@Composable
private fun StepWarnings(rules: RulesBook, build: CharacterBuild, step: WizardStep) {
    WizardLogic.duplicates(rules, build).filter { it.step == step }.forEach {
        Text(it.message, color = AppColors.Warning, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun EquipmentPicker(title: String, packages: List<EquipmentPackage>, picked: String, onPick: (String) -> Unit) {
    if (packages.isEmpty()) return
    SectionHeader(title, if (packages.any { it.key == picked }) "Chosen" else "Choose 1", packages.any { it.key == picked })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        packages.forEach { p ->
            AppCard(Modifier.fillMaxWidth(), selected = p.key == picked, onClick = { onPick(p.key) }) {
                Text("Option ${p.key}", style = HeadingStyle.copy(fontSize = 13.sp))
                BodyText(p.description)
            }
        }
    }
}

/** The sub-choices of a feat (Magic Initiate's list and ability, Skilled's three proficiencies). */
@Composable
private fun FeatChoices(rules: RulesBook, build: CharacterBuild, source: String, hidden: Set<String>, onBuild: (CharacterBuild) -> Unit) {
    val fc = WizardLogic.featChoice(build, source) ?: return
    val feat = rules.featByKey(fc.featKey) ?: return
    feat.choices.filter { it.key !in hidden }.forEach { choice ->
        ChipPicker(
            title = "${feat.name}: ${choice.label}",
            options = rules.optionsFor(choice).map { it.key to it.name },
            picked = fc.choices[choice.key] ?: emptyList(),
            count = choice.count,
        ) { onBuild(WizardLogic.setFeatChoice(build, source, choice.key, it)) }
    }
}

// ---- Step 1: class ------------------------------------------------------------------------------------------

@Composable
fun ClassStep(rules: RulesBook, build: CharacterBuild, onBuild: (CharacterBuild) -> Unit) {
    CardGrid(rules.classes, 3) { cls, modifier ->
        AppCard(modifier, selected = cls.key == build.classKey, onClick = { onBuild(WizardLogic.selectClass(build, rules, cls.key)) }) {
            Text(cls.name, style = HeadingStyle.copy(fontSize = 14.sp), maxLines = 1)
            MutedText("d${cls.hitDie}")
        }
    }
    val cls = rules.classByKey(build.classKey) ?: return
    Spacer(Modifier.height(12.dp))
    AppCard(Modifier.fillMaxWidth()) {
        Text(cls.name.uppercase(), style = HeadingStyle.copy(fontSize = 18.sp))
        MutedText("Hit die d${cls.hitDie}")
        BodyText(cls.description, Modifier.padding(bottom = 6.dp))
        LabelledRow("Main", cls.primary.joinToString { short(it) })
        LabelledRow("Saves", cls.saves.joinToString { short(it) })
        LabelledRow("Weapons", cls.weapons)
        LabelledRow("Armour", cls.armor)
        val fixed = cls.fixedTools.map { rules.toolName(it) } + cls.fixedLanguages.map { rules.languageName(it) }
        if (fixed.isNotEmpty()) LabelledRow("Also", fixed.joinToString())
    }

    val bg = rules.backgroundByKey(build.backgroundKey)
    val backgroundSkills = if (bg != null && !bg.custom) bg.skills.toSet() else emptySet()
    ChipPicker(
        title = "Class skills",
        options = WizardLogic.classSkillOptions(rules, cls).map { it.key to it.name },
        picked = build.classSkills,
        count = cls.skillCount,
        unavailable = backgroundSkills,
    ) { onBuild(build.copy(classSkills = it, expertise = build.expertise.filter { e -> e in it || e in backgroundSkills })) }
    if (backgroundSkills.isNotEmpty() && WizardLogic.classSkillOptions(rules, cls).any { it.key in backgroundSkills }) {
        MutedText("Skills your background already gives are greyed out.", Modifier.padding(top = 6.dp))
    }

    cls.toolChoice?.let { tc ->
        ChipPicker(
            title = tc.label.ifEmpty { "Tools" },
            options = WizardLogic.toolOptions(rules, tc.categories).map { it.key to it.name },
            picked = build.classTools,
            count = tc.count,
        ) { onBuild(build.copy(classTools = it)) }
    }

    if (cls.masteryCount > 0) {
        ChipPicker(
            title = "Weapon Mastery",
            options = WizardLogic.masteryOptions(rules, cls).map { it.key to "${it.name} · ${it.mastery}" },
            picked = build.weaponMasteries,
            count = cls.masteryCount,
        ) { onBuild(build.copy(weaponMasteries = it)) }
    }

    cls.options.forEach { option ->
        val picked = build.classOptions[option.key] ?: emptyList()
        val options = option.options.map { o -> o.key to (if (option.grants == "feat") rules.featName(o.key) else o.name) }
        ChipPicker(option.label, options, picked, option.count) {
            onBuild(build.copy(classOptions = build.classOptions + (option.key to it)))
        }
        picked.forEach { key ->
            val description = option.options.firstOrNull { it.key == key }?.description?.takeIf { it.isNotEmpty() }
                ?: rules.featByKey(key)?.description ?: ""
            if (description.isNotEmpty()) MutedText(description, Modifier.padding(top = 6.dp))
        }
    }

    EquipmentPicker("Starting equipment", cls.equipment, build.classEquipment) { onBuild(build.copy(classEquipment = it)) }
    StepWarnings(rules, build, WizardStep.CLASS)
}

// ---- Step 2: background -------------------------------------------------------------------------------------

@Composable
fun BackgroundStep(rules: RulesBook, build: CharacterBuild, onBuild: (CharacterBuild) -> Unit) {
    BodyText("Your background gives you two skills, a tool, an origin feat and a boost to three abilities.", Modifier.padding(bottom = 12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rules.backgrounds.forEach { bg ->
            AppCard(Modifier.fillMaxWidth(), selected = bg.key == build.backgroundKey, onClick = { onBuild(WizardLogic.selectBackground(build, rules, bg.key)) }) {
                Text(bg.name, style = HeadingStyle.copy(fontSize = 15.sp))
                if (bg.custom) {
                    MutedText(bg.description)
                } else {
                    val tool = bg.fixedTool.takeIf { it.isNotEmpty() }?.let { rules.toolName(it) } ?: bg.toolLabel
                    BodyText(listOf(bg.skills.joinToString { rules.skillName(it) }, bg.feat?.label ?: "", tool).filter { it.isNotEmpty() }.joinToString(" · "))
                    MutedText("Boosts ${bg.abilities.joinToString { short(it) }}")
                }
            }
        }
    }

    val bg = rules.backgroundByKey(build.backgroundKey) ?: return
    if (bg.custom) {
        val custom = build.customBackground ?: com.tudorEnterprises.bagofholding.wizard.CustomBackground()
        MutedText("Check a custom background with your GM. It gives 50 GP to spend on gear.", Modifier.padding(top = 12.dp))
        ChipPicker("Abilities to boost", ABILITY_KEYS.map { it to short(it) }, custom.abilities, 3) {
            onBuild(WizardLogic.setCustomAbilities(build, rules, it))
        }
        ChipPicker("Origin feat", rules.feats.filter { it.type == "origin" }.map { it.key to it.name }, listOfNotNull(custom.featKey.takeIf { it.isNotEmpty() }), 1) {
            onBuild(WizardLogic.setCustomFeat(build, it.firstOrNull() ?: ""))
        }
        rules.featByKey(custom.featKey)?.let { MutedText(it.description.replace("**", ""), Modifier.padding(top = 6.dp)) }
        ChipPicker("Background skills", rules.skills.map { it.key to it.name }, custom.skills, 2) {
            onBuild(build.copy(customBackground = custom.copy(skills = it)))
        }
        ChipPicker("Tool", rules.tools.map { it.key to it.name }, listOfNotNull(custom.tool.takeIf { it.isNotEmpty() }), 1) {
            onBuild(build.copy(customBackground = custom.copy(tool = it.firstOrNull() ?: "")))
        }
        FeatChoices(rules, build, FEAT_SOURCE_BACKGROUND, emptySet(), onBuild)
    } else {
        if (bg.toolCategories.isNotEmpty()) {
            ChipPicker(bg.toolLabel.replaceFirstChar { it.uppercase() }, WizardLogic.toolOptions(rules, bg.toolCategories).map { it.key to it.name },
                listOfNotNull(build.backgroundTool.takeIf { it.isNotEmpty() }), 1) {
                onBuild(build.copy(backgroundTool = it.firstOrNull() ?: ""))
            }
        }
        bg.feat?.let { feat ->
            rules.featByKey(feat.key)?.let {
                SectionHeader(feat.label.ifEmpty { it.name })
                MutedText(it.description.replace("**", ""))
            }
            FeatChoices(rules, build, FEAT_SOURCE_BACKGROUND, feat.fixed.keys, onBuild)
        }
    }
    EquipmentPicker("Background equipment", bg.equipment, build.backgroundEquipment) { onBuild(build.copy(backgroundEquipment = it)) }
    StepWarnings(rules, build, WizardStep.BACKGROUND)
}

// ---- Step 3: species ----------------------------------------------------------------------------------------

@Composable
fun SpeciesStep(rules: RulesBook, build: CharacterBuild, onBuild: (CharacterBuild) -> Unit) {
    CardGrid(rules.species, 3) { species, modifier ->
        AppCard(modifier, selected = species.key == build.speciesKey, onClick = { onBuild(WizardLogic.selectSpecies(build, rules, species.key)) }) {
            Text(species.name, style = HeadingStyle.copy(fontSize = 14.sp), maxLines = 1)
            MutedText(species.sizes.joinToString(" or "))
        }
    }
    val species = rules.speciesByKey(build.speciesKey) ?: return
    Spacer(Modifier.height(12.dp))
    AppCard(Modifier.fillMaxWidth()) {
        Text(species.name.uppercase(), style = HeadingStyle.copy(fontSize = 18.sp))
        MutedText("${species.sizes.joinToString(" or ")} · ${WizardLogic.speed(rules, build)} ft")
        species.traits.forEach { t ->
            Row(Modifier.padding(top = 4.dp)) {
                Text(t.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.width(130.dp))
                Text(t.description, color = AppColors.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
        }
    }
    val known = (WizardLogic.skillProficiencies(rules, build.copy(speciesChoices = emptyMap())))
    species.choices.forEach { choice ->
        val picked = build.speciesChoices[choice.key] ?: emptyList()
        ChipPicker(
            title = choice.label,
            options = rules.optionsFor(choice).map { it.key to it.name },
            picked = picked,
            count = choice.count,
            unavailable = if (choice.grants == "skill") known.toSet() else emptySet(),
        ) { onBuild(WizardLogic.setSpeciesChoice(build, choice, it)) }
        rules.optionsFor(choice).filter { it.key in picked && it.description.isNotEmpty() }.forEach {
            MutedText(it.description.replace("**", ""), Modifier.padding(top = 6.dp))
        }
    }
    FeatChoices(rules, build, FEAT_SOURCE_SPECIES, emptySet(), onBuild)
    StepWarnings(rules, build, WizardStep.SPECIES)
}

// ---- Step 4: ability scores ---------------------------------------------------------------------------------

@Composable
fun AbilitiesStep(rules: RulesBook, build: CharacterBuild, onBuild: (CharacterBuild) -> Unit) {
    val cls = rules.classByKey(build.classKey)
    val bg = rules.backgroundByKey(build.backgroundKey)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .border(1.dp, AppColors.Border, RoundedCornerShape(50))
    ) {
        listOf(METHOD_STANDARD to "Standard", METHOD_POINT_BUY to "Point buy", METHOD_ROLL to "Roll").forEach { (method, label) ->
            val selected = build.abilityMethod == method
            Box(
                Modifier
                    .weight(1f)
                    .background(if (selected) AppColors.Gold else AppColors.Card)
                    .clickable { onBuild(WizardLogic.selectMethod(build, rules, method)) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (selected) AppColors.OnGold else AppColors.Text, fontSize = 14.sp)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    when (build.abilityMethod) {
        METHOD_STANDARD -> Row(verticalAlignment = Alignment.CenterVertically) {
            BodyText(WizardLogic.STANDARD_ARRAY.joinToString(", "), Modifier.weight(1f))
            if (cls != null) {
                OutlinedButton(
                    onClick = { onBuild(build.copy(baseScores = cls.standardArray)) },
                    border = BorderStroke(1.dp, AppColors.Gold),
                ) { Text("Suggested for ${cls.name}", color = AppColors.Gold, fontSize = 13.sp) }
            }
        }
        METHOD_POINT_BUY -> {
            val left = WizardLogic.POINT_BUY_BUDGET - WizardLogic.pointBuySpent(build.baseScores)
            BodyText("$left of ${WizardLogic.POINT_BUY_BUDGET} points left. Scores go from 8 to 15.", color = if (left < 0) AppColors.Warning else AppColors.Text)
        }
        else -> BodyText("Roll 4d6 for each score, drop the lowest die, and type the six totals in.")
    }

    Spacer(Modifier.height(8.dp))
    ABILITY_KEYS.forEach { ability -> AbilityRow(build, ability, bg?.name ?: "", onBuild) }

    val abilities = WizardLogic.backgroundAbilities(rules, build)
    if (bg == null || abilities.size != 3) {
        MutedText("Choose a background to set its ability boost.", Modifier.padding(top = 12.dp))
    } else {
        BoostPicker(build, abilities, bg.name, onBuild)
    }
    WizardLogic.scoresProblem(build)?.let { MutedText(it, Modifier.padding(top = 12.dp)) }
}

@Composable
private fun AbilityRow(build: CharacterBuild, ability: String, backgroundName: String, onBuild: (CharacterBuild) -> Unit) {
    val base = build.baseScores[ability]
    val boost = build.abilityBoosts[ability] ?: 0
    val final = WizardLogic.finalScores(build).getValue(ability)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AppColors.Card)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(short(ability), style = HeadingStyle.copy(fontSize = 15.sp), modifier = Modifier.width(48.dp))
        Box(Modifier.width(120.dp)) {
            when (build.abilityMethod) {
                METHOD_STANDARD -> StandardPicker(base) { value ->
                    onBuild(build.copy(baseScores = WizardLogic.assignStandard(build.baseScores, ability, value)))
                }
                METHOD_POINT_BUY -> Row(verticalAlignment = Alignment.CenterVertically) {
                    val score = base ?: WizardLogic.POINT_BUY_MIN
                    StepButton("−", score > WizardLogic.POINT_BUY_MIN) { onBuild(build.copy(baseScores = build.baseScores + (ability to score - 1))) }
                    Text("$score", color = AppColors.Text, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.width(36.dp))
                    StepButton("+", score < WizardLogic.POINT_BUY_MAX) { onBuild(build.copy(baseScores = build.baseScores + (ability to score + 1))) }
                }
                else -> OutlinedTextField(
                    value = base?.toString() ?: "",
                    onValueChange = { text ->
                        val digits = text.filter { it.isDigit() }.take(2)
                        onBuild(build.copy(baseScores = if (digits.isEmpty()) build.baseScores - ability else build.baseScores + (ability to digits.toInt())))
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = appFieldColors(),
                    modifier = Modifier.width(80.dp),
                )
            }
        }
        Text(if (boost != 0) "+$boost $backgroundName" else "", color = AppColors.Gold, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text("$final", style = HeadingStyle.copy(fontSize = 18.sp))
        Text(signed(CharacterMath.abilityModifier(final)), color = AppColors.Muted, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.width(36.dp))
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, if (enabled) AppColors.Gold else AppColors.Border, RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (enabled) AppColors.Gold else AppColors.Border, fontSize = 18.sp) }
}

/** Picks a standard array value; picking one that another ability has swaps the two. */
@Composable
private fun StandardPicker(value: Int?, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, AppColors.Border, RoundedCornerShape(8.dp))
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(value?.toString() ?: "–", color = AppColors.Text, fontSize = 16.sp, modifier = Modifier.width(32.dp))
            Text("▾", color = AppColors.Muted, fontSize = 14.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            WizardLogic.STANDARD_ARRAY.forEach { v ->
                DropdownMenuItem(text = { Text("$v") }, onClick = { open = false; onPick(v) })
            }
        }
    }
}

@Composable
private fun BoostPicker(build: CharacterBuild, abilities: List<String>, backgroundName: String, onBuild: (CharacterBuild) -> Unit) {
    val boosts = build.abilityBoosts.filterValues { it != 0 }
    val evenSpread = boosts.size == 3
    SectionHeader("$backgroundName boost", if (WizardLogic.boostsValid(boosts, abilities)) "Chosen" else "Choose", WizardLogic.boostsValid(boosts, abilities))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppChip("+2 and +1", !evenSpread) {
            if (evenSpread) onBuild(build.copy(abilityBoosts = WizardLogic.suggestedBoosts(null, abilities)))
        }
        AppChip("+1 to all three", evenSpread) {
            onBuild(build.copy(abilityBoosts = abilities.associateWith { 1 }))
        }
    }
    if (!evenSpread) {
        val plus2 = boosts.entries.firstOrNull { it.value == 2 }?.key
        val plus1 = boosts.entries.firstOrNull { it.value == 1 }?.key
        fun set(two: String?, one: String?) = onBuild(build.copy(abilityBoosts = listOfNotNull(two?.let { it to 2 }, one?.let { it to 1 }).toMap()))
        ChipPicker("+2 to", abilities.map { it to short(it) }, listOfNotNull(plus2), 1) {
            val two = it.firstOrNull()
            set(two, if (plus1 == two) plus2 else plus1)
        }
        ChipPicker("+1 to", abilities.map { it to short(it) }, listOfNotNull(plus1), 1) {
            val one = it.firstOrNull()
            set(if (plus2 == one) plus1 else plus2, one)
        }
    }
    MutedText("No score can go above 20.", Modifier.padding(top = 6.dp))
}

// ---- Step 5: details ----------------------------------------------------------------------------------------

@Composable
fun DetailsStep(
    rules: RulesBook,
    build: CharacterBuild,
    name: String,
    roomCode: String,
    onName: (String) -> Unit,
    onRoomCode: (String) -> Unit,
    onBuild: (CharacterBuild) -> Unit,
) {
    val cls = rules.classByKey(build.classKey)
    SectionHeader("Name")
    OutlinedTextField(
        value = name,
        onValueChange = { onName(it.take(100)) },
        singleLine = true,
        placeholder = { Text("Your character's name") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        colors = appFieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
    SectionHeader("Campaign code", "Optional")
    OutlinedTextField(
        value = roomCode,
        onValueChange = { onRoomCode(it.filter { c -> c.isLetterOrDigit() }.take(6)) },
        singleLine = true,
        placeholder = { Text("The code from your GM") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        colors = appFieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
    MutedText("Joins your GM's campaign when the character is created. You can also join later.", Modifier.padding(top = 4.dp))

    ChipPicker(
        title = "Languages",
        options = WizardLogic.standardLanguageOptions(rules, cls).map { it.key to it.name },
        picked = build.languages,
        count = WizardLogic.STANDARD_LANGUAGE_PICKS,
    ) { picked -> onBuild(build.copy(languages = picked, extraLanguages = build.extraLanguages.filter { it !in picked })) }
    val fixed = cls?.fixedLanguages?.map { rules.languageName(it) } ?: emptyList()
    MutedText(
        "You know Common plus two standard languages." + if (fixed.isNotEmpty()) " As a ${cls?.name} you also know ${fixed.joinToString(" and ")}." else "",
        Modifier.padding(top = 6.dp),
    )
    if (cls != null && cls.extraLanguages > 0) {
        ChipPicker(
            title = "One more language (${fixed.joinToString()})",
            options = WizardLogic.extraLanguageOptions(rules, build).map { it.key to it.name },
            picked = build.extraLanguages,
            count = cls.extraLanguages,
        ) { onBuild(build.copy(extraLanguages = it)) }
    }
    if (cls != null && cls.expertise > 0) {
        ChipPicker(
            title = "Expertise",
            options = WizardLogic.skillProficiencies(rules, build).map { it to rules.skillName(it) },
            picked = build.expertise,
            count = cls.expertise,
        ) { onBuild(build.copy(expertise = it)) }
        MutedText("Your proficiency bonus is doubled for these skills.", Modifier.padding(top = 6.dp))
    }

    ChipPicker("Alignment", rules.alignments.map { it.key to it.name }, listOfNotNull(build.alignment.takeIf { it.isNotEmpty() }), 1) {
        onBuild(build.copy(alignment = it.firstOrNull() ?: ""))
    }
    MutedText("Optional. Check with your GM before playing an evil character.", Modifier.padding(top = 6.dp))
}

// ---- Spells (only for characters with spells, #275) ----------------------------------------------------------

/**
 * The spells a new character starts with: each group to choose from (class cantrips and spells, the Wizard's spellbook
 * and what's prepared, Magic Initiate, Pact of the Tome), and the spells their species or invocation gives. Tapping a
 * spell picks it; "Read" opens its rules text.
 */
@Composable
fun SpellsStep(rules: RulesBook, build: CharacterBuild, data: CreatorSpellData?, loaded: Boolean, onBuild: (CharacterBuild) -> Unit) {
    val granted = CreatorSpells.granted(rules, build)
    var reading by remember { mutableStateOf<String?>(null) }
    when {
        !loaded -> MutedText("Loading the spells…")
        data == null -> MutedText("Couldn't load the spells. They need the internet once. You can still create the character and add spells on its Spells tab.")
    }
    if (granted.isNotEmpty()) {
        SectionHeader("You already know")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            granted.forEach { g ->
                val spell = data?.spell(g.key)
                SpellPickRow(spell?.name ?: g.key, listOfNotNull(g.source, spell?.let { SrdSpells.meta(it) }).joinToString(" · "),
                    picked = true, enabled = false, onPick = {}, onRead = spell?.let { { reading = it.key } })
            }
        }
    }
    if (data == null) return
    val picks = CreatorSpells.picks(rules, build, data)
    val groups = CreatorSpells.groups(rules, build, data)
    if (groups.isEmpty() && granted.isEmpty()) {
        MutedText("No spells to choose at level 1.")
    }
    groups.forEach { g ->
        val picked = picks[g.id].orEmpty()
        val done = picked.size >= g.count
        SectionHeader(g.title, if (g.count == 1) (if (done) "Chosen" else "Choose 1") else "${picked.size} of ${g.count}", done)
        if (g.note.isNotEmpty()) MutedText(g.note, Modifier.padding(bottom = 6.dp))
        val options = CreatorSpells.options(rules, build, data, g)
        if (options.isEmpty()) MutedText(if (g.from != null) "Choose your spellbook's spells first." else "No spells to choose from.")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { spell ->
                val selected = spell.key in picked
                SpellPickRow(spell.name, SrdSpells.meta(spell), selected, enabled = selected || !done || g.count == 1,
                    onPick = { onBuild(CreatorSpells.setPicks(build, g.id, WizardLogic.toggle(picked, spell.key, g.count))) },
                    onRead = { reading = spell.key })
            }
        }
    }
    MutedText("You can change your spells later on your character's Spells tab.", Modifier.padding(top = 12.dp))
    reading?.let { key ->
        SpellSheet(spell = data.spell(key), loading = false, fallbackName = key, owned = null, classKey = null,
            onAdd = null, onPrepared = null, onRemove = null, onDismiss = { reading = null })
    }
}

/** A spell to pick: tap the row to choose it, "Read" for its rules text. */
@Composable
private fun SpellPickRow(name: String, meta: String, picked: Boolean, enabled: Boolean, onPick: () -> Unit, onRead: (() -> Unit)?) {
    AppCard(Modifier.fillMaxWidth(), selected = picked, onClick = if (enabled) onPick else null, role = Role.Checkbox) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = if (enabled || picked) AppColors.Text else AppColors.Dim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (meta.isNotBlank()) MutedText(meta)
            }
            if (onRead != null) {
                Text("Read", color = AppColors.Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onRead).padding(horizontal = 10.dp, vertical = 8.dp))
            }
        }
    }
}

// ---- Review -------------------------------------------------------------------------------------------------

@Composable
fun ReviewStep(
    rules: RulesBook, build: CharacterBuild, name: String, open: List<OpenChoice>, onGoTo: (WizardStep) -> Unit,
    spells: List<SpellChoice> = emptyList(), spellData: CreatorSpellData? = null,
) {
    val s = WizardLogic.summarize(rules, build)
    AppCard(Modifier.fillMaxWidth()) {
        Text(name.ifBlank { "Unnamed" }.uppercase(), style = HeadingStyle.copy(fontSize = 20.sp))
        BodyText(listOf("Level 1 ${s.race} ${s.className}".replace("  ", " ").trim(), s.backgroundName).filter { it.isNotBlank() }.joinToString(" · "))
        if (s.alignment.isNotEmpty()) MutedText(s.alignment)
    }
    Spacer(Modifier.height(10.dp))
    val tiles = listOf(
        "${s.maxHp}" to "HP", "${s.armorClass}" to "AC", signed(s.initiative) to "Init", "${s.speed}" to "Speed",
        "1d${s.hitDie}" to "Hit die", signed(s.proficiencyBonus) to "Prof", "${s.passivePerception}" to "Passive", (s.size.firstOrNull()?.toString() ?: "–") to "Size",
    )
    CardGrid(tiles, 4) { (value, caption), modifier -> StatTile(value, caption, modifier) }
    Spacer(Modifier.height(8.dp))
    CardGrid(ABILITY_KEYS, 6) { a, modifier ->
        StatTile(signed(s.modifiers.getValue(a)), "${short(a)} ${s.scores.getValue(a)}", modifier)
    }
    Spacer(Modifier.height(8.dp))
    AppCard(Modifier.fillMaxWidth()) {
        LabelledRow("Saves", s.saves.joinToString { short(it) })
        LabelledRow("Skills", s.skills.joinToString { rules.skillName(it) + if (it in s.expertise) " (Expertise)" else "" })
        LabelledRow("Tools", s.tools.joinToString { rules.toolName(it) })
        LabelledRow("Feats", s.feats.joinToString())
        LabelledRow("Class option", s.classOptions.joinToString().ifEmpty { "None at level 1" })
        LabelledRow("Mastery", s.masteries.joinToString { rules.weaponName(it) })
        LabelledRow("Languages", s.languages.joinToString { rules.languageName(it) })
        LabelledRow("Gold", "${s.gold} GP")
    }
    if (spells.isNotEmpty()) {
        SectionHeader("Spells")
        val byLevel = spells.groupBy { spellData?.spell(it.key)?.level ?: 0 }.toSortedMap()
        AppCard(Modifier.fillMaxWidth()) {
            byLevel.forEach { (level, list) ->
                LabelledRow(if (level == 0) "Cantrips" else "Level $level", list.joinToString { c ->
                    (spellData?.spell(c.key)?.name ?: c.key) + if (level > 0 && !c.prepared) " (in book)" else ""
                })
            }
        }
    }
    if (s.equipment.isNotEmpty()) {
        SectionHeader("Equipment")
        s.equipment.forEach { BodyText(it, Modifier.padding(bottom = 4.dp)) }
        MutedText("AC above doesn't count armour. Update it on your sheet when you put armour on.")
    }
    if (s.traits.isNotEmpty()) {
        SectionHeader("Traits")
        s.traits.forEach { t ->
            Row(Modifier.padding(bottom = 4.dp)) {
                Text(t.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.width(150.dp))
                Text(t.description, color = AppColors.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
        }
    }
    if (open.isNotEmpty()) {
        SectionHeader("Still to choose", "${open.size}")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            open.forEach { o ->
                AppCard(Modifier.fillMaxWidth(), onClick = { onGoTo(o.step) }) {
                    Text(o.message, color = AppColors.Warning, fontSize = 14.sp)
                    MutedText("Go to ${o.step.label} ›")
                }
            }
        }
    }
}
