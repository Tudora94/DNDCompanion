package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.objects.PlayerSeat
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.constants.liveSessionPlayerRoute
import com.tudorEnterprises.bagofholding.dataModels.responses.Player
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.NavCard
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.dialogs.JoinCampaignDialog
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    // Remember which character is open, for the Sheet / Table / Journal nav on the screens below this one.
    LaunchedEffect(character) {
        if (character.syncCharacterId == characterId) {
            PlayerContext.open(PlayerSeat(characterId, character.characterName, character.campaignId, character.campaignName))
        }
    }

    Scaffold { innerPadding ->
        val campaignId = character.campaignId
        if (campaignId != null) {
            // Check every few seconds whether the GM has started a session with this character at the table.
            LaunchedEffect(campaignId) {
                while (true) {
                    val live = SessionHttp(context).getLiveSession(campaignId)
                    if (live != null) liveInCampaign = live.attendees.orEmpty().any { it.characterId == characterId }
                    delay(5000)
                }
            }
        }
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScreenHeader(character.characterName, onBack = { navController.navigateUp() })

            if (campaignId != null && liveInCampaign) {
                AppCard(selected = true, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LivePill()
                        Text(
                            "Your GM has started a session.",
                            color = AppColors.Text,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    PrimaryButton(
                        "Session live: join",
                        onClick = { navController.navigate(liveSessionPlayerRoute(campaignId, characterId)) },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text("CAMPAIGN", style = HeadingStyle.copy(fontSize = 13.sp, color = AppColors.Muted))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = character.campaignName?.takeIf { it.isNotBlank() } ?: "Not in a campaign yet",
                        color = if (character.campaignName.isNullOrBlank()) AppColors.Muted else AppColors.Text,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showDialog = true }) {
                        Text("Join", color = AppColors.Gold)
                    }
                }
            }

            NavCard(
                title = "Character sheet",
                description = "HP, abilities, conditions, gold and notes.",
                icon = Icons.Filled.Person,
                onClick = { navController.navigate(characterSheetRoute(characterId, character.characterName, canEdit = true)) },
            )
            NavCard(
                title = "Inventory",
                description = "Items you carry, and what your GM has revealed about them.",
                icon = Icons.Filled.ShoppingCart,
                onClick = {
                    Log.d("CharacterBaseScreen", "Navigating to Campaign Inventory for characterId: ${character.campaignId}")
                    navController.navigate(Screen.CampaignInventory.route + "/${characterId}/${character.characterName}/${UserRole.PLAYER.role}?playerCampaignId=${character.campaignId}")
                },
            )
            if (campaignId != null) {
                NavCard(
                    title = "Campaign journal",
                    description = "Session recaps and notes from the table.",
                    icon = Icons.Filled.DateRange,
                    onClick = { navController.navigate(campaignJournalRoute(campaignId, character.campaignName ?: "")) },
                )
            }
            Spacer(Modifier.height(16.dp))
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

/** Puts a character into the campaign with this room code, and caches the result. */
internal fun launchJoinCampaign(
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