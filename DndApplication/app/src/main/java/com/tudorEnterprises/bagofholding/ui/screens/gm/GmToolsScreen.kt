package com.tudorEnterprises.bagofholding.ui.screens.gm

import com.tudorEnterprises.bagofholding.constants.LIVE_SESSION_TAB_KEY
import com.tudorEnterprises.bagofholding.ui.screens.GmSessionBar
import com.tudorEnterprises.bagofholding.ui.screens.GmTab as LiveTab
import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.GmCampaign
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.networking.PrepHttp
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.screens.PreparedEncounterDialog
import com.tudorEnterprises.bagofholding.ui.screens.saveEncounter
import com.tudorEnterprises.bagofholding.dataModels.groupedByCampaign
import com.tudorEnterprises.bagofholding.dataModels.matchingMonsters
import com.tudorEnterprises.bagofholding.dataModels.matchingNpcs
import com.tudorEnterprises.bagofholding.dataModels.responses.LibraryItemResponse
import com.tudorEnterprises.bagofholding.dataModels.roleLine
import com.tudorEnterprises.bagofholding.dataModels.statLine
import com.tudorEnterprises.bagofholding.dataModels.summary
import com.tudorEnterprises.bagofholding.dataModels.tag
import com.tudorEnterprises.bagofholding.dataModels.usedInEncounters
import com.tudorEnterprises.bagofholding.networking.CampaignHttp
import com.tudorEnterprises.bagofholding.dataStorage.CampaignSqlActivity
import kotlinx.coroutines.flow.first
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.objects.InventoryItem
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.InitialTile
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.dialogs.ItemFormSheet
import com.tudorEnterprises.bagofholding.ui.dialogs.LibraryFilter
import com.tudorEnterprises.bagofholding.ui.dialogs.LibraryFilterChips
import com.tudorEnterprises.bagofholding.ui.dialogs.NoLibraryMatches
import com.tudorEnterprises.bagofholding.ui.dialogs.filtered
import com.tudorEnterprises.bagofholding.ui.dialogs.usedInLine
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.Instant

enum class GmTab(val key: String, val label: String) {
    Items("items", "Items"), Npcs("npcs", "NPCs"), Encounters("encounters", "Encounters"), Monsters("monsters", "Monsters");

    companion object {
        fun fromKey(key: String): GmTab = entries.firstOrNull { it.key == key } ?: Items
    }
}

/**
 * GM tools: the GM's item library, NPCs (grouped by campaign), encounters kept here and the monster library, each with
 * search. NPCs and encounters can be prepared before they're in a campaign (#222): NPCs are then moved into one,
 * encounters copied (the original stays here). [defaultCampaignId] is where a new NPC goes unless the GM picks another.
 */
@Composable
fun GmToolsScreen(navController: NavController, initialTab: String = "items", defaultCampaignId: Int = 0, fromLiveSession: Boolean = false) {
    val context = LocalContext.current
    val gm = remember { GmHttp(context) }
    val inventory = remember { InventoryHttp(context) }
    val scope = rememberCoroutineScope()

    DndApplicationTheme {
        var tab by remember { mutableStateOf(GmTab.fromKey(initialTab)) }
        var query by remember { mutableStateOf("") }
        // The Items tab's Type, Category and Rarity chips; its search is [query], shared with the other tabs.
        var itemChips by remember { mutableStateOf(LibraryFilter()) }
        var library by remember { mutableStateOf<List<LibraryItemResponse>?>(null) }
        var npcs by remember { mutableStateOf<List<Npc>?>(null) }
        var monsters by remember { mutableStateOf<List<Monster>?>(null) }
        var encounters by remember { mutableStateOf<List<PreparedEncounter>?>(null) }
        var editingEncounter by remember { mutableStateOf<PreparedEncounter?>(null) }
        var openEncounter by remember { mutableStateOf<PreparedEncounter?>(null) }
        val prep = remember { PrepHttp(context) }
        var campaigns by remember { mutableStateOf<List<GmCampaign>>(emptyList()) }
        var failed by remember { mutableStateOf(false) }
        // Editors: null = closed; an id of 0 = a new one.
        var editingItem by remember { mutableStateOf<LibraryItemResponse?>(null) }
        var creatingItem by remember { mutableStateOf(false) }
        var editingNpc by remember { mutableStateOf<Npc?>(null) }
        var editingMonster by remember { mutableStateOf<Monster?>(null) }

        suspend fun refresh() {
            // The four lists load side by side, not one after another.
            val (l, n, m, e) = coroutineScope {
                val l = async { inventory.getLibrary() }; val n = async { gm.getNpcs() }; val m = async { gm.getMonsters() }; val e = async { prep.getLibrary() }
                Quad(l.await(), n.await(), m.await(), e.await())
            }
            failed = l == null || n == null || m == null || e == null
            l?.let { library = it }; n?.let { npcs = it }; m?.let { monsters = it }; e?.let { encounters = it }
            // The campaigns saved on the phone when the server can't be reached, so a failed call doesn't grey out New NPC (#218).
            campaigns = CampaignHttp(context).getCampaigns()?.map { GmCampaign(it.campaignId, it.name) }
                ?: CampaignSqlActivity(context).getAllCampaigns().first().map { GmCampaign(it.syncCampaignId, it.campaignName) }
        }
        LaunchedEffect(Unit) { refresh() }
        fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

        Scaffold(
            contentWindowInsets = ScreenInsets,
            bottomBar = {
                // From a live session, the session's own bar stays, so Table, Combat and Loot are one tap away (#220).
                if (fromLiveSession) GmSessionBar(LiveTab.Tools, fighting = false) { t ->
                    if (t != LiveTab.Tools) {
                        navController.previousBackStackEntry?.savedStateHandle?.set(LIVE_SESSION_TAB_KEY, t.name)
                        navController.popBackStack()
                    }
                }
            },
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                ScreenHeader("GM tools", modifier = Modifier.padding(horizontal = 16.dp), onBack = { navController.navigateUp() })
                // Four tabs can be wider than a small phone, so the row scrolls.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    GmTab.entries.forEach { t -> AppChip(label = t.label, selected = t == tab, onClick = { tab = t; query = "" }) }
                }
                AppTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = when (tab) { GmTab.Items -> "Search items"; GmTab.Npcs -> "Search by name or place"; GmTab.Encounters -> "Search encounters"; GmTab.Monsters -> "Search monsters" },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (failed) item { MutedText("Some of this couldn't be loaded. Check your connection.") }
                    when (tab) {
                        GmTab.Items -> {
                            val all = library
                            val itemFilter = itemChips.copy(query = query)
                            val shown = all.orEmpty().filtered(itemFilter)
                            if (!all.isNullOrEmpty()) item { LibraryFilterChips(itemFilter, onChange = { itemChips = it.copy(query = "") }) }
                            when {
                                all == null -> item { MutedText("Loading…") }
                                all.isEmpty() -> item { EmptyState("No library items yet. Items you create here can be added to any of your campaigns.") }
                                shown.isEmpty() -> item { NoLibraryMatches(itemFilter, onClear = { itemChips = LibraryFilter() }) }
                            }
                            items(shown, key = { "i" + it.id }) { item ->
                                GmRow(item.itemName, item.details?.summary()?.ifEmpty { null } ?: ItemType.fromValue(item.itemType).label, usedInLine(item.usedIn), null) { editingItem = item }
                            }
                        }
                        GmTab.Npcs -> {
                            val all = npcs
                            val shown = all.orEmpty().matchingNpcs(query)
                            when {
                                all == null -> item { MutedText("Loading…") }
                                all.isEmpty() -> item { EmptyState("No NPCs yet. Add the people your party will meet, with secrets you can reveal one at a time.") }
                                shown.isEmpty() -> item { EmptyState("Nothing matches \"${query.trim()}\".") }
                            }
                            shown.groupedByCampaign().forEach { (campaign, group) ->
                                item(key = "h" + group.first().campaignId) { SectionHeader(campaign, "${group.size}") }
                                items(group, key = { "n" + it.id }) { n ->
                                    GmRow(n.name, n.roleLine(), n.shownName?.takeIf { n.nameHidden }?.let { "Party knows them as \"$it\"" }, n.tag()) { editingNpc = n }
                                }
                            }
                        }
                        GmTab.Encounters -> {
                            val all = encounters
                            val shown = all.orEmpty().filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
                            when {
                                all == null -> item { MutedText("Loading…") }
                                all.isEmpty() -> item { EmptyState("No encounters here yet. Prepare fights you can reuse, then add a copy to any of your campaigns.") }
                                shown.isEmpty() -> item { EmptyState("Nothing matches \"${query.trim()}\".") }
                            }
                            items(shown, key = { "e" + it.id }) { e ->
                                GmRow(e.name, LiveSessionLogic.monsterSummary(e.monsters), LiveSessionLogic.encounterLootLine(e), null) { openEncounter = e }
                            }
                        }
                        GmTab.Monsters -> {
                            val all = monsters
                            val shown = all.orEmpty().matchingMonsters(query)
                            when {
                                all == null -> item { MutedText("Loading…") }
                                all.isEmpty() -> item { EmptyState("No monsters yet. Save your own here, or with \"Save for reuse\" when you prepare an encounter.") }
                                shown.isEmpty() -> item { EmptyState("Nothing matches \"${query.trim()}\".") }
                            }
                            items(shown, key = { "m" + it.id }) { m ->
                                GmRow(m.name, m.statLine(), usedInEncounters(m.usedIn), null) { editingMonster = m }
                            }
                        }
                    }
                }
                PrimaryButton(
                    when (tab) { GmTab.Items -> "New item"; GmTab.Npcs -> "New NPC"; GmTab.Encounters -> "New encounter"; GmTab.Monsters -> "New monster" },
                    onClick = {
                        when (tab) {
                            GmTab.Items -> creatingItem = true
                            // Into the campaign the GM came from, if any; otherwise kept here until they're needed.
                            GmTab.Npcs -> editingNpc = Npc(campaignId = campaigns.firstOrNull { it.id == defaultCampaignId }?.id)
                            GmTab.Encounters -> editingEncounter = PreparedEncounter(0, null, "")
                            GmTab.Monsters -> editingMonster = Monster(hp = 0)
                        }
                    },
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        if (creatingItem) {
            ItemFormSheet(
                onDismiss = { creatingItem = false },
                onConfirm = { item, _ ->
                    creatingItem = false
                    scope.launch {
                        if (inventory.createNewItem(null, item, Instant.now().epochSecond) == 0) toast("Couldn't create ${item.name}") else refresh()
                    }
                },
                offerLibrary = false,
            )
        }

        editingItem?.let { libraryItem ->
            LibraryItemEditor(
                item = libraryItem,
                campaigns = campaigns,
                onDismiss = { editingItem = null },
                onSave = { edited ->
                    editingItem = null
                    scope.launch {
                        inventory.updateItem(libraryItem.id, edited, Instant.now().epochSecond)?.let { toast(it) }
                        refresh()
                    }
                },
                onAddTo = { campaign ->
                    scope.launch {
                        val error = inventory.addLibraryItemToCampaign(libraryItem.id, campaign.id)
                        toast(error ?: "Added to ${campaign.name}")
                        refresh()
                    }
                },
                onDelete = {
                    editingItem = null
                    scope.launch {
                        if (!inventory.deleteItem(libraryItem.id)) toast("Couldn't delete it")
                        refresh()
                    }
                },
            )
        }

        editingNpc?.let { npc ->
            NpcEditor(
                initial = npc,
                campaigns = campaigns,
                monsters = monsters.orEmpty(),
                onDismiss = { editingNpc = null },
                onChanged = { scope.launch { refresh() } },
                allowNoCampaign = true,
            )
        }

        editingEncounter?.let { e ->
            PreparedEncounterDialog(
                initial = e,
                lootChoices = emptyList(),
                npcs = emptyList(),
                monsters = monsters.orEmpty(),
                onDismiss = { editingEncounter = null },
                onSave = { draft ->
                    scope.launch {
                        val error = saveEncounter(prep, gm, null, e.id, draft)
                        if (error == null) { editingEncounter = null; refresh() } else toast(error)
                    }
                },
            )
        }

        openEncounter?.let { e ->
            LibraryEncounterSheet(
                encounter = e,
                campaigns = campaigns,
                onDismiss = { openEncounter = null },
                onEdit = { openEncounter = null; editingEncounter = e },
                onAddTo = { campaign ->
                    scope.launch {
                        toast(prep.copyToCampaign(e.id, campaign.id) ?: "Added a copy to ${campaign.name}")
                    }
                },
                onDelete = {
                    openEncounter = null
                    scope.launch { prep.delete(e.id)?.let { toast(it) }; refresh() }
                },
            )
        }

        editingMonster?.let { monster ->
            MonsterEditor(
                initial = monster,
                onDismiss = { editingMonster = null },
                onChanged = { scope.launch { refresh() } },
                library = monsters.orEmpty(),
            )
        }
    }
}

/** A row in a GM tools list: initial tile, name, detail lines and an optional tag. */
@Composable
internal fun GmRow(title: String, detail: String, extra: String?, tag: String?, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, role = Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InitialTile(title, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(title, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                MutedText(detail)
                extra?.let { MutedText(it) }
            }
            tag?.let { Text(it, color = AppColors.GoldLight, fontSize = 12.sp) }
        }
    }
}

/**
 * An encounter kept in GM tools: what's in it, a copy into any of the GM's campaigns (the original stays here for
 * reuse), and edit or delete.
 */
@Composable
private fun LibraryEncounterSheet(
    encounter: PreparedEncounter,
    campaigns: List<GmCampaign>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onAddTo: (GmCampaign) -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    LazyFormSheet(title = encounter.name, onDismiss = onDismiss, confirmText = "Edit", onConfirm = onEdit, dismissText = "Close") {
        item { BodyText(LiveSessionLogic.monsterSummary(encounter.monsters)) }
        LiveSessionLogic.encounterLootLine(encounter)?.let { line -> item { Text(line, color = AppColors.Gold, fontSize = 13.sp) } }
        if (!encounter.notes.isNullOrBlank()) item { MutedText(encounter.notes) }
        item { SectionHeader("Add to a campaign") }
        item { MutedText("Each campaign gets its own copy to change, with NPCs and items from that campaign. This one stays here.") }
        if (campaigns.isEmpty()) item { MutedText("You don't have any campaigns yet.") }
        items(campaigns, key = { "c" + it.id }) { campaign ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(campaign.name, color = AppColors.Text, modifier = Modifier.weight(1f))
                TextButton(onClick = { onAddTo(campaign) }) { Text("Add", color = AppColors.Gold) }
            }
        }
        item { TextButton(onClick = { confirmDelete = true }) { Text("Delete from GM tools", color = AppColors.DangerText) } }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${encounter.name}?") },
            text = { Text("Copies already in a campaign stay where they are.") },
            confirmButton = { Button(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep it") } },
        )
    }
}

/** Edits a library item, adds it to a campaign, or deletes it from the library. */
@Composable
private fun LibraryItemEditor(
    item: LibraryItemResponse,
    campaigns: List<GmCampaign>,
    onDismiss: () -> Unit,
    onSave: (InventoryItem) -> Unit,
    onAddTo: (GmCampaign) -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    ItemFormSheet(
        onDismiss = onDismiss,
        onConfirm = { edited, _ -> onSave(edited) },
        initial = InventoryItem(
            name = item.itemName,
            description = item.itemDescription.orEmpty(),
            detail = item.itemDetail.orEmpty(),
            itemType = ItemType.fromValue(item.itemType),
            details = item.details ?: com.tudorEnterprises.bagofholding.dataModels.ItemDetails(),
        ),
        offerLibrary = false,
        isLibrary = true,
        extra = {
            SectionHeader("Your campaigns")
            if (campaigns.isEmpty()) MutedText("You don't have any campaigns yet.")
            campaigns.forEach { campaign ->
                val has = campaign.name in item.usedIn.orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(campaign.name, color = AppColors.Text)
                        MutedText(if (has) "Has a copy" else "Not in this campaign")
                    }
                    // Its own width: a filling button would leave the name no room (#220).
                    SecondaryButton(if (has) "Add another" else "Add", onClick = { onAddTo(campaign) }, fill = false, modifier = Modifier.padding(start = 12.dp))
                }
            }
            TextButton(onClick = { confirmDelete = true }) { Text("Delete from library", color = AppColors.DangerText) }
        },
    )
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${item.itemName} from your library?") },
            text = { Text("Copies already in a campaign stay where they are.") },
            confirmButton = { Button(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep it") } },
        )
    }
}

/** The four GM tools lists, loaded together. */
private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
