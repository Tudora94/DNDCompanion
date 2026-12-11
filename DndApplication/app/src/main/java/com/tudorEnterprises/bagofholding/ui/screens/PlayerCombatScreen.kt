package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.objects.DiceLogic
import com.tudorEnterprises.bagofholding.ui.components.RollModeRow
import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterState
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.networking.LiveUpdates
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.TableStatus
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import com.tudorEnterprises.bagofholding.ui.navigation.PlayerBottomNav
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import kotlinx.coroutines.launch

/**
 * The player's Combat tab, as the design canvas has it: "Combat" with the round, then rolling initiative, waiting
 * for the others, or the turn order. When there's no fight it says so. Refreshes every 2 seconds.
 */
@Composable
fun PlayerCombatScreen(navController: NavController, campaignId: Int, characterId: Int) {
    val context = LocalContext.current
    val http = remember { SessionHttp(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    DndApplicationTheme {
        var state by remember { mutableStateOf<LiveSessionState?>(null) }
        var failures by remember { mutableIntStateOf(0) }

        suspend fun refresh() {
            val live = http.getLiveSession(campaignId)
            if (live == null) failures++ else {
                failures = 0
                state = live
                PlayerContext.tableSeen(TableStatus(live.session != null, live.session != null && live.encounter != null))
            }
        }

        // Fetches now, then whenever the server says this campaign changed (#138), polling slowly as a safety net
        // (or every LIVE_POLL_MS, as before, while real-time updates can't connect).
        LaunchedEffect(campaignId) { LiveUpdates.keepFresh(context, campaignId) { refresh() } }

        Scaffold(
            contentWindowInsets = ScreenInsets,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = { PlayerBottomNav(navController, PlayerTab.Combat, characterId = characterId, watchTable = false) },
        ) { innerPadding ->
            PlayerCombatView(
                state = state,
                characterId = characterId,
                offline = failures >= 2,
                modifier = Modifier.padding(innerPadding),
                onBack = { navController.navigateUp() },
                onSendInitiative = { combatantId, value ->
                    val sessionId = state?.session?.id ?: return@PlayerCombatView
                    scope.launch {
                        http.setInitiative(sessionId, combatantId, value).error?.let { snackbar.showSnackbar(it) }
                        refresh()
                    }
                },
            )
        }
    }
}

/** The Combat tab's content, apart from loading and the bottom bar, so it can be previewed. */
@Composable
internal fun PlayerCombatView(
    state: LiveSessionState?,
    characterId: Int,
    offline: Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onSendInitiative: (combatantId: Int, value: Int) -> Unit,
) {
    val session = state?.session
    val fight = state?.encounter
    val mine = fight?.combatants.orEmpty().firstOrNull { it.characterId == characterId }
    val campaign = session?.campaignName.orEmpty()
    val subtitle = when {
        fight?.isFighting == true -> listOf("Round ${fight.round}", campaign).filter { it.isNotBlank() }.joinToString(" · ")
        else -> campaign
    }

    // As the canvas has it, the page doesn't scroll as a whole: the list scrolls, and "Send to the GM" and the
    // turn note stay at the bottom.
    Column(
        modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PlayerPageHeader("Combat", subtitle, live = session != null, offline = offline, onBack = onBack)
        val body = Modifier.weight(1f).fillMaxWidth()
        when {
            state == null -> Text("Connecting…", fontSize = 14.sp, color = AppColors.Muted)
            session == null -> CombatEmpty("No live session right now", "When the GM starts a session and a fight, the turn order shows here.")
            fight == null -> CombatEmpty("No fight right now", "When the GM starts combat, you roll initiative here and follow the turns.")
            fight.isRolling && mine != null && mine.initiative == null -> RollInitiative(mine, body) { onSendInitiative(mine.id, it) }
            fight.isRolling -> WaitingForOthers(fight, characterId, body.verticalScroll(rememberScrollState()))
            else -> {
                PlayerTurnOrder(fight, characterId, body.verticalScroll(rememberScrollState()), showTurnNote = false)
                Text("The GM moves to the next turn.", fontSize = 13.sp, color = AppColors.Dim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * The canvas's page header for the player's live pages: a Cinzel title with a line under it, an optional back
 * button, and a pill saying the page is live (or reconnecting).
 */
@Composable
internal fun PlayerPageHeader(title: String, subtitle: String, live: Boolean, offline: Boolean, onBack: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onBack != null) HeaderIconButton(CanvasIcons.Back, "Back", onBack)
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 1.3.sp, color = AppColors.GoldLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = 13.sp, lineHeight = 17.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (live) LiveStatusPill(offline)
    }
}

/** "● Live", or "● Reconnecting" while the app can't reach the server. */
@Composable
internal fun LiveStatusPill(offline: Boolean) {
    Row(
        Modifier.height(36.dp).clip(CircleShape).background(AppColors.Card).border(1.dp, AppColors.Border, CircleShape).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (offline) AppColors.GoldLight else AppColors.LiveBright))
        Text(if (offline) "Reconnecting" else "Live", fontSize = 12.sp, color = AppColors.Muted)
    }
}

@Composable
private fun CombatEmpty(title: String, text: String) {
    BannerCard(AppColors.Card, AppColors.Border) {
        Text(title, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = AppColors.GoldLight)
        Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = AppColors.Muted)
    }
}

@Composable
private fun BannerCard(fill: Color, edge: Color, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(fill).border(1.dp, edge, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** "The GM started combat": type what real dice showed, or roll a d20 here, then send it. */
@Composable
private fun RollInitiative(mine: CombatantState, modifier: Modifier = Modifier, onSend: (Int) -> Unit) {
    var text by remember(mine.id) { mutableStateOf("") }
    var rolled by remember(mine.id) { mutableStateOf<DiceLogic.Roll?>(null) }
    var mode by remember(mine.id) { mutableStateOf(DiceLogic.Mode.Normal) }
    val total = text.toIntOrNull()
    val bonus = mine.initiativeBonus
    val bonusText = if (bonus >= 0) "+$bonus" else "−${-bonus}"

    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = modifier.padding(top = 8.dp)) {
        BannerCard(AppColors.CardSelected, AppColors.Gold) {
            Text("THE GM STARTED COMBAT", style = LabelStyle.copy(color = AppColors.GoldLight))
            Text(
                buildAnnotatedString {
                    append("Roll initiative: d20 + your initiative bonus (")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bonusText) }
                    append("). Use real dice or roll here.")
                },
                fontSize = 15.sp, lineHeight = 22.sp, color = AppColors.Text,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("YOUR TOTAL", style = LabelStyle.copy(color = AppColors.Muted))
            RollModeRow(mode, { mode = it })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val fieldShape = RoundedCornerShape(14.dp)
                BasicTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == '-' }.take(3); rolled = null },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = AppColors.GoldLight, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(AppColors.GoldLight),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).height(64.dp).clip(fieldShape).background(AppColors.Field)
                        .border(1.dp, AppColors.Outline, fieldShape).semantics { contentDescription = "Your total" },
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            if (text.isEmpty()) Text("e.g. 17", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = AppColors.Dim)
                            inner()
                        }
                    },
                )
                OutlinedButton(
                    onClick = {
                        val roll = DiceLogic.d20(mode, bonus)
                        rolled = roll
                        text = roll.total.toString()
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.Gold),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.width(120.dp).height(64.dp),
                ) {
                    Icon(CanvasIcons.Dice, contentDescription = null, tint = AppColors.GoldLight, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Roll d20", color = AppColors.GoldLight, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }
            rolled?.let { roll ->
                Text(roll.summary + if (roll.crit == DiceLogic.Crit.Natural20) " · natural 20!" else "", fontSize = 13.sp, color = AppColors.Muted)
            }
        }
        Spacer(Modifier.weight(1f))
        GoldAction("Send to the GM", { total?.let(onSend) }, enabled = total != null)
    }
}

/** After rolling: "You rolled 21 · Waiting for the others…", and who has rolled. Monsters are the GM's to roll. */
@Composable
private fun WaitingForOthers(fight: EncounterState, characterId: Int, modifier: Modifier = Modifier) {
    val order = fight.combatants.orEmpty()
    val mine = order.firstOrNull { it.characterId == characterId }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = modifier.padding(top = 8.dp)) {
        BannerCard(AppColors.Card, AppColors.Border) {
            if (mine?.initiative != null) Text("YOU ROLLED ${mine.initiative}", style = LabelStyle.copy(color = AppColors.Muted))
            Text("Waiting for the others…", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = AppColors.GoldLight)
        }
        val rows = order.filter { !it.isMonster }.map { c ->
            val you = c.characterId == characterId
            Triple(
                if (you) "${c.name} (you)" else c.name,
                when {
                    c.initiative == null -> "Rolling…"
                    you -> "Rolled ${c.initiative}"
                    else -> "Rolled"
                },
                if (c.initiative == null) AppColors.GoldLight else AppColors.LiveBright,
            )
        } + if (order.any { it.isMonster }) listOf(Triple("Monsters", "GM rolls these", AppColors.Muted)) else emptyList()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { (name, status, colour) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(AppColors.Card).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(status, fontSize = 13.sp, color = colour)
                }
            }
        }
    }
}

private val previewOrder = listOf(
    CombatantState(1, 0, 11, "Thalia Brightwood", 21, 2, 38, 52, conditions = listOf("Blessed"), conditionRounds = mapOf("Blessed" to 3)),
    CombatantState(2, 1, null, "Ghoul", 17, hpStatus = "Bloodied"),
    CombatantState(3, 0, 12, "Sir Aldric Vane", 15, 0, 61, 68),
    CombatantState(4, 1, null, "Ghoul", 4, hpStatus = "Unhurt"),
)

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, widthDp = 390, heightDp = 760, name = "Combat - roll initiative")
@Composable
internal fun PlayerRollInitiativePreview() {
    DndApplicationTheme {
        Column(Modifier.padding(20.dp)) {
            RollInitiative(previewOrder[0].copy(initiative = null), Modifier.weight(1f)) {}
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, widthDp = 390, heightDp = 760, name = "Combat - waiting")
@Composable
internal fun PlayerWaitingPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(20.dp)) {
            WaitingForOthers(EncounterState(1, 1, combatants = previewOrder.map { if (it.id == 3) it.copy(initiative = null) else it }), 11)
        }
    }
}
