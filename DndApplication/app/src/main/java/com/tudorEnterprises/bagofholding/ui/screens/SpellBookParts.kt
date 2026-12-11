package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.CharacterSpell
import com.tudorEnterprises.bagofholding.objects.CharacterMath
import com.tudorEnterprises.bagofholding.objects.RulesText
import com.tudorEnterprises.bagofholding.objects.SheetLogic
import com.tudorEnterprises.bagofholding.objects.SrdSpell
import com.tudorEnterprises.bagofholding.objects.SrdSpellRepository
import com.tudorEnterprises.bagofholding.objects.SrdSpells
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.LabelledRow
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SwitchRow
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import com.tudorEnterprises.bagofholding.ui.components.annotated
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

private val RowShape = RoundedCornerShape(12.dp)

/**
 * The sheet's Spells tab (#135, #136), as the canvas has it: spell save DC and attack, the spell slots, the character's
 * spells, and "Look up a spell". Tapping a spell opens [SpellSheet]. [onSetSpells] (null when read-only) saves the
 * character's new list of spells.
 */
@Composable
internal fun SpellsTab(sheet: CharacterSheet, onSetSlots: ((Int, Int) -> Unit)?, onSetSpells: ((List<CharacterSpell>) -> Unit)?) {
    val context = LocalContext.current
    val all by produceState<List<SrdSpell>?>(null) { value = SrdSpellRepository.load(context) }
    var open by remember { mutableStateOf<String?>(null) }
    val mine = sheet.spells.orEmpty()

    val dc = SrdSpells.saveDc(sheet)
    val attack = SrdSpells.attackBonus(sheet)
    if (dc != null && attack != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            StatLine("Spell save DC", dc.toString())
            StatLine("Spell attack", CharacterMath.formatModifier(attack))
        }
    }
    if (SheetLogic.hasSpellSlots(sheet)) {
        SpellSlotsCard(SheetLogic.slotRows(sheet), onSetSlots)
        Text(SheetLogic.slotRecovery(sheet.pactMagic), fontSize = 13.sp, color = AppColors.Muted)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("YOUR SPELLS", style = LabelStyle)
        SrdSpells.countsLine(sheet)?.let { MutedText(it) }
        if (mine.isEmpty()) {
            MutedText(if (onSetSpells != null) "No spells yet. Look one up below to add it." else "No spells chosen yet.")
        }
        mine.forEach { s ->
            val srd = all?.firstOrNull { it.key == s.key }
            SpellRow(
                badge = s.level.toString(), name = s.name, meta = srd?.let { SrdSpells.meta(it) },
                tag = SrdSpells.tag(s, sheet.spellcastingClass), tagGold = s.prepared && s.level > 0,
            ) { open = s.key }
        }
    }

    SpellLookup(sheet, all, onOpen = { open = it })

    open?.let { key ->
        SpellSheet(
            spell = all?.firstOrNull { it.key == key }, loading = all == null,
            fallbackName = mine.firstOrNull { it.key == key }?.name ?: key,
            owned = mine.firstOrNull { it.key == key },
            classKey = sheet.spellcastingClass,
            onAdd = onSetSpells?.let { set -> { spell: SrdSpell -> set(SrdSpells.added(mine, spell)) } },
            onPrepared = onSetSpells?.let { set -> { prepared: Boolean -> set(SrdSpells.withPrepared(mine, key, prepared)) } },
            onRemove = onSetSpells?.let { set -> { set(SrdSpells.removed(mine, key)); open = null } },
            onDismiss = { open = null },
        )
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label ", fontSize = 13.sp, color = AppColors.Muted)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.Text)
    }
}

/** A spell as a row: level badge, name, its casting time and range, and a tag on the right. */
@Composable
private fun SpellRow(badge: String, name: String, meta: String?, tag: String?, tagGold: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RowShape).background(AppColors.Card)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(AppColors.CardRaised), contentAlignment = Alignment.Center) {
            Text(badge, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.GoldLight)
        }
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!meta.isNullOrBlank()) Text(meta, fontSize = 12.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tag != null) Text(tag, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (tagGold) AppColors.GoldLight else AppColors.Muted)
    }
}

/**
 * "Look up a spell": a search over the SRD spells. While the character's class is known, "<Class> spells" (on at first)
 * lists that class's spells up to the highest level they have slots for, even before typing; off, it searches them all.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpellLookup(sheet: CharacterSheet, all: List<SrdSpell>?, onOpen: (String) -> Unit) {
    val classKey = sheet.spellcastingClass?.takeIf { k -> all.orEmpty().any { k in it.classes } }
    var query by remember { mutableStateOf("") }
    var classOnly by remember { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("LOOK UP A SPELL", style = LabelStyle)
        AppTextField(value = query, onValueChange = { query = it.take(40) }, label = "Look up a spell")
        if (classKey != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppChip("${classKey.replaceFirstChar { it.uppercase() }} spells", selected = classOnly, onClick = { classOnly = !classOnly })
            }
        }
        val loaded = all
        when {
            loaded == null -> MutedText("Loading the spells…")
            loaded.isEmpty() -> MutedText("Couldn't load the spells. They need the internet once; after that they work offline.")
            else -> {
                val useClass = if (classOnly) classKey else null
                val (matches, more) = SrdSpells.search(loaded, query, useClass, SrdSpells.maxSpellLevel(sheet))
                when {
                    useClass == null && query.isBlank() -> MutedText("Type a spell's name to look it up.")
                    matches.isEmpty() -> MutedText("No spells match \"${query.trim()}\".")
                }
                val mine = sheet.spells.orEmpty().map { it.key }.toSet()
                matches.forEach { s ->
                    SpellRow(s.level.toString(), s.name, SrdSpells.meta(s), "Yours".takeIf { s.key in mine }, false) { onOpen(s.key) }
                }
                if (more) MutedText("Keep typing to narrow these down.")
            }
        }
    }
}

/**
 * One spell's details: level and school, casting time, range, components, duration, the rules text and what it does at
 * higher levels. With the callbacks (the character's owner), it adds the spell, switches Prepared, or removes it.
 */
@Composable
internal fun SpellSheet(
    spell: SrdSpell?,
    loading: Boolean,
    fallbackName: String,
    owned: CharacterSpell?,
    classKey: String?,
    onAdd: ((SrdSpell) -> Unit)?,
    onPrepared: ((Boolean) -> Unit)?,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    LazyFormSheet(title = spell?.name ?: fallbackName, onDismiss = onDismiss, confirmText = null, onConfirm = {}, dismissText = "Close") {
        if (spell == null) {
            item { MutedText(if (loading) "Loading the spell…" else "Couldn't load this spell's details. They need the internet once; after that they work offline.") }
        } else {
            item { SpellHeader(spell) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    LabelledRow("Casting time", spell.castingTime)
                    LabelledRow("Range", spell.range)
                    LabelledRow("Components", spell.components)
                    LabelledRow("Duration", spell.duration)
                    if (spell.classes.isNotEmpty()) LabelledRow("Classes", SrdSpells.classesLine(spell))
                }
            }
            item { RulesParagraphs(spell.description) }
            if (spell.higherLevel.isNotBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (spell.level == 0) "CANTRIP UPGRADE" else "USING A HIGHER-LEVEL SPELL SLOT", style = LabelStyle)
                        RulesParagraphs(spell.higherLevel)
                    }
                }
            }
            if (owned != null && owned.level > 0 && onPrepared != null) {
                item {
                    SwitchRow(
                        label = "Prepared", checked = owned.prepared, onCheckedChange = onPrepared,
                        note = if (classKey == "wizard") "Off, it stays in your spellbook." else "Off, it stays on your list but isn't prepared.",
                    )
                }
            }
            if (owned == null && onAdd != null) item { PrimaryButton("Add to my spells", onClick = { onAdd(spell) }, modifier = Modifier.fillMaxWidth()) }
            if (owned != null && onRemove != null) item { SecondaryButton("Remove from my spells", onClick = onRemove) }
            item { Text("Rules text from the SRD 5.2.1 (CC-BY-4.0).", color = AppColors.Dim, fontSize = 12.sp) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpellHeader(spell: SrdSpell) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tag(SrdSpells.levelLine(spell), TagStyle.Gold)
        if (spell.concentration) Tag("Concentration", TagStyle.Info)
        if (spell.ritual) Tag("Ritual", TagStyle.Info)
    }
}

@Composable
private fun RulesParagraphs(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RulesText.paragraphs(text).forEach { Text(annotated(it), color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp) }
    }
}
