package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.ui.components.FormSheet
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.requests.NewItemSection
import com.tudorEnterprises.bagofholding.objects.InventoryItem
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateInventoryItemDialog(
    onDismiss: () -> Unit,
    onConfirm: (InventoryItem) -> Unit
) {
    var inventoryItem by remember { mutableStateOf(InventoryItem()) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun close() {
        keyboardController?.hide()
        focusManager.clearFocus()
        onDismiss()
    }

    FormSheet(
        title = "New inventory item",
        onDismiss = { close() },
        confirmText = "Create",
        onConfirm = {
            onConfirm(inventoryItem)
            close()
        },
        confirmEnabled = inventoryItem.name.isNotBlank(),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ItemType.entries.forEach { type ->
                AppChip(
                    label = type.label,
                    selected = inventoryItem.itemType == type,
                    onClick = { inventoryItem = inventoryItem.copy(itemType = type) }
                )
            }
        }
        OutlinedTextField(
            value = inventoryItem.name,
            onValueChange = {
                if (it.length <= 38) {
                    inventoryItem = inventoryItem.copy(name = it)
                }
            },
            label = { Text("Item name") },
            colors = appFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = inventoryItem.description,
            onValueChange = {
                if (it.length <= 255) {
                    inventoryItem = inventoryItem.copy(description = it)
                }
            },
            label = { Text("Description") },
            colors = appFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = inventoryItem.detail,
            onValueChange = { inventoryItem = inventoryItem.copy(detail = it) },
            label = { Text("Details") },
            colors = appFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Column {
            SectionHeader("Secret sections")
            MutedText("Hidden from players until you reveal them from the item's page.")
        }
        inventoryItem.sections.forEachIndexed { index, section ->
            SecretSectionFields(
                section = section,
                onChange = { updated ->
                    inventoryItem = inventoryItem.copy(
                        sections = inventoryItem.sections.toMutableList().also { it[index] = updated }
                    )
                },
                onRemove = {
                    inventoryItem = inventoryItem.copy(
                        sections = inventoryItem.sections.toMutableList().also { it.removeAt(index) }
                    )
                }
            )
        }
        TextButton(onClick = {
            inventoryItem = inventoryItem.copy(sections = inventoryItem.sections + NewItemSection())
        }) {
            Text("+ Add secret section")
        }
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
            OutlinedTextField(
                value = section.title,
                onValueChange = { if (it.length <= 255) onChange(section.copy(title = it)) },
                label = { Text("Title (e.g. Curse)") },
                colors = appFieldColors(),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRemove) {
                Icon(imageVector = Icons.Default.Delete, contentDescription = "Remove section", tint = AppColors.Muted)
            }
        }
        OutlinedTextField(
            value = section.body,
            onValueChange = { onChange(section.copy(body = it)) },
            label = { Text("What it reveals") },
            colors = appFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Preview
@Composable
private fun GetCampaignDialog() {
    DndApplicationTheme { CreateInventoryItemDialog({}, {}) }
}
