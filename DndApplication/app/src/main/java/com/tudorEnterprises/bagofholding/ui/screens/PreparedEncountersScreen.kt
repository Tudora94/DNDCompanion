package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.dataModels.statLine
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.Monster
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import com.tudorEnterprises.bagofholding.objects.SrdMonsters
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.dataModels.PreparedLoot
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.networking.PrepHttp
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic.MonsterDraft
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import androidx.compose.ui.text.input.KeyboardType
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.InfoChip
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.dialogs.EncounterLibrarySheet
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.components.goldButtonColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import kotlinx.coroutines.launch

/** An unassigned campaign item that can be set aside as loot. */
internal data class LootChoice(val itemId: Int, val name: String, val itemType: Int)

/**
 * The GM's prepared encounters for a campaign: fights built ahead of a session (monsters, notes and loot to hand out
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
        var npcs by remember { mutableStateOf<List<Npc>>(emptyList()) }
        var monsters by remember { mutableStateOf<List<Monster>>(emptyList()) }
        val gm = remember { GmHttp(context) }
        // null: no dialog; an encounter with id 0: a new one.
        var editing by remember { mutableStateOf<PreparedEncounter?>(null) }
        var confirmDelete by remember { mutableStateOf<PreparedEncounter?>(null) }
        var fromGmTools by remember { mutableStateOf(false) }

        suspend fun refresh() {
            http.getEncounters(campaignId)?.let { encounters = it }
            gm.getNpcs()?.let { all -> npcs = all.filter { it.campaignId == campaignId } }
            gm.getMonsters()?.let { monsters = it }
            // Loot can be any of the campaign's items that nobody holds yet.
            InventoryHttp(context).getItemsForCampaign(campaignId)?.let { items ->
                loot = items.filter { it.playerId == null }.map { LootChoice(it.id, it.itemName, it.itemType) }
            }
        }
        LaunchedEffect(campaignId) { refresh() }

        Scaffold(
            contentWindowInsets = ScreenInsets,
            snackbarHost = { SnackbarHost(snackbar) }
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                ScreenHeader("Prepared encounters", subtitle = campaignName, modifier = Modifier.padding(horizontal = 16.dp), onBack = { navController.navigateUp() })
                PreparedEncounterList(
                    encounters = encounters,
                    onEdit = { editing = it },
                    onDelete = { confirmDelete = it },
                    modifier = Modifier.weight(1f)
                )
                // Encounters kept in GM tools, searchable here so they needn't be added from GM tools one by one (#238).
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    SecondaryButton("From GM tools", onClick = { fromGmTools = true }, modifier = Modifier.weight(1f))
                    PrimaryButton("New encounter", onClick = { editing = PreparedEncounter(0, campaignId, "") }, modifier = Modifier.weight(1f))
                }
            }
        }

        if (fromGmTools) {
            EncounterLibrarySheet(campaignId = campaignId, onDismiss = { fromGmTools = false }, onAdded = { scope.launch { refresh() } })
        }

        editing?.let { e ->
            PreparedEncounterDialog(
                initial = e,
                // Its own loot, plus everything else nobody holds that isn't set aside for another encounter.
                lootChoices = loot.filter { choice -> encounters.orEmpty().none { other -> other.id != e.id && other.loot.orEmpty().any { it.itemId == choice.itemId } } },
                npcs = npcs,
                monsters = monsters,
                onDismiss = { editing = null },
                onSave = { draft ->
                    scope.launch {
                        val error = saveEncounter(http, gm, campaignId, e.id, draft)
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
                    Button(colors = goldButtonColors(), onClick = {
                        confirmDelete = null
                        scope.launch { http.delete(e.id)?.let { snackbar.showSnackbar(it) }; refresh() }
                    }) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
            )
        }
    }
}

/** What the encounter form produces: custom monsters come with whether to save them for reuse. */
internal data class EncounterDraft(
    val name: String,
    val notes: String,
    val picked: List<NewMonster>,
    val custom: List<Pair<NewMonster, Boolean>>,
    val lootIds: List<Int>,
    val lootGold: Int,
)

/**
 * Saves an encounter, in a campaign or (with [campaignId] null) in GM tools. "Save for reuse" monsters go to the
 * library first, then the encounter uses them from there. Returns null on success, otherwise a message.
 */
internal suspend fun saveEncounter(http: PrepHttp, gm: GmHttp, campaignId: Int?, id: Int, draft: EncounterDraft): String? {
    val toSave = mutableListOf<NewMonster>()
    for ((monster, reuse) in draft.custom) {
        if (!reuse) { toSave += monster; continue }
        val (monsterId, failed) = gm.saveMonster(Monster(name = monster.name, shownName = monster.shownName, hp = monster.hp, armorClass = monster.armorClass, initiativeBonus = monster.initiativeBonus))
        if (failed != null) return failed
        toSave += monster.copy(monsterId = monsterId)
    }
    return http.save(campaignId, id, draft.name, draft.notes, draft.picked + toSave, draft.lootIds, draft.lootGold)
}

@Composable
internal fun PreparedEncounterList(encounters: List<PreparedEncounter>?, onEdit: (PreparedEncounter) -> Unit, onDelete: (PreparedEncounter) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            encounters == null -> item { MutedText("Loading…") }
            encounters.isEmpty() -> item {
                EmptyState("Nothing prepared yet. Build a fight before the session and start it in one tap at the table.")
            }
        }
        items(encounters.orEmpty(), key = { it.id }) { e ->
            AppCard(Modifier.fillMaxWidth(), onClick = { onEdit(e) }, role = Role.Button) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.name.uppercase(), style = HeadingStyle.copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
                    if (e.timesRun > 0) InfoChip("Run ${e.timesRun}×", color = AppColors.Muted)
                }
                BodyText(LiveSessionLogic.monsterSummary(e.monsters), Modifier.padding(top = 4.dp))
                e.monsters.orEmpty().filter { !it.shownName.isNullOrBlank() }.takeIf { it.isNotEmpty() }?.let { covered ->
                    MutedText("Players see " + covered.joinToString(", ") { "${it.name} as \"${it.shownName}\"" })
                }
                LiveSessionLogic.encounterLootLine(e)?.let { Text(it, fontSize = 13.sp, color = AppColors.Gold) }
                if (!e.notes.isNullOrBlank()) MutedText(e.notes)
                Row {
                    TextButton(onClick = { onEdit(e) }) { Text("Edit", color = AppColors.Gold) }
                    TextButton(onClick = { onDelete(e) }) { Text("Delete", color = AppColors.Error) }
                }
            }
        }
    }
}

/**
 * The encounter form. One kept in GM tools ([PreparedEncounter.campaignId] null) has no NPCs or items: those belong to
 * a campaign, so they're added once it's copied into one. Gold works anywhere.
 */
@Composable
internal fun PreparedEncounterDialog(
    initial: PreparedEncounter,
    lootChoices: List<LootChoice>,
    npcs: List<Npc>,
    monsters: List<Monster>,
    onDismiss: () -> Unit,
    onSave: (EncounterDraft) -> Unit
) {
    val inCampaign = initial.campaignId != null
    var name by remember { mutableStateOf(initial.name) }
    var notes by remember { mutableStateOf(initial.notes.orEmpty()) }
    // NPCs and library monsters are picked; custom ones are typed in rows.
    var picked by remember { mutableStateOf(initial.monsters.orEmpty().filter(LiveSessionLogic::isLinked)) }
    var rows by remember { mutableStateOf(initial.monsters.orEmpty().filterNot(LiveSessionLogic::isLinked).map(LiveSessionLogic::toDraft)) }
    var choosing by remember { mutableStateOf(false) }
    // One search over NPCs, your monsters and the SRD's; "Mine only" leaves the SRD out (#134).
    var query by remember { mutableStateOf("") }
    var mineOnly by remember { mutableStateOf(false) }
    val srdMonsters = rememberSrdMonsters()
    var copied by remember { mutableStateOf(listOf<Monster>()) }
    var copying by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosenLoot by remember { mutableStateOf(initial.loot.orEmpty().map { it.itemId }.toSet()) }
    var gold by remember { mutableStateOf(if (initial.lootGold > 0) initial.lootGold.toString() else "") }
    var error by remember { mutableStateOf<String?>(null) }

    LazyFormSheet(
        title = if (initial.id == 0) "New encounter" else "Edit encounter",
        onDismiss = onDismiss,
        confirmText = "Save",
        onConfirm = {
            val typed = rows.filter { it.name.isNotBlank() || it.hp.isNotBlank() }
            val parsed = typed.map { LiveSessionLogic.parseMonster(it) }
            val firstError = parsed.firstNotNullOfOrNull { it.second }
            when {
                name.isBlank() -> error = "Give the encounter a name"
                firstError != null -> error = firstError
                (gold.toIntOrNull() ?: 0) > 1_000_000 -> error = "Gold can be up to 1,000,000 gp"
                else -> onSave(EncounterDraft(name.trim(), notes, picked, parsed.mapIndexedNotNull { i, p -> p.first?.let { it to typed[i].saveForReuse } }, chosenLoot.toList(), gold.toIntOrNull() ?: 0))
            }
        },
    ) {
        item { OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, label = { Text("Name (e.g. Drowned Crypt)") }, singleLine = true, colors = appFieldColors(), modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes for you") }, minLines = 2, colors = appFieldColors(), modifier = Modifier.fillMaxWidth()) }
        item { SectionHeader(if (inCampaign) "Monsters and NPCs" else "Monsters") }
        itemsIndexed(picked) { i, m ->
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold)
                        MutedText(pickedDetail(m, npcs))
                    }
                    if (m.npcId == null) {
                        TextButton(onClick = { picked = LiveSessionLogic.changeCount(picked, i, -1) }) { Text("−", color = AppColors.Gold, fontSize = 18.sp) }
                        Text("${m.count}", color = AppColors.Text)
                        TextButton(onClick = { picked = LiveSessionLogic.changeCount(picked, i, 1) }, enabled = m.count < 20) { Text("+", color = AppColors.Gold, fontSize = 18.sp) }
                    } else {
                        TextButton(onClick = { picked = LiveSessionLogic.changeCount(picked, i, -1) }) { Text("Remove", color = AppColors.Gold) }
                    }
                }
            }
        }
        item {
            // Done choosing is a gold button so it reads as one (#218); it's repeated after the lists below.
            if (choosing) PrimaryButton("Done choosing", onClick = { choosing = false })
            else TextButton(onClick = { choosing = true }) { Text(if (inCampaign) "+ Find NPCs and monsters" else "+ Find monsters", color = AppColors.Gold) }
        }
        if (choosing) {
            val q = query.trim()
            item { MonsterSearchBar(query, { query = it }, mineOnly, { mineOnly = it }, label = if (inCampaign) "Search NPCs and monsters" else "Search monsters") }
            val npcMatches = if (inCampaign) LiveSessionLogic.searchNpcs(npcs, q) else emptyList()
            if (inCampaign) item { SectionHeader("Your NPCs") }
            if (inCampaign && npcs.isEmpty()) item { MutedText("No NPCs in this campaign yet. Add them in GM tools.") }
            else if (inCampaign && npcMatches.isEmpty()) item { MutedText("No NPC matches \"$q\".") }
            if (inCampaign) items(npcMatches, key = { "npc" + it.id }) { n ->
                val added = picked.any { it.npcId == n.id }
                PickRow(n.name, n.statLine(), if (added) "Added" else "Add", enabled = !added) {
                    picked = LiveSessionLogic.addPicked(picked, NewMonster(n.name, n.currentHp, n.armorClass, n.initiativeBonus, 1, npcId = n.id))
                }
            }
            val found = SrdMonsters.search((monsters + copied).distinctBy { it.id }, srdMonsters, q, mineOnly)
            item { SectionHeader("Your monsters") }
            if (monsters.isEmpty() && copied.isEmpty()) item { MutedText("Your monster library is empty. Search the SRD above, add monsters in GM tools, or save a custom one below for reuse.") }
            else if (found.mine.isEmpty()) item { MutedText("None of yours match \"$q\".") }
            items(found.mine, key = { "mon" + it.id }) { m ->
                PickRow(m.name, m.statLine(), "Add") {
                    picked = LiveSessionLogic.addPicked(picked, NewMonster(m.name, m.hp, m.armorClass, m.initiativeBonus, 1, shownName = m.shownName, monsterId = m.id))
                }
            }
            if (found.srd.isNotEmpty()) item { SectionHeader("SRD monsters") }
            items(found.srd, key = { "srd" + it.key }) { m ->
                SrdMonsterRow(m, copying = copying == m.key) {
                    if (copying != null) return@SrdMonsterRow
                    copying = m.key
                    scope.launch {
                        val (saved, failed) = copySrdMonster(context, m)
                        copying = null
                        if (saved == null) error = failed
                        else {
                            copied = copied + saved
                            picked = LiveSessionLogic.addPicked(picked, NewMonster(saved.name, saved.hp, saved.armorClass, saved.initiativeBonus, 1, monsterId = saved.id))
                        }
                    }
                }
            }
            if (!mineOnly && q.isNotEmpty() && found.srd.isEmpty() && srdMonsters.isNotEmpty()) item { MutedText("No SRD monster matches \"$q\".") }
            srdSearchNote(q, mineOnly, found.srd.size, found.moreSrd, srdMonsters.isNotEmpty())?.let { item { MutedText(it) } }
            // Also at the end, so finishing doesn't mean scrolling back up the sheet (#218).
            item { PrimaryButton("Done choosing", onClick = { choosing = false }) }
        }
        item { SectionHeader("Custom monsters") }
        monsterRowsEditor(rows, onRows = { rows = it }, minRows = 0, withLibraryOptions = true)
        item { SectionHeader("Loot to hand out afterwards") }
        item {
            Column {
                AppTextField(gold, { v -> gold = v.filter { it.isDigit() }.take(7) }, "Gold (gp)", keyboardType = KeyboardType.Number)
                MutedText("When the fight ends it's ready to split in the Loot tab. Nothing is given out until you confirm.")
            }
        }
        if (!inCampaign) item { MutedText("Items and NPCs can be added once the encounter is in a campaign.") }
        else if (lootChoices.isEmpty()) item { MutedText("No unassigned items. Create items from the campaign's inventory first.") }
        items(lootChoices, key = { "loot" + it.itemId }) { choice ->
            val on = choice.itemId in chosenLoot
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { chosenLoot = if (on) chosenLoot - choice.itemId else chosenLoot + choice.itemId }) {
                Checkbox(
                    checked = on,
                    onCheckedChange = { chosenLoot = if (it) chosenLoot + choice.itemId else chosenLoot - choice.itemId },
                    colors = CheckboxDefaults.colors(checkedColor = AppColors.Gold, checkmarkColor = AppColors.OnGold, uncheckedColor = AppColors.Outline)
                )
                Column {
                    BodyText(choice.name)
                    MutedText(ItemType.fromValue(choice.itemType).label)
                }
            }
        }
        error?.let { item { Text(it, color = AppColors.Error) } }
    }
}

/** A picked monster's detail line: an NPC's HP now (what they'd come in on) or a library monster's stats. */
private fun pickedDetail(m: NewMonster, npcs: List<Npc>): String {
    val npc = m.npcId?.let { id -> npcs.firstOrNull { it.id == id } }
    return when {
        npc != null -> "NPC · comes in on HP ${npc.currentHp} of ${npc.maxHp}"
        m.npcId != null -> "NPC · HP ${m.hp}"
        else -> "From your monsters · AC ${m.armorClass} · HP ${m.hp}" + (m.shownName?.takeIf { it.isNotBlank() }?.let { " · seen as $it" } ?: "")
    }
}

@Composable
private fun PickRow(title: String, detail: String, action: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            BodyText(title)
            MutedText(detail)
        }
        TextButton(onClick = onClick, enabled = enabled) { Text(action, color = if (enabled) AppColors.Gold else AppColors.Muted) }
    }
}

/** In a live session: pick a prepared encounter to start, or set up a custom fight. */
@Composable
internal fun StartCombatChooser(encounters: List<PreparedEncounter>, onPrepared: (PreparedEncounter) -> Unit, onCustom: () -> Unit, onDismiss: () -> Unit) {
    LazyFormSheet(
        title = "Start combat",
        onDismiss = onDismiss,
        confirmText = "Custom fight…",
        onConfirm = onCustom,
    ) {
        items(encounters, key = { it.id }) { e ->
            AppCard(Modifier.fillMaxWidth(), onClick = { onPrepared(e) }, role = Role.Button) {
                Text(e.name, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                MutedText(LiveSessionLogic.monsterSummary(e.monsters))
                if (!e.notes.isNullOrBlank()) MutedText(e.notes)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Prepared encounters")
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
