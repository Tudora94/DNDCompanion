package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.RollRequestState
import com.tudorEnterprises.bagofholding.dataModels.RollResultState
import com.tudorEnterprises.bagofholding.dataModels.responses.EndSessionResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.RecapFight
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.StatTile
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// ---------- conditions ----------

/** A − value + stepper, e.g. for a DC or a number of rounds. */
@Composable
internal fun Stepper(label: String, onMinus: () -> Unit, onPlus: () -> Unit, minusEnabled: Boolean = true, plusEnabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HpStepButton("−", "Less", onClick = { if (minusEnabled) onMinus() })
        Text(label, style = HeadingStyle.copy(fontSize = 17.sp), modifier = Modifier.width(140.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        HpStepButton("+", "More", onClick = { if (plusEnabled) onPlus() })
    }
}

/**
 * Condition chips. Tapping one that's off adds it; in a fight it lasts [rounds] (0 = until removed). Tapping one
 * that's on removes it. Timed ones show the rounds they have left.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConditionPicker(conditions: List<String>?, rounds: Map<String, Int>?, inCombat: Boolean, onCondition: (String, Boolean, Int) -> Unit) {
    var length by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Conditions")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val current = conditions.orEmpty()
            STANDARD_CONDITIONS.forEach { c ->
                val on = current.any { it.equals(c, ignoreCase = true) }
                val left = rounds.orEmpty().entries.firstOrNull { it.key.equals(c, ignoreCase = true) }?.value ?: 0
                AppChip(label = if (on && left > 0) "$c ($left)" else c, selected = on, onClick = { onCondition(c, !on, if (on) 0 else length) })
            }
        }
        if (inCombat) {
            MutedText("How long a new condition lasts. It counts down at the end of their turn.")
            Stepper(LiveSessionLogic.roundsLabel(length), onMinus = { length = (length - 1).coerceAtLeast(0) }, onPlus = { length = (length + 1).coerceAtMost(100) }, minusEnabled = length > 0)
        }
        MutedText("Players see their conditions on their sheet straight away.")
    }
}

// ---------- asking for a roll ----------

/** The GM asks one character, or everyone at the table, for an ability check or a saving throw against a DC. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AskForRollSheet(attendees: List<Attendee>, preselected: Int?, onDismiss: () -> Unit, onSend: (characterId: Int?, kind: Int, ability: String, dc: Int) -> Unit) {
    var who by remember { mutableStateOf(preselected) }
    var kind by remember { mutableIntStateOf(2) }
    var ability by remember { mutableStateOf("WIS") }
    var dc by remember { mutableIntStateOf(13) }
    val whoLabel = attendees.firstOrNull { it.characterId == who }?.name ?: "everyone"
    LazyFormSheet(title = "Ask for a roll", onDismiss = onDismiss, confirmText = "Send to $whoLabel", onConfirm = { onSend(who, kind, ability, dc) }) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Who rolls")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppChip("Everyone", selected = who == null, onClick = { who = null })
                    attendees.forEach { a -> AppChip(a.name, selected = who == a.characterId, onClick = { who = a.characterId }) }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Kind of roll")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppChip("Saving throw", selected = kind == 2, onClick = { kind = 2 })
                    AppChip("Ability check", selected = kind == 1, onClick = { kind = 1 })
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Ability")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveSessionLogic.ABILITIES.forEach { (code, name) -> AppChip(name, selected = ability == code, onClick = { ability = code }) }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Stepper("DC $dc", onMinus = { dc = (dc - 1).coerceAtLeast(1) }, onPlus = { dc = (dc + 1).coerceAtMost(40) })
                MutedText("Only you see the DC")
            }
        }
    }
}

/** The GM's card for the open roll: who's passed, failed or still rolling, and Done to close it. */
@Composable
internal fun RollResultsCard(request: RollRequestState, onDone: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), selected = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(LiveSessionLogic.rollName(request.kind, request.ability), color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                MutedText("DC ${request.dc} · ${LiveSessionLogic.rollProgress(request.results)}")
            }
            TextButton(onClick = onDone) { Text("Done", color = AppColors.GoldLight) }
        }
        request.results.orEmpty().forEach { r -> RollResultRow(r) }
    }
}

@Composable
private fun RollResultRow(r: RollResultState) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        BodyText(r.name, Modifier.weight(1f))
        Text(r.total?.toString() ?: "–", color = AppColors.Text, modifier = Modifier.width(40.dp))
        val verdict = LiveSessionLogic.rollVerdict(r)
        Text(
            verdict,
            fontWeight = FontWeight.SemiBold,
            color = when (verdict) {
                "Pass" -> AppColors.Healthy
                "Fail" -> AppColors.Warning
                else -> AppColors.Muted
            },
            modifier = Modifier.width(72.dp)
        )
    }
}

// ---------- NPCs ----------

/**
 * The campaign's NPCs during a session: introduce someone, reveal their real name or a secret one at a time, or bring
 * them into the fight. Each reveal shows the players a pop-up and goes in their journal.
 */
@Composable
internal fun NpcsSheet(
    npcs: List<Npc>?,
    fighting: Boolean,
    onDismiss: () -> Unit,
    onIntroduce: (Npc) -> Unit,
    onRevealName: (Npc) -> Unit,
    onRevealSection: (Npc, Int) -> Unit,
    onAddToCombat: (Npc) -> Unit,
    onEditNpcs: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    LazyFormSheet(title = "NPCs", onDismiss = onDismiss, confirmText = null, onConfirm = {}, dismissText = "Close") {
        item { MutedText("Introducing someone adds them to the players' journal and shows everyone a pop-up. Secrets stay hidden until you reveal them, one at a time.") }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(60) }, label = { Text("Search by name or place") },
                singleLine = true, colors = appFieldColors(), modifier = Modifier.fillMaxWidth()
            )
        }
        when {
            npcs == null -> item { MutedText("Loading…") }
            npcs.isEmpty() -> item { EmptyState("This campaign has no NPCs yet.") }
            else -> {
                val shown = LiveSessionLogic.searchNpcs(npcs, query)
                if (shown.isEmpty()) item { EmptyState("No one matches \"${query.trim()}\".") }
                items(shown, key = { "npc" + it.id }) { n -> NpcCard(n, fighting, onIntroduce, onRevealName, onRevealSection, onAddToCombat) }
            }
        }
        item { TextButton(onClick = onEditNpcs) { Text("Edit NPCs in GM tools", color = AppColors.GoldLight) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NpcCard(n: Npc, fighting: Boolean, onIntroduce: (Npc) -> Unit, onRevealName: (Npc) -> Unit, onRevealSection: (Npc, Int) -> Unit, onAddToCombat: (Npc) -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(n.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Tag(if (n.introduced) "Introduced" else "Not met yet", if (n.introduced) TagStyle.Live else TagStyle.Muted)
        }
        val meta = listOfNotNull(n.role?.takeIf { it.isNotBlank() }, n.location?.takeIf { it.isNotBlank() }, com.tudorEnterprises.bagofholding.dataModels.NpcStatus.fromValue(n.status).label)
        MutedText(meta.joinToString(" · "))
        if (n.nameHidden) Text("Players know them as \"${n.shownName}\"", color = AppColors.GoldLight, fontSize = 13.sp)
        if (!n.notes.isNullOrBlank()) MutedText(n.notes)
        n.sections.orEmpty().forEach { sc ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Column(Modifier.weight(1f)) {
                    BodyText("${sc.title}.")
                    MutedText(sc.body)
                }
                if (sc.isRevealed) Tag("Revealed", TagStyle.Live)
                else TextButton(onClick = { onRevealSection(n, sc.id) }) { Text("Reveal", color = AppColors.GoldLight) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            if (!n.introduced) SecondaryButton("Introduce", onClick = { onIntroduce(n) })
            if (n.nameHidden) SecondaryButton("Reveal real name", onClick = { onRevealName(n) })
            SecondaryButton(if (fighting) "Add to combat" else "Start combat with them", onClick = { onAddToCombat(n) })
        }
    }
}

// ---------- coins ----------

/** Coins for the party: an amount in gp, then any of the characters and the party fund. Several share it evenly. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoinsCard(attendees: List<Attendee>, partyGold: Int, onGive: (gold: Int, characterIds: List<Int>, toPartyFund: Boolean) -> Unit) {
    var text by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(setOf<Int>()) }
    var toFund by remember { mutableStateOf(true) }
    val gold = text.toIntOrNull() ?: 0
    val names = attendees.filter { it.characterId in chosen }.map { it.name }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Coins", color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            MutedText("Party fund: $partyGold gp")
        }
        OutlinedTextField(
            value = text, onValueChange = { v -> text = v.filter { it.isDigit() }.take(7) }, label = { Text("Gold pieces") },
            singleLine = true, colors = appFieldColors(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            attendees.forEach { a ->
                val on = a.characterId in chosen
                AppChip(a.name, selected = on, onClick = { chosen = if (on) chosen - a.characterId else chosen + a.characterId })
            }
            AppChip("Party fund", selected = toFund, onClick = { toFund = !toFund })
        }
        MutedText(LiveSessionLogic.coinSplitText(gold, names, toFund))
        PrimaryButton(
            "Give $gold gp",
            onClick = { onGive(gold, attendees.filter { it.characterId in chosen }.map { it.characterId }, toFund); text = "" },
            enabled = gold in 1..1_000_000 && (chosen.isNotEmpty() || toFund),
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

// ---------- session recap ----------

/**
 * After the session ends: how long it ran, the fights and the loot, a recap to edit and save to the journal for
 * everyone, and private notes for the GM only.
 */
internal fun LazyListScope.recapContent(
    draft: EndSessionResponse,
    sessionNumber: Int?,
    title: String,
    onTitle: (String) -> Unit,
    body: String,
    onBody: (String) -> Unit,
    notes: String,
    onNotes: (String) -> Unit,
    onSave: () -> Unit,
    onSkip: () -> Unit,
) {
    val fights = draft.fights.orEmpty()
    val loot = draft.loot.orEmpty()
    item {
        val date = if (draft.startedTime > 0) DateTimeFormatter.ofPattern("MMM d").format(Instant.ofEpochMilli(draft.startedTime).atZone(ZoneId.systemDefault())) else ""
        MutedText(listOfNotNull(sessionNumber?.let { "Session $it" }, date.ifBlank { null }).joinToString(" · "))
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(LiveSessionLogic.durationText(draft.startedTime, draft.endedTime), "Played", Modifier.weight(1f))
            StatTile("${fights.size}", if (fights.size == 1) "Fight" else "Fights", Modifier.weight(1f))
            StatTile("${loot.size}", "Loot", Modifier.weight(1f))
        }
    }
    item {
        OutlinedTextField(value = title, onValueChange = { if (it.length <= 255) onTitle(it) }, label = { Text("Title") }, singleLine = true, colors = appFieldColors(), modifier = Modifier.fillMaxWidth())
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(value = body, onValueChange = onBody, label = { Text("Recap") }, minLines = 6, colors = appFieldColors(), modifier = Modifier.fillMaxWidth())
            MutedText("Drafted from tonight's events. Edit it, then save it to the campaign journal for everyone.")
        }
    }
    item { SectionHeader("Combats") }
    if (fights.isEmpty()) item { EmptyState("No fights this session.") }
    items(fights) { f -> RecapFightRow(f) }
    item { SectionHeader("Loot handed out") }
    if (loot.isEmpty()) item { EmptyState("Nothing handed out this session.") }
    items(loot) { line -> BodyText(line) }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionHeader("Your private notes")
            OutlinedTextField(value = notes, onValueChange = onNotes, label = { Text("For next time") }, minLines = 3, colors = appFieldColors(), modifier = Modifier.fillMaxWidth())
            MutedText("Only you can see these. They're saved as a private journal entry.")
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)) {
            SecondaryButton("Skip", onClick = onSkip, modifier = Modifier.weight(1f))
            PrimaryButton("Save to journal", onClick = onSave, enabled = title.isNotBlank(), modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun RecapFightRow(f: RecapFight) {
    AppCard(Modifier.fillMaxWidth()) {
        Text(f.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold)
        MutedText(listOf(if (f.rounds == 1) "1 round" else "${f.rounds} rounds", f.summary).filter { it.isNotBlank() }.joinToString(" · "))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Roll results")
@Composable
internal fun RollResultsPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(8.dp)) {
            RollResultsCard(
                RollRequestState(1, 2, "WIS", 13, true, listOf(RollResultState(1, "Svalbard", 15, true), RollResultState(2, "Mira", 9, false), RollResultState(3, "Wren"))),
                onDone = {}
            )
        }
    }
}
