package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.requests.NewItemSection
import com.tudorEnterprises.bagofholding.objects.InventoryItem

@Composable
fun CreateInventoryItemDialog(
    onDismiss: () -> Unit,
    onConfirm: (InventoryItem) -> Unit
) {
    var inventoryItem by remember { mutableStateOf(InventoryItem()) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    AlertDialog(
        onDismissRequest = { onDismiss() },
        confirmButton = {
            ElevatedButton(onClick = {
                onConfirm(inventoryItem)
                keyboardController?.hide()
                focusManager.clearFocus()
                onDismiss()
            }
            ) {
                Text("Create")
            }
        },
        title = { Text("New inventory item") },
        text = {
            Box(modifier = Modifier.heightIn(max = 420.dp)) { // Limit height to enable scrolling
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ItemType.entries.forEach { type ->
                                FilterChip(
                                    selected = inventoryItem.itemType == type,
                                    onClick = { inventoryItem = inventoryItem.copy(itemType = type) },
                                    label = { Text(type.label) }
                                )
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = inventoryItem.name,
                            onValueChange = {
                                if (it.length <= 38) {
                                    inventoryItem = inventoryItem.copy(name = it)
                                }
                            },
                            label = { Text("Item Name") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = inventoryItem.description,
                            onValueChange = {
                                if (it.length <= 255) {
                                    inventoryItem = inventoryItem.copy(description = it)
                                }
                            },
                            label = { Text("Item Description") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = inventoryItem.detail,
                            onValueChange = { inventoryItem = inventoryItem.copy(detail = it) },
                            label = { Text("Item Details") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Column {
                            Text("Secret sections", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "Hidden from players until you reveal them from the item's page.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    itemsIndexed(inventoryItem.sections) { index, section ->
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
                    item {
                        TextButton(onClick = {
                            inventoryItem = inventoryItem.copy(sections = inventoryItem.sections + NewItemSection())
                        }) {
                            Text("+ Add secret section")
                        }
                    }
                }
            }

        },
        dismissButton = {
            ElevatedButton(onClick = {
                keyboardController?.hide()
                focusManager.clearFocus()
                onDismiss()
            }
            ) {
                Text("Cancel")
            }
        }
    )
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
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRemove) {
                Icon(imageVector = Icons.Default.Delete, contentDescription = "Remove section")
            }
        }
        OutlinedTextField(
            value = section.body,
            onValueChange = { onChange(section.copy(body = it)) },
            label = { Text("What it reveals") },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Preview
@Composable
private fun GetCampaignDialog() {
    CreateInventoryItemDialog({}, {})
}
