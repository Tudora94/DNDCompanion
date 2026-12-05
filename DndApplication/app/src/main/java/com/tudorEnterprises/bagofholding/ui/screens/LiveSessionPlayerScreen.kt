package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.ui.navigation.PlayerBottomNav
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.LIVE_POLL_MS
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.inventoryItemRoute
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.ListRowCard
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.goldButtonColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A player's view of a live session: their HP with quick buttons, their conditions, the rest of the party, their items,
 * and pop-ups for things the DM hands over. Refreshes every 2 seconds.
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
        var dismissed by remember { mutableStateOf(setOf<Int>()) }

        suspend fun refresh() { http.getLiveSession(campaignId)?.let { state = it } }

        LaunchedEffect(campaignId) {
            while (true) {
                refresh()
                delay(LIVE_POLL_MS)
            }
        }

        fun run(change: suspend (sessionId: Int) -> String?) {
            val sessionId = state?.session?.id ?: return
            scope.launch {
                change(sessionId)?.let { snackbar.showSnackbar(it) }
                refresh()
            }
        }

        val session = state?.session
        val me = state?.attendees?.firstOrNull { it.characterId == characterId }
        val others = state?.attendees.orEmpty().filter { it.characterId != characterId }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = { PlayerBottomNav(navController, PlayerTab.Table, characterId = characterId) }
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().background(AppColors.Card).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", { navController.navigateUp() })
                    Spacer(Modifier.width(10.dp))
                    if (session != null) LivePill()
                    Text(
                        session?.campaignName.orEmpty().ifBlank { "Live session" },
                        color = AppColors.Text,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f).padding(start = 10.dp)
                    )
                    if (session != null) MutedText("Session ${session.sessionNumber}")
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        state == null -> item { MutedText("Connecting…", Modifier.padding(top = 16.dp)) }
                        session == null -> item {
                            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ScreenHeader("No live session right now")
                                EmptyState("If the GM has just ended the session, the recap will be in the campaign journal.")
                                SecondaryButton("Back", onClick = { navController.popBackStack() })
                            }
                        }
                        me == null -> item {
                            EmptyState("Your character isn't at the table for this session. Ask the GM to add them next time.", Modifier.padding(top = 16.dp))
                        }
                        else -> {
                            state?.encounter?.let { fight ->
                                item {
                                    PlayerCombatCard(fight, characterId) { combatantId, value -> run { http.setInitiative(it, combatantId, value) } }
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
                                        STANDARD_CONDITIONS.forEach { c ->
                                            val on = current.any { it.equals(c, ignoreCase = true) }
                                            AppChip(label = c, selected = on, onClick = { run { http.setCondition(it, characterId, c, !on) } })
                                        }
                                    }
                                }
                            }
                            if (others.isNotEmpty() && state?.encounter == null) {
                                item { SectionHeader("The party") }
                                items(others, key = { "pc" + it.characterId }) { AttendeeCard(it, onClick = null) }
                            }
                            item { SectionHeader("Your items") }
                            val items = me.items.orEmpty()
                            if (items.isEmpty()) item { EmptyState("Nothing yet.") }
                            items(items, key = { "item" + it.id }) { item ->
                                val type = ItemType.fromValue(item.itemType)
                                ListRowCard(
                                    title = item.name,
                                    subtitle = type.label,
                                    onClick = { navController.navigate(inventoryItemRoute(item.id, UserRole.PLAYER.role, campaignId, characterId)) },
                                )
                            }
                            item { Box(Modifier.padding(bottom = 16.dp)) }
                        }
                    }
                }
            }
        }

        // One pop-up at a time, e.g. "You received: Amulet of Whispers".
        val notice = state?.notices.orEmpty().firstOrNull { it.id !in dismissed }
        if (notice != null && session != null) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(notice.title) },
                text = { Text(notice.body.orEmpty()) },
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
