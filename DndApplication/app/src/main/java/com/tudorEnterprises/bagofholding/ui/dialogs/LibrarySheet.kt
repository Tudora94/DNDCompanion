package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.responses.LibraryItemResponse
import com.tudorEnterprises.bagofholding.dataModels.summary
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import kotlinx.coroutines.launch

/** Library items whose name or text contains [query], ignoring case. */
fun List<LibraryItemResponse>.matching(query: String): List<LibraryItemResponse> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter { item ->
        listOfNotNull(item.itemName, item.details?.shownName, item.itemDescription).any { it.contains(q, ignoreCase = true) }
    }
}

/** "Used in Lost Mine, Frostmaw" or "Not in any campaign yet". */
fun usedInLine(usedIn: List<String>?): String =
    if (usedIn.isNullOrEmpty()) "Not in any campaign yet" else "Used in " + usedIn.joinToString(", ")

/** "12 items", or "Showing 3 of 12" when the search or chips hide some. [noun] is singular: "item", "NPC". */
fun libraryCountLine(shown: Int, total: Int, noun: String = "item"): String = when {
    shown == total -> if (total == 1) "1 $noun" else "$total ${noun}s"
    else -> "Showing $shown of $total"
}

/** What happened the last time the GM tapped Add on a row: shown on that row, where they're looking (#234). */
data class AddOutcome(val added: Boolean, val text: String)

/**
 * The GM's item library: pick an item to copy into [campaignId]. The copy starts with its secret sections hidden,
 * its charges full and, if it has a "players see it as" name, unidentified. [onAdded] runs after each add.
 */
@Composable
fun LibrarySheet(campaignId: Int, onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    val context = LocalContext.current
    val http = remember { InventoryHttp(context) }
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LibraryItemResponse>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(LibraryFilter()) }
    var busyId by remember { mutableStateOf<Int?>(null) }
    var outcomes by remember { mutableStateOf<Map<Int, AddOutcome>>(emptyMap()) }

    LaunchedEffect(Unit) {
        items = http.getLibrary()
        failed = items == null
    }

    LazyFormSheet(title = "From my library", onDismiss = onDismiss, confirmText = null, onConfirm = {}, dismissText = "Done") {
        item {
            Column {
                MutedText("Items you've saved to your library. Adding one puts a fresh copy in this campaign.")
                AppTextField(value = filter.query, onValueChange = { filter = filter.copy(query = it) }, label = "Search", modifier = Modifier.padding(top = 8.dp))
                LibraryFilterChips(filter, onChange = { filter = it }, modifier = Modifier.padding(top = 8.dp))
            }
        }
        val list = items
        when {
            failed -> item { EmptyState("Couldn't load your library. Check your connection and try again.") }
            list == null -> item { MutedText("Loading…") }
            list.isEmpty() -> item { EmptyState("Your library is empty. Turn on \"Also save to my library\" when you create an item.") }
            else -> {
                val shown = list.filtered(filter)
                item { MutedText(libraryCountLine(shown.size, list.size)) }
                if (shown.isEmpty()) item { NoLibraryMatches(filter, onClear = { filter = filter.clearedChips() }) }
                items(shown, key = { it.id }) { libraryItem ->
                    LibraryItemRow(
                        libraryItem,
                        adding = busyId == libraryItem.id,
                        enabled = busyId == null,
                        outcome = outcomes[libraryItem.id],
                    ) {
                        busyId = libraryItem.id
                        scope.launch {
                            val error = http.addLibraryItemToCampaign(libraryItem.id, campaignId)
                            busyId = null
                            outcomes = outcomes + (libraryItem.id to (error?.let { AddOutcome(false, it) } ?: AddOutcome(true, "Added to this campaign.")))
                            if (error == null) {
                                onAdded(libraryItem.itemName)
                                // Refreshes "Used in …" so the row shows this campaign.
                                items = http.getLibrary() ?: items
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One library item: its name, summary and "Used in …" on the left, and an Add button sized to its text on the right.
 * The button mustn't fill the row, or the text gets no width and can't be seen (#234).
 */
@Composable
internal fun LibraryItemRow(
    item: LibraryItemResponse,
    adding: Boolean,
    enabled: Boolean,
    outcome: AddOutcome? = null,
    onAdd: () -> Unit,
) = LibraryRow(item.itemName, listOfNotNull(item.details?.summary(), usedInLine(item.usedIn)), adding, enabled, outcome, onAdd)

/**
 * A row to add something from a library: [title] and its [lines] on the left, Add on the right, and the last add's
 * result under the lines. Used for items, and NPCs and encounters kept in GM tools (#238).
 */
@Composable
internal fun LibraryRow(
    title: String,
    lines: List<String>,
    adding: Boolean,
    enabled: Boolean,
    outcome: AddOutcome?,
    onAdd: () -> Unit,
) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                lines.filter { it.isNotBlank() }.forEach { MutedText(it) }
                outcome?.let {
                    Text(it.text, color = if (it.added) AppColors.GoldLight else AppColors.Error, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            SecondaryButton(
                text = when {
                    adding -> "Adding…"
                    outcome?.added == true -> "Add another"
                    else -> "Add"
                },
                enabled = enabled,
                onClick = onAdd,
                fill = false,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
