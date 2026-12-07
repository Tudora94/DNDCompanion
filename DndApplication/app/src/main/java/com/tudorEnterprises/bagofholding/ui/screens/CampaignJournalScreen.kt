package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.dataModels.JournalEntry
import com.tudorEnterprises.bagofholding.dataModels.JournalTag
import com.tudorEnterprises.bagofholding.dataModels.KnownNpc
import com.tudorEnterprises.bagofholding.dataModels.tag
import com.tudorEnterprises.bagofholding.dataStorage.JournalSqlActivity
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.networking.JournalHttp
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import com.tudorEnterprises.bagofholding.ui.components.AddButton
import com.tudorEnterprises.bagofholding.ui.components.AppSwitch
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.components.ConfirmDeleteDialog
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.navigation.PlayerBottomNav
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The campaign journal: GM session recaps and player notes. Anyone in the campaign can add an entry; only its author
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
            contentWindowInsets = ScreenInsets,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = { PlayerBottomNav(navController, PlayerTab.Journal, campaignId = campaignId) }
        ) { innerPadding ->
            JournalView(
                campaignName = campaignName,
                entries = entries,
                knownNpcs = knownNpcs,
                myUserId = myUserId,
                showNpcs = showNpcs,
                modifier = Modifier.padding(innerPadding),
                onBack = { navController.navigateUp() },
                onTab = { showNpcs = it },
                onNew = { editing = JournalEntry(campaignId = campaignId, sessionDate = LocalDate.now().toString()); message = null },
                onEdit = { editing = it; message = null },
                onDelete = { confirmDelete = it },
            )
        }

        confirmDelete?.let { entry ->
            ConfirmDeleteDialog(
                title = "Delete “${entry.title}”?",
                hint = if (entry.isShared) "The party can’t read it any more once it’s gone. This can’t be undone." else "This can’t be undone.",
                onDismiss = { confirmDelete = null },
                onConfirm = {
                    confirmDelete = null
                    scope.launch {
                        JournalHttp(context).deleteEntry(entry.id)?.let { snackbar.showSnackbar(it) }
                        refresh()
                    }
                },
            )
        }

        editing?.let { entry ->
            JournalEntrySheet(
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
            )
        }
    }
}

/**
 * The journal as the canvas lays it out: title and campaign with a gold +, Sessions / NPCs, then the cards.
 * The canvas also has a Quests tab; quests need the server to know an entry's kind, which is a separate change.
 */
@Composable
internal fun JournalView(
    campaignName: String,
    entries: List<JournalEntry>,
    knownNpcs: List<KnownNpc>?,
    myUserId: Int,
    showNpcs: Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onTab: (npcs: Boolean) -> Unit,
    onNew: () -> Unit,
    onEdit: (JournalEntry) -> Unit,
    onDelete: (JournalEntry) -> Unit,
) {
    Column(
        modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onBack != null) HeaderIconButton(CanvasIcons.Back, "Back", onBack)
            Column(Modifier.weight(1f)) {
                Text("Journal", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 1.3.sp, color = AppColors.GoldLight)
                if (campaignName.isNotBlank()) Text(campaignName, fontSize = 13.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!showNpcs) AddButton("New entry", onClick = onNew)
        }
        Segmented(
            listOf("Sessions", "NPCs" + (knownNpcs?.size?.takeIf { it > 0 }?.let { " ($it)" } ?: "")),
            selected = if (showNpcs) 1 else 0,
            quiet = true,
        ) { onTab(it == 1) }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showNpcs) {
                when {
                    knownNpcs == null -> item { MutedText("Loading…") }
                    knownNpcs.isEmpty() -> item { EmptyState("No one yet. People the party meets show up here once the GM introduces them.") }
                }
                items(knownNpcs.orEmpty(), key = { "npc" + it.id }) { npc -> KnownNpcCard(npc) }
            } else {
                if (entries.isEmpty()) {
                    item { EmptyState("Nothing here yet. Add a recap of the last session, or a note to remember for next time.") }
                }
                items(entries, key = { it.id }) { entry ->
                    JournalEntryCard(entry, isMine = entry.authorUserId == myUserId, onEdit = { onEdit(entry) }, onDelete = { onDelete(entry) })
                }
            }
        }
    }
}

private val EntryShape = RoundedCornerShape(14.dp)

@Composable
private fun EntryCard(title: String, meta: String, body: String?, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(EntryShape).background(AppColors.Card).border(1.dp, AppColors.Border, EntryShape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AppColors.Text, modifier = Modifier.weight(1f))
            if (meta.isNotBlank()) Text(meta, fontSize = 12.sp, color = AppColors.Muted, maxLines = 1)
        }
        if (!body.isNullOrBlank()) Text(body, fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Body)
        content()
    }
}

@Composable
private fun JournalEntryCard(entry: JournalEntry, isMine: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    EntryCard(entry.title, shortDate(entry.sessionDate), entry.body) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val tag = entry.tag()
            Tag(tag.label, if (tag == JournalTag.MyNote) TagStyle.Note else TagStyle.Info, outlined = false)
            // Someone else's entry says whose it is; the canvas only shows the player's own and the GM's.
            if (!isMine && !entry.isDmEntry && !entry.authorName.isNullOrBlank()) {
                Text(entry.authorName, fontSize = 12.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.weight(1f))
            if (isMine) {
                EntryAction("Edit", AppColors.Text, "Edit ${entry.title}", onEdit)
                EntryAction("Delete", AppColors.DangerText, "Delete ${entry.title}", onDelete)
            }
        }
    }
}

@Composable
private fun EntryAction(text: String, color: Color, description: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }.padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color) }
}

/** Someone the party has met: the name they know, the description, and what the GM has revealed. */
@Composable
private fun KnownNpcCard(npc: KnownNpc) {
    EntryCard(npc.name, "", npc.description) {
        npc.sections.orEmpty().forEach { section ->
            val shape = RoundedCornerShape(10.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape).background(AppColors.Info).border(1.dp, AppColors.InfoBorder, shape).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    section.title.takeIf { it.isNotBlank() }?.uppercase() ?: "REVEALED BY THE GM",
                    style = LabelStyle.copy(fontSize = 11.sp, color = AppColors.InfoText),
                )
                Text(section.body, fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Text)
            }
        }
        Row { Tag(JournalTag.SharedByGm.label, TagStyle.Info, outlined = false) }
    }
}

/** "2026-11-28" as the canvas writes it: "Nov 28". Anything else is shown as it is. */
internal fun shortDate(isoDate: String): String = try {
    LocalDate.parse(isoDate).format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))
} catch (e: Exception) {
    isoDate
}

@Composable
private fun JournalEntrySheet(
    initial: JournalEntry,
    message: String?,
    onDismiss: () -> Unit,
    onSave: (title: String, sessionDate: String, body: String, isShared: Boolean) -> Unit,
) {
    var title by remember { mutableStateOf(initial.title) }
    var date by remember { mutableStateOf(initial.sessionDate) }
    var body by remember { mutableStateOf(initial.body.orEmpty()) }
    var shared by remember { mutableStateOf(initial.isShared) }

    GmSheet(if (initial.id == 0) "New entry" else "Edit entry", onDismiss) {
        AppTextField(title, { if (it.length <= 255) title = it }, label = "Title", labelAbove = true)
        AppTextField(date, { if (it.length <= 10) date = it }, label = "Session date (yyyy-mm-dd)", labelAbove = true)
        Column {
            Text("NOTES", style = LabelStyle, modifier = Modifier.padding(bottom = 6.dp))
            OutlinedTextField(
                value = body, onValueChange = { body = it }, minLines = 3,
                placeholder = { Text("What happened? Who did you meet?", color = AppColors.Dim) },
                shape = RoundedCornerShape(12.dp), colors = appFieldColors(), modifier = Modifier.fillMaxWidth(),
            )
        }
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(AppColors.Background).border(1.dp, AppColors.Border, shape)
                .clickable(role = Role.Switch) { shared = !shared }.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Share with the party", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                Text(if (shared) "Everyone in the campaign can read this" else "Only you can see this", fontSize = 12.sp, color = AppColors.Muted)
            }
            AppSwitch(checked = shared, onCheckedChange = { shared = it })
        }
        if (message != null) Text(message, fontSize = 14.sp, color = AppColors.Warning)
        GoldAction(
            if (initial.id == 0) "Save entry" else "Save changes",
            { onSave(title.trim(), date.trim(), body, shared) },
            enabled = title.isNotBlank(),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Journal")
@Composable
internal fun JournalEntryListPreview() {
    DndApplicationTheme {
        JournalView(
            campaignName = "Crypt of the Ashen Saint",
            knownNpcs = emptyList(),
            showNpcs = false,
            onTab = {},
            onNew = {},
            onDelete = {},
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
