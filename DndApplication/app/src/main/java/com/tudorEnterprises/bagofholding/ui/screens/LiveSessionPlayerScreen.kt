package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.LIVE_POLL_MS
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.inventoryItemRoute
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.dataModels.RollRequestState
import com.tudorEnterprises.bagofholding.dataModels.RollResultState
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.networking.SessionResult
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.TableStatus
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.FormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.components.goldButtonColors
import com.tudorEnterprises.bagofholding.ui.navigation.PlayerBottomNav
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import java.time.Instant
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A player's view of a live session: rolls the GM asks for, death saves at 0 HP, their HP with quick buttons, their
 * conditions, the rest of the party, their items (to use or give away), and pop-ups for things the GM reveals or
 * hands over. Refreshes every 2 seconds.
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

        suspend fun refresh() {
            val live = http.getLiveSession(campaignId)
            if (live == null) failures++ else {
                failures = 0
                state = live
                PlayerContext.tableSeen(TableStatus(live.session != null, live.session != null && live.encounter != null))
            }
        }

        LaunchedEffect(campaignId) {
            while (true) {
                refresh()
                delay(LIVE_POLL_MS)
            }
        }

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
                if (offline && session != null) OfflineBanner("Reconnecting…", "What you see may be out of date. Changes you make won't reach the GM until you're back online.")
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        state == null -> item { MutedText("Connecting…", Modifier.padding(top = 16.dp)) }
                        session == null -> item {
                            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ScreenHeader("No live session right now")
                                EmptyState("If the GM has just ended the session, the recap is in the campaign journal.")
                                PlayerContext.seat?.takeIf { it.characterId == characterId }?.let { seat ->
                                    OutlineAction("Open the journal", {
                                        navController.navigate(campaignJournalRoute(campaignId, seat.campaignName.orEmpty())) {
                                            popUpTo(Screen.Character.route + "/{characterId}")
                                        }
                                    }, color = AppColors.GoldLight, border = AppColors.Gold, fontSize = 15)
                                    OutlineAction("Back to the sheet", {
                                        navController.navigate(characterSheetRoute(characterId, seat.characterName, canEdit = true)) {
                                            popUpTo(Screen.Character.route + "/{characterId}")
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
                                Column(Modifier.padding(top = 8.dp)) {
                                    Text(me.name.uppercase(), style = HeadingStyle.copy(fontSize = 22.sp))
                                    MutedText("Lvl ${me.level} ${me.className.orEmpty()} · AC ${me.armorClass}")
                                }
                            }
                            item {
                                AppCard(Modifier.fillMaxWidth()) {
                                    Text("HIT POINTS", style = HeadingStyle.copy(fontSize = 13.sp, color = AppColors.Muted), modifier = Modifier.align(Alignment.CenterHorizontally))
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                        HpStepButton("−", "Lose 1 HP") { run { http.adjustHp(it, characterId, -1) } }
                                        Text(
                                            "${me.currentHp} / ${me.maxHp}",
                                            style = HeadingStyle.copy(fontSize = 34.sp, color = hpColor(me.currentHp, me.maxHp)),
                                            modifier = Modifier.padding(horizontal = 20.dp)
                                        )
                                        HpStepButton("+", "Gain 1 HP") { run { http.adjustHp(it, characterId, 1) } }
                                    }
                                    HpBar(me.currentHp, me.maxHp, Modifier.padding(top = 6.dp))
                                    if (me.tempHp > 0) MutedText("+${me.tempHp} temporary", Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
                                }
                            }
                            item {
                                Column {
                                    SectionHeader("Conditions")
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val current = me.conditions.orEmpty()
                                        val rounds = myCombatant?.conditionRounds.orEmpty()
                                        STANDARD_CONDITIONS.forEach { c ->
                                            val on = current.any { it.equals(c, ignoreCase = true) }
                                            val left = rounds.entries.firstOrNull { it.key.equals(c, ignoreCase = true) }?.value ?: 0
                                            AppChip(label = if (on && left > 0) "$c ($left)" else c, selected = on, onClick = { run { http.setCondition(it, characterId, c, !on) } })
                                        }
                                    }
                                }
                            }
                            if (others.isNotEmpty()) {
                                item { SectionHeader("The party") }
                                items(others, key = { "pc" + it.characterId }) { AttendeeCard(it, onClick = null) }
                            }
                            item { SectionHeader("Your items") }
                            val items = me.items.orEmpty()
                            if (items.isEmpty()) item { EmptyState("Nothing yet.") }
                            items(items, key = { "item" + it.id }) { item ->
                                HeldItemRow(
                                    item = item,
                                    canGive = others.isNotEmpty(),
                                    onOpen = { navController.navigate(inventoryItemRoute(item.id, UserRole.PLAYER.role, campaignId, characterId)) },
                                    onUse = { using = item },
                                    onGive = { giving = item }
                                )
                            }
                            item { Box(Modifier.padding(bottom = 16.dp)) }
                        }
                    }
                }
            }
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
            AlertDialog(
                onDismissRequest = {},
                containerColor = AppColors.Card,
                title = {
                    Column {
                        Text(LiveSessionLogic.noticeLabel(notice.kind).uppercase(), color = AppColors.GoldLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(notice.title, style = HeadingStyle.copy(fontSize = 20.sp))
                    }
                },
                text = { Text(notice.body.orEmpty(), color = AppColors.Text) },
                confirmButton = {
                    Button(colors = goldButtonColors(), onClick = {
                        dismissed = dismissed + notice.id
                        run { http.markNoticesSeen(it, listOf(notice.id)) }
                    }) { Text("Got it") }
                }
            )
        }
    }
}

/** A d20 box: type what real dice showed, or roll here; [bonus] is added when rolling here. */
@Composable
private fun RollBox(bonus: Int, sendLabel: String, onSend: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    var d20 by remember { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() || it == '-' }.take(3); d20 = null },
                label = { Text("Your total") },
                singleLine = true,
                colors = appFieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(120.dp)
            )
            TextButton(onClick = { val r = Random.nextInt(1, 21); d20 = r; text = (r + bonus).toString() }) {
                Text("Roll d20" + if (bonus != 0) LiveSessionLogic.signed(bonus).replace(" ", "") else "", color = AppColors.GoldLight)
            }
        }
        d20?.let { MutedText("The d20 came up $it.") }
        Button(onClick = { text.toIntOrNull()?.let(onSend) }, enabled = text.toIntOrNull() != null, colors = goldButtonColors()) { Text(sendLabel) }
    }
}

/** The GM asked this character for a roll. The player never sees the DC. */
@Composable
private fun RollRequestCard(request: RollRequestState, mine: RollResultState, onSend: (Int) -> Unit, onOk: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), selected = true) {
        Text("THE GM ASKS FOR A ROLL", color = AppColors.GoldLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(LiveSessionLogic.rollName(request.kind, request.ability), style = HeadingStyle.copy(fontSize = 20.sp))
        val total = mine.total
        if (total == null) {
            val what = LiveSessionLogic.abilityName(request.ability) + if (request.kind == 2) " save" else ""
            BodyText("d20 + your $what (${LiveSessionLogic.signed(mine.bonus).replace(" ", "")}). Use real dice or roll here.")
            // A fresh box for each request, so last time's total isn't left in it.
            androidx.compose.runtime.key(request.id) { RollBox(mine.bonus, "Send", onSend) }
        } else {
            BodyText("You sent $total. The GM has it.")
            TextButton(onClick = onOk) { Text("OK", color = AppColors.GoldLight) }
        }
    }
}

/** At 0 HP: death saves until they're stable, dead, or healed. */
@Composable
private fun DeathSaveCard(me: Attendee, lastRoll: Int?, onRoll: (Int) -> Unit) {
    val down = LiveSessionLogic.downState(me.deathSuccesses, me.deathFailures)
    AppCard(Modifier.fillMaxWidth(), selected = down == LiveSessionLogic.DownState.DYING) {
        Text(
            when (down) {
                LiveSessionLogic.DownState.DEAD -> "You have died"
                LiveSessionLogic.DownState.STABLE -> "Stable"
                LiveSessionLogic.DownState.DYING -> "You're down"
            }.uppercase(),
            style = HeadingStyle.copy(fontSize = 20.sp, color = AppColors.Warning)
        )
        BodyText(
            when (down) {
                LiveSessionLogic.DownState.DEAD -> "Talk to your GM about what happens next."
                LiveSessionLogic.DownState.STABLE -> "You're stable at 0 HP. Any healing brings you back up."
                LiveSessionLogic.DownState.DYING -> "Roll a death save on your turn: 10 or higher is a success. Any healing brings you back up."
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            SaveTally("Successes", me.deathSuccesses, AppColors.Healthy)
            SaveTally("Failures", me.deathFailures, AppColors.Warning)
        }
        lastRoll?.let { MutedText(LiveSessionLogic.deathSaveText(it)) }
        if (down == LiveSessionLogic.DownState.DYING) {
            var text by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(2) },
                    label = { Text("Your d20") },
                    singleLine = true,
                    colors = appFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(110.dp)
                )
                TextButton(onClick = { text.toIntOrNull()?.takeIf { it in 1..20 }?.let { onRoll(it); text = "" } }, enabled = text.toIntOrNull() in 1..20) { Text("Send", color = AppColors.GoldLight) }
            }
            Button(onClick = { onRoll(Random.nextInt(1, 21)) }, colors = goldButtonColors()) { Text("Roll death save") }
        }
    }
}

@Composable
private fun SaveTally(label: String, count: Int, colour: androidx.compose.ui.graphics.Color) {
    Column {
        MutedText(label)
        Text((1..3).joinToString(" ") { if (it <= count) "●" else "○" }, color = colour, fontSize = 18.sp)
    }
}

/** One of the player's items: tap to open it; Use when it has charges or is a consumable; Give to someone at the table. */
@Composable
private fun HeldItemRow(item: SessionItem, canGive: Boolean, onOpen: () -> Unit, onUse: () -> Unit, onGive: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen, role = androidx.compose.ui.semantics.Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.name, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                MutedText(listOf(ItemType.fromValue(item.itemType).label, LiveSessionLogic.itemBadge(item)).filter { it.isNotBlank() }.joinToString(" · "))
            }
            if (LiveSessionLogic.canUse(item)) TextButton(onClick = onUse) { Text("Use", color = AppColors.GoldLight) }
            if (canGive) TextButton(onClick = onGive) { Text("Give", color = AppColors.GoldLight) }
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
