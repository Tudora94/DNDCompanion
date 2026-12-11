package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ConditionTags
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.dataModels.CombatAttack
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.RollRequestState
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import com.tudorEnterprises.bagofholding.dataModels.SessionLogEntry
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.SheetLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.ConditionTone
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel

/*
 * The GM's live session as the design canvas lays it out (#176 sections 5-6): a short header, the party as a grid
 * of tiles, a panel for whoever is selected, one gold action at the bottom, and a bar for Table, Combat, Loot and
 * Tools. Combat is a compact initiative list with a panel for the selected combatant and Previous / Next turn.
 */

private val TileShape = RoundedCornerShape(14.dp)
private val ButtonShape = RoundedCornerShape(10.dp)
private val PanelShape = RoundedCornerShape(16.dp)

// ---------- shared pieces ----------

/** The title in gold Cinzel, a status line with a coloured dot, and buttons on the right. */
@Composable
internal fun GmSessionHeader(title: String, status: String, dot: Color?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, color = AppColors.GoldLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (dot != null) Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                Text(status, fontSize = 13.sp, lineHeight = 17.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

/** A 44dp outlined button, the canvas's everyday action. */
@Composable
internal fun OutlineAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = AppColors.Text,
    border: Color = AppColors.Border,
    background: Color = Color.Transparent,
    enabled: Boolean = true,
    fontSize: Int = 13,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.dp, if (enabled) border else AppColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = background, contentColor = color, disabledContainerColor = background, disabledContentColor = AppColors.Dim),
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = modifier.height(44.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The big gold action pinned at the bottom: "Start combat", "Next turn". */
@Composable
internal fun GoldAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        shape = TileShape,
        border = BorderStroke(1.dp, if (enabled) AppColors.GoldLight else AppColors.Border),
        // Disabled, it turns into a plain dark card as the canvas draws it, not a dimmed gold one.
        colors = ButtonDefaults.buttonColors(
            containerColor = AppColors.Gold, contentColor = AppColors.OnGold,
            disabledContainerColor = AppColors.Card, disabledContentColor = AppColors.Dim,
        ),
        modifier = modifier.fillMaxWidth().height(56.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A sheet from the bottom with a gold Cinzel title and a close button, as all the canvas's sheets have. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GmSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.Card,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = AppColors.GoldLight, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, AppColors.Border, RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onDismiss).semantics { contentDescription = "Close" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Close, contentDescription = null, tint = AppColors.Text, modifier = Modifier.size(18.dp)) }
            }
            content()
        }
    }
}

/** HP in a fight as the canvas colours it: green above half, gold above a quarter, then the warning colour. */
private fun fightHpColor(current: Int, max: Int): Color = when (LiveSessionLogic.hpBand(current, max)) {
    LiveSessionLogic.HpBand.HEALTHY -> AppColors.Healthy
    LiveSessionLogic.HpBand.HURT -> AppColors.GoldLight
    else -> AppColors.Warning
}

private fun toneColor(tone: ConditionTone): Color = when (tone) {
    ConditionTone.NONE -> AppColors.Dim
    ConditionTone.GOOD -> AppColors.InfoText
    ConditionTone.BAD -> AppColors.Warning
}

// ---------- the session bar ----------

internal enum class GmTab(val label: String) { Table("Table"), Combat("Combat"), Loot("Loot"), Tools("Tools") }

/** The bar along the bottom: Table, Combat, Loot and Tools. A dot on Combat while a fight is on. */
@Composable
internal fun GmSessionBar(selected: GmTab, fighting: Boolean, onSelect: (GmTab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(AppColors.Field).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Border))
        Row(Modifier.fillMaxWidth().height(72.dp)) {
            GmTab.entries.forEach { tab ->
                val on = tab == selected
                val color = if (on) AppColors.GoldLight else AppColors.Muted
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(role = Role.Tab, onClick = { onSelect(tab) })
                        .semantics { this.selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(
                            when (tab) {
                                GmTab.Table -> CanvasIcons.Table
                                GmTab.Combat -> CanvasIcons.Sword
                                GmTab.Loot -> CanvasIcons.Chest
                                GmTab.Tools -> CanvasIcons.Sliders
                            },
                            contentDescription = null, tint = color, modifier = Modifier.size(22.dp),
                        )
                        if (tab == GmTab.Combat && fighting) {
                            Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(AppColors.Ember))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(tab.label, fontSize = 11.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = color)
                }
            }
        }
    }
}

// ---------- table ----------

/** The party as two columns of tiles. Tapping one selects it for the panel below. */
@Composable
internal fun PartyGrid(attendees: List<Attendee>, selectedId: Int?, onPick: (Attendee) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        attendees.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { a -> PartyTile(a, a.characterId == selectedId, { onPick(a) }, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PartyTile(a: Attendee, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val tone = LiveSessionLogic.conditionTone(a.conditions)
    Column(
        modifier.clip(TileShape).background(AppColors.Card)
            .border(1.dp, if (selected) AppColors.Gold else AppColors.Border, TileShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(a.name, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!a.online) Text("Offline · catches up when back", fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.GoldLight)
        Text(LiveSessionLogic.tileMeta(a.className, a.level, a.armorClass), fontSize = 12.sp, lineHeight = 15.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(AppColors.CardRaised)) {
            val fraction = LiveSessionLogic.hpFraction(a.currentHp, a.maxHp)
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(if (fraction < 0.5f) AppColors.Ember else AppColors.InfoBright))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val line = if (a.isDown) "Down · " + LiveSessionLogic.savesText(a.deathSuccesses, a.deathFailures) else LiveSessionLogic.tileConditions(a.conditions)
            Text(line, fontSize = 12.sp, lineHeight = 15.sp, color = if (a.isDown) AppColors.Warning else toneColor(tone), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${a.currentHp}/${a.maxHp}", fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        }
    }
}

/** Session log, Rest (short or long) and NPCs, side by side. */
@Composable
internal fun TableActions(onLog: () -> Unit, onRest: () -> Unit, onNpcs: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlineAction("Session log", onLog, Modifier.weight(1f), icon = CanvasIcons.Log)
        OutlineAction("Rest", onRest, Modifier.weight(1f), icon = CanvasIcons.Moon)
        OutlineAction("NPCs", onNpcs, Modifier.weight(1f), icon = CanvasIcons.People)
    }
}

/** The GM's choice of rest (#135): a short rest asks players to spend Hit Dice; a long rest restores everything. */
@Composable
internal fun GmRestSheet(onShort: () -> Unit, onLong: () -> Unit, onDismiss: () -> Unit) {
    GmSheet("Take a rest", onDismiss) {
        Text(
            "Short rest: each player spends Hit Dice on their phone to heal, and Warlocks get their Pact Magic slots back.",
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Muted,
        )
        OutlineAction("Short rest", onShort, Modifier.fillMaxWidth(), color = AppColors.GoldLight, border = AppColors.Gold, fontSize = 15)
        Text(
            "Long rest: everyone at the table goes back to full HP and gets every Hit Die and spell slot back. Temporary HP is cleared.",
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Muted,
        )
        GoldAction("Long rest", onClick = onLong, modifier = Modifier.fillMaxWidth())
    }
}

/** While the party takes a short rest: who has Hit Dice left, and End short rest. */
@Composable
internal fun ShortRestCard(attendees: List<Attendee>, onEnd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(PanelShape).background(AppColors.CardRaised).border(1.dp, AppColors.Gold, PanelShape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Short rest", fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = AppColors.GoldLight)
        Text("Players are spending Hit Dice on their phones. Pick a player to enter a roll for them.", fontSize = 13.sp, lineHeight = 19.sp, color = AppColors.Muted)
        attendees.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(LiveSessionLogic.hitDiceLine(a), fontSize = 13.sp, color = AppColors.Muted)
            }
        }
        OutlineAction("End short rest", onEnd, Modifier.fillMaxWidth(), border = AppColors.Outline, background = AppColors.Card)
    }
}

/**
 * The selected character: Damage, Heal and Condition, asking for a roll (with the open roll's results), and the
 * items they hold, each opening the item screen where its secrets can be revealed.
 */
@Composable
internal fun SelectedCharacterPanel(
    a: Attendee,
    roll: RollRequestState?,
    onOpenSheet: () -> Unit,
    onHp: () -> Unit,
    onCondition: () -> Unit,
    onAskRoll: () -> Unit,
    onCloseRoll: () -> Unit,
    onOpenItem: (SessionItem) -> Unit,
    /** During a short rest: enter a Hit Dice roll for them. */
    onSpendHitDice: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth().clip(PanelShape).background(AppColors.Field).border(1.dp, AppColors.Border, PanelShape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a.name, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = AppColors.GoldLight, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Open sheet", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.GoldLight,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onOpenSheet).padding(vertical = 6.dp, horizontal = 2.dp),
            )
        }
        ConditionTags(a.conditions)
        if (a.isDown) {
            DownBox(LiveSessionLogic.savesText(a.deathSuccesses, a.deathFailures))
        }
        Text(LiveSessionLogic.hitDiceLine(a), fontSize = 13.sp, color = AppColors.Muted)
        SheetLogic.slotSummary(SheetLogic.slotRows(a.spellSlots, a.spellSlotsUsed))?.let {
            Text("Spell slots · $it", fontSize = 13.sp, lineHeight = 19.sp, color = AppColors.Muted)
        }
        if (onSpendHitDice != null) OutlineAction("Spend Hit Dice for them", onSpendHitDice, Modifier.fillMaxWidth(), color = AppColors.GoldLight, border = AppColors.Gold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineAction("Change HP", onHp, Modifier.weight(2f), color = AppColors.GoldLight, border = AppColors.Outline, background = AppColors.Card)
            OutlineAction("Condition", onCondition, Modifier.weight(1f), border = AppColors.Outline, background = AppColors.Card)
        }
        OutlineAction("Ask for a roll", onAskRoll, Modifier.fillMaxWidth(), color = AppColors.GoldLight, border = AppColors.Gold, fontSize = 14)
        if (roll != null) RollResultsCard(roll, onDone = onCloseRoll)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ITEMS THEY HOLD", style = LabelStyle)
            val held = a.items.orEmpty()
            if (held.isEmpty()) Text("Nothing yet. Give items from the Loot tab.", fontSize = 13.sp, color = AppColors.Dim)
            held.forEach { item -> HeldRow(item) { onOpenItem(item) } }
        }
    }
}

@Composable
private fun HeldRow(item: SessionItem, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(ButtonShape).background(AppColors.Card)
            .clickable(role = Role.Button, onClick = onOpen).padding(start = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(item.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (item.sectionCount > 0) Text("${item.sectionCount} hidden · Open to reveal", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.GoldLight, maxLines = 1)
        else Text("Open", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted)
    }
}

/** "Down · rolling death saves" in the danger colours. */
@Composable
private fun DownBox(saves: String) {
    Column(
        Modifier.fillMaxWidth().clip(ButtonShape).background(AppColors.Danger).border(1.dp, AppColors.Warning, ButtonShape).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Down · rolling death saves", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.OnDanger)
        Text("$saves · Any healing brings them back up.", fontSize = 13.sp, color = AppColors.Warning)
    }
}

/**
 * Change someone's HP in one view (#220): −5, −1, +1 and +5 build up a change, below zero for damage and above for
 * healing, with a preview of where it leaves them and one button to apply it.
 */
@Composable
internal fun HpSheet(name: String, current: Int, max: Int, onApply: (delta: Int) -> Unit, onDismiss: () -> Unit) {
    var delta by remember { mutableIntStateOf(0) }
    GmSheet("HP · $name", onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                LiveSessionLogic.signedChange(delta), fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 44.sp,
                color = when { delta < 0 -> AppColors.Warning; delta > 0 -> AppColors.InfoText; else -> AppColors.Muted },
            )
            if (max > 0) Text(LiveSessionLogic.hpPreview(current, max, delta), fontSize = 13.sp, color = AppColors.Muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(-5, -1, 1, 5).forEach { n ->
                OutlineAction(
                    LiveSessionLogic.signedChange(n), { delta = (delta + n).coerceIn(-9999, 9999) }, Modifier.weight(1f),
                    color = if (n < 0) AppColors.Warning else AppColors.InfoText, background = AppColors.Background, fontSize = 16,
                )
            }
        }
        PrimaryButton(LiveSessionLogic.hpApplyLabel(delta), onClick = { onApply(delta) }, enabled = delta != 0)
    }
}

/** Conditions for one creature, timed in a fight. */
@Composable
internal fun ConditionsSheet(name: String, conditions: List<String>?, rounds: Map<String, Int>?, inCombat: Boolean, onCondition: (String, Boolean, Int) -> Unit, onDismiss: () -> Unit) {
    GmSheet("Conditions · $name", onDismiss) {
        ConditionPicker(conditions, rounds, inCombat, onCondition)
        PrimaryButton("Done", onClick = onDismiss)
    }
}

/** The GM's log, newest first, with Undo on the changes that can still be undone. */
@Composable
internal fun SessionLogSheet(events: List<SessionLogEntry>, onUndo: (SessionLogEntry) -> Unit, onDismiss: () -> Unit) {
    GmSheet("Session log", onDismiss) {
        Text("Combat and session events, newest first. Only you see this.", fontSize = 12.sp, color = AppColors.Muted)
        if (events.isEmpty()) MutedText("Nothing yet.")
        events.forEach { e ->
            Row(
                Modifier.fillMaxWidth().clip(ButtonShape).background(AppColors.Background).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(LiveSessionLogic.roundTag(e.round), fontSize = 12.sp, color = AppColors.Dim, modifier = Modifier.width(40.dp))
                Text(e.text, fontSize = 14.sp, lineHeight = 20.sp, color = AppColors.Text, modifier = Modifier.weight(1f))
                if (e.canUndo) TextButton(onClick = { onUndo(e) }) { Text("Undo", color = AppColors.GoldLight, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Two or more options in a dark track, the chosen one gold. */
@Composable
internal fun Segmented(options: List<String>, selected: Int, quiet: Boolean = false, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Field).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (!on) Color.Transparent else if (quiet) AppColors.CardRaised else AppColors.Gold)
                    .clickable(role = Role.RadioButton, onClick = { onSelect(i) }).semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                val ink = when {
                    quiet -> if (on) AppColors.GoldLight else AppColors.Muted
                    else -> if (on) AppColors.OnGold else AppColors.Text
                }
                Text(label, fontSize = if (quiet) 14.sp else 13.sp, fontWeight = FontWeight.SemiBold, color = ink)
            }
        }
    }
}

// ---------- combat ----------

/** One line of the initiative order: roll, name, status, which side, and HP. */
@Composable
internal fun CombatRow(c: CombatantState, isTurn: Boolean, isSelected: Boolean, onClick: () -> Unit) {
    val out = c.isOut
    val hpColor = when {
        c.fate != null -> AppColors.Dim
        c.maxHp <= 0 -> AppColors.Muted
        c.hp <= 0 -> AppColors.Warning
        else -> fightHpColor(c.hp, c.maxHp)
    }
    val statusColor = when {
        out -> AppColors.Dim
        !c.isMonster && c.maxHp > 0 && c.hp <= 0 -> AppColors.Warning
        c.conditions.isNullOrEmpty() -> AppColors.Dim
        c.isMonster -> AppColors.Warning
        else -> AppColors.InfoText
    }
    Row(
        Modifier.fillMaxWidth().alpha(if (out) 0.5f else 1f).clip(RoundedCornerShape(12.dp))
            .background(if (isSelected || isTurn) AppColors.CardSelected else AppColors.Card)
            .border(1.dp, if (isTurn) AppColors.Gold else if (isSelected) AppColors.Outline else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { this.selected = isSelected }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(AppColors.Field), contentAlignment = Alignment.Center) {
            Text(c.initiative?.toString() ?: "–", fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = AppColors.GoldLight)
        }
        Column(Modifier.weight(1f)) {
            Text(
                c.realName ?: c.name, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textDecoration = if (out) TextDecoration.LineThrough else null,
            )
            Text(LiveSessionLogic.combatRowStatus(c), fontSize = 12.sp, lineHeight = 15.sp, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (c.isMonster) AppColors.Ember else AppColors.InfoBright))
        Text(LiveSessionLogic.combatRowHp(c), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = hpColor, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
    }
}

/**
 * The selected combatant: HP and bar, the cover name with Show real name, their fate, death saves, HP / Condition /
 * Remove, and a monster's stat block with rollable attacks.
 */
@Composable
internal fun CombatantPanel(
    c: CombatantState,
    onHp: () -> Unit,
    onCondition: () -> Unit,
    onRemove: () -> Unit,
    onRevealName: () -> Unit,
    onDecideFate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hpShown = if (c.maxHp > 0) "${c.hp} / ${c.maxHp}" else c.hpStatus.orEmpty()
    val color = if (c.maxHp > 0 && c.hp <= 0) AppColors.Warning else if (c.maxHp > 0) fightHpColor(c.hp, c.maxHp) else AppColors.Muted
    Column(
        modifier.fillMaxWidth().clip(TileShape).background(AppColors.Card).border(1.dp, AppColors.Border, TileShape)
            .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.realName ?: c.name, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = AppColors.GoldLight, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hpShown, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = color)
        }
        if (c.maxHp > 0) {
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(AppColors.Field)) {
                Box(Modifier.fillMaxWidth(LiveSessionLogic.hpFraction(c.hp, c.maxHp)).fillMaxHeight().background(color))
            }
        }
        if (c.realName != null) {
            Row(
                Modifier.fillMaxWidth().clip(ButtonShape).background(AppColors.Info).border(1.dp, AppColors.InfoBorder, ButtonShape).padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Players see \"${c.name}\".", fontSize = 13.sp, color = AppColors.InfoText, modifier = Modifier.weight(1f))
                OutlineAction("Show real name", onRevealName, color = AppColors.InfoText, border = AppColors.InfoBright)
            }
        }
        LiveSessionLogic.Fate.fromValue(c.fate)?.let { f ->
            Text(
                "${c.realName ?: c.name} · ${f.label}. ${f.note}.", fontSize = 13.sp, lineHeight = 19.sp, color = AppColors.Muted,
                modifier = Modifier.fillMaxWidth().clip(ButtonShape).background(AppColors.Background).border(1.dp, AppColors.Border, ButtonShape).padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        if (c.fate == null) ConditionTags(c.conditions, rounds = c.conditionRounds)
        if (LiveSessionLogic.needsFate(c)) OutlineAction("At 0 HP: decide what happened", onDecideFate, Modifier.fillMaxWidth(), color = AppColors.GoldLight, border = AppColors.Gold)
        if (!c.isMonster && c.maxHp > 0 && c.hp <= 0) DownBox(LiveSessionLogic.savesText(c.deathSuccesses, c.deathFailures))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineAction("HP", onHp, Modifier.weight(1f), border = AppColors.Outline, background = AppColors.Background)
            OutlineAction("Condition", onCondition, Modifier.weight(1f), border = AppColors.Outline, background = AppColors.Background)
            OutlineAction("Remove", onRemove, Modifier.weight(1f), border = AppColors.Outline, background = AppColors.Background, enabled = c.isMonster)
        }
        if (!c.isMonster) Text("Changes show on ${c.name.substringBefore(' ')}'s phone straight away.", fontSize = 13.sp, color = AppColors.Dim)
        if (c.isMonster) StatBlock(c)
    }
}

/** A monster's stat block on parchment, with a Roll button on each attack and the last roll under them. */
@Composable
private fun StatBlock(c: CombatantState) {
    var lastRoll by remember(c.id) { mutableStateOf<LiveSessionLogic.AttackRoll?>(null) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Parchment).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(c.realName ?: c.name, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = AppColors.InkRed)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StatPair("AC", c.armorClass.toString())
            StatPair("HP", c.maxHp.toString())
        }
        c.attacks.orEmpty().forEach { a -> AttackLine(a) { lastRoll = LiveSessionLogic.rollAttack(a) } }
        if (!c.abilities.isNullOrBlank()) Text(c.abilities, fontSize = 13.sp, lineHeight = 19.sp, color = AppColors.Ink)
        if (c.attacks.isNullOrEmpty() && c.abilities.isNullOrBlank()) Text("No attacks saved for this one.", fontSize = 13.sp, fontStyle = FontStyle.Italic, color = AppColors.InkMuted)
        lastRoll?.let { r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(AppColors.Ink).padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(r.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted)
                Row {
                    Text(r.hitText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (r.isCrit) AppColors.Healthy else if (r.isFumble) AppColors.Warning else AppColors.GoldLight)
                    if (r.damageText.isNotEmpty()) Text(" · ${r.damageText}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                }
            }
        }
    }
}

@Composable
private fun StatPair(label: String, value: String) {
    Row {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Ink)
        Text(" $value", fontSize = 13.sp, color = AppColors.Ink)
    }
}

@Composable
private fun AttackLine(a: CombatAttack, onRoll: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val line = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) { append(a.name.ifBlank { "Attack" } + ".") }
            append(" " + listOfNotNull(a.toHit?.let { "${if (it >= 0) "+" else "−"}${kotlin.math.abs(it)} to hit" }, a.damage?.takeIf { it.isNotBlank() }).joinToString(", ") + ".")
        }
        Text(line, fontSize = 13.sp, lineHeight = 19.sp, color = AppColors.Ink, modifier = Modifier.weight(1f))
        Box(
            Modifier.height(36.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, AppColors.InkRed, RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onRoll).semantics { contentDescription = "Roll ${a.name}" }.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Roll", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.InkRed) }
    }
}

/** Previous and Next turn, pinned under the fight. */
@Composable
internal fun TurnBar(onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onPrevious,
            shape = TileShape,
            border = BorderStroke(1.dp, AppColors.Gold),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.GoldLight),
            modifier = Modifier.weight(1f).height(56.dp),
        ) { Text("Previous", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        GoldAction("Next turn", onNext, Modifier.weight(1.9f))
    }
}

/** "+" and "End" beside the combat title. */
@Composable
internal fun RowScope.CombatHeaderActions(onAdd: () -> Unit, onEnd: (() -> Unit)?) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(AppColors.Card).border(1.dp, AppColors.Border, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onAdd).semantics { contentDescription = "Add to combat" },
        contentAlignment = Alignment.Center,
    ) { Icon(CanvasIcons.Plus, contentDescription = null, tint = AppColors.GoldLight, modifier = Modifier.size(20.dp)) }
    if (onEnd != null) OutlineAction("End", onEnd, color = AppColors.Warning, border = AppColors.Warning, fontSize = 14)
}
