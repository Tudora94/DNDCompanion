package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.dialogs.JoinCampaignWithCharacterSheet
import com.tudorEnterprises.bagofholding.ui.components.LiveCard
import com.tudorEnterprises.bagofholding.ui.components.InfoCard
import com.tudorEnterprises.bagofholding.ui.components.DashedAddCard
import com.tudorEnterprises.bagofholding.objects.PlayerSeat
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.constants.liveSessionPlayerRoute
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.ui.components.SettingsButton
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.services.CharacterRefreshService
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.navigation.GetCharacterButtons
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PlayerLandingScreen(navController: NavController) {
    val context = LocalContext.current
    val sql = CharacterSqlActivity(context)


    // Leaving a character behind: the player nav belongs to the character that was open.
    LaunchedEffect(Unit) { PlayerContext.clear() }

    DndApplicationTheme {

        val characters by sql.getAllCharacters()
            .collectAsStateWithLifecycle(initialValue = emptyList())

        LaunchedEffect(Unit) {
            while (true) {
                CharacterRefreshService(context, sql).fetchAndUpdateCharacter()
                delay(5000)
            }
        }

        // The first of your characters that's at a live session's table, for the green "Session live" card.
        var live by remember { mutableStateOf<CharacterNameData?>(null) }
        val campaignIds = characters.mapNotNull { it.campaignId }.distinct()
        LaunchedEffect(campaignIds) {
            val http = SessionHttp(context)
            while (true) {
                live = campaignIds.firstNotNullOfOrNull { campaignId ->
                    val attendees = http.getLiveSession(campaignId)?.takeIf { it.session != null }?.attendees.orEmpty()
                    characters.firstOrNull { c -> c.campaignId == campaignId && attendees.any { it.characterId == c.syncCharacterId } }
                }
                delay(5000)
            }
        }

        var showJoin by remember { mutableStateOf(false) }
        val withoutCampaign = characters.filter { it.campaignId == null }

        Scaffold { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
            ) {
                ScreenHeader("Your characters", modifier = Modifier.padding(horizontal = 16.dp), actions = { SettingsButton(onClick = { navController.navigate(Screen.Settings.route) }) })
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    live?.let { c ->
                        item {
                            LiveCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LivePill()
                                    Text(
                                        "${c.characterName} is at the table in ${c.campaignName.orEmpty()}.",
                                        color = AppColors.LiveText,
                                        fontSize = 15.sp,
                                        modifier = Modifier.padding(start = 10.dp),
                                    )
                                }
                                PrimaryButton(
                                    "Session live: join",
                                    onClick = {
                                        val campaignId = c.campaignId ?: return@PrimaryButton
                                        PlayerContext.open(PlayerSeat(c.syncCharacterId, c.characterName, campaignId, c.campaignName))
                                        navController.navigate(liveSessionPlayerRoute(campaignId, c.syncCharacterId))
                                    },
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                            }
                        }
                    }
                    if (characters.isEmpty()) {
                        item { EmptyState("No characters yet. Create one to get started.") }
                    }
                    items(characters, key = { it.syncCharacterId }) { characterName ->
                        val sheet by sql.getSheetFlow(characterName.syncCharacterId).collectAsStateWithLifecycle(initialValue = null)
                        GetCharacterButtons(
                            characterName,
                            {
                                deleteCharacter(characterName, sql, context)
                            },
                            navController,
                            level = sheet?.takeIf { it.exists }?.level,
                            className = sheet?.className,
                        )
                    }
                    // The creation wizard; it has a "Skip, just a name" option for the old quick path.
                    item { DashedAddCard("Create new character", onClick = { navController.navigate(Screen.CharacterWizard.route) }) }
                    if (withoutCampaign.isNotEmpty()) {
                        item {
                            InfoCard(onClick = { showJoin = true }) {
                                Text("Join a campaign", style = HeadingStyle.copy(fontSize = 17.sp, color = AppColors.InfoText))
                                Text(
                                    "Got a room code from your GM? Bring one of your characters to their table.",
                                    color = AppColors.InfoText,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showJoin) {
            JoinCampaignWithCharacterSheet(
                characters = withoutCampaign,
                onDismiss = { showJoin = false },
                onConfirm = { code, c ->
                    showJoin = false
                    launchJoinCampaign(code, context, sql, c.syncCharacterId, c.characterName)
                },
            )
        }
    }
}

private fun deleteCharacter(characterNameData: CharacterNameData, sql: CharacterSqlActivity, context: Context) {
    CoroutineScope(Dispatchers.IO).launch {
        if (CharacterHttp(context).deleteCharacter(characterNameData.syncCharacterId))
        {
            sql.deleteCharacterById(characterNameData.syncCharacterId)
            Log.d("DMLandingScreen", "campaign to delete is: ${characterNameData.syncCharacterId}")
        }
    }
}

/** Creates a character with only a name (the wizard's "Skip, just a name"). */
fun createNameOnlyCharacter(
    characterName: String,
    context: Context,
    sql: CharacterSqlActivity
) {
    CoroutineScope(Dispatchers.IO).launch {

        val updateTime = Instant.now().epochSecond

        val syncCharacterId = CharacterHttp(context).newCharacter(
            characterName,
            updateTime
        )

        Log.i("character", "new character ID: $syncCharacterId")

        if (syncCharacterId != null) {
            sql.insertCharacterData(characterName, syncCharacterId, updateTime)
        }
    }
}


@Preview
@Composable
private fun GetScreen() {
    val navController = rememberNavController()
    PlayerLandingScreen(navController)
}