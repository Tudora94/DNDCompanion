package com.tudorEnterprises.bagofholding.ui.dialogs

import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.objects.SrdItems
import com.tudorEnterprises.bagofholding.objects.SrdItemRepository
import com.tudorEnterprises.bagofholding.objects.SrdItemKind
import com.tudorEnterprises.bagofholding.objects.SrdItem
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.ChargeRecovery
import com.tudorEnterprises.bagofholding.dataModels.ItemCategory
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.dataModels.UseEffect
import com.tudorEnterprises.bagofholding.dataModels.cleaned
import com.tudorEnterprises.bagofholding.dataModels.requests.NewItemSection
import com.tudorEnterprises.bagofholding.objects.InventoryItem
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.FormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.SwitchRow
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/**
 * The GM's form for a new item, or for editing one ([initial] set). On a new item in a campaign,
 * [offerLibrary] shows "Also save to my library". Secret sections are only added here for a new item;
 * an existing item's sections are managed on its page.
 */
@Composable
fun ItemFormSheet(
    onDismiss: () -> Unit,
    onConfirm: (item: InventoryItem, saveToLibrary: Boolean) -> Unit,
    initial: InventoryItem? = null,
    offerLibrary: Boolean = true,
    /** Editing a library item: copies already in campaigns don't change. */
    isLibrary: Boolean = false,
    /** Extra content at the end, such as a library item's campaign and delete actions. */
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val isEdit = initial != null
    var item by remember { mutableStateOf(initial ?: InventoryItem()) }
    var saveToLibrary by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun close() {
        keyboardController?.hide()
        focusManager.clearFocus()
        onDismiss()
    }

    FormSheet(
        title = if (isEdit) "Edit item" else "New inventory item",
        onDismiss = { close() },
        confirmText = if (isEdit) "Save" else "Create",
        onConfirm = {
            onConfirm(item.copy(details = item.details.cleaned(refill = !isEdit)), saveToLibrary)
            close()
        },
        confirmEnabled = item.name.isNotBlank(),
    ) {
        if (!isEdit) SrdItemSearch { picked -> item = SrdItems.toInventoryItem(picked, item) }
        ItemFormFields(item, isEdit, keepReveal = isEdit && !initial?.details?.shownName.isNullOrBlank()) { item = it }
        if (!isEdit) {
            SecretSections(item) { item = it }
            if (offerLibrary) {
                SwitchRow(
                    label = "Also save to my library",
                    note = "So you can add it to other campaigns later.",
                    checked = saveToLibrary,
                    onCheckedChange = { saveToLibrary = it },
                )
            }
        } else if (isLibrary) {
            MutedText("Changes apply to copies you add from now on. Copies already in a campaign stay as they are.")
        } else {
            MutedText("Changes show for whoever holds this item. Secret sections stay as they are; manage them on the item's page.")
        }
        extra()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemFormFields(item: InventoryItem, isEdit: Boolean, keepReveal: Boolean, onChange: (InventoryItem) -> Unit) {
    val details = item.details
    fun set(d: ItemDetails) = onChange(item.copy(details = d))

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ItemType.entries.forEach { type ->
            AppChip(label = type.label, selected = item.itemType == type, onClick = { onChange(item.copy(itemType = type)) })
        }
    }
    AppTextField(
        value = item.name,
        onValueChange = { if (it.length <= 38) onChange(item.copy(name = it)) },
        label = "Item name",
    )
    Column {
        AppTextField(
            value = details.shownName ?: "",
            onValueChange = { if (it.length <= 38) set(details.copy(shownName = it, nameRevealed = if (keepReveal) details.nameRevealed else it.isBlank())) },
            label = "Players see it as (optional)",
        )
        MutedText("For an unidentified item, e.g. \"Plain silver ring\". Players see this name until you reveal the real one.")
    }

    PickerChips("Category", ItemCategory.entries.map { it.value to it.label }, details.category) { set(details.copy(category = it)) }
    PickerChips("Rarity", ItemRarity.entries.map { it.value to it.label }, details.rarity) { set(details.copy(rarity = it)) }
    SwitchRow(label = "Needs attunement", checked = details.attunement, onCheckedChange = { set(details.copy(attunement = it)) })

    when (ItemCategory.fromValue(details.category)) {
        ItemCategory.Weapon -> {
            AppTextField(value = details.damage ?: "", onValueChange = { if (it.length <= 50) set(details.copy(damage = it)) }, label = "Damage (e.g. 1d8 slashing)")
            AppTextField(value = details.properties ?: "", onValueChange = { if (it.length <= 255) set(details.copy(properties = it)) }, label = "Properties (e.g. Versatile, Finesse)")
            PickerChips("Magic bonus", MAGIC_BONUSES.map { it to if (it == 0) "None" else "+$it" }, details.magicBonus) { set(details.copy(magicBonus = it ?: 0)) }
        }
        ItemCategory.Armour -> NumberField("Armour class", details.armorClass) { set(details.copy(armorClass = it)) }
        ItemCategory.Consumable -> {
            PickerChips("When used", UseEffect.entries.map { it.value to it.label }, details.useEffect) { set(details.copy(useEffect = it ?: 0)) }
            if (details.useEffect != UseEffect.None.value) {
                AppTextField(value = details.useRoll ?: "", onValueChange = { if (it.length <= 50) set(details.copy(useRoll = it)) }, label = "Roll or amount (e.g. 2d4+2)")
            }
        }
        else -> {}
    }

    SectionHeader("Charges")
    NumberField("Max charges (leave empty for none)", details.maxCharges) {
        set(details.copy(maxCharges = it, charges = if (isEdit) details.charges?.coerceAtMost(it ?: 0) else it))
    }
    if ((details.maxCharges ?: 0) > 0) {
        PickerChips("Recharges", ChargeRecovery.entries.map { it.value to it.label }, details.chargeRecovery) { set(details.copy(chargeRecovery = it ?: 0)) }
    }

    AppTextField(
        value = item.description,
        onValueChange = { if (it.length <= 255) onChange(item.copy(description = it)) },
        label = "Flavour text",
        singleLine = false,
    )
    AppTextField(
        value = item.detail,
        onValueChange = { onChange(item.copy(detail = it)) },
        label = "Rules text",
        singleLine = false,
    )
}

/**
 * "Start from the SRD" (#137): search the SRD equipment and magic items and fill the form in from a match, which
 * the GM can then change. Loaded with [SrdItemRepository] (cached for offline use).
 */
@Composable
private fun SrdItemSearch(onPick: (SrdItem) -> Unit) {
    val context = LocalContext.current
    val all by produceState<List<SrdItem>?>(null) { value = SrdItemRepository.load(context) }
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppTextField(value = query, onValueChange = { query = it.take(40) }, label = "Start from the SRD (e.g. Potion of Healing)")
        val loaded = all
        when {
            query.isBlank() -> picked?.let { MutedText("Filled in from $it (SRD 5.2.1). Change anything you like.") }
                ?: MutedText("Or fill in everything yourself below.")
            loaded == null -> MutedText("Loading the SRD items…")
            loaded.isEmpty() -> MutedText("Couldn't load the SRD items. They need the internet once; after that they work offline.")
            else -> {
                val (matches, more) = SrdItems.search(loaded, query)
                if (matches.isEmpty()) MutedText("No SRD items match \"${query.trim()}\".")
                matches.forEach { m ->
                    AppCard(Modifier.fillMaxWidth(), onClick = { onPick(m); picked = m.name; query = "" }, role = Role.Button) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(m.name, color = AppColors.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Tag(m.kind.tag, if (m.kind == SrdItemKind.MagicItem) TagStyle.Gold else TagStyle.Muted)
                        }
                        if (m.line.isNotBlank()) MutedText(m.line)
                    }
                }
                if (more) MutedText("Keep typing to narrow these down.")
            }
        }
    }
}

/** A magic weapon's bonus to attack and damage rolls (#221). */
private val MAGIC_BONUSES = listOf(0, 1, 2, 3)

/** One-of chips; tapping the picked one clears it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickerChips(title: String, options: List<Pair<Int, String>>, picked: Int?, onPick: (Int?) -> Unit) {
    Column {
        SectionHeader(title)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                AppChip(label = label, selected = picked == value, onClick = { onPick(if (picked == value) null else value) })
            }
        }
    }
}

/** A whole-number field; empty means null. */
@Composable
private fun NumberField(label: String, value: Int?, onChange: (Int?) -> Unit) {
    var text by remember { mutableStateOf(value?.toString() ?: "") }
    AppTextField(
        value = text,
        onValueChange = { input ->
            val digits = input.filter { it.isDigit() }.take(4)
            text = digits
            onChange(digits.toIntOrNull())
        },
        label = label,
        keyboardType = KeyboardType.Number,
    )
}

@Composable
private fun SecretSections(item: InventoryItem, onChange: (InventoryItem) -> Unit) {
    Column {
        SectionHeader("Secret sections")
        MutedText("Hidden from players until you reveal them from the item's page.")
    }
    item.sections.forEachIndexed { index, section ->
        SecretSectionFields(
            section = section,
            onChange = { updated -> onChange(item.copy(sections = item.sections.toMutableList().also { it[index] = updated })) },
            onRemove = { onChange(item.copy(sections = item.sections.toMutableList().also { it.removeAt(index) })) },
        )
    }
    TextButton(onClick = { onChange(item.copy(sections = item.sections + NewItemSection())) }) {
        Text("+ Add secret section")
    }
}

@Composable
private fun SecretSectionFields(
    section: NewItemSection,
    onChange: (NewItemSection) -> Unit,
    onRemove: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppTextField(
                value = section.title,
                onValueChange = { if (it.length <= 255) onChange(section.copy(title = it)) },
                label = "Title (e.g. Curse)",
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRemove) {
                Icon(imageVector = Icons.Default.Delete, contentDescription = "Remove section", tint = AppColors.Muted)
            }
        }
        AppTextField(
            value = section.body,
            onValueChange = { onChange(section.copy(body = it)) },
            label = "What it reveals",
            singleLine = false,
        )
    }
}

@Preview
@Composable
private fun ItemFormSheetPreview() {
    DndApplicationTheme { ItemFormSheet({}, { _, _ -> }) }
}
