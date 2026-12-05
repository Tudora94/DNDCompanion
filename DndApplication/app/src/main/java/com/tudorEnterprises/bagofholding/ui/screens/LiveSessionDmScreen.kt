package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import com.tudorEnterprises.bagofholding.constants.gmToolsRoute
import com.tudorEnterprises.bagofholding.constants.inventoryItemRoute
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster
import com.tudorEnterprises.bagofholding.dataModels.responses.EndSessionResponse
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.networking.JournalHttp
import com.tudorEnterprises.bagofholding.networking.PrepHttp
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.networking.SessionResult
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Marks "Ask for a roll" opened for the whole table rather than one character. */
private const val ASK_EVERYONE = -1

/**
 * The GM's table view for a live session: party cards with quick actions, rolls, NPCs, loot and coins to hand out,
 * combat and the session log. Most changes offer an Undo straight after. On a tablet (600dp and wider) the table
 * and loot sit beside combat and the log; on a phone they are tabs. Ending the session opens the recap.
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
        var failures by remember { mutableIntStateOf(0) }
        var selectedId by remember { mutableStateOf<Int?>(null) }
        var amount by remember { mutableIntStateOf(5) }
        var tab by remember { mutableIntStateOf(0) }
        var confirmEnd by remember { mutableStateOf(false) }
        var confirmRest by remember { mutableStateOf(false) }
        var recap by remember { mutableStateOf<EndSessionResponse?>(null) }
        var recapTitle by remember { mutableStateOf("") }
        var recapBody by remember { mutableStateOf("") }
        var recapNotes by remember { mutableStateOf("") }
        var endedNumber by remember { mutableStateOf<Int?>(null) }
        var selectedMonsterId by remember { mutableStateOf<Int?>(null) }
        var monsterForm by remember { mutableStateOf<String?>(null) } // "start" or "add"
        var endCombatOpen by remember { mutableStateOf(false) }
        var preparedChoices by remember { mutableStateOf<List<PreparedEncounter>?>(null) }
        var askRoll by remember { mutableStateOf<Int?>(null) } // a character id, or ASK_EVERYONE
        var npcsOpen by remember { mutableStateOf(false) }
        var npcs by remember { mutableStateOf<List<Npc>?>(null) }
        var library by remember { mutableStateOf<List<com.tudorEnterprises.bagofholding.dataModels.Monster>?>(null) }
        var rollHp by remember { mutableStateOf(false) }
        var fateLater by remember { mutableStateOf(setOf<Int>()) }

        suspend fun refresh() {
            val live = http.getLiveSession(campaignId)
            if (live == null) failures++ else { failures = 0; state = live }
        }

        suspend fun loadNpcs() { npcs = GmHttp(context).getNpcs()?.filter { it.campaignId == campaignId } ?: npcs }

        /** Opens the start or add form, with the campaign's NPCs and the GM's monsters to pick from. */
        fun openMonsterForm(mode: String) {
            monsterForm = mode
            scope.launch {
                loadNpcs()
                library = GmHttp(context).getMonsters() ?: library
            }
        }

        /** Offer prepared encounters if there are any, otherwise go straight to the custom fight form. */
        fun startCombat() {
            scope.launch {
                val prepared = PrepHttp(context).getEncounters(campaignId).orEmpty()
                if (prepared.isEmpty()) openMonsterForm("start") else preparedChoices = prepared
            }
        }

        LaunchedEffect(campaignId) {
            while (true) {
                refresh()
                delay(LIVE_POLL_MS)
            }
        }

        /**
         * Runs a change against the live session and refreshes straight away. Shows any error; otherwise, if the server
         * offers an undo, shows it in a toast with an Undo button.
         */
        fun run(change: suspend (sessionId: Int) -> SessionResult) {
            val sessionId = state?.session?.id ?: return
            scope.launch {
                val result = change(sessionId)
                refresh()
                snackbar.currentSnackbarData?.dismiss()
                val undoId = result.undoEventId
                when {
                    result.error != null -> snackbar.showSnackbar(result.error)
                    undoId != null -> {
                        val choice = snackbar.showSnackbar(result.undoText ?: "Done", actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long)
                        if (choice == SnackbarResult.ActionPerformed) {
                            http.undo(sessionId, undoId).error?.let { snackbar.showSnackbar(it) }
                            refresh()
                        }
                    }
                }
            }
        }

        /** An NPC action from the NPCs sheet, then their latest details. */
        fun npcAction(npc: Npc, action: Int, sectionId: Int? = null) {
            run { http.npcAction(it, npc.id, action, sectionId) }
            scope.launch { delay(600); loadNpcs() }
        }

        val session = state?.session
        val attendees = state?.attendees.orEmpty()
        val loot = state?.loot.orEmpty()
        val encounter = state?.encounter
        val offline = failures >= 2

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
                    if (session != null) ConnectionPill(offline, Modifier.padding(end = 10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            (if (recap != null) "Session recap" else session?.campaignName ?: "Live session").uppercase(),
                            style = HeadingStyle.copy(fontSize = 18.sp)
                        )
                        MutedText(
                            when {
                                recap != null -> "Save it to the journal for the party"
                                session != null -> "Session ${session.sessionNumber}"
                                state == null -> "Connecting…"
                                else -> "No live session"
                            }
                        )
                    }
                    if (session != null) {
                        OutlinedButton(
                            onClick = { confirmEnd = true },
                            border = BorderStroke(1.dp, AppColors.Outline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Text)
                        ) { Text("End session") }
                    }
                }
                if (offline && session != null) OfflineBanner("Reconnecting…", "What you see may be out of date. Changes you make now won't reach the players until you're back online.")

                val draft = recap
                if (draft != null) {
                    LiveColumn(Modifier.fillMaxSize()) {
                        recapContent(
                            draft = draft,
                            sessionNumber = endedNumber,
                            title = recapTitle, onTitle = { recapTitle = it },
                            body = recapBody, onBody = { recapBody = it },
                            notes = recapNotes, onNotes = { recapNotes = it },
                            onSkip = { recap = null; navController.popBackStack() },
                            onSave = {
                                scope.launch {
                                    val journal = JournalHttp(context)
                                    val date = LocalDate.now().toString()
                                    val now = Instant.now().epochSecond
                                    val error = journal.createEntry(campaignId, recapTitle.trim(), recapBody, date, true, now)
                                        ?: recapNotes.takeIf { it.isNotBlank() }?.let {
                                            journal.createEntry(campaignId, "${recapTitle.trim()} · GM notes".take(255), it, date, false, now)
                                        }
                                    if (error == null) { recap = null; navController.popBackStack() } else snackbar.showSnackbar(error)
                                }
                            }
                        )
                    }
                } else if (session == null) {
                    if (state != null) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            EmptyState("This campaign has no live session. Start one from the campaign screen.")
                            SecondaryButton("Back to the campaign", onClick = { navController.popBackStack() })
                        }
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val wide = maxWidth >= 600.dp
                        val table: LazyListScope.() -> Unit = {
                            tableSection(
                                state = state,
                                onSelect = { selectedId = it.characterId },
                                onAskRoll = { askRoll = ASK_EVERYONE },
                                onCloseRoll = { run { http.closeRoll(it) } },
                                onNpcs = { npcsOpen = true; scope.launch { loadNpcs() } },
                                onLongRest = { confirmRest = true }
                            )
                        }
                        val lootList: LazyListScope.() -> Unit = {
                            lootSection(loot, attendees, state?.partyGold ?: 0,
                                onGive = { item, who -> run { http.giveItem(it, item.id, who.characterId) } },
                                onGiveAll = { item -> run { http.giveItemToAll(it, item.id) } },
                                onCoins = { gold, ids, fund -> run { http.giveCoins(it, gold, ids, fund) } })
                        }
                        // Combat, with the log underneath it so a paused fight can be picked back up.
                        val combatAndLog: LazyListScope.() -> Unit = {
                            dmCombatSection(
                                encounter = encounter,
                                rollHp = rollHp,
                                onRollHp = { rollHp = it },
                                onStart = { startCombat() },
                                onAddMonsters = { openMonsterForm("add") },
                                onSetInitiative = { c, value -> run { http.setInitiative(it, c.id, value) } },
                                onRollForMonsters = { run { http.rollForMonsters(it) } },
                                onBegin = { run { http.beginCombat(it, rollHp) } },
                                onNextTurn = { run { http.nextTurn(it) } },
                                onPreviousTurn = { run { http.previousTurn(it) } },
                                onEndCombat = { endCombatOpen = true },
                                onQuickHp = { c, d ->
                                    if (c.isMonster) run { http.adjustMonsterHp(it, c.id, d) }
                                    else c.characterId?.let { id -> run { http.adjustHp(it, id, d) } }
                                },
                                onSelect = { c -> if (c.isMonster) selectedMonsterId = c.id else selectedId = c.characterId },
                            )
                            logSection(state, onUndo = { e -> run { http.undo(it, e.id) } })
                        }
                        if (wide) {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                LiveColumn(Modifier.weight(1.1f)) { table(); lootList() }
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
                                    listOf("Table", "Combat", "Loot").forEachIndexed { i, label ->
                                        val fighting = i == 1 && encounter != null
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
                                        0 -> table()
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
                    inCombat = encounter?.isFighting == true,
                    conditionRounds = encounter?.combatants.orEmpty().firstOrNull { it.characterId == selected.characterId }?.conditionRounds,
                    onAmount = { amount = it },
                    onHp = { delta -> run { http.adjustHp(it, selected.characterId, delta) } },
                    onCondition = { condition, on, rounds -> run { http.setCondition(it, selected.characterId, condition, on, rounds) } },
                    onAskRoll = { selectedId = null; askRoll = selected.characterId },
                    onGive = { item -> run { http.giveItem(it, item.id, selected.characterId) } },
                    onOpenItem = { item ->
                        // The item screen has the reveal switches; Back returns here and the session keeps running.
                        selectedId = null
                        navController.navigate(inventoryItemRoute(item.id, UserRole.DUNGEON_MASTER.role, campaignId, selected.characterId))
                    }
                )
            }
        }

        val monster = encounter?.combatants.orEmpty().firstOrNull { it.id == selectedMonsterId && it.isMonster }
        if (monster != null && session != null) {
            ModalBottomSheet(onDismissRequest = { selectedMonsterId = null }, containerColor = AppColors.Card) {
                CombatantActions(
                    c = monster,
                    amount = amount,
                    onAmount = { amount = it },
                    onHp = { delta -> run { http.adjustMonsterHp(it, monster.id, delta) } },
                    onCondition = { condition, on, rounds -> run { http.setMonsterCondition(it, monster.id, condition, on, rounds) } },
                    onRevealName = { run { http.revealCombatantName(it, monster.id) } },
                    onRemove = { selectedMonsterId = null; run { http.removeCombatant(it, monster.id) } },
                    onDecideFate = { fateLater = fateLater - monster.id }
                )
            }
        }

        // An NPC at 0 HP: ask what happened, unless the GM chose to decide later.
        val atZero = encounter?.combatants.orEmpty().firstOrNull { LiveSessionLogic.needsFate(it) && it.id !in fateLater }
        if (atZero != null && session != null) {
            FateDialog(
                c = atZero,
                onFate = { f -> fateLater = fateLater + atZero.id; run { http.setFate(it, atZero.id, f.value) } },
                onLater = { fateLater = fateLater + atZero.id }
            )
        }

        askRoll?.let { who ->
            AskForRollSheet(
                attendees = attendees,
                preselected = who.takeIf { it != ASK_EVERYONE },
                onDismiss = { askRoll = null },
                onSend = { characterId, kind, ability, dc -> askRoll = null; tab = 0; run { http.requestRoll(it, characterId, kind, ability, dc) } }
            )
        }

        if (npcsOpen) {
            NpcsSheet(
                npcs = npcs,
                fighting = encounter != null,
                onDismiss = { npcsOpen = false },
                onIntroduce = { npcAction(it, 1) },
                onRevealName = { npcAction(it, 2) },
                onRevealSection = { n, sectionId -> npcAction(n, 3, sectionId) },
                onAddToCombat = { n ->
                    npcsOpen = false
                    tab = 1
                    val m = NewMonster(n.name, n.currentHp.coerceAtLeast(1), n.armorClass, n.initiativeBonus, 1, npcId = n.id)
                    if (encounter != null) run { http.addMonsters(it, listOf(m)) } else run { http.startEncounter(it, listOf(m)) }
                },
                onEditNpcs = { npcsOpen = false; navController.navigate(gmToolsRoute("npcs", campaignId)) }
            )
        }

        preparedChoices?.let { choices ->
            StartCombatChooser(
                encounters = choices,
                onPrepared = { e -> preparedChoices = null; tab = 1; run { http.startEncounter(it, emptyList(), e.id) } },
                onCustom = { preparedChoices = null; openMonsterForm("start") },
                onDismiss = { preparedChoices = null }
            )
        }

        monsterForm?.let { mode ->
            MonsterFormDialog(
                title = if (mode == "start") "Start combat" else "Add to combat",
                confirmLabel = if (mode == "start") "Start combat" else "Add",
                allowEmpty = mode == "start",
                npcs = npcs.orEmpty(),
                library = library.orEmpty(),
                inFight = encounter?.combatants.orEmpty().mapNotNull { it.npcId }.toSet(),
                onDismiss = { monsterForm = null },
                onConfirm = { monsters ->
                    monsterForm = null
                    if (mode == "start") { tab = 1; run { http.startEncounter(it, monsters) } }
                    else run { http.addMonsters(it, monsters) }
                }
            )
        }

        if (endCombatOpen && encounter != null) {
            EndCombatSheet(
                encounter = encounter,
                lootCount = loot.size,
                onEndToLoot = { endCombatOpen = false; tab = 2; run { http.endCombat(it) } },
                onEnd = { endCombatOpen = false; tab = 0; run { http.endCombat(it) } },
                onDismiss = { endCombatOpen = false }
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
                            if (result != null) {
                                endedNumber = session.sessionNumber
                                recapTitle = result.recapTitle.orEmpty()
                                recapBody = result.recapBody.orEmpty()
                                recapNotes = ""
                                recap = result
                            } else snackbar.showSnackbar(error ?: "Couldn't end the session")
                            refresh()
                        }
                    }) { Text("End session") }
                },
                dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Keep playing") } }
            )
        }
    }
}

/** "LIVE" while connected, "OFFLINE" after the app has missed two refreshes in a row. */
@Composable
internal fun ConnectionPill(offline: Boolean, modifier: Modifier = Modifier) {
    if (offline) com.tudorEnterprises.bagofholding.ui.components.Tag("Offline", com.tudorEnterprises.bagofholding.ui.components.TagStyle.Muted, modifier)
    else LivePill(modifier)
}

/** A strip under the header while the app can't reach the server. */
@Composable
internal fun OfflineBanner(title: String, text: String) {
    Column(Modifier.fillMaxWidth().background(AppColors.Danger).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, color = AppColors.OnDanger, fontWeight = FontWeight.SemiBold)
        Text(text, color = AppColors.DangerText, fontSize = 13.sp)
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

/** The table: any open roll, the party, and the GM's table actions. */
@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.tableSection(
    state: LiveSessionState?,
    onSelect: (Attendee) -> Unit,
    onAskRoll: () -> Unit,
    onCloseRoll: () -> Unit,
    onNpcs: () -> Unit,
    onLongRest: () -> Unit,
) {
    state?.rollRequest?.let { r -> item { RollResultsCard(r, onDone = onCloseRoll) } }
    sectionTitle("Party")
    item { MutedText("Tap a character for damage, healing, conditions and items.") }
    items(state?.attendees.orEmpty(), key = { "pc" + it.characterId }) { AttendeeCard(it, onClick = { onSelect(it) }) }
    item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            SecondaryButton("Ask for a roll", onClick = onAskRoll)
            SecondaryButton("NPCs", onClick = onNpcs)
            SecondaryButton("Long rest", onClick = onLongRest)
        }
    }
}

private fun LazyListScope.lootSection(
    loot: List<SessionItem>,
    attendees: List<Attendee>,
    partyGold: Int,
    onGive: (SessionItem, Attendee) -> Unit,
    onGiveAll: (SessionItem) -> Unit,
    onCoins: (Int, List<Int>, Boolean) -> Unit,
) {
    sectionTitle("Loot")
    item { CoinsCard(attendees, partyGold, onCoins) }
    if (loot.isEmpty()) {
        item { EmptyState("No unassigned items. Create items from the campaign's inventory.") }
    }
    items(loot, key = { "loot" + it.id }) { item -> LootRow(item, attendees, onGive, onGiveAll) }
    if (loot.isNotEmpty()) {
        item { MutedText("Give to everyone hands each player at the table their own copy. Players see new items on their phone straight away, and they go in tonight's recap.") }
    }
}

@Composable
private fun LootRow(item: SessionItem, attendees: List<Attendee>, onGive: (SessionItem, Attendee) -> Unit, onGiveAll: (SessionItem) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    AppCard(Modifier.fillMaxWidth()) {
        Text(item.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        MutedText(listOf(LiveSessionLogic.lootLabel(item.itemType, item.sectionCount), LiveSessionLogic.itemBadge(item)).filter { it.isNotBlank() }.joinToString(" · "))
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

private fun LazyListScope.logSection(state: LiveSessionState?, onUndo: (com.tudorEnterprises.bagofholding.dataModels.SessionLogEntry) -> Unit) {
    sectionTitle("Session log · newest first")
    item { MutedText("Combat and session events. Only you see this.") }
    val events = state?.events.orEmpty()
    if (events.isEmpty()) item { EmptyState("Nothing yet.") }
    items(events, key = { "ev" + it.id }) { e ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            val tag = LiveSessionLogic.roundTag(e.round)
            if (tag.isNotEmpty()) Text(tag, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Gold, modifier = Modifier.width(48.dp).padding(top = 2.dp))
            BodyText(e.text, Modifier.weight(1f))
            if (e.canUndo) TextButton(onClick = { onUndo(e) }) { Text("Undo", color = AppColors.GoldLight) }
        }
    }
    item { Box(Modifier.padding(bottom = 16.dp)) }
}

/** Quick actions for one character: damage/heal, conditions (timed in a fight), asking them to roll, and items. */
@Composable
internal fun AttendeeActions(
    attendee: Attendee,
    loot: List<SessionItem>,
    amount: Int,
    inCombat: Boolean,
    conditionRounds: Map<String, Int>?,
    onAmount: (Int) -> Unit,
    onHp: (Int) -> Unit,
    onCondition: (String, Boolean, Int) -> Unit,
    onAskRoll: () -> Unit,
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
                if (attendee.isDown) {
                    Text("Down · rolling death saves", color = AppColors.Warning, fontWeight = FontWeight.SemiBold)
                    MutedText(LiveSessionLogic.savesText(attendee.deathSuccesses, attendee.deathFailures) + " · Any healing brings them back up.")
                }
                if (!attendee.online) MutedText("Offline · their phone catches up when it's back")
            }
        }
        item { AmountPad(amount, onAmount, onHp) }
        item { ConditionPicker(attendee.conditions, conditionRounds, inCombat, onCondition) }
        item { SecondaryButton("Ask ${attendee.name} for a roll", onClick = onAskRoll) }
        item { SectionHeader("Items they hold") }
        val held = attendee.items.orEmpty()
        if (held.isEmpty()) item { EmptyState("Nothing yet. Give items from the Loot tab.") }
        items(held, key = { "held" + it.id }) { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BodyText(item.name)
                    MutedText(listOf(LiveSessionLogic.heldItemLabel(item.itemType, item.sectionCount), LiveSessionLogic.itemBadge(item)).filter { it.isNotBlank() }.joinToString(" · "))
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
