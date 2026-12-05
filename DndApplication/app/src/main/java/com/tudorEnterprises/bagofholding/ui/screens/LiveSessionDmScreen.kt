package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.LIVE_POLL_MS
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.inventoryItemRoute
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import com.tudorEnterprises.bagofholding.dataModels.responses.EndSessionResponse
import com.tudorEnterprises.bagofholding.networking.JournalHttp
import com.tudorEnterprises.bagofholding.networking.PrepHttp
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The GM's table view for a live session: party cards with quick actions, loot to hand out, a long rest and the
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
        var selectedMonsterId by remember { mutableStateOf<Int?>(null) }
        var monsterForm by remember { mutableStateOf<String?>(null) } // "start" or "add"
        var confirmEndCombat by remember { mutableStateOf(false) }
        var preparedChoices by remember { mutableStateOf<List<PreparedEncounter>?>(null) }

        /** Offer prepared encounters if there are any, otherwise go straight to the custom fight form. */
        fun startCombat() {
            scope.launch {
                val prepared = PrepHttp(context).getEncounters(campaignId).orEmpty()
                if (prepared.isEmpty()) monsterForm = "start" else preparedChoices = prepared
            }
        }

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
            snackbarHost = { SnackbarHost(snackbar) }
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().background(AppColors.Card).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", { navController.navigateUp() })
                    Spacer(Modifier.width(10.dp))
                    if (session != null) LivePill(Modifier.padding(end = 10.dp))
                    Column(Modifier.weight(1f)) {
                        Text((session?.campaignName ?: "Live session").uppercase(), style = HeadingStyle.copy(fontSize = 18.sp))
                        MutedText(if (session != null) "Session ${session.sessionNumber}" else if (state == null) "Connecting…" else "No live session")
                    }
                    if (session != null) {
                        OutlinedButton(
                            onClick = { confirmEnd = true },
                            border = BorderStroke(1.dp, AppColors.Outline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Text)
                        ) { Text("End session") }
                    }
                }

                if (session == null) {
                    if (state != null && recap == null) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            EmptyState("This campaign has no live session. Start one from the campaign screen.")
                            SecondaryButton("Back to the campaign", onClick = { navController.popBackStack() })
                        }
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
                        // Combat, with the log underneath it so a paused fight can be picked back up.
                        val combatAndLog: LazyListScope.() -> Unit = {
                            dmCombatSection(
                                encounter = state?.encounter,
                                onStart = { startCombat() },
                                onAddMonsters = { monsterForm = "add" },
                                onSetInitiative = { c, value -> run { http.setInitiative(it, c.id, value) } },
                                onBegin = { run { http.beginCombat(it) } },
                                onNextTurn = { run { http.nextTurn(it) } },
                                onEndCombat = { confirmEndCombat = true },
                                onQuickHp = { c, d ->
                                    if (c.isMonster) run { http.adjustMonsterHp(it, c.id, d) }
                                    else c.characterId?.let { id -> run { http.adjustHp(it, id, d) } }
                                },
                                onSelect = { c -> if (c.isMonster) selectedMonsterId = c.id else selectedId = c.characterId },
                                onLongRest = { confirmRest = true }
                            )
                            logSection(state)
                        }
                        if (wide) {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                LiveColumn(Modifier.weight(1.1f)) { party(); lootList() }
                                LiveColumn(Modifier.weight(1f)) { combatAndLog() }
                            }
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                TabRow(
                                    selectedTabIndex = tab,
                                    containerColor = AppColors.Background,
                                    contentColor = AppColors.Gold,
                                    indicator = { positions ->
                                        if (tab < positions.size) TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(positions[tab]), color = AppColors.Gold)
                                    },
                                    divider = { HorizontalDivider(color = AppColors.Border) }
                                ) {
                                    listOf("Party", "Combat", "Loot").forEachIndexed { i, label ->
                                        val fighting = i == 1 && state?.encounter != null
                                        Tab(
                                            selected = tab == i,
                                            onClick = { tab = i },
                                            selectedContentColor = AppColors.Gold,
                                            unselectedContentColor = AppColors.Muted,
                                            text = { Text(if (fighting) "$label •" else label, fontWeight = FontWeight.SemiBold) }
                                        )
                                    }
                                }
                                LiveColumn(Modifier.weight(1f)) {
                                    when (tab) {
                                        0 -> party()
                                        1 -> combatAndLog()
                                        else -> lootList()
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
            ModalBottomSheet(onDismissRequest = { selectedId = null }, containerColor = AppColors.Card) {
                AttendeeActions(
                    attendee = selected,
                    loot = loot,
                    amount = amount,
                    onAmount = { amount = it },
                    onHp = { delta -> run { http.adjustHp(it, selected.characterId, delta) } },
                    onCondition = { condition, on -> run { http.setCondition(it, selected.characterId, condition, on) } },
                    onGive = { item -> run { http.giveItem(it, item.id, selected.characterId) } },
                    onOpenItem = { item ->
                        // The item screen has the reveal switches; Back returns here and the session keeps running.
                        selectedId = null
                        navController.navigate(inventoryItemRoute(item.id, UserRole.DUNGEON_MASTER.role, campaignId, selected.characterId))
                    }
                )
            }
        }

        val monster = state?.encounter?.combatants.orEmpty().firstOrNull { it.id == selectedMonsterId && it.isMonster }
        if (monster != null && session != null) {
            ModalBottomSheet(onDismissRequest = { selectedMonsterId = null }, containerColor = AppColors.Card) {
                MonsterActions(
                    monster = monster,
                    amount = amount,
                    onAmount = { amount = it },
                    onHp = { delta -> run { http.adjustMonsterHp(it, monster.id, delta) } },
                    onCondition = { condition, on -> run { http.setMonsterCondition(it, monster.id, condition, on) } }
                )
            }
        }

        preparedChoices?.let { choices ->
            StartCombatChooser(
                encounters = choices,
                onPrepared = { e -> preparedChoices = null; tab = 1; run { http.startEncounter(it, emptyList(), e.id) } },
                onCustom = { preparedChoices = null; monsterForm = "start" },
                onDismiss = { preparedChoices = null }
            )
        }

        monsterForm?.let { mode ->
            MonsterFormDialog(
                title = if (mode == "start") "Start combat" else "Add monsters",
                confirmLabel = if (mode == "start") "Start combat" else "Add",
                allowEmpty = mode == "start",
                onDismiss = { monsterForm = null },
                onConfirm = { monsters ->
                    monsterForm = null
                    if (mode == "start") { tab = 1; run { http.startEncounter(it, monsters) } }
                    else run { http.addMonsters(it, monsters) }
                }
            )
        }

        if (confirmEndCombat) {
            AlertDialog(
                onDismissRequest = { confirmEndCombat = false },
                title = { Text("End combat?") },
                text = { Text("The fight is summarised in the log and the recap.") },
                confirmButton = { Button(onClick = { confirmEndCombat = false; run { http.endCombat(it) } }) { Text("End combat") } },
                dismissButton = { TextButton(onClick = { confirmEndCombat = false }) { Text("Keep fighting") } }
            )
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
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
        content = content
    )
}

private fun LazyListScope.sectionTitle(text: String) {
    item { SectionHeader(text) }
}

private fun LazyListScope.partySection(attendees: List<Attendee>, onSelect: (Attendee) -> Unit) {
    sectionTitle("Party")
    item { MutedText("Tap a character for quick actions.") }
    items(attendees, key = { "pc" + it.characterId }) { AttendeeCard(it, onClick = { onSelect(it) }) }
}

private fun LazyListScope.lootSection(loot: List<SessionItem>, attendees: List<Attendee>, onGive: (SessionItem, Attendee) -> Unit, onGiveAll: (SessionItem) -> Unit) {
    sectionTitle("Loot")
    if (loot.isEmpty()) {
        item { EmptyState("No unassigned items. Create items from the campaign's inventory.") }
    }
    items(loot, key = { "loot" + it.id }) { item -> LootRow(item, attendees, onGive, onGiveAll) }
    if (loot.isNotEmpty()) {
        item { MutedText("Give to everyone hands each player at the table their own copy.") }
    }
}

@Composable
private fun LootRow(item: SessionItem, attendees: List<Attendee>, onGive: (SessionItem, Attendee) -> Unit, onGiveAll: (SessionItem) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    AppCard(Modifier.fillMaxWidth()) {
        Text(item.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        MutedText(LiveSessionLogic.lootLabel(item.itemType, item.sectionCount))
        if (!item.preparedFor.isNullOrBlank()) Text("From: ${item.preparedFor}", fontSize = 13.sp, color = AppColors.Gold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Box(Modifier.weight(1f)) {
                SecondaryButton("Give to…", onClick = { picking = true })
                DropdownMenu(expanded = picking, onDismissRequest = { picking = false }, containerColor = AppColors.CardRaised) {
                    attendees.forEach { who ->
                        DropdownMenuItem(text = { Text(who.name) }, onClick = { picking = false; onGive(item, who) })
                    }
                }
            }
            PrimaryButton("Give to everyone", onClick = { onGiveAll(item) }, modifier = Modifier.weight(1f))
        }
    }
}

private fun LazyListScope.logSection(state: LiveSessionState?) {
    sectionTitle("Combat and session log · newest first")
    val events = state?.events.orEmpty()
    if (events.isEmpty()) item { EmptyState("Nothing yet.") }
    items(events, key = { "ev" + it.id }) { e ->
        Row {
            val tag = LiveSessionLogic.roundTag(e.round)
            if (tag.isNotEmpty()) Text(tag, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Gold, modifier = Modifier.width(48.dp).padding(top = 2.dp))
            BodyText(e.text)
        }
    }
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
    onGive: (SessionItem) -> Unit,
    onOpenItem: (SessionItem) -> Unit = {}
) {
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column {
                Text(attendee.name.uppercase(), style = HeadingStyle.copy(fontSize = 20.sp))
                MutedText(
                    "Lvl ${attendee.level} ${attendee.className.orEmpty()} · AC ${attendee.armorClass} · " +
                        LiveSessionLogic.hpText(attendee.currentHp, attendee.maxHp, attendee.tempHp)
                )
                HpBar(attendee.currentHp, attendee.maxHp, Modifier.padding(vertical = 6.dp))
            }
        }
        item { AmountPad(amount, onAmount, onHp) }
        item { ConditionToggles(attendee.conditions, onCondition) }
        item { SectionHeader("Items they hold") }
        val held = attendee.items.orEmpty()
        if (held.isEmpty()) item { EmptyState("Nothing yet.") }
        items(held, key = { "held" + it.id }) { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BodyText(item.name)
                    MutedText(LiveSessionLogic.heldItemLabel(item.itemType, item.sectionCount))
                }
                TextButton(onClick = { onOpenItem(item) }) { Text(if (item.sectionCount > 0) "Open to reveal" else "Open") }
            }
        }
        item { SectionHeader("Give an item") }
        if (loot.isEmpty()) item { EmptyState("No unassigned items.") }
        items(loot, key = { "give" + it.id }) { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BodyText(item.name)
                    MutedText(LiveSessionLogic.lootLabel(item.itemType, item.sectionCount))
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
                MutedText("Drafted from tonight's events. Edit it, then save it to the campaign journal for everyone.")
                OutlinedTextField(value = title, onValueChange = { if (it.length <= 255) title = it }, label = { Text("Title") }, colors = appFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Recap") }, minLines = 6, colors = appFieldColors(), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(title.trim(), body) }, enabled = title.isNotBlank()) { Text("Save to journal") } },
        dismissButton = { TextButton(onClick = onSkip) { Text("Skip") } }
    )
}
