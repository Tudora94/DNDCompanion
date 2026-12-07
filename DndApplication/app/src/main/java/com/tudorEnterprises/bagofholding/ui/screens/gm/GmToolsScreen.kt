package com.tudorEnterprises.bagofholding.ui.screens.gm

import com.tudorEnterprises.bagofholding.constants.LIVE_SESSION_TAB_KEY
import com.tudorEnterprises.bagofholding.ui.screens.GmSessionBar
import com.tudorEnterprises.bagofholding.ui.screens.GmTab as LiveTab
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import android.widget.Toast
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
import com.tudorEnterprises.bagofholding.ui.dialogs.matching
import com.tudorEnterprises.bagofholding.ui.dialogs.usedInLine
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.launch
import java.time.Instant

enum class GmTab(val key: String, val label: String) {
    Items("items", "Items"), Npcs("npcs", "NPCs"), Monsters("monsters", "Monsters");

    companion object {
        fun fromKey(key: String): GmTab = entries.firstOrNull { it.key == key } ?: Items
    }
}

/**
 * GM tools: the GM's item library, NPCs (grouped by campaign) and monster library, each with search.
 * [defaultCampaignId] is where a new NPC goes unless the GM picks another campaign.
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
        var library by remember { mutableStateOf<List<LibraryItemResponse>?>(null) }
        var npcs by remember { mutableStateOf<List<Npc>?>(null) }
        var monsters by remember { mutableStateOf<List<Monster>?>(null) }
        var campaigns by remember { mutableStateOf<List<GmCampaign>>(emptyList()) }
        var failed by remember { mutableStateOf(false) }
        // Editors: null = closed; an id of 0 = a new one.
        var editingItem by remember { mutableStateOf<LibraryItemResponse?>(null) }
        var creatingItem by remember { mutableStateOf(false) }
        var editingNpc by remember { mutableStateOf<Npc?>(null) }
        var editingMonster by remember { mutableStateOf<Monster?>(null) }

        suspend fun refresh() {
            val l = inventory.getLibrary(); val n = gm.getNpcs(); val m = gm.getMonsters()
            failed = l == null || n == null || m == null
            l?.let { library = it }; n?.let { npcs = it }; m?.let { monsters = it }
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                    GmTab.entries.forEach { t -> AppChip(label = t.label, selected = t == tab, onClick = { tab = t; query = "" }) }
                }
                AppTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = when (tab) { GmTab.Items -> "Search items"; GmTab.Npcs -> "Search by name or place"; GmTab.Monsters -> "Search monsters" },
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
                            val shown = all.orEmpty().matching(query)
                            when {
                                all == null -> item { MutedText("Loading…") }
                                all.isEmpty() -> item { EmptyState("No library items yet. Items you create here can be added to any of your campaigns.") }
                                shown.isEmpty() -> item { EmptyState("Nothing matches \"${query.trim()}\".") }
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
                    when (tab) { GmTab.Items -> "New item"; GmTab.Npcs -> "New NPC"; GmTab.Monsters -> "New monster" },
                    enabled = tab != GmTab.Npcs || campaigns.isNotEmpty(),
                    onClick = {
                        when (tab) {
                            GmTab.Items -> creatingItem = true
                            GmTab.Npcs -> editingNpc = Npc(campaignId = campaigns.firstOrNull { it.id == defaultCampaignId }?.id ?: campaigns.first().id)
                            GmTab.Monsters -> editingMonster = Monster(hp = 0)
                        }
                    },
                    modifier = Modifier.padding(16.dp),
                )
                if (tab == GmTab.Npcs && campaigns.isEmpty() && npcs != null) {
                    MutedText("Create a campaign first: NPCs belong to one.", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
                }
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
            )
        }

        editingMonster?.let { monster ->
            MonsterEditor(
                initial = monster,
                onDismiss = { editingMonster = null },
                onChanged = { scope.launch { refresh() } },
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
                    // Its own width: SecondaryButton fills the row by default, which left the name no room (#220).
                    SecondaryButton(if (has) "Add another" else "Add", onClick = { onAddTo(campaign) }, modifier = Modifier.padding(start = 12.dp).width(IntrinsicSize.Max))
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
