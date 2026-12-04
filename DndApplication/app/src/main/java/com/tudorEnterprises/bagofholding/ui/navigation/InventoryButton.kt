package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.ui.components.ListRowCard
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/** An item in a list: tap to open; the GM also gets a delete button. Non-plain items show their type underneath. */
@Composable
fun GetInventoryButton(
    inventoryItem: InventoryItemData,
    onDelete: () -> Unit,
    navController: NavController,
    userRole: String,
) {
    val type = ItemType.fromValue(inventoryItem.itemType)
    ListRowCard(
        title = inventoryItem.itemName,
        subtitle = if (type == ItemType.ITEM) null else type.label,
        onClick = {
            navController.navigate(
                Screen.InventoryItem.route + "/${inventoryItem.itemId}/$userRole" +
                    "?campaignId=${inventoryItem.campaignId}" +
                    "&characterId=${inventoryItem.characterId}"
            )
        },
        onDelete = if (userRole == UserRole.DUNGEON_MASTER.role) onDelete else null,
        deleteDescription = "Delete ${inventoryItem.itemName}",
    )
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
