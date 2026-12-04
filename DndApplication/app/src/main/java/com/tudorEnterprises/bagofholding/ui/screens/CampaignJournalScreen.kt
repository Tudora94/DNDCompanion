package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.dataModels.JournalEntry
import com.tudorEnterprises.bagofholding.dataStorage.JournalSqlActivity
import com.tudorEnterprises.bagofholding.networking.JournalHttp
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import com.tudorEnterprises.bagofholding.ui.navigation.GetAppBarTopLoggedIn
import com.tudorEnterprises.bagofholding.ui.navigation.GetBottomAppBar
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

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

        suspend fun refresh() {
            JournalHttp(context).getJournal(campaignId)?.let { journalSql.replaceEntries(campaignId, it) }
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
            topBar = { GetAppBarTopLoggedIn(navController) },
            bottomBar = { GetBottomAppBar() }
        ) { innerPadding ->
            Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                Text(
                    text = "Journal for $campaignName",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 12.dp, top = 16.dp, end = 12.dp)
                )
                JournalEntryList(
                    entries = entries,
                    myUserId = myUserId,
                    onEdit = { editing = it; message = null },
                    modifier = Modifier.weight(1f)
                )
                ElevatedButton(
                    onClick = { editing = JournalEntry(campaignId = campaignId, sessionDate = LocalDate.now().toString()); message = null },
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    Text("New entry")
                }
            }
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

@Composable
internal fun JournalEntryList(
    entries: List<JournalEntry>,
    myUserId: Int,
    onEdit: (JournalEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (entries.isEmpty()) {
            item {
                Text(
                    "Nothing here yet. Add a recap of the last session, or a note to remember for next time.",
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
        items(entries, key = { it.id }) { entry ->
            JournalEntryCard(entry, isMine = entry.authorUserId == myUserId, onEdit = { onEdit(entry) })
        }
    }
}

@Composable
private fun JournalEntryCard(entry: JournalEntry, isMine: Boolean, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(entry.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (isMine) {
                    TextButton(onClick = onEdit) { Text("Edit") }
                }
            }
            val byline = buildList {
                add(entry.sessionDate)
                add(if (entry.isDmEntry) "${entry.authorName.orEmpty()} (GM)" else entry.authorName.orEmpty())
                if (!entry.isShared) add("Private")
            }.filter { it.isNotBlank() }.joinToString(" · ")
            Text(byline, style = MaterialTheme.typography.bodySmall)
            if (!entry.body.isNullOrBlank()) {
                Text(entry.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            }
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0) "New journal entry" else "Edit journal entry") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= 255) title = it },
                        label = { Text("Title (e.g. Session 12: The Sunken Temple)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = date,
                        onValueChange = { if (it.length <= 10) date = it },
                        label = { Text("Session date (yyyy-mm-dd)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("What happened") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Share with the party", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (shared) "Everyone in the campaign can read this." else "Only you can see this.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(checked = shared, onCheckedChange = { shared = it })
                    }
                }
                if (message != null) {
                    item { Text(message, color = MaterialTheme.colorScheme.error) }
                }
                if (onDelete != null) {
                    item {
                        TextButton(onClick = onDelete) {
                            Text("Delete entry", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = {
            ElevatedButton(onClick = { onSave(title.trim(), date.trim(), body, shared) }, enabled = title.isNotBlank()) {
                Text("Save")
            }
        },
        dismissButton = { ElevatedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Preview(showBackground = true, name = "Journal")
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
