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
    var message by remember { mutableStateOf<String?>(null) }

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
                message?.let { Text(it, color = AppColors.GoldLight, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        val list = items
        when {
            failed -> item { EmptyState("Couldn't load your library. Check your connection and try again.") }
            list == null -> item { MutedText("Loading…") }
            list.isEmpty() -> item { EmptyState("Your library is empty. Turn on \"Also save to my library\" when you create an item.") }
            else -> {
                val shown = list.filtered(filter)
                if (shown.isEmpty()) item { NoLibraryMatches(filter, onClear = { filter = filter.clearedChips() }) }
                items(shown, key = { it.id }) { libraryItem ->
                    LibraryItemRow(libraryItem, adding = busyId == libraryItem.id, enabled = busyId == null) {
                        busyId = libraryItem.id
                        scope.launch {
                            val error = http.addLibraryItemToCampaign(libraryItem.id, campaignId)
                            busyId = null
                            if (error == null) {
                                message = "Added ${libraryItem.itemName}."
                                onAdded(libraryItem.itemName)
                                items = http.getLibrary() ?: items
                            } else {
                                message = error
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
internal fun LibraryItemRow(item: LibraryItemResponse, adding: Boolean, enabled: Boolean, onAdd: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.itemName, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                item.details?.summary()?.takeIf { it.isNotEmpty() }?.let { MutedText(it) }
                MutedText(usedInLine(item.usedIn))
            }
            SecondaryButton(
                text = if (adding) "Adding…" else "Add",
                enabled = enabled,
                onClick = onAdd,
                fill = false,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
