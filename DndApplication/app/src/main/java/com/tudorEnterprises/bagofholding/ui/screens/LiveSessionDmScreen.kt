package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.runtime.produceState
import androidx.compose.material3.Snackbar
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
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
        var tab by remember { mutableStateOf(GmTab.Table) }
        var hpTarget by remember { mutableStateOf<HpTarget?>(null) }
        var conditionTarget by remember { mutableStateOf<HpTarget?>(null) }
        var logOpen by remember { mutableStateOf(false) }
        var confirmEnd by remember { mutableStateOf(false) }
        var confirmRest by remember { mutableStateOf(false) }
        var recap by remember { mutableStateOf<EndSessionResponse?>(null) }
        var recapTitle by remember { mutableStateOf("") }
        var recapBody by remember { mutableStateOf("") }
        var recapNotes by remember { mutableStateOf("") }
        var endedNumber by remember { mutableStateOf<Int?>(null) }
        var selectedCombatantId by remember { mutableStateOf<Int?>(null) }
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
        val fighting = encounter?.isFighting == true
        val selected = attendees.firstOrNull { it.characterId == selectedId } ?: attendees.firstOrNull()
        val combatants = encounter?.combatants.orEmpty()
        val selectedCombatant = combatants.firstOrNull { it.id == selectedCombatantId }
            ?: combatants.firstOrNull { it.id == encounter?.currentCombatantId } ?: combatants.firstOrNull()

        // The header's clock ticks over each minute between refreshes.
        val now by produceState(System.currentTimeMillis()) {
            while (true) { delay(15_000); value = System.currentTimeMillis() }
        }

        Scaffold(
            containerColor = AppColors.Background,
            snackbarHost = {
                SnackbarHost(snackbar) { data ->
                    // The canvas's light toast, with Undo in dark red.
                    Snackbar(data, containerColor = AppColors.Parchment, contentColor = AppColors.Background, actionColor = AppColors.InkRed, dismissActionContentColor = AppColors.InkMuted)
                }
            },
            bottomBar = {
                if (session != null && recap == null) {
                    GmSessionBar(tab, fighting = encounter != null) { t ->
                        if (t == GmTab.Tools) navController.navigate(gmToolsRoute("items", campaignId)) else tab = t
                    }
                }
            }
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                val draft = recap
                if (draft != null) {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                        GmSessionHeader("Session recap", "Save it to the journal for the party", dot = null)
                    }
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
                                    val nowSeconds = Instant.now().epochSecond
                                    val error = journal.createEntry(campaignId, recapTitle.trim(), recapBody, date, true, nowSeconds)
                                        ?: recapNotes.takeIf { it.isNotBlank() }?.let {
                                            journal.createEntry(campaignId, "${recapTitle.trim()} · GM notes".take(255), it, date, false, nowSeconds)
                                        }
                                    if (error == null) { recap = null; navController.popBackStack() } else snackbar.showSnackbar(error)
                                }
                            }
                        )
                    }
                } else if (session == null) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GmSessionHeader("Live session", if (state == null) "Connecting…" else "No live session", dot = null)
                        if (state != null) {
                            EmptyState("This campaign has no live session. Start one from the campaign screen.")
                            SecondaryButton("Back to the campaign", onClick = { navController.popBackStack() })
                        }
                    }
                } else {
                    val tablePane: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier) {
                            Column(
                                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val clock = LiveSessionLogic.clockText(session.startedTime, now)
                                GmSessionHeader(
                                    "Session ${session.sessionNumber}",
                                    LiveSessionLogic.sessionStatusText(clock, attendees.count { it.online }, attendees.size, offline),
                                    dot = if (offline) AppColors.GoldLight else AppColors.LiveBright,
                                ) {
                                    OutlineAction("End session", { confirmEnd = true }, color = AppColors.Warning, border = AppColors.Outline)
                                }
                                if (offline) GmOfflineNote()
                                PartyGrid(attendees, selected?.characterId) { selectedId = it.characterId }
                                TableActions(
                                    onLog = { logOpen = true },
                                    onRest = { confirmRest = true },
                                    onNpcs = { npcsOpen = true; scope.launch { loadNpcs() } },
                                )
                                if (selected != null) {
                                    SelectedCharacterPanel(
                                        a = selected,
                                        roll = state?.rollRequest,
                                        onOpenSheet = { navController.navigate(characterSheetRoute(selected.characterId, selected.name, canEdit = false)) },
                                        onDamage = { hpTarget = HpTarget(characterId = selected.characterId, heal = false) },
                                        onHeal = { hpTarget = HpTarget(characterId = selected.characterId, heal = true) },
                                        onCondition = { conditionTarget = HpTarget(characterId = selected.characterId) },
                                        onAskRoll = { askRoll = selected.characterId },
                                        onCloseRoll = { run { http.closeRoll(it) } },
                                        onOpenItem = { item ->
                                            // The item screen has the reveal switches; Back returns here and the session keeps running.
                                            navController.navigate(inventoryItemRoute(item.id, UserRole.DUNGEON_MASTER.role, campaignId, selected.characterId))
                                        },
                                    )
                                } else {
                                    EmptyState("Nobody at the table yet.")
                                }
                            }
                            Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp)) {
                                when {
                                    encounter == null -> GoldAction("Start combat", { startCombat() }, icon = CanvasIcons.Sword)
                                    else -> GoldAction(
                                        if (encounter.isRolling) "Back to initiative" else "Back to combat · round ${encounter.round}",
                                        { tab = GmTab.Combat }, icon = CanvasIcons.Sword
                                    )
                                }
                            }
                        }
                    }
                    val combatPane: @Composable (Modifier) -> Unit = { modifier ->
                        val fight = encounter
                        if (fight != null && fight.isFighting) {
                            Column(modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                GmSessionHeader("Combat · Round ${fight.round}", session.campaignName.orEmpty(), dot = null) {
                                    CombatHeaderActions(onAdd = { openMonsterForm("add") }, onEnd = { endCombatOpen = true })
                                }
                                if (offline) GmOfflineNote()
                                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 262.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(combatants, key = { "c" + it.id }) { c ->
                                        CombatRow(c, isTurn = c.id == fight.currentCombatantId, isSelected = c.id == selectedCombatant?.id) { selectedCombatantId = c.id }
                                    }
                                }
                                if (selectedCombatant != null) {
                                    CombatantPanel(
                                        c = selectedCombatant,
                                        onHp = { hpTarget = HpTarget(characterId = selectedCombatant.characterId.takeIf { !selectedCombatant.isMonster }, combatantId = selectedCombatant.id, heal = null) },
                                        onCondition = { conditionTarget = HpTarget(characterId = selectedCombatant.characterId.takeIf { !selectedCombatant.isMonster }, combatantId = selectedCombatant.id) },
                                        onRemove = { selectedCombatantId = null; run { http.removeCombatant(it, selectedCombatant.id) } },
                                        onRevealName = { run { http.revealCombatantName(it, selectedCombatant.id) } },
                                        onDecideFate = { fateLater = fateLater - selectedCombatant.id },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else Spacer(Modifier.weight(1f))
                                TurnBar(onPrevious = { run { http.previousTurn(it) } }, onNext = { run { http.nextTurn(it) } })
                            }
                        } else {
                            // No fight yet, or rolling initiative.
                            Column(modifier) {
                                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
                                    GmSessionHeader(
                                        if (fight == null) "Combat" else "Roll initiative",
                                        if (fight == null) "No fight under way" else "${session.campaignName.orEmpty()} · players roll on their phones",
                                        dot = null
                                    )
                                }
                                LiveColumn(Modifier.weight(1f)) {
                                    dmCombatSection(
                                        encounter = fight,
                                        rollHp = rollHp,
                                        onRollHp = { rollHp = it },
                                        onStart = { startCombat() },
                                        onAddMonsters = { openMonsterForm("add") },
                                        onSetInitiative = { c, value -> run { http.setInitiative(it, c.id, value) } },
                                        onRollForMonsters = { run { http.rollForMonsters(it) } },
                                        onBegin = { run { http.beginCombat(it, rollHp) } },
                                        onSelect = { c -> selectedCombatantId = c.id },
                                    )
                                }
                            }
                        }
                    }
                    val lootPane: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier) {
                            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                                GmSessionHeader("Loot", "Give items and coins to the party", dot = null)
                            }
                            LiveColumn(Modifier.weight(1f)) {
                                lootSection(loot, attendees, state?.partyGold ?: 0,
                                    onGive = { item, who -> run { http.giveItem(it, item.id, who.characterId) } },
                                    onGiveAll = { item -> run { http.giveItemToAll(it, item.id) } },
                                    onCoins = { gold, ids, fund -> run { http.giveCoins(it, gold, ids, fund) } })
                            }
                        }
                    }
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        if (maxWidth >= 600.dp) {
                            // Tablet: the table (or loot) beside the fight.
                            Row(Modifier.fillMaxSize()) {
                                if (tab == GmTab.Loot) lootPane(Modifier.weight(1f).fillMaxHeight()) else tablePane(Modifier.weight(1f).fillMaxHeight())
                                Box(Modifier.width(1.dp).fillMaxHeight().background(AppColors.Border))
                                combatPane(Modifier.weight(1f).fillMaxHeight())
                            }
                        } else when (tab) {
                            GmTab.Combat -> combatPane(Modifier.fillMaxSize())
                            GmTab.Loot -> lootPane(Modifier.fillMaxSize())
                            else -> tablePane(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        hpTarget?.let { t ->
            val who = attendees.firstOrNull { it.characterId == t.characterId }
            val c = combatants.firstOrNull { it.id == t.combatantId }
            val name = who?.name ?: c?.let { it.realName ?: it.name }
            if (name != null && session != null) {
                HpSheet(
                    name = name,
                    current = who?.currentHp ?: c?.hp ?: 0,
                    max = who?.maxHp ?: c?.maxHp ?: 0,
                    heal = t.heal,
                    onApply = { delta ->
                        hpTarget = null
                        when {
                            t.characterId != null -> run { http.adjustHp(it, t.characterId, delta) }
                            c != null -> run { http.adjustMonsterHp(it, c.id, delta) }
                        }
                    },
                    onDismiss = { hpTarget = null },
                )
            } else hpTarget = null
        }

        conditionTarget?.let { t ->
            val who = attendees.firstOrNull { it.characterId == t.characterId }
            val c = combatants.firstOrNull { it.id == t.combatantId } ?: combatants.firstOrNull { t.characterId != null && it.characterId == t.characterId }
            val name = who?.name ?: c?.let { it.realName ?: it.name }
            if (name != null && session != null) {
                ConditionsSheet(
                    name = name,
                    conditions = who?.conditions ?: c?.conditions,
                    rounds = c?.conditionRounds,
                    inCombat = fighting,
                    onCondition = { condition, on, rounds ->
                        if (t.characterId != null) run { http.setCondition(it, t.characterId, condition, on, rounds) }
                        else if (c != null) run { http.setMonsterCondition(it, c.id, condition, on, rounds) }
                    },
                    onDismiss = { conditionTarget = null },
                )
            } else conditionTarget = null
        }

        if (logOpen && session != null) {
            SessionLogSheet(state?.events.orEmpty(), onUndo = { e -> run { http.undo(it, e.id) } }, onDismiss = { logOpen = false })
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
                onSend = { characterId, kind, ability, dc -> askRoll = null; tab = GmTab.Table; run { http.requestRoll(it, characterId, kind, ability, dc) } }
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
                    tab = GmTab.Combat
                    val m = NewMonster(n.name, n.currentHp.coerceAtLeast(1), n.armorClass, n.initiativeBonus, 1, npcId = n.id)
                    if (encounter != null) run { http.addMonsters(it, listOf(m)) } else run { http.startEncounter(it, listOf(m)) }
                },
                onEditNpcs = { npcsOpen = false; navController.navigate(gmToolsRoute("npcs", campaignId)) }
            )
        }

        preparedChoices?.let { choices ->
            StartCombatChooser(
                encounters = choices,
                onPrepared = { e -> preparedChoices = null; tab = GmTab.Combat; run { http.startEncounter(it, emptyList(), e.id) } },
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
                    if (mode == "start") { tab = GmTab.Combat; run { http.startEncounter(it, monsters) } }
                    else run { http.addMonsters(it, monsters) }
                }
            )
        }

        if (endCombatOpen && encounter != null) {
            EndCombatSheet(
                encounter = encounter,
                lootCount = loot.size,
                onEndToLoot = { endCombatOpen = false; tab = GmTab.Loot; run { http.endCombat(it) } },
                onEnd = { endCombatOpen = false; tab = GmTab.Table; run { http.endCombat(it) } },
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

/** Who an HP or conditions sheet is for: a character at the table, a combatant in the fight, or both. [heal] null asks. */
internal data class HpTarget(val characterId: Int? = null, val combatantId: Int? = null, val heal: Boolean? = null)

/** The canvas's reconnecting note, inside the page rather than a strip across it. */
@Composable
internal fun GmOfflineNote() {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(AppColors.GoldDim).border(1.dp, AppColors.GoldLight, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text("Reconnecting…", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        Text("Keep going. Changes you make here are saved and reach the players when you're back online.", fontSize = 13.sp, color = AppColors.Muted)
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
