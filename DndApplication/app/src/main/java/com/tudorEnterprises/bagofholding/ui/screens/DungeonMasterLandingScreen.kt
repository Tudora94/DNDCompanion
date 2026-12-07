package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.Icons
import com.tudorEnterprises.bagofholding.constants.gmToolsRoute
import com.tudorEnterprises.bagofholding.ui.components.NavCard
import com.tudorEnterprises.bagofholding.ui.components.DashedAddCard
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.services.GenericRefreshService
import com.tudorEnterprises.bagofholding.dataStorage.CampaignCharacterSqlActivity
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.constants.Screen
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.dataStorage.CampaignSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignNameData
import com.tudorEnterprises.bagofholding.networking.CampaignHttp
import com.tudorEnterprises.bagofholding.services.CampaignRefreshService
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.dialogs.CreateCampaignDialog
import com.tudorEnterprises.bagofholding.ui.navigation.GetCampaignButtons
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DMLandingScreen(navController: NavController) {
    val context = LocalContext.current
    val sql = CampaignSqlActivity(context)

    // Leaving a character behind: the player nav belongs to the character that was open.
    LaunchedEffect(Unit) { PlayerContext.clear() }

    DndApplicationTheme {
        var showDialog by remember { mutableStateOf(false) }
        var campaignName by remember { mutableStateOf("") }

        val campaigns by sql.getAllCampaigns()
            .collectAsStateWithLifecycle(initialValue = emptyList())

        LaunchedEffect(Unit) {
            while (true) {
                CampaignRefreshService(context, sql).fetchFromServerAndUpdatedDb()
                delay(5000)
            }
        }

        // Each campaign's party and whether a session is running, for the cards. Checked when the list changes
        // and then every 30 seconds, which is plenty for a list screen.
        val partySql = remember { CampaignCharacterSqlActivity(context) }
        var liveIds by remember { mutableStateOf(emptySet<Int>()) }
        val campaignIds = campaigns.map { it.syncCampaignId }
        LaunchedEffect(campaignIds) {
            val refresh = GenericRefreshService(context)
            val http = SessionHttp(context)
            while (true) {
                campaignIds.forEach { refresh.fetchAndUpdateCampaignCharacters(partySql, it) }
                liveIds = campaignIds.filter { http.getLiveSession(it)?.session != null }.toSet()
                delay(30_000)
            }
        }

        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
            ) {
                ScreenHeader("Your campaigns", modifier = Modifier.padding(horizontal = 16.dp), onBack = { navController.navigateUp() }, actions = { SettingsButton(onClick = { navController.navigate(Screen.Settings.route) }) })
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (campaigns.isEmpty()) {
                        item { EmptyState("No campaigns yet. Start one and share its code with your players.") }
                    }
                    val (archived, active) = campaigns.partition { it.archived }
                    items(active, key = { it.syncCampaignId }) { campaignName ->
                        val party by partySql.getPlayersForCampaign(campaignName.syncCampaignId)
                            .collectAsStateWithLifecycle(initialValue = emptyList())
                        GetCampaignButtons(
                            campaignName,
                            { deleteCampaign(campaignName, sql, context) },
                            navController,
                            partyNames = party.mapNotNull { it.characterName },
                            live = campaignName.syncCampaignId in liveIds,
                        )
                    }
                    item { DashedAddCard("Create new campaign", onClick = { showDialog = true }) }
                    if (archived.isNotEmpty()) {
                        item { Text("ARCHIVED", style = LabelStyle, modifier = Modifier.padding(top = 8.dp)) }
                        items(archived, key = { it.syncCampaignId }) { campaignName ->
                            val party by partySql.getPlayersForCampaign(campaignName.syncCampaignId)
                                .collectAsStateWithLifecycle(initialValue = emptyList())
                            GetCampaignButtons(
                                campaignName,
                                { deleteCampaign(campaignName, sql, context) },
                                navController,
                                partyNames = party.mapNotNull { it.characterName },
                                live = false,
                            )
                        }
                    }
                }
                // Always at the bottom of the screen, not after the last campaign (#218).
                NavCard(
                    title = "GM tools",
                    description = "Custom items, NPCs and monsters, shared across campaigns",
                    onClick = { navController.navigate(gmToolsRoute()) },
                    icon = Icons.Filled.Build,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                )
            }
        }

        if (showDialog) {
            CreateCampaignDialog(
                onDismiss = { showDialog = false },
                onConfirm = { enteredName ->
                    campaignName = enteredName
                    showDialog = false
                    launchCampaignCreation(campaignName, context, sql)
                }
            )
        }
    }
}

private fun deleteCampaign(campaignNameData: CampaignNameData, sql: CampaignSqlActivity, context: Context) {
    CoroutineScope(Dispatchers.IO).launch {
        if (CampaignHttp(context).deleteCampaign(campaignNameData.syncCampaignId))
        {
        sql.deleteCampaignById(campaignNameData.syncCampaignId)
        Log.d("DMLandingScreen", "campaign to delete is: ${campaignNameData.syncCampaignId}")
        }
    }
}

private fun launchCampaignCreation(
    campaignName: String,
    context: Context,
    sql: CampaignSqlActivity
) {
    CoroutineScope(Dispatchers.IO).launch {

//        CampaignHttp(context).getCampaigns()
        val updateTime = Instant.now().epochSecond

        val syncCampaignId = CampaignHttp(context).newCampaign(
            campaignName,
            updateTime
        )

        if (syncCampaignId != 0) {
            sql.insertAndRetrieveCampaignData(campaignName, syncCampaignId, updateTime)
        }
    }
}


@Preview
@Composable
private fun GetDMScreen() {
    val navController = rememberNavController()
    DMLandingScreen(navController)
}