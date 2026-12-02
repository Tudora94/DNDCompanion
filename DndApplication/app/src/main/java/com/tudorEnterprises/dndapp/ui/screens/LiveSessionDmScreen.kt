package com.tudorEnterprises.dndapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tudorEnterprises.dndapp.constants.LIVE_POLL_MS
import com.tudorEnterprises.dndapp.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.dndapp.dataModels.Attendee
import com.tudorEnterprises.dndapp.dataModels.LiveSessionState
import com.tudorEnterprises.dndapp.dataModels.SessionItem
import com.tudorEnterprises.dndapp.dataModels.responses.EndSessionResponse
import com.tudorEnterprises.dndapp.networking.JournalHttp
import com.tudorEnterprises.dndapp.networking.SessionHttp
import com.tudorEnterprises.dndapp.objects.LiveSessionLogic
import com.tudorEnterprises.dndapp.ui.navigation.GetAppBarTopLoggedIn
import com.tudorEnterprises.dndapp.ui.navigation.GetBottomAppBar
import com.tudorEnterprises.dndapp.ui.theme.DndApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/**
 * The DM's table view for a live session: party cards with quick actions, loot to hand out, a long rest and the
 * session log. On a tablet (600dp and wider) the party and loot sit beside the log; on a phone they are tabs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveSessionDmScreen(navController: NavController, campaignId: Int) {
    val context = LocalContext.current
    val http = remember { SessionHttp(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    DndApplicationTheme {
        var state by remember { mutableStateOf<LiveSessionState?>(null) }
        var selectedId by remember { mutableStateOf<Int?>(null) }
        var amount by remember { mutableIntStateOf(5) }
        var tab by remember { mutableIntStateOf(0) }
        var confirmEnd by remember { mutableStateOf(false) }
        var confirmRest by remember { mutableStateOf(false) }
        var recap by remember { mutableStateOf<EndSessionResponse?>(null) }

        suspend fun refresh() { http.getLiveSession(campaignId)?.let { state = it } }

        LaunchedEffect(campaignId) {
            while (true) {
                refresh()
                delay(LIVE_POLL_MS)
            }
        }

        /** Runs a change against the live session, shows any error, then refreshes straight away. */
        fun run(change: suspend (sessionId: Int) -> String?) {
            val sessionId = state?.session?.id ?: return
            scope.launch {
                change(sessionId)?.let { snackbar.showSnackbar(it) }
                refresh()
            }
        }

        val session = state?.session
        val attendees = state?.attendees.orEmpty()
        val loot = state?.loot.orEmpty()

        Scaffold(
            topBar = { GetAppBarTopLoggedIn(navController) },
            bottomBar = { GetBottomAppBar() },
            snackbarHost = { SnackbarHost(snackbar) }
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (session != null) LivePill(Modifier.padding(end = 8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(session?.campaignName ?: "Live session", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (session != null) "Session ${session.sessionNumber}" else if (state == null) "Connecting…" else "No live session",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (session != null) {
                        OutlinedButton(onClick = { confirmEnd = true }) { Text("End session") }
                    }
                }

                if (session == null) {
                    if (state != null && recap == null) {
                        Text(
                            "This campaign has no live session. Start one from the campaign screen.",
                            fontStyle = FontStyle.Italic,
                            modifier = Modifier.padding(12.dp)
                        )
                        TextButton(onClick = { navController.popBackStack() }, modifier = Modifier.padding(horizontal = 4.dp)) { Text("Back to the campaign") }
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val wide = maxWidth >= 600.dp
                        val party: LazyListScope.() -> Unit = { partySection(attendees) { selectedId = it.characterId } }
                        val lootList: LazyListScope.() -> Unit = {
                            lootSection(loot, attendees,
                                onGive = { item, who -> run { http.giveItem(it, item.id, who.characterId) } },
                                onGiveAll = { item -> run { http.giveItemToAll(it, item.id) } })
                        }
                        val logList: LazyListScope.() -> Unit = {
                            item { RestCard(onLongRest = { confirmRest = true }) }
                            logSection(state)
                        }
                        if (wide) {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                LiveColumn(Modifier.weight(1.2f)) { party(); lootList() }
                                LiveColumn(Modifier.weight(1f)) { logList() }
                            }
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                TabRow(selectedTabIndex = tab) {
                                    listOf("Party", "Loot", "Log").forEachIndexed { i, label ->
                                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                                    }
                                }
                                LiveColumn(Modifier.weight(1f)) {
                                    when (tab) {
                                        0 -> party()
                                        1 -> lootList()
                                        else -> logList()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val selected = attendees.firstOrNull { it.characterId == selectedId }
        if (selected != null && session != null) {
            ModalBottomSheet(onDismissRequest = { selectedId = null }) {
                AttendeeActions(
                    attendee = selected,
                    loot = loot,
                    amount = amount,
                    onAmount = { amount = it },
                    onHp = { delta -> run { http.adjustHp(it, selected.characterId, delta) } },
                    onCondition = { condition, on -> run { http.setCondition(it, selected.characterId, condition, on) } },
                    onGive = { item -> run { http.giveItem(it, item.id, selected.characterId) } }
                )
            }
        }

        if (confirmRest) {
            AlertDialog(
                onDismissRequest = { confirmRest = false },
                title = { Text("Take a long rest?") },
                text = { Text("Everyone at the table goes back to full HP, and temporary HP is cleared.") },
                confirmButton = { Button(onClick = { confirmRest = false; run { http.longRest(it) } }) { Text("Long rest") } },
                dismissButton = { TextButton(onClick = { confirmRest = false }) { Text("Cancel") } }
            )
        }

        if (confirmEnd && session != null) {
            AlertDialog(
                onDismissRequest = { confirmEnd = false },
                title = { Text("End session ${session.sessionNumber}?") },
                text = { Text("Players' phones leave live mode. You'll get a recap draft to save to the journal.") },
                confirmButton = {
                    Button(onClick = {
                        confirmEnd = false
                        scope.launch {
                            val (result, error) = http.endSession(session.id)
                            if (result != null) recap = result else snackbar.showSnackbar(error ?: "Couldn't end the session")
                            refresh()
                        }
                    }) { Text("End session") }
                },
                dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Keep playing") } }
            )
        }

        recap?.let { draft ->
            RecapDialog(
                draft = draft,
                onSkip = { recap = null; navController.popBackStack() },
                onSave = { title, body ->
                    scope.launch {
                        val error = JournalHttp(context).createEntry(campaignId, title, body, LocalDate.now().toString(), true, Instant.now().epochSecond)
                        if (error == null) { recap = null; navController.popBackStack() } else snackbar.showSnackbar(error)
                    }
                }
            )
        }
    }
}

@Composable
private fun LiveColumn(modifier: Modifier, content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

private fun LazyListScope.sectionTitle(text: String) {
    item { Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp)) }
}

private fun LazyListScope.partySection(attendees: List<Attendee>, onSelect: (Attendee) -> Unit) {
    sectionTitle("Party · tap a character for quick actions")
    items(attendees, key = { "pc" + it.characterId }) { AttendeeCard(it, onClick = { onSelect(it) }) }
}

private fun LazyListScope.lootSection(loot: List<SessionItem>, attendees: List<Attendee>, onGive: (SessionItem, Attendee) -> Unit, onGiveAll: (SessionItem) -> Unit) {
    sectionTitle("Loot")
    if (loot.isEmpty()) {
        item { Text("No unassigned items. Create items from the campaign's inventory.", fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyMedium) }
    }
    items(loot, key = { "loot" + it.id }) { item -> LootRow(item, attendees, onGive, onGiveAll) }
    if (loot.isNotEmpty()) {
        item { Text("Give to everyone hands each player at the table their own copy.", style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun LootRow(item: SessionItem, attendees: List<Attendee>, onGive: (SessionItem, Attendee) -> Unit, onGiveAll: (SessionItem) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(LiveSessionLogic.lootLabel(item.itemType, item.sectionCount), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Box {
                    OutlinedButton(onClick = { picking = true }) { Text("Give to…") }
                    DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                        attendees.forEach { who ->
                            DropdownMenuItem(text = { Text(who.name) }, onClick = { picking = false; onGive(item, who) })
                        }
                    }
                }
                Button(onClick = { onGiveAll(item) }) { Text("Give to everyone") }
            }
        }
    }
}

@Composable
private fun RestCard(onLongRest: () -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        Text("Rest", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = onLongRest, modifier = Modifier.fillMaxWidth()) { Text("Long rest") }
        Text("Short rests arrive with spell slots and Hit Dice.", style = MaterialTheme.typography.bodySmall)
    }
}

private fun LazyListScope.logSection(state: LiveSessionState?) {
    sectionTitle("Session log · newest first")
    val events = state?.events.orEmpty()
    if (events.isEmpty()) item { Text("Nothing yet.", fontStyle = FontStyle.Italic) }
    items(events, key = { "ev" + it.id }) { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
    item { Box(Modifier.padding(bottom = 16.dp)) }
}

/** Quick actions for one character: damage/heal by a step or a typed amount, conditions, and handing over loot. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AttendeeActions(
    attendee: Attendee,
    loot: List<SessionItem>,
    amount: Int,
    onAmount: (Int) -> Unit,
    onHp: (Int) -> Unit,
    onCondition: (String, Boolean) -> Unit,
    onGive: (SessionItem) -> Unit
) {
    var other by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(attendee.name, style = MaterialTheme.typography.titleLarge)
            Text(
                "Lvl ${attendee.level} ${attendee.className.orEmpty()} · AC ${attendee.armorClass} · " +
                    LiveSessionLogic.hpText(attendee.currentHp, attendee.maxHp, attendee.tempHp),
                style = MaterialTheme.typography.bodyMedium
            )
            HpBar(attendee.currentHp, attendee.maxHp, Modifier.padding(vertical = 6.dp))
        }
        item {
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
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onHp(-amount) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Damage $amount") }
                Button(onClick = { onHp(amount) }, modifier = Modifier.weight(1f)) { Text("Heal $amount") }
            }
        }
        item {
            Text("Conditions", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val current = attendee.conditions.orEmpty()
                STANDARD_CONDITIONS.forEach { c ->
                    val on = current.any { it.equals(c, ignoreCase = true) }
                    FilterChip(selected = on, onClick = { onCondition(c, !on) }, label = { Text(c) })
                }
            }
        }
        item { Text("Give an item", style = MaterialTheme.typography.labelLarge) }
        if (loot.isEmpty()) item { Text("No unassigned items.", fontStyle = FontStyle.Italic) }
        items(loot, key = { "give" + it.id }) { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.name)
                    Text(LiveSessionLogic.lootLabel(item.itemType, item.sectionCount), style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { onGive(item) }) { Text("Give") }
            }
        }
        item { Box(Modifier.padding(bottom = 24.dp)) }
    }
}

@Composable
private fun RecapDialog(draft: EndSessionResponse, onSkip: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf(draft.recapTitle.orEmpty()) }
    var body by remember { mutableStateOf(draft.recapBody.orEmpty()) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Session recap") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Drafted from tonight's events. Edit it, then save it to the campaign journal for everyone.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = title, onValueChange = { if (it.length <= 255) title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Recap") }, minLines = 6, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(title.trim(), body) }, enabled = title.isNotBlank()) { Text("Save to journal") } },
        dismissButton = { TextButton(onClick = onSkip) { Text("Skip") } }
    )
}
