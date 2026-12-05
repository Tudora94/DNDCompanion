package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.dataModels.KnownNpc
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.AlertDialog
import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.AddButton
import com.tudorEnterprises.bagofholding.dataModels.tag
import com.tudorEnterprises.bagofholding.dataModels.JournalTag
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.ui.navigation.PlayerBottomNav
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.dataModels.JournalEntry
import com.tudorEnterprises.bagofholding.dataStorage.JournalSqlActivity
import com.tudorEnterprises.bagofholding.networking.JournalHttp
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The campaign journal: DM session recaps and player notes. Anyone in the campaign can add an entry; only its author
 * can edit or delete it. Entries are cached so the journal can be read offline, and refreshed every 5 seconds.
 */
@Composable
fun CampaignJournalScreen(navController: NavController, campaignId: Int, campaignName: String) {
    val context = LocalContext.current
    val journalSql = remember { JournalSqlActivity(context) }
    val myUserId = remember { SecureStorage.getUserId(context).toIntOrNull() ?: 0 }
    val scope = rememberCoroutineScope()

    DndApplicationTheme {
        val entries by journalSql.getEntries(campaignId).collectAsStateWithLifecycle(initialValue = emptyList())

        // null: no dialog. An entry with id 0: a new entry. Otherwise: editing that entry.
        var editing by remember { mutableStateOf<JournalEntry?>(null) }
        var message by remember { mutableStateOf<String?>(null) }
        var confirmDelete by remember { mutableStateOf<JournalEntry?>(null) }
        val snackbar = remember { SnackbarHostState() }
        var showNpcs by remember { mutableStateOf(false) }
        var knownNpcs by remember { mutableStateOf<List<KnownNpc>?>(null) }

        suspend fun refresh() {
            JournalHttp(context).getJournal(campaignId)?.let { journalSql.replaceEntries(campaignId, it) }
            GmHttp(context).getKnownNpcs(campaignId)?.let { knownNpcs = it }
        }

        LaunchedEffect(campaignId) {
            while (true) {
                refresh()
                delay(5000)
            }
        }

        fun submit(action: suspend (JournalHttp) -> String?) {
            scope.launch {
                val error = action(JournalHttp(context))
                if (error == null) {
                    editing = null
                    message = null
                    refresh()
                } else {
                    message = error
                }
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = { PlayerBottomNav(navController, PlayerTab.Journal, campaignId = campaignId) }
        ) { innerPadding ->
            Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                ScreenHeader(
                    "Journal",
                    campaignName,
                    Modifier.padding(horizontal = 16.dp),
                    onBack = { navController.navigateUp() },
                    actions = {
                        AddButton(
                            "New entry",
                            onClick = { editing = JournalEntry(campaignId = campaignId, sessionDate = LocalDate.now().toString()); message = null },
                        )
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    AppChip("Entries", selected = !showNpcs, onClick = { showNpcs = false })
                    AppChip("NPCs" + (knownNpcs?.size?.let { " ($it)" } ?: ""), selected = showNpcs, onClick = { showNpcs = true })
                }
                if (showNpcs) {
                    KnownNpcList(knownNpcs, Modifier.weight(1f))
                } else {
                    JournalEntryList(
                        entries = entries,
                        myUserId = myUserId,
                        onEdit = { editing = it; message = null },
                        onDelete = { confirmDelete = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        confirmDelete?.let { entry ->
            AlertDialog(
                onDismissRequest = { confirmDelete = null },
                title = { Text("Delete \"${entry.title}\"?") },
                text = { Text("This removes the entry for everyone who could read it.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = null
                        scope.launch {
                            JournalHttp(context).deleteEntry(entry.id)?.let { snackbar.showSnackbar(it) }
                            refresh()
                        }
                    }) { Text("Delete", color = AppColors.DangerText) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
            )
        }

        editing?.let { entry ->
            JournalEntryDialog(
                initial = entry,
                message = message,
                onDismiss = { editing = null; message = null },
                onSave = { title, date, body, shared ->
                    val updateTime = Instant.now().epochSecond
                    submit { http ->
                        if (entry.id == 0) http.createEntry(campaignId, title, body, date, shared, updateTime)
                        else http.updateEntry(entry.id, title, body, date, shared, updateTime)
                    }
                },
                onDelete = if (entry.id == 0) null else { { submit { it.deleteEntry(entry.id) } } }
            )
        }
    }
}

/** The people the party has met: the name they know, the description and any secrets the GM has revealed. */
@Composable
internal fun KnownNpcList(npcs: List<KnownNpc>?, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            npcs == null -> item { MutedText("Loading…") }
            npcs.isEmpty() -> item { EmptyState("No one yet. People the party meets show up here once the GM introduces them.") }
        }
        items(npcs.orEmpty(), key = { "npc" + it.id }) { npc ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text(npc.name, style = HeadingStyle.copy(fontSize = 17.sp))
                if (!npc.description.isNullOrBlank()) BodyText(npc.description)
                npc.sections.orEmpty().forEach { section ->
                    SectionHeader(section.title)
                    BodyText(section.body)
                }
            }
        }
    }
}

@Composable
internal fun JournalEntryList(
    entries: List<JournalEntry>,
    myUserId: Int,
    onEdit: (JournalEntry) -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (JournalEntry) -> Unit = {},
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (entries.isEmpty()) {
            item {
                EmptyState("Nothing here yet. Add a recap of the last session, or a note to remember for next time.")
            }
        }
        items(entries, key = { it.id }) { entry ->
            JournalEntryCard(entry, isMine = entry.authorUserId == myUserId, onEdit = { onEdit(entry) }, onDelete = { onDelete(entry) })
        }
    }
}

@Composable
private fun JournalEntryCard(entry: JournalEntry, isMine: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(entry.title, style = HeadingStyle.copy(fontSize = 17.sp), modifier = Modifier.weight(1f))
            if (isMine) {
                TextButton(onClick = onEdit) { Text("Edit", color = AppColors.Gold) }
                TextButton(onClick = onDelete) { Text("Delete", color = AppColors.DangerText) }
            }
        }
        val byline = buildList {
            add(entry.sessionDate)
            add(if (entry.isDmEntry) "${entry.authorName.orEmpty()} (GM)" else entry.authorName.orEmpty())
        }.filter { it.isNotBlank() }.joinToString(" · ")
        Row(verticalAlignment = Alignment.CenterVertically) {
            MutedText(byline, Modifier.weight(1f))
            val tag = entry.tag()
            Tag(tag.label, if (tag == JournalTag.MyNote) TagStyle.Muted else TagStyle.Info)
        }
        if (!entry.body.isNullOrBlank()) {
            BodyText(entry.body, Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun JournalEntryDialog(
    initial: JournalEntry,
    message: String?,
    onDismiss: () -> Unit,
    onSave: (title: String, sessionDate: String, body: String, isShared: Boolean) -> Unit,
    onDelete: (() -> Unit)?
) {
    var title by remember { mutableStateOf(initial.title) }
    var date by remember { mutableStateOf(initial.sessionDate) }
    var body by remember { mutableStateOf(initial.body.orEmpty()) }
    var shared by remember { mutableStateOf(initial.isShared) }

    LazyFormSheet(
        title = if (initial.id == 0) "New journal entry" else "Edit journal entry",
        onDismiss = onDismiss,
        confirmText = "Save",
        onConfirm = { onSave(title.trim(), date.trim(), body, shared) },
        confirmEnabled = title.isNotBlank(),
    ) {
        item {
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 255) title = it },
                label = { Text("Title (e.g. Session 12: The Sunken Temple)") },
                shape = RoundedCornerShape(12.dp),
                colors = appFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = date,
                onValueChange = { if (it.length <= 10) date = it },
                label = { Text("Session date (yyyy-mm-dd)") },
                shape = RoundedCornerShape(12.dp),
                colors = appFieldColors(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("What happened") },
                shape = RoundedCornerShape(12.dp),
                colors = appFieldColors(),
                minLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    BodyText("Share with the party")
                    MutedText(if (shared) "Everyone in the campaign can read this." else "Only you can see this.")
                }
                Switch(
                    checked = shared,
                    onCheckedChange = { shared = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AppColors.OnGold,
                        checkedTrackColor = AppColors.Gold,
                        uncheckedThumbColor = AppColors.Muted,
                        uncheckedTrackColor = AppColors.Card,
                        uncheckedBorderColor = AppColors.Border,
                    )
                )
            }
        }
        if (message != null) {
            item { Text(message, color = AppColors.Error) }
        }
        if (onDelete != null) {
            item {
                TextButton(onClick = onDelete) {
                    Text("Delete entry", color = AppColors.Error)
                }
            }
        }

    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Journal")
@Composable
internal fun JournalEntryListPreview() {
    DndApplicationTheme {
        JournalEntryList(
            entries = listOf(
                JournalEntry(1, 1, 10, "Sam", true, "Session 2: Into the Deep", "The party descended into the flooded crypt and met the drowned priest.", "2026-11-24", true),
                JournalEntry(2, 1, 11, "Alice", false, "Bob owes me 5gp", "", "2026-11-24", false),
                JournalEntry(3, 1, 12, "Bob", false, "Map of the temple", "North door is trapped. Don't touch the blue tiles.", "2026-11-17", true)
            ),
            myUserId = 11,
            onEdit = {}
        )
    }
}
