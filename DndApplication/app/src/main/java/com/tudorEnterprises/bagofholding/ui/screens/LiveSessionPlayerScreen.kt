package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.inventoryItemRoute
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.networking.LiveUpdates
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.objects.SheetLogic
import com.tudorEnterprises.bagofholding.networking.SessionResult
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.TableStatus
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.FormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.navigation.PlayerBottomNav
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import java.time.Instant
import kotlinx.coroutines.launch

/**
 * A player's view of a live session: rolls the GM asks for, death saves at 0 HP, their HP with quick buttons, their
 * conditions, the rest of the party, their items (to use or give away), and pop-ups for things the GM reveals or
 * hands over. Refreshes every 2 seconds. Outside a session (the Table tab is always on the player bar, #241) it says so.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveSessionPlayerScreen(navController: NavController, campaignId: Int, characterId: Int) {
    val context = LocalContext.current
    val http = remember { SessionHttp(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    DndApplicationTheme {
        var state by remember { mutableStateOf<LiveSessionState?>(null) }
        var failures by remember { mutableIntStateOf(0) }
        var dismissed by remember { mutableStateOf(setOf<Int>()) }
        var seenRoll by remember { mutableStateOf<Int?>(null) }
        var lastDeathSave by remember { mutableStateOf<Int?>(null) }
        var using by remember { mutableStateOf<SessionItem?>(null) }
        var giving by remember { mutableStateOf<SessionItem?>(null) }
        var spendingHitDice by remember { mutableStateOf(false) }

        suspend fun refresh() {
            val live = http.getLiveSession(campaignId)
            if (live == null) failures++ else {
                failures = 0
                state = live
                PlayerContext.tableSeen(TableStatus(live.session != null, live.session != null && live.encounter != null))
            }
        }

        // Fetches now, then whenever the server says this campaign changed (#138), polling slowly as a safety net
        // (or every LIVE_POLL_MS, as before, while real-time updates can't connect).
        LaunchedEffect(campaignId) { LiveUpdates.keepFresh(context, campaignId) { refresh() } }

        fun run(change: suspend (sessionId: Int) -> SessionResult) {
            val sessionId = state?.session?.id ?: return
            scope.launch {
                change(sessionId).error?.let { snackbar.showSnackbar(it) }
                refresh()
            }
        }

        val session = state?.session
        val me = state?.attendees?.firstOrNull { it.characterId == characterId }
        val others = state?.attendees.orEmpty().filter { it.characterId != characterId }
        val offline = failures >= 2
        val myCombatant = state?.encounter?.combatants.orEmpty().firstOrNull { it.characterId == characterId }

        Scaffold(
            contentWindowInsets = ScreenInsets,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = { PlayerBottomNav(navController, PlayerTab.Table, characterId = characterId, watchTable = false) }
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
                    PlayerPageHeader(
                        title = "Live session",
                        subtitle = listOfNotNull(session?.campaignName?.takeIf { it.isNotBlank() }, session?.let { "Session ${it.sessionNumber}" }).joinToString(" · "),
                        live = session != null,
                        offline = offline,
                        onBack = { navController.navigateUp() },
                    )
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (offline && session != null) {
                        item { ReconnectingNote("What you see may be out of date. Changes you make won't reach the GM until you're back online.") }
                    }
                    when {
                        state == null -> item { MutedText("Connecting…", Modifier.padding(top = 16.dp)) }
                        session == null -> item {
                            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ScreenHeader("No live session right now")
                                EmptyState("When the GM starts a session, it shows up here. If they have just ended one, the recap is in the campaign journal.")
                                PlayerContext.seat?.takeIf { it.characterId == characterId }?.let { seat ->
                                    OutlineAction("Open the journal", {
                                        navController.navigate(campaignJournalRoute(campaignId, seat.campaignName.orEmpty())) {
                                            popUpTo(Screen.PlayerLanding.route)
                                        }
                                    }, color = AppColors.GoldLight, border = AppColors.Gold, fontSize = 15)
                                    OutlineAction("Back to the sheet", {
                                        navController.navigate(characterSheetRoute(characterId, seat.characterName, canEdit = true)) {
                                            popUpTo(Screen.PlayerLanding.route)
                                        }
                                    }, fontSize = 15)
                                } ?: SecondaryButton("Back", onClick = { navController.popBackStack() })
                            }
                        }
                        me == null -> item {
                            EmptyState("Your character isn't at the table for this session. Ask the GM to add them next time.", Modifier.padding(top = 16.dp))
                        }
                        else -> {
                            val request = state?.rollRequest
                            val mine = request?.results.orEmpty().firstOrNull { it.characterId == characterId }
                            if (request != null && mine != null && seenRoll != request.id) {
                                item {
                                    RollRequestCard(
                                        request, mine,
                                        onSend = { total -> run { http.sendRoll(it, request.id, characterId, total) } },
                                        onOk = { seenRoll = request.id }
                                    )
                                }
                            }
                            if (me.isDown) {
                                item {
                                    DeathSaveCard(me, lastDeathSave) { roll ->
                                        lastDeathSave = roll
                                        run { http.deathSave(it, characterId, roll) }
                                    }
                                }
                            }
                            item {
                                MyCharacterCard(
                                    me,
                                    conditionRounds = myCombatant?.conditionRounds.orEmpty(),
                                    onHp = { delta -> run { http.adjustHp(it, characterId, delta) } },
                                    onCondition = { c, on -> run { http.setCondition(it, characterId, c, on) } },
                                )
                            }
                            if (session.shortRest) {
                                item { ShortRestPromptCard(me) { spendingHitDice = true } }
                            }
                            val slots = SheetLogic.slotRows(me.spellSlots, me.spellSlotsUsed)
                            if (slots.isNotEmpty()) {
                                item {
                                    SpellSlotsCard(slots) { level, used ->
                                        scope.launch {
                                            CharacterHttp(context).setSpellSlotsUsed(characterId, level, used)?.let { snackbar.showSnackbar(it) }
                                            refresh()
                                        }
                                    }
                                }
                            }
                            if (others.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LiveLabel("The party")
                                        others.forEach { PartyRow(it) }
                                    }
                                }
                            }
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LiveLabel("Your items")
                                    val items = me.items.orEmpty()
                                    if (items.isEmpty()) MutedText("Nothing yet. Items the GM gives you show up here.")
                                    items.forEach { item ->
                                        HeldItemRow(
                                            item = item,
                                            canGive = others.isNotEmpty(),
                                            onOpen = { navController.navigate(inventoryItemRoute(item.id, UserRole.PLAYER.role, campaignId, characterId)) },
                                            onUse = { using = item },
                                            onGive = { giving = item }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val restingMe = me
        if (spendingHitDice && restingMe != null && session?.shortRest == true) {
            ShortRestSheet(
                sheet = SheetLogic.restSheet(restingMe),
                onDismiss = { spendingHitDice = false },
                onRest = { dice, rolled -> spendingHitDice = false; run { http.spendHitDice(it, characterId, dice, rolled) } },
            )
        }

        using?.let { item ->
            UseItemSheet(item, onDismiss = { using = null }, onUse = { amount -> using = null; run { http.useItem(it, characterId, item.id, amount) } })
        }

        giving?.let { item ->
            GiveItemSheet(item, others, onDismiss = { giving = null }, onGive = { to ->
                giving = null
                scope.launch {
                    InventoryHttp(context).giveItemToCharacter(item.id, to.characterId, Instant.now().epochSecond)?.let { snackbar.showSnackbar(it) }
                    refresh()
                }
            })
        }

        // One pop-up at a time, e.g. "Item received · You received: Amulet of Whispers".
        val notice = state?.notices.orEmpty().firstOrNull { it.id !in dismissed }
        if (notice != null && session != null) {
            Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
                NoticeCard(LiveSessionLogic.noticeLabel(notice.kind), notice.title, notice.body.orEmpty()) {
                    dismissed = dismissed + notice.id
                    run { http.markNoticesSeen(it, listOf(notice.id)) }
                }
            }
        }
    }
}

/** Using an item: a healing item rolls (or takes) the HP it heals; anything else just spends a charge or one of them. */
@Composable
private fun UseItemSheet(item: SessionItem, onDismiss: () -> Unit, onUse: (Int) -> Unit) {
    val heals = item.useEffect == 1
    val dice = LiveSessionLogic.parseDice(item.useRoll)
    var text by remember { mutableStateOf("") }
    val amount = text.toIntOrNull() ?: 0
    FormSheet(
        title = "Use ${item.name}",
        onDismiss = onDismiss,
        confirmText = if (heals) "Heal $amount HP" else "Use it",
        confirmEnabled = !heals || amount in 1..999,
        onConfirm = { onUse(if (heals) amount else 0) },
    ) {
        BodyText(LiveSessionLogic.useNote(item))
        if (heals) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(3) },
                    label = { Text("HP healed") },
                    singleLine = true,
                    colors = appFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(130.dp)
                )
                if (dice != null && dice.count > 0) {
                    TextButton(onClick = { text = LiveSessionLogic.roll(dice).toString() }) { Text("Roll $dice", color = AppColors.GoldLight) }
                }
            }
        }
    }
}

/** Handing an item to someone else at the table. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GiveItemSheet(item: SessionItem, others: List<Attendee>, onDismiss: () -> Unit, onGive: (Attendee) -> Unit) {
    var to by remember { mutableStateOf<Attendee?>(null) }
    FormSheet(
        title = "Give ${item.name}",
        onDismiss = onDismiss,
        confirmText = to?.let { "Give to ${it.name}" } ?: "Give",
        confirmEnabled = to != null,
        onConfirm = { to?.let(onGive) },
    ) {
        BodyText("They get it straight away, along with any secrets you know about it.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            others.forEach { a -> AppChip(a.name, selected = to?.characterId == a.characterId, onClick = { to = a }) }
        }
    }
}
