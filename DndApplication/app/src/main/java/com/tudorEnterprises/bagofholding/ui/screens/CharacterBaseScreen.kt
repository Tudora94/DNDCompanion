package com.tudorEnterprises.bagofholding.ui.screens

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.constants.liveSessionPlayerRoute
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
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
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.dataModels.responses.Player
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.ui.dialogs.JoinCampaignDialog
import com.tudorEnterprises.bagofholding.ui.navigation.GetAppBarTopLoggedIn
import com.tudorEnterprises.bagofholding.ui.navigation.GetBottomAppBar
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun GetCharacterBaseScreen(navController: NavController, characterId: Int) {
    val context = LocalContext.current
    val characterSql = CharacterSqlActivity(context)

    DndApplicationTheme {

    var showDialog by remember { mutableStateOf(false) }
    var liveInCampaign by remember { mutableStateOf(false) }
    var roomCode by remember { mutableStateOf("") }

    val character by characterSql.getCharacterByIdFlow(characterId)
        .collectAsStateWithLifecycle(initialValue = CharacterNameData(characterName = "", syncCharacterId = 0, userId = 0, updateTime = 0, campaignId = null))

    Scaffold(
        topBar = { GetAppBarTopLoggedIn(navController) },
        bottomBar = { GetBottomAppBar() }
    ) { innerPadding ->
                Column(
                    modifier = Modifier.padding(innerPadding) .fillMaxWidth() .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = "Character Name",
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
                            text = character.characterName,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(5f),
                            style = MaterialTheme.typography.headlineMedium,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        ElevatedButton(
                            onClick = { },
                        ) {
                            Text(text = "Edit")
                        }
                    }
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
                            text = character.campaignName?:"",
                            maxLines = 1,
                            modifier = Modifier
                                .weight(5f),
                            style = MaterialTheme.typography.headlineMedium,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        ElevatedButton(
                            onClick = { showDialog = true },
                        ) {
                            Text(text = "Join")
                        }
                    }
                    ElevatedButton(
                        onClick = { navController.navigate(characterSheetRoute(characterId, character.characterName, canEdit = true)) },
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 8.dp)
                    ) {
                        Text(text = "Character sheet")
                    }
                    ElevatedButton(
                        onClick = {
                            Log.d("CharacterBaseScreen", "Navigating to Campaign Inventory for characterId: ${character.campaignId}")
                            navController.navigate(Screen.CampaignInventory.route + "/${characterId}/${character.characterName}/${UserRole.PLAYER.role}?playerCampaignId=${character.campaignId}")},
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 8.dp)
                    ) {
                        Text(text = "Inventory")
                    }
                    val campaignId = character.campaignId
                    if (campaignId != null) {
                        // Check every few seconds whether the DM has started a session with this character at the table.
                        LaunchedEffect(campaignId) {
                            while (true) {
                                val live = SessionHttp(context).getLiveSession(campaignId)
                                if (live != null) liveInCampaign = live.attendees.orEmpty().any { it.characterId == characterId }
                                delay(5000)
                            }
                        }
                        if (liveInCampaign) {
                            Button(
                                onClick = { navController.navigate(liveSessionPlayerRoute(campaignId, characterId)) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 8.dp)
                            ) {
                                Text(text = "Session live: join")
                            }
                        }
                        ElevatedButton(
                            onClick = { navController.navigate(campaignJournalRoute(campaignId, character.campaignName ?: "")) },
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, end = 8.dp)
                        ) {
                            Text(text = "Campaign journal")
                        }
                    }
                }
    }
    if (showDialog) {
        JoinCampaignDialog(
            onDismiss = { showDialog = false },
            onConfirm = { enteredName ->
                roomCode = enteredName
                showDialog = false
                launchJoinCampaign(roomCode, context, characterSql, characterId, character.characterName)
            }
        )
    }
    }
}

private fun launchJoinCampaign(
    roomCode: String,
    context: Context,
    sql: CharacterSqlActivity,
    characterId: Int,
    characterName: String
) {
    CoroutineScope(Dispatchers.IO).launch {
        val updateTime = Instant.now().epochSecond

        val characterCampaignDetails = CharacterHttp(context).addCharacterToCampaign(updateTime, characterId, roomCode)
        if(characterCampaignDetails != null && characterCampaignDetails.success){
            //add name and ID to characterNameData
            val player = Player(characterId, characterCampaignDetails.campaignId, characterName, updateTime, characterCampaignDetails.campaignName)
            sql.upsertCharacter(player)
        }
    }
}

@Preview
@Composable
private fun GetCharacterScreen() {
    val navController = rememberNavController()
    GetCharacterBaseScreen(navController, 18)
}