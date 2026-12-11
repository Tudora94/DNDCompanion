package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.objects.CharacterMath
import com.tudorEnterprises.bagofholding.objects.LevelUpLogic
import com.tudorEnterprises.bagofholding.objects.LevelUpSpellPlan
import com.tudorEnterprises.bagofholding.objects.LevelUpSpellRepository
import com.tudorEnterprises.bagofholding.objects.LevelUpSpells
import com.tudorEnterprises.bagofholding.objects.SrdSpell
import com.tudorEnterprises.bagofholding.objects.SrdSpells
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.random.Random

/** The player's choices so far. [roll] is 0 until they roll. */
internal data class LevelUpChoices(
    val average: Boolean = true,
    val roll: Int = 0,
    val increases: Map<String, Int> = emptyMap(),
    val cantrips: List<String> = emptyList(),
    val spells: List<String> = emptyList(),
)

internal enum class LevelUpStep(val label: String) { HitPoints("Hit points"), Abilities("Ability scores"), Spells("Spells"), Review("Review") }

/**
 * The canvas's Level up page, for the level the GM awarded: hit points (average or a roll of the Hit Die), the Ability
 * Score Improvement at the levels that give one, new spells when the level brings them (#277), then a review. The server checks everything again when it's taken.
 */
@Composable
fun LevelUpScreen(navController: NavController, characterId: Int, characterName: String) {
    val context = LocalContext.current
    val sql = remember { CharacterSqlActivity(context) }
    val scope = rememberCoroutineScope()

    DndApplicationTheme {
        val cached by sql.getSheetFlow(characterId).collectAsStateWithLifecycle(initialValue = null)
        LaunchedEffect(characterId) { CharacterHttp(context).getCharacterSheet(characterId)?.let { sql.saveSheet(it) } }

        var choices by remember { mutableStateOf(LevelUpChoices()) }
        var step by remember { mutableStateOf(LevelUpStep.HitPoints) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        var spellData by remember { mutableStateOf<LevelUpSpellRepository.Loaded?>(null) }
        LaunchedEffect(Unit) { spellData = LevelUpSpellRepository.load(context) }

        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            val sheet = cached
            if (sheet == null) {
                Text("Loading…", color = AppColors.Muted, modifier = Modifier.padding(innerPadding).padding(20.dp))
                return@Scaffold
            }
            LevelUpView(
                sheet = sheet,
                characterName = characterName,
                step = step,
                choices = choices,
                busy = busy,
                error = error,
                spellData = spellData,
                modifier = Modifier.padding(innerPadding),
                onBack = { navController.navigateUp() },
                onChoices = { choices = it },
                onStep = { error = null; step = it },
                onFinish = {
                    busy = true
                    error = null
                    scope.launch {
                        val updateTime = maxOf(Instant.now().epochSecond, sheet.updateTime + 1)
                        val plan = spellData?.let { LevelUpSpells.plan(sheet, it.classLevels) }
                        val newSpells = plan?.let { LevelUpSpells.toAdd(it, choices.cantrips, choices.spells) }.orEmpty()
                        val (result, message) = CharacterHttp(context).levelUp(
                            characterId,
                            if (choices.average) "average" else "roll",
                            choices.roll,
                            choices.increases,
                            updateTime,
                            newSpells,
                        )
                        if (result != null) {
                            sql.saveSheet(
                                sheet.copy(
                                    level = result.level, maxHp = result.maxHp, currentHp = result.currentHp,
                                    strength = result.strength, dexterity = result.dexterity, constitution = result.constitution,
                                    intelligence = result.intelligence, wisdom = result.wisdom, charisma = result.charisma,
                                    levelUpPending = false, updateTime = updateTime,
                                )
                            )
                            // The new spells come back with the sheet (names, levels, the new table's counts).
                            CharacterHttp(context).getCharacterSheet(characterId)?.let { sql.saveSheet(it) }
                            navController.navigateUp()
                        } else error = message
                        busy = false
                    }
                },
            )
        }
    }
}

/**
 * The steps this level has: Ability scores only at the levels that give an improvement, Spells only when the level
 * brings new spells ([plan], once the spells have loaded).
 */
internal fun levelUpSteps(sheet: CharacterSheet, plan: LevelUpSpellPlan? = null): List<LevelUpStep> = LevelUpStep.entries.filter {
    when (it) {
        LevelUpStep.Abilities -> LevelUpLogic.givesImprovement(sheet.className, sheet.level + 1)
        LevelUpStep.Spells -> plan != null && !plan.isEmpty
        else -> true
    }
}

@Composable
internal fun LevelUpView(
    sheet: CharacterSheet,
    characterName: String,
    step: LevelUpStep,
    choices: LevelUpChoices,
    busy: Boolean,
    error: String?,
    modifier: Modifier = Modifier,
    spellData: LevelUpSpellRepository.Loaded? = null,
    onBack: () -> Unit,
    onChoices: (LevelUpChoices) -> Unit,
    onStep: (LevelUpStep) -> Unit,
    onFinish: () -> Unit,
    rollDie: (Int) -> Int = { Random.nextInt(1, it + 1) },
) {
    val newLevel = sheet.level + 1
    val plan = spellData?.let { LevelUpSpells.plan(sheet, it.classLevels) }
    val steps = levelUpSteps(sheet, plan)
    val index = steps.indexOf(step).coerceAtLeast(0)
    val newCon = sheet.constitution + (choices.increases["con"] ?: 0)
    val roll = if (choices.average) LevelUpLogic.average(sheet.hitDie) else choices.roll
    val gain = if (roll > 0) LevelUpLogic.hpGain(roll, sheet.constitution, newCon, newLevel) else 0
    val pointsLeft = 2 - choices.increases.values.sum()
    val ready = when (step) {
        LevelUpStep.HitPoints -> roll > 0
        LevelUpStep.Abilities -> pointsLeft == 0
        LevelUpStep.Spells -> plan == null || spellData == null || LevelUpSpells.complete(spellData.spells, sheet, plan, choices.cantrips, choices.spells)
        LevelUpStep.Review -> true
    }

    Column(modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeaderIconButton(CanvasIcons.Back, "Back to the sheet", onBack)
            Column(Modifier.weight(1f)) {
                Text("Level up to $newLevel", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = AppColors.Gold)
                Text(listOf(characterName, sheet.className).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 13.sp, color = AppColors.Muted)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, s ->
                Column(Modifier.weight(1f).semantics { selected = i == index }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Spacer(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i <= index) AppColors.Gold else AppColors.CardRaised))
                    Text(
                        s.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = when { i == index -> AppColors.GoldLight; i < index -> AppColors.Text; else -> AppColors.Dim },
                    )
                }
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (step) {
                LevelUpStep.HitPoints -> HitPointsStep(sheet, choices, gain, onChoices, rollDie)
                LevelUpStep.Abilities -> AbilitiesStep(sheet, choices, pointsLeft, onChoices)
                LevelUpStep.Spells -> if (plan != null && spellData != null) SpellsStep(sheet, plan, spellData.spells, choices, onChoices)
                LevelUpStep.Review -> ReviewStep(sheet, newLevel, gain, choices, spellData?.spells.orEmpty())
            }
            if (error != null) Text(error, fontSize = 14.sp, color = AppColors.Warning)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (index > 0) {
                OutlineAction("Back", { onStep(steps[index - 1]) }, color = AppColors.Text, border = AppColors.Outline, fontSize = 16, modifier = Modifier.weight(1f).heightIn(min = 56.dp))
            }
            val last = step == LevelUpStep.Review
            GoldAction(
                when {
                    last -> "Finish level up"
                    ready -> "Next"
                    step == LevelUpStep.HitPoints -> "Choose how to add HP"
                    step == LevelUpStep.Spells -> "Choose your new spells"
                    else -> "Spend both points"
                },
                { if (last) onFinish() else onStep(steps[index + 1]) },
                enabled = ready && !busy,
                modifier = Modifier.weight(2f),
            )
        }
    }
}

@Composable
private fun StepTitle(text: String) = Text(text, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = AppColors.GoldLight)

@Composable
private fun StepIntro(text: String) = Text(text, fontSize = 15.sp, lineHeight = 22.sp, color = AppColors.Muted)

@Composable
private fun HitPointsStep(sheet: CharacterSheet, choices: LevelUpChoices, gain: Int, onChoices: (LevelUpChoices) -> Unit, rollDie: (Int) -> Int) {
    val die = sheet.hitDie
    val con = CharacterMath.formatModifier(LevelUpLogic.modifier(sheet.constitution))
    StepTitle("Hit points")
    StepIntro("Add your Hit Die (d$die) plus your Constitution modifier ($con). Roll, or take the average.")
    val avg = LevelUpLogic.average(die)
    val m = LevelUpLogic.modifier(sheet.constitution)
    val conWords = if (m >= 0) "+ $m Constitution" else "− ${-m} Constitution"
    HpOption(
        "Take the average", "$avg $conWords",
        "+${LevelUpLogic.hpGain(avg, sheet.constitution, sheet.constitution, sheet.level + 1)}", choices.average,
    ) { onChoices(choices.copy(average = true)) }
    val rolled = choices.roll > 0
    HpOption(
        if (rolled) "Rolled ${choices.roll} on the d$die" else "Roll 1d$die",
        if (rolled) "Tap to roll again" else "Then $conWords",
        if (rolled) "+${LevelUpLogic.hpGain(choices.roll, sheet.constitution, sheet.constitution, sheet.level + 1)}" else "d$die",
        !choices.average,
    ) { onChoices(choices.copy(average = false, roll = rollDie(die))) }
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(AppColors.Card).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Max HP", fontSize = 15.sp, color = AppColors.Muted, modifier = Modifier.weight(1f))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = AppColors.Dim, fontSize = 15.sp)) { append("${sheet.maxHp} → ") }
                withStyle(SpanStyle(color = AppColors.Healthy, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp)) { append("${sheet.maxHp + gain}") }
            },
        )
    }
}

@Composable
private fun HpOption(label: String, sub: String, value: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape)
            .background(if (on) AppColors.CardSelected else AppColors.Card).border(1.dp, if (on) AppColors.Gold else AppColors.Border, shape)
            .semantics { selected = on }.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            Text(sub, fontSize = 13.sp, color = AppColors.Muted)
        }
        Text(value, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = AppColors.GoldLight)
    }
}

private val ABILITY_LABELS = mapOf("str" to "STR", "dex" to "DEX", "con" to "CON", "int" to "INT", "wis" to "WIS", "cha" to "CHA")

private fun CharacterSheet.score(ability: String): Int = when (ability) {
    "str" -> strength; "dex" -> dexterity; "con" -> constitution; "int" -> intelligence; "wis" -> wisdom; else -> charisma
}

@Composable
private fun AbilitiesStep(sheet: CharacterSheet, choices: LevelUpChoices, pointsLeft: Int, onChoices: (LevelUpChoices) -> Unit) {
    StepTitle("Ability Score Improvement")
    StepIntro("Level ${sheet.level + 1} gives you an Ability Score Improvement: +2 to one score, or +1 to two. (Other feats aren't in the app yet.)")
    Text("SPEND 2 POINTS · $pointsLeft LEFT", style = LabelStyle)
    LevelUpLogic.ABILITIES.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { a ->
                val add = choices.increases[a] ?: 0
                val base = sheet.score(a)
                val label = ABILITY_LABELS.getValue(a)
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier.weight(1f).clip(shape).background(if (add > 0) AppColors.CardSelected else AppColors.Card)
                        .border(1.dp, if (add > 0) AppColors.Gold else AppColors.Border, shape)
                        .semantics { contentDescription = "$label ${base + add}" + if (add > 0) ", plus $add" else "" }
                        .clickable(role = Role.Button) { onChoices(choices.copy(increases = LevelUpLogic.tap(choices.increases, a, base))) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val fg = if (add > 0) AppColors.GoldLight else AppColors.Text
                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, color = AppColors.Muted)
                    Text("${base + add}", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = fg)
                    Text(if (add > 0) "+$add" else " ", fontSize = 11.sp, color = fg)
                }
            }
        }
    }
    Text("Tap to add a point, tap again to take it back. 20 is the most for any score.", fontSize = 13.sp, color = AppColors.Dim)
}

/**
 * The level's new spells (#277): the new cantrips and spells from the class list, ones the character has left out.
 * Tapping a spell picks it; "Read" opens its rules text.
 */
@Composable
private fun SpellsStep(sheet: CharacterSheet, plan: LevelUpSpellPlan, all: List<SrdSpell>, choices: LevelUpChoices, onChoices: (LevelUpChoices) -> Unit) {
    var reading by remember { mutableStateOf<String?>(null) }
    val className = plan.classKey.replaceFirstChar { it.uppercase() }
    StepTitle("New spells")
    StepIntro(
        if (plan.classKey == "wizard") "Add ${plan.spells} Wizard spells to your spellbook, of up to level ${plan.maxSpellLevel}." +
            (if (plan.cantrips > 0) " You also learn ${plan.cantrips} new cantrip${if (plan.cantrips == 1) "" else "s"}." else "")
        else "Level ${sheet.level + 1} gives you " + listOfNotNull(
            plan.cantrips.takeIf { it > 0 }?.let { "$it new cantrip${if (it == 1) "" else "s"}" },
            plan.spells.takeIf { it > 0 }?.let { "$it new spell${if (it == 1) "" else "s"} of up to level ${plan.maxSpellLevel}" },
        ).joinToString(" and ") + "."
    )
    for (cantrips in listOf(true, false)) {
        val needed = LevelUpSpells.needed(all, sheet, plan, cantrips)
        if ((if (cantrips) plan.cantrips else plan.spells) == 0) continue
        val picked = if (cantrips) choices.cantrips else choices.spells
        val title = if (cantrips) "$className cantrips" else if (plan.classKey == "wizard") "For your spellbook" else "$className spells"
        Text("${title.uppercase()} · ${picked.size} OF $needed", style = LabelStyle)
        val options = LevelUpSpells.options(all, sheet, plan, cantrips)
        if (options.isEmpty()) Text("You already have every one of these.", fontSize = 14.sp, color = AppColors.Muted)
        options.forEach { spell ->
            val on = spell.key in picked
            val enabled = on || picked.size < needed
            SpellChoiceRow(spell, on, enabled, onPick = {
                val next = if (on) picked - spell.key else picked + spell.key
                onChoices(if (cantrips) choices.copy(cantrips = next) else choices.copy(spells = next))
            }, onRead = { reading = spell.key })
        }
    }
    if (plan.classKey == "wizard" && plan.spells > plan.preparedRoom) {
        Text("Some new spells go in your spellbook unprepared. Change which are prepared on your Spells tab.", fontSize = 13.sp, color = AppColors.Dim)
    }
    reading?.let { key ->
        SpellSheet(spell = all.firstOrNull { it.key == key }, loading = false, fallbackName = key, owned = null, classKey = null,
            onAdd = null, onPrepared = null, onRemove = null, onDismiss = { reading = null })
    }
}

@Composable
private fun SpellChoiceRow(spell: SrdSpell, on: Boolean, enabled: Boolean, onPick: () -> Unit, onRead: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
            .background(if (on) AppColors.CardSelected else AppColors.Card).border(1.dp, if (on) AppColors.Gold else AppColors.Border, shape)
            .semantics { selected = on }.clickable(enabled = enabled, role = Role.Checkbox, onClick = onPick)
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(spell.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (enabled) AppColors.Text else AppColors.Dim)
            Text(SrdSpells.meta(spell), fontSize = 13.sp, color = AppColors.Muted)
        }
        Text("Read", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Gold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onRead).padding(horizontal = 10.dp, vertical = 8.dp))
    }
}

@Composable
private fun ReviewStep(sheet: CharacterSheet, newLevel: Int, gain: Int, choices: LevelUpChoices, spells: List<SrdSpell>) {
    StepTitle("Check and finish")
    val rows = buildList {
        add("Level" to listOf(sheet.className.ifBlank { "Level" }, "${sheet.level} → $newLevel").joinToString(" "))
        add("Max HP" to "${sheet.maxHp} → ${sheet.maxHp + gain} (+$gain${if (choices.average) ", average" else ", rolled ${choices.roll}"})")
        if (choices.increases.isNotEmpty()) {
            add(
                "Abilities" to LevelUpLogic.ABILITIES.filter { (choices.increases[it] ?: 0) > 0 }.joinToString(", ") {
                    "${ABILITY_LABELS.getValue(it)} ${sheet.score(it)} → ${sheet.score(it) + choices.increases.getValue(it)}"
                }
            )
        }
        val name = { key: String -> spells.firstOrNull { it.key == key }?.name ?: key }
        if (choices.cantrips.isNotEmpty()) add("Cantrips" to choices.cantrips.joinToString { name(it) })
        if (choices.spells.isNotEmpty()) add("Spells" to choices.spells.joinToString { name(it) })
    }
    rows.forEach { (k, v) ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Card).padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(k, fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.width(96.dp))
            Text(v, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, modifier = Modifier.weight(1f))
        }
    }
    Text("Your GM sees the new level on the campaign screen.", fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Dim)
}
