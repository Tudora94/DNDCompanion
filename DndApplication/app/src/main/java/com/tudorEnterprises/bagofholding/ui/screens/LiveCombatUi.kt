package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterState
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.MonsterDraft
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/** Highlight for whoever's turn it is. */
private val TurnGold = Color(0xFFE6B422)

// ---------- shared controls ----------

/** Damage/heal amount: quick steps of 1, 5 or 10, or a typed amount. Still to be settled with playtesters. */
@Composable
internal fun AmountPad(amount: Int, onAmount: (Int) -> Unit, onHp: (Int) -> Unit) {
    var other by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(1, 5, 10).forEach { n ->
                FilterChip(selected = amount == n && other.isBlank(), onClick = { other = ""; onAmount(n) }, label = { Text("$n") })
            }
            OutlinedTextField(
                value = other,
                onValueChange = { text ->
                    other = text.filter { it.isDigit() }.take(4)
                    LiveSessionLogic.parseAmount(other)?.let(onAmount)
                },
                label = { Text("Other") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(96.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onHp(-amount) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Damage $amount") }
            Button(onClick = { onHp(amount) }, modifier = Modifier.weight(1f)) { Text("Heal $amount") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConditionToggles(conditions: List<String>?, onCondition: (String, Boolean) -> Unit) {
    Column {
        Text("Conditions", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val current = conditions.orEmpty()
            STANDARD_CONDITIONS.forEach { c ->
                val on = current.any { it.equals(c, ignoreCase = true) }
                FilterChip(selected = on, onClick = { onCondition(c, !on) }, label = { Text(c) })
            }
        }
    }
}

/** The DM's card for a monster: HP pad and conditions. */
@Composable
internal fun MonsterActions(monster: CombatantState, amount: Int, onAmount: (Int) -> Unit, onHp: (Int) -> Unit, onCondition: (String, Boolean) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(monster.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
            Text("Monster · AC ${monster.armorClass} · " + LiveSessionLogic.hpText(monster.hp, monster.maxHp, monster.tempHp) + " · ${monster.hpStatus}", style = MaterialTheme.typography.bodyMedium)
            HpBar(monster.hp, monster.maxHp, Modifier.padding(vertical = 6.dp))
        }
        item { AmountPad(amount, onAmount, onHp) }
        item { ConditionToggles(monster.conditions, onCondition) }
        item { Box(Modifier.padding(bottom = 24.dp)) }
    }
}

// ---------- DM: combat section ----------

/**
 * The DM's combat area: a start button when there's no fight; initiative entry while rolling; the tracker while
 * fighting. Every row's name opens its card; fighting rows have quick −5/−1/+1 buttons.
 */
internal fun LazyListScope.dmCombatSection(
    encounter: EncounterState?,
    onStart: () -> Unit,
    onAddMonsters: () -> Unit,
    onSetInitiative: (CombatantState, Int) -> Unit,
    onBegin: () -> Unit,
    onNextTurn: () -> Unit,
    onEndCombat: () -> Unit,
    onQuickHp: (CombatantState, Int) -> Unit,
    onSelect: (CombatantState) -> Unit,
    onLongRest: () -> Unit
) {
    item { Text("Combat", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp)) }
    if (encounter == null) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No fight under way.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Start combat") }
                }
            }
        }
        item {
            Column(Modifier.padding(top = 12.dp)) {
                Text("Rest", style = MaterialTheme.typography.labelLarge)
                OutlinedButton(onClick = onLongRest, modifier = Modifier.fillMaxWidth()) { Text("Long rest") }
                Text("Short rests arrive with spell slots and Hit Dice.", style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }
    val waiting = LiveSessionLogic.waitingForInitiative(encounter)
    item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (encounter.isRolling) "Roll initiative" else "Round ${encounter.round}",
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)
            )
            if (encounter.isRolling) Text(if (waiting > 0) "$waiting waiting" else "All in", style = MaterialTheme.typography.labelMedium)
        }
    }
    items(encounter.combatants.orEmpty(), key = { "c" + it.id }) { c ->
        TrackerRow(
            combatant = c,
            isTurn = encounter.isFighting && c.id == encounter.currentCombatantId,
            rolling = encounter.isRolling,
            onSetInitiative = { onSetInitiative(c, it) },
            onQuickHp = { onQuickHp(c, it) },
            onSelect = { onSelect(c) }
        )
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onAddMonsters) { Text("+ Add monsters") }
            if (encounter.isRolling) {
                Button(onClick = onBegin, modifier = Modifier.fillMaxWidth()) { Text(if (waiting > 0) "Begin (roll for the rest)" else "Begin combat") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onNextTurn, modifier = Modifier.weight(1f)) { Text("Next turn") }
                    OutlinedButton(onClick = onEndCombat) { Text("End combat") }
                }
            }
        }
    }
}

@Composable
private fun TrackerRow(
    combatant: CombatantState,
    isTurn: Boolean,
    rolling: Boolean,
    onSetInitiative: (Int) -> Unit,
    onQuickHp: (Int) -> Unit,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (isTurn) CardDefaults.cardColors(containerColor = TurnGold.copy(alpha = 0.3f)) else CardDefaults.cardColors()
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rolling && !combatant.isMonster) {
                // Keyed on the server's value, so a refresh doesn't wipe what the DM is typing unless the roll changed.
                var text by remember(combatant.id, combatant.initiative) { mutableStateOf(combatant.initiative?.toString().orEmpty()) }
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == '-' }.take(3) },
                    placeholder = { Text("–") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { text.toIntOrNull()?.let(onSetInitiative) }),
                    modifier = Modifier.width(72.dp)
                )
            } else {
                Text(combatant.initiative?.toString() ?: "–", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(32.dp))
            }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onSelect).padding(4.dp)) {
                Text(
                    combatant.name,
                    fontWeight = FontWeight.SemiBold,
                    color = if (combatant.isMonster) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (rolling && !combatant.isMonster) (if (combatant.initiative == null) "waiting for roll…" else "rolled")
                    else "HP ${combatant.hp}/${combatant.maxHp} · AC ${combatant.armorClass}",
                    style = MaterialTheme.typography.bodySmall
                )
                ConditionsLine(combatant.conditions)
            }
            if (!rolling) {
                listOf(-5, -1, 1).forEach { d ->
                    FilledTonalButton(onClick = { onQuickHp(d) }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.width(48.dp)) {
                        Text(if (d > 0) "+$d" else "−${-d}")
                    }
                }
            }
        }
    }
}

/** Add-monsters form: one or more rows of name, HP, AC, initiative bonus and how many. */
@Composable
internal fun MonsterFormDialog(title: String, confirmLabel: String, allowEmpty: Boolean, onDismiss: () -> Unit, onConfirm: (List<NewMonster>) -> Unit) {
    var rows by remember { mutableStateOf(listOf(MonsterDraft())) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                monsterRowsEditor(rows, onRows = { rows = it })
                if (allowEmpty) item { Text("Leave the name blank to start with just the party.", style = MaterialTheme.typography.bodySmall) }
                error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            }
        },
        confirmButton = {
            Button(onClick = {
                val filled = rows.filter { !(allowEmpty && it.name.isBlank() && it.hp.isBlank()) }
                val parsed = filled.map { LiveSessionLogic.parseMonster(it) }
                val firstError = parsed.firstNotNullOfOrNull { it.second }
                when {
                    firstError != null -> error = firstError
                    parsed.isEmpty() && !allowEmpty -> error = "Add at least one monster"
                    else -> onConfirm(parsed.mapNotNull { it.first })
                }
            }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Editable monster rows (name, HP, AC, initiative bonus, how many), shared by the combat form and encounter prep. */
internal fun LazyListScope.monsterRowsEditor(rows: List<MonsterDraft>, onRows: (List<MonsterDraft>) -> Unit, minRows: Int = 1) {
    itemsIndexed(rows) { i, row ->
        fun update(r: MonsterDraft) = onRows(rows.toMutableList().also { it[i] = r })
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(value = row.name, onValueChange = { update(row.copy(name = it.take(90))) }, label = { Text("Monster (e.g. Skeleton)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NumberBox("HP", row.hp, Modifier.weight(1f)) { update(row.copy(hp = it)) }
                NumberBox("AC", row.ac, Modifier.weight(1f)) { update(row.copy(ac = it)) }
                NumberBox("Init +", row.bonus, Modifier.weight(1f), allowMinus = true) { update(row.copy(bonus = it)) }
                NumberBox("How many", row.count, Modifier.weight(1f)) { update(row.copy(count = it)) }
            }
            if (rows.size > minRows) TextButton(onClick = { onRows(rows.toMutableList().also { it.removeAt(i) }) }) { Text("Remove") }
        }
    }
    item { TextButton(onClick = { onRows(rows + MonsterDraft()) }) { Text(if (rows.isEmpty()) "+ Add a monster" else "+ Another kind of monster") } }
}

@Composable
private fun NumberBox(label: String, value: String, modifier: Modifier, allowMinus: Boolean = false, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValue(v.filter { it.isDigit() || (allowMinus && it == '-') }.take(4)) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

// ---------- Player: the fight from their phone ----------

/**
 * The fight as a player sees it: an initiative box while rolling, then "You're up!", "You're next" or whose turn it is,
 * and the turn order with monsters shown only as Healthy, Bloodied or Down.
 */
@Composable
internal fun PlayerCombatCard(encounter: EncounterState, characterId: Int, onSendInitiative: (combatantId: Int, value: Int) -> Unit) {
    val order = encounter.combatants.orEmpty()
    val mine = order.firstOrNull { it.characterId == characterId }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
        if (encounter.isRolling && mine != null) {
            if (mine.initiative == null) {
                var text by remember { mutableStateOf("") }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Roll initiative!", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onError)
                        Text("d20 ${LiveSessionLogic.signed(mine.initiativeBonus)} (your Dexterity)", color = MaterialTheme.colorScheme.onError)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            OutlinedTextField(
                                value = text,
                                onValueChange = { v -> text = v.filter { it.isDigit() || it == '-' }.take(3) },
                                placeholder = { Text("Total") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { text.toIntOrNull()?.let { onSendInitiative(mine.id, it) } }),
                                modifier = Modifier.width(96.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(4.dp))
                            )
                            Button(onClick = { text.toIntOrNull()?.let { onSendInitiative(mine.id, it) } }, enabled = text.toIntOrNull() != null) { Text("Send") }
                        }
                    }
                }
            } else {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("You rolled ${mine.initiative}", style = MaterialTheme.typography.titleMedium)
                        Text("Waiting for the others…", fontStyle = FontStyle.Italic)
                    }
                }
            }
        } else if (encounter.isFighting) {
            val current = order.firstOrNull { it.id == encounter.currentCombatantId }
            val next = LiveSessionLogic.nextUp(encounter)
            when {
                mine != null && current?.id == mine.id -> Card(colors = CardDefaults.cardColors(containerColor = TurnGold), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("You're up!", style = MaterialTheme.typography.headlineMedium, color = Color(0xFF241A00))
                        Text("Round ${encounter.round}", color = Color(0xFF241A00))
                    }
                }
                mine != null && next?.id == mine.id -> Card(colors = CardDefaults.cardColors(containerColor = TurnGold.copy(alpha = 0.3f)), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("You're next", style = MaterialTheme.typography.headlineSmall)
                        Text("${current?.name ?: "Someone"} is acting · round ${encounter.round}")
                    }
                }
                else -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${current?.name ?: "Someone"}'s turn", style = MaterialTheme.typography.titleMedium)
                        Text("Round ${encounter.round}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Text("Turn order", style = MaterialTheme.typography.labelLarge)
        order.forEach { c ->
            val isTurn = encounter.isFighting && c.id == encounter.currentCombatantId
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = if (isTurn) CardDefaults.cardColors(containerColor = TurnGold.copy(alpha = 0.3f)) else CardDefaults.cardColors()
            ) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.initiative?.toString() ?: "–", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontWeight = FontWeight.SemiBold, color = if (c.isMonster) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        Text(
                            when {
                                c.isMonster -> c.hpStatus.orEmpty()
                                c.characterId == characterId -> "You"
                                else -> "HP ${c.hp}/${c.maxHp}"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        ConditionsLine(c.conditions)
                    }
                }
            }
        }
    }
}

private val previewFight = EncounterState(
    id = 1, status = 2, round = 2, currentCombatantId = 3,
    combatants = listOf(
        CombatantState(1, 1, null, "Drowned Priest", 25, 0, 14, 27, 0, 12, "Healthy", listOf("Prone")),
        CombatantState(2, 1, null, "Skeleton 1", 22, 2, 0, 13, 0, 13, "Down"),
        CombatantState(3, 0, 10, "Svalbard", 15, 2, 18, 20, 0, 14, "Healthy"),
        CombatantState(4, 0, 11, "Mira", 9, 4, 14, 21, 0, 15, "Healthy", listOf("Poisoned"))
    )
)

@Preview(showBackground = true, name = "Tracker - DM")
@Composable
internal fun DmTrackerPreview() {
    DndApplicationTheme {
        LazyColumn(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dmCombatSection(previewFight, {}, {}, { _, _ -> }, {}, {}, {}, { _, _ -> }, {}, {})
        }
    }
}

@Preview(showBackground = true, name = "Turn order - player")
@Composable
internal fun PlayerCombatPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(8.dp)) {
            PlayerCombatCard(previewFight.copy(combatants = previewFight.combatants!!.map { if (it.isMonster) it.copy(hp = 0, maxHp = 0, armorClass = 0) else it }), 10) { _, _ -> }
        }
    }
}
