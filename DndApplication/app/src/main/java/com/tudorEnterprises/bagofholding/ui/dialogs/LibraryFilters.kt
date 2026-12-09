package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.ItemCategory
import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.dataModels.responses.LibraryItemResponse
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

/** What the GM is looking for in their item library. A null type, category or rarity means "All". */
data class LibraryFilter(
    val query: String = "",
    val type: ItemType? = null,
    val category: ItemCategory? = null,
    val rarity: ItemRarity? = null,
) {
    /** True when a chip is set; the search box doesn't count. */
    val hasChips: Boolean get() = type != null || category != null || rarity != null

    /** The same search with every chip back at "All". */
    fun clearedChips(): LibraryFilter = LibraryFilter(query = query)
}

/**
 * Library items that match the search and every chip. A category or rarity filter leaves out items that have none,
 * since a GM asking for "Rare" doesn't want items nobody gave a rarity.
 */
fun List<LibraryItemResponse>.filtered(filter: LibraryFilter): List<LibraryItemResponse> =
    matching(filter.query).filter { item ->
        (filter.type == null || ItemType.fromValue(item.itemType) == filter.type) &&
            (filter.category == null || item.details?.category == filter.category.value) &&
            (filter.rarity == null || item.details?.rarity == filter.rarity.value)
    }

/**
 * The Type, Category and Rarity chips for the item library, each row starting with "All". Each row scrolls sideways,
 * so the three stay three lines high on a small phone. Shared by "From my library" and the GM tools Items tab (#234).
 */
@Composable
fun LibraryFilterChips(filter: LibraryFilter, onChange: (LibraryFilter) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChipRow("Type", ItemType.entries, filter.type, { it.label }) { onChange(filter.copy(type = it)) }
        ChipRow("Category", ItemCategory.entries, filter.category, { it.label }) { onChange(filter.copy(category = it)) }
        ChipRow("Rarity", ItemRarity.entries, filter.rarity, { it.label }) { onChange(filter.copy(rarity = it)) }
    }
}

/** Shown when the library has items but the search and chips hide them all. */
@Composable
fun NoLibraryMatches(filter: LibraryFilter, onClear: () -> Unit) = NoMatches("library items", filter.query, filter.hasChips, onClear)

/** "No [what] match these filters." with Clear filters, or "No [what] match "…"." when only the search is set. */
@Composable
internal fun NoMatches(what: String, query: String, hasChips: Boolean, onClear: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyState(
            if (hasChips) "No $what match these filters."
            else "No $what match \"${query.trim()}\".",
        )
        if (hasChips) {
            SecondaryButton("Clear filters", onClick = onClear, fill = false, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** A titled row of one-of chips, starting with "All" (null). Tapping the picked chip goes back to "All". */
@Composable
internal fun <T> ChipRow(title: String, options: List<T>, picked: T?, label: (T) -> String, onPick: (T?) -> Unit) {
    Column {
        Text(title.uppercase(), style = LabelStyle, modifier = Modifier.padding(bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            AppChip("All", selected = picked == null, onClick = { onPick(null) })
            options.forEach { option ->
                // Tapping the picked chip again goes back to "All".
                AppChip(label(option), selected = picked == option, onClick = { onPick(if (picked == option) null else option) })
            }
        }
    }
}
