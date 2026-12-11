package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ConditionRulesSheet
import com.tudorEnterprises.bagofholding.ui.components.ConditionRulesLink
import com.tudorEnterprises.bagofholding.objects.DiceLogic
import com.tudorEnterprises.bagofholding.ui.components.RollModeRow
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.ItemCategory
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import com.tudorEnterprises.bagofholding.objects.CharacterMath
import com.tudorEnterprises.bagofholding.objects.SheetLogic
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.components.dashedBorder
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import kotlin.random.Random

/** An item the character holds, as the Gear tab lists it. */
internal data class GearRow(val name: String, val meta: String, val quantity: Int)

/** "Weapon · 1d8 slashing", "Consumable · Regain 2d4 + 2", or "" with nothing to say. */
internal fun gearMeta(d: ItemDetails): String = listOfNotNull(
    if (d.attunement) "Attunement" else null,
    ItemCategory.fromValue(d.category)?.label,
    d.damage?.takeIf { it.isNotBlank() },
    d.armorClass?.let { "AC $it" },
    d.useRoll?.takeIf { it.isNotBlank() },
    if (d.hasCharges) "${d.charges ?: 0} / ${d.maxCharges} charges" else null,
).joinToString(" · ")

/** The canvas's light toast. */
@Composable
internal fun ParchmentSnackbar(data: SnackbarData) =
    Snackbar(data, containerColor = AppColors.Parchment, contentColor = AppColors.Background, actionColor = AppColors.InkRed, dismissActionContentColor = AppColors.InkMuted)

private val CardShape = RoundedCornerShape(16.dp)
private val TileShape = RoundedCornerShape(12.dp)
private val SmallShape = RoundedCornerShape(10.dp)

@Composable
internal fun CharacterSheetView(
    sheet: CharacterSheet,
    characterName: String,
    canEdit: Boolean,
    profs: Set<String>,
    attacks: List<SheetLogic.Attack>,
    items: List<GearRow>,
    tab: SheetTab,
    message: String?,
    onTab: (SheetTab) -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAdjustHp: (Int) -> Unit,
    onShortRest: () -> Unit,
    onLongRest: () -> Unit,
    onRoll: (SheetLogic.Attack, DiceLogic.Mode) -> Unit,
    onAddItem: (() -> Unit)?,
    onAddNote: () -> Unit,
    onLevelUp: (() -> Unit)? = null,
    emptyGearText: String = SheetLogic.NO_ITEMS,
    /** Spends or gets back spell slots (level, slots now spent); null shows them read-only. */
    onSetSlots: ((Int, Int) -> Unit)? = null,
    /** Saves the character's new list of spells (#136); null shows them read-only. */
    onSetSpells: ((List<com.tudorEnterprises.bagofholding.dataModels.CharacterSpell>) -> Unit)? = null,
) {
    val tabs = SheetTab.entries.filter { it != SheetTab.Spells || SheetLogic.hasSpellsTab(sheet) }
    val shown = if (tab in tabs) tab else SheetTab.Actions
    Column(Modifier.fillMaxSize()) {
        SheetHero(sheet, characterName, canEdit, onBack, onEdit)
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (message != null) Text(message, color = AppColors.Error, fontSize = 14.sp)
            if (onLevelUp != null) LevelReadyBanner(sheet.level + 1, onLevelUp)
            if (!sheet.exists) {
                Text(
                    if (canEdit) "No sheet filled in yet. Tap the pencil to add your stats." else "This player hasn't filled in their sheet yet.",
                    color = AppColors.Muted, fontSize = 14.sp,
                )
            }
            HpCard(sheet, canEdit, onAdjustHp, onShortRest, onLongRest)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetLogic.coreStats(sheet).forEach { (k, v) -> CoreTile(k, v, Modifier.weight(1f)) }
            }
            SheetTabs(tabs, shown, onTab)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (shown) {
                SheetTab.Actions -> ActionsTab(sheet, canEdit, profs, attacks, onRoll)
                SheetTab.Spells -> SpellsTab(sheet, onSetSlots, onSetSpells)
                SheetTab.Gear -> GearTab(sheet, items, emptyGearText, onAddItem)
                SheetTab.Notes -> NotesTab(sheet, canEdit, onAddNote)
            }
        }
    }
}

// ---------- header ----------

/** "Level 8 is ready · Level up": the GM has awarded a level. */
@Composable
private fun LevelReadyBanner(level: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(AppColors.CardRaised).border(1.dp, AppColors.Gold, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(CanvasIcons.Up, contentDescription = null, tint = AppColors.GoldLight, modifier = Modifier.size(18.dp))
        Text("Level $level is ready", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.GoldLight, modifier = Modifier.weight(1f))
        Text("Level up", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.GoldLight)
    }
}

@Composable
private fun SheetHero(sheet: CharacterSheet, characterName: String, canEdit: Boolean, onBack: () -> Unit, onEdit: () -> Unit) {
    // The canvas has an illustration here; until there's art to ship, a dark plum wash.
    Column(
        Modifier.fillMaxWidth().height(150.dp)
            .background(Brush.verticalGradient(listOf(AppColors.CardRaised, AppColors.Field)))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroButton("Back", onBack) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = AppColors.Text, modifier = Modifier.size(26.dp)) }
            Spacer(Modifier.weight(1f))
            SheetLogic.conditionPill(sheet.conditions)?.let {
                var rulesOpen by remember { mutableStateOf(false) }
                Text(
                    it, color = AppColors.InfoText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).background(AppColors.Info)
                        .clickable(role = Role.Button, onClickLabel = "Read the rules") { rulesOpen = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                if (rulesOpen) ConditionRulesSheet(sheet.conditions.orEmpty(), onDismiss = { rulesOpen = false })
            }
            if (canEdit) {
                Spacer(Modifier.width(8.dp))
                HeroButton("Edit character", onEdit) { Icon(Icons.Filled.Edit, null, tint = AppColors.Text, modifier = Modifier.size(18.dp)) }
            }
        }
        Column {
            Text(characterName, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp, color = AppColors.GoldLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(SheetLogic.summaryLine(sheet), fontSize = 13.sp, lineHeight = 18.sp, color = AppColors.Text, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun HeroButton(description: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(TileShape).background(AppColors.Background.copy(alpha = 0.8f)).border(1.dp, AppColors.Border, TileShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { icon() }
}

// ---------- HP, Hit Dice, core stats, tabs ----------

@Composable
private fun HpCard(sheet: CharacterSheet, canEdit: Boolean, onAdjustHp: (Int) -> Unit, onShortRest: () -> Unit, onLongRest: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(AppColors.Card).border(1.dp, AppColors.Border, CardShape).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (canEdit) StepBox("−", "Take 1 damage", AppColors.DangerText) { onAdjustHp(-1) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("HIT POINTS", style = LabelStyle.copy(fontSize = 11.sp, lineHeight = 14.sp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${sheet.currentHp}", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, color = AppColors.Text)
                    Text(" / ${sheet.maxHp}", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 24.sp, color = AppColors.Muted)
                    if (sheet.tempHp > 0) Text(" +${sheet.tempHp} temp", fontSize = 13.sp, lineHeight = 22.sp, color = AppColors.InfoText)
                }
            }
            if (canEdit) StepBox("+", "Heal 1", AppColors.InfoText) { onAdjustHp(1) }
        }
        HpTrack(sheet)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text("Hit Dice ", fontSize = 13.sp, color = AppColors.Muted)
                Text("${SheetLogic.hitDiceLeft(sheet)} / ${sheet.level}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.Text)
                Text(" d${sheet.hitDie}", fontSize = 13.sp, color = AppColors.Muted)
            }
            if (canEdit) {
                SmallAction("Short rest", onShortRest, enabled = SheetLogic.hitDiceLeft(sheet) > 0 && sheet.currentHp < sheet.maxHp, gold = true)
                SmallAction("Long rest", onLongRest, enabled = true, gold = false)
            }
        }
    }
}

/** The HP bar: red for HP, blue for temporary HP after it. */
@Composable
private fun HpTrack(sheet: CharacterSheet) {
    val total = maxOf(sheet.maxHp + sheet.tempHp, 1).toFloat()
    val hp = (sheet.currentHp.coerceAtMost(sheet.maxHp) / total).coerceIn(0f, 1f)
    val temp = (sheet.tempHp / total).coerceIn(0f, 1f - hp)
    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(AppColors.CardRaised)) {
        if (hp > 0f) Box(Modifier.weight(hp).fillMaxSize().background(AppColors.Ember))
        if (temp > 0f) Box(Modifier.weight(temp).fillMaxSize().background(AppColors.InfoBright))
        if (hp + temp < 1f) Spacer(Modifier.weight(1f - hp - temp))
    }
}

@Composable
private fun StepBox(symbol: String, description: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(TileShape).background(AppColors.Background).border(1.dp, AppColors.Outline, TileShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, fontSize = 22.sp, color = color) }
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit, enabled: Boolean, gold: Boolean) {
    val fg = when { !enabled -> AppColors.Dim; gold -> AppColors.GoldLight; else -> AppColors.Text }
    Box(
        Modifier.height(36.dp).clip(SmallShape)
            .background(if (gold) Color.Transparent else AppColors.Background)
            .border(1.dp, if (gold && enabled) AppColors.Gold else AppColors.Outline, SmallShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 13.sp, fontWeight = if (gold) FontWeight.SemiBold else FontWeight.Medium, color = fg) }
}

@Composable
private fun CoreTile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(TileShape).border(1.dp, AppColors.Border, TileShape).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp, color = AppColors.GoldLight)
        Text(label, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, color = AppColors.Muted)
    }
}

@Composable
private fun SheetTabs(tabs: List<SheetTab>, tab: SheetTab, onTab: (SheetTab) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            tabs.forEach { t ->
                val on = t == tab
                Column(
                    Modifier.weight(1f).height(44.dp).clickable(role = Role.Tab) { onTab(t) }.semantics { selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(t.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) AppColors.GoldLight else AppColors.Muted)
                    }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) AppColors.Gold else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Border))
    }
}

// ---------- tabs ----------

/**
 * Spell slots as the canvas draws them: a row of pips per spell level, gold while available and hollow once spent.
 * Tapping a pip spends it (and the ones before it) or gets it back (and the ones after it). Read-only when [onSet] is null.
 * Also on the player's live screen.
 */
@Composable
internal fun SpellSlotsCard(rows: List<SheetLogic.SlotRow>, onSet: ((Int, Int) -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(AppColors.Card).border(1.dp, AppColors.Border, CardShape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(if (onSet != null) "SPELL SLOTS · TAP TO SPEND" else "SPELL SLOTS", style = LabelStyle)
        rows.forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Level ${row.level}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, modifier = Modifier.width(56.dp))
                repeat(row.total) { i ->
                    val spent = i < row.used
                    val label = "Level ${row.level} slot ${i + 1}, ${if (spent) "spent" else "available"}"
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(if (spent) Color.Transparent else AppColors.Gold)
                            .border(2.dp, AppColors.Gold, CircleShape)
                            .let { m -> if (onSet != null) m.clickable(role = Role.Button) { onSet(row.level, SheetLogic.usedAfterTap(row, i)) } else m }
                            .semantics { contentDescription = label },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionsTab(sheet: CharacterSheet, canEdit: Boolean, profs: Set<String>, attacks: List<SheetLogic.Attack>, onRoll: (SheetLogic.Attack, DiceLogic.Mode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetLogic.ABILITIES.forEach { a ->
            val proficient = "save:${a.key}" in profs
            Column(
                Modifier.weight(1f).clip(SmallShape).background(AppColors.Card).border(1.dp, if (proficient) AppColors.Gold else AppColors.Card, SmallShape).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(a.short, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, color = AppColors.Muted)
                Text(CharacterMath.formatModifier(SheetLogic.modifier(sheet, a.key)), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp, color = AppColors.Text)
                Text(
                    "save ${CharacterMath.formatModifier(SheetLogic.saveBonus(sheet, a.key, profs))}",
                    fontSize = 10.sp, lineHeight = 13.sp, color = if (proficient) AppColors.GoldLight else AppColors.Muted,
                )
            }
        }
    }
    if (attacks.isEmpty()) {
        Text("Weapons you hold that have damage dice show here, with a Roll button.", fontSize = 13.sp, color = AppColors.Muted)
    }
    var rollMode by remember { mutableStateOf(DiceLogic.Mode.Normal) }
    if (attacks.isNotEmpty()) RollModeRow(rollMode, { rollMode = it }, height = 36.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        attacks.forEach { a ->
            Row(
                Modifier.fillMaxWidth().clip(TileShape).background(AppColors.Card).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(a.name, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a.meta, fontSize = 12.sp, lineHeight = 16.sp, color = AppColors.Muted)
                }
                Box(
                    Modifier.height(44.dp).widthIn(min = 52.dp).clip(SmallShape).background(AppColors.Gold).border(1.dp, AppColors.GoldLight, SmallShape)
                        .clickable(role = Role.Button) { onRoll(a, rollMode) }.semantics { contentDescription = "Roll ${a.name}" }.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(CharacterMath.formatModifier(a.bonus), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.OnGold) }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("SKILLS", style = LabelStyle)
        if (profs.isEmpty() && canEdit) {
            Text("Mark the skills you're proficient in under Edit character.", fontSize = 13.sp, color = AppColors.Muted)
        }
        SheetLogic.SKILLS.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { s ->
                    val skilled = SheetLogic.isSkilled(s, profs)
                    Row(
                        Modifier.weight(1f).clip(SmallShape).background(AppColors.Card).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (skilled) AppColors.Gold else Color.Transparent).border(1.dp, AppColors.Gold, CircleShape))
                        Text(s.name, fontSize = 13.sp, lineHeight = 17.sp, color = AppColors.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(CharacterMath.formatModifier(SheetLogic.skillBonus(sheet, s, profs)), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                    }
                }
            }
        }
        Text("Passive Perception ${SheetLogic.passivePerception(sheet, profs)}", fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun GearTab(sheet: CharacterSheet, items: List<GearRow>, emptyText: String, onAddItem: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetLogic.coins(sheet).forEach { (k, v) ->
            val color = when (k) { "CP" -> AppColors.Copper; "SP" -> AppColors.Silver; "EP" -> AppColors.Muted; "GP" -> AppColors.GoldLight; else -> AppColors.Text }
            Column(
                Modifier.weight(1f).clip(TileShape).background(AppColors.Card).border(1.dp, AppColors.Border, TileShape).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(v.toString(), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp, color = color, maxLines = 1)
                Text(k, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, color = AppColors.Muted)
            }
        }
    }
    if (items.isEmpty()) Text(emptyText, fontSize = 13.sp, color = AppColors.Muted)
    items.forEach { it ->
        Row(
            Modifier.fillMaxWidth().clip(TileShape).background(AppColors.Card).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(it.name, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (it.meta.isNotEmpty()) Text(it.meta, fontSize = 12.sp, lineHeight = 16.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (it.quantity > 1) "×${it.quantity}" else "1", fontSize = 13.sp, color = AppColors.Muted)
        }
    }
    if (onAddItem != null) DashedAdd("+ Add item", onAddItem)
}

@Composable
private fun NotesTab(sheet: CharacterSheet, canEdit: Boolean, onAddNote: () -> Unit) {
    val notes = SheetLogic.parseNotes(sheet.notes)
    if (notes.isEmpty()) Text(if (canEdit) "No notes yet." else "No notes.", fontSize = 13.sp, color = AppColors.Muted)
    notes.forEach { n ->
        Column(
            Modifier.fillMaxWidth().clip(TileShape).background(AppColors.Card).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(n.heading.uppercase(), style = LabelStyle)
            Text(n.body, fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Text)
        }
    }
    if (canEdit) DashedAdd("+ Add note", onAddNote)
}

@Composable
private fun DashedAdd(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(48.dp).dashedBorder(AppColors.Outline, 12.dp).clip(TileShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.GoldLight) }
}

// ---------- sheets ----------

/** Edit character: the canvas's fields, plus the ones the app still needs a place for. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditCharacterSheet(
    sheet: CharacterSheet,
    buildProfs: Set<String>?,
    onDismiss: () -> Unit,
    onSave: (CharacterSheet) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var d by remember { mutableStateOf(sheet) }
    var confirmDelete by remember { mutableStateOf(false) }
    // Proficiencies are only saved once changed, so a wizard-made character keeps following its build.
    var profs by remember { mutableStateOf(SheetLogic.effective(sheet, buildProfs)) }
    var profsTouched by remember { mutableStateOf(false) }
    GmSheet("Edit character", onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppTextField(d.className, { if (it.length <= 100) d = d.copy(className = it) }, label = "Class", modifier = Modifier.weight(1f))
            AppTextField(d.race, { if (it.length <= 100) d = d.copy(race = it) }, label = "Species", modifier = Modifier.weight(1f))
        }
        Stepper("Level", d.level, 1, 20) { d = d.copy(level = it, hitDiceSpent = d.hitDiceSpent.coerceAtMost(it)) }
        Stepper("Max HP", d.maxHp, 0, 999) { d = d.copy(maxHp = it, currentHp = d.currentHp.coerceAtMost(it)) }
        Stepper("Current HP", d.currentHp, 0, maxOf(d.maxHp, 0)) { d = d.copy(currentHp = it) }
        Stepper("Temporary HP", d.tempHp, 0, 999) { d = d.copy(tempHp = it) }
        Stepper("Armour Class", d.armorClass, 0, 50) { d = d.copy(armorClass = it) }
        Stepper("Speed (ft)", d.speed, 0, 500, step = 5) { d = d.copy(speed = it) }

        Text("ABILITY SCORES", style = LabelStyle)
        SheetLogic.ABILITIES.forEach { a ->
            Stepper(a.short, SheetLogic.score(d, a.key), 1, 30) { v ->
                d = when (a.key) {
                    "str" -> d.copy(strength = v); "dex" -> d.copy(dexterity = v); "con" -> d.copy(constitution = v)
                    "int" -> d.copy(intelligence = v); "wis" -> d.copy(wisdom = v); else -> d.copy(charisma = v)
                }
            }
        }

        Text("COINS", style = LabelStyle)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CoinField("CP", d.copper, Modifier.weight(1f)) { d = d.copy(copper = it) }
            CoinField("SP", d.silver, Modifier.weight(1f)) { d = d.copy(silver = it) }
            CoinField("EP", d.electrum, Modifier.weight(1f)) { d = d.copy(electrum = it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CoinField("GP", d.gold, Modifier.weight(1f)) { d = d.copy(gold = it) }
            CoinField("PP", d.platinum, Modifier.weight(1f)) { d = d.copy(platinum = it) }
            Spacer(Modifier.weight(1f))
        }

        Text("SAVING THROWS", style = LabelStyle)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SheetLogic.ABILITIES.forEach { a ->
                val key = "save:${a.key}"
                AppChip(a.short, selected = key in profs, onClick = { profs = if (key in profs) profs - key else profs + key; profsTouched = true })
            }
        }
        Text("SKILLS · TAP AGAIN FOR EXPERTISE", style = LabelStyle)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SheetLogic.SKILLS.forEach { s ->
                val skill = "skill:${s.key}"
                val expert = "expertise:${s.key}"
                val label = if (expert in profs) "${s.name} ★" else s.name
                AppChip(label, selected = skill in profs || expert in profs, onClick = {
                    // Not proficient → proficient → expertise → not proficient.
                    profs = when {
                        expert in profs -> profs - expert - skill
                        skill in profs -> profs - skill + expert
                        else -> profs + skill
                    }
                    profsTouched = true
                })
            }
        }

        Text("CONDITIONS", style = LabelStyle)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val selected = d.conditions.orEmpty()
            STANDARD_CONDITIONS.forEach { c ->
                AppChip(c, selected = c in selected, onClick = { d = d.copy(conditions = if (c in selected) selected - c else selected + c) })
            }
        }
        ConditionRulesLink()

        Text("NOTES", style = LabelStyle)
        OutlinedTextField(
            value = d.notes.orEmpty(), onValueChange = { d = d.copy(notes = it) }, minLines = 3,
            shape = TileShape, colors = appFieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        Text("A line starting “## ” begins a headed note, as Add note makes.", fontSize = 12.sp, color = AppColors.Dim)

        GoldAction("Save changes", onClick = {
            onSave(if (profsTouched) d.copy(proficiencies = profs.sorted()) else d)
        })
        if (onDelete != null) {
            if (confirmDelete) {
                Text("Delete this character for good? Their sheet and items go too.", fontSize = 14.sp, color = AppColors.DangerText)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineAction("Keep", { confirmDelete = false }, Modifier.weight(1f))
                    OutlineAction(
                        "Delete", onDelete, Modifier.weight(1f),
                        color = AppColors.DangerText, border = AppColors.Danger,
                    )
                }
            } else {
                OutlineAction(
                    "Delete character", { confirmDelete = true }, Modifier.fillMaxWidth(),
                    color = AppColors.DangerText, border = AppColors.Danger,
                )
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, step: Int = 1, onValue: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(TileShape).background(AppColors.Background).border(1.dp, AppColors.Border, TileShape)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, modifier = Modifier.weight(1f))
        StepperButton("−", "Lower $label", enabled = value > min) { onValue((value - step).coerceAtLeast(min)) }
        Text(value.toString(), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AppColors.GoldLight, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 44.dp))
        StepperButton("+", "Raise $label", enabled = value < max) { onValue((value + step).coerceAtMost(max)) }
    }
}

@Composable
private fun StepperButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(SmallShape).border(1.dp, AppColors.Border, SmallShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, fontSize = 20.sp, color = if (enabled) AppColors.Text else AppColors.Dim) }
}

@Composable
private fun CoinField(label: String, value: Int, modifier: Modifier, onValue: (Int) -> Unit) {
    AppTextField(
        value = value.toString(),
        onValueChange = { text -> onValue(text.filter { it.isDigit() }.take(6).toIntOrNull() ?: 0) },
        label = label,
        keyboardType = KeyboardType.Number,
        modifier = modifier,
    )
}

/** Short rest: spend Hit Dice, roll them (or type what the real dice said), and regain that much HP. */
@Composable
internal fun ShortRestSheet(sheet: CharacterSheet, onDismiss: () -> Unit, onRest: (dice: Int, rolled: Int) -> Unit) {
    val left = SheetLogic.hitDiceLeft(sheet)
    var dice by remember { mutableStateOf(1.coerceAtMost(left)) }
    var rolledText by remember { mutableStateOf("") }
    val range = SheetLogic.rollRange(dice, sheet.hitDie)
    val rolled = rolledText.toIntOrNull()
    val valid = rolled != null && rolled in range && dice > 0
    GmSheet("Short rest", onDismiss) {
        Text(
            "Spend Hit Dice to heal. Each one is a d${sheet.hitDie}, plus your Constitution modifier (${CharacterMath.formatModifier(SheetLogic.modifier(sheet, "con"))}). You have $left left.",
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Muted,
        )
        Stepper("Hit Dice to spend", dice, 1, maxOf(left, 1)) { dice = it; rolledText = "" }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppTextField(
                value = rolledText,
                onValueChange = { t -> rolledText = t.filter { it.isDigit() }.take(3) },
                label = "Total rolled (${range.first}–${range.last})",
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f),
            )
            OutlineAction("Roll for me", onClick = { rolledText = (1..dice).sumOf { Random.nextInt(1, sheet.hitDie + 1) }.toString() }, color = AppColors.GoldLight, border = AppColors.Gold)
        }
        val gain = if (valid) SheetLogic.shortRestGain(sheet, dice, rolled!!) else null
        GoldAction(if (gain != null) "Rest and regain $gain HP" else "Enter what you rolled", enabled = valid, onClick = { if (valid) onRest(dice, rolled!!) })
    }
}

@Composable
internal fun LongRestSheet(onDismiss: () -> Unit, onRest: () -> Unit, spellSlots: Boolean = false) {
    GmSheet("Long rest", onDismiss) {
        Text(
            if (spellSlots) "You regain all your hit points, every Hit Die you've spent and all your spell slots. Temporary hit points go."
            else "You regain all your hit points and every Hit Die you've spent. Temporary hit points go.",
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Muted,
        )
        GoldAction("Take a long rest", onClick = onRest)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddNoteSheet(onDismiss: () -> Unit, onSave: (heading: String, body: String) -> Unit) {
    var heading by remember { mutableStateOf("Leads") }
    var body by remember { mutableStateOf("") }
    GmSheet("Add note", onDismiss) {
        Text("HEADING", style = LabelStyle)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetLogic.NOTE_HEADINGS.forEach { h -> AppChip(h, selected = h == heading, onClick = { heading = h }) }
        }
        Text("NOTE", style = LabelStyle)
        OutlinedTextField(
            value = body, onValueChange = { body = it }, minLines = 5,
            placeholder = { Text("Anything you want to remember about your character", color = AppColors.Dim) },
            shape = TileShape, colors = appFieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        GoldAction("Save note", enabled = body.isNotBlank(), onClick = { if (body.isNotBlank()) onSave(heading, body) })
    }
}

// ---------- previews ----------

private val previewSheet = CharacterSheet(
    characterId = 1, className = "Wizard", race = "Half-Elf", level = 7, maxHp = 52, currentHp = 38, tempHp = 5,
    armorClass = 13, speed = 30, strength = 8, dexterity = 14, constitution = 12, intelligence = 18, wisdom = 12,
    charisma = 10, gold = 87, conditions = listOf("Blessed"), notes = "## Backstory\nRaised in an archive-city.", exists = true,
    hitDie = 6, hitDiceSpent = 2, copper = 34, silver = 120, platinum = 2, proficiencies = listOf("save:int", "save:wis", "skill:arcana", "skill:history"),
)

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, widthDp = 392, heightDp = 848, name = "Character sheet")
@Composable
internal fun CharacterSheetPreview() {
    DndApplicationTheme {
        CharacterSheetView(
            previewSheet, "Thalia Brightwood", canEdit = true, profs = previewSheet.proficiencies!!.toSet(),
            attacks = listOfNotNull(SheetLogic.attackFor(previewSheet, 1, "Quarterstaff", ItemDetails(category = 1, damage = "1d6 bludgeoning"))),
            items = listOf(GearRow("Quarterstaff", "Weapon · 1d6 bludgeoning", 1)), tab = SheetTab.Actions, message = null,
            onTab = {}, onBack = {}, onEdit = {}, onAdjustHp = {}, onShortRest = {}, onLongRest = {}, onRoll = { _, _ -> }, onAddItem = {}, onAddNote = {},
        )
    }
}
