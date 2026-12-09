package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.NpcAttitude
import com.tudorEnterprises.bagofholding.dataModels.NpcLibraryFilter
import com.tudorEnterprises.bagofholding.dataModels.NpcStatus
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.dataModels.gmToolsEncountersFor
import com.tudorEnterprises.bagofholding.dataModels.gmToolsNpcsFor
import com.tudorEnterprises.bagofholding.dataModels.inCampaignsLine
import com.tudorEnterprises.bagofholding.dataModels.roleLine
import com.tudorEnterprises.bagofholding.dataModels.stateLine
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.networking.PrepHttp
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.SwitchRow
import kotlinx.coroutines.launch

/**
 * The switch on both sheets: only what this campaign already has, so the GM can see at a glance what they can bring
 * up in a session, without the rest of GM tools (#238).
 */
private const val ONLY_IN_CAMPAIGN = "Only ones already in this campaign"

/**
 * The NPCs kept in GM tools, to add to [campaignId] from the campaign's NPCs screen (#238). Adding one puts a fresh
 * copy in the campaign: alive, at full HP, not met, secrets hidden. The original stays in GM tools.
 */
@Composable
fun NpcLibrarySheet(campaignId: Int, onDismiss: () -> Unit, onAdded: () -> Unit) {
    val context = LocalContext.current
    val http = remember { GmHttp(context) }
    val scope = rememberCoroutineScope()
    var npcs by remember { mutableStateOf<List<Npc>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(NpcLibraryFilter()) }
    var busyId by remember { mutableStateOf<Int?>(null) }
    var outcomes by remember { mutableStateOf<Map<Int, AddOutcome>>(emptyMap()) }

    LaunchedEffect(Unit) {
        npcs = http.getNpcs()
        failed = npcs == null
    }

    LazyFormSheet(title = "NPCs from GM tools", onDismiss = onDismiss, confirmText = null, onConfirm = {}, dismissText = "Done") {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("NPCs you keep in GM tools. Adding one puts a fresh copy in this campaign: alive, at full HP, not met yet, with their secrets hidden.")
                AppTextField(value = filter.query, onValueChange = { filter = filter.copy(query = it) }, label = "Search by name or place")
                ChipRow("Status", NpcStatus.entries, filter.status, { it.label }) { filter = filter.copy(status = it) }
                ChipRow("Attitude to the party", NpcAttitude.entries, filter.attitude, { it.label }) { filter = filter.copy(attitude = it) }
                SwitchRow(ONLY_IN_CAMPAIGN, checked = filter.onlyInCampaign, onCheckedChange = { filter = filter.copy(onlyInCampaign = it) })
            }
        }
        val all = npcs?.filter { it.campaignId == null }
        pickList(
            all = all,
            failed = failed,
            emptyText = "You have no NPCs in GM tools yet. Make them there to use them in any of your campaigns.",
            shown = all?.let { npcs.orEmpty().gmToolsNpcsFor(campaignId, filter) },
            what = "NPCs",
            noun = "NPC",
            query = filter.query,
            hasChips = filter.hasChips,
            onClear = { filter = filter.clearedChips() },
            key = { it.id },
        ) { npc ->
            LibraryRow(
                title = npc.name,
                lines = listOf(npc.roleLine(), npc.stateLine(), inCampaignsLine(npc.inCampaigns, campaignId)),
                adding = busyId == npc.id,
                enabled = busyId == null,
                outcome = outcomes[npc.id],
            ) {
                busyId = npc.id
                scope.launch {
                    val error = http.copyNpc(npc.id, campaignId)
                    busyId = null
                    outcomes = outcomes + (npc.id to (error?.let { AddOutcome(false, it) } ?: AddOutcome(true, "Added to this campaign.")))
                    if (error == null) {
                        onAdded()
                        npcs = http.getNpcs() ?: npcs
                    }
                }
            }
        }
    }
}

/**
 * The encounters kept in GM tools, to add to [campaignId] from its Prepared encounters screen (#238). Adding one copies
 * its monsters, notes and gold into the campaign; the original stays in GM tools.
 */
@Composable
fun EncounterLibrarySheet(campaignId: Int, onDismiss: () -> Unit, onAdded: () -> Unit) {
    val context = LocalContext.current
    val http = remember { PrepHttp(context) }
    val scope = rememberCoroutineScope()
    var encounters by remember { mutableStateOf<List<PreparedEncounter>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var onlyInCampaign by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<Int?>(null) }
    var outcomes by remember { mutableStateOf<Map<Int, AddOutcome>>(emptyMap()) }

    LaunchedEffect(Unit) {
        encounters = http.getLibrary()
        failed = encounters == null
    }

    LazyFormSheet(title = "Encounters from GM tools", onDismiss = onDismiss, confirmText = null, onConfirm = {}, dismissText = "Done") {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("Encounters you keep in GM tools. Adding one copies its monsters, notes and gold into this campaign.")
                AppTextField(value = query, onValueChange = { query = it }, label = "Search encounters")
                SwitchRow(ONLY_IN_CAMPAIGN, checked = onlyInCampaign, onCheckedChange = { onlyInCampaign = it })
            }
        }
        val all = encounters?.filter { it.campaignId == null }
        pickList(
            all = all,
            failed = failed,
            emptyText = "You have no encounters in GM tools yet. Prepare them there to reuse them in any of your campaigns.",
            shown = all?.gmToolsEncountersFor(campaignId, query, onlyInCampaign),
            what = "encounters",
            noun = "encounter",
            query = query,
            hasChips = onlyInCampaign,
            onClear = { onlyInCampaign = false },
            key = { it.id },
        ) { e ->
            LibraryRow(
                title = e.name,
                lines = listOfNotNull(LiveSessionLogic.monsterSummary(e.monsters), LiveSessionLogic.encounterLootLine(e), inCampaignsLine(e.inCampaigns, campaignId)),
                adding = busyId == e.id,
                enabled = busyId == null,
                outcome = outcomes[e.id],
            ) {
                busyId = e.id
                scope.launch {
                    val error = http.copyToCampaign(e.id, campaignId)
                    busyId = null
                    outcomes = outcomes + (e.id to (error?.let { AddOutcome(false, it) } ?: AddOutcome(true, "Added to this campaign.")))
                    if (error == null) {
                        onAdded()
                        encounters = http.getLibrary() ?: encounters
                    }
                }
            }
        }
    }
}

/** Loading, failure, empty and no-match states, then the count line and one row per entry. */
private fun <T> LazyListScope.pickList(
    all: List<T>?,
    failed: Boolean,
    emptyText: String,
    shown: List<T>?,
    what: String,
    noun: String,
    query: String,
    hasChips: Boolean,
    onClear: () -> Unit,
    key: (T) -> Any,
    row: @Composable (T) -> Unit,
) {
    when {
        failed -> item { EmptyState("Couldn't load GM tools. Check your connection and try again.") }
        all == null || shown == null -> item { MutedText("Loading…") }
        all.isEmpty() -> item { EmptyState(emptyText) }
        else -> {
            item { MutedText(libraryCountLine(shown.size, all.size, noun), Modifier.padding(top = 4.dp)) }
            if (shown.isEmpty()) item { NoMatches(what, query, hasChips, onClear) }
            items(shown, key = key) { row(it) }
        }
    }
}
