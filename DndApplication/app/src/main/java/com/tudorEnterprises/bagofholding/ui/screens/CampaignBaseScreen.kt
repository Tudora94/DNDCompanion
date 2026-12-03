package com.tudorEnterprises.bagofholding.ui.screens

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.tudorEnterprises.bagofholding.constants.preparedEncountersRoute
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.constants.liveSessionDmRoute
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.dataStorage.CampaignCharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.CampaignSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignNameData
import com.tudorEnterprises.bagofholding.networking.CampaignHttp
import com.tudorEnterprises.bagofholding.services.GenericRefreshService
import com.tudorEnterprises.bagofholding.ui.navigation.GetAppBarTopLoggedIn
import com.tudorEnterprises.bagofholding.ui.navigation.GetBottomAppBar
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GetCampaignBaseScreen(navController: NavController, campaignId: Int) {
    val context = LocalContext.current
    val campaignSql = CampaignSqlActivity(context)
    val characterSql = CampaignCharacterSqlActivity(context)

    DndApplicationTheme {

        val campaign by campaignSql.getCampaignByIdFlow(campaignId)
            .collectAsStateWithLifecycle(initialValue = CampaignNameData(""))

        var roomCode by remember { mutableStateOf("") }

        val characters by characterSql.getPlayersForCampaign(campaignId)
            .collectAsStateWithLifecycle(initialValue = emptyList())

        fun setRoomCode() {
            CoroutineScope(Dispatchers.IO).launch {
                roomCode = ""
                roomCode = getRoomCode(context, campaignId)
            }
        }

        var liveSessionId by remember { mutableStateOf<Int?>(null) }
        var showStartSession by remember { mutableStateOf(false) }
        var startError by remember { mutableStateOf<String?>(null) }
        val sessionScope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            while (true) {
                GenericRefreshService(context).fetchAndUpdateCampaignCharacters(characterSql, campaignId)
                SessionHttp(context).getLiveSession(campaignId)?.let { liveSessionId = it.session?.id }
                delay(5000)
            }
        }

        Scaffold(
            topBar = { GetAppBarTopLoggedIn(navController) },
            bottomBar = { GetBottomAppBar() }
        ) { innerPadding ->
            Column(
                modifier = Modifier.padding(innerPadding).fillMaxWidth().fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "Campaign Name",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = campaign.campaignName,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(5f),
                        style = MaterialTheme.typography.headlineMedium,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    ElevatedButton(
                        onClick = { },
                        modifier = Modifier.size(width = 108.dp, height = 40.dp)
                    ) {
                        Text(text = "Edit")
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "Room code",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = roomCode,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(5f),
                        style = MaterialTheme.typography.headlineMedium,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    ElevatedButton(
                        onClick = { setRoomCode() },
                        modifier = Modifier.size(width = 108.dp, height = 40.dp)
                    ) {
                        Text(text = "Generate")
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "Players",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .height(240.dp) // Fixed height for the LazyColumn
                        .fillMaxWidth()
                        .padding(top = 8.dp)

                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                    ) {
                        items(characters) { character ->
                            PartyMemberRow(character) {
                                navController.navigate(
                                    characterSheetRoute(character.playerId ?: 0, character.characterName ?: "", canEdit = false)
                                )
                            }
                        }
                    }
                }
                ElevatedButton(
                    onClick = {navController.navigate(Screen.CampaignInventory.route + "/${campaignId}/${campaign.campaignName}/${UserRole.DUNGEON_MASTER.role}")},
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 8.dp)
                ) {
                    Text(text = "Inventory")
                }
                ElevatedButton(
                    onClick = { navController.navigate(campaignJournalRoute(campaignId, campaign.campaignName)) },
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, end = 8.dp)
                ) {
                    Text(text = "Journal")
                }
                ElevatedButton(
                    onClick = { navController.navigate(preparedEncountersRoute(campaignId, campaign.campaignName)) },
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, end = 8.dp)
                ) {
                    Text(text = "Prepared encounters")
                }
                Button(
                    onClick = {
                        if (liveSessionId != null) navController.navigate(liveSessionDmRoute(campaignId))
                        else { startError = null; showStartSession = true }
                    },
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 8.dp)
                ) {
                    Text(text = if (liveSessionId != null) "Resume live session" else "Start session")
                }
            }
        }

        if (showStartSession) {
            StartSessionDialog(
                characters = characters,
                error = startError,
                onDismiss = { showStartSession = false },
                onStart = { ids ->
                    sessionScope.launch {
                        val (sessionId, error) = SessionHttp(context).startSession(campaignId, ids)
                        if (sessionId != null) {
                            liveSessionId = sessionId
                            showStartSession = false
                            navController.navigate(liveSessionDmRoute(campaignId))
                        } else startError = error
                    }
                }
            )
        }
    }
}

/** Choose who's at the table, then start the session. Everyone in the campaign starts ticked. */
@Composable
private fun StartSessionDialog(
    characters: List<CampaignCharactersData>,
    error: String?,
    onDismiss: () -> Unit,
    onStart: (List<Int>) -> Unit
) {
    var chosen by remember(characters) { mutableStateOf(characters.mapNotNull { it.playerId }.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Who's at the table?") },
        text = {
            Column {
                if (characters.isEmpty()) Text("No characters have joined this campaign yet. Share a room code first.")
                characters.forEach { c ->
                    val id = c.playerId ?: return@forEach
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { chosen = if (id in chosen) chosen - id else chosen + id }
                    ) {
                        Checkbox(checked = id in chosen, onCheckedChange = { chosen = if (it) chosen + id else chosen - id })
                        Text(c.characterName.orEmpty())
                    }
                }
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { Button(onClick = { onStart(chosen.toList()) }, enabled = chosen.isNotEmpty()) { Text("Start session") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** One party member: name, then level/class, HP, AC and any conditions. Tapping opens their sheet. */
@Composable
internal fun PartyMemberRow(character: CampaignCharactersData, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(text = character.characterName.toString(), style = MaterialTheme.typography.bodyLarge)
        if (character.hasSheet) {
            val classLevel = listOf("Lvl ${character.level}", character.className.orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
            val hp = "HP ${character.currentHp}/${character.maxHp}" + if (character.tempHp > 0) " (+${character.tempHp})" else ""
            Text(text = "$classLevel · $hp · AC ${character.armorClass}", style = MaterialTheme.typography.bodyMedium)
            if (!character.conditions.isNullOrBlank()) {
                Text(text = character.conditions, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        } else {
            Text(text = "No character sheet yet", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Preview(showBackground = true, name = "Party member row")
@Composable
internal fun PartyMemberRowPreview() {
    DndApplicationTheme {
        Column {
            PartyMemberRow(CampaignCharactersData(1, "1", 1, 1, "Svalbard the Mighty", 0, true, "Bard", 3, 12, 20, 3, 14, "Poisoned")) {}
            PartyMemberRow(CampaignCharactersData(2, "1", 1, 2, "Newcomer", 0)) {}
        }
    }
}

private suspend fun getRoomCode(context: Context, campaignId: Int) : String {
    var response : String? = ""
    try {
        response = CampaignHttp(context).getRoomCode(campaignId)
    } catch (ex: Exception) {
        Log.d("CampaignBaseScreen", "exception calling roomcode: $ex")
    }
    if(response == null)
        return ""
    return response
}


@Preview
@Composable
private fun GEtCampaignScreen() {
    val navController = rememberNavController()
    GetCampaignBaseScreen(navController, 1)
}