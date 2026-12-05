package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.CombatAttack
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterState
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.statLine
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.MonsterDraft
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.components.goldButtonColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle

// ---------- shared controls ----------

/** Damage/heal amount: quick steps of 1, 5 or 10, or a typed amount. Still to be settled with playtesters. */
@Composable
internal fun AmountPad(amount: Int, onAmount: (Int) -> Unit, onHp: (Int) -> Unit) {
    var other by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(1, 5, 10).forEach { n ->
                AppChip(label = "$n", selected = amount == n && other.isBlank(), onClick = { other = ""; onAmount(n) })
            }
            OutlinedTextField(
                value = other,
                onValueChange = { text ->
                    other = text.filter { it.isDigit() }.take(4)
                    LiveSessionLogic.parseAmount(other)?.let(onAmount)
                },
                label = { Text("Other") },
                singleLine = true,
                colors = appFieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(96.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onHp(-amount) },
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)
            ) { Text("Damage $amount") }
            Button(
                onClick = { onHp(amount) },
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Healthy, contentColor = AppColors.OnGold)
            ) { Text("Heal $amount") }
        }
    }
}

/** "Healthy", "Down · saves 1/2", "Fled", with the rounds left on timed conditions shown separately. */
private fun stateLine(c: CombatantState): String = when {
    c.fate != null -> LiveSessionLogic.Fate.fromValue(c.fate)?.label ?: "Out"
    !c.isMonster && c.maxHp > 0 && c.hp <= 0 -> "Down · saves ${c.deathSuccesses}/${c.deathFailures}"
    else -> "HP ${c.hp}/${c.maxHp} · AC ${c.armorClass}"
}

/** Conditions with rounds left, in the warning colour. */
@Composable
private fun TimedConditions(c: CombatantState) {
    val text = LiveSessionLogic.conditionsText(c.conditions, c.conditionRounds)
    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall, color = AppColors.Warning)
}

// ---------- GM: combat section ----------

/**
 * The GM's combat area: a start button when there's no fight; the initiative step while rolling (players roll on
 * their phones, the GM rolls for the monsters); the tracker while fighting. Tapping a row opens its card.
 */
internal fun LazyListScope.dmCombatSection(
    encounter: EncounterState?,
    rollHp: Boolean,
    onRollHp: (Boolean) -> Unit,
    onStart: () -> Unit,
    onAddMonsters: () -> Unit,
    onSetInitiative: (CombatantState, Int) -> Unit,
    onRollForMonsters: () -> Unit,
    onBegin: () -> Unit,
    onNextTurn: () -> Unit,
    onPreviousTurn: () -> Unit,
    onEndCombat: () -> Unit,
    onQuickHp: (CombatantState, Int) -> Unit,
    onSelect: (CombatantState) -> Unit,
) {
    item { SectionHeader("Combat") }
    if (encounter == null) {
        item {
            AppCard(Modifier.fillMaxWidth()) {
                BodyText("No fight under way.")
                PrimaryButton("Start combat", onClick = onStart, modifier = Modifier.padding(top = 8.dp))
            }
        }
        return
    }
    val all = encounter.combatants.orEmpty()
    if (encounter.isRolling) {
        val players = all.filter { !it.isMonster }
        val monsters = all.filter { it.isMonster }
        val waiting = players.filter { it.initiative == null }
        val monstersRolled = monsters.all { it.initiative != null }
        item {
            Column {
                Text("ROLL INITIATIVE", style = HeadingStyle.copy(fontSize = 17.sp))
                MutedText("Players roll on their phones. You can type a roll for anyone who tells you theirs.")
            }
        }
        item { SectionHeader("Players · ${players.size - waiting.size} of ${players.size} rolled") }
        items(players, key = { "c" + it.id }) { c -> InitiativeRow(c, onSetInitiative = { onSetInitiative(c, it) }) }
        if (monsters.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader("Monsters · HP")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppChip("Average HP", selected = !rollHp, onClick = { onRollHp(false) })
                        AppChip("Rolled HP", selected = rollHp, onClick = { onRollHp(true) })
                    }
                    MutedText(if (rollHp) "Each monster's HP is rolled from its HP dice when you start." else "Monsters start on their usual HP.")
                }
            }
            items(monsters, key = { "c" + it.id }) { c ->
                AppCard(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSelect(c) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.realName ?: c.name, fontWeight = FontWeight.SemiBold, color = AppColors.Error)
                            MutedText("HP ${c.maxHp} · init ${LiveSessionLogic.signed(c.initiativeBonus)}")
                        }
                        Text(c.initiative?.toString() ?: "–", style = HeadingStyle.copy(fontSize = 18.sp))
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (monsters.isNotEmpty()) SecondaryButton(if (monstersRolled) "Roll for monsters again" else "Roll for monsters", onClick = onRollForMonsters)
                val start = when {
                    !monstersRolled -> "Roll for the monsters first"
                    waiting.isEmpty() -> "Start round 1"
                    else -> "Start round 1 · ${waiting.joinToString(", ") { it.name }} ${if (waiting.size == 1) "goes" else "go"} last"
                }
                PrimaryButton(start, onClick = onBegin, enabled = monstersRolled)
                TextButton(onClick = onAddMonsters) { Text("+ Add to combat", color = AppColors.GoldLight) }
            }
        }
        return
    }
    item { Text("ROUND ${encounter.round}", style = HeadingStyle.copy(fontSize = 17.sp)) }
    items(all, key = { "c" + it.id }) { c ->
        TrackerRow(
            combatant = c,
            isTurn = c.id == encounter.currentCombatantId,
            onQuickHp = { onQuickHp(c, it) },
            onSelect = { onSelect(c) }
        )
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MutedText("Tap someone for HP, conditions and their stat block.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Previous", onClick = onPreviousTurn, modifier = Modifier.weight(1f))
                PrimaryButton("Next turn", onClick = onNextTurn, modifier = Modifier.weight(2f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("+ Add to combat", onClick = onAddMonsters, modifier = Modifier.weight(1f))
                SecondaryButton("End combat", onClick = onEndCombat, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** A player's initiative while rolling: what they sent, or a box for the GM to type it. */
@Composable
private fun InitiativeRow(c: CombatantState, onSetInitiative: (Int) -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(c.name, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                MutedText(if (c.initiative == null) "waiting for roll…" else "rolled ${c.initiative}")
            }
            // Keyed on the server's value, so a refresh doesn't wipe what the GM is typing unless the roll changed.
            var text by remember(c.id, c.initiative) { mutableStateOf(c.initiative?.toString().orEmpty()) }
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() || it == '-' }.take(3) },
                placeholder = { Text("–") },
                singleLine = true,
                colors = appFieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { text.toIntOrNull()?.let(onSetInitiative) }),
                modifier = Modifier.width(72.dp)
            )
            TextButton(onClick = { text.toIntOrNull()?.let(onSetInitiative) }, enabled = text.toIntOrNull() != null) { Text("Set") }
        }
    }
}

@Composable
private fun TrackerRow(combatant: CombatantState, isTurn: Boolean, onQuickHp: (Int) -> Unit, onSelect: () -> Unit) {
    val out = combatant.isOut
    AppCard(modifier = Modifier.fillMaxWidth(), selected = isTurn) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(combatant.initiative?.toString() ?: "–", style = HeadingStyle.copy(fontSize = 18.sp, color = if (isTurn) AppColors.Gold else AppColors.Text), modifier = Modifier.width(32.dp))
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onSelect).padding(4.dp)) {
                Text(
                    combatant.realName ?: combatant.name,
                    fontWeight = FontWeight.SemiBold,
                    color = if (out) AppColors.Dim else if (combatant.isMonster) AppColors.Error else AppColors.Text,
                    textDecoration = if (out) TextDecoration.LineThrough else null
                )
                // A cover name is what the players see in their turn order.
                if (combatant.realName != null) MutedText("Players see \"${combatant.name}\"")
                MutedText(stateLine(combatant))
                TimedConditions(combatant)
            }
            if (!out) {
                listOf(-5, -1, 1).forEach { d ->
                    FilledTonalButton(onClick = { onQuickHp(d) }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.width(48.dp)) {
                        Text(if (d > 0) "+$d" else "−${-d}")
                    }
                }
            }
        }
    }
}

/**
 * The GM's card for a monster or NPC in the fight: HP, timed conditions, the stat block with rollable attacks,
 * showing the real name, and taking them out of the fight.
 */
@Composable
internal fun CombatantActions(
    c: CombatantState,
    amount: Int,
    onAmount: (Int) -> Unit,
    onHp: (Int) -> Unit,
    onCondition: (String, Boolean, Int) -> Unit,
    onRevealName: () -> Unit,
    onRemove: () -> Unit,
    onDecideFate: () -> Unit,
) {
    var lastRoll by remember(c.id) { mutableStateOf<LiveSessionLogic.AttackRoll?>(null) }
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column {
                Text((c.realName ?: c.name).uppercase(), style = HeadingStyle.copy(fontSize = 20.sp, color = AppColors.Error))
                MutedText("AC ${c.armorClass} · " + LiveSessionLogic.hpText(c.hp, c.maxHp, c.tempHp) + " · ${c.hpStatus.orEmpty()}")
                HpBar(c.hp, c.maxHp, Modifier.padding(vertical = 6.dp))
                if (c.realName != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MutedText("Players see \"${c.name}\"", Modifier.weight(1f))
                        TextButton(onClick = onRevealName) { Text("Show real name", color = AppColors.GoldLight) }
                    }
                }
                LiveSessionLogic.Fate.fromValue(c.fate)?.let { f ->
                    Text("${c.realName ?: c.name} · ${f.label}. Saved to your NPCs and the party's journal.", color = AppColors.GoldLight, fontSize = 13.sp)
                }
                if (LiveSessionLogic.needsFate(c)) TextButton(onClick = onDecideFate) { Text("At 0 HP: decide what happened", color = AppColors.GoldLight) }
            }
        }
        item { AmountPad(amount, onAmount, onHp) }
        item { ConditionPicker(c.conditions, c.conditionRounds, inCombat = true, onCondition = onCondition) }
        val attacks = c.attacks.orEmpty()
        if (attacks.isNotEmpty() || !c.abilities.isNullOrBlank()) {
            item { SectionHeader("Stat block") }
            items(attacks) { a -> AttackRow(a, onRoll = { lastRoll = LiveSessionLogic.rollAttack(a) }) }
            lastRoll?.let { r ->
                item {
                    AppCard(Modifier.fillMaxWidth(), selected = true) {
                        MutedText(r.title)
                        Row {
                            Text(
                                r.hitText,
                                fontWeight = FontWeight.SemiBold,
                                color = if (r.isCrit) AppColors.Healthy else if (r.isFumble) AppColors.Warning else AppColors.GoldLight
                            )
                            if (r.damageText.isNotEmpty()) Text(" · ${r.damageText}", color = AppColors.Text)
                        }
                    }
                }
            }
            if (!c.abilities.isNullOrBlank()) item { BodyText(c.abilities) }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SecondaryButton("Remove from combat", onClick = onRemove)
                MutedText("You can undo it straight after.")
            }
        }
        item { Box(Modifier.padding(bottom = 24.dp)) }
    }
}

@Composable
private fun AttackRow(a: CombatAttack, onRoll: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BodyText(LiveSessionLogic.attackLine(a), Modifier.weight(1f))
        TextButton(onClick = onRoll) { Text("Roll", color = AppColors.GoldLight) }
    }
}

/** An NPC has reached 0 HP: dead, knocked out or fled. "Decide later" leaves them down for now. */
@Composable
internal fun FateDialog(c: CombatantState, onFate: (LiveSessionLogic.Fate) -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = AppColors.Card,
        title = { Text("${c.realName ?: c.name} is at 0 HP", style = HeadingStyle.copy(fontSize = 20.sp, color = AppColors.Gold)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("They're one of your NPCs. What happened to them?")
                LiveSessionLogic.Fate.entries.forEach { f ->
                    AppCard(Modifier.fillMaxWidth(), onClick = { onFate(f) }, role = androidx.compose.ui.semantics.Role.Button) {
                        Text(f.label, color = AppColors.Text, fontWeight = FontWeight.SemiBold)
                        MutedText(f.note)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onLater) { Text("Decide later") } }
    )
}

/** Ending a fight: how it went, then either straight to handing out loot or back to the table. */
@Composable
internal fun EndCombatSheet(encounter: EncounterState, lootCount: Int, onEndToLoot: () -> Unit, onEnd: () -> Unit, onDismiss: () -> Unit) {
    val foes = encounter.combatants.orEmpty().filter { it.isMonster }
    LazyFormSheet(title = "End combat?", onDismiss = onDismiss, confirmText = null, onConfirm = {}, dismissText = "Keep fighting") {
        item { MutedText("Round ${encounter.round} · ${foes.count { it.isOut }} of ${foes.size} monsters defeated") }
        items(foes, key = { "end" + it.id }) { f ->
            Row {
                BodyText(f.realName ?: f.name, Modifier.weight(1f))
                MutedText(LiveSessionLogic.Fate.fromValue(f.fate)?.label ?: if (f.isOut) "Defeated" else "HP ${f.hp}/${f.maxHp}")
            }
        }
        if (foes.any { it.npcId != null }) item { MutedText("NPCs keep the HP they end on.") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lootCount > 0) PrimaryButton("End and hand out loot", onClick = onEndToLoot)
                SecondaryButton("End, back to the table", onClick = onEnd)
            }
        }
    }
}

/**
 * Start or add to a fight: find the campaign's NPCs and the GM's own monsters (when [npcs] and [library] are given),
 * and type custom monsters in rows of name, HP, AC, initiative bonus and how many. NPCs already in the fight
 * ([inFight]) can't be added again.
 */
@Composable
internal fun MonsterFormDialog(
    title: String,
    confirmLabel: String,
    allowEmpty: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<NewMonster>) -> Unit,
    npcs: List<Npc>? = null,
    library: List<Monster>? = null,
    inFight: Set<Int> = emptySet(),
) {
    val canFind = npcs != null || library != null
    var rows by remember { mutableStateOf(if (canFind) emptyList() else listOf(MonsterDraft())) }
    var picked by remember { mutableStateOf(listOf<NewMonster>()) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    LazyFormSheet(
        title = title,
        onDismiss = onDismiss,
        confirmText = confirmLabel,
        onConfirm = {
            val filled = rows.filter { !(it.name.isBlank() && it.hp.isBlank()) }
            val parsed = filled.map { LiveSessionLogic.parseMonster(it) }
            val firstError = parsed.firstNotNullOfOrNull { it.second }
            val all = picked + parsed.mapNotNull { it.first }
            when {
                firstError != null -> error = firstError
                all.isEmpty() && !allowEmpty -> error = "Add at least one monster"
                else -> onConfirm(all)
            }
        },
    ) {
        if (canFind) {
            item { SectionHeader("Find") }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(60) }, label = { Text("Your NPCs and monsters") },
                    singleLine = true, colors = appFieldColors(), modifier = Modifier.fillMaxWidth()
                )
            }
            itemsIndexed(picked) { i, m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BodyText(m.name)
                        MutedText(if (m.npcId != null) "NPC · joins once" else "Initiative is rolled for each one")
                    }
                    if (m.npcId == null) {
                        TextButton(onClick = { picked = LiveSessionLogic.changeCount(picked, i, -1) }) { Text("−", color = AppColors.Gold, fontSize = 18.sp) }
                        Text("${m.count}", color = AppColors.Text)
                        TextButton(onClick = { picked = LiveSessionLogic.changeCount(picked, i, 1) }, enabled = m.count < 20) { Text("+", color = AppColors.Gold, fontSize = 18.sp) }
                    } else {
                        TextButton(onClick = { picked = LiveSessionLogic.changeCount(picked, i, -1) }) { Text("Remove", color = AppColors.Gold) }
                    }
                }
            }
            val q = query.trim()
            val npcMatches = LiveSessionLogic.searchNpcs(npcs.orEmpty(), q)
            val monsterMatches = library.orEmpty().filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) || it.shownName.orEmpty().contains(q, ignoreCase = true) }
            items(npcMatches, key = { "fnpc" + it.id }) { n ->
                val there = n.id in inFight || picked.any { it.npcId == n.id }
                FindRow(n.name, "NPC · " + n.statLine(), if (n.id in inFight) "In the fight" else if (there) "Added" else "Add", enabled = !there) {
                    picked = LiveSessionLogic.addPicked(picked, NewMonster(n.name, n.currentHp.coerceAtLeast(1), n.armorClass, n.initiativeBonus, 1, npcId = n.id))
                }
            }
            items(monsterMatches, key = { "fmon" + it.id }) { m ->
                FindRow(m.name, m.statLine(), "Add") {
                    picked = LiveSessionLogic.addPicked(picked, NewMonster(m.name, m.hp, m.armorClass, m.initiativeBonus, 1, shownName = m.shownName, monsterId = m.id))
                }
            }
            if (npcMatches.isEmpty() && monsterMatches.isEmpty()) {
                item { MutedText(if (q.isEmpty()) "No NPCs or saved monsters yet. Add them in GM tools, or make a custom monster below." else "No match. Use Custom monster to make one.") }
            }
            item { SectionHeader("Custom monster") }
        }
        monsterRowsEditor(rows, onRows = { rows = it }, minRows = if (canFind) 0 else 1)
        if (allowEmpty) item { MutedText("Add no one to start with just the party.") }
        error?.let { item { Text(it, color = AppColors.Error) } }
    }
}

@Composable
private fun FindRow(title: String, detail: String, action: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            BodyText(title)
            MutedText(detail)
        }
        TextButton(onClick = onClick, enabled = enabled) { Text(action, color = if (enabled) AppColors.Gold else AppColors.Muted) }
    }
}

/** Editable monster rows (name, HP, AC, initiative bonus, how many), shared by the combat form and encounter prep. */
internal fun LazyListScope.monsterRowsEditor(rows: List<MonsterDraft>, onRows: (List<MonsterDraft>) -> Unit, minRows: Int = 1, withLibraryOptions: Boolean = false) {
    itemsIndexed(rows) { i, row ->
        fun update(r: MonsterDraft) = onRows(rows.toMutableList().also { it[i] = r })
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(value = row.name, onValueChange = { update(row.copy(name = it.take(90))) }, label = { Text("Monster (e.g. Skeleton)") }, singleLine = true, colors = appFieldColors(), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NumberBox("HP", row.hp, Modifier.weight(1f)) { update(row.copy(hp = it)) }
                NumberBox("AC", row.ac, Modifier.weight(1f)) { update(row.copy(ac = it)) }
                NumberBox("Init +", row.bonus, Modifier.weight(1f), allowMinus = true) { update(row.copy(bonus = it)) }
                NumberBox("How many", row.count, Modifier.weight(1f)) { update(row.copy(count = it)) }
            }
            if (withLibraryOptions) {
                OutlinedTextField(value = row.shownName, onValueChange = { update(row.copy(shownName = it.take(90))) }, label = { Text("Players see it as (optional)") }, singleLine = true, colors = appFieldColors(), modifier = Modifier.fillMaxWidth())
                com.tudorEnterprises.bagofholding.ui.components.SwitchRow(
                    label = "Save for reuse",
                    note = "Adds it to your monsters in GM tools.",
                    checked = row.saveForReuse,
                    onCheckedChange = { update(row.copy(saveForReuse = it)) },
                )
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
        colors = appFieldColors(),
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
                var rolled by remember { mutableStateOf<Int?>(null) }
                AppCard(selected = true, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ROLL INITIATIVE!", style = HeadingStyle.copy(fontSize = 22.sp, color = AppColors.Gold))
                        BodyText("d20 ${LiveSessionLogic.signed(mine.initiativeBonus)} (your initiative bonus). Use real dice or roll here.")
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            OutlinedTextField(
                                value = text,
                                onValueChange = { v -> text = v.filter { it.isDigit() || it == '-' }.take(3); rolled = null },
                                placeholder = { Text("Total") },
                                singleLine = true,
                                colors = appFieldColors(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { text.toIntOrNull()?.let { onSendInitiative(mine.id, it) } }),
                                modifier = Modifier.width(96.dp)
                            )
                            TextButton(onClick = {
                                val d20 = kotlin.random.Random.nextInt(1, 21)
                                rolled = d20
                                text = (d20 + mine.initiativeBonus).toString()
                            }) { Text("Roll d20${if (mine.initiativeBonus >= 0) "+" else ""}${mine.initiativeBonus}", color = AppColors.GoldLight) }
                        }
                        rolled?.let { MutedText("The d20 came up $it.") }
                        Button(
                            onClick = { text.toIntOrNull()?.let { onSendInitiative(mine.id, it) } },
                            enabled = text.toIntOrNull() != null, colors = goldButtonColors(), modifier = Modifier.padding(top = 6.dp)
                        ) { Text("Send to the GM") }
                    }
                }
            } else {
                AppCard(Modifier.fillMaxWidth()) {
                    Text("You rolled ${mine.initiative}", style = HeadingStyle.copy(fontSize = 18.sp))
                    MutedText("Waiting for the others…")
                }
            }
        } else if (encounter.isFighting) {
            val current = order.firstOrNull { it.id == encounter.currentCombatantId }
            val next = LiveSessionLogic.nextUp(encounter)
            when {
                mine != null && current?.id == mine.id -> Card(
                    colors = CardDefaults.cardColors(containerColor = AppColors.Gold),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("YOU'RE UP!", style = HeadingStyle.copy(fontSize = 26.sp, color = AppColors.OnGold))
                        Text("Round ${encounter.round}", color = AppColors.OnGold)
                    }
                }
                mine != null && next?.id == mine.id -> AppCard(selected = true, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("YOU'RE NEXT", style = HeadingStyle.copy(fontSize = 20.sp, color = AppColors.Gold))
                        BodyText("${current?.name ?: "Someone"} is acting · round ${encounter.round}")
                    }
                }
                else -> AppCard(Modifier.fillMaxWidth()) {
                    Text("${current?.name ?: "Someone"}'s turn", style = HeadingStyle.copy(fontSize = 18.sp))
                    MutedText("Round ${encounter.round}")
                }
            }
        }
        SectionHeader("Turn order")
        order.forEach { c ->
            val isTurn = encounter.isFighting && c.id == encounter.currentCombatantId
            val out = c.isOut
            AppCard(modifier = Modifier.fillMaxWidth(), selected = isTurn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.initiative?.toString() ?: "–", style = HeadingStyle.copy(fontSize = 18.sp, color = if (isTurn) AppColors.Gold else AppColors.Text), modifier = Modifier.width(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            c.name, fontWeight = FontWeight.SemiBold,
                            color = if (out) AppColors.Dim else if (c.isMonster) AppColors.Error else AppColors.Text,
                            textDecoration = if (out) TextDecoration.LineThrough else null
                        )
                        MutedText(
                            when {
                                c.isMonster -> LiveSessionLogic.Fate.fromValue(c.fate)?.label ?: c.hpStatus.orEmpty()
                                c.characterId == characterId -> "You"
                                c.maxHp > 0 && c.hp <= 0 -> "Down"
                                else -> "HP ${c.hp}/${c.maxHp}"
                            }
                        )
                        TimedConditions(c)
                    }
                }
            }
        }
        if (encounter.isFighting) MutedText("The GM moves to the next turn.")
    }
}

private val previewFight = EncounterState(
    id = 1, status = 2, round = 2, currentCombatantId = 3,
    combatants = listOf(
        CombatantState(1, 1, null, "Drowned Priest", 25, 0, 14, 27, 0, 12, "Healthy", listOf("Prone"), conditionRounds = mapOf("Prone" to 1),
            attacks = listOf(CombatAttack("Mace", 4, "1d6+2 bludgeoning"))),
        CombatantState(2, 1, null, "Skeleton 1", 22, 2, 0, 13, 0, 13, "Down"),
        CombatantState(3, 0, 10, "Svalbard", 15, 2, 18, 20, 0, 14, "Healthy"),
        CombatantState(4, 0, 11, "Mira", 9, 4, 0, 21, 0, 15, "Down", listOf("Poisoned"), deathSuccesses = 1, deathFailures = 1)
    )
)

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Tracker - GM")
@Composable
internal fun DmTrackerPreview() {
    DndApplicationTheme {
        LazyColumn(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dmCombatSection(previewFight, false, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, { _, _ -> }, {})
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Turn order - player")
@Composable
internal fun PlayerCombatPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(8.dp)) {
            PlayerCombatCard(previewFight.copy(combatants = previewFight.combatants!!.map { if (it.isMonster) it.copy(hp = 0, maxHp = 0, armorClass = 0, attacks = emptyList()) else it }), 10) { _, _ -> }
        }
    }
}
