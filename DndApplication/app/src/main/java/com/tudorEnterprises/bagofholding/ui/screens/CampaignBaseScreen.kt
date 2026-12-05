package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.material.icons.filled.Person
import com.tudorEnterprises.bagofholding.constants.gmToolsRoute
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.ShortcutTile
import com.tudorEnterprises.bagofholding.ui.components.InitialTile
import com.tudorEnterprises.bagofholding.ui.components.LiveCard
import com.tudorEnterprises.bagofholding.ui.components.InfoCard
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import android.content.Intent
import android.content.Context
import android.util.Log
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.ui.components.FormSheet
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.constants.liveSessionDmRoute
import com.tudorEnterprises.bagofholding.constants.preparedEncountersRoute
import com.tudorEnterprises.bagofholding.dataStorage.CampaignCharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.CampaignSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignNameData
import com.tudorEnterprises.bagofholding.networking.CampaignHttp
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.services.GenericRefreshService
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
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

        Scaffold { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreenHeader(campaign.campaignName, onBack = { navController.navigateUp() })

                if (liveSessionId != null) {
                    LiveCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LivePill()
                            Text("A session is running.", color = AppColors.LiveText, fontSize = 15.sp, modifier = Modifier.padding(start = 10.dp))
                        }
                        PrimaryButton(
                            "Resume live session",
                            onClick = { navController.navigate(liveSessionDmRoute(campaignId)) },
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                } else {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        BodyText("Ready to play? Pick who's at the table and start the session.")
                        PrimaryButton(
                            "Start session",
                            onClick = { startError = null; showStartSession = true },
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }

                InfoCard {
                    Text("INVITE CODE", style = LabelStyle.copy(color = AppColors.InfoText))
                    if (roomCode.isNotBlank()) {
                        Text(
                            roomCode,
                            style = HeadingStyle.copy(fontSize = 28.sp, letterSpacing = 4.sp, color = AppColors.InfoText),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    } else {
                        Text(
                            "Make a code and share it with your players so they can join.",
                            color = AppColors.InfoText,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                        if (roomCode.isNotBlank()) {
                            PrimaryButton(
                                "Share",
                                onClick = { shareRoomCode(context, campaign.campaignName, roomCode) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        SecondaryButton(
                            if (roomCode.isNotBlank()) "New code" else "Make a code",
                            onClick = { setRoomCode() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                SectionHeader("Party", if (characters.isEmpty()) "" else characters.size.toString())
                if (characters.isEmpty()) {
                    EmptyState("No characters have joined yet. Share the invite code with your players.")
                }
                characters.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                        pair.forEach { character ->
                            PartyMemberTile(character, Modifier.weight(1f).fillMaxHeight()) {
                                navController.navigate(
                                    characterSheetRoute(character.playerId ?: 0, character.characterName ?: "", canEdit = false)
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                SectionHeader("Campaign")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShortcutTile(
                        "Inventory",
                        Icons.Filled.ShoppingCart,
                        onClick = { navController.navigate(Screen.CampaignInventory.route + "/${campaignId}/${campaign.campaignName}/${UserRole.DUNGEON_MASTER.role}") },
                        modifier = Modifier.weight(1f),
                    )
                    ShortcutTile(
                        "Journal",
                        Icons.Filled.DateRange,
                        onClick = { navController.navigate(campaignJournalRoute(campaignId, campaign.campaignName)) },
                        modifier = Modifier.weight(1f),
                    )
                    ShortcutTile(
                        "Encounters",
                        Icons.Filled.Build,
                        onClick = { navController.navigate(preparedEncountersRoute(campaignId, campaign.campaignName)) },
                        modifier = Modifier.weight(1f),
                    )
                    ShortcutTile(
                        "NPCs",
                        Icons.Filled.Person,
                        onClick = { navController.navigate(gmToolsRoute("npcs", campaignId)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(16.dp))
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
    FormSheet(
        title = "Who's at the table?",
        onDismiss = onDismiss,
        confirmText = "Start session",
        onConfirm = { onStart(chosen.toList()) },
        confirmEnabled = chosen.isNotEmpty(),
    ) {
        if (characters.isEmpty()) BodyText("No characters have joined this campaign yet. Share a room code first.")
        characters.forEach { c ->
            val id = c.playerId ?: return@forEach
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { chosen = if (id in chosen) chosen - id else chosen + id }
            ) {
                Checkbox(
                    checked = id in chosen,
                    onCheckedChange = { chosen = if (it) chosen + id else chosen - id },
                    colors = CheckboxDefaults.colors(checkedColor = AppColors.Gold, checkmarkColor = AppColors.OnGold),
                )
                Text(c.characterName.orEmpty())
            }
        }
        if (error != null) Text(error, color = AppColors.Error)
    }
}

/** One party member: name, level and class, an HP bar, HP and AC, and any conditions. Tapping opens their sheet. */
@Composable
internal fun PartyMemberTile(character: CampaignCharactersData, modifier: Modifier = Modifier, onClick: () -> Unit) {
    AppCard(modifier = modifier, onClick = onClick, role = Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialTile(character.characterName.orEmpty(), size = 40.dp)
            Text(
                text = character.characterName.orEmpty(),
                color = AppColors.Text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        if (character.hasSheet) {
            MutedText(
                listOf("Lvl ${character.level}", character.className.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                Modifier.padding(top = 6.dp),
            )
            HpBar(character.currentHp, character.maxHp, Modifier.padding(vertical = 4.dp))
            val hp = "HP ${character.currentHp}/${character.maxHp}" + if (character.tempHp > 0) " (+${character.tempHp})" else ""
            BodyText("$hp · AC ${character.armorClass}")
            if (!character.conditions.isNullOrBlank()) {
                Text(text = character.conditions, fontSize = 13.sp, color = AppColors.Warning)
            }
        } else {
            MutedText("No character sheet yet", Modifier.padding(top = 6.dp))
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Party member row")
@Composable
internal fun PartyMemberRowPreview() {
    DndApplicationTheme {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PartyMemberTile(CampaignCharactersData(1, "1", 1, 1, "Svalbard the Mighty", 0, true, "Bard", 3, 12, 20, 3, 14, "Poisoned")) {}
            PartyMemberTile(CampaignCharactersData(2, "1", 1, 2, "Newcomer", 0)) {}
        }
    }
}

/** Opens Android's share sheet with the campaign's invite code. */
private fun shareRoomCode(context: Context, campaignName: String, roomCode: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Join my campaign \"$campaignName\" in Bag of Holding with the room code $roomCode")
    }
    context.startActivity(Intent.createChooser(send, "Share invite code"))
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