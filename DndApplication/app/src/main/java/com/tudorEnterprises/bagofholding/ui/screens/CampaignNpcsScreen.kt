package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.NpcAttitude
import com.tudorEnterprises.bagofholding.dataModels.NpcStatus
import com.tudorEnterprises.bagofholding.dataModels.roleLine
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.ui.components.AddButton
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.dialogs.NpcLibrarySheet
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import com.tudorEnterprises.bagofholding.dataModels.GmCampaign
import com.tudorEnterprises.bagofholding.ui.screens.gm.NpcEditor
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.launch

/**
 * The NPCs tile on the GM's campaign page: this campaign's NPCs at a glance (who the party has met, who's still a
 * secret, who's dead), each opening the NPC editor. The canvas pointed this tile at GM tools; Sheldon asked for a
 * summary of the campaign's own NPCs instead (#187).
 */
@Composable
fun CampaignNpcsScreen(navController: NavController, campaignId: Int, campaignName: String) {
    val context = LocalContext.current
    val gm = remember { GmHttp(context) }
    val scope = rememberCoroutineScope()

    DndApplicationTheme {
        var npcs by remember { mutableStateOf<List<Npc>?>(null) }
        var monsters by remember { mutableStateOf<List<Monster>>(emptyList()) }
        var failed by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<Npc?>(null) }
        var fromGmTools by remember { mutableStateOf(false) }

        suspend fun refresh() {
            val all = gm.getNpcs()
            failed = all == null
            all?.let { list -> npcs = list.filter { it.campaignId == campaignId } }
            gm.getMonsters()?.let { monsters = it }
        }
        LaunchedEffect(campaignId) { refresh() }

        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            CampaignNpcsView(
                campaignName = campaignName,
                npcs = npcs,
                failed = failed,
                modifier = Modifier.padding(innerPadding),
                onBack = { navController.navigateUp() },
                onNew = { editing = Npc(campaignId = campaignId) },
                onOpen = { editing = it },
                onFromGmTools = { fromGmTools = true },
            )
        }

        if (fromGmTools) {
            NpcLibrarySheet(campaignId = campaignId, onDismiss = { fromGmTools = false }, onAdded = { scope.launch { refresh() } })
        }

        editing?.let { npc ->
            NpcEditor(
                initial = npc,
                campaigns = listOf(GmCampaign(campaignId, campaignName)),
                monsters = monsters,
                onDismiss = { editing = null },
                onChanged = { scope.launch { refresh() } },
            )
        }
    }
}

@Composable
internal fun CampaignNpcsView(
    campaignName: String,
    npcs: List<Npc>?,
    failed: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onOpen: (Npc) -> Unit,
    onFromGmTools: () -> Unit = {},
) {
    val met = npcs.orEmpty().filter { it.introduced }
    val notMet = npcs.orEmpty().filter { !it.introduced }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeaderIconButton(CanvasIcons.Back, "Back", onBack)
                Column(Modifier.weight(1f)) {
                    Text("NPCs", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 1.3.sp, color = AppColors.GoldLight)
                    if (campaignName.isNotBlank()) Text(campaignName, fontSize = 13.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AddButton("New NPC", onClick = onNew)
            }
        }
        // NPCs kept in GM tools, searchable here so they needn't be moved in from GM tools one by one (#238).
        item { SecondaryButton("From GM tools", onClick = onFromGmTools) }
        when {
            npcs == null && failed -> item { EmptyState("Couldn't load the NPCs. Check your connection and try again.") }
            npcs == null -> item { MutedText("Loading…") }
            npcs.isEmpty() -> item { EmptyState("No NPCs in this campaign yet. Add the people the party might meet, then introduce them during a session.") }
            else -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        StatBox(met.size.toString(), "Met", Modifier.weight(1f))
                        StatBox(notMet.size.toString(), "Not met", Modifier.weight(1f))
                        StatBox(npcs.count { it.keepsSecrets() }.toString(), "Secrets kept", Modifier.weight(1f))
                    }
                }
                if (met.isNotEmpty()) {
                    item { ListLabel("With the party") }
                    items(met, key = { it.id }) { NpcSummaryCard(it) { onOpen(it) } }
                }
                if (notMet.isNotEmpty()) {
                    item { ListLabel("Not met yet") }
                    items(notMet, key = { it.id }) { NpcSummaryCard(it) { onOpen(it) } }
                }
            }
        }
    }
}

private fun Npc.keepsSecrets(): Boolean = nameHidden || sections.orEmpty().any { !it.isRevealed }

@Composable
private fun ListLabel(text: String) {
    Text(text.uppercase(), style = com.tudorEnterprises.bagofholding.ui.theme.LabelStyle, modifier = Modifier.padding(top = 8.dp))
}

/** A figure over a label, as the canvas's recap page draws its "3 h 40 · Played" boxes. */
@Composable
internal fun StatBox(value: String, label: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).border(1.dp, AppColors.Border, shape).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AppColors.GoldLight, maxLines = 1)
        Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, color = AppColors.Muted, maxLines = 1)
    }
}

/** One NPC: name (and the name the party knows), role and place, a line of description, and their state. */
@Composable
private fun NpcSummaryCard(npc: Npc, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Card).border(1.dp, AppColors.Border, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(npc.name, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(npc.roleLine(), fontSize = 12.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (npc.nameHidden) Text("The party knows them as “${npc.shownName}”", fontSize = 13.sp, color = AppColors.InfoText)
        npc.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val status = NpcStatus.fromValue(npc.status)
            if (status != NpcStatus.Alive) Tag(status.label, if (status == NpcStatus.Dead) TagStyle.Danger else TagStyle.Note, outlined = false)
            NpcAttitude.fromValue(npc.attitude)?.let { Tag(it.label, if (it == NpcAttitude.Hostile) TagStyle.Danger else TagStyle.Muted, outlined = false) }
            val sections = npc.sections.orEmpty()
            if (sections.isNotEmpty()) {
                val shown = sections.count { it.isRevealed }
                Tag("$shown of ${sections.size} secrets revealed", if (shown == sections.size) TagStyle.Info else TagStyle.Note, outlined = false)
            }
        }
    }
}
