package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.dataModels.responses.Player
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.dialogs.JoinState
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import kotlinx.coroutines.withContext
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.dialogs.JoinCampaignWithCharacterSheet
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
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.services.CharacterRefreshService
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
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
    val scope = rememberCoroutineScope()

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

        // The first of your characters that's at a live session's table, and the session's number, for the green card.
        var live by remember { mutableStateOf<Pair<CharacterNameData, Int>?>(null) }
        val campaignIds = characters.mapNotNull { it.campaignId }.distinct()
        LaunchedEffect(campaignIds) {
            val http = SessionHttp(context)
            while (true) {
                live = campaignIds.firstNotNullOfOrNull { campaignId ->
                    val state = http.getLiveSession(campaignId)
                    val session = state?.session ?: return@firstNotNullOfOrNull null
                    val attendees = state.attendees.orEmpty()
                    characters.firstOrNull { c -> c.campaignId == campaignId && attendees.any { it.characterId == c.syncCharacterId } }
                        ?.let { it to session.sessionNumber }
                }
                delay(5000)
            }
        }

        // Each character's sheet, for "Lvl 7 · Half-Elf Wizard": the cached copy straight away, then the server's.
        var sheets by remember { mutableStateOf<Map<Int, CharacterSheet>>(emptyMap()) }
        val characterIds = characters.map { it.syncCharacterId }
        LaunchedEffect(characterIds) {
            characterIds.forEach { id -> sql.getSheet(id)?.let { sheets = sheets + (id to it) } }
            characterIds.forEach { id ->
                CharacterHttp(context).getCharacterSheet(id)?.let { fromServer ->
                    if (fromServer != sheets[id]) sql.saveSheet(fromServer)
                    sheets = sheets + (id to fromServer)
                }
            }
        }

        var join by remember { mutableStateOf<JoinState?>(null) }
        val withoutCampaign = characters.filter { it.campaignId == null }

        fun openSheet(c: CharacterNameData) {
            PlayerContext.open(PlayerSeat(c.syncCharacterId, c.characterName, c.campaignId, c.campaignName))
            navController.navigate(characterSheetRoute(c.syncCharacterId, c.characterName, canEdit = true))
        }

        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
            ) {
                ScreenHeader(
                    "Your characters",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onBack = { navController.navigateUp() },
                    actions = { SettingsButton(onClick = { navController.navigate(Screen.Settings.route) }) },
                )
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    live?.let { (c, sessionNumber) ->
                        item {
                            SessionLiveCard(
                                listOfNotNull(c.characterName.substringBefore(' '), c.campaignName?.takeIf { it.isNotBlank() }, "Session $sessionNumber").joinToString(" · "),
                            ) {
                                val campaignId = c.campaignId ?: return@SessionLiveCard
                                PlayerContext.open(PlayerSeat(c.syncCharacterId, c.characterName, campaignId, c.campaignName))
                                navController.navigate(liveSessionPlayerRoute(campaignId, c.syncCharacterId))
                            }
                        }
                    }
                    if (characters.isEmpty()) {
                        item { EmptyState("No characters yet. Create one to get started.") }
                    }
                    items(characters, key = { it.syncCharacterId }) { c ->
                        val made = sheets[c.syncCharacterId]?.takeIf { it.exists }
                        GetCharacterButtons(c, onOpen = { openSheet(c) }, level = made?.level, species = made?.race, className = made?.className)
                    }
                    // The creation wizard; it has a "Skip, just a name" option for the old quick path.
                    item { DashedAddCard("Create new character", onClick = { navController.navigate(Screen.CharacterWizard.route) }) }
                    if (withoutCampaign.isNotEmpty()) {
                        item { JoinCampaignCard { join = JoinState.Form } }
                    }
                }
            }
        }

        join?.let { state ->
            JoinCampaignWithCharacterSheet(
                characters = withoutCampaign,
                state = state,
                meta = { c -> levelAndClass(sheets[c.syncCharacterId]) },
                onDismiss = { join = null },
                onJoin = { code, c ->
                    join = JoinState.Joining
                    scope.launch {
                        join = when (val error = joinCampaign(code, context, sql, c.syncCharacterId, c.characterName)) {
                            null -> JoinState.Joined(c.characterName, sql.getCharacterById(c.syncCharacterId)?.campaignName)
                            else -> JoinState.Failed(error)
                        }
                    }
                },
            )
        }
    }
}

/** "Lvl 3 Bard", for picking a character to bring to a campaign. */
private fun levelAndClass(sheet: CharacterSheet?): String {
    val made = sheet?.takeIf { it.exists } ?: return ""
    return listOfNotNull(made.level.takeIf { it > 0 }?.let { "Lvl $it" }, made.className.trim().takeIf { it.isNotEmpty() }).joinToString(" ")
}

/** The green "Session live: join" card at the top of the list. */
@Composable
private fun SessionLiveCard(detail: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(shape).background(AppColors.Live).border(1.dp, AppColors.LiveBright, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(AppColors.LiveBright))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Session live: join", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.LiveText)
            Text(detail, fontSize = 12.sp, color = AppColors.LiveText.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(CanvasIcons.Chevron, contentDescription = null, tint = AppColors.LiveText, modifier = Modifier.size(16.dp))
    }
}

/** The blue "Join a campaign" card under the list. */
@Composable
private fun JoinCampaignCard(onEnterCode: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Info).border(1.dp, AppColors.InfoBorder, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("JOIN A CAMPAIGN", style = LabelStyle.copy(color = AppColors.InfoText))
        Text("Got a code from your GM? Enter it to link a character to their table.", fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Text)
        Text(
            "Enter campaign code",
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.InfoText,
            modifier = Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onEnterCode).wrapContentHeight(Alignment.CenterVertically),
        )
    }
}

/** Puts a character into the campaign with this code and caches the result. Returns what went wrong, or null. */
internal suspend fun joinCampaign(
    roomCode: String,
    context: Context,
    sql: CharacterSqlActivity,
    characterId: Int,
    characterName: String,
): String? = try {
    val updateTime = Instant.now().epochSecond
    val joined = CharacterHttp(context).addCharacterToCampaign(updateTime, characterId, roomCode)
    if (joined != null && joined.success) {
        withContext(Dispatchers.IO) { sql.upsertCharacter(Player(characterId, joined.campaignId, characterName, updateTime, joined.campaignName)) }
        null
    } else {
        "That code didn't match a campaign. Check it with your GM and try again."
    }
} catch (ex: Exception) {
    Log.d("PlayerLandingScreen", "joinCampaign failed: $ex")
    "Couldn't reach the server. Check your connection and try again."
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