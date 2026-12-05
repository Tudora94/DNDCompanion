package com.tudorEnterprises.bagofholding.ui.navigation

import com.tudorEnterprises.bagofholding.dataStorage.tables.details
import com.tudorEnterprises.bagofholding.dataModels.summary
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.components.dashedBorder
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.dataStorage.tables.unrevealedCount
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/** An item in a list: tap to open; the GM also gets a delete button. Non-plain items show their type underneath. */
@Composable
fun GetInventoryButton(
    inventoryItem: InventoryItemData,
    onDelete: () -> Unit,
    navController: NavController,
    userRole: String,
    holderName: String? = null,
) {
    val type = ItemType.fromValue(inventoryItem.itemType)
    val isGm = userRole == UserRole.DUNGEON_MASTER.role
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            navController.navigate(
                Screen.InventoryItem.route + "/${inventoryItem.itemId}/$userRole" +
                    "?campaignId=${inventoryItem.campaignId}" +
                    "&characterId=${inventoryItem.characterId}"
            )
        },
        role = Role.Button,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 2.dp)) {
                Text(
                    inventoryItem.itemName,
                    color = AppColors.Text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val details = inventoryItem.details()
                val summary = listOfNotNull(type.label.takeIf { type != ItemType.ITEM }, details.summary().ifEmpty { null }).joinToString(" · ")
                if (summary.isNotEmpty()) MutedText(summary)
                if (isGm && details.isUnidentified) MutedText("Players see \"${details.shownName}\"")
                if (isGm) {
                    // Who has it: the GM's list mixes the party's items with ones not handed out yet.
                    if (inventoryItem.characterId == null) {
                        Text("Unassigned", color = AppColors.GoldLight, fontSize = 14.sp)
                    } else {
                        MutedText(holderName?.let { "Held by $it" } ?: "Held by a player")
                    }
                    val hidden = inventoryItem.unrevealedCount()
                    if (hidden > 0) {
                        Text(
                            "$hidden hidden",
                            color = AppColors.Muted,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .dashedBorder(AppColors.Outline, radius = 50.dp, width = 1.dp)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            if (isGm) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete ${inventoryItem.itemName}", tint = AppColors.Muted)
                }
            }
        }
    }
}

@Preview
@Composable
private fun GetInventoryButtonPreviewTrue() {
    DndApplicationTheme {
        GetInventoryButton(InventoryItemData(0, 0, null, "Potion of Healing"), { }, rememberNavController(), userRole = UserRole.DUNGEON_MASTER.role)
    }
}

@Preview
@Composable
private fun GetInventoryButtonPreviewFalse() {
    DndApplicationTheme {
        GetInventoryButton(InventoryItemData(0, 0, null, "Potion of Healing"), { }, rememberNavController(), userRole = UserRole.PLAYER.role)
    }
}
