package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.LIVE_POLL_MS
import com.tudorEnterprises.bagofholding.constants.inventoryItemRoute
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.ui.navigation.GetAppBarTopLoggedIn
import com.tudorEnterprises.bagofholding.ui.navigation.GetBottomAppBar
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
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
            topBar = { GetAppBarTopLoggedIn(navController) },
            bottomBar = { GetBottomAppBar() },
            snackbarHost = { SnackbarHost(snackbar) }
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                if (session != null) {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.error).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Session live · ${session.campaignName.orEmpty()}", color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Text("Session ${session.sessionNumber}", color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.labelMedium)
                    }
                }
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        state == null -> item { Text("Connecting…", modifier = Modifier.padding(top = 16.dp)) }
                        session == null -> item {
                            Column(Modifier.padding(top = 16.dp)) {
                                Text("No live session right now", style = MaterialTheme.typography.titleMedium)
                                Text("If the GM has just ended the session, the recap will be in the campaign journal.", fontStyle = FontStyle.Italic)
                                TextButton(onClick = { navController.popBackStack() }) { Text("Back") }
                            }
                        }
                        me == null -> item {
                            Text("Your character isn't at the table for this session. Ask the GM to add them next time.", fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 16.dp))
                        }
                        else -> {
                            state?.encounter?.let { fight ->
                                item {
                                    PlayerCombatCard(fight, characterId) { combatantId, value -> run { http.setInitiative(it, combatantId, value) } }
                                }
                            }
                            item {
                                Text(me.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
                                Text("Lvl ${me.level} ${me.className.orEmpty()} · AC ${me.armorClass}", style = MaterialTheme.typography.bodyMedium)
                            }
                            item {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Hit points", style = MaterialTheme.typography.labelLarge)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedButton(onClick = { run { http.adjustHp(it, characterId, -1) } }) { Text("−") }
                                            Text("${me.currentHp} / ${me.maxHp}", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(horizontal = 16.dp))
                                            OutlinedButton(onClick = { run { http.adjustHp(it, characterId, 1) } }) { Text("+") }
                                        }
                                        if (me.tempHp > 0) Text("+${me.tempHp} temporary", style = MaterialTheme.typography.bodyMedium)
                                        HpBar(me.currentHp, me.maxHp, Modifier.padding(top = 8.dp))
                                    }
                                }
                            }
                            item {
                                Text("Conditions", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val current = me.conditions.orEmpty()
                                    STANDARD_CONDITIONS.forEach { c ->
                                        val on = current.any { it.equals(c, ignoreCase = true) }
                                        FilterChip(selected = on, onClick = { run { http.setCondition(it, characterId, c, !on) } }, label = { Text(c) })
                                    }
                                }
                            }
                            if (others.isNotEmpty() && state?.encounter == null) {
                                item { Text("The party", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp)) }
                                items(others, key = { "pc" + it.characterId }) { AttendeeCard(it, onClick = null) }
                            }
                            item { Text("Your items", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp)) }
                            val items = me.items.orEmpty()
                            if (items.isEmpty()) item { Text("Nothing yet.", fontStyle = FontStyle.Italic) }
                            items(items, key = { "item" + it.id }) { item ->
                                Card(onClick = { navController.navigate(inventoryItemRoute(item.id, UserRole.PLAYER.role, campaignId, characterId)) }, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(item.name, fontWeight = FontWeight.SemiBold)
                                        Text(ItemType.fromValue(item.itemType).label, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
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
                    Button(onClick = {
                        dismissed = dismissed + notice.id
                        run { http.markNoticesSeen(it, listOf(notice.id)) }
                    }) { Text("Got it") }
                }
            )
        }
    }
}
