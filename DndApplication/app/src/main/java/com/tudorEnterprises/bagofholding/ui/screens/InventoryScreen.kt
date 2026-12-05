package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.dataStorage.tables.filteredBy
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryFilter
import kotlinx.coroutines.flow.flowOf
import androidx.compose.foundation.layout.Row
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.dataStorage.CampaignCharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.InventorySqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.objects.InventoryItem
import com.tudorEnterprises.bagofholding.services.GenericRefreshService
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.dialogs.CreateInventoryItemDialog
import com.tudorEnterprises.bagofholding.ui.navigation.GetInventoryButton
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GetCampaignInventoryScreen(
    id: Int,
    navController: NavController,
    name: String,
    userRole: String,
    playerCampaignId: Int? = null // This is used when the user is a player, to get their specific campaign inventory
) {

    val context = LocalContext.current
    val characterSql = CampaignCharacterSqlActivity(context) //to get characters for the campaign
    val inventorySql = InventorySqlActivity(context) //to get inventory items for the campaign

    DndApplicationTheme {
        var showDialog by remember { mutableStateOf(false) }
        var inventoryItem by remember { mutableStateOf(InventoryItem()) }

        // Get the inventory items for the campaign or player - this needs to be able to handle campaignId and playerId when playerId is null
        // when userRole is DUNGEON_MASTER, we assume ID is the campaign ID, otherwise it is the player ID, and we need to pass in the campaignId separately

        //pass in playerCampaignId if present, otherwise it will be null

        val inventory by inventorySql.getInventoryItemsById(id, userRole, playerCampaignId)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val isGm = userRole == UserRole.DUNGEON_MASTER.role
        // For the GM, id is the campaign: its party gives the "Held by" names.
        val party by (if (isGm) characterSql.getPlayersForCampaign(id) else flowOf(emptyList()))
            .collectAsStateWithLifecycle(initialValue = emptyList())
        var filter by remember { mutableStateOf(InventoryFilter.All) }
        val shown = if (isGm) inventory.filteredBy(filter) else inventory

        if( userRole == UserRole.DUNGEON_MASTER.role) {

            LaunchedEffect(Unit) {
                while (true) {
                    GenericRefreshService(context).fetchAndUpdateCampaignCharacters(
                        characterSql,
                        id
                    )
                    delay(5000)
                }
            }
        }

        //pass in playerCampaignId if present, otherwise it will be null

        LaunchedEffect(Unit) {
            while (true) {
                GenericRefreshService(context).fetchAndUpdateInventoryItems(
                    inventorySql,
                    id,
                    userRole,
                    playerCampaignId
                )
                delay(5000)
            }
        }

        Scaffold { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxWidth()
                    .fillMaxHeight(),
            ) {
                ScreenHeader("Inventory", subtitle = name, modifier = Modifier.padding(horizontal = 16.dp), onBack = { navController.navigateUp() })
                if (isGm) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                        InventoryFilter.entries.forEach { f ->
                            val count = inventory.filteredBy(f).size
                            AppChip(label = "${f.label} ($count)", selected = f == filter, onClick = { filter = f })
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f) // Take up available space
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (inventory.isNotEmpty() && shown.isEmpty()) {
                        item { EmptyState(if (filter == InventoryFilter.Held) "Nothing handed out yet." else "Every item has been handed out.") }
                    }
                    if (inventory.isEmpty()) {
                        item {
                            EmptyState(
                                if (userRole == UserRole.DUNGEON_MASTER.role) "No items yet. Create one below."
                                else "No items yet. Your GM hands them out."
                            )
                        }
                    }
                    items(shown, key = { it.itemId }) { item ->
                        GetInventoryButton(
                            item,
                            { deleteInventoryItem(item, inventorySql, context) },
                            navController,
                            userRole, // Enable delete button for DM
                            holderName = party.firstOrNull { it.playerId == item.characterId }?.characterName,
                        )
                    }

                    // Use an item in LazyColumn to add spacing
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                // The create button sits at the bottom of the screen
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if( userRole == UserRole.DUNGEON_MASTER.role) {
                        PrimaryButton("Create item", onClick = { showDialog = true })
                    }
                }
            }

        }

        if (showDialog) {
            CreateInventoryItemDialog(
                onDismiss = { showDialog = false },
                onConfirm = { enteredItem ->
                    inventoryItem = enteredItem
                    showDialog = false
                    launchInventoryItemCreation(inventoryItem, context, inventorySql, id)
                    Log.d("CreateInventoryItemDialog", "Item created: ${inventoryItem.name}")
                }
            )
        }

    }

}

private fun launchInventoryItemCreation(
    inventoryItem: InventoryItem,
    context: Context,
    sql: InventorySqlActivity,
    campaignId: Int
) {

    Log.d("CampaignInventory", "Launching inventory item creation for: ${inventoryItem.name}")

    CoroutineScope(Dispatchers.IO).launch {
        val updateTime = Instant.now().epochSecond

        val syncItemId = InventoryHttp(context).createNewItem(
            campaignId,
            inventoryItem,
            updateTime
        )

        if( syncItemId != 0) {
            // Re-fetch rather than inserting locally, so the new item's sections arrive with their server ids.
            GenericRefreshService(context).fetchAndUpdateInventoryItems(sql, campaignId, UserRole.DUNGEON_MASTER.role)
        } else {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Couldn't create ${inventoryItem.name}. Please try again.", Toast.LENGTH_SHORT).show()
            }
        }

    }
}

private fun deleteInventoryItem(
    item: InventoryItemData,
    sql: InventorySqlActivity,
    context: Context
) {
    CoroutineScope(Dispatchers.IO).launch {
        if (InventoryHttp(context).deleteItem(item.itemId)) {
            sql.deleteItemById(item.itemId)
            Log.d("CampaignInventory", "Deleted inventory item with ID: ${item.itemId}")
        }
    }
}