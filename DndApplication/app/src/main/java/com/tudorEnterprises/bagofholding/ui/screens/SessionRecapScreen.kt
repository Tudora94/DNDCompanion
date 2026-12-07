package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.dataModels.responses.RecapFight
import com.tudorEnterprises.bagofholding.dataModels.responses.SessionRecapResponse
import com.tudorEnterprises.bagofholding.networking.JournalHttp
import com.tudorEnterprises.bagofholding.networking.SessionHttp
import com.tudorEnterprises.bagofholding.objects.SessionHistory
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import kotlinx.coroutines.launch

/**
 * A past session, for the GM, as the canvas's Session recap page: how long it ran, its fights and loot, the recap they
 * saved to the journal and their private notes. The button at the bottom shares or unshares the recap with the party.
 */
@Composable
fun SessionRecapScreen(navController: NavController, sessionId: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    DndApplicationTheme {
        var recap by remember { mutableStateOf<SessionRecapResponse?>(null) }
        var failed by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var writing by remember { mutableStateOf(false) }

        suspend fun refresh() {
            val r = SessionHttp(context).getSessionRecap(sessionId)
            failed = r == null
            r?.let { recap = it }
        }
        LaunchedEffect(sessionId) { refresh() }

        Scaffold(contentWindowInsets = ScreenInsets, snackbarHost = { SnackbarHost(snackbar) { ParchmentSnackbar(it) } }) { innerPadding ->
            SessionRecapView(
                recap = recap,
                failed = failed,
                busy = busy,
                modifier = Modifier.padding(innerPadding),
                onBack = { navController.navigateUp() },
                onShare = { r ->
                    val entryId = r.recapEntryId ?: return@SessionRecapView
                    busy = true
                    scope.launch {
                        val error = JournalHttp(context).updateEntry(
                            entryId, r.recapTitle.orEmpty(), r.recapBody.orEmpty(),
                            r.recapDate?.takeIf { it.isNotBlank() } ?: LocalDate.now().toString(),
                            !r.recapShared, Instant.now().epochSecond,
                        )
                        if (error != null) snackbar.showSnackbar(error)
                        refresh()
                        busy = false
                    }
                },
                onWrite = { writing = true },
            )
        }

        val r = recap
        if (writing && r != null) {
            WriteRecapSheet(
                defaultTitle = "Session ${r.sessionNumber}: ",
                onDismiss = { writing = false },
                onSave = { title, body ->
                    scope.launch {
                        val date = r.startedTime.takeIf { it > 0 }
                            ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } ?: LocalDate.now()
                        val error = JournalHttp(context).createEntry(
                            r.campaignId, title, body, date.toString(), true, Instant.now().epochSecond, sessionId = r.sessionId,
                        )
                        if (error == null) { writing = false; refresh() } else snackbar.showSnackbar(error)
                    }
                },
            )
        }
    }
}

@Composable
internal fun SessionRecapView(
    recap: SessionRecapResponse?,
    failed: Boolean,
    busy: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onShare: (SessionRecapResponse) -> Unit,
    onWrite: () -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HeaderIconButton(CanvasIcons.Back, "Back", onBack)
            Column(Modifier.weight(1f)) {
                if (recap != null) {
                    val over = listOfNotNull("Session ${recap.sessionNumber}", recap.startedTime.takeIf { it > 0 }?.let { SessionHistory.shortDate(it) })
                    Text(over.joinToString(" · ").uppercase(), style = LabelStyle)
                }
                Text(
                    recap?.let { SessionHistory.title(it.recapTitle, it.sessionNumber, it.campaignName.orEmpty()) } ?: "Session recap",
                    fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = AppColors.Gold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                recap == null && failed -> EmptyState("Couldn't load this session. Check your connection and try again.")
                recap == null -> MutedText("Loading…")
                else -> RecapBody(recap)
            }
        }
        if (recap != null) {
            HorizontalDivider(color = AppColors.Border)
            Column(Modifier.fillMaxWidth().background(AppColors.Field).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)) {
                when {
                    recap.recapEntryId == null -> GoldAction("Write a recap for the party", onWrite, Modifier.fillMaxWidth())
                    recap.recapShared -> OutlineAction(
                        "Recap shared to the party journal ✓", { onShare(recap) }, Modifier.fillMaxWidth().height(52.dp),
                        color = AppColors.GoldLight, border = AppColors.Gold, enabled = !busy, fontSize = 16,
                    )
                    else -> GoldAction("Share recap to party journal", { onShare(recap) }, Modifier.fillMaxWidth(), enabled = !busy)
                }
            }
        }
    }
}

@Composable
private fun RecapBody(recap: SessionRecapResponse) {
    val fights = recap.fights.orEmpty()
    val loot = recap.loot.orEmpty()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBox(SessionHistory.duration(recap.startedTime, recap.endedTime).let { if ("h" in it) it.removeSuffix(" m") else it }.ifEmpty { "–" }, "Played", Modifier.weight(1f))
        StatBox(fights.size.toString(), "Combats", Modifier.weight(1f))
        StatBox(if (recap.lootGold > 0) "${recap.lootGold} gp" else "–", "Loot", Modifier.weight(1f))
    }

    RecapSection("Recap") {
        val body = recap.recapBody?.takeIf { it.isNotBlank() }
        RecapParagraph(body ?: "No recap was saved for this session.", muted = body == null)
    }
    if (fights.isNotEmpty()) {
        RecapSection("Combats") { fights.forEach { RecapFightCard(it) } }
    }
    if (loot.isNotEmpty()) {
        RecapSection("Loot handed out") { loot.forEach { RecapRow(it) } }
    }
    if (!recap.notes.isNullOrBlank()) {
        RecapSection("Your private notes") {
            val shape = RoundedCornerShape(14.dp)
            Text(
                recap.notes, fontSize = 14.sp, lineHeight = 22.sp, color = AppColors.Body,
                modifier = Modifier.fillMaxWidth().clip(shape).background(AppColors.Field).border(1.dp, AppColors.Border, shape).padding(14.dp),
            )
            Text("Only you can see these.", fontSize = 12.sp, color = AppColors.Muted)
        }
    }
}

@Composable
private fun RecapSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.uppercase(), style = LabelStyle)
        content()
    }
}

@Composable
private fun RecapParagraph(text: String, muted: Boolean) {
    Text(
        text, fontSize = 14.sp, lineHeight = 22.sp, color = if (muted) AppColors.Muted else AppColors.Body,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.Card).padding(14.dp),
    )
}

@Composable
private fun RecapFightCard(f: RecapFight) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Card).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(f.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            val rounds = if (f.rounds == 1) "1 round" else "${f.rounds} rounds"
            Text(listOf(rounds, f.summary).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 12.sp, color = AppColors.Muted)
        }
        if (SessionHistory.won(f.summary)) Tag("Won", TagStyle.Info, outlined = false)
    }
}

@Composable
private fun RecapRow(text: String) {
    Text(
        text, fontSize = 13.sp, lineHeight = 19.sp, color = AppColors.Body,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Card).padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** For a session ended without saving a recap: write one now, filed under the session and shared with the party. */
@Composable
private fun WriteRecapSheet(defaultTitle: String, onDismiss: () -> Unit, onSave: (title: String, body: String) -> Unit) {
    var title by remember { mutableStateOf(defaultTitle) }
    var body by remember { mutableStateOf("") }
    GmSheet("Write a recap", onDismiss) {
        AppTextField(title, { if (it.length <= 255) title = it }, label = "Title", labelAbove = true)
        Column {
            Text("RECAP", style = LabelStyle, modifier = Modifier.padding(bottom = 6.dp))
            OutlinedTextField(
                value = body, onValueChange = { body = it }, minLines = 4,
                placeholder = { Text("What happened? Who did they meet?", color = AppColors.Dim) },
                shape = RoundedCornerShape(12.dp), colors = appFieldColors(), modifier = Modifier.fillMaxWidth(),
            )
        }
        Text("The party can read it in their journal.", fontSize = 13.sp, color = AppColors.Muted)
        GoldAction("Save to the journal", { onSave(title.trim(), body) }, enabled = title.isNotBlank())
    }
}
