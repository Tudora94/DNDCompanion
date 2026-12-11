package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.objects.CrBand
import com.tudorEnterprises.bagofholding.objects.RulesText
import com.tudorEnterprises.bagofholding.objects.SrdItem
import com.tudorEnterprises.bagofholding.objects.SrdItemBrowse
import com.tudorEnterprises.bagofholding.objects.SrdItemKind
import com.tudorEnterprises.bagofholding.objects.SrdItems
import com.tudorEnterprises.bagofholding.objects.SrdMonster
import com.tudorEnterprises.bagofholding.objects.SrdMonsterBrowse
import com.tudorEnterprises.bagofholding.objects.SrdMonsters
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import com.tudorEnterprises.bagofholding.ui.components.annotated
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

/** One SRD match in the quick search or the browser: name, tag, summary line. */
internal data class SrdRow(val key: String, val name: String, val line: String, val tag: String, val gold: Boolean)

/**
 * The top of a new item or monster form (#279): "Search the SRD" with its matches, a "Browse the SRD" button for ideas,
 * then a note that everything can be filled in by hand instead. [what] is "items" or "monsters", for the messages.
 */
@Composable
internal fun SrdSearchSection(
    what: String,
    loaded: Boolean?,
    query: String,
    onQuery: (String) -> Unit,
    matches: List<SrdRow>,
    more: Boolean,
    picked: String?,
    onPick: (String) -> Unit,
    onBrowse: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppTextField(value = query, onValueChange = { onQuery(it.take(40)) }, label = "Search the SRD")
        if (query.isNotBlank()) {
            when (loaded) {
                null -> MutedText("Loading the SRD $what…")
                false -> MutedText("Couldn't load the SRD $what. They need the internet once; after that they work offline.")
                true -> {
                    if (matches.isEmpty()) MutedText("No SRD $what match \"${query.trim()}\".")
                    matches.forEach { m -> SrdRowCard(m, onClick = { onPick(m.key) }) }
                    if (more) MutedText("Keep typing to narrow these down.")
                }
            }
        }
        SecondaryButton("Browse the SRD", onClick = onBrowse, enabled = loaded != false)
        MutedText(
            picked?.let { "Filled in from $it (SRD 5.2.1). Change anything you like." }
                ?: "Or fill in everything yourself below."
        )
    }
}

@Composable
private fun SrdRowCard(row: SrdRow, onClick: () -> Unit, expanded: Boolean = false, details: @Composable () -> Unit = {}) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, role = Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(row.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Tag(row.tag, if (row.gold) TagStyle.Gold else TagStyle.Muted)
        }
        if (row.line.isNotBlank()) MutedText(row.line)
        if (expanded) details()
    }
}

/** An SRD item as a row: tagged with its type, gold for magic items. */
internal fun SrdItem.toRow() = SrdRow(key, name, line, SrdItemBrowse.type(this), kind == SrdItemKind.MagicItem)

/** An SRD monster as a row; one the GM has already copied says so. */
internal fun SrdMonster.toRow(copied: Set<String>) = SrdRow(key, name, line, if (key in copied) "In your monsters" else "SRD", key !in copied)

/** One-of chips under a label; tapping the picked one clears it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChips(label: String, options: List<String>, picked: String?, onPick: (String?) -> Unit) {
    if (options.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label.uppercase(), style = LabelStyle)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o -> AppChip(label = o, selected = picked == o, onClick = { onPick(if (picked == o) null else o) }) }
        }
    }
}

@Composable
private fun RulesBlock(text: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RulesText.paragraphs(text).forEach { Text(annotated(it), color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp) }
    }
}

/**
 * The browser itself: a name filter, the [filters], a count, then the matching rows. Tapping a row opens its rules text
 * with "Use this", which picks it and closes the browser.
 */
@Composable
private fun SrdBrowseSheet(
    title: String,
    what: String,
    one: String,
    loaded: Boolean?,
    query: String,
    onQuery: (String) -> Unit,
    filters: @Composable () -> Unit,
    rows: List<SrdRow>,
    rulesText: (String) -> String,
    onUse: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var open by remember { mutableStateOf<String?>(null) }
    LazyFormSheet(title = title, onDismiss = onDismiss, confirmText = null, onConfirm = {}, dismissText = "Close") {
        item { AppTextField(value = query, onValueChange = { onQuery(it.take(40)) }, label = "Filter by name") }
        item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { filters() } }
        when (loaded) {
            null -> item { MutedText("Loading the SRD $what…") }
            false -> item { MutedText("Couldn't load the SRD $what. They need the internet once; after that they work offline.") }
            true -> {
                item { MutedText(if (rows.isEmpty()) "No SRD $what match these filters." else "${rows.size} SRD ${if (rows.size == 1) one else what}. Tap one to read it.") }
                items(rows, key = { it.key }) { row ->
                    val expanded = open == row.key
                    SrdRowCard(row, onClick = { open = if (expanded) null else row.key }, expanded = expanded) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            RulesBlock(rulesText(row.key))
                            PrimaryButton("Use this", onClick = { onUse(row.key) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                item { Text("Rules text from the SRD 5.2.1 (CC-BY-4.0).", color = AppColors.Dim, fontSize = 12.sp) }
            }
        }
    }
}

private val KIND_LABELS = mapOf(SrdItemKind.Equipment to "Equipment", SrdItemKind.MagicItem to "Magic items")

/** "Browse the SRD" for a new item: kind, type and rarity chips over every SRD item. */
@Composable
internal fun SrdItemBrowseSheet(all: List<SrdItem>?, onPick: (SrdItem) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<SrdItemKind?>(null) }
    var type by remember { mutableStateOf<String?>(null) }
    var rarity by remember { mutableStateOf<ItemRarity?>(null) }
    val items = all.orEmpty()
    val matches = SrdItemBrowse.filter(items, query, kind, type, rarity)
    val byKey = remember(items) { items.associateBy { it.key } }
    SrdBrowseSheet(
        title = "Browse SRD items", what = "items", one = "item",
        loaded = all?.let { it.isNotEmpty() },
        query = query, onQuery = { query = it },
        filters = {
            FilterChips("Kind", KIND_LABELS.values.toList(), kind?.let { KIND_LABELS[it] }) { picked ->
                kind = KIND_LABELS.entries.firstOrNull { it.value == picked }?.key
                if (type != null && type !in SrdItemBrowse.types(items, kind)) type = null
                if (kind == SrdItemKind.Equipment) rarity = null
            }
            FilterChips("Type", SrdItemBrowse.types(items, kind), type) { type = it }
            if (kind != SrdItemKind.Equipment) {
                FilterChips("Rarity (magic items)", ItemRarity.entries.map { it.label }, rarity?.label) { picked ->
                    rarity = ItemRarity.entries.firstOrNull { it.label == picked }
                }
            }
        },
        rows = matches.map { it.toRow() },
        rulesText = { key -> byKey[key]?.let { SrdItems.toInventoryItem(it).detail }.orEmpty() },
        onUse = { key -> byKey[key]?.let(onPick); onDismiss() },
        onDismiss = onDismiss,
    )
}

/** "Browse the SRD" for a new monster: CR, type and size chips over every SRD monster. */
@Composable
internal fun SrdMonsterBrowseSheet(all: List<SrdMonster>?, copied: Set<String>, onPick: (SrdMonster) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var band by remember { mutableStateOf<CrBand?>(null) }
    var type by remember { mutableStateOf<String?>(null) }
    var size by remember { mutableStateOf<String?>(null) }
    val monsters = all.orEmpty()
    val byKey = remember(monsters) { monsters.associateBy { it.key } }
    SrdBrowseSheet(
        title = "Browse SRD monsters", what = "monsters", one = "monster",
        loaded = all?.let { it.isNotEmpty() },
        query = query, onQuery = { query = it },
        filters = {
            FilterChips("Challenge rating", CrBand.entries.map { it.label }, band?.label) { picked -> band = CrBand.entries.firstOrNull { it.label == picked } }
            FilterChips("Type", SrdMonsterBrowse.types(monsters), type) { type = it }
            FilterChips("Size", SrdMonsterBrowse.SIZES, size) { size = it }
        },
        rows = SrdMonsterBrowse.filter(monsters, query, band, type, size).map { it.toRow(copied) },
        rulesText = { key -> byKey[key]?.let { SrdMonsters.statBlockText(it.data) }.orEmpty() },
        onUse = { key -> byKey[key]?.let(onPick); onDismiss() },
        onDismiss = onDismiss,
    )
}
