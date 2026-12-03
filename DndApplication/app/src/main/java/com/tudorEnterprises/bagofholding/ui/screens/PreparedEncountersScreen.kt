package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.dataModels.PreparedLoot
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.networking.PrepHttp
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.MonsterDraft
import com.tudorEnterprises.bagofholding.ui.navigation.GetAppBarTopLoggedIn
import com.tudorEnterprises.bagofholding.ui.navigation.GetBottomAppBar
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.launch

/** An unassigned campaign item that can be set aside as loot. */
internal data class LootChoice(val itemId: Int, val name: String, val itemType: Int)

/**
 * The DM's prepared encounters for a campaign: fights built ahead of a session (monsters, notes and loot to hand out
 * afterwards). In a live session, "Start combat" offers these.
 */
@Composable
fun PreparedEncountersScreen(navController: NavController, campaignId: Int, campaignName: String) {
    val context = LocalContext.current
    val http = remember { PrepHttp(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    DndApplicationTheme {
        var encounters by remember { mutableStateOf<List<PreparedEncounter>?>(null) }
        var loot by remember { mutableStateOf<List<LootChoice>>(emptyList()) }
        // null: no dialog; an encounter with id 0: a new one.
        var editing by remember { mutableStateOf<PreparedEncounter?>(null) }
        var confirmDelete by remember { mutableStateOf<PreparedEncounter?>(null) }

        suspend fun refresh() {
            http.getEncounters(campaignId)?.let { encounters = it }
            // Loot can be any of the campaign's items that nobody holds yet.
            InventoryHttp(context).getItemsForCampaign(campaignId)?.let { items ->
                loot = items.filter { it.playerId == null }.map { LootChoice(it.id, it.itemName, it.itemType) }
            }
        }
        LaunchedEffect(campaignId) { refresh() }

        Scaffold(
            topBar = { GetAppBarTopLoggedIn(navController) },
            bottomBar = { GetBottomAppBar() },
            snackbarHost = { SnackbarHost(snackbar) }
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                Text("Prepared encounters", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 12.dp, top = 16.dp, end = 12.dp))
                Text(campaignName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
                PreparedEncounterList(
                    encounters = encounters,
                    onEdit = { editing = it },
                    onDelete = { confirmDelete = it },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { editing = PreparedEncounter(0, campaignId, "") },
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) { Text("New encounter") }
            }
        }

        editing?.let { e ->
            PreparedEncounterDialog(
                initial = e,
                // Its own loot, plus everything else nobody holds that isn't set aside for another encounter.
                lootChoices = loot.filter { choice -> encounters.orEmpty().none { other -> other.id != e.id && other.loot.orEmpty().any { it.itemId == choice.itemId } } },
                onDismiss = { editing = null },
                onSave = { name, notes, monsters, lootIds ->
                    scope.launch {
                        val error = http.save(campaignId, e.id, name, notes, monsters, lootIds)
                        if (error == null) { editing = null; refresh() } else snackbar.showSnackbar(error)
                    }
                }
            )
        }

        confirmDelete?.let { e ->
            AlertDialog(
                onDismissRequest = { confirmDelete = null },
                title = { Text("Delete ${e.name}?") },
                text = { Text("Its loot goes back to the campaign's unassigned items.") },
                confirmButton = {
                    Button(onClick = {
                        confirmDelete = null
                        scope.launch { http.delete(e.id)?.let { snackbar.showSnackbar(it) }; refresh() }
                    }) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
internal fun PreparedEncounterList(encounters: List<PreparedEncounter>?, onEdit: (PreparedEncounter) -> Unit, onDelete: (PreparedEncounter) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            encounters == null -> item { Text("Loading…", modifier = Modifier.padding(top = 12.dp)) }
            encounters.isEmpty() -> item {
                Text("Nothing prepared yet. Build a fight before the session and start it in one tap at the table.", fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 12.dp))
            }
        }
        items(encounters.orEmpty(), key = { it.id }) { e ->
            Card(Modifier.fillMaxWidth().clickable { onEdit(e) }) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (e.timesRun > 0) Text("Run ${e.timesRun}×", style = MaterialTheme.typography.labelMedium)
                    }
                    Text(LiveSessionLogic.monsterSummary(e.monsters), style = MaterialTheme.typography.bodyMedium)
                    if (!e.loot.isNullOrEmpty()) Text("Loot: " + e.loot.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodySmall)
                    if (!e.notes.isNullOrBlank()) Text(e.notes, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                    Row {
                        TextButton(onClick = { onEdit(e) }) { Text("Edit") }
                        TextButton(onClick = { onDelete(e) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreparedEncounterDialog(
    initial: PreparedEncounter,
    lootChoices: List<LootChoice>,
    onDismiss: () -> Unit,
    onSave: (name: String, notes: String, monsters: List<NewMonster>, lootIds: List<Int>) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var notes by remember { mutableStateOf(initial.notes.orEmpty()) }
    var rows by remember { mutableStateOf(initial.monsters.orEmpty().map(LiveSessionLogic::toDraft).ifEmpty { listOf(MonsterDraft()) }) }
    var chosenLoot by remember { mutableStateOf(initial.loot.orEmpty().map { it.itemId }.toSet()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0) "New encounter" else "Edit encounter") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, label = { Text("Name (e.g. Drowned Crypt)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes for you") }, minLines = 2, modifier = Modifier.fillMaxWidth()) }
                item { Text("Monsters", style = MaterialTheme.typography.labelLarge) }
                monsterRowsEditor(rows, onRows = { rows = it }, minRows = 0)
                item { Text("Loot to hand out afterwards", style = MaterialTheme.typography.labelLarge) }
                if (lootChoices.isEmpty()) item { Text("No unassigned items. Create items from the campaign's inventory first.", style = MaterialTheme.typography.bodySmall) }
                items(lootChoices, key = { "loot" + it.itemId }) { choice ->
                    val on = choice.itemId in chosenLoot
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { chosenLoot = if (on) chosenLoot - choice.itemId else chosenLoot + choice.itemId }) {
                        Checkbox(checked = on, onCheckedChange = { chosenLoot = if (it) chosenLoot + choice.itemId else chosenLoot - choice.itemId })
                        Column {
                            Text(choice.name)
                            Text(ItemType.fromValue(choice.itemType).label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = rows.filter { it.name.isNotBlank() || it.hp.isNotBlank() }.map { LiveSessionLogic.parseMonster(it) }
                val firstError = parsed.firstNotNullOfOrNull { it.second }
                when {
                    name.isBlank() -> error = "Give the encounter a name"
                    firstError != null -> error = firstError
                    else -> onSave(name.trim(), notes, parsed.mapNotNull { it.first }, chosenLoot.toList())
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** In a live session: pick a prepared encounter to start, or set up a custom fight. */
@Composable
internal fun StartCombatChooser(encounters: List<PreparedEncounter>, onPrepared: (PreparedEncounter) -> Unit, onCustom: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start combat") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(encounters, key = { it.id }) { e ->
                    Card(Modifier.fillMaxWidth().clickable { onPrepared(e) }) {
                        Column(Modifier.padding(12.dp)) {
                            Text(e.name, fontWeight = FontWeight.SemiBold)
                            Text(LiveSessionLogic.monsterSummary(e.monsters), style = MaterialTheme.typography.bodySmall)
                            if (!e.notes.isNullOrBlank()) Text(e.notes, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onCustom) { Text("Custom fight…") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Preview(showBackground = true, name = "Prepared encounters")
@Composable
internal fun PreparedEncounterListPreview() {
    DndApplicationTheme {
        PreparedEncounterList(
            encounters = listOf(
                PreparedEncounter(1, 1, "Drowned Crypt", "Flooded, knee-deep water", 1,
                    listOf(NewMonster("Skeleton", 13, 13, 2, 2), NewMonster("Drowned Priest", 27, 12, 0, 1)),
                    listOf(PreparedLoot(5, "Amulet of Whispers", 1), PreparedLoot(6, "Pouch of 30 gp"))),
                PreparedEncounter(2, 1, "Bandit ambush", "", 0, listOf(NewMonster("Bandit", 11, 12, 1, 4)))
            ),
            onEdit = {}, onDelete = {}
        )
    }
}
