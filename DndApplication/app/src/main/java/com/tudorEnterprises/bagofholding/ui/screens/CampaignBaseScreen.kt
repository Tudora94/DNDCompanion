package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import android.widget.Toast
import android.os.Build
import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.campaignNpcsRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.constants.liveSessionDmRoute
import com.tudorEnterprises.bagofholding.constants.preparedEncountersRoute
import com.tudorEnterprises.bagofholding.constants.sessionRecapRoute
import com.tudorEnterprises.bagofholding.dataModels.responses.SessionHistoryResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.SessionSummary
import com.tudorEnterprises.bagofholding.dataStorage.CampaignCharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.CampaignSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignNameData
import com.tudorEnterprises.bagofholding.networking.CampaignHttp
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.objects.SessionHistory
import com.tudorEnterprises.bagofholding.services.CampaignRefreshService
import com.tudorEnterprises.bagofholding.services.GenericRefreshService
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The GM's page for one campaign, as the design canvas has it: the invite code, the party, Inventory / Journal /
 * Encounters / NPCs, "Start session 7" (or "Resume live session 7"), and the previous sessions, each opening its recap.
 */
@Composable
fun GetCampaignBaseScreen(navController: NavController, campaignId: Int) {
    val context = LocalContext.current
    val campaignSql = remember { CampaignSqlActivity(context) }
    val characterSql = remember { CampaignCharacterSqlActivity(context) }
    val scope = rememberCoroutineScope()

    DndApplicationTheme {
        val campaign by campaignSql.getCampaignByIdFlow(campaignId).collectAsStateWithLifecycle(initialValue = CampaignNameData(""))
        val characters by characterSql.getPlayersForCampaign(campaignId).collectAsStateWithLifecycle(initialValue = emptyList())

        // null until the server answers; "" when the campaign has no code (or it expired).
        var roomCode by remember { mutableStateOf<String?>(null) }
        var history by remember { mutableStateOf<SessionHistoryResponse?>(null) }
        var historyFailed by remember { mutableStateOf(false) }
        var showInvite by remember { mutableStateOf(false) }
        var showStartSession by remember { mutableStateOf(false) }
        var startError by remember { mutableStateOf<String?>(null) }
        var settingsStep by remember { mutableStateOf<SettingsStep?>(null) }
        var showAward by remember { mutableStateOf(false) }
        var awardDone by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var actionError by remember { mutableStateOf<String?>(null) }
        val http = remember { CampaignHttp(context) }

        /** Runs a settings call; [then] runs when it worked. */
        fun act(call: suspend () -> String?, then: suspend () -> Unit) {
            busy = true
            actionError = null
            scope.launch {
                val error = call()
                if (error == null) then() else actionError = error
                busy = false
            }
        }
        suspend fun refreshCampaign() = CampaignRefreshService(context, campaignSql).fetchFromServerAndUpdatedDb()
        suspend fun refreshParty() = GenericRefreshService(context).fetchAndUpdateCampaignCharacters(characterSql, campaignId)
        fun leaveDeleted() {
            settingsStep = null
            scope.launch {
                campaignSql.deleteCampaignById(campaignId)
                navController.navigateUp()
            }
        }

        LaunchedEffect(campaignId) {
            CampaignHttp(context).getCurrentRoomCode(campaignId)?.let { roomCode = it }
            while (true) {
                GenericRefreshService(context).fetchAndUpdateCampaignCharacters(characterSql, campaignId)
                val h = SessionHttp(context).getSessionHistory(campaignId)
                historyFailed = h == null
                h?.let { history = it }
                delay(5000)
            }
        }

        fun newCode() {
            scope.launch { CampaignHttp(context).getRoomCode(campaignId)?.takeIf { it.isNotBlank() }?.let { roomCode = it } }
        }

        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            CampaignPageView(
                campaignName = campaign.campaignName,
                archived = campaign.archived,
                roomCode = roomCode,
                characters = characters,
                history = history,
                historyFailed = historyFailed,
                modifier = Modifier.padding(innerPadding),
                onBack = { navController.navigateUp() },
                onSettings = { actionError = null; settingsStep = SettingsStep.Main },
                onAwardLevel = { actionError = null; awardDone = false; showAward = true },
                onRestore = {
                    act({ http.setArchived(campaignId, false) }) {
                        refreshCampaign()
                        http.getCurrentRoomCode(campaignId)?.let { roomCode = it }
                    }
                },
                onShare = { showInvite = true },
                onCopyCode = { roomCode?.takeIf { it.isNotBlank() }?.let { copyRoomCode(context, it) } },
                onMakeCode = ::newCode,
                onCharacter = { c -> navController.navigate(characterSheetRoute(c.playerId ?: 0, c.characterName.orEmpty(), canEdit = false)) },
                onInventory = { navController.navigate(Screen.CampaignInventory.route + "/$campaignId/${campaign.campaignName}/${UserRole.DUNGEON_MASTER.role}") },
                onJournal = { navController.navigate(campaignJournalRoute(campaignId, campaign.campaignName)) },
                onEncounters = { navController.navigate(preparedEncountersRoute(campaignId, campaign.campaignName)) },
                onNpcs = { navController.navigate(campaignNpcsRoute(campaignId, campaign.campaignName)) },
                onStart = { startError = null; showStartSession = true },
                onResume = { navController.navigate(liveSessionDmRoute(campaignId)) },
                onSession = { navController.navigate(sessionRecapRoute(it.id)) },
            )
        }

        val code = roomCode
        if (showInvite && !code.isNullOrBlank()) {
            InviteSheet(
                code = code,
                onDismiss = { showInvite = false },
                onCopy = { copyRoomCode(context, code) },
                onSend = { shareRoomCode(context, campaign.campaignName, code) },
                onNewCode = ::newCode,
            )
        }

        settingsStep?.let { step ->
            val deleted = step == SettingsStep.Deleted
            CampaignSettingsSheet(
                campaignName = campaign.campaignName,
                archived = campaign.archived,
                characters = characters,
                step = step,
                busy = busy,
                error = actionError,
                onStep = { actionError = null; settingsStep = it },
                onDismiss = { if (deleted) leaveDeleted() else settingsStep = null },
                onRename = { name -> act({ http.renameCampaign(campaignId, name) }) { refreshCampaign() } },
                onRemove = { c -> act({ http.removePlayer(campaignId, c.playerId ?: 0) }) { refreshParty(); settingsStep = SettingsStep.Main } },
                onArchive = { archive ->
                    act({ http.setArchived(campaignId, archive) }) {
                        refreshCampaign()
                        if (archive) roomCode = "" else http.getCurrentRoomCode(campaignId)?.let { roomCode = it }
                        settingsStep = if (archive) SettingsStep.Archived else SettingsStep.Main
                    }
                },
                onDelete = {
                    act({ if (http.deleteCampaign(campaignId)) null else "Couldn't delete the campaign. Try again." }) { settingsStep = SettingsStep.Deleted }
                },
                onBackToCampaigns = { if (deleted) leaveDeleted() else { settingsStep = null; navController.navigateUp() } },
            )
        }

        if (showAward) {
            AwardLevelSheet(
                characters = characters,
                done = awardDone,
                busy = busy,
                error = actionError,
                onDismiss = { showAward = false },
                onAward = { ids -> act({ http.awardLevel(campaignId, ids) }) { refreshParty(); awardDone = true } },
            )
        }

        if (showStartSession) {
            StartSessionSheet(
                sessionNumber = history?.nextSessionNumber,
                characters = characters,
                error = startError,
                onDismiss = { showStartSession = false },
                onStart = { ids ->
                    scope.launch {
                        val (sessionId, error) = SessionHttp(context).startSession(campaignId, ids)
                        if (sessionId != null) {
                            showStartSession = false
                            navController.navigate(liveSessionDmRoute(campaignId))
                        } else startError = error
                    }
                },
            )
        }
    }
}

@Composable
internal fun CampaignPageView(
    campaignName: String,
    archived: Boolean = false,
    roomCode: String?,
    characters: List<CampaignCharactersData>,
    history: SessionHistoryResponse?,
    historyFailed: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onSettings: () -> Unit = {},
    onAwardLevel: () -> Unit = {},
    onRestore: () -> Unit = {},
    onShare: () -> Unit,
    onCopyCode: () -> Unit = {},
    onMakeCode: () -> Unit,
    onCharacter: (CampaignCharactersData) -> Unit,
    onInventory: () -> Unit,
    onJournal: () -> Unit,
    onEncounters: () -> Unit,
    onNpcs: () -> Unit,
    onStart: () -> Unit,
    onResume: () -> Unit,
    onSession: (SessionSummary) -> Unit,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeaderIconButton(CanvasIcons.Back, "Back to campaigns", onBack)
            Text(
                campaignName, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = AppColors.Gold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            HeaderIconButton(CanvasIcons.Sliders, "Campaign settings", onSettings)
        }

        if (archived) ArchivedCard(onRestore) else InviteCodeCard(roomCode, onShare, onMakeCode, onCopyCode)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("PARTY", style = LabelStyle, modifier = Modifier.weight(1f))
                if (!archived && characters.isNotEmpty()) {
                    OutlineAction("Award a level", onAwardLevel, color = AppColors.GoldLight, border = AppColors.Gold, modifier = Modifier.heightIn(max = 36.dp))
                }
            }
            if (characters.isEmpty()) EmptyState("No characters have joined yet. Share the invite code with your players.")
            characters.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                    pair.forEach { c -> PartyTile(c, Modifier.weight(1f).fillMaxHeight()) { onCharacter(c) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            CampaignTile("Inventory", CanvasIcons.Bag, onInventory, Modifier.weight(1f).fillMaxHeight())
            CampaignTile("Journal", CanvasIcons.Journal, onJournal, Modifier.weight(1f).fillMaxHeight())
            CampaignTile("Encounters", CanvasIcons.Sword, onEncounters, Modifier.weight(1f).fillMaxHeight())
            CampaignTile("NPCs", CanvasIcons.People, onNpcs, Modifier.weight(1f).fillMaxHeight())
        }

        val live = history?.liveSessionNumber
        if (live != null) ResumeSessionButton(live, onResume)
        else if (!archived) StartSessionButton(history?.nextSessionNumber, onStart)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PREVIOUS SESSIONS", style = LabelStyle)
            val sessions = history?.sessions.orEmpty()
            when {
                history == null && historyFailed -> MutedText("Couldn't load past sessions. Check your connection.")
                history == null -> MutedText("Loading…")
                sessions.isEmpty() -> MutedText("None yet. Each session you end shows up here with its recap.")
            }
            sessions.forEach { s -> PastSessionRow(s, campaignName) { onSession(s) } }
        }
    }
}

/** In place of the invite code on an archived campaign: what that means, and the way back. */
@Composable
private fun ArchivedCard(onRestore: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Card).border(1.dp, AppColors.Border, shape).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("ARCHIVED", style = LabelStyle)
            Text("No new sessions. The journal and recaps stay open to everyone.", fontSize = 14.sp, lineHeight = 20.sp, color = AppColors.Text)
        }
        OutlineAction("Restore", onRestore, color = AppColors.GoldLight, border = AppColors.Gold, fontSize = 14)
    }
}

/** The blue invite code card: the code and Share, or a button to make one. */
@Composable
private fun InviteCodeCard(code: String?, onShare: () -> Unit, onMakeCode: () -> Unit, onCopy: () -> Unit = {}) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Info).border(1.dp, AppColors.InfoBorder, shape).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("INVITE CODE", style = LabelStyle.copy(color = AppColors.InfoText))
            when {
                code == null -> Text("…", fontSize = 14.sp, color = AppColors.InfoText)
                code.isEmpty() -> Text("Make a code and share it so players can join.", fontSize = 14.sp, lineHeight = 20.sp, color = AppColors.Text)
                else -> Text(code, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 4.sp, color = AppColors.Text, maxLines = 1,
                    modifier = Modifier.copyOnLongPress(onCopy))
            }
        }
        if (code != null) {
            OutlineAction(
                if (code.isEmpty()) "Make a code" else "Share",
                if (code.isEmpty()) onMakeCode else onShare,
                color = AppColors.InfoText, border = AppColors.InfoBright, fontSize = 14,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** A party member as the canvas's compact tile: initial, name, "Wizard 7". Opens their sheet, read-only. */
@Composable
internal fun PartyTile(c: CampaignCharactersData, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.clip(shape).background(AppColors.Card).clickable(role = Role.Button, onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(AppColors.CardRaised), contentAlignment = Alignment.Center) {
            Text(c.characterName?.trim()?.firstOrNull()?.uppercase() ?: "?", fontFamily = Cinzel, fontWeight = FontWeight.Bold, color = AppColors.GoldLight)
        }
        Column(Modifier.weight(1f)) {
            Text(c.characterName.orEmpty(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (c.levelUpPending) Text("Levelling up", fontSize = 12.sp, color = AppColors.LiveBright, maxLines = 1)
            else Text(c.classLine().ifEmpty { "No sheet yet" }, fontSize = 12.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One of the four shortcuts: a gold canvas icon over its name. */
@Composable
private fun CampaignTile(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.heightIn(min = 64.dp).clip(shape).background(AppColors.Card).border(1.dp, AppColors.Border, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = AppColors.GoldLight, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1)
    }
}

@Composable
private fun StartSessionButton(number: Int?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(shape).background(AppColors.Gold).border(1.dp, AppColors.GoldLight, shape)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AppColors.OnGold, modifier = Modifier.size(22.dp))
        Text(if (number != null) "Start session $number" else "Start session", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = AppColors.OnGold)
    }
}

@Composable
private fun ResumeSessionButton(number: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(shape).background(AppColors.Live).border(1.dp, AppColors.LiveBright, shape)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(AppColors.LiveBright))
        Text("Resume live session $number", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = AppColors.LiveText)
    }
}

/** "6 · Into the crypt / Nov 28 · 3 h 40 m · 2 combats · 340 gp loot", opening the recap. */
@Composable
private fun PastSessionRow(s: SessionSummary, campaignName: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Card).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(s.sessionNumber.toString(), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AppColors.GoldLight, modifier = Modifier.padding(end = 4.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(SessionHistory.title(s.title, s.sessionNumber, campaignName), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(SessionHistory.meta(s), fontSize = 12.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(CanvasIcons.Chevron, contentDescription = null, tint = AppColors.Dim, modifier = Modifier.size(16.dp))
    }
}

/** The canvas's "Invite players" sheet: the code, how players use it, copy, send, or make a new one. */
@Composable
private fun InviteSheet(code: String, onDismiss: () -> Unit, onCopy: () -> Unit, onSend: () -> Unit, onNewCode: () -> Unit) {
    var copied by remember(code) { mutableStateOf(false) }
    GmSheet("Invite players", onDismiss) {
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(AppColors.Info).border(1.dp, AppColors.InfoBorder, shape).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("INVITE CODE", style = LabelStyle.copy(color = AppColors.InfoText))
            Text(code, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = 6.sp, color = AppColors.Text, maxLines = 1,
                modifier = Modifier.copyOnLongPress { onCopy(); copied = true })
        }
        Text(
            buildAnnotatedString {
                append("Players open Bag of Holding, go to ")
                withStyle(SpanStyle(color = AppColors.Text, fontWeight = FontWeight.SemiBold)) { append("Your characters › Enter campaign code") }
                append(", and pick a character to bring.")
            },
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Muted,
        )
        InviteAction(if (copied) "Copied" else "Copy code", CanvasIcons.Copy) { onCopy(); copied = true }
        InviteAction("Send the code", CanvasIcons.Upload, onSend)
        Text(
            "Make a new code (the old one stops working)",
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Warning,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button) { copied = false; onNewCode() }
                .padding(vertical = 12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun InviteAction(text: String, icon: ImageVector, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(AppColors.Background).border(1.dp, AppColors.Border, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = AppColors.GoldLight, modifier = Modifier.size(20.dp))
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
    }
}

/** The canvas's "Who's at the table?": tick who's playing, then start. Everyone in the campaign starts ticked. */
@Composable
private fun StartSessionSheet(
    sessionNumber: Int?,
    characters: List<CampaignCharactersData>,
    error: String?,
    onDismiss: () -> Unit,
    onStart: (List<Int>) -> Unit,
) {
    var chosen by remember(characters) { mutableStateOf(characters.mapNotNull { it.playerId }.toSet()) }
    GmSheet("Who’s at the table?", onDismiss) {
        Text(
            "Only these characters join the live session, and their players get a notification. Anyone left out sees “Not at the table”.",
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Muted,
        )
        if (characters.isEmpty()) EmptyState("No characters have joined this campaign yet. Share the invite code first.")
        characters.forEach { c ->
            val id = c.playerId ?: return@forEach
            val on = id in chosen
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
                    .background(if (on) AppColors.CardSelected else AppColors.Background)
                    .border(1.dp, if (on) AppColors.Gold else AppColors.Border, shape)
                    .semantics { selected = on }
                    .clickable(role = Role.Checkbox) { chosen = if (on) chosen - id else chosen + id }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val box = RoundedCornerShape(6.dp)
                Box(
                    Modifier.size(22.dp).clip(box).background(if (on) AppColors.Gold else AppColors.Background)
                        .border(2.dp, if (on) AppColors.Gold else AppColors.Outline, box),
                    contentAlignment = Alignment.Center,
                ) { if (on) Text("✓", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.OnGold) }
                Column(Modifier.weight(1f)) {
                    Text(c.characterName.orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                    if (c.hasSheet) {
                        Text(listOfNotNull(c.className?.takeIf { it.isNotBlank() }, c.level.takeIf { it > 0 }?.toString()).joinToString(" "), fontSize = 12.sp, color = AppColors.Muted)
                    }
                }
            }
        }
        if (error != null) Text(error, fontSize = 14.sp, color = AppColors.Warning)
        GoldAction(
            when (chosen.size) { 0 -> "Choose who’s playing"; else -> if (sessionNumber != null) "Start session $sessionNumber" else "Start session" },
            { onStart(chosen.toList()) },
            enabled = chosen.isNotEmpty(),
        )
        Text(
            "Cancel", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onDismiss).padding(vertical = 12.dp),
        )
    }
}

/** Copies the invite code to the clipboard. */
private fun copyRoomCode(context: Context, roomCode: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Invite code", roomCode))
    // Android 13 and later show their own "Copied" confirmation.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "Invite code copied", Toast.LENGTH_SHORT).show()
}

/** A long press copies the invite code, as well as the Share and Copy buttons (#218). */
@Composable
private fun Modifier.copyOnLongPress(onCopy: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val copy by rememberUpdatedState(onCopy)
    return pointerInput(Unit) {
        detectTapGestures(onLongPress = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); copy() })
    }.semantics { onLongClick(label = "Copy the invite code") { copy(); true } }
}

/** Opens Android's share sheet with the campaign's invite code. */
private fun shareRoomCode(context: Context, campaignName: String, roomCode: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(
            Intent.EXTRA_TEXT,
            "Join my campaign \"$campaignName\" in Bag of Holding: go to Your characters › Enter campaign code and enter $roomCode",
        )
    }
    context.startActivity(Intent.createChooser(send, "Send the invite code"))
}
